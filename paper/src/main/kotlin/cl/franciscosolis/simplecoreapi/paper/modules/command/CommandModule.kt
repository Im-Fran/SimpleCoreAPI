package cl.franciscosolis.simplecoreapi.paper.modules.command

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.paper.PaperBootstrap
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandMap
import org.bukkit.command.CommandSender
import org.bukkit.command.SimpleCommandMap
import org.bukkit.plugin.Plugin

/**
 * Command registration on Paper, without touching the `paper-plugin.yml` of the plugin that
 * registers them.
 *
 * It offers two levels:
 *
 * 1. [registerCommand], with the same signature as on Spigot and BungeeCord, for simple
 *    commands that take raw arguments. Works at any time.
 * 2. [registerBrigadier], Paper-only, for typed argument trees with native client-side
 *    suggestions.
 *
 * ```kotlin
 * val commands = requireModule<CommandModule>()
 *
 * commands.registerCommand(plugin, "login", aliases = listOf("l"), permission = "simpleauth.login") { sender, args ->
 *     sender.sendPlainMessage("Usage: /login <password>")
 * }
 *
 * commands.registerBrigadier(plugin) { registrar ->
 *     registrar.register(
 *         Commands.literal("kit")
 *             .then(Commands.argument("name", StringArgumentType.word())
 *                 .executes { ctx -> 1 })
 *             .build(),
 *     )
 * }
 * ```
 */
public class CommandModule : Module {

    private val registered = LinkedHashMap<Pair<Plugin, String>, Command>()

    /**
     * Registers a simple command. Same signature as on Spigot and BungeeCord.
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

    /**
     * Registers a command tree built with `command<CommandSourceStack>(...)`, natively. Same rules as
     * [registerBrigadier]: call it from your plugin's `onEnable`.
     */
    public fun register(
        plugin: Plugin,
        command: LiteralArgumentBuilder<CommandSourceStack>,
        aliases: List<String> = emptyList(),
        description: String? = null,
    ) {
        val node = command.build()
        registerBrigadier(plugin) { it.register(node, description, aliases) }
    }

    /**
     * Registers commands through Paper's Brigadier API, owned by [plugin]: they get its
     * `<plugin>:` namespace and are removed when it is disabled.
     *
     * [builder] is invoked with Paper's registrar on every `COMMANDS` event, so the commands
     * survive a datapack reload.
     *
     * Call it from your plugin's `onEnable`: the event is fired after plugins are enabled.
     * If you call it later, the commands will not show up until the next datapack reload;
     * use [registerCommand] for those cases.
     */
    public fun registerBrigadier(plugin: Plugin, builder: (registrar: Commands) -> Unit) {
        BrigadierCommands.add(plugin, builder)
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
        val labels = BrigadierCommands.remove(owner)
        labels.forEach { knownCommands?.remove(it) }
        if (keys.isNotEmpty() || labels.isNotEmpty()) refreshClients()
    }

    @Synchronized
    override fun onDisable() {
        registered.values.forEach { remove(it) }
        registered.clear()
        BrigadierCommands.clear()
    }

    private fun remove(command: Command) {
        command.unregister(commandMap)
        // unregister() leaves the entry behind, so the command would still be dispatched.
        val map = knownCommands ?: return
        // Paper forwards this map to the Brigadier dispatcher: it accepts remove(key) but not
        // mutable iteration, so the keys are copied before deleting them.
        map.filterValues { it == command }.keys.forEach { map.remove(it) }
    }

    /**
     * Without this the client keeps suggesting the previous command list.
     *
     * On Folia a player may only be touched from its own region: the others get the update through
     * their scheduler. On Paper the main thread owns every player.
     */
    private fun refreshClients() {
        Bukkit.getOnlinePlayers().forEach { player ->
            if (Bukkit.isOwnedByCurrentRegion(player)) {
                player.updateCommands()
            } else {
                // A player that is leaving needs no update, hence no retired callback.
                player.scheduler.run(PaperBootstrap.instance, { player.updateCommands() }, null)
            }
        }
    }

    /** Paper exposes the CommandMap as API, unlike Spigot. */
    private val commandMap: CommandMap get() = Bukkit.getCommandMap()

    /** Paper's public getter hands back an immutable view, so go for the real field. */
    @Suppress("UNCHECKED_CAST")
    private val knownCommands: MutableMap<String, Command>? by lazy {
        runCatching {
            SimpleCommandMap::class.java.getDeclaredField("knownCommands")
                .apply { isAccessible = true }
                .get(commandMap) as MutableMap<String, Command>
        }.getOrNull()
    }
}
