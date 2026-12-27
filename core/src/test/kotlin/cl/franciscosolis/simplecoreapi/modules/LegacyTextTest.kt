package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.text.legacyText
import kotlin.test.Test
import kotlin.test.assertEquals

class LegacyTextTest {

    @Test
    fun `legacy codes are translated only in the template`() {
        assertEquals(
            "§cHi §x§1§2§a§b§E§F&c{x} c & z",
            legacyText("&cHi &#12abEF{name} {other} & z", mapOf("name" to "&c{x}", "other" to "§c")),
        )
    }
}
