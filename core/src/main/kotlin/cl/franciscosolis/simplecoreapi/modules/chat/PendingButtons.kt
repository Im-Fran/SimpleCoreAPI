package cl.franciscosolis.simplecoreapi.modules.chat

import java.util.UUID
import kotlin.time.Duration

/**
 * The clickable chat messages waiting for a click. Used by the `ChatModule` of each platform.
 *
 * Each message belongs to one player, accepts one click among all its buttons and expires. Unlike
 * dialogs, several can be waiting for the same player; the oldest is forgotten past [LIMIT].
 */
public class PendingButtons<H : Any>(private val nanoTime: () -> Long = System::nanoTime) {

    private class Entry<H>(val owner: Any, val player: UUID, val created: Long, val timeout: Long, val handlers: List<H>)

    private val entries = LinkedHashMap<UUID, Entry<H>>()

    /** Number of messages waiting. */
    public val size: Int
        @Synchronized get() = entries.size

    /** @return the unpredictable id of the message, to put in each button with its index. */
    @Synchronized
    public fun register(owner: Any, player: UUID, timeout: Duration, handlers: List<H>): UUID {
        require(timeout.isPositive()) { "Invalid timeout: $timeout" }
        val now = nanoTime()
        entries.values.removeIf { now - it.created >= it.timeout }
        entries.entries.filter { it.value.player == player }.dropLast(LIMIT - 1).forEach { entries.remove(it.key) }
        val id = UUID.randomUUID()
        entries[id] = Entry(owner, player, now, timeout.inWholeNanoseconds, handlers.toList())
        return id
    }

    /** @return the handler of button [index], if [player] may still click message [id]. */
    @Synchronized
    public fun take(player: UUID, id: UUID, index: Int): H? {
        val entry = entries[id]?.takeIf { it.player == player } ?: return null
        val handler = entry.handlers.getOrNull(index) ?: return null
        entries.remove(id)
        return handler.takeIf { nanoTime() - entry.created < entry.timeout }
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
