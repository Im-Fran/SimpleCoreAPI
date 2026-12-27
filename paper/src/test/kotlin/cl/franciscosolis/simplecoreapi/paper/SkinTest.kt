package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.paper.modules.npc.Skin
import cl.franciscosolis.simplecoreapi.paper.modules.npc.skinFrom
import com.destroystokyo.paper.profile.ProfileProperty
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SkinTest {

    @Test
    fun `the skin is the signed textures property`() {
        val properties = listOf(ProfileProperty("other", "x", "y"), ProfileProperty("textures", "value", "signature"))

        assertEquals(Skin("value", "signature"), skinFrom(properties))
    }

    @Test
    fun `a profile without signed textures has no skin`() {
        assertNull(skinFrom(emptyList()))
        assertNull(skinFrom(listOf(ProfileProperty("textures", "value"))))
    }

    // Longer ones cannot be encoded, which disconnects whoever is sent the NPC.
    @Test
    fun `a skin too long for the protocol is rejected`() {
        Skin("v".repeat(32767), "s".repeat(1024))

        assertFailsWith<IllegalArgumentException> { Skin("v".repeat(32768), "s") }
        assertFailsWith<IllegalArgumentException> { Skin("v", "s".repeat(1025)) }
    }
}
