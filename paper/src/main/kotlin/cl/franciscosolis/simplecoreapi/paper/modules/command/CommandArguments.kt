package cl.franciscosolis.simplecoreapi.paper.modules.command

import com.mojang.brigadier.builder.ArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack

/**
 * Hides this node, and what hangs from it, from whoever lacks [permission].
 *
 * For players, entities and other Minecraft values use Paper's `ArgumentTypes`: they come with
 * native selectors and suggestions.
 */
public fun ArgumentBuilder<CommandSourceStack, *>.permission(permission: String) {
    requires { it.sender.hasPermission(permission) }
}
