package cl.franciscosolis.simplecoreapi.modules.messaging

import cl.franciscosolis.simplecoreapi.SimpleCoreAPI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.logging.Level

/** Owned listeners per logical channel, shared by the `MessagingModule` of every platform. Thread-safe. */
public class ChannelListeners<L : Any> {

    private val channels = ConcurrentHashMap<String, CopyOnWriteArrayList<Pair<Any, L>>>()

    public fun add(owner: Any, channel: String, listener: L) {
        channels.computeIfAbsent(channel) { CopyOnWriteArrayList() }.add(owner to listener)
    }

    /** Removes the listeners of [owner] on [channel]. */
    public fun remove(owner: Any, channel: String) {
        channels[channel]?.removeIf { it.first == owner }
    }

    /** Removes every listener of [owner]. */
    public fun removeOwner(owner: Any) {
        channels.values.forEach { listeners -> listeners.removeIf { it.first == owner } }
    }

    /**
     * Decodes [message] and calls [invoke] for every listener of its channel. Malformed messages are
     * dropped and a failing listener is logged: nothing is thrown to the caller.
     */
    public fun dispatch(message: ByteArray, invoke: (listener: L, data: ByteArray) -> Unit) {
        val envelope = PluginMessages.decode(message)
        if (envelope == null) {
            SimpleCoreAPI.logger.fine("Dropped a malformed plugin message of ${message.size} bytes")
            return
        }
        channels[envelope.channel]?.forEach { (owner, listener) ->
            try {
                invoke(listener, envelope.data.copyOf())
            } catch (e: Exception) {
                SimpleCoreAPI.logger.log(Level.WARNING, "A listener of $owner failed on ${envelope.channel}", e)
            }
        }
    }
}
