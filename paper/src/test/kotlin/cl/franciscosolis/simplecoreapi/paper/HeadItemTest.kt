package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.modules.item.skinTextureValue
import cl.franciscosolis.simplecoreapi.paper.modules.item.item
import cl.franciscosolis.simplecoreapi.paper.modules.npc.Skin
import org.bukkit.Material
import org.bukkit.inventory.meta.SkullMeta
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HeadItemTest {

    private lateinit var server: ServerMock
    private val url = "https://textures.minecraft.net/texture/abc123"

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun stop() {
        MockBukkit.unmock()
    }

    private fun org.bukkit.inventory.ItemStack.textures() =
        (itemMeta as SkullMeta).playerProfile!!.properties.single { it.name == "textures" }

    @Test
    fun `a head of a player belongs to them`() {
        val player = server.addPlayer()

        val head = item(Material.PLAYER_HEAD) { owner(player) }

        // MockBukkit makes up the id of `owningPlayer`: the profile is what the server saves.
        assertEquals(player.uniqueId, (head.itemMeta as SkullMeta).playerProfile?.id)
    }

    @Test
    fun `a texture ends up in the profile, and equal heads stack`() {
        val head = item(Material.PLAYER_HEAD) { texture(url) }

        assertEquals(skinTextureValue(URI(url).toURL()), head.textures().value)
        assertTrue(head.isSimilar(item(Material.PLAYER_HEAD) { texture(url) }))
    }

    @Test
    fun `a skin keeps its signature`() {
        val head = item(Material.PLAYER_HEAD) { skin(Skin("v", "s")) }

        assertEquals("v", head.textures().value)
        assertEquals("s", head.textures().signature)
    }

    @Test
    fun `only player heads take a texture`() {
        assertFailsWith<IllegalArgumentException> { item(Material.STONE) { texture(url) } }
    }
}
