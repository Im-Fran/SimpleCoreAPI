package cl.franciscosolis.simplecoreapi.velocity

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.velocity.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.velocity.modules.files.yaml
import cl.franciscosolis.simplecoreapi.velocity.modules.tasks.TasksModule
import com.mojang.brigadier.tree.LiteralCommandNode
import com.velocitypowered.api.command.BrigadierCommand
import com.velocitypowered.api.command.Command
import com.velocitypowered.api.command.CommandManager
import com.velocitypowered.api.command.CommandMeta
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.plugin.PluginContainer
import com.velocitypowered.api.plugin.PluginDescription
import com.velocitypowered.api.plugin.PluginManager
import com.velocitypowered.api.proxy.ProxyServer
import com.velocitypowered.api.scheduler.ScheduledTask
import com.velocitypowered.api.scheduler.Scheduler
import com.velocitypowered.api.scheduler.TaskStatus
import org.junit.jupiter.api.io.TempDir
import java.lang.reflect.Proxy
import java.util.Optional
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.seconds

/** Implements [T] with [handler], which gets the method name and its arguments. */
private inline fun <reified T> fake(crossinline handler: (String, List<Any?>) -> Any?): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args ->
        when (method.name) {
            "equals" -> self === args[0]
            "hashCode" -> System.identityHashCode(self)
            else -> handler(method.name, args?.toList().orEmpty())
        }
    } as T

class VelocityModulesTest {

    @TempDir
    lateinit var plugins: java.io.File

    private val first = Any()
    private val second = Any()
    private val ids = mapOf(first to "first", second to "second")

    /** What the proxy has registered, by name. */
    private val table = HashMap<String, Pair<CommandMeta, Command?>>()

    /** `delay to repeat` of every scheduled task, in milliseconds. */
    private val scheduled = mutableListOf<Pair<Long, Long>>()

    private val commandManager = fake<CommandManager> { method, args ->
        when (method) {
            "hasCommand" -> args[0] in table
            "getCommandMeta" -> table[args[0]]?.first
            "metaBuilder" -> builder(args[0] as String)
            "register" -> {
                val meta = args[0] as CommandMeta
                meta.aliases.forEach { table[it] = meta to args[1] as Command }
                null
            }
            "unregister" -> {
                when (val target = args[0]) {
                    is String -> table.remove(target)
                    else -> table.values.removeIf { it.first === target }
                }
                null
            }
            else -> error(method)
        }
    }

    private fun builder(main: String): CommandMeta.Builder {
        val aliases = linkedSetOf(main)
        var owner: Any? = null
        lateinit var self: CommandMeta.Builder
        self = fake { method, args ->
            when (method) {
                "aliases" -> self.also { (args[0] as Array<*>).forEach { aliases += it as String } }
                "plugin" -> self.also { owner = args[0] }
                "build" -> fake<CommandMeta> { getter, _ -> if (getter == "getAliases") aliases else owner }
                else -> error(method)
            }
        }
        return self
    }

    private val pluginManager = fake<PluginManager> { _, args ->
        Optional.ofNullable(ids[args[0]]?.let { id ->
            fake<PluginContainer> { _, _ -> fake<PluginDescription> { _, _ -> id } }
        })
    }

    private val scheduler = fake<Scheduler> { _, _ ->
        var delay = 0L
        var repeat = 0L
        var status = TaskStatus.SCHEDULED
        lateinit var self: Scheduler.TaskBuilder
        self = fake { method, args ->
            when (method) {
                "delay" -> self.also { delay = (args[1] as TimeUnit).toMillis(args[0] as Long) }
                "repeat" -> self.also { repeat = (args[1] as TimeUnit).toMillis(args[0] as Long) }
                "schedule" -> {
                    scheduled += delay to repeat
                    fake<ScheduledTask> { call, _ ->
                        if (call == "cancel") status = TaskStatus.CANCELLED
                        if (call == "status") status else null
                    }
                }
                else -> error(method)
            }
        }
        self
    }

    private val proxy = fake<ProxyServer> { method, _ ->
        when (method) {
            "getCommandManager" -> commandManager
            "getPluginManager" -> pluginManager
            "getScheduler" -> scheduler
            else -> error(method)
        }
    }

    private lateinit var bootstrap: VelocityBootstrap

    @BeforeTest
    fun start() {
        bootstrap = VelocityBootstrap(proxy, Logger.getLogger("test"), plugins.toPath().resolve("simplecoreapi"))
        bootstrap.onProxyInitialize(ProxyInitializeEvent())
    }

    @AfterTest
    fun stop() {
        bootstrap.onProxyShutdown(ProxyShutdownEvent())
    }

    private fun CommandModule.add(plugin: Any, name: String, vararg aliases: String) =
        registerCommand(plugin, name, aliases.toList()) { _, _ -> }

    @Test
    fun `a taken name or alias stays with its owner`() {
        val commands = requireModule<CommandModule>()
        val mine = commands.add(first, "Kit", "K")
        val theirs = commands.add(second, "kit", "k")

        assertSame(mine, table.getValue("kit").first)
        assertSame(mine, table.getValue("k").first)
        assertSame(mine, table.getValue("first:kit").first)
        assertSame(theirs, table.getValue("second:kit").first)
        assertEquals(setOf("second:kit"), theirs.aliases.toSet())
    }

    @Test
    fun `registering again replaces and releasing the owner removes only its commands`() {
        val commands = requireModule<CommandModule>()
        commands.add(first, "kit", "k")
        val new = commands.add(first, "kit")
        val theirs = commands.add(second, "warp")

        assertSame(new, table.getValue("kit").first)
        assertNull(table["k"])

        ModuleManager.releaseOwner(first)

        assertEquals(setOf("warp", "second:warp"), table.keys)
        assertSame(theirs, table.getValue("warp").first)
        assertFalse(commands.unregisterCommand(first, "kit"))
    }

    @Test
    fun `a taken brigadier command is renamed with its whole tree`() {
        val commands = requireModule<CommandModule>()
        commands.add(first, "kit")
        val brigadier = BrigadierCommand(
            BrigadierCommand.literalArgumentBuilder("kit")
                .then(BrigadierCommand.literalArgumentBuilder("give")),
        )

        commands.registerBrigadier(second, brigadier)

        val registered = table.getValue("second:kit").second as BrigadierCommand
        val node: LiteralCommandNode<CommandSource> = registered.node
        assertEquals("second:kit", node.name)
        assertEquals(listOf("give"), node.children.map { it.name })
    }

    @Test
    fun `only registered plugins can own commands and files`() {
        assertFailsWith<IllegalArgumentException> { requireModule<CommandModule>().add("nobody", "kit") }
        assertFailsWith<IllegalArgumentException> { requireModule<FilesModule>().yaml("nobody" as Any, "a.yml") }
    }

    @Test
    fun `files live in the folder of the plugin id`() {
        requireModule<FilesModule>().yaml(first, "data.yml", mapOf("a" to 1)).save()

        assertTrue(plugins.resolve("first/data.yml").isFile)
    }

    @Test
    fun `tasks are scheduled in milliseconds and can be cancelled`() {
        val tasks = requireModule<TasksModule>()

        val once = tasks.runAsyncLater(first, 2.seconds) {}
        tasks.runAsyncTimer(first, 10.microseconds) {}

        assertEquals(listOf(2000L to 0L, 1L to 1L), scheduled)
        assertFalse(once.isCancelled)
        once.cancel()
        assertTrue(once.isCancelled)
        assertFailsWith<IllegalArgumentException> { tasks.runAsyncTimer(first, 0.seconds) {} }
        assertFailsWith<IllegalArgumentException> { tasks.runAsyncLater(first, (-1).seconds) {} }
    }
}
