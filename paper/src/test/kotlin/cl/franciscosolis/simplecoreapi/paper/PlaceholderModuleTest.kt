package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.placeholder.PlaceholderModule
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class PlaceholderModuleTest {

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
    fun `without PlaceholderAPI nothing registers and texts stay as they are`() {
        val module = requireModule<PlaceholderModule>()
        val plugin = MockBukkit.createMockPlugin("Owner")

        assertFalse(module.isAvailable)
        assertFalse(module.register(plugin, "owner") { _, _ -> "x" })
        assertEquals("%x_y%", module.set(null, "%x_y%"))
        module.unregister(plugin, "owner")
        assertFailsWith<IllegalArgumentException> { module.register(plugin, "Bad_id") { _, _ -> "x" } }
    }
}
