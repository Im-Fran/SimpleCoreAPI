package cl.franciscosolis.simplecoreapi.modules.menu

/** A `render` for `Menu.animate` that goes through [items] in a loop. */
public fun <T> frames(vararg items: T): (step: Long) -> T {
    require(items.isNotEmpty()) { "An animation needs a frame" }
    val copy = items.toList()
    return { step -> copy[step.mod(copy.size)] }
}
