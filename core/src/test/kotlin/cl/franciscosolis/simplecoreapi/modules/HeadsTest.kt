package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.item.Heads
import cl.franciscosolis.simplecoreapi.modules.item.skinTextureUrl
import kotlin.test.Test
import kotlin.test.assertEquals

class HeadsTest {

    @Test
    fun `every head is a different Minecraft skin`() {
        assertEquals(8, Heads.all.toSet().size)
        Heads.all.forEach { skinTextureUrl(it) }
        assertEquals(
            "https://textures.minecraft.net/texture/8652e2b936ca8026bd28651d7c9f2819d2e923697734d18dfdb13550f8fdad5f",
            skinTextureUrl(Heads.BACKWARD).toString(),
        )
    }
}
