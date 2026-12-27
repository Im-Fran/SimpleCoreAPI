package cl.franciscosolis.simplecoreapi.paper.modules.npc

import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import io.netty.buffer.Unpooled
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.Avatar
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.PositionPath
import net.minecraft.world.entity.Pose
import net.minecraft.world.item.component.SwingAnimation
import net.minecraft.world.level.GameType
import net.minecraft.world.phys.Vec3
import net.minecraft.world.scores.PlayerTeam
import net.minecraft.world.scores.Scoreboard
import net.minecraft.world.scores.Team
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import java.util.EnumSet

private const val MINECRAFT_VERSION = "26.3"

/** All the skin layers: cape, jacket, sleeves, trousers and hat. */
private const val ALL_SKIN_LAYERS: Byte = 0x7F

/** Bit of the shared entity flags that says the shift key is down. */
private const val SNEAKING_FLAG: Byte = 0x02

/**
 * Fake players made of packets: the server has no entity for them.
 *
 * The only code of the module tied to a Minecraft version.
 */
internal class NmsNpcPlatform : NpcPlatform {

    private val flagsData: EntityDataAccessor<Byte>
    private val poseData: EntityDataAccessor<Pose>

    init {
        // A packet that does not match the server disconnects the player, so fail before sending any.
        val version = Bukkit.getMinecraftVersion()
        check(version == MINECRAFT_VERSION || version.startsWith("$MINECRAFT_VERSION.")) {
            "This server runs Minecraft $version, NPCs only support $MINECRAFT_VERSION"
        }
        flagsData = entityData("DATA_SHARED_FLAGS_ID")
        poseData = entityData("DATA_POSE")
    }

    @Suppress("DEPRECATION")
    override fun nextEntityId(world: World): Int = Bukkit.getUnsafe().nextEntityId(world)

    override fun isChunkSent(player: Player, location: Location): Boolean =
        player.world == location.world &&
            player.isChunkSent(Chunk.getChunkKey(location.blockX shr 4, location.blockZ shr 4))

    override fun spawn(player: Player, npc: NpcState) {
        val textures = npc.skin?.let { ImmutableMultimap.of("textures", Property("textures", it.value, it.signature)) }
            ?: ImmutableMultimap.of()
        val info = ClientboundPlayerInfoUpdatePacket.Entry(
            npc.uuid, GameProfile(npc.uuid, npc.name, PropertyMap(textures)),
            false, // not listed in TAB
            0, GameType.SURVIVAL, null, true, 0, null,
        )
        // The client needs the profile before the entity, or it does not draw it.
        player.send(
            ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(
                    ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
                ),
                info,
            ),
        )
        val at = npc.location
        player.send(
            ClientboundAddEntityPacket(
                npc.entityId, npc.uuid, at.x, at.y, at.z, at.pitch, at.yaw,
                EntityTypes.PLAYER, 0, Vec3.ZERO, at.yaw.toDouble(),
            ),
        )
        metadata(player, npc)
    }

    override fun despawn(player: Player, npc: NpcState) {
        player.send(ClientboundRemoveEntitiesPacket(npc.entityId))
        player.send(ClientboundPlayerInfoRemovePacket(listOf(npc.uuid)))
    }

    override fun joinTeam(player: Player, name: String, nameVisible: Boolean) {
        player.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team(name, nameVisible), true))
    }

    override fun leaveTeam(player: Player, name: String) {
        player.send(ClientboundSetPlayerTeamPacket.createRemovePacket(team(name, true)))
    }

    override fun move(player: Player, npc: NpcState) {
        val at = npc.location
        player.send(
            ClientboundEntityPositionSyncPacket(npc.entityId, PositionPath.of(Vec3(at.x, at.y, at.z)), at.yaw, at.pitch, true),
        )
        player.send(head(npc.entityId, at.yaw))
    }

    override fun look(player: Player, npc: NpcState, yaw: Float, pitch: Float) {
        player.send(ClientboundMoveEntityPacket.Rot(npc.entityId, Mth.packDegrees(yaw), Mth.packDegrees(pitch), true))
        player.send(head(npc.entityId, yaw))
    }

    override fun metadata(player: Player, npc: NpcState) {
        val values = listOf(
            SynchedEntityData.DataValue.create(Avatar.DATA_PLAYER_MODE_CUSTOMISATION, ALL_SKIN_LAYERS),
            SynchedEntityData.DataValue.create(flagsData, if (npc.sneaking) SNEAKING_FLAG else 0),
            SynchedEntityData.DataValue.create(poseData, if (npc.sneaking) Pose.CROUCHING else Pose.STANDING),
        )
        player.send(ClientboundSetEntityDataPacket(npc.entityId, values))
    }

    override fun swing(player: Player, npc: NpcState) {
        player.send(ClientboundSwingAnimationPacket(npc.entityId, InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT))
    }

    private fun Player.send(packet: Packet<*>) {
        (this as CraftPlayer).handle.connection.send(packet)
    }

    /** The public constructor wants an entity, which there is none, so it is read back from its own format. */
    private fun head(entityId: Int, yaw: Float): ClientboundRotateHeadPacket {
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        buffer.writeVarInt(entityId)
        buffer.writeByte(Mth.packDegrees(yaw).toInt())
        return ClientboundRotateHeadPacket.STREAM_CODEC.decode(buffer)
    }

    /**
     * A team that only exists on the client. Teams list names, and a name is in one of them, so there
     * is one per name.
     */
    private fun team(name: String, nameVisible: Boolean): PlayerTeam {
        val team = PlayerTeam(Scoreboard(), "sc_npc_$name")
        team.collisionRule = Team.CollisionRule.NEVER
        if (!nameVisible) team.nameTagVisibility = Team.Visibility.NEVER
        team.players.add(name)
        return team
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> entityData(field: String): EntityDataAccessor<T> =
        Entity::class.java.getDeclaredField(field).apply { isAccessible = true }.get(null) as EntityDataAccessor<T>
}
