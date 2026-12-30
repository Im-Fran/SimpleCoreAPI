package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.item.MaterialCategory
import cl.franciscosolis.simplecoreapi.modules.menu.ViewLabels
import cl.franciscosolis.simplecoreapi.paper.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.paper.modules.views.ViewsModule
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.EntityType
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ViewsModuleTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: Plugin
    private lateinit var player: PlayerMock
    private lateinit var views: ViewsModule
    private val title = Component.text("t")

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        MockBukkit.createMockPlugin("SimpleCoreAPI")
        plugin = MockBukkit.createMockPlugin("Owner")
        player = server.addPlayer()
        views = requireModule<ViewsModule>()
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    private fun tick() = server.scheduler.performTicks(1)

    // Clicks land before the menu closes on the next tick, as a fast player's would.
    private fun Menu.click(slot: Int, type: ClickType = ClickType.LEFT) {
        if (player !in inventory.viewers) tick()
        val event = InventoryClickEvent(
            player.openInventory,
            InventoryType.SlotType.CONTAINER,
            slot,
            type,
            InventoryAction.PICKUP_ALL,
        )
        server.pluginManager.callEvent(event)
    }

    @Test
    fun `a confirmation answers once`() {
        val answers = mutableListOf<Boolean>()
        val menu = views.confirm(plugin, player, title) { answers += it }

        menu.click(11)
        menu.click(11)
        menu.click(15)
        tick()

        assertEquals(listOf(true), answers)
    }

    @Test
    fun `the view is already closed when the callback runs, so it can open something else`() {
        var watching: Boolean? = null
        lateinit var menu: Menu
        menu = views.confirm(plugin, player, title) { watching = player in menu.inventory.viewers }

        menu.click(11)
        tick()

        assertEquals(false, watching)
    }

    @Test
    fun `closing a view answers nothing`() {
        val answers = mutableListOf<Boolean>()
        views.confirm(plugin, player, title) { answers += it }
        tick()

        player.closeInventory()

        assertEquals(emptyList(), answers)
    }

    @Test
    fun `the material picker offers items that pass the filter`() {
        var picked: Material? = null
        val menu = views.pickMaterial(plugin, player, title, { it.name.endsWith("_WOOL") || it == Material.AIR }) {
            picked = it
        }

        assertEquals(16, (0 until 36).count { menu.inventory.getItem(it) != null })
        val first = menu.inventory.getItem(0)!!.type
        menu.click(0)
        tick()
        assertEquals(first, picked)
    }

    private fun Menu.listed() = (0 until 36).mapNotNull { inventory.getItem(it)?.type }

    /** Clicks the category button of this picker and returns the menu it opens. */
    private fun Menu.categories(): Menu {
        click(50)
        tick()
        return player.openInventory.topInventory.holder as Menu
    }

    private val food = setOf(MaterialCategory.FOOD_AND_DRINKS)
    private val combatAndFood = setOf(MaterialCategory.FOOD_AND_DRINKS, MaterialCategory.COMBAT)

    @Test
    fun `one category has no tabs`() {
        var picked: Material? = null
        val menu = views.pickMaterial(plugin, player, title, food) { picked = it }

        assertNull(menu.inventory.getItem(50))
        val first = menu.inventory.getItem(0)!!.type
        assertTrue(first.key.key in MaterialCategory.FOOD_AND_DRINKS.materials)
        menu.click(0)
        tick()

        assertEquals(first, picked)
    }

    @Test
    fun `several categories open on all of them, with a button to choose one`() {
        val wanted = setOf(Material.APPLE, Material.IRON_SWORD, Material.STONE)
        val menu = views.pickMaterial(plugin, player, title, combatAndFood, { it in wanted }) {}

        assertEquals(setOf(Material.APPLE, Material.IRON_SWORD), menu.listed().toSet())
        assertEquals(Material.CHEST, menu.inventory.getItem(50)?.type)
        val selector = menu.categories()

        assertEquals(
            listOf(Material.CHEST, Material.NETHERITE_SWORD, Material.GOLDEN_APPLE),
            listOf(4, 11, 12).map { selector.inventory.getItem(it)?.type },
        )
        selector.click(11)
        tick()

        assertTrue(player in menu.inventory.viewers)
        assertEquals(listOf(Material.IRON_SWORD), menu.listed())
        assertEquals(Material.NETHERITE_SWORD, menu.inventory.getItem(50)?.type)
    }

    @Test
    fun `the category menu can be left without choosing`() {
        val menu = views.pickMaterial(plugin, player, title, combatAndFood) {}
        val before = menu.listed()

        menu.categories().click(18)
        tick()

        assertTrue(player in menu.inventory.viewers)
        assertEquals(before, menu.listed())
    }

    @Test
    fun `every category also offers the materials of no tab`() {
        val every = MaterialCategory.entries.toSet()
        val menu = views.pickMaterial(plugin, player, title, every, { it == Material.COMMAND_BLOCK }) {}

        assertEquals(listOf(Material.COMMAND_BLOCK), menu.listed())
    }

    @Test
    fun `a filter that rejects everything opens an empty menu`() {
        val menu = views.pickMaterial(plugin, player, title, combatAndFood, { false }) {}

        assertEquals(emptyList(), menu.listed())
    }

    @Test
    fun `the search stays when the category changes`() {
        val menu = views.pickMaterial(plugin, player, title, combatAndFood) {}
        menu.filter("apple")

        menu.categories().click(11) // Combat
        tick()
        assertEquals(emptyList(), menu.listed())
        assertEquals(0, menu.page)
        menu.categories().click(12) // Food
        tick()

        assertTrue(Material.APPLE in menu.listed())
    }

    @Test
    fun `a row stays empty above the pages, the search and the categories`() {
        val menu = views.pickMaterial(plugin, player, title) {}
        fun type(slot: Int) = menu.inventory.getItem(slot)?.type

        assertEquals(36, menu.listed().size)
        assertTrue((36 until 45).all { type(it) == null })
        assertEquals(Material.COMPASS, type(49))
        assertEquals(Material.CHEST, type(50))
        assertEquals(Material.PLAYER_HEAD, type(53))
    }

    private fun Menu.lore(slot: Int) = inventory.getItem(slot)?.itemMeta?.lore().orEmpty()
        .map { PlainTextComponentSerializer.plainText().serialize(it) }

    @Test
    fun `the buttons of the picker explain what they do`() {
        val menu = views.pickMaterial(plugin, player, title) {}
        val labels = ViewLabels()

        assertEquals(labels.searchHint, menu.lore(49))
        assertEquals(labels.categoryHint, menu.lore(50))
        assertEquals(labels.nextHint, menu.lore(53))
        menu.click(53)
        assertEquals(labels.previousHint, menu.lore(45))
    }

    @Test
    fun `the title shows the active search, until it is cleared`() {
        val menu = views.pickMaterial(plugin, player, title) {}
        tick()
        fun reopen(query: String): String {
            menu.filter(query)
            menu.open(player)
            tick()
            return player.openInventory.title
        }

        assertTrue(Regex("t: apple +1 of 1 pages").matches(reopen("apple")))
        assertTrue(Regex("t +1 of \\d+ pages").matches(reopen("")))
    }

    @Test
    fun `the page buttons jump by one, five, ten or to the ends`() {
        val menu = views.pickMaterial(plugin, player, title) {}
        fun after(slot: Int, type: ClickType): Int {
            menu.click(slot, type)
            tick()
            return menu.page
        }
        val last = menu.pageCount - 1

        assertEquals(1, after(53, ClickType.LEFT))
        assertEquals(6, after(53, ClickType.RIGHT))
        assertEquals(16, after(53, ClickType.SHIFT_RIGHT))
        assertEquals(6, after(45, ClickType.SHIFT_RIGHT))
        assertEquals(1, after(45, ClickType.RIGHT))
        assertEquals(last, after(53, ClickType.DROP))
        assertEquals(0, after(45, ClickType.DROP))
        assertTrue(player.openInventory.title.endsWith("1 of ${last + 1} pages"))
        after(53, ClickType.LEFT)
        assertTrue(player.openInventory.title.endsWith("2 of ${last + 1} pages"))
    }

    @Test
    fun `dropping on the search button clears the search`() {
        val menu = views.pickMaterial(plugin, player, title) {}
        tick()
        val all = menu.pageCount
        menu.filter("apple")

        menu.click(49, ClickType.DROP)
        tick()

        assertEquals(all, menu.pageCount)
        assertTrue(player in menu.inventory.viewers)
        assertTrue("apple" !in player.openInventory.title)
    }

    @Test
    fun `a picker needs a category`() {
        assertFailsWith<IllegalArgumentException> { views.pickMaterial(plugin, player, title, emptySet()) {} }
    }

    @Test
    fun `the entity picker returns the entity of the egg`() {
        var picked: EntityType? = null
        val menu = views.pickEntity(plugin, player, title, { it == EntityType.ZOMBIE }) { picked = it }

        assertEquals(Material.ZOMBIE_SPAWN_EGG, menu.inventory.getItem(0)?.type)
        menu.click(0)
        tick()

        assertEquals(EntityType.ZOMBIE, picked)
    }

    @Test
    fun `time adds and removes, ten at once with shift, never below zero`() {
        var picked: Duration? = null
        val menu = views.pickTime(plugin, player, title) { picked = it }

        menu.click(25) // one second less than zero stays at zero
        menu.click(5) // one more minute
        menu.click(5, ClickType.SHIFT_LEFT)
        menu.click(7) // one more second
        menu.click(31)
        tick()

        assertEquals(11.minutes + 1.seconds, picked)
    }

    @Test
    fun `a time under the minimum cannot be confirmed`() {
        var picked: Long? = null
        val menu = views.pickTicks(plugin, player, title, minimum = 5) { picked = it }

        menu.click(31)
        assertEquals(null, picked)
        menu.click(4, ClickType.SHIFT_LEFT)
        menu.click(31)
        tick()

        assertEquals(10, picked)
    }

    @Test
    fun `adding a month keeps a valid date`() {
        var picked: Instant? = null
        val start = ZonedDateTime.of(2027, 1, 31, 10, 30, 0, 0, ZoneOffset.UTC).toInstant()
        val menu = views.pickDateTime(plugin, player, title, ZoneOffset.UTC, start) { picked = it }

        menu.click(3) // one more month
        menu.click(31)
        tick()

        assertEquals(ZonedDateTime.of(2027, 2, 28, 10, 30, 0, 0, ZoneOffset.UTC).toInstant(), picked)
    }
}
