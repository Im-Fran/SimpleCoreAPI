package cl.franciscosolis.simplecoreapi.bungee.modules.text

import cl.franciscosolis.simplecoreapi.bungee.modules.translations.locale
import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.text.legacyText
import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.CommandSender
import net.md_5.bungee.api.ProxyServer
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.api.chat.TextComponent
import net.md_5.bungee.api.connection.ProxiedPlayer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Colored texts, messages, titles and action bars. BungeeCord has no MiniMessage: texts use `&`
 * codes, `&#rrggbb` colors and `{name}` placeholders. It has no boss bar API either.
 *
 * ```kotlin
 * val text = requireModule<TextModule>()
 * text.send(player, text.parse("&aHello {name}", mapOf("name" to input)))
 * text.send(player, text.translate(translations, player, "welcome", mapOf("name" to input)))
 * ```
 *
 * Placeholder values are inserted as plain text: color codes in them are never interpreted, so they
 * may safely come from a player. URLs are shown as text, not as links.
 */
public class TextModule : Module {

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
        sender.sendMessage(message)
    }

    public fun actionBar(player: ProxiedPlayer, message: BaseComponent) {
        player.sendMessage(ChatMessageType.ACTION_BAR, message)
    }

    public fun title(
        player: ProxiedPlayer,
        title: BaseComponent,
        subtitle: BaseComponent = TextComponent(""),
        fadeIn: Duration = 500.milliseconds,
        stay: Duration = 3500.milliseconds,
        fadeOut: Duration = 1.seconds,
    ) {
        ProxyServer.getInstance().createTitle()
            .title(title)
            .subTitle(subtitle)
            .fadeIn(ticks(fadeIn))
            .stay(ticks(stay))
            .fadeOut(ticks(fadeOut))
            .send(player)
    }

    private fun ticks(duration: Duration): Int {
        require(!duration.isNegative() && duration.isFinite()) { "Invalid duration: $duration" }
        return ((duration.inWholeMilliseconds + 49) / 50).toInt()
    }
}
