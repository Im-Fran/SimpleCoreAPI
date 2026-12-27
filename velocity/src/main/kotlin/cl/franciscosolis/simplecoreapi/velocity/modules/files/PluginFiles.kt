package cl.franciscosolis.simplecoreapi.velocity.modules.files

import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.JsonFile
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import cl.franciscosolis.simplecoreapi.velocity.idOf
import java.io.File

/** Opens (or creates) a YAML file in [plugin]'s data folder and applies [defaults] to it. */
public fun FilesModule.yaml(plugin: Any, path: String, defaults: Map<String, Any?> = emptyMap()): YamlFile =
    yaml(folderOf(plugin), path, defaults)

/** Opens (or creates) a JSON file in [plugin]'s data folder and applies [defaults] to it. */
public fun FilesModule.json(plugin: Any, path: String, defaults: Map<String, Any?> = emptyMap()): JsonFile =
    json(folderOf(plugin), path, defaults)

// The API only injects a plugin's own @DataDirectory, which the proxy builds as
// `<plugins folder>/<id>`: the same folder that holds SimpleCoreAPI's.
internal fun FilesModule.folderOf(plugin: Any): File =
    dataFolder.resolveSibling(VelocityBootstrap.instance.server.idOf(plugin))
