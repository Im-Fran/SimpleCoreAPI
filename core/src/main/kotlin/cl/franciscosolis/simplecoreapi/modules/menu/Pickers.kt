package cl.franciscosolis.simplecoreapi.modules.menu

/** [value] moved by [delta], or ten times as much when [fast]. It never goes below zero. */
public fun stepped(value: Long, delta: Long, fast: Boolean): Long =
    (value + delta * if (fast) 10 else 1).coerceAtLeast(0)
