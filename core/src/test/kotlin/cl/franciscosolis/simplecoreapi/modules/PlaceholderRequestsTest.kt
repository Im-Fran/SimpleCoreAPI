package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.placeholder.answerPlaceholder
import cl.franciscosolis.simplecoreapi.modules.placeholder.isPlaceholderIdentifier
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceholderRequestsTest {

    private val logger = Logger.getAnonymousLogger().apply { useParentHandlers = false }

    @Test
    fun `identifiers cannot hold the separator of PlaceholderAPI`() {
        assertTrue(isPlaceholderIdentifier("my-plugin2"))
        listOf("", "My", "my_plugin", "a%b", "a b").forEach { assertFalse(isPlaceholderIdentifier(it), it) }
    }

    @Test
    fun `a resolver that throws leaves the placeholder unresolved`() {
        assertNull(answerPlaceholder(logger, "coins") { error("boom") })
        assertEquals("5", answerPlaceholder(logger, "coins") { "5" })
    }
}
