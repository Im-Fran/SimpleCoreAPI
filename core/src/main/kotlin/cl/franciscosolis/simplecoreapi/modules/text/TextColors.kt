package cl.franciscosolis.simplecoreapi.modules.text

import kotlin.math.roundToInt

private const val WAVE_SPAN = 5
private const val RGB_MASK = 0xFFFFFF
private const val CHANNEL_MASK = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val FADE_SPAN = 10
private val GRADIENT = Regex(
    "<gradient:(#[0-9a-fA-F]{6}(?::#[0-9a-fA-F]{6})+)>(.*?)</gradient>",
    RegexOption.DOT_MATCHES_ALL,
)
private val INNER = Regex("&#[0-9a-fA-F]{6}|[&§]([0-9a-fk-orA-FK-OR])|\\{([^{}]+)}")

/** The `§x` code of the color [rgb]. */
public fun hexCode(rgb: Int): String =
    "§x" + "%06x".format(rgb and RGB_MASK).toList().joinToString("") { "§$it" }

/** [length] colors going evenly through [colors], from the first to the last. */
public fun gradientColors(length: Int, colors: List<Int>): List<Int> {
    require(colors.isNotEmpty()) { "A gradient needs a color" }
    if (colors.size == 1 || length == 1) return List(length) { colors.first() }
    return List(length) {
        val position = it.toFloat() / (length - 1) * (colors.size - 1)
        val from = position.toInt().coerceAtMost(colors.size - 2)
        mix(colors[from], colors[from + 1], position - from)
    }
}

/** The colors of a text of [length] letters at [step] of a wave that moves one letter per step. */
public fun waveColors(length: Int, step: Long, colors: List<Int>): List<Int> =
    List(length) { cycle(it - step, colors, WAVE_SPAN) }

/** The color at [step] of a fade that goes through [colors] and back to the first. */
public fun fadeColor(step: Long, colors: List<Int>): Int = cycle(step, colors, FADE_SPAN)

/** [height] lines of [lines] starting at [step], wrapping around. All of them if they fit. */
public fun <T> scrollWindow(lines: List<T>, height: Int, step: Long): List<T> {
    require(height > 0) { "Invalid height: $height" }
    if (lines.size <= height) return lines
    val start = step.mod(lines.size)
    return List(height) { lines[(start + it) % lines.size] }
}

/**
 * Like [legacyText], plus `<gradient:#rrggbb:#rrggbb>text</gradient>`. Formats such as `&l` work
 * inside a gradient, colors do not. Values of [placeholders] are never interpreted.
 */
public fun colored(template: String, placeholders: Map<String, String> = emptyMap()): String {
    val result = StringBuilder()
    var end = 0
    GRADIENT.findAll(template).forEach { match ->
        result.append(legacyText(template.substring(end, match.range.first), placeholders))
        val colors = match.groupValues[1].split(':').map { it.drop(1).toInt(16) }
        result.append(paint(match.groupValues[2], colors, placeholders)).append("§r")
        end = match.range.last + 1
    }
    return result.append(legacyText(template.substring(end), placeholders)).toString()
}

private fun paint(inner: String, colors: List<Int>, placeholders: Map<String, String>): String {
    val letters = mutableListOf<Pair<String, String>>()
    var format = ""
    var end = 0
    fun add(text: String) = text.codePoints().forEach { letters += String(Character.toChars(it)) to format }
    INNER.findAll(inner).forEach { match ->
        add(inner.substring(end, match.range.first))
        val (code, name) = match.destructured
        if (name.isNotEmpty()) {
            add(placeholders[name]?.replace("§", "") ?: match.value)
        } else if (code.isEmpty()) {
            // A hex color: the gradient is in charge.
        } else if (code.lowercase() == "r") {
            format = ""
        } else if (code.lowercase()[0] in 'k'..'o') {
            format += "§$code"
        }
        end = match.range.last + 1
    }
    add(inner.substring(end))
    val painted = gradientColors(letters.size, colors)
    return letters.indices.joinToString("") { hexCode(painted[it]) + letters[it].second + letters[it].first }
}

private fun cycle(position: Long, colors: List<Int>, span: Int): Int {
    require(colors.isNotEmpty()) { "A color effect needs a color" }
    val at = position.mod(colors.size * span)
    val from = at / span
    return mix(colors[from], colors[(from + 1) % colors.size], (at % span).toFloat() / span)
}

private fun mix(from: Int, to: Int, ratio: Float): Int = listOf(RED_SHIFT, GREEN_SHIFT, 0).fold(0) { rgb, shift ->
    val a = from shr shift and CHANNEL_MASK
    val b = to shr shift and CHANNEL_MASK
    rgb or ((a + (b - a) * ratio).roundToInt() shl shift)
}
