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

    /** Puts it somewhere else, in any world. */
    public fun teleport(location: Location) {
        module.teleport(this, location)
    }

    public fun remove() {
        module.remove(this)
    }
}
