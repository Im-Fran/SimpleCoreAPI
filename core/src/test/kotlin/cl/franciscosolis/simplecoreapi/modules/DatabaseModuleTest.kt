package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.database.DatabaseModule
import cl.franciscosolis.simplecoreapi.modules.database.MySqlConfig
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.sql.SQLException
import java.util.concurrent.CompletableFuture
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Real SQLite files. MySQL needs a server, so only its settings are checked here. */
class DatabaseModuleTest {

    @TempDir
    lateinit var folder: File

    private val module = DatabaseModule()

    @AfterTest
    fun close() = module.onDisable()

    private fun database(name: String = "data.db"): Database = module.sqlite("plugin", File(folder, name))

    private fun Database.names(): List<String> = query("SELECT name FROM users ORDER BY name") { it.getString(1) }

    private fun Database.withUsers() = apply { update("CREATE TABLE users (name TEXT PRIMARY KEY)") }

    @Test
    fun `parameters are data, not SQL`() {
        val database = database().withUsers()
        val hostile = "O'Brien'); DROP TABLE users;--"

        assertEquals(1, database.update("INSERT INTO users VALUES (?)", hostile))

        assertEquals(listOf(hostile), database.query("SELECT name FROM users WHERE name = ?", hostile) { it.getString(1) })
    }

    @Test
    fun `a transaction commits, and rolls back on any throwable`() {
        val database = database().withUsers()

        database.transaction { update("INSERT INTO users VALUES (?)", "kept") }
        assertFailsWith<AssertionError> {
            database.transaction {
                update("INSERT INTO users VALUES (?)", "lost")
                throw AssertionError("boom")
            }
        }
        assertFailsWith<IllegalStateException> { database.transaction { database.names() } }

        assertEquals(listOf("kept"), database.names())
    }

    @Test
    fun `migrations run once, in order, and a failed one is retried`() {
        val migrations = listOf(
            "CREATE TABLE users (name TEXT PRIMARY KEY)",
            "INSERT INTO users VALUES ('first')",
        )
        val database = database()

        assertEquals(2, database.migrate(migrations))
        assertEquals(0, database.migrate(migrations))
        assertFailsWith<SQLException> { database.migrate(migrations + "INSERT INTO users VALUES ('first')") }
        assertEquals(1, database.migrate(migrations + "INSERT INTO users VALUES ('second')"))
        database.close()

        val reopened = database()
        assertEquals(0, reopened.migrate(migrations))
        assertEquals(listOf("first", "second"), reopened.names())
        // Another namespace keeps its own record.
        assertEquals(1, reopened.migrate(listOf("CREATE TABLE other (id INTEGER)"), "other"))
    }

    @Test
    fun `concurrent async work does not collide`() {
        val database = database().withUsers()

        val inserts = (1..50).map { database.async { update("INSERT INTO users VALUES (?)", "user$it") } }
        val threads = (51..60).map { Thread { database.update("INSERT INTO users VALUES (?)", "user$it") } }
        threads.forEach(Thread::start)
        threads.forEach(Thread::join)
        CompletableFuture.allOf(*inserts.toTypedArray()).join()

        assertEquals(60, database.names().size)
    }

    @Test
    fun `reopening reuses the pool, and closing finishes pending work`() {
        val database = database().withUsers()
        assertSame(database, database())
        assertNotSame(database, database("other.db"))

        val pending = database.async { update("INSERT INTO users VALUES ('last')") }
        database.close()
        database.close()

        assertEquals(1, pending.join())
        assertTrue(database.isClosed)
        assertTrue(database.async { names() }.isCompletedExceptionally)
        assertFailsWith<SQLException> { database.names() }
        val reopened = database()
        assertNotSame(database, reopened)
        assertEquals(listOf("last"), reopened.names())

        module.onDisable()
        assertTrue(reopened.isClosed)
    }

    @Test
    fun `a path with a question mark is rejected, not read as driver settings`() {
        assertFailsWith<IllegalArgumentException> { database("data.db?journal_mode=OFF") }
        assertTrue(folder.listFiles()!!.isEmpty())
    }

    @Test
    fun `only a loopback host is reached without TLS by default`() {
        fun mode(host: String) = MySqlConfig(host, "game", "root", "secret").sslMode

        listOf("localhost", "LocalHost", "127.0.0.1", "127.8.9.10", "[::1]").forEach {
            assertEquals("disable", mode(it), it)
        }
        listOf("db.example.com", "10.0.0.5", "127.example.com", "localhost.example.com", "[::2]").forEach {
            assertEquals("verify-full", mode(it), it)
        }
        assertEquals("disable", MySqlConfig("10.0.0.5", "game", "root", "secret", sslMode = "disable").sslMode)
    }

    @Test
    fun `the MySQL password stays out of toString and errors, and settings are validated`() {
        val config = MySqlConfig("127.0.0.1", "game", "root", "s3cret-value", port = 1)

        assertFalse("s3cret-value" in config.toString())
        val error = assertFailsWith<Exception> { module.mysql("plugin", config) }
        assertFalse("s3cret-value" in error.stackTraceToString())
        assertFailsWith<IllegalArgumentException> { config.copy(database = "game?allowLoadLocalInfile=true") }
        assertFailsWith<IllegalArgumentException> { config.copy(host = "host/x") }
    }
}
