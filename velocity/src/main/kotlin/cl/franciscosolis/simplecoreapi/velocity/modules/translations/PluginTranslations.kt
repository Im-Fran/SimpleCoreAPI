package cl.franciscosolis.simplecoreapi.velocity.modules.translations

import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.velocity.modules.files.folderOf
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.proxy.Player
import java.io.File
import java.util.Locale

/** Opens the translations in the `lang` folder of [plugin]. See [TranslationsModule.open]. */
public fun TranslationsModule.open(
    plugin: Any,
    defaults: Map<Locale, Map<String, String>> = emptyMap(),
    defaultLocale: Locale = Locale.ENGLISH,
): Translations = open(File(requireModule<FilesModule>().folderOf(plugin), "lang"), defaults, defaultLocale)

/** The client language of [viewer] if it is a player, [Translations.defaultLocale] otherwise. */
public fun Translations.locale(viewer: CommandSource): Locale =
    (viewer as? Player)?.effectiveLocale ?: defaultLocale
