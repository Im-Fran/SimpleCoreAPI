dependencies {
    // No snakeyaml or gson types are exposed in the public API: both are relocated in the
    // universal jar so they do not clash with the server's own copies.
    implementation(libs.snakeyaml)
    implementation(libs.gson)

    // Same rule for the database pool and the MySQL/MariaDB driver. SQLite is not bundled: Paper
    // and Spigot ship org.sqlite.
    implementation(libs.hikari)
    implementation(libs.mariadb)
    testImplementation(libs.sqlite.jdbc)
}
