package cl.franciscosolis.simplecoreapi.paper.modules.command

import com.mojang.brigadier.tree.LiteralCommandNode
import io.papermc.paper.command.brigadier.BasicCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.plugin.Plugin

/**
 * The registrar as [owner] would see it.
 *
 * The lifecycle handler belongs to SimpleCoreAPI, so the plain `register` overloads would
 * namespace and attribute every command to it: they are redirected to the ones that take the
 * owner's metadata. [onRegistered] receives the labels the server actually accepted.
 */
internal class OwnedCommands(
    private val registrar: Commands,
    private val owner: Plugin,
    private val onRegistered: (Set<String>) -> Unit,
) : Commands by registrar {

    override fun register(node: LiteralCommandNode<CommandSourceStack>): Set<String> =
        register(node, null, emptyList())

    override fun register(node: LiteralCommandNode<CommandSourceStack>, description: String?): Set<String> =
        register(node, description, emptyList())

    override fun register(node: LiteralCommandNode<CommandSourceStack>, aliases: Collection<String>): Set<String> =
        register(node, null, aliases)

    override fun register(
        node: LiteralCommandNode<CommandSourceStack>,
        description: String?,
        aliases: Collection<String>,
    ): Set<String> = registrar.register(owner.pluginMeta, node, description, aliases).also(onRegistered)

    override fun register(label: String, basicCommand: BasicCommand): Set<String> =
        register(label, null, emptyList(), basicCommand)

    override fun register(label: String, description: String?, basicCommand: BasicCommand): Set<String> =
        register(label, description, emptyList(), basicCommand)

    override fun register(label: String, aliases: Collection<String>, basicCommand: BasicCommand): Set<String> =
        register(label, null, aliases, basicCommand)

    override fun register(
        label: String,
        description: String?,
        aliases: Collection<String>,
        basicCommand: BasicCommand,
    ): Set<String> =
        registrar.register(owner.pluginMeta, label, description, aliases, basicCommand).also(onRegistered)
}
