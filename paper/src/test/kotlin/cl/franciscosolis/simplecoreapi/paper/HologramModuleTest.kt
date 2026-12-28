package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.hologram.HologramModule
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.event.world.EntitiesUnloadEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import org.mockbukkit.mockbukkit.world.WorldMock
import java.lang.reflect.Proxy
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HologramModuleTest {

    private lateinit var server: ServerMock
    private lateinit var world: WorldMock
    private lateinit var plugin: Plugin
    private lateinit var player: PlayerMock
    private lateinit var module: HologramModule
    private lateinit var here: Location

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        val self = MockBukkit.createMockPlugin("SimpleCoreAPI")
        server.pluginManager.registerEvents(OwnerReleaseListener(self), self)
        plugin = MockBukkit.createMockPlugin("Owner")
        world = server.addSimpleWorld("world")
        player = server.addPlayer()
        here = Location(world, 1.0, 5.0, 1.0)
        world.loadChunk(0, 0)
        module = requireModule<HologramModule>()
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    private fun displays() = world.entities.filterIsInstance<Display>().filter { it.isValid }
    private fun textDisplay() = displays().filterIsInstance<TextDisplay>().single()

    private fun unload() = server.pluginManager.callEvent(EntitiesUnloadEvent(world.getChunkAt(0, 0), emptyList()))
    private fun load(x: Int = 0, z: Int = 0) =
        server.pluginManager.callEvent(EntitiesLoadEvent(world.getChunkAt(x, z), emptyList()))

    @Test
    fun `it is a display that is not saved and faces the viewer`() {
        module.text(plugin, here, Component.text("Shop"))
        module.item(plugin, here, ItemStack(Material.EMERALD))

        val text = textDisplay()
        assertEquals(Component.text("Shop"), text.text())
        assertFalse(text.isPersistent)
        assertEquals(Display.Billboard.CENTER, text.billboard)
        assertEquals(Material.EMERALD, displays().filterIsInstance<ItemDisplay>().single().itemStack.type)
    }

    @Test
    fun `changes reach the entity`() {
        val text = module.text(plugin, here, Component.text("Shop"))
        val item = module.item(plugin, here, ItemStack(Material.EMERALD))
        val there = Location(world, 2.0, 6.0, 2.0)

        text.text = Component.text("Closed")
        item.item = ItemStack(Material.BREAD)
        text.teleport(there)

        assertEquals(Component.text("Closed"), textDisplay().text())
        assertEquals(there, textDisplay().location)
        assertEquals(there, text.location)
        assertEquals(Material.BREAD, displays().filterIsInstance<ItemDisplay>().single().itemStack.type)
    }

    @Test
    fun `players can be excluded`() {
        val other = server.addPlayer()
        val hologram = module.text(plugin, here, Component.text("x"))

        hologram.hide(player)
        assertFalse(player.canSee(textDisplay()))
        assertTrue(other.canSee(textDisplay()))
        hologram.show(player)
        assertTrue(player.canSee(textDisplay()))
        // `visibleByDefault = false` needs a real server: MockBukkit does not implement it.
    }

    @Test
    fun `it comes back with its chunk, as it was`() {
        val hologram = module.text(plugin, here, Component.text("Shop"))
        hologram.hide(player)

        unload()
        assertTrue(displays().isEmpty())
        load()

        assertEquals(Component.text("Shop"), textDisplay().text())
        assertFalse(player.canSee(textDisplay()))
        load()
        assertEquals(1, displays().size)
    }

    @Test
    fun `it waits for its chunk without loading it`() {
        module.text(plugin, Location(world, 1600.0, 5.0, 1600.0), Component.text("far"))

        assertFalse(world.isChunkLoaded(100, 100))
        assertTrue(displays().isEmpty())

        world.loadChunk(100, 100)
        load(100, 100)
        assertEquals(1, displays().size)
    }

    @Test
    fun `a removed one stays removed and ignores calls`() {
        val hologram = module.text(plugin, here, Component.text("x"))

        hologram.remove()
        hologram.text = Component.text("y")
        hologram.teleport(here)
        hologram.teleport(Location(null, 0.0, 0.0, 0.0))
        hologram.show(player)
        hologram.visibleByDefault = false
        load()

        assertTrue(hologram.isRemoved)
        assertTrue(displays().isEmpty())
    }

    @Test
    fun `disabling the owner removes its holograms`() {
        val hologram = module.text(plugin, here, Component.text("x"))

        server.pluginManager.disablePlugin(plugin)

        assertTrue(hologram.isRemoved)
        assertTrue(displays().isEmpty())
    }

    @Test
    fun `disabling the module removes them all`() {
        module.text(plugin, here, Component.text("x"))

        ModuleManager.disableAll()

        assertTrue(displays().isEmpty())
    }

    @Test
    fun `leaving forgets what a player could see`() {
        val hologram = module.text(plugin, here, Component.text("x"))
        hologram.hide(player)

        val reason = PlayerQuitEvent.QuitReason.DISCONNECTED
        server.pluginManager.callEvent(PlayerQuitEvent(player, Component.empty(), reason))
        unload()
        load()

        assertTrue(player.canSee(textDisplay()))
    }

    @Test
    fun `one that fails to spawn is not left behind`() {
        var fail = true
        val loader = World::class.java.classLoader
        val broken = Proxy.newProxyInstance(loader, arrayOf(World::class.java)) { _, method, args ->
            check(!(fail && method.name == "spawn")) { "spawn refused" }
            method.invoke(world, *(args ?: emptyArray()))
        } as World

        val there = Location(broken, 1.0, 5.0, 1.0)
        assertFailsWith<IllegalStateException> { module.text(plugin, there, Component.text("x")) }
        fail = false
        load()

        assertTrue(displays().isEmpty())
    }

    @Test
    fun `a location needs a world`() {
        val nowhere = Location(null, 0.0, 0.0, 0.0)
        assertFailsWith<IllegalArgumentException> { module.text(plugin, nowhere, Component.text("x")) }
    }
}
