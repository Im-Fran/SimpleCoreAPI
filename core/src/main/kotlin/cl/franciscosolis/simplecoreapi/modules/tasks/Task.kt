package cl.franciscosolis.simplecoreapi.modules.tasks

/**
 * A task scheduled through the `TasksModule` of a platform.
 *
 * There is no way to resume it: once cancelled, schedule a new one.
 */
public interface Task {

    /** `true` once the task has been cancelled. */
    public val isCancelled: Boolean

    /** Stops the runs that have not started yet. A run already in progress finishes. */
    public fun cancel()
}
