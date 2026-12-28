package cl.franciscosolis.simplecoreapi.spigot.modules.dialog

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.dialog.FormFailure
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.modules.dialog.FormValues
import cl.franciscosolis.simplecoreapi.modules.dialog.PendingResponses
import cl.franciscosolis.simplecoreapi.spigot.SpigotBootstrap
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.api.chat.TextComponent
import net.md_5.bungee.api.chat.TranslatableComponent
import net.md_5.bungee.api.dialog.ConfirmationDialog
import net.md_5.bungee.api.dialog.Dialog
import net.md_5.bungee.api.dialog.DialogBase
import net.md_5.bungee.api.dialog.NoticeDialog
import net.md_5.bungee.api.dialog.action.ActionButton
import net.md_5.bungee.api.dialog.action.CustomClickAction
import net.md_5.bungee.api.dialog.body.PlainMessageBody
import net.md_5.bungee.api.dialog.input.BooleanInput
import net.md_5.bungee.api.dialog.input.DialogInput
import net.md_5.bungee.api.dialog.input.InputOption
import net.md_5.bungee.api.dialog.input.NumberRangeInput
import net.md_5.bungee.api.dialog.input.SingleOptionInput
import net.md_5.bungee.api.dialog.input.TextInput
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCustomClickEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.logging.Level
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Native client dialogs on Spigot: notices, confirmations and forms. Texts are legacy strings, with
 * `§` color codes already applied.
 *
 * ```kotlin
 * val dialogs = requireModule<DialogModule>()
 * dialogs.form(plugin, player, "New home", listOf(FormField.Text("name", "Name"))) {
 *     createHome(player, it.text("name"))
 * }
 * ```
 *
 * What the client sends back is not trusted: it only counts if it comes from the player the dialog
 * was shown to, once, before `timeout`, and with every value valid. Anything else is dropped.
 * Callbacks run on the main thread, and never after the player leaves or the plugin is disabled.
 * Closing a form with Escape triggers no callback by itself. In a confirmation, Escape counts as the no button,
 * so the callback receives `false`: never treat `false` as an explicit refusal that does something
 * destructive.
 *
 * Every function can be called from any thread.
 */
public class DialogModule : Module {

    private class Handler(val plugin: Plugin, val answer: (choice: String, data: JsonElement?) -> Unit)

    private val pending = PendingResponses<Handler>()

    internal val listener = Clicks()

    internal inner class Clicks : Listener {
        @EventHandler
        fun onClick(event: PlayerCustomClickEvent) {
            if (event.id.namespace != NAMESPACE) return
            // "dialog/<uuid>/<choice>", all of it written by the client.
            val parts = event.id.key.split('/')
            if (parts.size != 3 || parts[0] != "dialog") return
            val id = runCatching { UUID.fromString(parts[1]) }.getOrNull() ?: return
            val player = event.player
            val handler = pending.take(player.uniqueId, id) ?: return
            val data = event.data
            onMainThread(handler.plugin, player) { safely(handler.plugin) { handler.answer(parts[2], data) } }
        }

        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            pending.discardPlayer(event.player.uniqueId)
        }
    }

    override fun onEnable() {
        Bukkit.getPluginManager().registerEvents(listener, SpigotBootstrap.instance)
    }

    /** A text with a button that closes it. */
    public fun notice(plugin: Plugin, player: Player, title: String, body: String, button: String? = null) {
        val dialog = NoticeDialog(base(title, body))
        if (button != null) dialog.action(ActionButton(text(button), closeAction()))
        show(plugin, player, dialog)
    }

    /** A yes or no question. [callback] receives `true` for [yes]. */
    public fun confirm(
        plugin: Plugin,
        player: Player,
        title: String,
        body: String,
        yes: String? = null,
        no: String? = null,
        timeout: Duration = 5.minutes,
        callback: (Boolean) -> Unit,
    ) {
        val id = pending.register(
            plugin,
            player.uniqueId,
            timeout,
            Handler(plugin) { choice, _ ->
                if (choice == YES || choice == NO) callback(choice == YES)
            },
        )
        val dialog = ConfirmationDialog(base(title, body))
            .yes(ActionButton(label(yes, "gui.yes"), action(id, YES)))
            .no(ActionButton(label(no, "gui.no"), action(id, NO)))
        show(plugin, player, dialog)
    }

    /**
     * A form. [callback] receives the values when [submit] is pressed. [cancel] closes it and calls
     * [onCancel]. [onFailure] is called if the answer is invalid or [timeout] passes without one, so
     * the form can be shown again.
     *
     * With [closeable] `false` Escape does not close it, and without [onCancel] there is no [cancel]
     * button: the only way out is to submit. Another dialog or an inventory still replaces it. Pass
     * [onFailure] too, as the client closes the form even when its answer turns out invalid.
     *
     * Only one of [callback], [onCancel] and [onFailure] is ever called. Escape on a closeable form
     * is not reported by the client, so it ends up as [FormFailure.EXPIRED].
     */
    public fun form(
        plugin: Plugin,
        player: Player,
        title: String,
        fields: List<FormField<String>>,
        body: String? = null,
        submit: String? = null,
        cancel: String? = null,
        timeout: Duration = 5.minutes,
        closeable: Boolean = true,
        onCancel: (() -> Unit)? = null,
        onFailure: ((FormFailure) -> Unit)? = null,
        callback: (FormValues) -> Unit,
    ) {
        require(fields.map { it.key }.toSet().size == fields.size) { "Duplicate field key" }
        val copy = fields.toList()
        val cancellable = closeable || onCancel != null
        // The client writes the choice: "no" only counts if that button was offered.
        val handler = Handler(plugin) { choice, data ->
            if (choice == NO && cancellable) {
                onCancel?.invoke()
            } else {
                val received = data as? JsonObject
                val values = if (choice == YES) FormValues.parse(copy) { primitive(received?.get(it.key)) } else null
                if (values != null) {
                    callback(values)
                } else {
                    plugin.logger.fine("Invalid form answer from ${player.name}")
                    onFailure?.invoke(FormFailure.INVALID)
                }
            }
        }
        val id = if (onFailure == null) {
            pending.register(plugin, player.uniqueId, timeout, handler)
        } else {
            pending.registerTimed(plugin, player.uniqueId, timeout, handler)
        }
        val base = base(title, body).inputs(copy.map(::input)).canCloseWithEscape(closeable)
        val submitButton = ActionButton(label(submit, "gui.done"), action(id, YES))
        val dialog = if (cancellable) {
            ConfirmationDialog(base)
                .yes(submitButton)
                .no(ActionButton(label(cancel, "gui.cancel"), action(id, NO)))
        } else {
            NoticeDialog(base, submitButton)
        }
        show(plugin, player, dialog)
        if (onFailure != null) expireLater(plugin, player, id, timeout) { onFailure(FormFailure.EXPIRED) }
    }

    override fun onOwnerDisable(owner: Any) {
        pending.discardOwner(owner)
    }

    override fun onDisable() {
        pending.clear()
        HandlerList.unregisterAll(listener)
    }

    // The task belongs to the caller: the server cancels it if that plugin is disabled.
    private fun expireLater(plugin: Plugin, player: Player, id: UUID, timeout: Duration, expired: () -> Unit) {
        if (!plugin.isEnabled) return
        val ticks = ((timeout.inWholeMilliseconds + MILLIS_PER_TICK - 1) / MILLIS_PER_TICK).coerceAtLeast(1)
        Bukkit.getScheduler().runTaskLater(
            plugin,
            Runnable {
                if (pending.expire(player.uniqueId, id) != null) {
                    onMainThread(plugin, player) { safely(plugin, expired) }
                }
            },
            ticks,
        )
    }

    private fun safely(plugin: Plugin, callback: () -> Unit) {
        runCatching(callback).onFailure { plugin.logger.log(Level.SEVERE, "Dialog callback failed", it) }
    }

    private fun base(title: String, body: String?): DialogBase {
        val base = DialogBase(text(title)).pause(false)
        if (body != null) base.body(listOf(PlainMessageBody(text(body))))
        return base
    }

    private fun input(field: FormField<String>): DialogInput = when (field) {
        is FormField.Text ->
            TextInput(field.key, text(field.label)).initial(field.initial).maxLength(field.maxLength)
        is FormField.Toggle -> BooleanInput(field.key, text(field.label)).initial(field.initial)
        is FormField.Range ->
            NumberRangeInput(field.key, text(field.label), field.min, field.max)
                .initial(field.initial)
                .step(field.step)
        is FormField.Option -> SingleOptionInput(
            field.key,
            text(field.label),
            *field.options.map { InputOption(it.id, text(it.label), it.id == field.initial) }.toTypedArray(),
        )
    }

    private fun primitive(element: JsonElement?): Any? {
        val value = element as? JsonPrimitive ?: return null
        return when {
            value.isBoolean -> value.asBoolean
            value.isNumber -> value.asNumber
            else -> value.asString
        }
    }

    private fun action(id: UUID, choice: String) = CustomClickAction("$NAMESPACE:dialog/$id/$choice")

    /** Buttons must carry an action: this one is routed nowhere, the client just closes the dialog. */
    private fun closeAction() = CustomClickAction("$NAMESPACE:close")

    private fun text(text: String): BaseComponent = TextComponent.fromLegacy(text)

    private fun label(text: String?, translationKey: String): BaseComponent =
        if (text == null) TranslatableComponent(translationKey) else text(text)

    private fun show(plugin: Plugin, player: Player, dialog: Dialog) {
        onMainThread(plugin, player) { player.showDialog(dialog) }
    }

    /** Runs [action] on the main thread: right away if already there. */
    private fun onMainThread(plugin: Plugin, player: Player, action: () -> Unit) {
        val guarded = Runnable { if (plugin.isEnabled && player.isOnline) action() }
        if (Bukkit.isPrimaryThread()) {
            guarded.run()
        } else {
            Bukkit.getScheduler().runTask(SpigotBootstrap.instance, guarded)
        }
    }

    private companion object {
        const val NAMESPACE = "simplecoreapi"
        const val YES = "yes"
        const val NO = "no"
        const val MILLIS_PER_TICK = 50L
    }
}
