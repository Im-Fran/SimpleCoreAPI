package cl.franciscosolis.simplecoreapi.velocity.modules.command

import cl.franciscosolis.simplecoreapi.modules.command.argument
import cl.franciscosolis.simplecoreapi.modules.command.suggest
import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import com.mojang.brigadier.LiteralMessage
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.proxy.Player

private val UNKNOWN_PLAYER = SimpleCommandExceptionType(LiteralMessage("No player with that name is online"))

/** Hides this node, and what hangs from it, from whoever lacks [permission]. */
public fun ArgumentBuilder<CommandSource, *>.permission(permission: String) {
    requires { it.hasPermission(permission) }
}

/** The name of an online player, suggested while typing. Read it with [player]. */
public fun ArgumentBuilder<CommandSource, *>.playerArgument(
    name: String,
    build: RequiredArgumentBuilder<CommandSource, String>.() -> Unit,
) {
    argument(name, StringArgumentType.word()) {
        suggest { VelocityBootstrap.instance.server.allPlayers.map { it.username } }
        build()
    }
}

/** The player named by the [playerArgument] called [name]; fails the command if they are not online. */
public fun CommandContext<CommandSource>.player(name: String): Player =
    VelocityBootstrap.instance.server.getPlayer(StringArgumentType.getString(this, name)).orElse(null) ?: throw UNKNOWN_PLAYER.create()
