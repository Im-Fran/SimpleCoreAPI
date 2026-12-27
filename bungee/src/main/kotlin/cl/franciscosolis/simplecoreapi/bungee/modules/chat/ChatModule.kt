package cl.franciscosolis.simplecoreapi.bungee.modules.chat

import cl.franciscosolis.simplecoreapi.bungee.BungeeBootstrap
import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.chat.PendingButtons
import java.util.UUID
import java.util.logging.Level
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import net.md_5.bungee.api.ProxyServer
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.api.chat.ClickEventCustom
import net.md_5.bungee.api.chat.HoverEvent
import net.md_5.bungee.api.chat.TextComponent
import net.md_5.bungee.api.chat.hover.content.Text
import net.md_5.bungee.api.connection.ProxiedPlayer
import net.md_5.bungee.api.event.CustomClickEvent
import net.md_5.bungee.api.event.PlayerDisconnectEvent
import net.md_5.bungee.api.plugin.Listener
import net.md_5.bungee.api.plugin.Plugin
import net.md_5.bungee.event.EventHandler

/** A button of a chat message: [label] is what is shown, [hover] appears over it. */
public class ChatButton(
    public val label: BaseComponent,
    public val hover: BaseComponent? = null,
    public val action: (player: ProxiedPlayer) -> Unit,
)

/**
 * Chat messages with clickable buttons, a dialog that lives in the chat.
 *
 * ```kotlin
 * requireModule<ChatModule>().send(
 *     plugin, player, TextComponent("Delete your home?"),
 *     listOf(ChatButton(TextComponent("[Yes]")) { deleteHome(it) }, ChatButton(TextComponent("[No]")) { }),
 * )
 * ```
 *
 * Only the player who received the message can click it, one button and once, before `timeout`.
 * Unlike a dialog, several messages can wait at the same time. Callbacks never run after the player
 * leaves or the plugin is disabled.
 *
 * A button clicked after the message was used or expired answers with `expiredMessage`; pass `null`
 * to stay silent.
 */
public class ChatModule : Module {

    private val pending = PendingButtons<(ProxiedPlayer) -> Unit>()

    private val listener = Clicks()

    /** Public, as BungeeCord calls listeners by reflection. */
    public inner class Clicks internal constructor() : Listener {
        @EventHandler
        public fun onClick(event: CustomClickEvent) {
            val action = take(event.player.uniqueId, event.id) ?: return
            // Ours: the server behind must not get it. Unknown ids pass through, they may be its own.
            event.isCancelled = true
            runCatching { action(event.player) }.onFailure {
                ProxyServer.getInstance().logger.log(Level.SEVERE, "Chat button failed", it)
            }
        }

        @EventHandler
        public fun onQuit(event: PlayerDisconnectEvent) {
            pending.discardPlayer(event.player.uniqueId)
        }
    }

    override fun onEnable() {
        ProxyServer.getInstance().pluginManager.registerListener(BungeeBootstrap.instance, listener)
    }

    /** Sends [message] to [player] followed by the [buttons]. Can be called from any thread. */
    public fun send(
        plugin: Plugin,
        player: ProxiedPlayer,
        message: BaseComponent,
        buttons: List<ChatButton>,
        timeout: Duration = 5.minutes,
        expiredMessage: BaseComponent? = TextComponent("§cThis button no longer works"),
    ) {
        require(buttons.isNotEmpty()) { "A chat message needs at least one button" }
        val id = pending.register(plugin, player.uniqueId, timeout, buttons.map { it.action }, expiredMessage?.let { notice -> { to: ProxiedPlayer -> to.sendMessage(notice) } })
        val text = TextComponent()
        text.addExtra(message)
        buttons.forEachIndexed { index, button ->
            val label = button.label.duplicate()
            label.clickEvent = ClickEventCustom("$PREFIX$id/$index", null)
            button.hover?.let { label.hoverEvent = HoverEvent(HoverEvent.Action.SHOW_TEXT, Text(arrayOf(it))) }
            text.addExtra(" ")
            text.addExtra(label)
        }
        player.sendMessage(text)
    }

    override fun onOwnerDisable(owner: Any) {
        pending.discardOwner(owner)
    }

    override fun onDisable() {
        pending.clear()
        ProxyServer.getInstance().pluginManager.unregisterListener(listener)
    }

    /** "simplecoreapi:chat/<uuid>/<index>", all of it written by the client. */
    private fun take(player: UUID, id: String): ((ProxiedPlayer) -> Unit)? {
        if (!id.startsWith(PREFIX)) return null
        val parts = id.removePrefix(PREFIX).split('/')
        if (parts.size != 2) return null
        val message = runCatching { UUID.fromString(parts[0]) }.getOrNull() ?: return null
        return pending.take(player, message, parts[1].toIntOrNull() ?: return null)
    }

    private companion object {
        const val PREFIX = "simplecoreapi:chat/"
    }
}
