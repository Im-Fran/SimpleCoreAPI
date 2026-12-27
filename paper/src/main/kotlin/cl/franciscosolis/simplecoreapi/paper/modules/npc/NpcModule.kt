package cl.franciscosolis.simplecoreapi.paper.modules.npc

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.paper.hostPlugin
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent
import io.papermc.paper.event.packet.PlayerChunkLoadEvent
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import java.util.UUID
import java.util.logging.Level

/** Farther than any reach, to drop clicks a modified client makes up. */
private const val MAX_CLICK_DISTANCE = 6.0

private const val LOOK_DISTANCE = 8.0
private const val LOOK_EVERY_TICKS = 2
private const val EYE_HEIGHT = 1.62
private const val SNEAKING_EYE_HEIGHT = 1.27

/**
 * Lobby NPCs: fake players that clients, and their mods, take for real ones.
 *
 * ```kotlin
 * val npc = requireModule<NpcModule>().create(plugin, location, "Guide")
 * ```
 *
 * They never show in the player list nor in `Bukkit.getOnlinePlayers()`, have no physics and are
 * removed when their plugin is disabled. Each player sees an NPC while its chunk is sent to them.
 *
 * Only Paper 26.3, and from the main thread.
 */
public class NpcModule internal constructor(private val factory: () -> NpcPlatform) : Module {

    public constructor() : this(::NmsNpcPlatform)

    private lateinit var platform: NpcPlatform
    private val listener = NpcListener()

    /** By entity id. */
    private val npcs = LinkedHashMap<Int, Npc>()

    /** The tick of the last click of each player. */
    private val lastClicks = mutableMapOf<Player, Int>()

    /** Only while some NPC walks or looks. */
    private var task: BukkitTask? = null
    private var ticks = 0

    override fun onEnable() {
        // A wrong server version shows up as anything, including a missing class.
        platform = runCatching(factory).getOrElse {
            throw IllegalStateException("NpcModule supports Paper 26.3 only: ${it.message}", it)
        }
        Bukkit.getPluginManager().registerEvents(listener, hostPlugin())
    }

    /**
     * A new NPC owned by [plugin], standing at [location].
     *
     * [name] has 1 to 16 characters. Without a [skin] the client uses a default one.
     * [nameVisible] shows the name above its head.
     */
    public fun create(
        plugin: Plugin,
        location: Location,
        name: String,
        skin: Skin? = null,
        nameVisible: Boolean = true,
    ): Npc {
        check(Bukkit.isPrimaryThread()) { "NPCs can only be used from the main thread" }
        require(plugin.isEnabled) { "${plugin.name} is disabled" }
        require(name.length in 1..16) { "An NPC name has 1 to 16 characters, not \"$name\"" }
        val world = requireNotNull(location.world) { "The location of an NPC needs a world" }

        // Version 2, which no account uses.
        val random = UUID.randomUUID()
        val uuid = UUID(random.mostSignificantBits and 0xF000L.inv() or 0x2000L, random.leastSignificantBits)
        val state = NpcState(platform.nextEntityId(world), uuid, name, skin, nameVisible, location.clone())
        val npc = Npc(this, plugin, state)
        npcs[state.entityId] = npc
        Bukkit.getOnlinePlayers().forEach { if (platform.isChunkSent(it, state.location)) show(npc, it) }
        return npc
    }

    internal fun teleport(npc: Npc, location: Location) {
        if (npc.isRemoved) return
        requireNotNull(location.world) { "The location of an NPC needs a world" }
        npc.stop()
        relocate(npc, location.clone())
    }

    internal fun remove(npc: Npc) {
        if (npc.isRemoved) return
        npc.isRemoved = true
        npcs.remove(npc.state.entityId)
        npc.viewers.toList().forEach { hide(npc, it) }
    }

    internal fun walk(npc: Npc, points: List<Location>, speed: Double, loop: Boolean) {
        if (npc.isRemoved) return
        val at = npc.state.location
        require(points.all { it.world == at.world }) { "A route stays in the world of the NPC" }
        npc.route = Route(at.toVector(), points.map { it.toVector() }, speed, loop, at.yaw)
        startTicking(npc)
    }

    internal fun metadata(npc: Npc) {
        npc.viewers.forEach { platform.metadata(it, npc.state) }
    }

    internal fun swing(npc: Npc) {
        npc.viewers.forEach { platform.swing(it, npc.state) }
    }

    internal fun startTicking(npc: Npc) {
        if (npc.isRemoved || task != null) return
        task = Bukkit.getScheduler().runTaskTimer(hostPlugin(), Runnable { tick() }, 1L, 1L)
    }

    private fun tick() {
        ticks++
        npcs.values.toList().forEach { npc ->
            val route = npc.route
            if (route != null) {
                step(npc, route)
            } else if (npc.lookAtViewers && ticks % LOOK_EVERY_TICKS == 0) {
                look(npc)
            }
        }
        if (npcs.values.none { it.route != null || it.lookAtViewers }) stopTicking()
    }

    private fun step(npc: Npc, route: Route) {
        val next = route.next()
        if (next == null) {
            npc.route = null
            return
        }
        val at = next.position
        relocate(npc, Location(npc.state.location.world, at.x, at.y, at.z, next.yaw, 0f))
    }

    private fun look(npc: Npc) {
        val at = npc.state.location
        val eyes = Vector(at.x, at.y + if (npc.state.sneaking) SNEAKING_EYE_HEIGHT else EYE_HEIGHT, at.z)
        npc.viewers.forEach { player ->
            if (player.world != at.world || player.location.distanceSquared(at) >= LOOK_DISTANCE * LOOK_DISTANCE) return@forEach
            val (yaw, pitch) = facing(eyes, player.eyeLocation.toVector())
            platform.look(player, npc.state, yaw, pitch)
        }
    }

    private fun stopTicking() {
        task?.cancel()
        task = null
    }

    override fun onOwnerDisable(owner: Any) {
        npcs.values.filter { it.owner === owner }.forEach(::remove)
    }

    override fun onDisable() {
        npcs.values.toList().forEach(::remove)
        stopTicking()
        HandlerList.unregisterAll(listener)
    }

    /** Moves [npc] and tells everyone: who had it, who loses it and who gets it. */
    private fun relocate(npc: Npc, location: Location) {
        npc.state.location = location
        Bukkit.getOnlinePlayers().forEach { player ->
            val sees = platform.isChunkSent(player, location)
            when {
                player !in npc.viewers -> if (sees) show(npc, player)
                sees -> platform.move(player, npc.state)
                else -> hide(npc, player)
            }
        }
    }

    private fun click(player: Player, entityId: Int, isAttack: Boolean) {
        val npc = npcs[entityId] ?: return
        // The id comes from the client.
        if (player !in npc.viewers || player.world != npc.state.location.world) return
        if (player.location.distanceSquared(npc.state.location) > MAX_CLICK_DISTANCE * MAX_CLICK_DISTANCE) return
        // One click of the mouse can arrive as several events.
        if (lastClicks.put(player, Bukkit.getCurrentTick()) == Bukkit.getCurrentTick()) return
        val action = npc.clickAction ?: return
        runCatching { action(NpcClick(player, npc, isAttack)) }.onFailure {
            npc.owner.logger.log(Level.SEVERE, "Click on NPC ${npc.name} failed", it)
        }
    }

    private fun show(npc: Npc, player: Player) {
        if (!npc.viewers.add(player)) return
        platform.spawn(player, npc.state)
        syncTeam(player, npc.name)
    }

    private fun hide(npc: Npc, player: Player) {
        if (!npc.viewers.remove(player)) return
        platform.despawn(player, npc.state)
        syncTeam(player, npc.name)
    }

    private fun syncTeam(player: Player, name: String) {
        // The one being removed is already out of the viewers, or out of the registry.
        val seen = npcs.values.filter { it.name == name && player in it.viewers }
        if (seen.isEmpty()) {
            platform.leaveTeam(player, name)
        } else {
            platform.joinTeam(player, name, seen.all { it.state.nameVisible })
        }
    }

    private fun npcsIn(chunk: Chunk): List<Npc> = npcs.values.filter {
        val at = it.state.location
        at.world == chunk.world && at.blockX shr 4 == chunk.x && at.blockZ shr 4 == chunk.z
    }

    private inner class NpcListener : Listener {

        @EventHandler
        fun onChunkSent(event: PlayerChunkLoadEvent) {
            npcsIn(event.chunk).forEach { show(it, event.player) }
        }

        @EventHandler
        fun onChunkDropped(event: PlayerChunkUnloadEvent) {
            npcsIn(event.chunk).forEach { hide(it, event.player) }
        }

        // The client starts over with an empty world, and the chunks are sent again.
        @EventHandler
        fun onRespawn(event: PlayerPostRespawnEvent) {
            npcs.values.forEach { hide(it, event.player) }
        }

        @EventHandler
        fun onWorldChange(event: PlayerChangedWorldEvent) {
            npcs.values.filter { it.state.location.world != event.player.world }.forEach { hide(it, event.player) }
        }

        @EventHandler
        fun onClick(event: PlayerUseUnknownEntityEvent) {
            if (event.hand == EquipmentSlot.HAND) click(event.player, event.entityId, event.isAttack)
        }

        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            npcs.values.forEach { it.viewers.remove(event.player) }
            lastClicks.remove(event.player)
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onWorldUnload(event: WorldUnloadEvent) {
            npcs.values.filter { it.state.location.world == event.world }.forEach(::remove)
        }
    }
}
