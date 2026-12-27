package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.paper.modules.command.OwnedCommands
import io.papermc.paper.command.brigadier.BasicCommand
import io.papermc.paper.command.brigadier.Commands
import org.mockbukkit.mockbukkit.MockBukkit
import java.lang.reflect.Proxy
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OwnedCommandsTest {

    @AfterTest
    fun stop() {
        MockBukkit.unmock()
    }

    @Test
    fun `every register overload is attributed to the owner`() {
        MockBukkit.mock()
        val owner = MockBukkit.createMockPlugin("Owner")
        val metas = mutableListOf<Any?>()
        // Records the plugin metadata each call reaches the real registrar with.
        val registrar = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(Commands::class.java),
        ) { _, _, args ->
            metas += args[0]
            setOf("label")
        } as Commands
        val labels = mutableListOf<String>()
        val owned: Commands = OwnedCommands(registrar, owner) { labels += it }
        val node = Commands.literal("kit").build()
        val basic = BasicCommand { _, _ -> }

        owned.register(node)
        owned.register(node, "description")
        owned.register(node, listOf("k"))
        owned.register(node, "description", listOf("k"))
        owned.register("kit", basic)
        owned.register("kit", "description", basic)
        owned.register("kit", listOf("k"), basic)
        owned.register("kit", "description", listOf("k"), basic)

        assertEquals(List<Any?>(8) { owner.pluginMeta }, metas)
        assertEquals(8, labels.size)
    }
}
