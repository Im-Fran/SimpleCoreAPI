package cl.franciscosolis.simplecoreapi.velocity.modules.messaging

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.messaging.ChannelListeners
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import cl.franciscosolis.simplecoreapi.velocity.idOf
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.proxy.ServerConnection
import com.velocitypowered.api.proxy.server.RegisteredServer

/**
 * Messages between the proxy and its servers (Paper or Spigot, with SimpleCoreAPI installed) over
 * plugin messaging.
 *
 * ```kotlin
 * val messaging = requireModule<MessagingModule>()
 * messaging.listen(this, "sync") { source, data -> source.player }
 * messaging.sendToServer(this, server, "sync", "hello".toByteArray())
 * ```
 *
 * A channel is `<your plugin id>:<name>`; pass a full `plugin:name` when the other side is called
 * differently. Only messages coming from a server reach the listeners: what a client sends on the
 * channel is dropped by SimpleCoreAPI, whether or not this module is loaded.
 *
 * A message travels on a player's connection: a server with nobody connected cannot be reached.
 * Messages that arrive before this module is first requested are lost.
 */
public class MessagingModule : Module {

    private val listeners = ChannelListeners<(ServerConnection, ByteArray) -> Unit>()

    /**
     * Sends [data] to the server [player] is on.
     *
     * @return `false` if the player is not connected to a server.
     * @throws IllegalArgumentException if the channel is invalid or [data] is too long (about 32 KiB).
     */
    public fun send(plugin: Any, player: Player, channel: String, data: ByteArray): Boolean {
        val message = encode(plugin, channel, data)
        val server = player.currentServer.orElse(null) ?: return false
        return server.sendPluginMessage(ChannelFilter.CHANNEL, message)
    }

    /**
     * Sends [data] to [server] through any player connected to it.
     *
     * @return `false` if nobody is, and the message is discarded.
     * @throws IllegalArgumentException as [send].
     */
    public fun sendToServer(plugin: Any, server: RegisteredServer, channel: String, data: ByteArray): Boolean =
        server.sendPluginMessage(ChannelFilter.CHANNEL, encode(plugin, channel, data))

    /** Calls [listener] for every message a server sends on [channel]. */
    public fun listen(plugin: Any, channel: String, listener: (source: ServerConnection, data: ByteArray) -> Unit) {
        listeners.add(plugin, id(plugin, channel), listener)
    }

    /** Removes the listeners of [plugin] on [channel]. */
    public fun unlisten(plugin: Any, channel: String) {
        listeners.remove(plugin, id(plugin, channel))
    }

    internal fun receive(source: ServerConnection, message: ByteArray) {
        listeners.dispatch(message) { listener, data -> listener(source, data) }
    }

    override fun onOwnerDisable(owner: Any) {
        listeners.removeOwner(owner)
    }

    private fun id(plugin: Any, channel: String) =
        PluginMessages.channel(VelocityBootstrap.instance.server.idOf(plugin), channel)

    private fun encode(plugin: Any, channel: String, data: ByteArray) =
        PluginMessages.encode(id(plugin, channel), data, PluginMessages.MAX_TO_SERVER)
}
