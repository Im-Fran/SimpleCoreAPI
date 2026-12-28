package cl.franciscosolis.simplecoreapi.paper.modules.item

import cl.franciscosolis.simplecoreapi.modules.item.skinTextureUrl
import cl.franciscosolis.simplecoreapi.modules.item.skinTextureValue
import cl.franciscosolis.simplecoreapi.paper.modules.npc.Skin
import com.destroystokyo.paper.profile.ProfileProperty
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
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

    /** Display name. It is not italic unless the component says so. */
    public fun name(name: Component) {
        meta.displayName(name.upright())
    }

    /** Lore, one component per line. Lines are not italic unless they say so. */
    public fun lore(vararg lines: Component) {
        meta.lore(lines.map { it.upright() })
    }

    /**
     * Display name in MiniMessage, gradients included. It is a template of yours: put what a player
     * typed in it with `TextModule.parse` placeholders, never by concatenating.
     */
    public fun name(miniMessage: String) {
        name(MiniMessage.miniMessage().deserialize(miniMessage))
    }

    /** Lore in MiniMessage, one line each. The same care as with [name]. */
    public fun lore(vararg miniMessage: String) {
        meta.lore(miniMessage.map { MiniMessage.miniMessage().deserialize(it).upright() })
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
        textures(skinTextureValue(skinTextureUrl(value)), null)
    }

    /** A signed skin, as returned by [Skin.of]. Only for `PLAYER_HEAD`. */
    public fun skin(skin: Skin) {
        textures(skin.value, skin.signature)
    }

    private fun textures(value: String, signature: String?) {
        val meta = skull()
        // The id comes from the texture, so equal heads stack.
        val profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(value.toByteArray()))
        profile.setProperty(ProfileProperty("textures", value, signature))
        meta.playerProfile = profile
    }

    private fun skull(): SkullMeta = requireNotNull(meta as? SkullMeta) { "Only a PLAYER_HEAD has a skin" }

    private fun Component.upright() = decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
}

/**
 * Builds an item.
 *
 * ```kotlin
 * val sword = item(Material.DIAMOND_SWORD) {
 *     name(Component.text("Excalibur", NamedTextColor.AQUA))
 *     lore(Component.text("A sharp one"))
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
