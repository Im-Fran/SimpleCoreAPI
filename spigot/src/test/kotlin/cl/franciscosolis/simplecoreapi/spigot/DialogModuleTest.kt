package cl.franciscosolis.simplecoreapi.spigot

import cl.franciscosolis.simplecoreapi.modules.dialog.FormFailure
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.spigot.modules.dialog.DialogModule
import com.google.gson.JsonObject
import net.md_5.bungee.api.dialog.ConfirmationDialog
import net.md_5.bungee.api.dialog.Dialog
import net.md_5.bungee.api.dialog.NoticeDialog
import net.md_5.bungee.api.dialog.action.ActionButton
import net.md_5.bungee.api.dialog.action.CustomClickAction
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerCustomClickEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitScheduler
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

private inline fun <reified T : Any> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
    T::class.java.cast(
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args ->
            when (method.name) {
                "equals" -> self === args[0]
                "hashCode" -> System.identityHashCode(self)
                else -> answer(method.name, args ?: emptyArray())
            }
        },
    )

private val timers = mutableListOf<Pair<Long, Runnable>>()

private val server: Server by lazy {
    val scheduler = fake<BukkitScheduler> { name, args ->
        check(name == "runTaskLater") { name }
        timers += args[2] as Long to args[1] as Runnable
        null
    }
    fake<Server> { name, _ ->
        when (name) {
            "getScheduler" -> scheduler
            "isPrimaryThread" -> true
            "getLogger" -> Logger.getAnonymousLogger()
            else -> "test"
        }
    }.also(Bukkit::setServer)
}

class DialogModuleTest {

    private val shown = mutableListOf<Dialog>()
    private val uuid = UUID.randomUUID()
    private val player = fake<Player> { name, args ->
        when (name) {
            "getUniqueId" -> uuid
            "getName" -> "Fran"
            "isOnline" -> true
            "showDialog" -> { shown += args[0] as Dialog; null }
            else -> error(name)
        }
    }
    private val plugin = fake<Plugin> { name, _ ->
        when (name) {
            "isEnabled" -> true
            "getLogger" -> Logger.getAnonymousLogger()
            else -> error(name)
        }
    }
    private val dialogs = DialogModule()
    private val events = mutableListOf<String>()

    init {
        checkNotNull(server)
        timers.clear()
    }

    private fun form(closeable: Boolean = true, cancel: Boolean = false, failure: Boolean = true) = dialogs.form(
        plugin,
        player,
        "Login",
        listOf(FormField.Text("password", "Password", maxLength = 8)),
        timeout = 5.seconds,
        closeable = closeable,
        onCancel = if (cancel) ({ events += "cancel" }) else null,
        onFailure = if (failure) ({ reason: FormFailure -> events += reason.name }) else null,
    ) { events += it.text("password") }

    private fun click(button: ActionButton, password: String? = null) {
        val id = (button.action() as CustomClickAction).id()
        val data = password?.let { JsonObject().apply { addProperty("password", it) } }
        dialogs.listener.onClick(PlayerCustomClickEvent(player, checkNotNull(NamespacedKey.fromString(id)), data))
    }

    private fun confirmation() = assertIs<ConfirmationDialog>(shown.last())

    private fun expire() = timers.forEach { it.second.run() }

    @Test
    fun `a form closes with escape unless told otherwise`() {
        form()
        assertEquals(true, confirmation().base.canCloseWithEscape() ?: true)

        form(closeable = false, cancel = true)
        assertEquals(false, confirmation().base.canCloseWithEscape())
    }

    @Test
    fun `without escape or onCancel the only button submits`() {
        form(closeable = false)

        val dialog = assertIs<NoticeDialog>(shown.last())
        assertEquals(false, dialog.base.canCloseWithEscape())
        click(dialog.action(), "secret")
        assertEquals(listOf("secret"), events)
    }

    @Test
    fun `a forged cancel without a cancel button is an invalid answer`() {
        form(closeable = false)
        val submit = assertIs<NoticeDialog>(shown.last()).action().action() as CustomClickAction
        val forged = submit.id().removeSuffix("/yes") + "/no"

        dialogs.listener.onClick(PlayerCustomClickEvent(player, checkNotNull(NamespacedKey.fromString(forged)), null))

        assertEquals(listOf("INVALID"), events)
    }

    @Test
    fun `cancel calls onCancel and nothing else afterwards`() {
        form(closeable = false, cancel = true)
        val dialog = confirmation()

        click(dialog.no())
        click(dialog.yes(), "secret")
        expire()

        assertEquals(listOf("cancel"), events)
    }

    @Test
    fun `cancel without onCancel ends the form silently`() {
        form()

        click(confirmation().no())
        expire()

        assertEquals(emptyList(), events)
    }

    @Test
    fun `an invalid answer is reported once and does not expire`() {
        form()
        val dialog = confirmation()

        click(dialog.yes(), "far too long")
        click(dialog.yes(), "secret")
        expire()

        assertEquals(listOf("INVALID"), events)
    }

    @Test
    fun `the timeout is reported once and beats later clicks`() {
        form()
        assertEquals(100L, timers.single().first)

        expire()
        expire()
        click(confirmation().yes(), "secret")
        click(confirmation().no())

        assertEquals(listOf("EXPIRED"), events)
    }

    @Test
    fun `a failure can show the form again`() {
        var shows = 0
        fun ask() {
            dialogs.form(plugin, player, "t", emptyList(), onFailure = { if (++shows < 2) ask() }) {}
        }
        ask()

        timers.single().second.run()

        assertEquals(2, shown.size)
        assertEquals(2, timers.size)
    }

    @Test
    fun `nothing is called after the player leaves or the plugin is disabled`() {
        form(cancel = true)
        dialogs.listener.onQuit(PlayerQuitEvent(player, "bye"))
        click(confirmation().yes(), "secret")
        expire()

        form(cancel = true)
        dialogs.onOwnerDisable(plugin)
        click(confirmation().no())
        expire()

        assertEquals(emptyList(), events)
    }

    @Test
    fun `without onFailure there is no timer`() {
        form(failure = false)

        assertEquals(0, timers.size)
        assertNull(events.firstOrNull())
    }
}
