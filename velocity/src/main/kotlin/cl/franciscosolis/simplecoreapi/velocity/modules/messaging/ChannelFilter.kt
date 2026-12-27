package cl.franciscosolis.simplecoreapi.velocity.modules.messaging

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import com.velocitypowered.api.event.connection.PluginMessageEvent
import com.velocitypowered.api.event.player.ServerPostConnectEvent
import com.velocitypowered.api.proxy.ProxyServer
import com.velocitypowered.api.proxy.ServerConnection
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier

/**
 * Guards the messaging channel. `VelocityBootstrap` installs it at startup, so clients are blocked
 * even if no plugin ever requests [MessagingModule].
 */
internal object ChannelFilter {

    val CHANNEL: MinecraftChannelIdentifier = MinecraftChannelIdentifier.from(PluginMessages.CHANNEL)

    private val REGISTER = MinecraftChannelIdentifier.from("minecraft:register")

    /** Velocity only fires [PluginMessageEvent] for registered channels. */
    fun install(proxy: ProxyServer) {
        proxy.channelRegistrar.register(CHANNEL)
    }

    /** Never forwards the channel, in either direction, and only listens to servers. */
    fun onPluginMessage(event: PluginMessageEvent) {
        if (event.identifier != CHANNEL) return
        event.result = PluginMessageEvent.ForwardResult.handled()
        val source = event.source as? ServerConnection ?: return
        if (ModuleManager.isLoaded(MessagingModule::class.java)) {
            requireModule<MessagingModule>().receive(source, event.data)
        }
    }

    /** A Bukkit server only sends on channels the connection announced, and clients do not. */
    fun onServerConnected(event: ServerPostConnectEvent) {
        event.player.currentServer.ifPresent {
            it.sendPluginMessage(REGISTER, PluginMessages.CHANNEL.toByteArray())
        }
    }
}
