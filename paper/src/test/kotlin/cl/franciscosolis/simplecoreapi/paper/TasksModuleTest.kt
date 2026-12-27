package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import io.papermc.paper.threadedregions.scheduler.EntityScheduler
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import org.bukkit.entity.Entity
import org.bukkit.entity.Zombie
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.lang.reflect.Proxy
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class TasksModuleTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: Plugin
    private lateinit var tasks: TasksModule
    private var runs = 0

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        plugin = MockBukkit.createMockPlugin("Owner")
        tasks = requireModule<TasksModule>()
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    private fun ticks(count: Long) = server.scheduler.performTicks(count)

    @Test
    fun `delays are rounded up to whole ticks`() {
        tasks.runLater(plugin, 75.milliseconds) { runs++ }

        ticks(1)
        assertEquals(0, runs)
        ticks(1)
        assertEquals(1, runs)
    }

    @Test
    fun `a zero delay waits one tick`() {
        tasks.run(plugin) { runs++ }
        tasks.runLater(plugin, 0.seconds) { runs++ }

        assertEquals(0, runs)
        ticks(1)
        assertEquals(2, runs)
    }

    // MockBukkit does not implement cancel() nor the state of Paper's ScheduledTask: cancellation is
    // checked against a fake entity scheduler further down.
    @Test
    fun `a timer repeats`() {
        tasks.runTimer(plugin, 1.seconds) { runs++ }

        ticks(19)
        assertEquals(0, runs)
        ticks(21)
        assertEquals(2, runs)
    }

    @Test
    fun `negative delays and empty periods are rejected`() {
        assertFailsWith<IllegalArgumentException> { tasks.runLater(plugin, (-1).seconds) {} }
        assertFailsWith<IllegalArgumentException> { tasks.runTimer(plugin, 0.seconds) {} }
        assertFailsWith<IllegalArgumentException> { tasks.runAsyncLater(plugin, (-1).seconds) {} }
        assertFailsWith<IllegalArgumentException> { tasks.runAsyncTimer(plugin, 0.seconds) {} }
    }

    @Test
    fun `disabling a plugin cancels its tasks`() {
        tasks.runTimer(plugin, 50.milliseconds) { runs++ }

        server.pluginManager.disablePlugin(plugin)
        ticks(5)

        assertEquals(0, runs)
    }

    @Test
    fun `an entity task runs while the entity exists`() {
        val world = server.addSimpleWorld("world")
        val entity = world.spawn(world.spawnLocation, Zombie::class.java)

        tasks.runFor(plugin, entity) { runs++ }
        ticks(1)

        assertEquals(1, runs)
    }

    /** An entity whose scheduler answers every call with [task]. */
    private fun entityAnswering(task: ScheduledTask?): Entity {
        val scheduler = fake<EntityScheduler> { task }
        return fake<Entity> { scheduler }
    }

    private inline fun <reified T> fake(crossinline handler: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            handler(method.name)
        } as T

    // MockBukkit schedules on removed entities too, unlike the server, which returns null.
    @Test
    fun `an entity that is already gone retires the task`() {
        var retired = false

        val task = tasks.runFor(plugin, entityAnswering(null), retired = { retired = true }) { runs++ }

        assertNull(task)
        assertTrue(retired)
        assertEquals(0, runs)
    }

    @Test
    fun `cancelling reaches the server task`() {
        var cancelled = false
        val native = fake<ScheduledTask> { method ->
            if (method == "cancel") {
                cancelled = true
                ScheduledTask.CancelledState.CANCELLED_BY_CALLER
            } else {
                cancelled
            }
        }
        val task = tasks.runFor(plugin, entityAnswering(native)) {}!!

        assertFalse(task.isCancelled)
        task.cancel()

        assertTrue(task.isCancelled)
    }

    @Test
    fun `a region task runs after its delay`() {
        val world = server.addSimpleWorld("world")
        tasks.runAt(plugin, world.spawnLocation, 100.milliseconds) { runs++ }

        ticks(1)
        assertEquals(0, runs)
        ticks(1)
        assertEquals(1, runs)
    }
}
