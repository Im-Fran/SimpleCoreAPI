import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.shadow) apply false
    alias(libs.plugins.paperweight) apply false
    alias(libs.plugins.maven.publish) apply false
}

// One SARIF for code scanning, which only takes one run per category.
tasks.register<dev.detekt.gradle.report.ReportMergeTask>("detektReport") {
    output = layout.buildDirectory.file("reports/detekt/merged.sarif")
}

/** Subprojects published to Maven Central. `dist` and `example-plugin` are not. */
val publishedProjects = setOf("core", "paper", "spigot", "bungee", "velocity")

val isSnapshot = version.toString().endsWith("-SNAPSHOT")

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "java-library")
    apply(plugin = "dev.detekt")

    // Production and development live under different Maven Central namespaces.
    group = if (isSnapshot) "cl.franciscosolis.dev" else "cl.franciscosolis"

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(25)
    }

    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions.jvmTarget = JvmTarget.JVM_25
    }

    dependencies {
        "testImplementation"(kotlin("test"))
        "testImplementation"(rootProject.libs.junit.jupiter)
        "testRuntimeOnly"(rootProject.libs.junit.platform.launcher)
    }

    extensions.configure<dev.detekt.gradle.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        // Findings are reported to code scanning, they do not fail the build.
        ignoreFailures = true
        // Repo-relative paths, as code scanning needs them.
        basePath.set(rootProject.layout.projectDirectory)
    }

    // detektMain and detektTest resolve types; the plain `detekt` task does not.
    // `check` runs the plain one, which would only repeat work: analysis goes through `detektReport`.
    tasks.named("detekt") { enabled = false }
    val typedDetekt = tasks.withType<dev.detekt.gradle.Detekt>().matching { it.name == "detektMain" || it.name == "detektTest" }
    rootProject.tasks.named<dev.detekt.gradle.report.ReportMergeTask>("detektReport") {
        dependsOn(typedDetekt)
        input.from(provider { typedDetekt.map { it.reports.sarif.outputLocation } })
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging { events("passed", "skipped", "failed") }
    }
}

configure(subprojects.filter { it.name in publishedProjects }) {
    apply(plugin = "com.vanniktech.maven.publish")

    extensions.configure<KotlinJvmProjectExtension> {
        // This is a public API consumed by third parties: explicit visibility and return types.
        explicitApi()
    }

    extensions.configure<BasePluginExtension> {
        archivesName = "simplecoreapi-${project.name}"
    }

    extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
        publishToMavenCentral()
        coordinates(group.toString(), "simplecoreapi-${project.name}", version.toString())

        // Only sign when a key is available, so publishToMavenLocal keeps working locally.
        // CI passes an empty value when the secret is missing, so blank counts as absent.
        if (!providers.gradleProperty("signingInMemoryKey").orNull.isNullOrBlank()) {
            signAllPublications()
        }

        pom {
            name = "SimpleCoreAPI ${project.name.replaceFirstChar { it.uppercase() }}"
            description = "Modular API for building Minecraft plugins in Kotlin"
            url = "https://github.com/Im-Fran/SimpleCoreAPI"
            licenses {
                license {
                    name = "GNU General Public License v3.0"
                    url = "https://www.gnu.org/licenses/gpl-3.0.txt"
                }
            }
            developers {
                developer {
                    id = "Im-Fran"
                    name = "Francisco Solis"
                    email = "f.solism@icloud.com"
                }
            }
            scm {
                url = "https://github.com/Im-Fran/SimpleCoreAPI"
                connection = "scm:git:git://github.com/Im-Fran/SimpleCoreAPI.git"
                developerConnection = "scm:git:ssh://git@github.com/Im-Fran/SimpleCoreAPI.git"
            }
        }
    }
}
