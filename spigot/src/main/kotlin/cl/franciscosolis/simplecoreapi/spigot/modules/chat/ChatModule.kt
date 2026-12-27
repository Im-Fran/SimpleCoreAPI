package cl.franciscosolis.simplecoreapi.spigot.modules.chat

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.chat.PendingButtons
import cl.franciscosolis.simplecoreapi.spigot.SpigotBootstrap
import java.util.UUID
import java.util.logging.Level
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.api.chat.ClickEventCustom
import net.md_5.bungee.api.chat.HoverEvent
import net.md_5.bungee.api.chat.TextComponent
import net.md_5.bungee.api.chat.hover.content.Text
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCustomClickEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

/** A button of a chat message: [label] is what is shown, [hover] appears over it. */
public class ChatButton(
    public val label: BaseComponent,
    public val hover: BaseComponent? = null,
    public val action: (player: Player) -> Unit,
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

    private class Handler(val plugin: Plugin, val action: (Player) -> Unit)

    private val pending = PendingButtons<Handler>()

    private val listener = object : Listener {
        @EventHandler
        fun onClick(event: PlayerCustomClickEvent) {
            val player = event.player
            val handler = take(player.uniqueId, event.id.toString()) ?: return
            Bukkit.getScheduler().runTask(SpigotBootstrap.instance, Runnable { run(player, handler) })
        }

        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            pending.discardPlayer(event.player.uniqueId)
        }
    }

    override fun onEnable() {
        Bukkit.getPluginManager().registerEvents(listener, SpigotBootstrap.instance)
    }

    /** Sends [message] to [player] followed by the [buttons]. Can be called from any thread. */
    public fun send(
        plugin: Plugin,
        player: Player,
        message: BaseComponent,
        buttons: List<ChatButton>,
        timeout: Duration = 5.minutes,
        expiredMessage: BaseComponent? = TextComponent("§cThis button no longer works"),
    ) {
        require(buttons.isNotEmpty()) { "A chat message needs at least one button" }
        val id = pending.register(plugin, player.uniqueId, timeout, buttons.map { Handler(plugin, it.action) }, expiredMessage?.let { notice ->
            Handler(plugin) { it.spigot().sendMessage(notice) }
        })
        val text = TextComponent()
        text.addExtra(message)
        buttons.forEachIndexed { index, button ->
            val label = button.label.duplicate()
            label.clickEvent = ClickEventCustom("$PREFIX$id/$index", null)
            button.hover?.let { label.hoverEvent = HoverEvent(HoverEvent.Action.SHOW_TEXT, Text(arrayOf(it))) }
            text.addExtra(" ")
            text.addExtra(label)
        }
        player.spigot().sendMessage(text)
    }

    override fun onOwnerDisable(owner: Any) {
        pending.discardOwner(owner)
    }

    override fun onDisable() {
        pending.clear()
        HandlerList.unregisterAll(listener)
    }

    /** "simplecoreapi:chat/<uuid>/<index>", all of it written by the client. */
    private fun take(player: UUID, id: String): Handler? {
        if (!id.startsWith(PREFIX)) return null
        val parts = id.removePrefix(PREFIX).split('/')
        if (parts.size != 2) return null
        val message = runCatching { UUID.fromString(parts[0]) }.getOrNull() ?: return null
        return pending.take(player, message, parts[1].toIntOrNull() ?: return null)
    }

    private fun run(player: Player, handler: Handler) {
        if (!handler.plugin.isEnabled || !player.isOnline) return
        runCatching { handler.action(player) }.onFailure {
            handler.plugin.logger.log(Level.SEVERE, "Chat button failed", it)
        }
    }

    private companion object {
        const val PREFIX = "simplecoreapi:chat/"
    }
}
