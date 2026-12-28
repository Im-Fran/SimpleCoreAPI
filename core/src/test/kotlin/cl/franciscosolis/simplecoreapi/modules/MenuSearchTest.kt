package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.menu.matchesSearch
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuSearchTest {

    @Test
    fun `matches any text ignoring case, and a blank query matches all`() {
        assertTrue(matchesSearch("SWORD", listOf("Excalibur", "diamond_sword")))
        assertFalse(matchesSearch("bow", listOf("Excalibur")))
        assertTrue(matchesSearch("  ", emptyList()))
    }
}
