package cl.franciscosolis.simplecoreapi.modules.text

private val TOKEN = Regex("&#([0-9a-fA-F]{6})|&([0-9a-fk-orA-FK-OR])|\\{([^{}]+)}")

/**
 * Turns the `&` color codes and `&#rrggbb` colors of [template] into `§` codes, and replaces its
 * `{name}` [placeholders], all in a single pass. It backs the `TextModule` of Spigot and BungeeCord.
 *
 * Values are never interpreted: `&c` in one stays literal, and `§` is removed from them.
 */
public fun legacyText(template: String, placeholders: Map<String, String> = emptyMap()): String =
    TOKEN.replace(template) { match ->
        val (hex, code, name) = match.destructured
        when {
            hex.isNotEmpty() -> "§x" + hex.toList().joinToString("") { "§$it" }
            code.isNotEmpty() -> "§$code"
            else -> placeholders[name]?.replace("§", "") ?: match.value
        }
    }
