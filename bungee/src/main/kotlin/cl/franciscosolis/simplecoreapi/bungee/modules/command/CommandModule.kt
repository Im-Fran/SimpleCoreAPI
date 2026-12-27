package cl.franciscosolis.simplecoreapi.bungee.modules.command

import cl.franciscosolis.simplecoreapi.module.Module
import net.md_5.bungee.api.CommandSender
import net.md_5.bungee.api.ProxyServer
import net.md_5.bungee.api.plugin.Command
import net.md_5.bungee.api.plugin.Plugin
import net.md_5.bungee.api.plugin.TabExecutor

/**
 * Command registration on BungeeCord.
 *
 * ```kotlin
 * val commands = requireModule<CommandModule>()
 * commands.registerCommand(plugin, "lobby", permission = "network.lobby") { sender, args ->
 *     sender.sendMessage(TextComponent("Sending you to the lobby..."))
 * }
 * ```
 *
 * Commands are registered under the plugin that owns them. BungeeCord only disables plugins on
 * shutdown, when they are all removed.
 */
public class CommandModule : Module {

    private val registered = LinkedHashMap<Pair<Plugin, String>, Command>()

    /**
     * Registers a command.
     *
     * Registering a name again with the same [plugin] replaces the command. BungeeCord would
     * silently overwrite a name that is already taken, so instead, a name or alias that
     * something else holds (the proxy's own commands included) is left alone and the command
     * stays reachable as `<plugin>:<name>`.
     *
     * @param plugin the plugin that owns the command.
     * @param permission permission required to run it, or `null` to allow anyone.
     *   BungeeCord checks it before calling [executor].
     * @param tabCompleter completion suggestions, or `null` to offer none.
     * @return the registered command, usable with [unregisterCommand].
     */
    public fun registerCommand(
        plugin: Plugin,
        name: String,
        aliases: List<String> = emptyList(),
        permission: String? = null,
        tabCompleter: ((sender: CommandSender, args: Array<String>) -> List<String>)? = null,
        executor: (sender: CommandSender, args: Array<String>) -> Unit,
    ): Command {
        unregisterCommand(plugin, name)

        val pluginManager = ProxyServer.getInstance().pluginManager
        val own = registered.filterKeys { it.first === plugin }.values
        val taken = pluginManager.commands.filterNot { it.value in own }.mapTo(HashSet()) { it.key }
        fun free(label: String) = label.lowercase() !in taken
        val fallback = "${plugin.description.name.lowercase()}:${name.lowercase()}"
        val mainName = if (free(name)) name else fallback
        val allAliases = (aliases.filter(::free) + fallback).filterNot { it == mainName }

        val command = object : Command(mainName, permission, *allAliases.toTypedArray()), TabExecutor {
            override fun execute(sender: CommandSender, args: Array<String>) {
                executor(sender, args)
            }

            override fun onTabComplete(sender: CommandSender, args: Array<String>): Iterable<String> =
                tabCompleter?.invoke(sender, args) ?: emptyList()
        }

        pluginManager.registerCommand(plugin, command)
        registered[plugin to name.lowercase()] = command
        return command
    }

    /** Removes a command that [plugin] registered through this module. @return `true` if it existed. */
    public fun unregisterCommand(plugin: Plugin, name: String): Boolean {
        val command = registered.remove(plugin to name.lowercase()) ?: return false
        ProxyServer.getInstance().pluginManager.unregisterCommand(command)
        return true
    }

    /** Names of the commands registered by this module, from every plugin. */
    public val commands: Set<String> get() = registered.keys.map { it.second }.toSet()

    override fun onOwnerDisable(owner: Any) {
        registered.keys.filter { it.first === owner }.forEach { unregisterCommand(it.first, it.second) }
    }

    override fun onDisable() {
        registered.values.forEach { ProxyServer.getInstance().pluginManager.unregisterCommand(it) }
        registered.clear()
    }
}
