package cl.franciscosolis.simplecoreapi.modules.chat

import java.util.UUID
import kotlin.time.Duration

/**
 * The clickable chat messages waiting for a click. Used by the `ChatModule` of each platform.
 *
 * Each message belongs to one player, accepts one click among all its buttons and expires. Later
 * clicks get its `dead` handler, so the player can be told. Unlike dialogs, several can be waiting
 * for the same player; the oldest is forgotten past [LIMIT].
 */
public class PendingButtons<H : Any>(private val nanoTime: () -> Long = System::nanoTime) {

    private class Entry<H>(
        val owner: Any,
        val player: UUID,
        val created: Long,
        val timeout: Long,
        val handlers: List<H>,
        val dead: H?,
    ) {
        var used = false
    }

    private val entries = LinkedHashMap<UUID, Entry<H>>()

    /** Number of messages remembered, the dead ones included. */
    public val size: Int
        @Synchronized get() = entries.size

    /**
     * [dead] is what a click gets once the message was used or expired.
     *
     * @return the unpredictable id of the message, to put in each button with its index.
     */
    @Synchronized
    public fun register(owner: Any, player: UUID, timeout: Duration, handlers: List<H>, dead: H? = null): UUID {
        require(timeout.isPositive()) { "Invalid timeout: $timeout" }
        entries.entries.filter { it.value.player == player }.dropLast(LIMIT - 1).forEach { entries.remove(it.key) }
        val id = UUID.randomUUID()
        entries[id] = Entry(owner, player, nanoTime(), timeout.inWholeNanoseconds, handlers.toList(), dead)
        return id
    }

    /**
     * @return the handler of button [index] the first time [player] clicks message [id] in time, its
     * `dead` handler afterwards, and `null` if the message is not theirs or was forgotten.
     */
    @Synchronized
    public fun take(player: UUID, id: UUID, index: Int): H? {
        val entry = entries[id]?.takeIf { it.player == player } ?: return null
        val handler = entry.handlers.getOrNull(index) ?: return null
        if (entry.used || nanoTime() - entry.created >= entry.timeout) return entry.dead
        entry.used = true
        return handler
    }

    @Synchronized
    public fun discardPlayer(player: UUID) {
        entries.values.removeIf { it.player == player }
    }

    @Synchronized
    public fun discardOwner(owner: Any) {
        entries.values.removeIf { it.owner == owner }
    }

    @Synchronized
    public fun clear() {
        entries.clear()
    }

    public companion object {
        /** Messages a player can have waiting. */
        public const val LIMIT: Int = 50
    }
}
