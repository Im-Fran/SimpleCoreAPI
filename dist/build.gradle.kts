plugins {
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":paper"))
    implementation(project(":spigot"))
    implementation(project(":bungee"))
    implementation(project(":velocity"))
}

// A single jar serves all four platforms: Paper reads paper-plugin.yml and ignores
// plugin.yml, Spigot reads plugin.yml and ignores paper-plugin.yml, BungeeCord reads bungee.yml,
// Velocity reads velocity-plugin.json.
tasks.processResources {
    val descriptors = mapOf("version" to project.version.toString())
    inputs.properties(descriptors)
    filesMatching(listOf("paper-plugin.yml", "plugin.yml", "bungee.yml", "velocity-plugin.json")) {
        expand(descriptors)
    }
}

tasks.shadowJar {
    archiveBaseName = "SimpleCoreAPI"
    archiveClassifier = ""

    // Avoids clashing with the copy the server already ships.
    relocate("org.yaml.snakeyaml", "cl.franciscosolis.simplecoreapi.libs.snakeyaml")
    relocate("com.zaxxer.hikari", "cl.franciscosolis.simplecoreapi.libs.hikari")
    relocate("org.mariadb.jdbc", "cl.franciscosolis.simplecoreapi.libs.mariadb")

    // HikariCP logs through SLF4J: use the server's own, so its messages reach the server log.
    // Paper and Velocity expose it in their API, the Minecraft and BungeeCord servers ship it.
    dependencies { exclude(dependency("org.slf4j:.*")) }

    // Every platform ships gson, and Spigot exposes its types in the dialog events: relocating it
    // would make those calls fail with NoSuchMethodError.
    dependencies {
        exclude(dependency("com.google.code.gson:gson:.*"))
        exclude(dependency("com.google.errorprone:.*:.*"))
    }

    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/maven/**")
    mergeServiceFiles()
}

// Only the universal jar matters, not the subproject's empty jar.
tasks.jar { enabled = false }
tasks.build { dependsOn(tasks.shadowJar) }
