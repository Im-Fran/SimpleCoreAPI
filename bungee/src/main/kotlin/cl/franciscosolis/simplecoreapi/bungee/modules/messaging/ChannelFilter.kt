package cl.franciscosolis.simplecoreapi.bungee.modules.messaging

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import net.md_5.bungee.api.connection.ProxiedPlayer
import net.md_5.bungee.api.connection.Server
import net.md_5.bungee.api.event.PluginMessageEvent
import net.md_5.bungee.api.plugin.Listener
import net.md_5.bungee.api.plugin.Plugin
import net.md_5.bungee.event.EventHandler
import net.md_5.bungee.event.EventPriority

/**
 * Guards the messaging channel. `BungeeBootstrap` installs it at startup, so clients are blocked
 * even if no plugin ever requests [MessagingModule].
 */
internal class ChannelFilter : Listener {

    /** Runs last, so no other plugin lets the message through again. */
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPluginMessage(event: PluginMessageEvent) {
        if (event.tag != PluginMessages.CHANNEL) return
        // Never forwarded, in either direction.
        event.isCancelled = true
        val source = event.sender as? Server ?: return
        val player = event.receiver as? ProxiedPlayer ?: return
        if (ModuleManager.isLoaded(MessagingModule::class.java)) {
            requireModule<MessagingModule>().receive(player, source, event.data)
        }
    }

    companion object {

        fun install(plugin: Plugin) {
            // Registered channels are announced to the servers, which only then send on them.
            plugin.proxy.registerChannel(PluginMessages.CHANNEL)
            plugin.proxy.pluginManager.registerListener(plugin, ChannelFilter())
        }
    }
}
