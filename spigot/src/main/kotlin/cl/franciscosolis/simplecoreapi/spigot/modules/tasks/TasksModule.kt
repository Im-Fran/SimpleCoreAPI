package cl.franciscosolis.simplecoreapi.spigot.modules.tasks

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.tasks.Task
import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import kotlin.time.Duration

/**
 * Task scheduling on Spigot.
 *
 * ```kotlin
 * val tasks = requireModule<TasksModule>()
 * val autosave = tasks.runTimer(plugin, 5.minutes) { save() }
 * autosave.cancel()
 * ```
 *
 * Durations are rounded up to whole ticks (50 ms), with a minimum of one tick. The server cancels
 * the tasks of a plugin when it is disabled, so this module keeps no track of them.
 */
public class TasksModule : Module {

    private val scheduler: BukkitScheduler get() = Bukkit.getScheduler()

    /** Runs [action] on the main thread on the next tick. */
    public fun run(plugin: Plugin, action: () -> Unit): Task =
        scheduler.runTask(plugin, Runnable(action)).asTask()

    /** Runs [action] on the main thread after [delay]. */
    public fun runLater(plugin: Plugin, delay: Duration, action: () -> Unit): Task =
        scheduler.runTaskLater(plugin, Runnable(action), delayTicks(delay)).asTask()

    /** Runs [action] on the main thread every [period], the first time after [delay]. */
    public fun runTimer(plugin: Plugin, period: Duration, delay: Duration = period, action: () -> Unit): Task {
        val every = periodTicks(period)
        return scheduler.runTaskTimer(plugin, Runnable(action), delayTicks(delay), every).asTask()
    }

    /** Runs [action] off the main thread as soon as possible. */
    public fun runAsync(plugin: Plugin, action: () -> Unit): Task =
        scheduler.runTaskAsynchronously(plugin, Runnable(action)).asTask()

    /** Runs [action] off the main thread after [delay]. */
    public fun runAsyncLater(plugin: Plugin, delay: Duration, action: () -> Unit): Task =
        scheduler.runTaskLaterAsynchronously(plugin, Runnable(action), delayTicks(delay)).asTask()

    /** Runs [action] off the main thread every [period], the first time after [delay]. */
    public fun runAsyncTimer(plugin: Plugin, period: Duration, delay: Duration = period, action: () -> Unit): Task {
        val every = periodTicks(period)
        return scheduler.runTaskTimerAsynchronously(plugin, Runnable(action), delayTicks(delay), every).asTask()
    }

    private fun delayTicks(delay: Duration): Long {
        require(!delay.isNegative() && delay.isFinite()) { "Invalid delay: $delay" }
        return ticks(delay)
    }

    private fun periodTicks(period: Duration): Long {
        require(period.isPositive() && period.isFinite()) { "Invalid period: $period" }
        return ticks(period)
    }

    private fun ticks(duration: Duration): Long {
        val nanos = duration.inWholeNanoseconds
        val whole = nanos / NANOS_PER_TICK + if (nanos % NANOS_PER_TICK == 0L) 0 else 1
        return whole.coerceAtLeast(1)
    }

    private fun BukkitTask.asTask(): Task {
        val native = this
        return object : Task {
            override val isCancelled: Boolean get() = native.isCancelled
            override fun cancel() {
                native.cancel()
            }
        }
    }

    private companion object {
        const val NANOS_PER_TICK = 50_000_000L
    }
}
