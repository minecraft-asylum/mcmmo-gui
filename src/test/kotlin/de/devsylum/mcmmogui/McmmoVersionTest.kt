package de.devsylum.mcmmogui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class McmmoVersionTest {
    @Test
    fun `2_2_040 and newer`() {
        assertTrue(McmmoVersion.supported("2.2.040"))
        assertTrue(McmmoVersion.supported("2.2.054"))
        assertTrue(McmmoVersion.supported("2.3.000"))
        assertTrue(McmmoVersion.supported("2.3.002"))
        assertTrue(McmmoVersion.supported("2.4.001-SNAPSHOT"))
        assertFalse(McmmoVersion.supported("2.2.038"))
        assertFalse(McmmoVersion.supported("2.2.000-RC1"))
        assertFalse(McmmoVersion.supported("2.1.231"))
        // A version mcMMO doesn't write as numbers: not refused
        assertTrue(McmmoVersion.supported("dev"))
    }

    @Test
    fun `before 2_3_000, where McmmoSource names skills itself`() {
        assertFalse(McmmoVersion.atLeast("2.2.040", "2.3.000"))
        assertFalse(McmmoVersion.atLeast("2.2.054", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("2.3.000", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("2.3.002", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("2.10.000", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("dev", "2.3.000"))
    }
}
