plugins {
    alias(libs.plugins.paperweight)
}

// The server is only needed by the NMS code in main: tests run on MockBukkit, and the published
// artifact must not depend on it.
paperweight.addServerDependencyTo = configurations.named(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME).map { setOf(it) }

dependencies {
    api(project(":core"))
    paperweight.paperDevBundle(libs.versions.paper.get())

    testImplementation(libs.paper.api)
    testImplementation(libs.mockbukkit)
}
