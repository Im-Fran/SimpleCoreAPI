package cl.franciscosolis.simplecoreapi.modules.dialog

import java.util.UUID
import kotlin.time.Duration

/**
 * Dialogs waiting for an answer. Used by the `DialogModule` of each platform.
 *
 * Each entry is bound to one player, answered at most once and expires. A player only sees one
 * dialog at a time, so registering another one for them forgets the previous one.
 */
public class PendingResponses<H : Any>(private val nanoTime: () -> Long = System::nanoTime) {

    private class Entry<H>(val id: UUID, val owner: Any, val created: Long, val timeout: Long, val handler: H)

    private val entries = HashMap<UUID, Entry<H>>()

    /** Number of dialogs waiting. */
    public val size: Int
        @Synchronized get() = entries.size

    /** @return the unpredictable id the answer has to carry. */
    @Synchronized
    public fun register(owner: Any, player: UUID, timeout: Duration, handler: H): UUID {
        require(timeout.isPositive()) { "Invalid timeout: $timeout" }
        val now = nanoTime()
        // Some dialogs are never answered, such as a form closed with Escape:
        // expired ones are dropped here, without timers.
        entries.values.removeIf { now - it.created >= it.timeout }
        val id = UUID.randomUUID()
        entries[player] = Entry(id, owner, now, timeout.inWholeNanoseconds, handler)
        return id
    }

    /** @return the handler, once, if [player] is the one dialog [id] was registered for. */
    @Synchronized
    public fun take(player: UUID, id: UUID): H? {
        val entry = entries[player]?.takeIf { it.id == id } ?: return null
        entries.remove(player)
        return entry.handler.takeIf { nanoTime() - entry.created < entry.timeout }
    }

    @Synchronized
    public fun discardPlayer(player: UUID) {
        entries.remove(player)
    }

    @Synchronized
    public fun discardOwner(owner: Any) {
        entries.values.removeIf { it.owner == owner }
    }

    @Synchronized
    public fun clear() {
        entries.clear()
    }
}
