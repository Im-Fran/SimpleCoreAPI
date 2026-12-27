package cl.franciscosolis.simplecoreapi.spigot.modules.placeholder

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.placeholder.isPlaceholderIdentifier
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.plugin.Plugin
import java.util.concurrent.ConcurrentHashMap

/**
 * PlaceholderAPI, when the server has it. Without it nothing is registered and texts stay as they are.
 *
 * ```kotlin
 * val placeholders = requireModule<PlaceholderModule>()
 * // %myplugin_coins%
 * placeholders.register(plugin, "myplugin") { player, params -> if (params == "coins") coins(player) else null }
 * val rank = placeholders.set(player, "%vault_rank%")
 * ```
 *
 * Register from the main thread. Expansions are removed when their plugin is disabled.
 */
public class PlaceholderModule : Module {

    private class Registered(val owner: Any, val unregister: () -> Unit)

    private val expansions = ConcurrentHashMap<String, Registered>()

    /** Whether PlaceholderAPI is enabled. */
    public val isAvailable: Boolean
        get() = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")

    /**
     * Answers `%identifier_params%` with [resolver], which may be called from any thread and returns
     * `null` for parameters it does not know.
     *
     * @return `false` without PlaceholderAPI or if [identifier] is taken.
     * @throws IllegalArgumentException if [identifier] is not lowercase letters, digits and `-`.
     */
    public fun register(
        plugin: Plugin,
        identifier: String,
        resolver: (player: OfflinePlayer?, params: String) -> String?,
    ): Boolean {
        require(isPlaceholderIdentifier(identifier)) { "Invalid placeholder identifier: '$identifier'" }
        if (!isAvailable) return false
        val unregister = PapiBridge.register(plugin, identifier, resolver) ?: return false
        expansions[identifier] = Registered(plugin, unregister)
        return true
    }

    /** Removes the expansion [plugin] registered as [identifier]. */
    public fun unregister(plugin: Plugin, identifier: String) {
        if (expansions[identifier]?.owner === plugin) expansions.remove(identifier)?.unregister?.invoke()
    }

    /**
     * [text] with its placeholders replaced for [player].
     *
     * The result may hold text written by players: hand it to `TextModule` as the **value** of a
     * placeholder, never as the template, or its formatting would be interpreted.
     */
    public fun set(player: OfflinePlayer?, text: String): String =
        if (isAvailable) PapiBridge.set(player, text) else text

    override fun onOwnerDisable(owner: Any) {
        release { it.owner === owner }
    }

    override fun onDisable() {
        release { true }
    }

    private fun release(matches: (Registered) -> Boolean) {
        expansions.filterValues(matches).keys.forEach { expansions.remove(it)?.unregister?.invoke() }
    }
}
