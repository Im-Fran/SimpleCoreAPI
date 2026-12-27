package cl.franciscosolis.simplecoreapi.spigot.modules.text

import cl.franciscosolis.simplecoreapi.modules.text.fadeColor
import cl.franciscosolis.simplecoreapi.modules.text.hexCode
import cl.franciscosolis.simplecoreapi.modules.text.scrollWindow
import cl.franciscosolis.simplecoreapi.modules.text.waveColors
import net.md_5.bungee.api.ChatColor

/**
 * Animated texts, one frame per `step`: meant for `Menu.animate`. The text is taken as it is, never
 * interpreted, so it may come from a player. They return `§` codes.
 */
public object TextEffects {

    /** A gradient through [colors] that moves along the letters. */
    public fun wave(text: String, step: Long, vararg colors: ChatColor): String {
        val letters = plain(text).codePoints().toArray()
        val painted = waveColors(letters.size, step, colors.map(::rgb))
        return letters.indices.joinToString("") { hexCode(painted[it]) + String(Character.toChars(letters[it])) }
    }

    /** The whole text going from one of [colors] to the next. */
    public fun fade(text: String, step: Long, vararg colors: ChatColor): String =
        hexCode(fadeColor(step, colors.map(::rgb))) + plain(text)

    /** [height] lines of a longer list, moving one line per step. */
    public fun <T> scroll(lines: List<T>, height: Int, step: Long): List<T> = scrollWindow(lines, height, step)

    private fun plain(text: String) = text.replace("§", "")

    private fun rgb(color: ChatColor): Int = requireNotNull(color.color) { "${color.name} is not a color" }.rgb
}
