package cl.franciscosolis.simplecoreapi.modules.menu

/** Whether any of [texts] contains [query], ignoring case. A blank query matches everything. */
public fun matchesSearch(query: String, texts: List<String>): Boolean =
    query.isBlank() || texts.any { it.contains(query, ignoreCase = true) }
