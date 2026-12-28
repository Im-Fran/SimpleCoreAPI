package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.modules.dialog.FormValues
import cl.franciscosolis.simplecoreapi.modules.dialog.PendingResponses
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class DialogResponsesTest {

    private val fields = listOf(
        FormField.Text("name", "Name", maxLength = 4),
        FormField.Toggle("pvp", "PvP"),
        FormField.Range("size", "Size", 1f, 10f),
        FormField.Option("color", "Color", listOf(FormField.Choice("red", "Red"))),
    )
    private val valid = mapOf<String, Any?>("name" to "Fran", "pvp" to true, "size" to 10f, "color" to "red")

    private fun parse(values: Map<String, Any?>) = FormValues.parse(fields) { values[it.key] }

    @Test
    fun `valid answers are typed`() {
        val values = assertNotNull(parse(valid))

        assertEquals("Fran", values.text("name"))
        assertEquals(true, values.toggle("pvp"))
        assertEquals(10f, values.number("size"))
        assertEquals("red", values.text("color"))
        assertFailsWith<IllegalArgumentException> { values.toggle("name") }
        assertFailsWith<IllegalArgumentException> { values.text("nope") }
    }

    @Test
    fun `a byte counts as a boolean`() {
        assertEquals(false, parse(valid + ("pvp" to 0))?.toggle("pvp"))
    }

    @Test
    fun `missing, mistyped, too long and out of range answers are discarded`() {
        valid.keys.forEach { assertNull(parse(valid - it), "missing $it") }
        listOf(
            "name" to 1, "name" to "Francisco", "name" to "a\nb", "name" to "§cx",
            "pvp" to "true", "pvp" to 2,
            "size" to "5", "size" to 0.5f, "size" to 11, "size" to Float.NaN, "size" to Float.POSITIVE_INFINITY,
            "color" to "blue", "color" to true,
        ).forEach { assertNull(parse(valid + it), "$it") }
    }

    @Test
    fun `a range with a step only gives positions of the slider`() {
        val field = FormField.Range("n", "n", 0f, 10f, initial = 1f, step = 4f)
        fun sent(value: Float) = FormValues.parse(listOf(field)) { value }?.number("n")

        assertEquals(1f, sent(0f))
        assertEquals(5f, sent(4.2f))
        assertEquals(9f, sent(10f))
        // The nearest position, 1.2, is out of range.
        val coarse = FormField.Range("n", "n", 0f, 1f, step = 0.6f)
        assertEquals(0.6f, FormValues.parse(listOf(coarse)) { 1f }?.number("n"))
        val tenths = FormField.Range("n", "n", 0f, 1f, step = 0.1f)
        assertEquals(1f, FormValues.parse(listOf(tenths)) { 1f }?.number("n"))
    }

    @Test
    fun `invalid definitions are rejected`() {
        assertFailsWith<IllegalArgumentException> { FormField.Text("a b", "x") }
        assertFailsWith<IllegalArgumentException> { FormField.Range("a", "x", 2f, 1f) }
        assertFailsWith<IllegalArgumentException> { FormField.Option<String>("a", "x", emptyList()) }
    }

    private var now = 0L
    private val pending = PendingResponses<String> { now }
    private val player = UUID.randomUUID()

    @Test
    fun `only the shown player answers, and only once`() {
        val id = pending.register("owner", player, 5.seconds, "handler")

        assertNull(pending.take(UUID.randomUUID(), id))
        assertNull(pending.take(player, UUID.randomUUID()))
        assertEquals("handler", pending.take(player, id))
        assertNull(pending.take(player, id))
    }

    @Test
    fun `answers expire and abandoned dialogs do not pile up`() {
        val id = pending.register("owner", player, 5.seconds, "handler")
        pending.register("owner", UUID.randomUUID(), 5.seconds, "other")
        now = 5.seconds.inWholeNanoseconds

        assertNull(pending.take(player, id))
        pending.register("owner", player, 5.seconds, "new")
        assertEquals(1, pending.size)
    }

    @Test
    fun `a newer dialog, the player leaving or the owner disabling discard it`() {
        val old = pending.register("owner", player, 5.seconds, "old")
        val new = pending.register("owner", player, 5.seconds, "new")
        assertNull(pending.take(player, old))

        pending.discardOwner("someone else")
        assertEquals(1, pending.size)
        pending.discardOwner("owner")
        assertNull(pending.take(player, new))

        pending.register("owner", player, 5.seconds, "again")
        pending.discardPlayer(player)
        assertEquals(0, pending.size)
    }

    @Test
    fun `a dialog waiting for its timer survives late answers and expires once`() {
        val id = pending.registerTimed("owner", player, 5.seconds, "handler")
        now = 5.seconds.inWholeNanoseconds
        pending.register("owner", UUID.randomUUID(), 5.seconds, "other")

        assertNull(pending.take(player, id))
        assertEquals("handler", pending.expire(player, id))
        assertNull(pending.expire(player, id))
    }

    @Test
    fun `an answered, replaced or discarded dialog does not expire`() {
        val answered = pending.registerTimed("owner", player, 5.seconds, "a")
        pending.take(player, answered)
        assertNull(pending.expire(player, answered))

        val replaced = pending.registerTimed("owner", player, 5.seconds, "b")
        pending.registerTimed("owner", player, 5.seconds, "c")
        assertNull(pending.expire(player, replaced))

        val gone = pending.registerTimed("owner", player, 5.seconds, "d")
        pending.discardPlayer(player)
        assertNull(pending.expire(player, gone))
    }
}
