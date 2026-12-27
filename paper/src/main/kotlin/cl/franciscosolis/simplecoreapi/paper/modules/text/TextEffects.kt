package cl.franciscosolis.simplecoreapi.paper.modules.text

import cl.franciscosolis.simplecoreapi.modules.text.fadeColor
import cl.franciscosolis.simplecoreapi.modules.text.scrollWindow
import cl.franciscosolis.simplecoreapi.modules.text.waveColors
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor

/**
 * Animated texts, one frame per `step`: meant for `Menu.animate`. The text is taken as it is, never
 * interpreted, so it may come from a player.
 */
public object TextEffects {

    /** A gradient through [colors] that moves along the letters. */
    public fun wave(text: String, step: Long, vararg colors: TextColor): Component {
        val letters = plain(text).codePoints().toArray()
        val painted = waveColors(letters.size, step, colors.map { it.value() })
        return letters.foldIndexed(Component.empty()) { index, result, letter ->
            result.append(Component.text(String(Character.toChars(letter)), TextColor.color(painted[index])))
        }
    }

    /** The whole text going from one of [colors] to the next. */
    public fun fade(text: String, step: Long, vararg colors: TextColor): Component =
        Component.text(plain(text), TextColor.color(fadeColor(step, colors.map { it.value() })))

    /** [height] lines of a longer list, moving one line per step. */
    public fun <T> scroll(lines: List<T>, height: Int, step: Long): List<T> = scrollWindow(lines, height, step)

    // An animated title travels as legacy text, where a `§` would be read back as formatting.
    private fun plain(text: String) = text.replace("§", "")
}
