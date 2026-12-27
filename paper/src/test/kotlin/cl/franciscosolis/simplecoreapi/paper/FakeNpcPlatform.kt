package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.paper.modules.npc.NpcPlatform
import cl.franciscosolis.simplecoreapi.paper.modules.npc.NpcState
import org.bukkit.Chunk
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player

/** Writes down what would have been sent, as `method:player:npc`. */
internal class FakeNpcPlatform : NpcPlatform {

    val calls = mutableListOf<String>()
    val teams = mutableListOf<String>()
    private val sent = mutableMapOf<Player, MutableSet<Pair<World, Long>>>()
    private var lastId = 1000

    /** The state given to the last call, to look at what a viewer would get. */
    var lastState: NpcState? = null

    fun send(player: Player, location: Location) {
        sent.getOrPut(player) { mutableSetOf() } += key(location)
    }

    fun forget(player: Player, location: Location) {
        sent[player]?.remove(key(location))
    }

    /** The calls since the last time this was asked. */
    fun take(): List<String> = calls.toList().also { calls.clear() }

    private fun key(location: Location) =
        location.world!! to Chunk.getChunkKey(location.blockX shr 4, location.blockZ shr 4)

    private fun record(method: String, player: Player, npc: NpcState) {
        lastState = npc
        calls += "$method:${player.name}:${npc.name}"
    }

    override fun nextEntityId(world: World): Int = ++lastId
    override fun isChunkSent(player: Player, location: Location) =
        player.world == location.world && sent[player]?.contains(key(location)) == true

    override fun spawn(player: Player, npc: NpcState) = record("spawn", player, npc)
    override fun despawn(player: Player, npc: NpcState) = record("despawn", player, npc)
    override fun joinTeam(player: Player, name: String, nameVisible: Boolean) {
        teams += "join:${player.name}:$name:${if (nameVisible) "shown" else "hidden"}"
    }

    override fun leaveTeam(player: Player, name: String) {
        teams += "leave:${player.name}:$name"
    }
    override fun move(player: Player, npc: NpcState) = record("move", player, npc)
    override fun look(player: Player, npc: NpcState, yaw: Float, pitch: Float) = record("look", player, npc)
    override fun metadata(player: Player, npc: NpcState) = record("metadata", player, npc)
    override fun swing(player: Player, npc: NpcState) = record("swing", player, npc)
}
