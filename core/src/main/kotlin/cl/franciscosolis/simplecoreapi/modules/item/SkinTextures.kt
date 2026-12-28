package cl.franciscosolis.simplecoreapi.modules.item

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI
import java.net.URL
import java.util.Base64

// Real ids are hashes of 64 characters: a longer profile would disconnect whoever receives it.
private val TEXTURE_URL = Regex("https?://textures\\.minecraft\\.net/texture/([0-9A-Za-z]{1,64})")

/**
 * The URL of a skin, always `https`, from either the URL itself or the Base64 value of a `textures`
 * profile property.
 *
 * @throws IllegalArgumentException if it is neither, or points anywhere but `textures.minecraft.net`.
 */
public fun skinTextureUrl(value: String): URL {
    val url = if (value.startsWith("http")) value else decodedUrl(value)
    val match = requireNotNull(url?.let(TEXTURE_URL::matchEntire)) { "Not a Minecraft skin texture: $value" }
    return URI("https://textures.minecraft.net/texture/${match.groupValues[1]}").toURL()
}

/** The Base64 value of a `textures` profile property for the skin at [url]. */
public fun skinTextureValue(url: URL): String =
    Base64.getEncoder().encodeToString("""{"textures":{"SKIN":{"url":"$url"}}}""".toByteArray())

/** `textures.SKIN.url` of a Base64 value, or `null` if it does not hold one. */
private fun decodedUrl(value: String): String? = runCatching {
    var node: JsonObject = JsonParser.parseString(String(Base64.getDecoder().decode(value))).asJsonObject
    node = node.getAsJsonObject("textures").getAsJsonObject("SKIN")
    node.get("url").asString
}.getOrNull()
