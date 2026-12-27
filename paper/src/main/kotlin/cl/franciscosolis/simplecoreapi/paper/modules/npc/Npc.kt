package cl.franciscosolis.simplecoreapi.paper.modules.npc

import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** A click on an NPC. [isAttack] is `true` for the left button. */
public data class NpcClick(public val player: Player, public val npc: Npc, public val isAttack: Boolean)

/**
 * A fake player, made by [NpcModule.create]. The server has no entity for it: it only exists on the
 * clients of who can see it.
 *
 * Call it from the main thread. Nothing happens once it [isRemoved].
 */
public class Npc internal constructor(
    private val module: NpcModule,
    public val owner: Plugin,
    internal val state: NpcState,
) {

    internal val viewers: MutableSet<Player> = mutableSetOf()

    /** The profile name, which is what mods show. */
    public val name: String get() = state.name

    /** A copy of where it is. */
    public val location: Location get() = state.location.clone()

    public var isRemoved: Boolean = false
        internal set

    internal var clickAction: ((NpcClick) -> Unit)? = null

    /** Runs [action] when a player clicks it, replacing the previous one. */
    public fun onClick(action: (NpcClick) -> Unit) {
        clickAction = action
    }

    internal var route: Route? = null

    /** Turns its head, on each viewer's client, to that viewer when nearby. It does not while walking. */
    public var lookAtViewers: Boolean = false
        set(value) {
            field = value
            if (value) module.startTicking(this)
        }

    public var sneaking: Boolean
        get() = state.sneaking
        set(value) {
            if (isRemoved || value == state.sneaking) return
            state.sneaking = value
            module.metadata(this)
        }

    /**
     * Walks in straight lines from where it is through [points], at [speed] blocks per second. With
     * [loop] it goes from the last point back to the first one. There is no pathfinding.
     */
    public fun walk(points: List<Location>, speed: Double = 4.3, loop: Boolean = false) {
        module.walk(this, points, speed, loop)
    }

    /** Stops walking where it is. */
    public fun stop() {
        route = null
    }

    /** Swings its main arm once. */
    public fun swing() {
        module.swing(this)
    }

    /** Puts it somewhere else, in any world, and stops walking. */
    public fun teleport(location: Location) {
        module.teleport(this, location)
    }

    public fun remove() {
        module.remove(this)
    }
}
