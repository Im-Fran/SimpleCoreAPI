package cl.franciscosolis.simplecoreapi.modules.database

import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Statements that run on the connection of one [Database.transaction]. */
public class Transaction internal constructor(private val connection: Connection) {

    /** Runs a `SELECT` and maps every row with [map]. */
    public fun <T> query(sql: String, vararg params: Any?, map: (ResultSet) -> T): List<T> =
        connection.prepare(sql, params).use { statement ->
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(map(rows)) }
            }
        }

    /** Runs an `INSERT`, `UPDATE`, `DELETE` or DDL statement, returning the affected rows. */
    public fun update(sql: String, vararg params: Any?): Int =
        connection.prepare(sql, params).use { it.executeUpdate() }

    private fun Connection.prepare(sql: String, params: Array<out Any?>): PreparedStatement {
        val statement = prepareStatement(sql)
        try {
            params.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
        } catch (e: Throwable) {
            statement.close()
            throw e
        }
        return statement
    }
}

/**
 * A pooled SQLite or MySQL/MariaDB database, obtained from [DatabaseModule]. Thread-safe.
 *
 * ```kotlin
 * database.migrate(listOf("CREATE TABLE users (name VARCHAR(32) PRIMARY KEY, coins INTEGER)"))
 * database.update("INSERT INTO users VALUES (?, ?)", name, 0)
 * val coins = database.query("SELECT coins FROM users WHERE name = ?", name) { it.getInt(1) }
 * ```
 *
 * Every call **blocks**: on a server use [async] to stay off the main thread. Always pass values
 * as `?` parameters, never by building the SQL string.
 */
public class Database internal constructor(
    private val source: HikariDataSource,
    /** Default migration namespace: the owner's name. */
    private val namespace: String,
    private val mysql: Boolean,
    private val onClose: (Database) -> Unit,
) : AutoCloseable {

    private val inTransaction = ThreadLocal<Boolean>()
    private val inAsync = ThreadLocal<Boolean>()

    private val executor = Executors.newFixedThreadPool(source.maximumPoolSize) { task ->
        Thread(task, "SimpleCoreAPI-database").apply { isDaemon = true }
    }

    /** `true` once [close] has been called. */
    @Volatile
    public var isClosed: Boolean = false
        private set

    /** Runs a `SELECT` and maps every row with [map]. */
    public fun <T> query(sql: String, vararg params: Any?, map: (ResultSet) -> T): List<T> =
        connection { Transaction(it).query(sql, *params, map = map) }

    /** Runs an `INSERT`, `UPDATE`, `DELETE` or DDL statement, returning the affected rows. */
    public fun update(sql: String, vararg params: Any?): Int =
        connection { Transaction(it).update(sql, *params) }

    /**
     * Runs [block] in one transaction: it commits when [block] returns and rolls back when it throws
     * anything.
     *
     * Use the [Transaction] receiver inside. Calling this [Database] from inside the block, nested
     * transactions included, throws [IllegalStateException].
     */
    public fun <T> transaction(block: Transaction.() -> T): T = connection { connection ->
        inTransaction.set(true)
        try {
            connection.atomically { Transaction(connection).block() }
        } finally {
            inTransaction.remove()
        }
    }

    /**
     * Applies the [migrations] that have not been applied yet, in order, and records them. Each entry
     * is **one** SQL statement. Only append to the list: entries are identified by their position.
     *
     * The record is kept per [namespace], by default the class name of the database owner. Pass a
     * fixed one if that class may be renamed.
     *
     * On SQLite each migration is atomic. MySQL and MariaDB commit DDL statements implicitly, so
     * there a migration that fails halfway may leave changes behind while staying unrecorded, and it
     * runs again next time: keep each one small and repeatable (`IF NOT EXISTS`). Servers that share
     * a MySQL database take turns.
     *
     * @return how many migrations were applied.
     */
    public fun migrate(migrations: List<String>, namespace: String = this.namespace): Int {
        require(namespace.length <= MAX_NAMESPACE) { "Migration namespace longer than $MAX_NAMESPACE: $namespace" }
        return synchronized(this) {
            connection { connection ->
                val run = Transaction(connection)
                locked(run, namespace) {
                    run.update(
                        "CREATE TABLE IF NOT EXISTS $TABLE (namespace VARCHAR($MAX_NAMESPACE) NOT NULL, " +
                            "version INTEGER NOT NULL, PRIMARY KEY (namespace, version))",
                    )
                    val applied = run.query("SELECT version FROM $TABLE WHERE namespace = ?", namespace) {
                        it.getInt(1)
                    }.toSet()
                    val pending = migrations.indices.filterNot { it in applied }
                    pending.forEach { version ->
                        connection.atomically {
                            run.update(migrations[version])
                            run.update("INSERT INTO $TABLE VALUES (?, ?)", namespace, version)
                        }
                    }
                    pending.size
                }
            }
        }
    }

    /**
     * Runs [block] on this database's own threads.
     *
     * ```kotlin
     * database.async { query("SELECT name FROM users") { it.getString(1) } }.thenAccept { names -> }
     * ```
     *
     * Callbacks chained on the future do **not** return to the main thread: schedule with
     * `TasksModule` before touching the server API.
     */
    public fun <T> async(block: Database.() -> T): CompletableFuture<T> = try {
        CompletableFuture.supplyAsync({
            inAsync.set(true)
            block()
        }, executor)
    } catch (e: java.util.concurrent.RejectedExecutionException) {
        CompletableFuture.failedFuture(IllegalStateException("The database is closed", e))
    }

    /** Waits up to 10 seconds for pending [async] work, then closes the pool. Safe to call twice. */
    override fun close() {
        synchronized(executor) {
            if (isClosed) return
            isClosed = true
        }
        executor.shutdown()
        // Closing from inside async would only wait for itself.
        if (inAsync.get() != true) executor.awaitTermination(10, TimeUnit.SECONDS)
        source.close()
        onClose(this)
    }

    private fun <T> connection(block: (Connection) -> T): T {
        check(inTransaction.get() != true) {
            "Inside a transaction, call query and update on the transaction, not on the database"
        }
        return source.connection.use(block)
    }

    private fun <T> Connection.atomically(block: () -> T): T {
        autoCommit = false
        try {
            return block().also { commit() }
        } catch (e: Throwable) {
            runCatching { rollback() }.onFailure(e::addSuppressed)
            throw e
        } finally {
            runCatching { autoCommit = true }
        }
    }

    /** Holds a MySQL named lock so two servers do not migrate the same database at once. */
    private fun <T> locked(run: Transaction, namespace: String, block: () -> T): T {
        if (!mysql) return block()
        // Lock names are server wide and limited to 64 characters.
        val name = "simplecoreapi:" + namespace.hashCode()
        check(run.query("SELECT GET_LOCK(?, 60)", name) { it.getInt(1) }.single() == 1) {
            "Timed out waiting for another server to finish migrating"
        }
        try {
            return block()
        } finally {
            run.query("SELECT RELEASE_LOCK(?)", name) { it.getInt(1) }
        }
    }

    private companion object {
        const val TABLE = "simplecoreapi_migrations"
        const val MAX_NAMESPACE = 191
    }
}
