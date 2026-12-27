package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.menu.frames
import cl.franciscosolis.simplecoreapi.modules.menu.stepped
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PickersTest {

    @Test
    fun `steps are ten times as big when fast, and never go below zero`() {
        assertEquals(15, stepped(5, 1, fast = true))
        assertEquals(0, stepped(5, -1, fast = true))
    }

    @Test
    fun `frames loop, and there must be one`() {
        val render = frames("a", "b")
        assertEquals(listOf("a", "b", "a"), (0L..2L).map(render))
        assertFailsWith<IllegalArgumentException> { frames<String>() }
    }
}
