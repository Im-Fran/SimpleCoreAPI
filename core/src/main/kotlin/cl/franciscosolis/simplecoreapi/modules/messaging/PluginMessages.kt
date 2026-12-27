package cl.franciscosolis.simplecoreapi.modules.messaging

import java.nio.ByteBuffer

/**
 * Wire format of the server and proxy `MessagingModule`s: every message travels on the single
 * [CHANNEL] inside an envelope naming its logical channel, `<plugin>:<name>`.
 *
 * Layout: version (1 byte), channel length (1 byte), channel (ASCII), data length (4 bytes), data.
 */
public object PluginMessages {

    /** The plugin message channel. */
    public const val CHANNEL: String = "simplecoreapi:main"

    /** Largest envelope a server can send to its proxy. */
    public const val MAX_TO_PROXY: Int = 1_048_576

    /** Largest envelope a proxy can send to a server. */
    public const val MAX_TO_SERVER: Int = 32_767

    private const val VERSION: Byte = 1
    private const val HEADER = 6
    private val ID = Regex("""[a-z0-9_.-]+:[a-z0-9_./-]+""")

    /** A decoded message: the logical [channel] and its [data]. */
    public class Envelope(public val channel: String, public val data: ByteArray)

    /**
     * The logical channel of [name] for the plugin [namespace]. A [name] that already contains `:`
     * is taken as complete, to talk to a plugin that is called differently on the other side.
     *
     * @throws IllegalArgumentException if the result has characters outside `a-z0-9_.-` (and `/` in
     * the name) or is longer than 255.
     */
    public fun channel(namespace: String, name: String): String {
        val id = (if (':' in name) name else "$namespace:$name").lowercase().replace(' ', '_')
        require(isValid(id)) { "Invalid channel: $id" }
        return id
    }

    /**
     * Wraps [data] for [channel].
     *
     * @throws IllegalArgumentException if the channel is invalid or the envelope exceeds [maxSize].
     */
    public fun encode(channel: String, data: ByteArray, maxSize: Int): ByteArray {
        require(isValid(channel)) { "Invalid channel: $channel" }
        val name = channel.toByteArray(Charsets.US_ASCII)
        require(data.size <= maxSize - HEADER - name.size) {
            "Message too long: ${data.size} bytes, at most ${maxSize - HEADER - name.size} on $channel"
        }
        return ByteBuffer.allocate(HEADER + name.size + data.size)
            .put(VERSION)
            .put(name.size.toByte())
            .put(name)
            .putInt(data.size)
            .put(data)
            .array()
    }

    /** Unwraps an envelope, or `null` if it is malformed, truncated or has bytes left over. */
    public fun decode(message: ByteArray): Envelope? {
        if (message.size < HEADER || message[0] != VERSION) return null
        val nameLength = message[1].toInt() and 0xFF
        val dataStart = HEADER + nameLength
        if (message.size < dataStart) return null
        if (ByteBuffer.wrap(message).getInt(2 + nameLength) != message.size - dataStart) return null
        val channel = String(message, 2, nameLength, Charsets.US_ASCII)
        if (!isValid(channel)) return null
        return Envelope(channel, message.copyOfRange(dataStart, message.size))
    }

    private fun isValid(channel: String) = channel.length <= 255 && ID.matches(channel)
}
