package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.paper.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.paper.modules.files.yaml
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class OwnershipTest {

    private lateinit var server: ServerMock
    private lateinit var first: Plugin
    private lateinit var second: Plugin
    private val calls = mutableListOf<String>()

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        val self = MockBukkit.createMockPlugin("SimpleCoreAPI")
        first = MockBukkit.createMockPlugin("First")
        second = MockBukkit.createMockPlugin("Second")
        server.pluginManager.registerEvents(OwnerReleaseListener(self), self)
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    private fun CommandModule.add(plugin: Plugin, name: String, vararg aliases: String) =
        registerCommand(plugin, name, aliases.toList()) { _, _ -> calls += "${plugin.name}:$name" }

    private fun run(line: String) = server.commandMap.getCommand(line)
        ?.also { it.execute(server.consoleSender, line, emptyArray()) }

    @Test
    fun `two plugins with the same command do not override each other`() {
        val commands = requireModule<CommandModule>()
        val mine = commands.add(first, "kit")
        val theirs = commands.add(second, "kit")

        assertSame(mine, run("kit"))
        assertSame(mine, run("first:kit"))
        assertSame(theirs, run("second:kit"))
        assertEquals(listOf("First:kit", "First:kit", "Second:kit"), calls)
    }

    @Test
    fun `a command name does not take another plugin's alias`() {
        val commands = requireModule<CommandModule>()
        val login = commands.add(first, "login", "l")
        val other = commands.add(second, "l")

        assertSame(login, run("l"))
        assertSame(other, run("second:l"))
    }

    @Test
    fun `registering the same name again replaces the command of that plugin only`() {
        val commands = requireModule<CommandModule>()
        val old = commands.add(first, "kit")
        val new = commands.add(first, "Kit")

        assertNotSame(old, run("kit"))
        assertSame(new, run("kit"))
    }

    @Test
    fun `disabling a plugin removes only what it registered`() {
        val commands = requireModule<CommandModule>()
        commands.add(first, "kit", "k")
        commands.add(first, "home")
        val theirs = commands.add(second, "kit")
        val warp = commands.add(second, "warp")

        server.pluginManager.disablePlugin(first)

        assertNull(run("kit"))
        assertNull(run("k"))
        assertNull(run("home"))
        assertNull(run("first:kit"))
        assertSame(theirs, run("second:kit"))
        assertSame(warp, run("warp"))
        assertEquals(setOf("kit", "warp"), commands.commands)
    }

    @Test
    fun `disabling a plugin forgets its files without loading FilesModule`() {
        server.pluginManager.disablePlugin(second)
        assertEquals(false, ModuleManager.isLoaded(FilesModule::class.java))

        val files = requireModule<FilesModule>()
        val cached = files.yaml(first, "config.yml")
        assertSame(cached, files.yaml(first, "config.yml"))

        server.pluginManager.disablePlugin(first)

        assertNotSame(cached, files.yaml(first, "config.yml"))
    }
}
