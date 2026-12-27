package cl.franciscosolis.simplecoreapi.bungee.modules.translations

import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import net.md_5.bungee.api.CommandSender
import net.md_5.bungee.api.connection.ProxiedPlayer
import net.md_5.bungee.api.plugin.Plugin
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
    (viewer as? ProxiedPlayer)?.locale ?: defaultLocale
