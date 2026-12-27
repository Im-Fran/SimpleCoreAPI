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
import java.util.UUID
import java.util.logging.Level

/** Farther than any reach, to drop clicks a modified client makes up. */
private const val MAX_CLICK_DISTANCE = 6.0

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
        relocate(npc, location.clone())
    }

    internal fun remove(npc: Npc) {
        if (npc.isRemoved) return
        npc.isRemoved = true
        npcs.remove(npc.state.entityId)
        npc.viewers.toList().forEach { hide(npc, it) }
    }

    override fun onOwnerDisable(owner: Any) {
        npcs.values.filter { it.owner === owner }.forEach(::remove)
    }

    override fun onDisable() {
        npcs.values.toList().forEach(::remove)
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
        if (npc.viewers.add(player)) platform.spawn(player, npc.state)
    }

    private fun hide(npc: Npc, player: Player) {
        if (npc.viewers.remove(player)) platform.despawn(player, npc.state)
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
