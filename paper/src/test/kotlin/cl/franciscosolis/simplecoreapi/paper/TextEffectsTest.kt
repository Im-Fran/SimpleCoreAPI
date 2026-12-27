package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.paper.modules.item.item
import cl.franciscosolis.simplecoreapi.paper.modules.text.TextEffects
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TextEffectsTest {

    @BeforeTest
    fun start() {
        MockBukkit.mock()
    }

    @AfterTest
    fun stop() {
        MockBukkit.unmock()
    }

    private fun Component.plain() = PlainTextComponentSerializer.plainText().serialize(this)

    @Test
    fun `effects keep the text as it is, tags included`() {
        val text = "<red>a"

        assertEquals(text, TextEffects.wave(text, 3, NamedTextColor.RED, NamedTextColor.WHITE).plain())
        assertEquals(text, TextEffects.fade(text, 3, NamedTextColor.RED, NamedTextColor.WHITE).plain())
        assertEquals("", TextEffects.wave("", 0, NamedTextColor.RED).plain())
        assertEquals(listOf("b", "c"), TextEffects.scroll(listOf("a", "b", "c"), 2, 1))
    }

    @Test
    fun `effects drop color codes, which a title would read back`() {
        assertEquals("kName", TextEffects.fade("§kName", 0, NamedTextColor.RED).plain())
        assertEquals("kName", TextEffects.wave("§kName", 0, NamedTextColor.RED).plain())
    }

    @Test
    fun `names and lore take MiniMessage`() {
        val meta = item(Material.STONE) {
            name("<gradient:#ff0000:#0000ff>Shop</gradient>")
            lore("<red>one", "two")
        }.itemMeta

        assertEquals("Shop", meta.displayName()?.plain())
        assertEquals(listOf("one", "two"), meta.lore()?.map { it.plain() })
    }
}
