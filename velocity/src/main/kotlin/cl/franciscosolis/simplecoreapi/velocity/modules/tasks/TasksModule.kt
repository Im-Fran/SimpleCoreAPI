package cl.franciscosolis.simplecoreapi.velocity.modules.tasks

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.tasks.Task
import cl.franciscosolis.simplecoreapi.velocity.VelocityBootstrap
import com.velocitypowered.api.proxy.ProxyServer
import com.velocitypowered.api.scheduler.ScheduledTask
import com.velocitypowered.api.scheduler.TaskStatus
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * Task scheduling on Velocity, which has no main thread: every task is asynchronous.
 *
 * ```kotlin
 * val tasks = requireModule<TasksModule>()
 * val ping = tasks.runAsyncTimer(plugin, 30.seconds) { ping() }
 * ping.cancel()
 * ```
 *
 * The `plugin` parameter is the instance the proxy created from your `@Plugin` class. Durations are
 * rounded up to whole milliseconds. The proxy cancels every task when it shuts down.
 */
public class TasksModule : Module {

    private val proxy: ProxyServer get() = VelocityBootstrap.instance.server

    /** Runs [action] as soon as possible. */
    public fun runAsync(plugin: Any, action: () -> Unit): Task = schedule(plugin, 0, 0, action)

    /** Runs [action] after [delay]. */
    public fun runAsyncLater(plugin: Any, delay: Duration, action: () -> Unit): Task =
        schedule(plugin, delayMillis(delay), 0, action)

    /** Runs [action] every [period], the first time after [delay]. */
    public fun runAsyncTimer(plugin: Any, period: Duration, delay: Duration = period, action: () -> Unit): Task {
        require(period.isPositive() && period.isFinite()) { "Invalid period: $period" }
        return schedule(plugin, delayMillis(delay), millis(period), action)
    }

    override fun onOwnerDisable(owner: Any) {
        // tasksByPlugin throws for anything that is not a plugin.
        if (proxy.pluginManager.fromInstance(owner).isPresent) {
            proxy.scheduler.tasksByPlugin(owner).forEach(ScheduledTask::cancel)
        }
    }

    private fun schedule(plugin: Any, delay: Long, period: Long, action: () -> Unit): Task {
        val native = proxy.scheduler.buildTask(plugin, Runnable(action))
            .delay(delay, TimeUnit.MILLISECONDS)
            .repeat(period, TimeUnit.MILLISECONDS)
            .schedule()
        return object : Task {
            override val isCancelled: Boolean get() = native.status() == TaskStatus.CANCELLED
            override fun cancel() {
                native.cancel()
            }
        }
    }

    private fun delayMillis(delay: Duration): Long {
        require(!delay.isNegative() && delay.isFinite()) { "Invalid delay: $delay" }
        return millis(delay)
    }

    // Rounded up: a period below 1 ms would otherwise become 0, which means "do not repeat".
    private fun millis(duration: Duration): Long {
        val nanos = duration.inWholeNanoseconds
        return nanos / 1_000_000 + if (nanos % 1_000_000 == 0L) 0 else 1
    }
}
