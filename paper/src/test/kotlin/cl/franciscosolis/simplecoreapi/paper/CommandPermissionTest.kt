package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.command.CommandModule
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CommandPermissionTest {

    @BeforeTest
    fun start() {
        MockBukkit.mock()
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    @Test
    fun `a command neither runs nor completes without its permission`() {
        val server = checkNotNull(MockBukkit.getMock())
        val plugin = MockBukkit.createMockPlugin("Owner")
        val player = server.addPlayer()
        var runs = 0
        val command = requireModule<CommandModule>().registerCommand(
            plugin,
            "secret",
            permission = "owner.secret",
            tabCompleter = { _, _ -> listOf("hidden") },
        ) { _, _ -> runs++ }

        command.execute(player, "secret", emptyArray())
        assertEquals(0, runs)
        assertEquals(emptyList(), command.tabComplete(player, "secret", arrayOf("")))

        player.addAttachment(plugin, "owner.secret", true)
        command.execute(player, "secret", emptyArray())
        assertEquals(1, runs)
        assertEquals(listOf("hidden"), command.tabComplete(player, "secret", arrayOf("")))
    }
}
