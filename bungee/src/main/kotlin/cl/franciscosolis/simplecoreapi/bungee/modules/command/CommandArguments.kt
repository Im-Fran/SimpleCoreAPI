package cl.franciscosolis.simplecoreapi.bungee.modules.command

import cl.franciscosolis.simplecoreapi.modules.command.argument
import cl.franciscosolis.simplecoreapi.modules.command.suggest
import com.mojang.brigadier.LiteralMessage
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import net.md_5.bungee.api.CommandSender
import net.md_5.bungee.api.ProxyServer
import net.md_5.bungee.api.connection.ProxiedPlayer

private val UNKNOWN_PLAYER = SimpleCommandExceptionType(LiteralMessage("No player with that name is online"))

/** Hides this node, and what hangs from it, from whoever lacks [permission]. */
public fun ArgumentBuilder<CommandSender, *>.permission(permission: String) {
    requires { it.hasPermission(permission) }
}

/** The name of an online player, suggested while typing. Read it with [player]. */
public fun ArgumentBuilder<CommandSender, *>.playerArgument(
    name: String,
    build: RequiredArgumentBuilder<CommandSender, String>.() -> Unit,
) {
    argument(name, StringArgumentType.word()) {
        suggest { ProxyServer.getInstance().players.map { it.name } }
        build()
    }
}

/** The player named by the [playerArgument] called [name]; fails the command if they are not online. */
public fun CommandContext<CommandSender>.player(name: String): ProxiedPlayer =
    ProxyServer.getInstance().getPlayer(StringArgumentType.getString(this, name)) ?: throw UNKNOWN_PLAYER.create()
