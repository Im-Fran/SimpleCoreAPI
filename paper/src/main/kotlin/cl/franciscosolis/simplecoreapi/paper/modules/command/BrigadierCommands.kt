package cl.franciscosolis.simplecoreapi.paper.modules.command

import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import org.bukkit.plugin.Plugin

/**
 * Bridge between Paper's lifecycle and the lazily loaded [CommandModule].
 *
 * Paper only accepts lifecycle handlers during the owning plugin's `onEnable`: by the time
 * another plugin asks for [CommandModule] that window is already closed. So the handler is
 * installed on SimpleCoreAPI startup -it costs nothing and loads no module- and this object
 * only collects the builders that arrive later.
 */
internal object BrigadierCommands {

    private val builders = mutableListOf<Pair<Plugin, (Commands) -> Unit>>()

    /** Labels each plugin got in the last event, to remove them when it is disabled. */
    private val labels = HashMap<Plugin, MutableSet<String>>()

    /**
     * Installs the `COMMANDS` event handler. Called from `PaperBootstrap.onEnable`.
     *
     * The event is fired again on every datapack reload, which is why [builders] is kept
     * around and replayed in full each time.
     */
    fun install(plugin: Plugin) {
        plugin.lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            replay(event.registrar())
        }
    }

    fun replay(registrar: Commands) {
        val snapshot = synchronized(this) {
            labels.clear()
            builders.toList()
        }
        snapshot.forEach { (owner, builder) ->
            builder(
                OwnedCommands(registrar, owner) { registered ->
                    synchronized(this) { labels.getOrPut(owner) { HashSet() } += registered }
                },
            )
        }
    }

    @Synchronized
    fun add(owner: Plugin, builder: (Commands) -> Unit) {
        builders += owner to builder
    }

    /** Drops the builders of [owner]. @return the labels it had registered. */
    @Synchronized
    fun remove(owner: Any): Set<String> {
        builders.removeIf { it.first == owner }
        val plugin = owner as? Plugin ?: return emptySet()
        return labels.remove(plugin).orEmpty()
    }

    @Synchronized
    fun clear() {
        builders.clear()
        labels.clear()
    }
}
