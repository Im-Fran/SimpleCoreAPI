package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.menu.frames
import cl.franciscosolis.simplecoreapi.paper.modules.item.item
import cl.franciscosolis.simplecoreapi.paper.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuButton
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuLayout
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuModule
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuTab
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.util.logging.Handler
import java.util.logging.LogRecord
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class MenuModuleTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: Plugin
    private lateinit var player: PlayerMock
    private lateinit var module: MenuModule
    private var runs = 0

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        val self = MockBukkit.createMockPlugin("SimpleCoreAPI")
        server.pluginManager.registerEvents(OwnerReleaseListener(self), self)
        plugin = MockBukkit.createMockPlugin("Owner")
        player = server.addPlayer()
        module = requireModule<MenuModule>()
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    private fun tick() = server.scheduler.performTicks(1)

    private fun open(rows: Int = 3): Menu {
        val menu = module.create(plugin, Component.text("Menu"), rows)
        menu.open(player)
        tick()
        return menu
    }

    private fun click(rawSlot: Int, type: ClickType = ClickType.LEFT): InventoryClickEvent {
        val event = InventoryClickEvent(
            player.openInventory,
            InventoryType.SlotType.CONTAINER,
            rawSlot,
            type,
            InventoryAction.PICKUP_ALL,
        )
        server.pluginManager.callEvent(event)
        return event
    }

    // MockBukkit has no top inventory once it is closed, unlike a server.
    private fun holder() = (player.openInventory.topInventory as Inventory?)?.holder

    @Test
    fun `a button runs once and the click is cancelled`() {
        val menu = open()
        menu.set(4, item(Material.STONE)) { runs++ }

        assertTrue(click(4).isCancelled)
        assertTrue(click(4, ClickType.DOUBLE_CLICK).isCancelled)

        assertEquals(1, runs)
        assertEquals(Material.STONE, menu.inventory.getItem(4)?.type)
    }

    @Test
    fun `clicks on the player inventory run nothing and are cancelled`() {
        val menu = open()
        menu.set(0, item(Material.STONE)) { runs++ }

        // The first slot of the player inventory, which shares its local number with button 0.
        ClickType.entries.forEach { assertTrue(click(menu.size, it).isCancelled, "$it") }

        assertEquals(0, runs)
    }

    @Test
    fun `drags are cancelled`() {
        open()
        val event = InventoryDragEvent(
            player.openInventory,
            null,
            item(Material.STONE, 2),
            false,
            mapOf(0 to item(Material.STONE), 30 to item(Material.STONE)),
        )

        server.pluginManager.callEvent(event)

        assertTrue(event.isCancelled)
    }

    @Test
    fun `other inventories are left alone`() {
        player.openInventory(server.createInventory(null, 9))

        assertEquals(false, click(0).isCancelled)
    }

    @Test
    fun `a failing action is logged to the owner and the click stays cancelled`() {
        val records = mutableListOf<LogRecord>()
        plugin.logger.addHandler(object : Handler() {
            override fun publish(record: LogRecord) {
                records += record
            }
            override fun flush() {}
            override fun close() {}
        })
        open().set(0, item(Material.STONE)) { error("boom") }

        assertTrue(click(0).isCancelled)

        assertEquals("boom", records.single().thrown.message)
    }

    @Test
    fun `pagination walks the list`() {
        val menu = open(rows = 2)
        var chosen = -1
        menu.paginate(
            List(20) { index -> MenuButton(item(Material.STONE)) { chosen = index } },
            item(Material.ARROW),
            item(Material.SPECTRAL_ARROW),
        )

        assertEquals(3, menu.pageCount)
        assertNull(menu.inventory.getItem(9))
        click(17)
        click(17)
        assertEquals(2, menu.page)
        assertNull(menu.inventory.getItem(17))
        click(1)
        assertEquals(19, chosen)
        click(9)
        assertEquals(1, menu.page)

        menu.paginate(emptyList(), item(Material.ARROW), item(Material.SPECTRAL_ARROW))
        assertEquals(0, menu.page)
        assertNull(menu.inventory.getItem(0))
    }

    @Test
    fun `filler covers empty slots only and runs nothing`() {
        val menu = open(rows = 1)
        menu.set(0, item(Material.STONE))
        menu.filler = item(Material.GLASS_PANE)

        assertEquals(Material.STONE, menu.inventory.getItem(0)?.type)
        assertEquals(Material.GLASS_PANE, menu.inventory.getItem(8)?.type)
        menu.remove(0)
        assertEquals(Material.GLASS_PANE, menu.inventory.getItem(0)?.type)
    }

    @Test
    fun `rows and slots are validated`() {
        assertFailsWith<IllegalArgumentException> { module.create(plugin, Component.empty(), 0) }
        assertFailsWith<IllegalArgumentException> { module.create(plugin, Component.empty(), 7) }
        assertFailsWith<IllegalArgumentException> { open(rows = 1).set(9, item(Material.STONE)) }
    }

    @Test
    fun `opening and closing from a button waits for the next tick`() {
        val menu = open()
        val other = module.create(plugin, Component.text("Other"), 1)
        menu.set(0, item(Material.STONE)) { other.open(it.player) }
        other.set(0, item(Material.STONE)) { other.close(it.player) }

        click(0)
        assertSame(menu, holder())
        tick()
        assertSame(other, holder())
        click(0)
        tick()
        assertNull(holder())
    }

    @Test
    fun `disabling a plugin closes only its menus`() {
        val menu = open()
        val theirs = module.create(MockBukkit.createMockPlugin("Other"), Component.text("Theirs"), 1)
        val second = server.addPlayer()
        theirs.open(second)
        tick()

        server.pluginManager.disablePlugin(plugin)

        assertNull(holder())
        assertSame(theirs, second.openInventory.topInventory.holder)
        menu.open(player)
        tick()
        assertNull(holder())
    }

    @Test
    fun `a player who leaves has the menu closed`() {
        open()

        player.disconnect()

        assertNull(holder())
    }

    @Test
    fun `item names and lore are not italic`() {
        val meta = item(Material.STONE, 3) {
            name(Component.text("Name"))
            lore(Component.text("Lore"), Component.text("Slanted").decorate(TextDecoration.ITALIC))
            glow()
        }.itemMeta

        assertEquals(TextDecoration.State.FALSE, meta.displayName()?.decoration(TextDecoration.ITALIC))
        assertEquals(
            listOf(TextDecoration.State.FALSE, TextDecoration.State.TRUE),
            meta.lore()?.map { it.decoration(TextDecoration.ITALIC) },
        )
        assertEquals(true, meta.enchantmentGlintOverride)
        assertFailsWith<IllegalArgumentException> { item(Material.AIR) }
    }

    private fun searchable(): Menu {
        val menu = open()
        menu.paginate(numbered(), item(Material.ARROW), item(Material.ARROW))
        menu.search(22, item(Material.COMPASS), Component.text("Search"))
        return menu
    }

    private fun numbered() = List(40) { MenuButton(item(Material.PAPER) { name(Component.text("item $it")) }) }

    private fun Menu.named(slot: Int): String? = inventory.getItem(slot)?.itemMeta?.displayName()
        ?.let { net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(it) }

    @Test
    fun `filtering shows the matches from the first page`() {
        val menu = searchable()
        menu.page = 2

        menu.filter("ITEM 3")

        assertEquals(0, menu.page)
        assertEquals(1, menu.pageCount)
        assertEquals("item 3", menu.named(0))
        assertEquals("item 30", menu.named(1))
    }

    @Test
    fun `no matches leaves an empty page with the search button, and a blank query restores`() {
        val menu = searchable()

        menu.filter("nothing")
        assertEquals(1, menu.pageCount)
        assertNull(menu.inventory.getItem(0))
        assertEquals(Material.COMPASS, menu.inventory.getItem(22)?.type)

        menu.filter("")
        assertEquals(3, menu.pageCount)
    }

    @Test
    fun `the filter survives paginating again`() {
        val menu = searchable()
        menu.filter("item 3")

        menu.paginate(numbered(), item(Material.ARROW), item(Material.ARROW))

        assertEquals(1, menu.pageCount)
        assertEquals("item 30", menu.named(1))
    }

    @Test
    fun `it also matches the lore and the material`() {
        val menu = open()
        val lored = item(Material.PAPER) { lore(Component.text("Legendary")) }
        val sword = item(Material.DIAMOND_SWORD)
        menu.paginate(listOf(MenuButton(lored), MenuButton(sword)), item(Material.ARROW), item(Material.ARROW))

        menu.filter("legend")
        assertEquals(Material.PAPER, menu.inventory.getItem(0)?.type)
        menu.filter("diamond sword")
        assertEquals(Material.DIAMOND_SWORD, menu.inventory.getItem(0)?.type)
        menu.filter("diamond_sword")
        assertEquals(Material.DIAMOND_SWORD, menu.inventory.getItem(0)?.type)
        assertNull(menu.inventory.getItem(1))
    }

    @Test
    fun `the search button cannot take the place of a page button`() {
        val menu = open()

        listOf(menu.size - 9, menu.size - 1).forEach {
            assertFailsWith<IllegalArgumentException> { menu.search(it, item(Material.COMPASS), Component.text("S")) }
        }
    }

    private var now = 0L
    private val cycle by lazy { frames(ItemStack(Material.STONE), ItemStack(Material.DIRT)) }

    private fun animated(): Menu = module.create(plugin, Component.text("Menu"), 3).also { it.clock = { now } }

    private fun after(millis: Long) {
        now = millis
        tick()
    }

    @Test
    fun `an animated button follows the clock while someone looks at it`() {
        val menu = animated()
        var clicks = 0
        menu.animate(0, 100.milliseconds, { clicks++ }, cycle)
        menu.open(player)
        tick()

        after(100)
        assertEquals(Material.DIRT, menu.inventory.getItem(0)?.type)
        after(200)
        assertEquals(Material.STONE, menu.inventory.getItem(0)?.type)
        click(0)
        assertEquals(1, clicks)

        player.closeInventory()
        tick()
        assertTrue(menu.tickers.isEmpty())
    }

    @Test
    fun `animating an open menu starts it, and set stops it`() {
        val menu = animated()
        menu.open(player)
        tick()
        menu.animate(0, 100.milliseconds, render = cycle)

        after(100)
        assertEquals(Material.DIRT, menu.inventory.getItem(0)?.type)
        menu.set(0, ItemStack(Material.APPLE))
        after(200)
        assertEquals(Material.APPLE, menu.inventory.getItem(0)?.type)
    }

    @Test
    fun `paginated buttons can be animated`() {
        val menu = animated()
        val button = MenuButton(100.milliseconds, render = cycle)
        menu.paginate(listOf(button), item(Material.ARROW), item(Material.ARROW))
        menu.open(player)
        tick()

        after(100)
        assertEquals(Material.DIRT, menu.inventory.getItem(0)?.type)
    }

    @Test
    fun `a failing frame is logged once and the others keep going`() {
        val menu = animated()
        val records = mutableListOf<LogRecord>()
        plugin.logger.addHandler(
            object : Handler() {
                override fun publish(record: LogRecord) {
                    records += record
                }
                override fun flush() = Unit
                override fun close() = Unit
            },
        )
        menu.animate(0, 100.milliseconds) { step -> if (step == 0L) ItemStack(Material.APPLE) else error("boom") }
        menu.animate(1, 100.milliseconds, render = cycle)
        menu.open(player)
        tick()

        after(100)
        after(200)
        after(300)

        assertEquals(1, records.size)
        assertEquals(Material.APPLE, menu.inventory.getItem(0)?.type)
        assertEquals(Material.DIRT, menu.inventory.getItem(1)?.type)
    }

    @Test
    fun `a period shorter than a tick is rejected`() {
        assertFailsWith<IllegalArgumentException> { animated().animate(0, 10.milliseconds, render = cycle) }
    }

    private fun tabbed(vararg sizes: Int): Menu {
        val menu = open()
        val materials = listOf(Material.STONE, Material.DIRT, Material.APPLE)
        val tabs = sizes.mapIndexed { index, size ->
            MenuTab(item(materials[index % 3]), List(size) { MenuButton(item(materials[index % 3])) })
        }
        menu.tabs(tabs, item(Material.ARROW), item(Material.ARROW))
        return menu
    }

    @Test
    fun `tabs sit centered on the first row and switch the list below`() {
        val menu = tabbed(12, 2)

        assertEquals(Material.STONE, menu.inventory.getItem(3)?.type)
        assertEquals(Material.DIRT, menu.inventory.getItem(5)?.type)
        assertEquals(Material.STONE, menu.inventory.getItem(9)?.type)
        assertEquals(2, menu.pageCount)

        menu.page = 1
        click(5)

        assertEquals(0, menu.page)
        assertEquals(1, menu.pageCount)
        assertEquals(Material.DIRT, menu.inventory.getItem(9)?.type)
        assertNull(menu.inventory.getItem(11))
    }

    @Test
    fun `an empty tab keeps the tab row, and search works inside a tab`() {
        val menu = tabbed(0, 3)
        assertNull(menu.inventory.getItem(9))
        assertEquals(Material.DIRT, menu.inventory.getItem(5)?.type)

        click(5)
        menu.filter("nothing")

        assertNull(menu.inventory.getItem(9))
        assertEquals(Material.STONE, menu.inventory.getItem(3)?.type)
    }

    @Test
    fun `there is at least one tab, and they need three rows`() {
        val tab = MenuTab(item(Material.STONE), emptyList())
        val arrow = item(Material.ARROW)

        assertFailsWith<IllegalArgumentException> { open().tabs(emptyList(), arrow, arrow) }
        assertFailsWith<IllegalStateException> { open(2).tabs(listOf(tab), arrow, arrow) }
    }

    @Test
    fun `seven tabs take no arrows`() {
        val menu = tabbed(1, 1, 1, 1, 1, 1, 1)

        assertNull(menu.inventory.getItem(0))
        assertNull(menu.inventory.getItem(8))
    }

    @Test
    fun `more than seven tabs scroll, and a click picks the tab that is there`() {
        val menu = open()
        val tabs = List(9) { index ->
            val page = item(Material.PAPER) { name(Component.text("tab $index")) }
            MenuTab(item(Material.STONE), listOf(MenuButton(page)))
        }
        val arrow = item(Material.ARROW)
        menu.tabs(tabs, arrow, arrow)

        assertNull(menu.inventory.getItem(0))
        assertEquals(Material.PLAYER_HEAD, menu.inventory.getItem(8)?.type)

        click(8)
        click(8)

        assertNull(menu.inventory.getItem(8))
        assertEquals(Material.PLAYER_HEAD, menu.inventory.getItem(0)?.type)

        click(7)

        assertEquals("tab 8", menu.named(9))
    }

    @Test
    fun `a workbench menu is locked too, and does not paginate`() {
        // MockBukkit takes the holder of a furnace for a block: that layout is checked on a server.
        listOf(MenuLayout.WORKBENCH to 10).forEach { (layout, size) ->
            val menu = module.create(plugin, Component.text("x"), layout)
            var clicks = 0
            menu.set(0, item(Material.STONE)) { clicks++ }
            menu.open(player)
            tick()

            assertEquals(size, menu.size)
            assertTrue(click(0).isCancelled)
            assertEquals(1, clicks)
            assertFailsWith<IllegalStateException> {
                menu.paginate(emptyList(), item(Material.ARROW), item(Material.ARROW))
            }
        }
    }
}
