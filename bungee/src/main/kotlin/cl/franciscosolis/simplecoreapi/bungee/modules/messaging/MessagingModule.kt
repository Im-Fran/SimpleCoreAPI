package cl.franciscosolis.simplecoreapi.bungee.modules.messaging

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.messaging.ChannelListeners
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import net.md_5.bungee.api.config.ServerInfo
import net.md_5.bungee.api.connection.ProxiedPlayer
import net.md_5.bungee.api.connection.Server
import net.md_5.bungee.api.plugin.Plugin

/**
 * Messages between the proxy and its servers (Paper or Spigot, with SimpleCoreAPI installed) over
 * plugin messaging.
 *
 * ```kotlin
 * val messaging = requireModule<MessagingModule>()
 * messaging.listen(this, "sync") { player, source, data -> }
 * messaging.sendToServer(this, server, "sync", "hello".toByteArray())
 * ```
 *
 * A channel is `<your plugin name>:<name>`, lowercase; pass a full `plugin:name` when the other side
 * is called differently. Only messages coming from a server reach the listeners: what a client sends
 * on the channel is dropped by SimpleCoreAPI, whether or not this module is loaded.
 *
 * A message travels on a player's connection: a server with nobody connected cannot be reached.
 * Messages that arrive before this module is first requested are lost.
 */
public class MessagingModule : Module {

    private val listeners = ChannelListeners<(ProxiedPlayer, Server, ByteArray) -> Unit>()

    /**
     * Sends [data] to the server [player] is on.
     *
     * @return `false` if the player is not connected to a server.
     * @throws IllegalArgumentException if the channel is invalid or [data] is too long (about 32 KiB).
     */
    public fun send(plugin: Plugin, player: ProxiedPlayer, channel: String, data: ByteArray): Boolean {
        val message = encode(plugin, channel, data)
        val server = player.server ?: return false
        server.sendData(PluginMessages.CHANNEL, message)
        return true
    }

    /**
     * Sends [data] to [server] through any player connected to it.
     *
     * @return `false` if nobody is, and the message is discarded.
     * @throws IllegalArgumentException as [send].
     */
    public fun sendToServer(plugin: Plugin, server: ServerInfo, channel: String, data: ByteArray): Boolean =
        server.sendData(PluginMessages.CHANNEL, encode(plugin, channel, data), false)

    /** Calls [listener] for every message a server sends on [channel]. */
    public fun listen(
        plugin: Plugin,
        channel: String,
        listener: (player: ProxiedPlayer, source: Server, data: ByteArray) -> Unit,
    ) {
        listeners.add(plugin, id(plugin, channel), listener)
    }

    /** Removes the listeners of [plugin] on [channel]. */
    public fun unlisten(plugin: Plugin, channel: String) {
        listeners.remove(plugin, id(plugin, channel))
    }

    internal fun receive(player: ProxiedPlayer, source: Server, message: ByteArray) {
        listeners.dispatch(message) { listener, data -> listener(player, source, data) }
    }

    override fun onOwnerDisable(owner: Any) {
        listeners.removeOwner(owner)
    }

    private fun id(plugin: Plugin, channel: String) = PluginMessages.channel(plugin.description.name, channel)

    private fun encode(plugin: Plugin, channel: String, data: ByteArray) =
        PluginMessages.encode(id(plugin, channel), data, PluginMessages.MAX_TO_SERVER)
}
