package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.paper.modules.npc.Route
import cl.franciscosolis.simplecoreapi.paper.modules.npc.RouteStep
import cl.franciscosolis.simplecoreapi.paper.modules.npc.facing
import org.bukkit.util.Vector
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RouteTest {

    private fun at(x: Double, y: Double, z: Double) = Vector(x, y, z)

    private fun route(vararg points: Vector, speed: Double = 10.0, loop: Boolean = false, yaw: Float = 0f) =
        Route(at(0.0, 0.0, 0.0), points.toList(), speed, loop, yaw)

    private fun assertPosition(x: Double, z: Double, step: RouteStep?) {
        assertNotNull(step)
        assertEquals(x, step.position.x, 1e-6)
        assertEquals(z, step.position.z, 1e-6)
    }

    @Test
    fun `moves speed over 20 blocks per tick and then ends`() {
        val route = route(at(0.0, 0.0, 1.0))

        assertPosition(0.0, 0.5, route.next())
        assertPosition(0.0, 1.0, route.next())
        assertNull(route.next())
    }

    @Test
    fun `what is left of a tick goes into the next segment`() {
        val route = route(at(0.0, 0.0, 0.75), at(1.0, 0.0, 0.75))

        route.next()

        assertPosition(0.25, 0.75, route.next())
    }

    @Test
    fun `a loop goes back to the first point`() {
        val route = route(at(0.0, 0.0, 1.0), at(1.0, 0.0, 1.0), loop = true)

        repeat(100) { assertNotNull(route.next()) }
    }

    @Test
    fun `a loop with nowhere to go ends`() {
        val route = route(at(0.0, 0.0, 0.0), at(0.0, 0.0, 0.0), loop = true)

        assertNull(route.next())
    }

    @Test
    fun `yaw looks where it walks and a vertical segment keeps it`() {
        fun yawTo(point: Vector, yaw: Float = 0f) = route(point, yaw = yaw).next()!!.yaw

        assertEquals(0f, yawTo(at(0.0, 0.0, 1.0)), 1e-3f)
        assertEquals(90f, yawTo(at(-1.0, 0.0, 0.0)), 1e-3f)
        assertEquals(180f, abs(yawTo(at(0.0, 0.0, -1.0))), 1e-3f)
        assertEquals(-90f, yawTo(at(1.0, 0.0, 0.0)), 1e-3f)
        assertEquals(42f, yawTo(at(0.0, 1.0, 0.0), yaw = 42f), 1e-3f)
    }

    @Test
    fun `facing gives yaw and pitch`() {
        val (yaw, pitch) = facing(at(0.0, 0.0, 0.0), at(0.0, 1.0, 1.0))

        assertEquals(0f, yaw, 1e-3f)
        assertEquals(-45f, pitch, 1e-3f)
    }

    @Test
    fun `invalid data is rejected`() {
        val there = at(0.0, 0.0, 1.0)

        assertFailsWith<IllegalArgumentException> { route() }
        for (speed in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException>("$speed") { route(there, speed = speed) }
        }
        assertFailsWith<IllegalArgumentException> { route(at(Double.NaN, 0.0, 0.0)) }
    }
}
