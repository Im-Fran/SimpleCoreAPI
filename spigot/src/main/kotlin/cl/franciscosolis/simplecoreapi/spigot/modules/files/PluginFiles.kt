package cl.franciscosolis.simplecoreapi.spigot.modules.files

import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.JsonFile
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import org.bukkit.plugin.Plugin

/** Opens (or creates) a YAML file in [plugin]'s data folder and applies [defaults] to it. */
public fun FilesModule.yaml(plugin: Plugin, path: String, defaults: Map<String, Any?> = emptyMap()): YamlFile =
    yaml(plugin.dataFolder, path, defaults)

/** Opens (or creates) a JSON file in [plugin]'s data folder and applies [defaults] to it. */
public fun FilesModule.json(plugin: Plugin, path: String, defaults: Map<String, Any?> = emptyMap()): JsonFile =
    json(plugin.dataFolder, path, defaults)
