package cl.franciscosolis.simplecoreapi.spigot.modules.hologram

import cl.franciscosolis.simplecoreapi.spigot.SpigotBootstrap
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.util.UUID

/**
 * A floating text or item, created with [HologramModule]. It is not saved in the world: it lasts
 * until [remove] is called or its plugin is disabled, and comes back whenever its chunk loads.
 *
 * Use it from the main thread. Once removed, every call does nothing.
 */
// The public calls on a hologram plus what the module needs to follow its chunk.
@Suppress("TooManyFunctions")
public sealed class Hologram(
    /** The plugin that owns it. */
    public val plugin: Plugin,
    location: Location,
    private val onRemove: (Hologram) -> Unit,
) {

    private var position = location.clone()
    private var entity: Display? = null

    /** Who was shown or hidden, until they leave. */
    private val viewers = HashMap<UUID, Boolean>()

    public val location: Location
        get() = position.clone()

    public var isRemoved: Boolean = false
        private set

    /** Whether players see it unless told otherwise with [show] and [hide]. */
    public var visibleByDefault: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            // Showing and hiding are relative to this value: start over.
            despawn()
            spawnIfLoaded()
        }

    public fun teleport(location: Location) {
        if (isRemoved) return
        requireNotNull(location.world) { "The location has no world" }
        val sameWorld = location.world == position.world
        position = location.clone()
        if (sameWorld && isChunkLoaded() && entity?.isValid == true) {
            entity?.teleport(position)
        } else {
            despawn()
            spawnIfLoaded()
        }
    }

    public fun show(player: Player) {
        setVisible(player, true)
    }

    public fun hide(player: Player) {
        setVisible(player, false)
    }

    public fun remove() {
        if (isRemoved) return
        isRemoved = true
        despawn()
        viewers.clear()
        onRemove(this)
    }

    /** Creates the entity of this hologram, running [setup] before it is added to the world. */
    internal abstract fun create(location: Location, setup: (Display) -> Unit): Display

    internal fun isAt(world: UUID, chunkX: Int, chunkZ: Int): Boolean =
        position.world?.uid == world && chunk() == chunkX to chunkZ

    internal fun isIn(world: UUID): Boolean = position.world?.uid == world

    internal fun forget(player: UUID) {
        viewers.remove(player)
    }

    internal fun spawnIfLoaded() {
        if (isRemoved || entity?.isValid == true || !isChunkLoaded()) return
        despawn()
        val spawned = create(position) {
            it.isPersistent = false
            if (!visibleByDefault) it.isVisibleByDefault = false
            it.billboard = Display.Billboard.CENTER
        }
        entity = spawned
        viewers.forEach { (id, visible) -> Bukkit.getPlayer(id)?.let { apply(it, spawned, visible) } }
    }

    internal fun despawn() {
        entity?.remove()
        entity = null
    }

    private fun chunk() = (position.blockX shr CHUNK_BITS) to (position.blockZ shr CHUNK_BITS)

    private fun isChunkLoaded(): Boolean {
        val (x, z) = chunk()
        return position.world?.isChunkLoaded(x, z) == true
    }

    private fun setVisible(player: Player, visible: Boolean) {
        if (isRemoved) return
        viewers[player.uniqueId] = visible
        entity?.let { apply(player, it, visible) }
    }

    private fun apply(player: Player, entity: Display, visible: Boolean) {
        val plugin = SpigotBootstrap.instance
        if (visible) player.showEntity(plugin, entity) else player.hideEntity(plugin, entity)
    }

    /** The entity, for the subclasses to push their content to. */
    internal val display: Display?
        get() = entity
}

private const val CHUNK_BITS = 4

/** A floating text, with `§` color codes already applied. `\n` breaks lines. */
public class TextHologram internal constructor(
    plugin: Plugin,
    location: Location,
    text: String,
    onRemove: (Hologram) -> Unit,
) : Hologram(plugin, location, onRemove) {

    public var text: String = text
        set(value) {
            field = value
            (display as? TextDisplay)?.setText(value)
        }

    override fun create(location: Location, setup: (Display) -> Unit): Display =
        requireNotNull(location.world).spawn(location, TextDisplay::class.java) {
            setup(it)
            it.setText(text)
        }
}

/** A floating item. */
public class ItemHologram internal constructor(
    plugin: Plugin,
    location: Location,
    item: ItemStack,
    onRemove: (Hologram) -> Unit,
) : Hologram(plugin, location, onRemove) {

    private var stack = item.clone()

    /** A copy: assign it again to change what is shown. */
    public var item: ItemStack
        get() = stack.clone()
        set(value) {
            stack = value.clone()
            (display as? ItemDisplay)?.setItemStack(stack)
        }

    override fun create(location: Location, setup: (Display) -> Unit): Display =
        requireNotNull(location.world).spawn(location, ItemDisplay::class.java) {
            setup(it)
            it.setItemStack(stack)
        }
}
