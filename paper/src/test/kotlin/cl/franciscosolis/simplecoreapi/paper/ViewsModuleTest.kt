package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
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
        if (player.openInventory.topInventory?.holder !== this) tick()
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
        var open: Any? = "not called"
        val menu = views.confirm(plugin, player, title) { open = player.openInventory.topInventory?.holder }

        menu.click(11)
        tick()

        assertEquals(false, open === menu || open == "not called")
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

        assertEquals((1..16).count(), (0 until 45).count { menu.inventory.getItem(it) != null })
        val first = menu.inventory.getItem(0)!!.type
        menu.click(0)
        tick()
        assertEquals(first, picked)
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
