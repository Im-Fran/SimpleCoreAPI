package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.chat.PendingButtons
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class PendingButtonsTest {

    private var now = 0L
    private val pending = PendingButtons<String> { now }
    private val player = UUID.randomUUID()

    private fun message(owner: String = "owner", to: UUID = player) =
        pending.register(owner, to, 5.seconds, listOf("yes", "no"), "dead")

    @Test
    fun `one button of one message, once, by its player`() {
        val first = message()
        val second = message()

        assertNull(pending.take(UUID.randomUUID(), first, 0))
        assertNull(pending.take(player, first, 2))
        assertNull(pending.take(player, first, -1))
        assertEquals("no", pending.take(player, first, 1))
        assertEquals("dead", pending.take(player, first, 0))
        assertNull(pending.take(UUID.randomUUID(), first, 0))
        assertEquals("yes", pending.take(player, second, 0))
    }

    @Test
    fun `expired messages answer as dead, are bounded and go away with their owner or player`() {
        val old = message()
        now = 5.seconds.inWholeNanoseconds
        assertEquals("dead", pending.take(player, old, 0))

        val oldest = message()
        repeat(PendingButtons.LIMIT) { message() }
        assertEquals(PendingButtons.LIMIT, pending.size)
        assertNull(pending.take(player, oldest, 0))

        pending.discardOwner("owner")
        assertEquals(0, pending.size)

        message()
        message(to = UUID.randomUUID())
        pending.discardPlayer(player)
        assertEquals(1, pending.size)
    }
}
