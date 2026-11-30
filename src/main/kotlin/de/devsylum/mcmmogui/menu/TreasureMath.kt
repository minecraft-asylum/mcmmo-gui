package de.devsylum.mcmmogui.menu

import kotlin.math.max
import kotlin.math.min

/**
 * The arithmetic behind the treasure views, apart from mcMMO's types so that it can be tested: each function follows
 * one of mcMMO's rolls, named in its comment. Chances are in percent.
 */
internal object TreasureMath {

    /** ProbabilityUtil.LUCKY_MODIFIER: the Lucky perk's factor on every static chance it applies to. */
    const val LUCKY_MODIFIER = 1.333

    /** A chance as a lucky player rolls it (ProbabilityUtil.isStaticSkillRNGSuccessful), never above 100 %. */
    fun lucky(percent: Double, lucky: Boolean): Double = if (lucky) min(100.0, percent * LUCKY_MODIFIER) else percent

    /**
     * Shake (Fishing.chooseDrop): one whole-number roll from 0 to 99, and the first entry whose running sum of
     * Drop_Chance is above it. Each entry's share is therefore the count of rolls that land on it: three entries of
     * 33.3 give 34, 33 and 33, and a list past 100 cuts the last ones short. Every entry counts, the ones not shown
     * included. In the list's order, one share per entry.
     */
    fun shake(chances: List<Double>): List<Double> {
        val counts = IntArray(chances.size)
        for (roll in 0 until 100) {
            var sum = 0.0
            for ((i, chance) in chances.withIndex()) {
                sum += chance
                if (roll < sum) {
                    counts[i]++
                    break
                }
            }
        }
        return counts.map { it.toDouble() }
    }

    /**
     * Hylian Luck (HerbalismManager.processHylianLuck): the list is walked in order, each rolled with its own chance,
     * and the first success is the treasure. An item's chance is its own times the chance that none before it came.
     */
    fun firstSuccess(chances: List<Double>): List<Double> {
        var left = 1.0
        return chances.map { chance ->
            val p = chance.coerceIn(0.0, 100.0) / 100.0
            (left * p * 100.0).also { left *= 1.0 - p }
        }
    }

    /** One configured treasure: what it drops, from what level, how likely. */
    data class Entry<T>(val item: T, val dropLevel: Int, val chance: Double)

    /** Blocks that give the same items with the same chances, in one row; [blocks] in the map's order. */
    data class Group<T>(val blocks: List<String>, val items: List<Pair<T, Double>>)

    data class Levels<T>(val groups: List<Group<T>>, val unlockLevel: Int?, val nextLevel: Int?)

    /**
     * Archaeology and Hylian Luck, by level. Each treasure has a Level_Requirement; the player's [level] decides which
     * count, and below the first one (or below [gate], Hylian Luck's rank 1), the ones that come first are shown with
     * [Levels.unlockLevel] the level they come at. [sequential]: Hylian Luck's first-success walk; otherwise
     * Archaeology's roll per treasure (ExcavationManager). [lucky]: the player's chances with the Lucky perk.
     */
    fun <T> byLevel(map: Map<String, List<Entry<T>>>, level: Int, gate: Int, sequential: Boolean, lucky: Boolean): Levels<T>? {
        val levels = map.values.flatten().map { it.dropLevel }
        if (levels.isEmpty()) return null
        val first = max(gate, levels.min())
        val shown = max(level, first)
        val groups = LinkedHashMap<List<Pair<T, Double>>, MutableList<String>>()
        for ((block, treasures) in map) {
            val eligible = treasures.filter { it.dropLevel <= shown }
            val chances = eligible.map { lucky(it.chance.coerceIn(0.0, 100.0), lucky) }
            val shares = if (sequential) firstSuccess(chances) else chances
            val items = eligible.zip(shares).filter { it.second > 0.0 }.map { (entry, share) -> entry.item to share }
            if (items.isNotEmpty()) groups.getOrPut(items) { mutableListOf() } += block
        }
        if (groups.isEmpty()) return null
        return Levels(
            groups = groups.map { (items, blocks) -> Group(blocks, items) },
            unlockLevel = if (level < first) first else null,
            nextLevel = (levels + gate).filter { it > shown }.minOrNull(),
        )
    }

    /** Fishing: what all rarities with items add up to; one without items can't come. */
    fun total(rates: List<Pair<Double, Boolean>>): Double = rates.filter { it.second }.sumOf { it.first }

    /**
     * The XP-bar switch is off when every non-child skill's bar is disabled: what `/mmoxpbar disable`
     * (ExperienceBarManager.disableAllBars) leaves. `/mmoxpbar reset` leaves only the child skills disabled.
     */
    fun <S> barsOn(disabled: Set<S>, nonChild: Collection<S>): Boolean = !nonChild.all { it in disabled }

    /**
     * The Drops_From words every one of a row's [items] (material names) is configured with, in config order: what
     * the row's blocks have in common. Empty where an item has none on record or they share none.
     */
    fun sharedDroppers(items: List<String>, droppers: Map<String, List<String>>): List<String> {
        if (items.isEmpty()) return emptyList()
        val lists = items.map { droppers[it].orEmpty() }
        return lists.first().filter { word -> lists.all { word in it } }
    }

    /** The block to name a row by: the shortest name, so that the row's button stays short; ties in config order. */
    fun shortest(names: List<String>): Int = names.indices.minBy { names[it].length }
}
