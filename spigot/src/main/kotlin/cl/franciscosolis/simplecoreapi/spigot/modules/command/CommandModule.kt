package cl.franciscosolis.simplecoreapi.spigot.modules.command

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.command.CommandTree
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandMap
import org.bukkit.command.CommandSender
import org.bukkit.command.SimpleCommandMap
import org.bukkit.plugin.Plugin

/**
 * Command registration on Spigot, without touching the `plugin.yml` of the plugin that
 * registers them.
 *
 * ```kotlin
 * val commands = requireModule<CommandModule>()
 * commands.registerCommand(plugin, "login", aliases = listOf("l"), permission = "simpleauth.login") { sender, args ->
 *     sender.sendMessage("Usage: /login <password>")
 * }
 * ```
 *
 * Commands can be registered at any time, including long after the server has started.
 */
public class CommandModule : Module {

    private val registered = LinkedHashMap<Pair<Plugin, String>, Command>()

    /**
     * Registers a command tree built with `command<CommandSender>(...)`. There is no Brigadier
     * registration here, so SimpleCoreAPI parses and completes it on the server: a wrong input is
     * answered with the error and the usage, and clients see suggestions but no colored syntax.
     *
     * @param permission required for the whole command; subcommands use `permission(...)`.
     */
    @Synchronized
    public fun register(
        plugin: Plugin,
        command: LiteralArgumentBuilder<CommandSender>,
        aliases: List<String> = emptyList(),
        permission: String? = null,
        description: String = "",
    ): Command {
        val tree = CommandTree(command)
        return registerCommand(
            plugin,
            tree.name,
            aliases = aliases,
            permission = permission,
            description = description,
            tabCompleter = { sender, args -> tree.suggest(sender, args) },
        ) { sender, args -> tree.execute(sender, args) { sender.sendMessage(it) } }
    }

    /**
     * Registers a command.
     *
     * Registering a name again with the same [plugin] replaces the command. A name that belongs to
     * another plugin is not taken from it: the new command is then only reachable as
     * `<plugin>:<name>`. It is removed when [plugin] is disabled.
     *
     * @param plugin the plugin that owns the command.
     * @param permission permission required to run it, or `null` to allow anyone.
     *   Checked before calling [executor] or [tabCompleter].
     * @param tabCompleter completion suggestions, or `null` to offer none.
     * @return the registered command, usable with [unregisterCommand].
     */
    @Synchronized
    public fun registerCommand(
        plugin: Plugin,
        name: String,
        aliases: List<String> = emptyList(),
        permission: String? = null,
        description: String = "",
        usage: String = "/$name",
        tabCompleter: ((sender: CommandSender, args: Array<String>) -> List<String>)? = null,
        executor: (sender: CommandSender, args: Array<String>) -> Unit,
    ): Command {
        unregisterCommand(plugin, name)

        val command = object : Command(name, description, usage, aliases) {
            override fun execute(sender: CommandSender, label: String, args: Array<String>): Boolean {
                // Bukkit's command map does not check it: a Command has to, or anyone could run it.
                if (testPermission(sender)) executor(sender, args)
                return true
            }

            override fun tabComplete(
                sender: CommandSender,
                alias: String,
                args: Array<String>,
            ): List<String> =
                if (testPermissionSilent(sender)) tabCompleter?.invoke(sender, args) ?: emptyList() else emptyList()
        }
        command.permission = permission

        val label = name.lowercase()
        val previous = knownCommands?.get(label)
        commandMap.register(plugin.name.lowercase(), command)
        // Bukkit lets a command name take over another command's alias: give it back,
        // unless the alias is this same plugin's.
        if (previous != null && previous.label != label && knownCommands?.get(label) === command &&
            registered.none { (key, value) -> key.first == plugin && value === previous }
        ) {
            knownCommands?.set(label, previous)
        }
        registered[plugin to label] = command
        refreshClients()
        return command
    }

    /** Removes a command that [plugin] registered with [registerCommand]. @return `true` if it existed. */
    @Synchronized
    public fun unregisterCommand(plugin: Plugin, name: String): Boolean {
        val command = registered.remove(plugin to name.lowercase()) ?: return false
        remove(command)
        refreshClients()
        return true
    }

    /** Names of the commands registered with [registerCommand], from every plugin. */
    public val commands: Set<String>
        @Synchronized get() = registered.keys.map { it.second }.toSet()

    @Synchronized
    override fun onOwnerDisable(owner: Any) {
        val keys = registered.keys.filter { it.first == owner }
        keys.forEach { key -> registered.remove(key)?.let(::remove) }
        if (keys.isNotEmpty()) refreshClients()
    }

    @Synchronized
    override fun onDisable() {
        registered.values.forEach { remove(it) }
        registered.clear()
    }

    private fun remove(command: Command) {
        command.unregister(commandMap)
        // unregister() leaves the entry behind, so the name would stay taken.
        val map = knownCommands ?: return
        map.filterValues { it == command }.keys.forEach { map.remove(it) }
    }

    /** Without this the client keeps suggesting the previous command list. */
    private fun refreshClients() {
        Bukkit.getOnlinePlayers().forEach { it.updateCommands() }
    }

    /** CraftServer#getCommandMap() is not Bukkit API, but it is public on every version. */
    private val commandMap: CommandMap by lazy {
        val server = Bukkit.getServer()
        server.javaClass.getMethod("getCommandMap").invoke(server) as CommandMap
    }

    /** On Spigot `knownCommands` is a protected field; Paper does expose a public getter. */
    @Suppress("UNCHECKED_CAST")
    private val knownCommands: MutableMap<String, Command>? by lazy {
        runCatching {
            SimpleCommandMap::class.java.getDeclaredField("knownCommands")
                .apply { isAccessible = true }
                .get(commandMap) as MutableMap<String, Command>
        }.getOrNull()
    }
}
