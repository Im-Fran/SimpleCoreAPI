package cl.franciscosolis.simplecoreapi.modules.database

import cl.franciscosolis.simplecoreapi.module.Module
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.mariadb.jdbc.MariaDbDataSource
import java.io.File

/**
 * SQLite and MySQL/MariaDB databases with connection pooling.
 *
 * ```kotlin
 * val database = requireModule<DatabaseModule>().sqlite(this, File(dataFolder, "data.db"))
 * ```
 *
 * The `owner` is your plugin instance. Opening the same database again for the same owner class
 * returns the open instance, also after the plugin reloads; if the MySQL settings changed, the old
 * one is closed first.
 *
 * Databases are **not** closed when their owner is disabled, so you can still save in `onDisable`.
 * They close when SimpleCoreAPI shuts down, or when you call [Database.close].
 */
public class DatabaseModule : Module {

    private data class Target(val owner: String, val location: String)

    private val open = HashMap<Target, Pair<Any, Database>>()

    /**
     * Opens the SQLite database in [file], creating it if needed.
     *
     * The SQLite driver is not bundled: Paper and Spigot ship it.
     *
     * @throws IllegalStateException if the driver is missing.
     * @throws IllegalArgumentException if the path contains `?`.
     */
    public fun sqlite(owner: Any, file: File): Database {
        try {
            Class.forName(SQLITE_DRIVER, false, javaClass.classLoader)
        } catch (e: ClassNotFoundException) {
            throw IllegalStateException(
                "SQLite needs the $SQLITE_DRIVER driver (org.xerial:sqlite-jdbc), which this platform " +
                    "does not ship. Add it to the classpath or use MySQL/MariaDB.",
                e,
            )
        }
        val path = file.canonicalFile
        // The driver reads whatever follows a `?` as connection settings.
        require('?' !in path.path) { "A SQLite path cannot contain '?': $path" }
        path.parentFile?.mkdirs()
        return open(owner, "sqlite:$path", path, mysql = false) {
            driverClassName = SQLITE_DRIVER
            jdbcUrl = "jdbc:sqlite:$path"
            // SQLite allows one writer at a time: a single connection avoids "database is locked".
            maximumPoolSize = 1
        }
    }

    /** Connects to the MySQL or MariaDB server described by [config]. */
    public fun mysql(owner: Any, config: MySqlConfig): Database {
        val location = "mysql:${config.host}:${config.port}/${config.database}/${config.username}"
        return open(owner, location, config, mysql = true) {
            // The driver is used by class, so it keeps working once relocated in the universal jar.
            dataSource = MariaDbDataSource(config.url).apply {
                user = config.username
                setPassword(config.password)
            }
            maximumPoolSize = config.poolSize
        }
    }

    @Synchronized
    private fun open(
        owner: Any,
        location: String,
        settings: Any,
        mysql: Boolean,
        configure: HikariConfig.() -> Unit,
    ): Database {
        val name = owner as? String ?: owner.javaClass.name
        val target = Target(name, location)
        open[target]?.let { (previous, database) ->
            if (previous == settings && !database.isClosed) return database
            database.close()
        }
        val source = HikariDataSource(
            HikariConfig().apply {
                poolName = "SimpleCoreAPI-$name"
                connectionTimeout = 10_000
                configure()
            },
        )
        val database = Database(source, name, mysql, ::forget)
        open[target] = settings to database
        return database
    }

    @Synchronized
    private fun forget(database: Database) {
        open.values.removeIf { it.second === database }
    }

    override fun onDisable() {
        // Copied: closing removes the entry.
        synchronized(this) { open.values.map { it.second } }.forEach(Database::close)
    }

    private companion object {
        const val SQLITE_DRIVER = "org.sqlite.JDBC"
    }
}
