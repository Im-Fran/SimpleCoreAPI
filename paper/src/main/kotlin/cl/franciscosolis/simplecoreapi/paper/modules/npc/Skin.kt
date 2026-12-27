package cl.franciscosolis.simplecoreapi.paper.modules.npc

import com.destroystokyo.paper.profile.ProfileProperty
import org.bukkit.Bukkit
import java.util.concurrent.CompletableFuture

/** The signed `textures` property of a Minecraft profile. */
public data class Skin(public val value: String, public val signature: String) {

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
