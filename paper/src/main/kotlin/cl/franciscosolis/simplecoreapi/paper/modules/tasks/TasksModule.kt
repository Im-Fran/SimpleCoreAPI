package cl.franciscosolis.simplecoreapi.paper.modules.tasks

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.tasks.Task
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.plugin.Plugin
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * Task scheduling on Paper, built on the schedulers that also work on Folia.
 *
 * ```kotlin
 * val tasks = requireModule<TasksModule>()
 * val autosave = tasks.runTimer(plugin, 5.minutes) { save() }
 * autosave.cancel()
 * ```
 *
 * [run], [runLater] and [runTimer] use the global region scheduler: the main thread on Paper. On
 * Folia it must not touch blocks or entities: use [runAt] or [runFor] for that.
 *
 * Durations of tick based tasks are rounded up to whole ticks (50 ms), with a minimum of one tick.
 * The server cancels the tasks of a plugin when it is disabled, so this module keeps no track of
 * them.
 */
public class TasksModule : Module {

    /** Runs [action] on the global region on the next tick. */
    public fun run(plugin: Plugin, action: () -> Unit): Task =
        Bukkit.getGlobalRegionScheduler().run(plugin) { action() }.asTask()

    /** Runs [action] on the global region after [delay]. */
    public fun runLater(plugin: Plugin, delay: Duration, action: () -> Unit): Task =
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, { action() }, delayTicks(delay)).asTask()

    /** Runs [action] on the global region every [period], the first time after [delay]. */
    public fun runTimer(plugin: Plugin, period: Duration, delay: Duration = period, action: () -> Unit): Task {
        val every = periodTicks(period)
        return Bukkit.getGlobalRegionScheduler()
            .runAtFixedRate(plugin, { action() }, delayTicks(delay), every)
            .asTask()
    }

    /** Runs [action] off the server's tick threads as soon as possible. */
    public fun runAsync(plugin: Plugin, action: () -> Unit): Task =
        Bukkit.getAsyncScheduler().runNow(plugin) { action() }.asTask()

    /** Runs [action] off the server's tick threads after [delay], measured in real time. */
    public fun runAsyncLater(plugin: Plugin, delay: Duration, action: () -> Unit): Task {
        checkDelay(delay)
        return Bukkit.getAsyncScheduler()
            .runDelayed(plugin, { action() }, delay.inWholeNanoseconds, TimeUnit.NANOSECONDS)
            .asTask()
    }

    /** Runs [action] off the server's tick threads every [period], the first time after [delay]. */
    public fun runAsyncTimer(plugin: Plugin, period: Duration, delay: Duration = period, action: () -> Unit): Task {
        checkPeriod(period)
        checkDelay(delay)
        return Bukkit.getAsyncScheduler()
            .runAtFixedRate(
                plugin,
                { action() },
                delay.inWholeNanoseconds,
                period.inWholeNanoseconds,
                TimeUnit.NANOSECONDS,
            )
            .asTask()
    }

    /**
     * Runs [action] on the thread of the region that owns [location]: once after [delay], or every
     * [period] when one is given.
     */
    public fun runAt(
        plugin: Plugin,
        location: Location,
        delay: Duration = Duration.ZERO,
        period: Duration? = null,
        action: () -> Unit,
    ): Task {
        val scheduler = Bukkit.getRegionScheduler()
        val first = delayTicks(delay)
        val task = if (period == null) {
            scheduler.runDelayed(plugin, location, { action() }, first)
        } else {
            scheduler.runAtFixedRate(plugin, location, { action() }, first, periodTicks(period))
        }
        return task.asTask()
    }

    /**
     * Runs [action] on the thread that owns [entity], following it between regions: once after
     * [delay], or every [period] when one is given.
     *
     * An entity that is removed from the server (a player that quits, a mob that dies) cannot run
     * tasks any more, and [retired] is called instead of the pending [action]:
     * - if it was **already removed**, nothing is scheduled, [retired] is called right away on the
     *   calling thread and `null` is returned;
     * - if it is removed **later**, the server calls [retired] on the thread that owned it.
     */
    public fun runFor(
        plugin: Plugin,
        entity: Entity,
        delay: Duration = Duration.ZERO,
        period: Duration? = null,
        retired: () -> Unit = {},
        action: () -> Unit,
    ): Task? {
        val first = delayTicks(delay)
        val task = if (period == null) {
            entity.scheduler.runDelayed(plugin, { action() }, retired, first)
        } else {
            entity.scheduler.runAtFixedRate(plugin, { action() }, retired, first, periodTicks(period))
        }
        if (task == null) retired()
        return task?.asTask()
    }

    private fun checkDelay(delay: Duration) {
        require(!delay.isNegative() && delay.isFinite()) { "Invalid delay: $delay" }
    }

    private fun checkPeriod(period: Duration) {
        require(period.isPositive() && period.isFinite()) { "Invalid period: $period" }
    }

    private fun delayTicks(delay: Duration): Long {
        checkDelay(delay)
        return ticks(delay)
    }

    private fun periodTicks(period: Duration): Long {
        checkPeriod(period)
        return ticks(period)
    }

    private fun ticks(duration: Duration): Long {
        val nanos = duration.inWholeNanoseconds
        val whole = nanos / NANOS_PER_TICK + if (nanos % NANOS_PER_TICK == 0L) 0 else 1
        return whole.coerceAtLeast(1)
    }

    private fun ScheduledTask.asTask(): Task {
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
