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

    // Every platform ships Brigadier: it is never bundled. Not exported: Velocity has its own fork,
    // so each platform module decides what its users compile against.
    compileOnly(libs.brigadier)
    testImplementation(libs.brigadier)
}
