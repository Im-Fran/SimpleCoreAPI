package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.messaging.ChannelListeners
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PluginMessagesTest {

    private val data = byteArrayOf(0, -1, 7)
    private val message = PluginMessages.encode("kit:give", data, 100)

    @Test
    fun `an envelope round trips`() {
        val decoded = PluginMessages.decode(message)!!

        assertEquals("kit:give", decoded.channel)
        assertContentEquals(data, decoded.data)
        assertContentEquals(byteArrayOf(), PluginMessages.decode(PluginMessages.encode("a:b", byteArrayOf(), 9))!!.data)
    }

    @Test
    fun `truncated, padded and garbage messages are rejected`() {
        for (size in 0 until message.size) assertNull(PluginMessages.decode(message.copyOf(size)), "size $size")
        assertNull(PluginMessages.decode(message + 0))
        assertNull(PluginMessages.decode(message.copyOf().also { it[0] = 2 }))
        assertNull(PluginMessages.decode(message.copyOf().also { it[1] = -1 }))
        assertNull(PluginMessages.decode(message.copyOf().also { it[2] = ' '.code.toByte() }))
        assertNull(PluginMessages.decode(byteArrayOf(1, 3, 'a'.code.toByte(), ':'.code.toByte(), 'b'.code.toByte(), -1, -1, -1, -1)))
        val random = Random(1)
        repeat(2_000) { PluginMessages.decode(byteArrayOf(1) + random.nextBytes(random.nextInt(40))) }
    }

    @Test
    fun `sizes and channel names are enforced`() {
        PluginMessages.encode("a:b", ByteArray(91), 100)
        assertFailsWith<IllegalArgumentException> { PluginMessages.encode("a:b", ByteArray(92), 100) }
        assertFailsWith<IllegalArgumentException> { PluginMessages.encode("nocolon", data, 100) }
        assertEquals("my_plugin:sync", PluginMessages.channel("My Plugin", "sync"))
        assertEquals("other:sync", PluginMessages.channel("mine", "other:sync"))
        assertFailsWith<IllegalArgumentException> { PluginMessages.channel("mine", "a:b:c") }
    }

    @Test
    fun `dispatch reaches the channel listeners and survives a failing one`() {
        val listeners = ChannelListeners<String>()
        listeners.add("first", "kit:give", "a")
        listeners.add("second", "kit:give", "b")
        listeners.add("second", "kit:other", "c")
        val called = mutableListOf<String>()

        listeners.dispatch(message) { listener, _ -> called += listener; error("boom") }
        listeners.removeOwner("first")
        listeners.dispatch(message) { listener, _ -> called += listener }
        listeners.remove("second", "kit:give")
        listeners.dispatch(message) { listener, _ -> called += listener }
        listeners.dispatch(byteArrayOf(9)) { listener, _ -> called += listener }

        assertEquals(listOf("a", "b", "b"), called)
    }
}
