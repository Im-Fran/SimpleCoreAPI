package cl.franciscosolis.simplecoreapi.spigot.modules.placeholder

import cl.franciscosolis.simplecoreapi.modules.placeholder.answerPlaceholder
import me.clip.placeholderapi.PlaceholderAPI
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import org.bukkit.OfflinePlayer
import org.bukkit.plugin.Plugin

/** The only code that touches PlaceholderAPI, so the module loads without it. */
internal object PapiBridge {

    /** @return how to unregister it, or `null` if it could not be registered. */
    fun register(plugin: Plugin, identifier: String, resolver: (OfflinePlayer?, String) -> String?): (() -> Unit)? {
        val expansion = object : PlaceholderExpansion() {
            override fun getIdentifier(): String = identifier

            override fun getAuthor(): String = plugin.description.authors.joinToString().ifEmpty { plugin.name }

            override fun getVersion(): String = plugin.description.version

            // Without it, `/papi reload` would drop the expansion.
            override fun persist(): Boolean = true

            override fun onRequest(player: OfflinePlayer?, params: String): String? =
                answerPlaceholder(plugin.logger, params) { resolver(player, it) }
        }
        val registered = !PlaceholderAPI.isRegistered(identifier) && expansion.register()
        return if (registered) ({ expansion.unregister() }) else null
    }

    fun set(player: OfflinePlayer?, text: String): String = PlaceholderAPI.setPlaceholders(player, text)
}
