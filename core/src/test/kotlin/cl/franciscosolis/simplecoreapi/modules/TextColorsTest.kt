package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.text.colored
import cl.franciscosolis.simplecoreapi.modules.text.fadeColor
import cl.franciscosolis.simplecoreapi.modules.text.gradientColors
import cl.franciscosolis.simplecoreapi.modules.text.hexCode
import cl.franciscosolis.simplecoreapi.modules.text.scrollWindow
import cl.franciscosolis.simplecoreapi.modules.text.waveColors
import kotlin.test.Test
import kotlin.test.assertEquals

class TextColorsTest {

    private val stops = listOf(0xFF0000, 0x0000FF)

    @Test
    fun `a gradient goes from the first color to the last`() {
        assertEquals(listOf(0xFF0000, 0x800080, 0x0000FF), gradientColors(3, stops))
        assertEquals(emptyList(), gradientColors(0, stops))
        assertEquals(listOf(0xFF0000), gradientColors(1, stops))
    }

    @Test
    fun `a wave moves one letter per step and loops`() {
        val now = waveColors(6, 0, stops)
        assertEquals(now.dropLast(1), waveColors(6, 1, stops).drop(1))
        assertEquals(now, waveColors(6, 10, stops))
        assertEquals(emptyList(), waveColors(0, 3, stops))
    }

    @Test
    fun `a fade starts over after visiting every color`() {
        assertEquals(0xFF0000, fadeColor(0, stops))
        assertEquals(0x0000FF, fadeColor(10, stops))
        assertEquals(0xFF0000, fadeColor(20, stops))
    }

    @Test
    fun `a scroll shows a window that wraps around`() {
        assertEquals(listOf(1, 2), scrollWindow(listOf(1, 2), 3, 5))
        assertEquals(listOf(3, 1), scrollWindow(listOf(1, 2, 3), 2, 2))
    }

    @Test
    fun `colored paints gradients and keeps formats`() {
        assertEquals(
            hexCode(0xFF0000) + "§la" + hexCode(0x0000FF) + "§lb§r §cc",
            colored("&l<gradient:#ff0000:#0000ff>&lab</gradient> &cc").removePrefix("§l"),
        )
    }

    @Test
    fun `color codes inside a gradient are dropped, hex ones too`() {
        val painted = colored("<gradient:#ff0000:#0000ff>&#00ff00H&ci</gradient>")

        assertEquals("Hi", painted.replace(Regex("§."), ""))
    }

    @Test
    fun `values are never interpreted, inside a gradient or out of it`() {
        val value = "&c<gradient:#000000:#ffffff>x</gradient>§a"
        val plain = value.replace("§", "")

        assertEquals(plain, colored("{v}", mapOf("v" to value)))
        val painted = colored("<gradient:#ff0000:#0000ff>{v}</gradient>", mapOf("v" to value))
        assertEquals(plain, painted.replace(Regex("§."), ""))
    }
}
