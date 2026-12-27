dependencies {
    api(project(":core"))
    compileOnly(libs.spigot.api)

    testImplementation(libs.spigot.api)
}
