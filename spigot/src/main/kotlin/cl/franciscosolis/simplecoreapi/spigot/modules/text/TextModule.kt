package cl.franciscosolis.simplecoreapi.spigot.modules.text

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.text.legacyText
import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.spigot.modules.translations.locale
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.api.chat.TextComponent
import org.bukkit.Bukkit
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Colored texts, messages, titles, action bars and boss bars. Spigot has no MiniMessage: texts use
 * `&` codes, `&#rrggbb` colors and `{name}` placeholders.
 *
 * ```kotlin
 * val text = requireModule<TextModule>()
 * text.send(player, text.parse("&aHello {name}", mapOf("name" to input)))
 * text.send(player, text.translate(translations, player, "welcome", mapOf("name" to input)))
 * ```
 *
 * Placeholder values are inserted as plain text: color codes in them are never interpreted, so they
 * may safely come from a player. URLs are shown as text, not as links. Call it from the main thread.
 */
public class TextModule : Module {

    private val bars = ConcurrentHashMap.newKeySet<TextBossBar>()

    /** Parses [text], replacing each `{name}` with its value from [placeholders]. */
    public fun parse(text: String, placeholders: Map<String, String> = emptyMap()): BaseComponent =
        TextComponent.fromLegacy(legacyText(text, placeholders)).also(::unlink)

    // fromLegacy turns anything that looks like a URL into a link, player values included.
    private fun unlink(component: BaseComponent) {
        component.clickEvent = null
        component.extra?.forEach(::unlink)
    }

    /** The translation of [key] in the language of [viewer], parsed like [parse]. */
    public fun translate(
        translations: Translations,
        viewer: CommandSender,
        key: String,
        placeholders: Map<String, String> = emptyMap(),
    ): BaseComponent = parse(translations.get(key, translations.locale(viewer)), placeholders)

    public fun send(sender: CommandSender, message: BaseComponent) {
        sender.spigot().sendMessage(message)
    }

    public fun actionBar(player: Player, message: BaseComponent) {
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, message)
    }

    public fun title(
        player: Player,
        title: BaseComponent,
        subtitle: BaseComponent = TextComponent(""),
        fadeIn: Duration = 500.milliseconds,
        stay: Duration = 3500.milliseconds,
        fadeOut: Duration = 1.seconds,
    ) {
        player.sendTitle(title.toLegacyText(), subtitle.toLegacyText(), ticks(fadeIn), ticks(stay), ticks(fadeOut))
    }

    /**
     * Shows a boss bar to [player] until [TextBossBar.hide] is called, [plugin] is disabled or
     * the player leaves. [progress] goes from 0 to 1.
     */
    public fun bossBar(
        plugin: Plugin,
        player: Player,
        text: BaseComponent,
        progress: Double = 1.0,
        color: BarColor = BarColor.PURPLE,
        style: BarStyle = BarStyle.SOLID,
    ): TextBossBar {
        val native = Bukkit.createBossBar(text.toLegacyText(), color, style)
        val bar = TextBossBar(plugin, player, native, text, bars::remove)
        bar.progress = progress
        native.addPlayer(player)
        bars += bar
        return bar
    }

    /** The boss bars [plugin] has on screen. */
    public fun bossBars(plugin: Plugin): List<TextBossBar> = bars.filter { it.owner === plugin }

    private val quitListener = object : Listener {
        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            bars.filter { it.player == event.player }.forEach(TextBossBar::hide)
        }
    }

    override fun onEnable() {
        // By name, so it is the bootstrap on a server and any stand-in on a mocked one.
        val self = checkNotNull(Bukkit.getPluginManager().getPlugin("SimpleCoreAPI"))
        Bukkit.getPluginManager().registerEvents(quitListener, self)
    }

    override fun onOwnerDisable(owner: Any) {
        bars.filter { it.owner === owner }.forEach(TextBossBar::hide)
    }

    override fun onDisable() {
        HandlerList.unregisterAll(quitListener)
        bars.toList().forEach(TextBossBar::hide)
    }

    private fun ticks(duration: Duration): Int {
        require(!duration.isNegative() && duration.isFinite()) { "Invalid duration: $duration" }
        return ((duration.inWholeMilliseconds + 49) / 50).toInt()
    }
}

/** A boss bar created by [TextModule.bossBar]. */
public class TextBossBar internal constructor(
    internal val owner: Plugin,
    internal val player: Player,
    private val native: BossBar,
    text: BaseComponent,
    private val onHide: (TextBossBar) -> Unit,
) {

    public var text: BaseComponent = text
        set(value) {
            field = value
            native.setTitle(value.toLegacyText())
        }

    /** From 0 to 1. */
    public var progress: Double
        get() = native.progress
        set(value) {
            native.progress = value
        }

    /** Removes the bar from the screen. It cannot be shown again. */
    public fun hide() {
        native.removeAll()
        onHide(this)
    }
}
