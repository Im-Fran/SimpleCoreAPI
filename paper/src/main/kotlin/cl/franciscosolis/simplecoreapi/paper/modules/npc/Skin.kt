package cl.franciscosolis.simplecoreapi.paper.modules.npc

import com.destroystokyo.paper.profile.ProfileProperty
import org.bukkit.Bukkit
import java.util.concurrent.CompletableFuture

/** The signed `textures` property of a Minecraft profile. */
public data class Skin(public val value: String, public val signature: String) {

    init {
        // The limits of the protocol: a longer one cannot be sent and disconnects the player.
        require(value.length <= 32767) { "A skin value has at most 32767 characters, not ${value.length}" }
        require(signature.length <= 1024) { "A skin signature has at most 1024 characters, not ${signature.length}" }
    }

    public companion object {

        /**
         * The current skin of the account called [playerName], or `null` if there is none.
         *
         * It asks Mojang, so the future completes **off the main thread**: go back to it before
         * creating the NPC.
         */
        public fun of(playerName: String): CompletableFuture<Skin?> =
            Bukkit.createProfile(playerName).update().thenApply { skinFrom(it.properties) }
    }
}

internal fun skinFrom(properties: Collection<ProfileProperty>): Skin? {
    val textures = properties.firstOrNull { it.name == "textures" } ?: return null
    return textures.signature?.let { Skin(textures.value, it) }
}
