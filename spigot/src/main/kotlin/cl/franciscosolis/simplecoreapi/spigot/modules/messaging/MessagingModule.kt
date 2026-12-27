package cl.franciscosolis.simplecoreapi.spigot.modules.messaging

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.messaging.ChannelListeners
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import cl.franciscosolis.simplecoreapi.spigot.SpigotBootstrap
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.messaging.PluginMessageListener

/**
 * Messages between this server and its proxy (BungeeCord or Velocity, with SimpleCoreAPI installed)
 * over plugin messaging.
 *
 * ```kotlin
 * val messaging = requireModule<MessagingModule>()
 * messaging.listen(this, "sync") { player, data -> }
 * messaging.send(this, player, "sync", "hello".toByteArray())
 * ```
 *
 * A channel is `<your plugin name>:<name>`, lowercase; pass a full `plugin:name` when the other side
 * is called differently.
 *
 * **Trust:** this server cannot tell whether a message came from the proxy or from a modified
 * client. It is only trustworthy behind a proxy running SimpleCoreAPI, which drops what clients
 * send, with the server unreachable from anywhere else. Without one, treat incoming data as written
 * by the player, and assume the player can read what you send.
 *
 * A message travels on a player's connection: with nobody online there is no way to send one.
 * Messages that arrive before this module is first requested are lost.
 */
public class MessagingModule : Module, PluginMessageListener {

    private val listeners = ChannelListeners<(Player, ByteArray) -> Unit>()

    /** The channel is registered once, in the name of SimpleCoreAPI itself. */
    private val self: Plugin get() = SpigotBootstrap.instance

    override fun onEnable() {
        val messenger = Bukkit.getMessenger()
        messenger.registerOutgoingPluginChannel(self, PluginMessages.CHANNEL)
        messenger.registerIncomingPluginChannel(self, PluginMessages.CHANNEL, this)
    }

    override fun onDisable() {
        val messenger = Bukkit.getMessenger()
        messenger.unregisterOutgoingPluginChannel(self, PluginMessages.CHANNEL)
        messenger.unregisterIncomingPluginChannel(self, PluginMessages.CHANNEL)
    }

    /**
     * Sends [data] to the proxy through [player]'s connection.
     *
     * @return `false` if nothing was sent because the connection has not announced the channel: there
     * is no proxy with SimpleCoreAPI, or the player has only just joined.
     * @throws IllegalArgumentException if the channel is invalid or [data] is too long (about 1 MiB).
     */
    public fun send(plugin: Plugin, player: Player, channel: String, data: ByteArray): Boolean {
        val message = PluginMessages.encode(id(plugin, channel), data, PluginMessages.MAX_TO_PROXY)
        if (PluginMessages.CHANNEL !in player.listeningPluginChannels) return false
        player.sendPluginMessage(self, PluginMessages.CHANNEL, message)
        return true
    }

    /** Calls [listener] for every message on [channel], on the thread the server delivers it. */
    public fun listen(plugin: Plugin, channel: String, listener: (player: Player, data: ByteArray) -> Unit) {
        listeners.add(plugin, id(plugin, channel), listener)
    }

    /** Removes the listeners of [plugin] on [channel]. */
    public fun unlisten(plugin: Plugin, channel: String) {
        listeners.remove(plugin, id(plugin, channel))
    }

    override fun onPluginMessageReceived(channel: String, player: Player, message: ByteArray) {
        if (channel != PluginMessages.CHANNEL) return
        listeners.dispatch(message) { listener, data -> listener(player, data) }
    }

    override fun onOwnerDisable(owner: Any) {
        listeners.removeOwner(owner)
    }

    private fun id(plugin: Plugin, channel: String) = PluginMessages.channel(plugin.name, channel)
}
