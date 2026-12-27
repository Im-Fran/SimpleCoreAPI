plugins {
    alias(libs.plugins.paperweight)
}

// The server is only needed by the NMS code in main: tests run on MockBukkit, and the published
// artifact must not depend on it.
paperweight.addServerDependencyTo = configurations.named(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME).map { setOf(it) }

dependencies {
    api(project(":core"))
    paperweight.paperDevBundle(libs.versions.paper.get())
    compileOnly(libs.placeholderapi) { isTransitive = false }

    testImplementation(libs.paper.api)
    testImplementation(libs.mockbukkit)
}

repositories {
    // A project with repositories of its own (paperweight adds them) ignores the ones in settings.
    maven("https://repo.extendedclip.com/releases/") {
        content { includeGroup("me.clip") }
    }
}
