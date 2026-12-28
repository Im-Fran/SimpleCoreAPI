package cl.franciscosolis.simplecoreapi.modules.menu

private const val FAST_STEP = 10

/** [value] moved by [delta], or ten times as much when [fast]. It never goes below zero. */
public fun stepped(value: Long, delta: Long, fast: Boolean): Long =
    (value + delta * if (fast) FAST_STEP else 1).coerceAtLeast(0)
