package de.devsylum.mcmmogui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class McmmoVersionTest {
    @Test
    fun `2_3_000 and newer`() {
        assertTrue(McmmoVersion.supported("2.3.000"))
        assertTrue(McmmoVersion.supported("2.3.002"))
        assertTrue(McmmoVersion.supported("2.4.001-SNAPSHOT"))
        assertFalse(McmmoVersion.supported("2.2.054"))
        // A version mcMMO doesn't write as numbers: not refused
        assertTrue(McmmoVersion.supported("dev"))
    }
}
