package cl.franciscosolis.simplecoreapi.modules.translations

import cl.franciscosolis.simplecoreapi.SimpleCoreAPI
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import java.io.File
import java.util.Locale

/**
 * The texts of one plugin, one YAML file per language (`en.yml`, `es.yml`, `es_CL.yml`) in
 * [folder]. Open it with [TranslationsModule.open].
 *
 * Texts are kept in memory: the disk is only read when opening and on [reload]. Instances are
 * safe to share between threads.
 */
public class Translations internal constructor(
    public val folder: File,
    defaults: Map<Locale, Map<String, String>>,
    /** Used when a locale, or its language, lacks a key. */
    public val defaultLocale: Locale,
) {

    private val defaults = defaults.mapValues { it.value.toMap() }

    @Volatile
    private var texts: Map<Locale, Map<String, String>> = emptyMap()

    init {
        reload()
    }

    /**
     * The text of [key] for [locale] with its `{name}` [placeholders] replaced.
     *
     * Looks in the locale (`es_CL`), then its language (`es`), then [defaultLocale], and returns
     * [key] itself when none has it.
     */
    public fun get(key: String, locale: Locale = defaultLocale, placeholders: Map<String, String> = emptyMap()): String {
        val current = texts
        val text = sequenceOf(locale, defaultLocale)
            .flatMap { sequenceOf(Locale.of(it.language, it.country), Locale.of(it.language)) }
            .firstNotNullOfOrNull { current[it]?.get(key) }
            ?: key
        return replacePlaceholders(text, placeholders::get)
    }

    /**
     * Reads the files again, writing the default keys that are missing without touching the rest.
     *
     * A file that cannot be read is logged and keeps the texts it had.
     */
    @Synchronized
    public fun reload() {
        val names = defaults.keys.associateWithTo(HashMap()) { "$it.yml" }
        folder.listFiles().orEmpty().forEach { file ->
            val match = FILE_NAME.matchEntire(file.name) ?: return@forEach
            names[Locale.of(match.groupValues[1], match.groupValues[2])] = file.name
        }
        texts = names.mapValues { (locale, name) ->
            runCatching { load(name, defaults[locale].orEmpty()) }.getOrElse {
                SimpleCoreAPI.logger.warning("Could not load ${File(folder, name)}: ${it.message}")
                texts[locale] ?: defaults[locale].orEmpty()
            }
        }
    }

    private fun load(name: String, defaults: Map<String, String>): Map<String, String> {
        val file = requireModule<FilesModule>().yaml(folder, name)
        file.reload()
        // Flattened first: an admin may write `a.b: text` as a single key.
        val present = flatten(file.root)
        var changed = false
        defaults.forEach { (key, value) ->
            // A text where the default needs a section was put there by the admin: leave it.
            val blocked = key.indices.filter { key[it] == '.' }
                .map { key.substring(0, it) }
                .any { it in file && file.section(it) == null }
            if (key !in present && !blocked && file.add(key, value)) changed = true
        }
        if (changed) file.save()
        return defaults + flatten(file.root)
    }

    /** `{a: {b: x}}` becomes `{"a.b": x}`. Lists are joined with line breaks, empty values skipped. */
    private fun flatten(map: Map<*, *>, prefix: String = ""): Map<String, String> = buildMap {
        map.forEach { (key, value) ->
            val path = "$prefix$key"
            when (value) {
                null -> {}
                is Map<*, *> -> putAll(flatten(value, "$path."))
                is List<*> -> put(path, value.joinToString("\n"))
                else -> put(path, value.toString())
            }
        }
    }

    private companion object {
        val FILE_NAME = Regex("([a-zA-Z]{2,3})(?:_([a-zA-Z]{2}|\\d{3}))?\\.yml")
    }
}
