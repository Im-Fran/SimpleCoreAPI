package cl.franciscosolis.simplecoreapi.spigot.modules.item

import cl.franciscosolis.simplecoreapi.modules.item.skinTextureUrl
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.OfflinePlayer
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.meta.SkullMeta
import java.util.UUID

/** Edits the item being built by [item]. */
public class ItemBuilder internal constructor(
    /** The meta of the item, for anything without a shortcut here. Cast it for the typed ones. */
    public val meta: ItemMeta,
) {

    /** Display name, with `§` color codes already applied. */
    public fun name(name: String) {
        meta.setDisplayName(name)
    }

    /** Lore, one line each, with `§` color codes already applied. */
    public fun lore(vararg lines: String) {
        meta.lore = lines.toList()
    }

    /** Adds an enchantment, ignoring the vanilla level limits and compatibility. */
    public fun enchant(enchantment: Enchantment, level: Int = 1) {
        meta.addEnchant(enchantment, level, true)
    }

    public fun flags(vararg flags: ItemFlag) {
        meta.addItemFlags(*flags)
    }

    /** Enchantment glint, with or without enchantments. */
    public fun glow(glow: Boolean = true) {
        meta.setEnchantmentGlintOverride(glow)
    }

    /** Head of [player]. Only for `PLAYER_HEAD`. It does not ask Mojang for the skin. */
    public fun owner(player: OfflinePlayer) {
        skull().owningPlayer = player
    }

    /** Skin from a `textures.minecraft.net` URL or a Base64 `textures` value. Only for `PLAYER_HEAD`. */
    public fun texture(value: String) {
        val meta = skull()
        val url = skinTextureUrl(value)
        // The id comes from the texture, so equal heads stack.
        val profile = Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(url.toString().toByteArray()))
        profile.setTextures(profile.textures.apply { skin = url })
        meta.ownerProfile = profile
    }

    private fun skull(): SkullMeta = requireNotNull(meta as? SkullMeta) { "Only a PLAYER_HEAD has a skin" }
}

/**
 * Builds an item.
 *
 * ```kotlin
 * val sword = item(Material.DIAMOND_SWORD) {
 *     name("§bExcalibur")
 *     lore("§7A sharp one")
 *     enchant(Enchantment.SHARPNESS, 5)
 * }
 * ```
 */
public fun item(material: Material, amount: Int = 1, build: ItemBuilder.() -> Unit = {}): ItemStack {
    require(!material.isAir) { "$material is not an item" }
    require(amount > 0) { "Invalid amount: $amount" }
    val item = ItemStack(material, amount)
    val meta = requireNotNull(item.itemMeta) { "$material is not an item" }
    ItemBuilder(meta).build()
    item.itemMeta = meta
    return item
}
