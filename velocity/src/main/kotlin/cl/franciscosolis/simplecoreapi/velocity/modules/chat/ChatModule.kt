package cl.franciscosolis.simplecoreapi.velocity.modules.chat

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.chat.PendingButtons
import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import com.velocitypowered.api.event.EventHandler
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.proxy.Player
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent

/** A button of a chat message: [label] is what is shown, [hover] appears over it. */
public class ChatButton(
    public val label: Component,
    public val hover: Component? = null,
    public val action: (player: Player) -> Unit,
)

/**
 * Chat messages with clickable buttons, a dialog that lives in the chat.
 *
 * ```kotlin
 * requireModule<ChatModule>().send(
 *     plugin, player, Component.text("Delete your home?"),
 *     listOf(ChatButton(Component.text("[Yes]")) { deleteHome(it) }, ChatButton(Component.text("[No]")) { }),
 * )
 * ```
 *
 * Only the player who received the message can click it, one button and once, before `timeout`.
 * Unlike a dialog, several messages can wait at the same time. Callbacks never run after the player
 * leaves or the plugin is disabled.
 *
 * A used or expired button stays in the chat and does nothing: tell the player what happened from
 * the action.
 */
public class ChatModule : Module {

    private val pending = PendingButtons<(Player) -> Unit>()

    private val quitHandler = EventHandler<DisconnectEvent> { event ->
        pending.discardPlayer(event.player.uniqueId)
    }

    override fun onEnable() {
        val self = VelocityBootstrap.instance
        self.server.eventManager.register(self, DisconnectEvent::class.java, quitHandler)
    }

    /** Sends [message] to [player] followed by the [buttons]. Can be called from any thread. */
    public fun send(
        plugin: Any,
        player: Player,
        message: Component,
        buttons: List<ChatButton>,
        timeout: Duration = 5.minutes,
    ) {
        require(buttons.isNotEmpty()) { "A chat message needs at least one button" }
        val id = pending.register(plugin, player.uniqueId, timeout, buttons.map { it.action })
        val options = ClickCallback.Options.builder().uses(1).lifetime(timeout.toJavaDuration()).build()
        val text = Component.text().append(message)
        buttons.forEachIndexed { index, button ->
            var label = button.label.clickEvent(
                ClickEvent.callback({ audience -> click(plugin, audience as? Player, id, index) }, options),
            )
            button.hover?.let { label = label.hoverEvent(HoverEvent.showText(it)) }
            text.append(Component.space(), label)
        }
        player.sendMessage(text.build())
    }

    override fun onOwnerDisable(owner: Any) {
        pending.discardOwner(owner)
    }

    override fun onDisable() {
        pending.clear()
        val self = VelocityBootstrap.instance
        self.server.eventManager.unregister(self, quitHandler)
    }

    private fun click(plugin: Any, player: Player?, id: UUID, index: Int) {
        if (player == null) return
        val action = pending.take(player.uniqueId, id, index) ?: return
        runCatching { action(player) }.onFailure {
            Logger.getLogger("SimpleCoreAPI").log(Level.SEVERE, "Chat button of $plugin failed", it)
        }
    }
}
