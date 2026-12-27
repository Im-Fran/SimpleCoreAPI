package cl.franciscosolis.simplecoreapi.modules.database

/**
 * Connection settings for a MySQL or MariaDB server.
 *
 * [sslMode] is one of `disable`, `trust`, `verify-ca` or `verify-full`. MySQL 8 accounts using
 * `caching_sha2_password` (its default) need TLS, so use anything but `disable` for them.
 *
 * [toString] never includes [password].
 */
public data class MySqlConfig(
    public val host: String,
    public val database: String,
    public val username: String,
    public val password: String,
    public val port: Int = 3306,
    public val poolSize: Int = 10,
    public val sslMode: String = "disable",
) {
    init {
        // These usually come from a config file and end up inside the JDBC URL.
        require(HOST.matches(host)) { "Invalid database host: $host" }
        require(NAME.matches(database)) { "Invalid database name: $database" }
        require(port in 1..65535) { "Invalid database port: $port" }
        require(poolSize >= 1) { "Invalid pool size: $poolSize" }
        require(sslMode in SSL_MODES) { "Invalid sslMode: $sslMode, expected one of $SSL_MODES" }
    }

    internal val url: String get() = "jdbc:mariadb://$host:$port/$database?sslMode=$sslMode"

    override fun toString(): String = "MySqlConfig(host=$host, port=$port, database=$database, " +
        "username=$username, password=***, poolSize=$poolSize, sslMode=$sslMode)"

    private companion object {
        val HOST = Regex("""[A-Za-z0-9._-]+|\[[0-9A-Fa-f:.]+]""")
        val NAME = Regex("""[A-Za-z0-9_$-]+""")
        val SSL_MODES = listOf("disable", "trust", "verify-ca", "verify-full")
    }
}
