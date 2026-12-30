plugins {
    alias(libs.plugins.paperweight)
}

// The server is only needed by the NMS code in main: tests run on MockBukkit, and the published
// artifact must not depend on it.
paperweight.addServerDependencyTo = configurations.named(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME).map { setOf(it) }

// Runs vanilla to list its creative tabs: the server is on main's compile classpath only.
val generator = sourceSets.create("generator") {
    compileClasspath += configurations.compileClasspath.get()
    runtimeClasspath += output + compileClasspath
}

tasks.register<JavaExec>("generateCreativeTabs") {
    description = "Writes the creative tabs of vanilla to the resources of core."
    classpath = generator.runtimeClasspath
    // Vanilla writes a logs folder wherever it runs.
    workingDir = temporaryDir
    mainClass = "CreativeTabsGeneratorKt"
    args(rootProject.file("core/src/main/resources/simplecoreapi/creative-tabs.properties").path)
}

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
