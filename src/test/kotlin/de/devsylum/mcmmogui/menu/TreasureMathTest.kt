package de.devsylum.mcmmogui.menu

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The treasure views' numbers against mcMMO's own rolls, with mcMMO's default treasure lists where they matter. */
class TreasureMathTest {

    private fun close(expected: List<Double>, actual: List<Double>) {
        assertEquals(expected.size, actual.size, "$actual")
        expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, 1e-9, "$actual") }
    }

    @Test
    fun `shake - a whole-number roll, so three times 33_3 drop 34, 33 and 33 and always something`() {
        // fishing_treasures.yml's default Shake list for a few mobs: three entries of 33.3
        close(listOf(34.0, 33.0, 33.0), TreasureMath.shake(listOf(33.3, 33.3, 33.3)))
        // A fraction at the start behaves as a whole percent
        close(listOf(1.0, 49.0), TreasureMath.shake(listOf(0.5, 49.5)))
        close(listOf(50.0, 49.0), TreasureMath.shake(listOf(50.0, 49.0)))
    }

    @Test
    fun `shake - a list past 100 cuts the last ones short, and an entry not shown still takes its share`() {
        close(listOf(60.0, 40.0, 0.0), TreasureMath.shake(listOf(60.0, 60.0, 10.0)))
        // A player's INVENTORY entry (BEDROCK) of 20 before a head of 90: the head gets what is left, 80, not 90
        val shares = TreasureMath.shake(listOf(20.0, 90.0))
        close(listOf(20.0, 80.0), shares)
        assertEquals(100.0, shares.sum())
    }

    @Test
    fun `first success - 100 percent on every item means only the first can come`() {
        close(listOf(100.0, 0.0, 0.0), TreasureMath.firstSuccess(listOf(100.0, 100.0, 100.0)))
        close(listOf(50.0, 25.0), TreasureMath.firstSuccess(listOf(50.0, 50.0)))
        close(listOf(100.0), TreasureMath.firstSuccess(listOf(250.0)))
    }

    @Test
    fun `luck - a third more, never past 100`() {
        assertEquals(13.33, TreasureMath.lucky(10.0, true), 1e-9)
        assertEquals(10.0, TreasureMath.lucky(10.0, false))
        assertEquals(100.0, TreasureMath.lucky(90.0, true))
    }

    private fun e(item: String, level: Int, chance: Double) = TreasureMath.Entry(item, level, chance)

    /** treasures.yml's default Hylian Luck: each group gives its three items at 100 % from level 0. */
    private val hylian = linkedMapOf(
        "Allium" to listOf(e("poppy", 0, 100.0), e("dandelion", 0, 100.0)),
        "Azure_Bluet" to listOf(e("poppy", 0, 100.0), e("dandelion", 0, 100.0)),
        "Fern" to listOf(e("melon_seeds", 0, 100.0), e("pumpkin_seeds", 0, 100.0)),
        "Flower_Pot" to listOf(e("emerald", 0, 100.0)),
    )

    @Test
    fun `by level - blocks with the same items in one row, Hylian Luck's only first one listed`() {
        val levels = TreasureMath.byLevel(hylian, level = 500, gate = 0, sequential = true, lucky = false)!!
        assertEquals(listOf(listOf("Allium", "Azure_Bluet"), listOf("Fern"), listOf("Flower_Pot")), levels.groups.map { it.blocks })
        assertEquals(listOf("poppy" to 100.0), levels.groups[0].items)
        assertNull(levels.unlockLevel)
        assertNull(levels.nextLevel)
    }

    @Test
    fun `by level - below Hylian Luck's rank 1 the first treasures with the level they come at`() {
        val levels = TreasureMath.byLevel(hylian, level = 3, gate = 10, sequential = true, lucky = false)!!
        assertEquals(10, levels.unlockLevel)
        assertEquals(3, levels.groups.size)
        assertNull(levels.nextLevel)
    }

    /** Archaeology rolls each treasure on its own: chances add, none cuts another short. */
    @Test
    fun `by level - Archaeology lists what the level reaches, each at its own chance, and the next level`() {
        val map = linkedMapOf(
            "Dirt" to listOf(e("glowstone_dust", 50, 5.0), e("diamond", 350, 0.13), e("cake", 750, 0.05)),
            "Gravel" to listOf(e("glowstone_dust", 50, 5.0), e("diamond", 350, 0.13), e("cake", 750, 0.05)),
            "Sand" to listOf(e("glowstone_dust", 50, 5.0), e("quartz", 850, 0.1)),
        )
        val at400 = TreasureMath.byLevel(map, level = 400, gate = 0, sequential = false, lucky = false)!!
        assertEquals(listOf(listOf("Dirt", "Gravel"), listOf("Sand")), at400.groups.map { it.blocks })
        assertEquals(listOf("glowstone_dust" to 5.0, "diamond" to 0.13), at400.groups[0].items)
        assertEquals(750, at400.nextLevel)
        val below = TreasureMath.byLevel(map, level = 10, gate = 0, sequential = false, lucky = false)!!
        assertEquals(50, below.unlockLevel)
        assertEquals(listOf("glowstone_dust" to 5.0), below.groups[0].items)
        assertEquals(350, below.nextLevel)
        val lucky = TreasureMath.byLevel(map, level = 400, gate = 0, sequential = false, lucky = true)!!
        assertEquals(5.0 * TreasureMath.LUCKY_MODIFIER, lucky.groups[0].items[0].second, 1e-9)
        assertNull(TreasureMath.byLevel(emptyMap<String, List<TreasureMath.Entry<String>>>(), 1, 0, false, false))
    }

    @Test
    fun `Fishing - rarities without items are left out of the total`() {
        assertEquals(7.25, TreasureMath.total(listOf(3.5 to true, 2.75 to true, 1.25 to false, 1.0 to true)), 1e-9)
    }

    /** What ExperienceBarManager leaves: disableAllBars hides every skill, resetBarSettings only the child skills. */
    @Test
    fun `XP bars are off only when every non-child skill's bar is disabled`() {
        val nonChild = listOf("MINING", "FISHING", "HERBALISM")
        val children = setOf("SALVAGE", "SMELTING")
        assertFalse(TreasureMath.barsOn(nonChild.toSet() + children, nonChild), "after /mmoxpbar disable")
        assertTrue(TreasureMath.barsOn(children, nonChild), "after /mmoxpbar reset")
        assertTrue(TreasureMath.barsOn(setOf("MINING"), nonChild), "one skill hidden")
    }

    @Test
    fun `a row is named by its shortest block, the first on a tie`() {
        assertEquals(0, TreasureMath.shortest(listOf("Flower_Pot", "Potted_Crimson_Fungus")))
        assertEquals(1, TreasureMath.shortest(listOf("Short_Grass", "Fern", "Dead_Bush", "Moss")))
    }
}
