package de.devsylum.mcmmogui.platform

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RepeatingTest {

    /** The platform's side of a repeating task: how often it was told to stop. */
    private class Platform {
        val stops = AtomicInteger()
        fun stop() {
            stops.incrementAndGet()
        }
    }

    @Test
    fun `each run hands the task its own handle`() {
        val handles = mutableListOf<Task>()
        val repeating = Repeating { handles += it }
        repeating.started {}
        repeating.tick()
        repeating.tick()
        assertEquals(2, handles.size)
        handles.forEach { assertSame(repeating, it) }
    }

    @Test
    fun `cancelled from inside its run, the platform stops it and it runs no more`() {
        val platform = Platform()
        var runs = 0
        val repeating = Repeating { runs++; it.cancel() }
        repeating.started(platform::stop)
        repeating.tick()
        assertEquals(1, platform.stops.get())
        // A run the platform had queued already
        repeating.tick()
        assertEquals(1, runs)
        assertTrue(repeating.isCancelled)
    }

    @Test
    fun `cancelled before the platform has handed back its handle, it stops once it has one`() {
        val platform = Platform()
        var runs = 0
        val repeating = Repeating { runs++ }
        repeating.cancel()
        assertEquals(0, platform.stops.get())
        repeating.started(platform::stop)
        assertEquals(1, platform.stops.get())
        repeating.tick()
        assertEquals(0, runs)
    }

    @Test
    fun `a run before the platform's handle is in runs the task`() {
        var runs = 0
        val repeating = Repeating { runs++ }
        repeating.tick()
        assertEquals(1, runs)
        assertFalse(repeating.isCancelled)
    }

    @Test
    fun `a cancel from another thread stops the runs on the task's own`() {
        val platform = Platform()
        val runs = AtomicInteger()
        val repeating = Repeating { runs.incrementAndGet() }
        repeating.started(platform::stop)
        val cancelled = CountDownLatch(1)
        val afterCancel = AtomicInteger(-1)
        val ticking = thread {
            while (cancelled.count > 0L) repeating.tick()
            // Every run after the cancel stops the platform's task instead
            val before = runs.get()
            repeat(10) { repeating.tick() }
            afterCancel.set(runs.get() - before)
        }
        Thread.sleep(5)
        repeating.cancel()
        cancelled.countDown()
        ticking.join(TimeUnit.SECONDS.toMillis(10))
        assertFalse(ticking.isAlive)
        assertEquals(0, afterCancel.get())
        assertTrue(platform.stops.get() >= 11)
    }
}
