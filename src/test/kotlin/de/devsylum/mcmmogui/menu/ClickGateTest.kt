package de.devsylum.mcmmogui.menu

import net.kyori.adventure.key.Key
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ClickGateTest {

    private val gate = ClickGate<String>()
    private val a = UUID.randomUUID()
    private val b = UUID.randomUUID()

    @Test
    fun `one click per dialog, the first counts`() {
        val shown = gate.show(a)
        val one = shown.add("eins")
        val two = shown.add("zwei")
        assertEquals("eins", gate.accept(a, one))
        assertNull(gate.accept(a, one))
        assertNull(gate.accept(a, two))
    }

    @Test
    fun `an older dialog's buttons are dead once a new one is shown`() {
        val old = gate.show(a).add("alt")
        val new = gate.show(a).add("neu")
        assertNull(gate.accept(a, old))
        assertEquals("neu", gate.accept(a, new))
    }

    @Test
    fun `another player's key, or a foreign one, does nothing`() {
        val key = gate.show(a).add("x")
        gate.show(b)
        assertNull(gate.accept(b, key))
        assertNull(gate.accept(a, Key.key("otherplugin", "dialog.1/0")))
        assertEquals("x", gate.accept(a, key))
    }

    @Test
    fun `forgotten on quit`() {
        val key = gate.show(a).add("x")
        gate.forget(a)
        assertNull(gate.accept(a, key))
    }
}
