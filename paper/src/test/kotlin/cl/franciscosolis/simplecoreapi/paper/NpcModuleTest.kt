package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.paper.modules.npc.Npc
import cl.franciscosolis.simplecoreapi.paper.modules.npc.NpcClick
import cl.franciscosolis.simplecoreapi.paper.modules.npc.NpcModule
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent
import io.papermc.paper.event.packet.PlayerChunkLoadEvent
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent
import org.bukkit.Location
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import org.mockbukkit.mockbukkit.world.WorldMock
import java.util.logging.Handler
import java.util.logging.LogRecord
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NpcModuleTest {

    private lateinit var server: ServerMock
    private lateinit var world: WorldMock
    private lateinit var plugin: Plugin
    private lateinit var player: PlayerMock
    private lateinit var module: NpcModule
    private val platform = FakeNpcPlatform()

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        world = server.addSimpleWorld("world")
        MockBukkit.createMockPlugin("SimpleCoreAPI")
        plugin = MockBukkit.createMockPlugin("Owner")
        player = server.addPlayer()
        player.teleport(here())
        module = NpcModule { platform }
        module.onEnable()
    }

    @AfterTest
    fun stop() {
        module.onDisable()
        MockBukkit.unmock()
    }

    private fun here(x: Double = 0.5, z: Double = 0.5) = Location(world, x, 64.0, z)

    private fun npc(name: String = "Guide", location: Location = here()): Npc = module.create(plugin, location, name)

    /** An NPC that [player] is looking at, with nothing left to check. */
    private fun visible(name: String = "Guide"): Npc {
        platform.send(player, here())
        return npc(name).also { platform.take() }
    }

    private val name get() = player.name

    private fun load(location: Location = here()) =
        server.pluginManager.callEvent(PlayerChunkLoadEvent(location.chunk, player))

    @Test
    fun `an NPC appears only to who has its chunk`() {
        val other = server.addPlayer()
        platform.send(player, here())

        npc()

        assertEquals(listOf("spawn:$name:Guide"), platform.take())
        assertTrue(other.name != name)
    }

    @Test
    fun `it appears when the chunk is sent and leaves when it is dropped`() {
        npc()
        assertEquals(emptyList(), platform.take())

        load()
        load()
        server.pluginManager.callEvent(PlayerChunkUnloadEvent(here().chunk, player))

        assertEquals(listOf("spawn:$name:Guide", "despawn:$name:Guide"), platform.take())
    }

    @Test
    fun `a viewer is forgotten on respawn, on a world change and on leaving`() {
        val npc = visible()
        val elsewhere = server.addSimpleWorld("other")

        server.pluginManager.callEvent(
            PlayerPostRespawnEvent(player, here(), false, false, false, PlayerRespawnEvent.RespawnReason.DEATH),
        )
        assertEquals(listOf("despawn:$name:Guide"), platform.take())
        load()
        assertEquals(listOf("spawn:$name:Guide"), platform.take())

        player.teleport(Location(elsewhere, 0.0, 64.0, 0.0))
        server.pluginManager.callEvent(PlayerChangedWorldEvent(player, world))
        assertEquals(listOf("despawn:$name:Guide"), platform.take())

        player.teleport(here())
        load()
        platform.take()
        player.disconnect()
        npc.teleport(here(1.5))
        npc.remove()
        assertEquals(emptyList(), platform.take())
    }

    @Test
    fun `teleport moves it for who keeps seeing it and swaps the rest`() {
        val npc = visible()
        val far = server.addPlayer()
        far.teleport(here())
        platform.send(far, here(100.5))

        npc.teleport(here(1.5))
        assertEquals(listOf("move:$name:Guide"), platform.take())

        npc.teleport(here(100.5))

        assertEquals(listOf("despawn:$name:Guide", "spawn:${far.name}:Guide"), platform.take())
        assertEquals(100.5, npc.location.x)
    }

    @Test
    fun `remove despawns once and the NPC stays dead`() {
        val npc = visible()

        npc.remove()
        npc.remove()
        npc.teleport(here(1.5))
        load()

        assertEquals(listOf("despawn:$name:Guide"), platform.take())
        assertTrue(npc.isRemoved)
    }

    @Test
    fun `disabling an owner removes only its NPCs`() {
        val mine = visible()
        val theirs = module.create(MockBukkit.createMockPlugin("Other"), here(), "Theirs")
        platform.take()

        module.onOwnerDisable(plugin)

        assertEquals(listOf("despawn:$name:Guide"), platform.take())
        assertTrue(mine.isRemoved)
        assertTrue(!theirs.isRemoved)
    }

    @Test
    fun `unloading a world removes its NPCs`() {
        val npc = visible()

        server.pluginManager.callEvent(WorldUnloadEvent(world))

        assertTrue(npc.isRemoved)
    }

    @Test
    fun `invalid NPCs are rejected`() {
        assertFailsWith<IllegalArgumentException> { npc("") }
        assertFailsWith<IllegalArgumentException> { npc("x".repeat(17)) }
        assertFailsWith<IllegalArgumentException> { npc(location = Location(null, 0.0, 0.0, 0.0)) }
        npc("x".repeat(16))
        server.pluginManager.disablePlugin(plugin)
        assertFailsWith<IllegalArgumentException> { npc() }
    }

    @Test
    fun `creating off the main thread fails`() {
        var failure: Throwable? = null

        thread { failure = runCatching { npc() }.exceptionOrNull() }.join()

        assertNotNull(failure as? IllegalStateException)
    }

    @Test
    fun `the server gets no entity and no player`() {
        val entities = world.entities.size
        val players = server.onlinePlayers.size

        visible()

        assertEquals(entities, world.entities.size)
        assertEquals(players, server.onlinePlayers.size)
    }

    @Test
    fun `a module that cannot load says why`() {
        val broken = NpcModule { error("wrong version") }

        val failure = assertFailsWith<IllegalStateException> { broken.onEnable() }

        assertTrue("wrong version" in failure.message!!)
    }

    private val clicks = mutableListOf<NpcClick>()

    private fun click(
        npc: Npc,
        attack: Boolean = false,
        hand: EquipmentSlot = EquipmentSlot.HAND,
        id: Int = npc.state.entityId,
        who: PlayerMock = player,
    ) = server.pluginManager.callEvent(PlayerUseUnknownEntityEvent(who, id, attack, hand, null))

    private fun clickable(): Npc = visible().also { npc -> npc.onClick { clicks += it } }

    private fun tick() = server.scheduler.performTicks(1)

    @Test
    fun `left and right clicks arrive`() {
        val npc = clickable()

        click(npc, attack = true)
        tick()
        click(npc)

        assertEquals(listOf(true, false), clicks.map { it.isAttack })
        assertEquals(listOf(player to npc), clicks.map { it.player to it.npc }.distinct())
    }

    @Test
    fun `the off hand and unknown ids run nothing`() {
        val npc = clickable()

        click(npc, hand = EquipmentSlot.OFF_HAND)
        click(npc, id = -1)

        assertEquals(0, clicks.size)
    }

    @Test
    fun `a player clicks once per tick`() {
        val npc = clickable()

        click(npc)
        click(npc)
        assertEquals(1, clicks.size)
        tick()
        click(npc)

        assertEquals(2, clicks.size)
    }

    @Test
    fun `who does not see it, or is too far, is ignored`() {
        val npc = clickable()
        val stranger = server.addPlayer()
        stranger.teleport(here())

        click(npc, who = stranger)
        player.teleport(here(7.0))
        click(npc)

        assertEquals(0, clicks.size)
    }

    @Test
    fun `a click can remove the NPC`() {
        val npc = visible()
        npc.onClick { it.npc.remove() }

        click(npc)
        tick()
        click(npc)

        assertEquals(listOf("despawn:$name:Guide"), platform.take())
    }

    @Test
    fun `a failing click is logged to the owner`() {
        val records = mutableListOf<LogRecord>()
        plugin.logger.addHandler(object : Handler() {
            override fun publish(record: LogRecord) {
                records += record
            }
            override fun flush() {}
            override fun close() {}
        })
        val npc = visible()
        npc.onClick { error("boom") }

        click(npc)

        assertEquals("boom", records.single().thrown.message)
    }
}
