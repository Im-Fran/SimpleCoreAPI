dependencies {
    api(project(":core"))
    compileOnly(libs.bungee.api)
    // The server ships it, but its API does not declare it.
    compileOnlyApi(libs.brigadier)
}
