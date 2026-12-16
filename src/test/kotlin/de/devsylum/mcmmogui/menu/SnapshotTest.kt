package de.devsylum.mcmmogui.menu

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SnapshotTest {

    @Test
    fun `a read that another thread disturbed is read again`() {
        var tries = 0
        val read = Snapshot.of {
            tries++
            if (tries < Snapshot.TRIES) throw ConcurrentModificationException()
            listOf("Alpha", "Bravo")
        }
        assertEquals(listOf("Alpha", "Bravo"), read)
        assertEquals(Snapshot.TRIES, tries)
    }

    @Test
    fun `an undisturbed read is read once`() {
        var tries = 0
        assertEquals(1, Snapshot.of { ++tries })
    }

    @Test
    fun `disturbed every time, the last try's exception is thrown`() {
        var tries = 0
        assertFailsWith<ConcurrentModificationException> { Snapshot.of<Unit> { tries++; throw ConcurrentModificationException() } }
        assertEquals(Snapshot.TRIES, tries)
    }

    @Test
    fun `any other failure is thrown at once`() {
        var tries = 0
        assertFailsWith<IllegalStateException> { Snapshot.of<Unit> { tries++; error("mcMMO changed") } }
        assertEquals(1, tries)
    }

    @Test
    fun `a real concurrent change is absorbed`() {
        // What a CME looks like in practice: the list changes under its own iterator
        val live = mutableListOf(1, 2, 3)
        var first = true
        val copy = Snapshot.of {
            live.map { if (first) { first = false; live += 4 }; it }
        }
        assertEquals(listOf(1, 2, 3, 4), copy)
    }
}
