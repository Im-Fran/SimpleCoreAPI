package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.item.skinTextureUrl
import cl.franciscosolis.simplecoreapi.modules.item.skinTextureValue
import java.net.URI
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SkinTexturesTest {

    private val url = "https://textures.minecraft.net/texture/abc123"

    private fun base64(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())

    @Test
    fun `accepts a url and its base64 form, always as https`() {
        assertEquals(url, skinTextureUrl("http://textures.minecraft.net/texture/abc123").toString())
        assertEquals(url, skinTextureUrl(skinTextureValue(URI(url).toURL())).toString())
    }

    @Test
    fun `rejects anything else`() {
        val bad = listOf(
            "",
            "not base64!!",
            "https://textures.minecraft.net.evil.com/texture/abc123",
            "https://textures.minecraft.net@evil.com/texture/abc123",
            "https://textures.minecraft.net/other",
            "https://textures.minecraft.net/texture/" + "a".repeat(65),
            base64("""{"textures":{}}"""),
            base64("[]"),
            base64("""{"textures":{"SKIN":{"url":{}}}}"""),
        )
        bad.forEach { assertFailsWith<IllegalArgumentException>(it) { skinTextureUrl(it) } }
    }
}
