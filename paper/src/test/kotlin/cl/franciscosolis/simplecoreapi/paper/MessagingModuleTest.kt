package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.messaging.PluginMessages
import cl.franciscosolis.simplecoreapi.paper.modules.messaging.MessagingModule
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MessagingModuleTest {

    @BeforeTest
    fun start() {
        MockBukkit.mock()
        MockBukkit.createMockPlugin("SimpleCoreAPI")
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    @Test
    fun `messages reach the listeners of their channel until the plugin is released`() {
        val server = checkNotNull(MockBukkit.getMock())
        val plugin = MockBukkit.createMockPlugin("Kit")
        val player = server.addPlayer()
        val messaging = requireModule<MessagingModule>()
        val received = mutableListOf<String>()
        messaging.listen(plugin, "sync") { _, data -> received += data.decodeToString() }
        val envelope = PluginMessages.encode("kit:sync", "hi".toByteArray(), PluginMessages.MAX_TO_SERVER)

        server.messenger.dispatchIncomingMessage(player, PluginMessages.CHANNEL, envelope)
        server.messenger.dispatchIncomingMessage(player, PluginMessages.CHANNEL, byteArrayOf(1, 2))
        // No proxy announced the channel.
        assertFalse(messaging.send(plugin, player, "sync", byteArrayOf()))
        ModuleManager.releaseOwner(plugin)
        server.messenger.dispatchIncomingMessage(player, PluginMessages.CHANNEL, envelope)

        assertEquals(listOf("hi"), received)
    }
}
