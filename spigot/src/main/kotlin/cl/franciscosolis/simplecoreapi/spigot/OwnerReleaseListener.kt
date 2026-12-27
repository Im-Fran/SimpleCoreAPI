package cl.franciscosolis.simplecoreapi.spigot

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.plugin.Plugin

/**
 * Releases what a plugin registered in the modules when it is disabled.
 *
 * [self] is SimpleCoreAPI, ignored because `ModuleManager.disableAll` already covers it.
 */
internal class OwnerReleaseListener(private val self: Plugin) : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPluginDisable(event: PluginDisableEvent) {
        val plugin = event.plugin
        if (plugin === self) return
        ModuleManager.releaseOwner(plugin)
        // Never forces the module to load.
        if (ModuleManager.isLoaded(FilesModule::class.java)) requireModule<FilesModule>().forget(plugin.dataFolder)
    }
}
