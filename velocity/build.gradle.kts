dependencies {
    api(project(":core"))
    compileOnly(libs.velocity.api)

    testImplementation(libs.velocity.api)
}
