package cl.franciscosolis.simplecoreapi.bungee.modules.tasks

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.modules.tasks.Task
import net.md_5.bungee.api.ProxyServer
import net.md_5.bungee.api.plugin.Plugin
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * Task scheduling on BungeeCord, which has no main thread: every task is asynchronous.
 *
 * ```kotlin
 * val tasks = requireModule<TasksModule>()
 * val ping = tasks.runAsyncTimer(plugin, 30.seconds) { ping() }
 * ping.cancel()
 * ```
 *
 * Durations are rounded up to whole milliseconds. The proxy cancels the tasks of a plugin when it
 * shuts down.
 */
public class TasksModule : Module {

    /** Runs [action] as soon as possible. */
    public fun runAsync(plugin: Plugin, action: () -> Unit): Task = schedule(plugin, 0, 0, action)

    /** Runs [action] after [delay]. */
    public fun runAsyncLater(plugin: Plugin, delay: Duration, action: () -> Unit): Task =
        schedule(plugin, delayMillis(delay), 0, action)

    /** Runs [action] every [period], the first time after [delay]. */
    public fun runAsyncTimer(plugin: Plugin, period: Duration, delay: Duration = period, action: () -> Unit): Task {
        require(period.isPositive() && period.isFinite()) { "Invalid period: $period" }
        return schedule(plugin, delayMillis(delay), millis(period), action)
    }

    override fun onOwnerDisable(owner: Any) {
        if (owner is Plugin) ProxyServer.getInstance().scheduler.cancel(owner)
    }

    private fun schedule(plugin: Plugin, delay: Long, period: Long, action: () -> Unit): Task {
        val native = ProxyServer.getInstance().scheduler
            .schedule(plugin, Runnable(action), delay, period, TimeUnit.MILLISECONDS)
        return object : Task {
            // BungeeCord's ScheduledTask cannot be asked whether it was cancelled.
            @Volatile
            override var isCancelled: Boolean = false
                private set

            override fun cancel() {
                isCancelled = true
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
