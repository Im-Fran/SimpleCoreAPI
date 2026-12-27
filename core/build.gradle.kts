dependencies {
    // Neither is exposed in the public API. The universal jar relocates snakeyaml and leaves gson
    // out, since every platform provides it.
    implementation(libs.snakeyaml)
    implementation(libs.gson)

    // Same rule for the database pool and the MySQL/MariaDB driver. SQLite is not bundled: Paper
    // and Spigot ship org.sqlite.
    implementation(libs.hikari)
    implementation(libs.mariadb)
    testImplementation(libs.sqlite.jdbc)
}
