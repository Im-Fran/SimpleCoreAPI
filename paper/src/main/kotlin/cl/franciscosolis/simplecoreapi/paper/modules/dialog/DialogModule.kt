// The Dialog API of Paper is experimental. Everything that touches it stays in this file.
@file:Suppress("UnstableApiUsage")

package cl.franciscosolis.simplecoreapi.paper.modules.dialog

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.dialog.FormFailure
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.modules.dialog.FormValues
import cl.franciscosolis.simplecoreapi.modules.dialog.PendingResponses
import cl.franciscosolis.simplecoreapi.paper.hostPlugin
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.dialog.DialogResponseView
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.logging.Level
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

/**
 * Native client dialogs on Paper: notices, confirmations and forms.
 *
 * ```kotlin
 * val dialogs = requireModule<DialogModule>()
 * dialogs.form(plugin, player, Component.text("New home"), listOf(FormField.Text("name", Component.text("Name")))) {
 *     createHome(player, it.text("name"))
 * }
 * ```
 *
 * What the client sends back is not trusted: it only counts if it comes from the player the dialog
 * was shown to, once, before `timeout`, and with every value valid. Anything else is dropped.
 * Callbacks run on the thread of the player, and never after the player leaves or the plugin is
 * disabled. Closing a form with Escape triggers no callback by itself. In a confirmation, Escape
 * counts as the no button, so the callback receives `false`: never treat `false` as an explicit refusal that does
 * something destructive.
 *
 * Every function can be called from any thread.
 */
public class DialogModule : Module {

    private val pending = PendingResponses<(choice: Int, view: DialogResponseView) -> Unit>()

    private val listener = object : Listener {
        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            pending.discardPlayer(event.player.uniqueId)
        }
    }

    override fun onEnable() {
        Bukkit.getPluginManager().registerEvents(listener, hostPlugin())
    }

    /** A text with a button that closes it. */
    public fun notice(
        plugin: Plugin,
        player: Player,
        title: Component,
        body: Component,
        button: Component = Component.translatable("gui.ok"),
    ) {
        val dialog = dialog(title, body, emptyList(), DialogType.notice(ActionButton.builder(button).build()))
        onPlayer(plugin, player) { player.showDialog(dialog) }
    }

    /** A yes or no question. [callback] receives `true` for [yes]. */
    public fun confirm(
        plugin: Plugin,
        player: Player,
        title: Component,
        body: Component,
        yes: Component = Component.translatable("gui.yes"),
        no: Component = Component.translatable("gui.no"),
        timeout: Duration = 5.minutes,
        callback: (Boolean) -> Unit,
    ) {
        val id = pending.register(plugin, player.uniqueId, timeout) { choice, _ -> callback(choice == YES) }
        val type = DialogType.confirmation(
            button(yes, plugin, id, YES, timeout),
            button(no, plugin, id, NO, timeout),
        )
        val dialog = dialog(title, body, emptyList(), type)
        onPlayer(plugin, player) { player.showDialog(dialog) }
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
        title: Component,
        fields: List<FormField<Component>>,
        body: Component? = null,
        submit: Component = Component.translatable("gui.done"),
        cancel: Component = Component.translatable("gui.cancel"),
        timeout: Duration = 5.minutes,
        closeable: Boolean = true,
        onCancel: (() -> Unit)? = null,
        onFailure: ((FormFailure) -> Unit)? = null,
        callback: (FormValues) -> Unit,
    ) {
        require(fields.map { it.key }.toSet().size == fields.size) { "Duplicate field key" }
        val copy = fields.toList()
        val answer: (Int, DialogResponseView) -> Unit = { choice, view ->
            if (choice == NO) {
                onCancel?.invoke()
            } else {
                val values = FormValues.parse(copy) { field ->
                    when (field) {
                        is FormField.Text, is FormField.Option -> view.getText(field.key)
                        is FormField.Toggle -> view.getBoolean(field.key)
                        is FormField.Range -> view.getFloat(field.key)
                    }
                }
                if (values != null) {
                    callback(values)
                } else {
                    plugin.logger.fine("Invalid form answer from ${player.name}")
                    onFailure?.invoke(FormFailure.INVALID)
                }
            }
        }
        val id = if (onFailure == null) {
            pending.register(plugin, player.uniqueId, timeout, answer)
        } else {
            pending.registerTimed(plugin, player.uniqueId, timeout, answer)
        }
        val submitButton = button(submit, plugin, id, YES, timeout)
        val type = if (closeable || onCancel != null) {
            DialogType.confirmation(submitButton, button(cancel, plugin, id, NO, timeout))
        } else {
            DialogType.notice(submitButton)
        }
        val dialog = dialog(title, body, copy.map(::input), type, closeable)
        onPlayer(plugin, player) { player.showDialog(dialog) }
        if (onFailure != null) expireLater(plugin, player, id, timeout) { onFailure(FormFailure.EXPIRED) }
    }

    override fun onOwnerDisable(owner: Any) {
        pending.discardOwner(owner)
    }

    override fun onDisable() {
        pending.clear()
        HandlerList.unregisterAll(listener)
    }

    private fun button(label: Component, plugin: Plugin, id: UUID, choice: Int, timeout: Duration): ActionButton {
        val options = ClickCallback.Options.builder().uses(1).lifetime(timeout.toJavaDuration()).build()
        val action = DialogAction.customClick({ view, audience ->
            val player = audience as? Player ?: return@customClick
            val handler = pending.take(player.uniqueId, id) ?: return@customClick
            onPlayer(plugin, player) { safely(plugin) { handler(choice, view) } }
        }, options)
        return ActionButton.builder(label).action(action).build()
    }

    private fun expireLater(plugin: Plugin, player: Player, id: UUID, timeout: Duration, expired: () -> Unit) {
        player.scheduler.runDelayed(
            hostPlugin(),
            {
                if (pending.expire(player.uniqueId, id) != null) onPlayer(plugin, player) { safely(plugin, expired) }
            },
            null,
            ((timeout.inWholeMilliseconds + MILLIS_PER_TICK - 1) / MILLIS_PER_TICK).coerceAtLeast(1),
        )
    }

    private fun safely(plugin: Plugin, callback: () -> Unit) {
        runCatching(callback).onFailure { plugin.logger.log(Level.SEVERE, "Dialog callback failed", it) }
    }

    private fun dialog(
        title: Component,
        body: Component?,
        inputs: List<DialogInput>,
        type: DialogType,
        closeable: Boolean = true,
    ): Dialog =
        Dialog.create { factory ->
            factory.empty()
                .base(
                    DialogBase.builder(title)
                        .pause(false)
                        .canCloseWithEscape(closeable)
                        .body(listOfNotNull(body?.let { DialogBody.plainMessage(it) }))
                        .inputs(inputs)
                        .build(),
                )
                .type(type)
        }

    private fun input(field: FormField<Component>): DialogInput = when (field) {
        is FormField.Text ->
            DialogInput.text(field.key, field.label).initial(field.initial).maxLength(field.maxLength).build()
        is FormField.Toggle -> DialogInput.bool(field.key, field.label).initial(field.initial).build()
        is FormField.Range ->
            DialogInput.numberRange(field.key, field.label, field.min, field.max)
                .initial(field.initial)
                .step(field.step)
                .build()
        is FormField.Option -> DialogInput.singleOption(
            field.key,
            field.label,
            field.options.map {
                SingleOptionDialogInput.OptionEntry.create(it.id, it.label, it.id == field.initial)
            },
        ).build()
    }

    /** Runs [action] on the thread of [player]: right away if already there. */
    private fun onPlayer(plugin: Plugin, player: Player, action: () -> Unit) {
        val guarded = { if (plugin.isEnabled && player.isOnline) action() }
        if (Bukkit.isOwnedByCurrentRegion(player)) {
            guarded()
        } else {
            player.scheduler.run(hostPlugin(), { guarded() }, null)
        }
    }

    private companion object {
        const val YES = 0
        const val NO = 1
        const val MILLIS_PER_TICK = 50L
    }
}
