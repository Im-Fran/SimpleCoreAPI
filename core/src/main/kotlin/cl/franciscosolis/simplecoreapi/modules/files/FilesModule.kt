package cl.franciscosolis.simplecoreapi.modules.files

import cl.franciscosolis.simplecoreapi.SimpleCoreAPI
import cl.franciscosolis.simplecoreapi.module.Module
import java.io.File

/**
 * Access to files and configurations, both of a single plugin and shared ones.
 *
 * ```kotlin
 * val files = requireModule<FilesModule>()
 * val config = files.yaml(plugin, "config.yml", mapOf("locale" to "en", "debug" to false))
 * ```
 *
 * The `yaml(plugin, ...)` and `json(plugin, ...)` extensions of each platform artifact keep
 * the file in that plugin's own data folder, and are what a plugin normally wants. The
 * overloads without a folder work inside the SimpleCoreAPI data folder, which every plugin
 * shares.
 *
 * Files are cached by their canonical path: asking twice for the same one returns the same
 * instance. A path that leaves its folder, such as `../other.yml`, is rejected.
 */
public class FilesModule : Module {

    private val cache = HashMap<String, DataFile>()

    /** The SimpleCoreAPI data folder, shared by every plugin. */
    public val dataFolder: File get() = SimpleCoreAPI.dataFolder

    /** Resolves [path] inside the shared [dataFolder], creating the intermediate folders. */
    public fun file(path: String): File =
        resolve(dataFolder, path).also { it.parentFile.mkdirs() }

    /**
     * Opens (or creates) a YAML file in the **shared** [dataFolder] and applies [defaults] to it.
     *
     * Every plugin asking for the same [path] gets the same file: use it only to share data on
     * purpose, and pass your plugin or a folder for your own files.
     */
    public fun yaml(path: String, defaults: Map<String, Any?> = emptyMap()): YamlFile =
        yaml(dataFolder, path, defaults)

    /** Opens (or creates) a YAML file inside [folder] and applies [defaults] to it. */
    public fun yaml(folder: File, path: String, defaults: Map<String, Any?> = emptyMap()): YamlFile =
        cached(folder, path, defaults, ::YamlFile)

    /**
     * Opens (or creates) a JSON file in the **shared** [dataFolder] and applies [defaults] to it.
     *
     * Every plugin asking for the same [path] gets the same file: use it only to share data on
     * purpose, and pass your plugin or a folder for your own files.
     */
    public fun json(path: String, defaults: Map<String, Any?> = emptyMap()): JsonFile =
        json(dataFolder, path, defaults)

    /** Opens (or creates) a JSON file inside [folder] and applies [defaults] to it. */
    public fun json(folder: File, path: String, defaults: Map<String, Any?> = emptyMap()): JsonFile =
        cached(folder, path, defaults, ::JsonFile)

    /**
     * Drops the cached files under [folder], without saving them.
     *
     * The Paper and Spigot bootstraps call it with a plugin's data folder as soon as that plugin
     * starts disabling, which is **before** its `onDisable`: save there through the reference
     * you already hold, because asking again reads the file from disk.
     */
    public fun forget(folder: File) {
        val root = folder.toPath().toAbsolutePath().normalize()
        synchronized(cache) { cache.values.removeIf { it.file.toPath().startsWith(root) } }
    }

    /** Clears the file cache. The next access reads from disk again. */
    public fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    private fun resolve(folder: File, path: String): File {
        val root = folder.toPath().toAbsolutePath().normalize()
        val target = root.resolve(path).normalize()
        require(target != root && target.startsWith(root)) { "Path '$path' escapes the folder $root" }
        return target.toFile()
    }

    private inline fun <reified T : DataFile> cached(
        folder: File,
        path: String,
        defaults: Map<String, Any?>,
        create: (File) -> T,
    ): T {
        val file = resolve(folder, path)
        val data = synchronized(cache) { cache.getOrPut(file.canonicalPath) { create(file) } }
        val typed = data as? T
            ?: error("'$path' was already opened as ${data::class.simpleName}, not as ${T::class.simpleName}")
        if (defaults.isNotEmpty()) typed.applyDefaults(defaults)
        return typed
    }

    override fun onDisable() {
        clearCache()
    }
}
