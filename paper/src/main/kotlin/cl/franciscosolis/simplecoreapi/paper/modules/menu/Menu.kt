package cl.franciscosolis.simplecoreapi.paper.modules.menu

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.modules.menu.matchesSearch
import cl.franciscosolis.simplecoreapi.paper.modules.dialog.DialogModule
import cl.franciscosolis.simplecoreapi.paper.hostPlugin
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/** An item of a [Menu] and what happens when it is clicked. Without [action] it is decoration. */
public class MenuButton(public val item: ItemStack, public val action: ((MenuClick) -> Unit)? = null)

/** A click on a button of [menu]. */
public class MenuClick(
    public val player: Player,
    public val menu: Menu,
    public val slot: Int,
    public val type: ClickType,
)

/**
 * A chest inventory with buttons, created with [MenuModule.create]. Items can never be taken from
 * it nor put into it.
 *
 * Changes show up right away for whoever is looking at it: there is no periodic refresh. Change a
 * menu from the server thread only (on Folia, the viewer's). [open] and [close] work from any thread.
 *
 * Its content, page included, is shared by every viewer: create one menu per player when they need
 * to differ.
 */
public class Menu internal constructor(
    /** The plugin that owns the menu. */
    public val plugin: Plugin,
    title: Component,
    public val rows: Int,
) : InventoryHolder {

    private val buttons = HashMap<Int, MenuButton>()
    private var paged: List<MenuButton> = emptyList()

    /** The buttons of [paged] that match [query]. */
    private var visible: List<MenuButton> = emptyList()
    private var query = ""
    private var previous: MenuButton? = null
    private var next: MenuButton? = null

    /** Number of slots. */
    public val size: Int = rows * 9

    private val inventory: Inventory = Bukkit.createInventory(this, size, title)

    override fun getInventory(): Inventory = inventory

    /** Decoration for the slots without a button. */
    public var filler: ItemStack? = null
        set(value) {
            field = value
            refresh()
        }

    /** Current page of the list given to [paginate], from 0. Out of range values are clamped. */
    public var page: Int = 0
        set(value) {
            field = value.coerceIn(0, pageCount - 1)
            refresh()
        }

    /** Number of pages, at least 1. */
    public val pageCount: Int
        get() = if (visible.isEmpty()) 1 else (visible.size - 1) / (size - 9) + 1

    public operator fun set(slot: Int, button: MenuButton) {
        checkSlot(slot)
        buttons[slot] = button
        render(slot)
    }

    public fun set(slot: Int, item: ItemStack, action: ((MenuClick) -> Unit)? = null) {
        set(slot, MenuButton(item, action))
    }

    public fun remove(slot: Int) {
        checkSlot(slot)
        buttons.remove(slot)
        render(slot)
    }

    /**
     * Spreads [buttons] over every row but the last one, which holds the [previousItem] and
     * [nextItem] buttons on its ends. They only show when there is a page to go to. Buttons set on
     * a slot take precedence. Needs at least 2 rows. Calling it again replaces the list.
     */
    public fun paginate(buttons: List<MenuButton>, previousItem: ItemStack, nextItem: ItemStack) {
        check(rows > 1) { "Pagination needs at least 2 rows" }
        paged = buttons.toList()
        previous = MenuButton(previousItem) { page-- }
        next = MenuButton(nextItem) { page++ }
        visible = matching()
        page = page
    }

    /**
     * A button that asks for a text and leaves in the list given to [paginate] only the buttons
     * whose item name, lore or material id contain it. An empty text shows all of them again.
     *
     * Like the page, the filter is shared by every viewer. Cancelling the question leaves the menu
     * closed. It cannot take a slot of the page buttons.
     */
    public fun search(slot: Int, item: ItemStack, title: Component) {
        check(rows > 1) { "Search needs pagination, which needs at least 2 rows" }
        require(slot != size - 9 && slot != size - 1) { "Slot $slot belongs to a page button" }
        set(slot, item) { click -> ask(click.player, title) }
    }

    /** Applies the search for [text] and goes back to the first page. */
    internal fun filter(text: String) {
        query = text
        visible = matching()
        page = 0
    }

    /** Draws every slot again. Only needed after mutating an [ItemStack] already given to the menu. */
    public fun refresh() {
        for (slot in 0 until size) render(slot)
    }

    /** Opens the menu on the next tick, so it is safe to call from a button. */
    public fun open(player: Player) {
        onNextTick(player) { if (plugin.isEnabled) player.openInventory(inventory) }
    }

    /** Closes this menu on the next tick, if [player] is looking at it. Safe to call from a button. */
    public fun close(player: Player) {
        onNextTick(player) { if (player.openInventory.topInventory.holder === this) player.closeInventory() }
    }

    internal fun buttonAt(slot: Int): MenuButton? {
        buttons[slot]?.let { return it }
        if (paged.isEmpty()) return null // paginate was never called
        val perPage = size - 9
        return when {
            slot < perPage -> visible.getOrNull(page * perPage + slot)
            slot == perPage && page > 0 -> previous
            slot == size - 1 && page < pageCount - 1 -> next
            else -> null
        }
    }

    private fun matching(): List<MenuButton> = paged.filter { button ->
        val meta = button.item.itemMeta
        val plain = PlainTextComponentSerializer.plainText()
        val texts = listOfNotNull(meta?.displayName()) + meta?.lore().orEmpty()
        matchesSearch(query, texts.map(plain::serialize) + button.item.type.key.key.let { listOf(it, it.replace('_', ' ')) })
    }

    private fun ask(player: Player, title: Component) {
        onNextTick(player) {
            if (!plugin.isEnabled) return@onNextTick
            // The dialog would be closed by the inventory, not the other way around.
            player.closeInventory()
            val field = FormField.Text("query", title, query, MAX_QUERY)
            requireModule<DialogModule>().form(plugin, player, title, listOf(field)) {
                filter(it.text("query"))
                open(player)
            }
        }
    }

    private fun render(slot: Int) {
        inventory.setItem(slot, buttonAt(slot)?.item ?: filler)
    }

    private fun checkSlot(slot: Int) {
        require(slot in 0 until size) { "Slot $slot is out of 0..${size - 1}" }
    }

    private fun onNextTick(player: Player, action: () -> Unit) {
        player.scheduler.run(hostPlugin(), { action() }, null)
    }

    private companion object {
        const val MAX_QUERY = 64
    }
}
