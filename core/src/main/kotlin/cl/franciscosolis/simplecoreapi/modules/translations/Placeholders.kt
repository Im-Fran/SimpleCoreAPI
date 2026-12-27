package cl.franciscosolis.simplecoreapi.modules.translations

private val PLACEHOLDER = Regex("\\{([^{}]+)}")

/**
 * Replaces every `{name}` in [text] with `value(name)`, leaving it as it is when that is `null`.
 *
 * It is a single pass: a value containing `{other}` is not expanded again.
 */
public fun replacePlaceholders(text: String, value: (name: String) -> String?): String =
    PLACEHOLDER.replace(text) { value(it.groupValues[1]) ?: it.value }
