package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.menu.titleSuffix
import cl.franciscosolis.simplecoreapi.modules.menu.titleWidth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MenuTitlesTest {

    private fun assertFillsTheTitle(whole: String) {
        assertTrue(titleWidth(whole) in 157..160, "${titleWidth(whole)}: $whole")
    }

    @Test
    fun `the right text ends at the edge of the title`() {
        assertFillsTheTitle("Picker" + titleSuffix("Picker", "", "1 of 12 pages"))
        assertFillsTheTitle("Picker" + titleSuffix("Picker", "apple", "1 of 1 pages"))
    }

    @Test
    fun `a long query is cut so the right text stays`() {
        val suffix = titleSuffix("Picker", "a".repeat(64), "1 of 1 pages")

        assertTrue(suffix.startsWith(": aaa"))
        assertTrue("... " in suffix)
        assertTrue(suffix.endsWith("1 of 1 pages"))
        assertTrue(titleWidth("Picker$suffix") <= 160)
    }

    @Test
    fun `a title with no room keeps one space`() {
        assertEquals(" 1 of 1 pages", titleSuffix("W".repeat(40), "", "1 of 1 pages"))
    }
}
