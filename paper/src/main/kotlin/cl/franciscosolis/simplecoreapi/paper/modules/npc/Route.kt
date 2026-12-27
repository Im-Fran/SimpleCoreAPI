package cl.franciscosolis.simplecoreapi.paper.modules.npc

import org.bukkit.util.Vector
import kotlin.math.atan2
import kotlin.math.hypot

private const val TICKS_PER_SECOND = 20

internal data class RouteStep(val position: Vector, val yaw: Float)

/**
 * Straight lines from [start] through [points] at [speed] blocks per second, one tick at a time.
 * A loop goes from the last point back to the first. There is no pathfinding.
 */
internal class Route(start: Vector, points: List<Vector>, speed: Double, private val loop: Boolean, private var yaw: Float) {

    private val points = points.map { it.clone() }
    private val position = start.clone()
    private val perTick: Double
    private var target = 0
    private var finished = false

    init {
        require(points.isNotEmpty()) { "A route needs at least one point" }
        require(speed > 0 && speed.isFinite()) { "The speed of a route has to be positive, not $speed" }
        require(points.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() }) { "A route point is not finite" }
        perTick = speed / TICKS_PER_SECOND
    }

    /** Where the next tick ends, or `null` when the route is over. */
    fun next(): RouteStep? {
        if (finished) return null
        var left = perTick
        var moved = false
        // At most one lap per tick, so a loop over points that are all the same cannot spin forever.
        var reached = 0
        while (left > 0 && !finished && reached <= points.size) {
            val goal = points[target]
            val distance = position.distance(goal)
            if (distance > 0) {
                moved = true
                if (goal.x != position.x || goal.z != position.z) yaw = facing(position, goal).first
            }
            if (distance > left) {
                position.add(goal.clone().subtract(position).multiply(left / distance))
                left = 0.0
            } else {
                position.copy(goal)
                left -= distance
                reached++
                target++
                if (target == points.size) {
                    target = 0
                    finished = !loop
                }
            }
        }
        if (!moved) {
            finished = true
            return null
        }
        return RouteStep(position.clone(), yaw)
    }
}

/** Yaw and pitch, in degrees, of looking from [from] to [to]. */
internal fun facing(from: Vector, to: Vector): Pair<Float, Float> {
    val x = to.x - from.x
    val y = to.y - from.y
    val z = to.z - from.z
    return Math.toDegrees(atan2(-x, z)).toFloat() to Math.toDegrees(-atan2(y, hypot(x, z))).toFloat()
}
