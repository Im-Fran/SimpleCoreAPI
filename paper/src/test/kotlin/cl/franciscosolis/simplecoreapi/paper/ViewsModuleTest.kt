package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.item.MaterialCategory
import cl.franciscosolis.simplecoreapi.paper.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.paper.modules.views.ViewsModule
import net.kyori.adventure.text.Component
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

        assertEquals(16, (9 until 45).count { menu.inventory.getItem(it) != null })
        val first = menu.inventory.getItem(9)!!.type
        menu.click(9)
        tick()
        assertEquals(first, picked)
    }

    private fun Menu.listed(from: Int = 9) = (from until 45).mapNotNull { inventory.getItem(it)?.type }

    private val food = setOf(MaterialCategory.FOOD_AND_DRINKS)
    private val combatAndFood = setOf(MaterialCategory.FOOD_AND_DRINKS, MaterialCategory.COMBAT)

    @Test
    fun `one category has no tabs`() {
        var picked: Material? = null
        val menu = views.pickMaterial(plugin, player, title, food) { picked = it }

        val first = menu.inventory.getItem(0)!!.type
        assertTrue(first.key.key in MaterialCategory.FOOD_AND_DRINKS.materials)
        menu.click(0)
        tick()

        assertEquals(first, picked)
    }

    @Test
    fun `several categories open on All, with a tab for each`() {
        val wanted = setOf(Material.APPLE, Material.IRON_SWORD, Material.STONE)
        val menu = views.pickMaterial(plugin, player, title, combatAndFood, { it in wanted }) {}

        assertEquals(setOf(Material.APPLE, Material.IRON_SWORD), menu.listed().toSet())
        assertEquals(
            listOf(Material.CHEST, Material.NETHERITE_SWORD, Material.GOLDEN_APPLE),
            (0 until 9).mapNotNull { menu.inventory.getItem(it)?.type },
        )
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

        assertEquals(emptyList(), menu.listed(from = 0))
    }

    @Test
    fun `the search survives a tab change`() {
        val menu = views.pickMaterial(plugin, player, title, combatAndFood) {}
        menu.filter("apple")

        menu.click(4) // All, Combat, Food
        assertEquals(emptyList(), menu.listed())
        assertEquals(0, menu.page)
        menu.click(5)

        assertTrue(Material.APPLE in menu.listed())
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
