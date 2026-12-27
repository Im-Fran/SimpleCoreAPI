package cl.franciscosolis.simplecoreapi.spigot

import cl.franciscosolis.simplecoreapi.spigot.modules.text.TextModule
import net.md_5.bungee.api.ChatColor
import net.md_5.bungee.api.chat.BaseComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextModuleTest {

    private fun BaseComponent.flat(): List<BaseComponent> = listOf(this) + extra.orEmpty().flatMap { it.flat() }

    @Test
    fun `codes color the template but not the values`() {
        val component = TextModule().parse("&#12abefHi &c{name}", mapOf("name" to "&a§a http://example.com"))

        assertEquals("Hi &aa http://example.com", component.toPlainText())
        val parts = component.flat()
        assertEquals(
            listOf(ChatColor.of("#12abef"), ChatColor.RED),
            parts.mapNotNull { it.colorRaw }.distinct(),
        )
        // A value must not become a clickable link.
        parts.forEach { assertNull(it.clickEvent) }
    }
}
