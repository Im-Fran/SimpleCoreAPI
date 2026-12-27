package cl.franciscosolis.simplecoreapi.spigot.modules.command

import cl.franciscosolis.simplecoreapi.modules.command.TokenArgumentType
import cl.franciscosolis.simplecoreapi.modules.command.argument
import cl.franciscosolis.simplecoreapi.modules.command.suggest
import com.mojang.brigadier.LiteralMessage
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private const val SELECTOR_PERMISSION = "minecraft.command.selector"
private val NO_PLAYERS = SimpleCommandExceptionType(LiteralMessage("No player was found"))
private val NO_SELECTORS = SimpleCommandExceptionType(LiteralMessage("You may not use selectors"))

/** Hides this node, and what hangs from it, from whoever lacks [permission]. */
public fun ArgumentBuilder<CommandSender, *>.permission(permission: String) {
    requires { it.hasPermission(permission) }
}

/**
 * Online players: a name, or a selector such as `@a` for whoever has the
 * `minecraft.command.selector` permission. Read it with [players].
 */
public fun ArgumentBuilder<CommandSender, *>.playersArgument(
    name: String,
    build: RequiredArgumentBuilder<CommandSender, String>.() -> Unit,
) {
    argument(name, TokenArgumentType) {
        suggest { context ->
            val names = Bukkit.getOnlinePlayers().map { it.name }
            if (context.source.hasPermission(SELECTOR_PERMISSION)) names + listOf("@a", "@p", "@r", "@s") else names
        }
        build()
    }
}

/** The players matched by the [playersArgument] called [name]; fails the command if there are none. */
public fun CommandContext<CommandSender>.players(name: String): List<Player> {
    val token = getArgument(name, String::class.java)
    val found = if (token.startsWith("@")) {
        if (!source.hasPermission(SELECTOR_PERMISSION)) throw NO_SELECTORS.create()
        runCatching { Bukkit.selectEntities(source, token) }.getOrDefault(emptyList()).filterIsInstance<Player>()
    } else {
        listOfNotNull(Bukkit.getPlayerExact(token))
    }
    return found.ifEmpty { throw NO_PLAYERS.create() }
}
