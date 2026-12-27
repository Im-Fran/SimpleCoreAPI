package cl.franciscosolis.simplecoreapi.spigot.modules.item

import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta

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
