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

    /**
     * Puts everyone called [name] in a team that nobody collides with, on the client of [player], so
     * that NPCs walking by do not push it. [nameVisible] shows the name above their heads.
     */
    fun joinTeam(player: Player, name: String, nameVisible: Boolean)
    fun leaveTeam(player: Player, name: String)

    /** Sends the position and rotation of [NpcState.location]. */
    fun move(player: Player, npc: NpcState)
    fun look(player: Player, npc: NpcState, yaw: Float, pitch: Float)

    /** Sends the skin layers and the pose. */
    fun metadata(player: Player, npc: NpcState)
    fun swing(player: Player, npc: NpcState)
}
