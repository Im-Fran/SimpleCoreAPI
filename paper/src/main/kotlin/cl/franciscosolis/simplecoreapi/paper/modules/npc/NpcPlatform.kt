package cl.franciscosolis.simplecoreapi.paper.modules.npc

import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import java.util.UUID

/** What a viewer of an NPC has to be told about it. */
internal class NpcState(
    val entityId: Int,
    val uuid: UUID,
    val name: String,
    val skin: Skin?,
    val nameVisible: Boolean,
    var location: Location,
    var sneaking: Boolean = false,
)

/** Everything the NPC logic needs from the server. [NmsNpcPlatform] is the real one. */
internal interface NpcPlatform {
    fun nextEntityId(world: World): Int
    fun isChunkSent(player: Player, location: Location): Boolean
    fun spawn(player: Player, npc: NpcState)
    fun despawn(player: Player, npc: NpcState)

    /** Lets the name of an NPC that hid it be shown again. */
    fun showName(player: Player, npc: NpcState)

    /** Sends the position and rotation of [NpcState.location]. */
    fun move(player: Player, npc: NpcState)
    fun look(player: Player, npc: NpcState, yaw: Float, pitch: Float)

    /** Sends the skin layers and the pose. */
    fun metadata(player: Player, npc: NpcState)
    fun swing(player: Player, npc: NpcState)
}
