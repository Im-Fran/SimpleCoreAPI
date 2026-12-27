package cl.franciscosolis.exampleplugin

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.paper.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.paper.modules.files.yaml
import cl.franciscosolis.simplecoreapi.paper.modules.npc.Npc
import cl.franciscosolis.simplecoreapi.paper.modules.npc.NpcModule
import cl.franciscosolis.simplecoreapi.paper.modules.npc.Skin
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import kotlin.time.Duration.Companion.seconds

/**
 * Example plugin: verifies end to end that SimpleCoreAPI works as a dependency.
 *
 * This jar contains neither SimpleCoreAPI nor kotlin-stdlib: both are provided by the
 * SimpleCoreAPI plugin, which the server loads first thanks to the dependency declared in
 * `paper-plugin.yml`.
 */
class ExamplePlugin : JavaPlugin() {

    override fun onEnable() {
        // Before this line no module has been instantiated at all.
        logger.info("Modules loaded before asking for anything: ${ModuleManager.loaded.size}")

        val files = requireModule<FilesModule>()
        val config = files.yaml(
            this, // Lives in plugins/ExamplePlugin, not in the folder shared by every plugin.
            "config.yml",
            defaults = mapOf(
                "message" to "Logged in!",
                "usage" to "Usage: /login <password>",
            ),
        )

        val commands = requireModule<CommandModule>()
        commands.registerCommand(
            plugin = this,
            name = "login",
            aliases = listOf("l"),
            permission = "example.login",
            description = "Example command registered through SimpleCoreAPI",
        ) { sender, args ->
            if (args.isEmpty()) {
                sender.sendPlainMessage(config.getString("usage")!!)
            } else {
                sender.sendPlainMessage(config.getString("message")!!)
            }
        }

        // Paper-only: typed argument tree with native client-side suggestions.
        commands.registerBrigadier(this) { registrar ->
            registrar.register(
                Commands.literal("greet")
                    .then(
                        Commands.argument("name", StringArgumentType.word())
                            .executes { ctx ->
                                val name = StringArgumentType.getString(ctx, "name")
                                ctx.source.sender.sendPlainMessage("Hello, $name")
                                Command.SINGLE_SUCCESS
                            },
                    )
                    .build(),
                "Greets someone",
            )
        }

        registerNpcCommand(commands)

        requireModule<TasksModule>().runLater(this, 5.seconds) { logger.info("Five seconds since the plugin was enabled") }

        logger.info("Modules loaded after registering commands: ${ModuleManager.loaded.map { it.simpleName }}")
    }

    /** `/npc` puts an NPC with your skin where you stand; `/npc walk` sends the last one around a square. */
    private fun registerNpcCommand(commands: CommandModule) {
        val npcs = requireModule<NpcModule>()
        var last: Npc? = null

        commands.registerCommand(this, "npc", permission = "example.npc") { sender, args ->
            val player = sender as? Player ?: return@registerCommand
            if (args.firstOrNull() == "walk") {
                val npc = last ?: return@registerCommand
                val start = npc.location
                val square = listOf(4.0 to 0.0, 4.0 to 4.0, 0.0 to 4.0, 0.0 to 0.0)
                npc.walk(square.map { (x, z) -> start.clone().add(x, 0.0, z) }, loop = true)
                return@registerCommand
            }
            val location = player.location
            // The skin comes from Mojang, off the main thread. Without one the NPC is still created.
            Skin.of(player.name).whenComplete { skin, _ ->
                server.scheduler.runTask(
                    this,
                    Runnable {
                        last = npcs.create(this, location, "Guide", skin).apply {
                            lookAtViewers = true
                            onClick { click ->
                                click.player.sendPlainMessage(if (click.isAttack) "Ouch!" else "Hello!")
                                if (click.isAttack) click.npc.swing() else click.npc.sneaking = !click.npc.sneaking
                            }
                        }
                    },
                )
            }
        }
    }
}
