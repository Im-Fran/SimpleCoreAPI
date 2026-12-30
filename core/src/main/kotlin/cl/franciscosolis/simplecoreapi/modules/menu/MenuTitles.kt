package cl.franciscosolis.simplecoreapi.modules.menu

/** Pixels a chest title has before it leaves the window. */
private const val TITLE_WIDTH = 160
private const val SPACE = 4
private const val CUT = "..."

/** Pixels that [text] takes in the default font of Minecraft, roughly outside plain ASCII. */
public fun titleWidth(text: String): Int = text.sumOf { char ->
    val width = when (char) {
        'i', '!', '.', ',', ':', ';', '|', '\'' -> 2
        'l', '`' -> 3
        'I', '[', ']', 't', ' ' -> SPACE
        'f', 'k', '(', ')', '{', '}', '<', '>', '"', '*' -> 5
        '@', '~' -> 7
        else -> 6
    }
    width
}

/**
 * What goes after [title]: the [query], if there is one, and [right] pushed to the right edge with
 * spaces, as titles cannot be aligned. A query too long for it is cut.
 */
public fun titleSuffix(title: String, query: String, right: String): String {
    val room = TITLE_WIDTH - titleWidth(title) - titleWidth(right)
    var search = if (query.isBlank()) "" else ": $query"
    if (search.isNotEmpty() && titleWidth(search) > room - SPACE) {
        var cut = search
        while (cut.length > 2 && titleWidth(cut + CUT) > room - SPACE) cut = cut.dropLast(1)
        search = cut + CUT
    }
    return search + " ".repeat(((room - titleWidth(search)) / SPACE).coerceAtLeast(1)) + right
}
