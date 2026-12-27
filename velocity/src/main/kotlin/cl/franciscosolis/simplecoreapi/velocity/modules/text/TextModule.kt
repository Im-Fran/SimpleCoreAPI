package cl.franciscosolis.simplecoreapi.velocity.modules.text

import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import cl.franciscosolis.simplecoreapi.velocity.modules.translations.locale
import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.modules.translations.replacePlaceholders
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.event.EventHandler
import com.velocitypowered.api.event.connection.DisconnectEvent
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.title.Title
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * MiniMessage texts, messages, titles, action bars and boss bars.
 *
 * ```kotlin
 * val text = requireModule<TextModule>()
 * text.send(player, text.parse("<green>Hello <name>", mapOf("name" to input)))
 * text.send(player, text.translate(translations, player, "welcome", mapOf("name" to input)))
 * ```
 *
 * Placeholder values are inserted as plain text: tags in them are never interpreted, so they may
 * safely come from a player.
 */
public class TextModule : Module {

    private val bars = ConcurrentHashMap.newKeySet<TextBossBar>()

    /**
     * Parses the MiniMessage [text], replacing each `<name>` with its value from [placeholders].
     * Names must be lowercase letters, digits, `_` or `-`.
     */
    public fun parse(text: String, placeholders: Map<String, String> = emptyMap()): Component =
        deserialize(text, placeholders.map { (name, value) -> unparsed(name, value) })

    /**
     * The translation of [key] in the language of [viewer], parsed as MiniMessage. Translations
     * write placeholders as `{name}`. They are not replaced inside tag arguments such as
     * `<click:run_command:...>`.
     */
    public fun translate(
        translations: Translations,
        viewer: CommandSource,
        key: String,
        placeholders: Map<String, String> = emptyMap(),
    ): Component {
        val resolvers = mutableListOf<TagResolver>()
        // Each {name} becomes a tag of our own, so any name works and no value touches the text.
        val template = replacePlaceholders(translations.get(key, translations.locale(viewer))) { name ->
            placeholders[name]?.let {
                val tag = "sc_placeholder_${resolvers.size}"
                resolvers += unparsed(tag, it)
                "<$tag>"
            }
        }
        return deserialize(template, resolvers)
    }

    public fun send(audience: Audience, message: Component) {
        audience.sendMessage(message)
    }

    public fun actionBar(audience: Audience, message: Component) {
        audience.sendActionBar(message)
    }

    public fun title(
        audience: Audience,
        title: Component,
        subtitle: Component = Component.empty(),
        fadeIn: Duration = 500.milliseconds,
        stay: Duration = 3500.milliseconds,
        fadeOut: Duration = 1.seconds,
    ) {
        require(listOf(fadeIn, stay, fadeOut).all { !it.isNegative() && it.isFinite() }) { "Invalid title times" }
        val times = Title.Times.times(fadeIn.toJavaDuration(), stay.toJavaDuration(), fadeOut.toJavaDuration())
        audience.showTitle(Title.title(title, subtitle, times))
    }

    /**
     * Shows a boss bar to [audience] until [TextBossBar.hide] is called or [plugin] is disabled.
     * When [audience] is a player, it is also removed as soon as they disconnect; the bar of a composite
     * audience, such as the whole proxy, stays. [progress] goes from 0 to 1.
     */
    public fun bossBar(
        plugin: Any,
        audience: Audience,
        text: Component,
        progress: Float = 1f,
        color: BossBar.Color = BossBar.Color.PURPLE,
        overlay: BossBar.Overlay = BossBar.Overlay.PROGRESS,
    ): TextBossBar {
        val bar = TextBossBar(plugin, audience, BossBar.bossBar(text, progress, color, overlay), bars::remove)
        bars += bar
        audience.showBossBar(bar.native)
        return bar
    }

    /** The boss bars [plugin] has on screen. */
    public fun bossBars(plugin: Any): List<TextBossBar> = bars.filter { it.owner === plugin }

    private val quitHandler = EventHandler<DisconnectEvent> { event ->
        bars.filter { it.audience == event.player }.forEach(TextBossBar::hide)
    }

    override fun onEnable() {
        val self = VelocityBootstrap.instance
        self.server.eventManager.register(self, DisconnectEvent::class.java, quitHandler)
    }

    override fun onOwnerDisable(owner: Any) {
        bars.filter { it.owner === owner }.forEach(TextBossBar::hide)
    }

    override fun onDisable() {
        val self = VelocityBootstrap.instance
        self.server.eventManager.unregister(self, quitHandler)
        bars.toList().forEach(TextBossBar::hide)
    }

    private fun unparsed(name: String, value: String): TagResolver =
        Placeholder.unparsed(name, value.replace("§", ""))

    private fun deserialize(text: String, resolvers: List<TagResolver>): Component =
        MiniMessage.miniMessage().deserialize(text, TagResolver.resolver(resolvers))
}

/** A boss bar created by [TextModule.bossBar]. */
public class TextBossBar internal constructor(
    internal val owner: Any,
    internal val audience: Audience,
    internal val native: BossBar,
    private val onHide: (TextBossBar) -> Unit,
) {

    public var text: Component
        get() = native.name()
        set(value) {
            native.name(value)
        }

    /** From 0 to 1. */
    public var progress: Float
        get() = native.progress()
        set(value) {
            native.progress(value)
        }

    /** Removes the bar from the screen. It cannot be shown again. */
    public fun hide() {
        audience.hideBossBar(native)
        onHide(this)
    }
}
