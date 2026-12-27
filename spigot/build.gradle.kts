dependencies {
    api(project(":core"))
    compileOnly(libs.spigot.api)
    compileOnly(libs.placeholderapi) { isTransitive = false }
    // The server ships it, but its API does not declare it.
    compileOnlyApi(libs.brigadier)

    testImplementation(libs.spigot.api)
    testImplementation(libs.brigadier)
}
