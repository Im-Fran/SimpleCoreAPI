package cl.franciscosolis.simplecoreapi.spigot.modules.translations

import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.File
import java.util.Locale

/** Opens the translations in the `lang` folder of [plugin]. See [TranslationsModule.open]. */
public fun TranslationsModule.open(
    plugin: Plugin,
    defaults: Map<Locale, Map<String, String>> = emptyMap(),
    defaultLocale: Locale = Locale.ENGLISH,
): Translations = open(File(plugin.dataFolder, "lang"), defaults, defaultLocale)

/** The client language of [viewer] if it is a player, [Translations.defaultLocale] otherwise. */
public fun Translations.locale(viewer: CommandSender): Locale =
    (viewer as? Player)?.let { Locale.forLanguageTag(it.locale.replace('_', '-')) } ?: defaultLocale
