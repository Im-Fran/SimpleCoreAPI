package cl.franciscosolis.simplecoreapi.paper.modules.menu

import cl.franciscosolis.simplecoreapi.modules.item.Heads
import cl.franciscosolis.simplecoreapi.paper.modules.item.item
import org.bukkit.Material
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
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.logging.Level
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

/** An item of a [Menu] and what happens when it is clicked. Without [action] it is decoration. */
public class MenuButton(public val item: ItemStack, public val action: ((MenuClick) -> Unit)? = null) {

    internal var render: ((Long) -> ItemStack)? = null
    internal var period = 0L
    internal var step = 0L
    internal var current = item

    /**
     * An animated button: every [period] its item becomes `render(step)`, with `step` counting the
     * periods since the menu was created. [item] is the one of step 0, which is what `search` reads.
     */
    public constructor(
        period: Duration,
        action: ((MenuClick) -> Unit)? = null,
        render: (step: Long) -> ItemStack,
    ) : this(render(0), action) {
        require(period >= TICK) { "The period cannot be shorter than a tick: $period" }
        this.period = period.inWholeMilliseconds
        this.render = render
    }

    private companion object {
        val TICK = 50.milliseconds
    }
}

/** A tab of [Menu.tabs]: its [icon] and the buttons it shows. */
public class MenuTab(public val icon: ItemStack, public val buttons: List<MenuButton>)

/** The shape of a menu. */
public enum class MenuLayout {
    /** A chest of 3 rows. */
    CHEST,

    /** A crafting table: slot 0 is the result, 1 to 9 the grid. */
    WORKBENCH,

    /** A furnace: slot 0 is the input, 1 the fuel, 2 the output. */
    FURNACE,
}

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
    /** Rows of a chest, 0 in other layouts. */
    public val rows: Int,
    type: InventoryType? = null,
) : InventoryHolder {

    private val buttons = HashMap<Int, MenuButton>()
    private var paged: List<MenuButton> = emptyList()

    /** The buttons of [paged] that match [query]. */
    private var visible: List<MenuButton> = emptyList()
    private var query = ""
    private var previous: MenuButton? = null
    private var next: MenuButton? = null

    private val inventory: Inventory =
        if (type == null) Bukkit.createInventory(this, rows * 9, title) else Bukkit.createInventory(this, type, title)

    /** Number of slots. */
    public val size: Int = inventory.size

    private var tabList: List<MenuTab> = emptyList()
    private var selected = 0

    /** First tab of the row, when they do not all fit. */
    private var tabOffset = 0
    private var tabButtons: Map<Int, MenuButton> = emptyMap()

    /**
     * Whether this is a ready made picker: a row stays empty under its list, and its page and search
     * buttons have shortcuts.
     */
    internal var picker = false

    /** The title of a picker, which changes with its search and page. */
    internal var pickerTitle: ((query: String, page: Int, pages: Int) -> Component)? = null

    /** First slot of the paginated list, the one after its last, and how many it holds. */
    private val start get() = if (tabList.isEmpty()) 0 else ROW
    private val end get() = size - if (picker) 2 * ROW else ROW
    private val perPage get() = end - start

    override fun getInventory(): Inventory = inventory

    /** Milliseconds since the menu was created: the clock of its animations. */
    internal var clock: () -> Long = System.nanoTime().let { born -> { (System.nanoTime() - born) / 1_000_000 } }

    /** The task that animates the menu for each of its viewers. */
    internal val tickers = HashMap<UUID, ScheduledTask>()
    private var titlePeriod = 0L
    private var titleRender: ((Long) -> Component)? = null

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
            retitle()
        }

    /** Number of pages, at least 1. */
    public val pageCount: Int
        get() = if (visible.isEmpty()) 1 else (visible.size - 1) / perPage + 1

    public operator fun set(slot: Int, button: MenuButton) {
        checkSlot(slot)
        buttons[slot] = button
        render(slot)
        animateViewers()
    }

    /**
     * Puts in [slot] a button whose item is `render(step)`, redrawn every [period] while someone is
     * looking at the menu. See `frames` to loop over fixed items.
     */
    public fun animate(
        slot: Int,
        period: Duration,
        action: ((MenuClick) -> Unit)? = null,
        render: (step: Long) -> ItemStack,
    ) {
        set(slot, MenuButton(period, action, render))
    }

    /** Changes the title to `render(step)` every [period] while someone is looking at the menu. */
    public fun animateTitle(period: Duration, render: (step: Long) -> Component) {
        require(period >= 50.milliseconds) { "The period cannot be shorter than a tick: $period" }
        titlePeriod = period.inWholeMilliseconds
        titleRender = render
        animateViewers()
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
        check(rows > 1) { "Pagination needs a chest of at least 2 rows" }
        tabList = emptyList()
        tabButtons = emptyMap()
        list(buttons, previousItem, nextItem)
    }

    /**
     * Like [paginate], with tabs on the first row that choose which buttons are listed. The first
     * one starts selected. Up to 7 are centered; with more, the row shows 7 of them and the heads on
     * its ends move it, named as [previousItem] and [nextItem]. Needs a chest of at least 3 rows.
     */
    public fun tabs(tabs: List<MenuTab>, previousItem: ItemStack, nextItem: ItemStack) {
        check(rows > 2) { "Tabs need a chest of at least 3 rows" }
        require(tabs.isNotEmpty()) { "There is at least one tab" }
        tabList = tabs.toList()
        selected = 0
        tabOffset = 0
        drawTabs(previousItem, nextItem)
        list(tabList[0].buttons, previousItem, nextItem)
    }

    private fun drawTabs(previousItem: ItemStack, nextItem: ItemStack) {
        val shown = minOf(tabList.size, TAB_SLOTS.size)
        val row = TAB_SLOTS[shown - 1].withIndex().associate { (position, slot) ->
            val index = tabOffset + position
            val icon = tabList[index].icon.clone()
            if (index == selected) icon.itemMeta = icon.itemMeta?.apply { setEnchantmentGlintOverride(true) }
            slot to MenuButton(icon) { select(index, previousItem, nextItem) }
        }.toMutableMap()
        if (tabOffset > 0) row[0] = arrow(Heads.BACKWARD, previousItem) { scroll(-1, previousItem, nextItem) }
        if (tabOffset + shown < tabList.size) {
            row[ROW - 1] = arrow(Heads.FORWARD, nextItem) { scroll(1, previousItem, nextItem) }
        }
        tabButtons = row
    }

    private fun scroll(by: Int, previousItem: ItemStack, nextItem: ItemStack) {
        tabOffset += by
        drawTabs(previousItem, nextItem)
        refresh()
    }

    private fun arrow(head: String, named: ItemStack, action: () -> Unit): MenuButton {
        val item = item(Material.PLAYER_HEAD) {
            texture(head)
            named.itemMeta?.displayName()?.let { name(it) }
        }
        return MenuButton(item) { action() }
    }

    private fun select(index: Int, previousItem: ItemStack, nextItem: ItemStack) {
        selected = index
        drawTabs(previousItem, nextItem)
        paged = tabList[index].buttons.toList()
        visible = matching()
        page = 0
        animateViewers()
    }

    private fun list(buttons: List<MenuButton>, previousItem: ItemStack, nextItem: ItemStack) {
        paged = buttons.toList()
        previous = MenuButton(previousItem) { turn(-1, it.type) }
        next = MenuButton(nextItem) { turn(1, it.type) }
        visible = matching()
        page = page
        animateViewers()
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
        require(slot != size - ROW && slot != size - 1) { "Slot $slot belongs to a page button" }
        set(slot, item) { click ->
            val clear = picker && (click.type == ClickType.DROP || click.type == ClickType.CONTROL_DROP)
            if (clear) filter("") else ask(click.player, title)
        }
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
        onNextTick(player) {
            if (!plugin.isEnabled) return@onNextTick
            player.openInventory(inventory)
            showTitle(player)
        }
    }

    /** Closes this menu on the next tick, if [player] is looking at it. Safe to call from a button. */
    public fun close(player: Player) {
        onNextTick(player) { if (player.openInventory.topInventory.holder === this) player.closeInventory() }
    }

    internal fun buttonAt(slot: Int): MenuButton? {
        buttons[slot]?.let { return it }
        // Neither paginate nor tabs was called.
        if (previous == null) return null
        return when {
            slot < start -> tabButtons[slot]
            slot < end -> visible.getOrNull(page * perPage + slot - start)
            slot == size - ROW && page > 0 -> previous
            slot == size - 1 && page < pageCount - 1 -> next
            else -> null
        }
    }

    private fun matching(): List<MenuButton> = if (query.isBlank()) paged else paged.filter { button ->
        val meta = button.item.itemMeta
        val plain = PlainTextComponentSerializer.plainText()
        val texts = listOfNotNull(meta?.displayName()) + meta?.lore().orEmpty()
        val id = button.item.type.key.key
        matchesSearch(query, texts.map(plain::serialize) + id + id.replace('_', ' '))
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

    private fun animateViewers() {
        inventory.viewers.filterIsInstance<Player>().forEach(::animateFor)
    }

    /** Called when [player] opens the menu. The task it starts ends by itself once they leave it. */
    internal fun animateFor(player: Player) {
        val buttonsMove = buttons.values.any { it.render != null } || paged.any { it.render != null }
        if ((titleRender == null && !buttonsMove) || player.uniqueId in tickers) return
        scheduleTick(player)
    }

    // Each run schedules the next one only while the player is still looking: nothing to cancel.
    private fun scheduleTick(player: Player) {
        val id = player.uniqueId
        val task = player.scheduler.runDelayed(hostPlugin(), {
            if (plugin.isEnabled && player in inventory.viewers) {
                tick(player)
                scheduleTick(player)
            } else {
                tickers.remove(id)
            }
        }, { tickers.remove(id) }, 1)
        if (task != null) tickers[id] = task
    }

    private fun tick(player: Player) {
        for (slot in 0 until size) {
            val button = buttonAt(slot)?.takeIf { it.render != null } ?: continue
            advance(button)
            if (inventory.getItem(slot) != button.current) inventory.setItem(slot, button.current)
        }
        val render = titleRender ?: return
        runCatching {
            val title = LEGACY.serialize(render(clock() / titlePeriod))
            if (player.openInventory.title != title) player.openInventory.setTitle(title)
        }.onFailure {
            titleRender = null
            plugin.logger.log(Level.SEVERE, "Animated title failed", it)
        }
    }

    /** Brings an animated [button] up to date. One that fails stays as it was for good. */
    private fun advance(button: MenuButton) {
        val render = button.render ?: return
        val step = clock() / button.period
        if (step == button.step) return
        button.step = step
        runCatching { button.current = render(step) }.onFailure {
            button.render = null
            plugin.logger.log(Level.SEVERE, "Animated button failed", it)
        }
    }

    private fun render(slot: Int) {
        inventory.setItem(slot, buttonAt(slot)?.also(::advance)?.current ?: filler)
    }

    private fun checkSlot(slot: Int) {
        require(slot in 0 until size) { "Slot $slot is out of 0..${size - 1}" }
    }

    private fun onNextTick(player: Player, action: () -> Unit) {
        player.scheduler.run(hostPlugin(), { action() }, null)
    }

    // The query is what a player typed: the titles built with it take it as plain text.
    // The query is what a player typed: the titles built with it take it as plain text.
    private fun showTitle(player: Player) {
        val render = pickerTitle ?: return
        val title = LEGACY.serialize(render(query, page + 1, pageCount))
        if (player.openInventory.title != title) player.openInventory.setTitle(title)
    }

    /** Brings the title of whoever is looking up to date, on the next tick as it may be in a click. */
    private fun retitle() {
        if (pickerTitle == null) return
        inventory.viewers.filterIsInstance<Player>().forEach { player ->
            onNextTick(player) { if (player.openInventory.topInventory.holder === this) showTitle(player) }
        }
    }

    /** A click on a page button, [direction] -1 or 1. */
    private fun turn(direction: Int, type: ClickType) {
        page = when {
            !picker -> page + direction
            type == ClickType.DROP || type == ClickType.CONTROL_DROP -> if (direction < 0) 0 else pageCount - 1
            type == ClickType.SHIFT_RIGHT -> page + direction * TEN_PAGES
            type == ClickType.RIGHT -> page + direction * FIVE_PAGES
            else -> page + direction
        }
    }

    private companion object {
        const val MAX_QUERY = 64
        const val FIVE_PAGES = 5
        const val TEN_PAGES = 10

        val LEGACY = LegacyComponentSerializer.builder()
            .character('§')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build()

        /** Slots in a row. */
        const val ROW = 9

        /** Where the tabs go, by how many there are. */
        val TAB_SLOTS = listOf(
            listOf(4), listOf(3, 5), listOf(3, 4, 5), listOf(2, 3, 5, 6), listOf(2, 3, 4, 5, 6),
            listOf(1, 2, 3, 5, 6, 7), listOf(1, 2, 3, 4, 5, 6, 7),
        )
    }
}
