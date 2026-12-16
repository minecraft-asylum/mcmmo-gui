package de.devsylum.mcmmogui.menu

import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CancelWatchTest {

    @Test
    fun `a cancel inside the watch counts, one outside it doesn't`() {
        val watch = CancelWatch()
        watch.cancelled()
        assertFalse(watch.watch {})
        assertTrue(watch.watch { watch.cancelled() })
        // Each watch starts afresh
        assertFalse(watch.watch {})
    }

    @Test
    fun `a watch inside another counts for both`() {
        val watch = CancelWatch()
        var inner = false
        val outer = watch.watch { inner = watch.watch { watch.cancelled() } }
        assertTrue(inner)
        assertTrue(outer)
        // A cancel before the inner watch is the outer's alone
        var second = true
        assertTrue(watch.watch { watch.cancelled(); second = watch.watch {} })
        assertFalse(second)
    }

    @Test
    fun `a run that throws ends the watch`() {
        val watch = CancelWatch()
        assertFailsWith<IllegalStateException> { watch.watch { watch.cancelled(); error("mcMMO failed") } }
        watch.cancelled()
        assertFalse(watch.watch {})
    }

    /**
     * Folia: two players in different regions run a command each at the same moment, and another plugin cancels the
     * party event of one of them. Only that player's command was blocked.
     */
    @Test
    fun `a cancel on one thread never counts for a watch on another`() {
        val watch = CancelWatch()
        val rounds = 200
        val together = CyclicBarrier(2)
        val results = Array(2) { BooleanArray(rounds) }
        val threads = (0..1).map { index ->
            thread {
                repeat(rounds) { round ->
                    results[index][round] = watch.watch {
                        together.await(10, TimeUnit.SECONDS)
                        // The first thread's event is cancelled, while the second's watch is open too
                        if (index == 0) watch.cancelled()
                        together.await(10, TimeUnit.SECONDS)
                    }
                }
            }
        }
        threads.forEach { it.join(TimeUnit.SECONDS.toMillis(30)) }
        assertEquals(List(rounds) { true }, results[0].toList())
        assertEquals(List(rounds) { false }, results[1].toList())
    }
}
