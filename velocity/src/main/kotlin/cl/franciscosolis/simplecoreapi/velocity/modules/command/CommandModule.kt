package cl.franciscosolis.simplecoreapi.velocity.modules.command

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import cl.franciscosolis.simplecoreapi.velocity.idOf
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.velocitypowered.api.command.BrigadierCommand
import com.velocitypowered.api.command.Command
import com.velocitypowered.api.command.CommandMeta
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.command.SimpleCommand
import com.velocitypowered.api.proxy.ProxyServer

/**
 * Command registration on Velocity.
 *
 * ```kotlin
 * val commands = requireModule<CommandModule>()
 * commands.registerCommand(plugin, "lobby", permission = "network.lobby") { sender, args ->
 *     sender.sendMessage(Component.text("Sending you to the lobby..."))
 * }
 * ```
 *
 * The `plugin` parameter is the instance the proxy created from your `@Plugin` class. A command
 * is always reachable as `<plugin id>:<name>`. Velocity would silently overwrite a name that is
 * already taken, so instead, a name or alias that something else holds (the proxy's own commands
 * included) is left alone.
 */
public class CommandModule : Module {

    private val registered = LinkedHashMap<Pair<Any, String>, CommandMeta>()

    private val proxy: ProxyServer get() = VelocityBootstrap.instance.server

    /**
     * Registers a command. Registering a name again with the same [plugin] replaces it.
     *
     * @param plugin the plugin that owns the command.
     * @param permission permission required to run it, or `null` to allow anyone. Without it,
     *   Velocity treats the command as unknown and forwards it to the backend server.
     * @param tabCompleter completion suggestions, or `null` to offer none.
     * @return the metadata the command was registered with.
     */
    public fun registerCommand(
        plugin: Any,
        name: String,
        aliases: List<String> = emptyList(),
        permission: String? = null,
        tabCompleter: ((sender: CommandSource, args: Array<String>) -> List<String>)? = null,
        executor: (sender: CommandSource, args: Array<String>) -> Unit,
    ): CommandMeta {
        val command = object : SimpleCommand {
            override fun execute(invocation: SimpleCommand.Invocation) {
                executor(invocation.source(), invocation.arguments())
            }

            override fun hasPermission(invocation: SimpleCommand.Invocation): Boolean =
                permission == null || invocation.source().hasPermission(permission)

            override fun suggest(invocation: SimpleCommand.Invocation): List<String> =
                tabCompleter?.invoke(invocation.source(), invocation.arguments()) ?: emptyList()
        }
        return register(plugin, name, aliases) { command }
    }

    /** Registers a command tree built with `command<CommandSource>(...)`, natively. */
    public fun register(
        plugin: Any,
        command: LiteralArgumentBuilder<CommandSource>,
        aliases: List<String> = emptyList(),
    ): CommandMeta = registerBrigadier(plugin, BrigadierCommand(command), aliases)

    /**
     * Registers a Brigadier command, named after its literal node. Permissions are expressed with
     * the node's `requires`. If the name is taken, the node is renamed to `<plugin id>:<name>`.
     *
     * @return the metadata the command was registered with.
     */
    public fun registerBrigadier(
        plugin: Any,
        command: BrigadierCommand,
        aliases: List<String> = emptyList(),
    ): CommandMeta = register(plugin, command.node.name, aliases) { label -> command.named(label) }

    /** Removes a command that [plugin] registered through this module. @return `true` if it existed. */
    @Synchronized
    public fun unregisterCommand(plugin: Any, name: String): Boolean {
        val meta = registered.remove(plugin to name.lowercase()) ?: return false
        proxy.commandManager.unregister(meta)
        return true
    }

    /** Names of the commands registered by this module, from every plugin. */
    public val commands: Set<String>
        @Synchronized get() = registered.keys.map { it.second }.toSet()

    @Synchronized
    override fun onOwnerDisable(owner: Any) {
        registered.keys.filter { it.first === owner }.forEach { unregisterCommand(it.first, it.second) }
    }

    @Synchronized
    override fun onDisable() {
        registered.values.forEach { proxy.commandManager.unregister(it) }
        registered.clear()
    }

    @Synchronized
    private fun register(
        plugin: Any,
        name: String,
        aliases: List<String>,
        command: (label: String) -> Command,
    ): CommandMeta {
        val id = proxy.idOf(plugin)
        unregisterCommand(plugin, name)

        val manager = proxy.commandManager
        val own = registered.filterKeys { it.first === plugin }.values
        fun free(label: String): Boolean {
            if (!manager.hasCommand(label)) return true
            val holder = manager.getCommandMeta(label)
            return own.any { it === holder }
        }
        val label = name.lowercase()
        val fallback = "$id:$label"
        val main = if (free(label)) label else fallback
        val others = (aliases.map { it.lowercase() }.filter(::free) + fallback).distinct() - main

        // Registering over a literal merges both nodes: clear what this plugin already had there.
        (others + main).filter(manager::hasCommand).forEach(manager::unregister)
        val meta = manager.metaBuilder(main).aliases(*others.toTypedArray()).plugin(plugin).build()
        manager.register(meta, command(main))
        registered[plugin to label] = meta
        return meta
    }

    /** Velocity always registers the literal's own name, so a different one needs a new node. */
    private fun BrigadierCommand.named(label: String): BrigadierCommand {
        if (node.name == label) return this
        val builder = BrigadierCommand.literalArgumentBuilder(label)
            .requires(node.requirement)
            .requiresWithContext(node.contextRequirement)
            .executes(node.command)
        node.children.forEach { builder.then(it) }
        node.redirect?.let { builder.forward(it, node.redirectModifier, node.isFork) }
        return BrigadierCommand(builder)
    }
}
