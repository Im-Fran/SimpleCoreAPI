package cl.franciscosolis.simplecoreapi.modules.translations

import cl.franciscosolis.simplecoreapi.module.Module
import java.io.File
import java.util.Locale

/**
 * Per plugin translations.
 *
 * ```kotlin
 * val translations = requireModule<TranslationsModule>().open(
 *     File("data/lang"),
 *     mapOf(Locale.ENGLISH to mapOf("welcome" to "Hello {name}")),
 * )
 * translations.get("welcome", Locale.of("es", "CL"), mapOf("name" to "Fran"))
 * ```
 *
 * On a server, use the `open(plugin, ...)` extension of your platform artifact, which works in
 * the `lang` folder of your plugin. The module keeps no reference to what it opens.
 */
public class TranslationsModule : Module {

    /**
     * Opens the translations in [folder], writing the [defaults] keys that are missing from each
     * language file. Keys may use dots to nest.
     */
    public fun open(
        folder: File,
        defaults: Map<Locale, Map<String, String>> = emptyMap(),
        defaultLocale: Locale = Locale.ENGLISH,
    ): Translations = Translations(folder, defaults, defaultLocale)
}
