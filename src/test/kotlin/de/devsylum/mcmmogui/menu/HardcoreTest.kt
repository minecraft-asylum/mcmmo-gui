package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** mcMMO's death penalty and vampirism on a skill's page: one line each, only where mcMMO has them on for that skill. */
class HardcoreTest {

    @BeforeTest
    @AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    private val clicks = Clicks { Key.key("mcmmo-gui", "test") }

    private fun plain(c: Component): String = buildString {
        fun walk(x: Component) {
            if (x is TextComponent) append(x.content())
            x.children().forEach(::walk)
        }
        walk(c)
    }

    /** mcMMO's config as GeneralConfig answers it: per-skill switches, one share and threshold per mode. */
    private class Config(
        var on: Map<String, Set<Hardcore.Mode>> = emptyMap(),
        var percent: Map<Hardcore.Mode, Double> = mapOf(Hardcore.Mode.DEATH_PENALTY to 75.0, Hardcore.Mode.VAMPIRISM to 5.0),
        var threshold: Map<Hardcore.Mode, Int> = emptyMap(),
    ) {
        fun read(skill: String, child: Boolean = false) = Hardcore.of(
            child,
            on = { it in on[skill].orEmpty() },
            percent = { percent.getValue(it) },
            threshold = { threshold[it] ?: 0 },
        )
    }

    private val mining = SkillEntry(id = "MINING", name = "Mining", icon = "iron_pickaxe", level = 250, xp = 100, xpToNext = 1000)

    private fun page(hardcore: List<Hardcore>) =
        SkillPage(mining, emptyList(), "Abilities", "Stats", emptyList(), "Cooldown 5 s", 2, hardcore = hardcore)

    private fun summary(screen: Screen): List<String> = plain(screen.body.first().text).split('\n')

    @Test
    fun `only the modes on for that skill, with the config's share and threshold`() {
        val config = Config(
            on = mapOf("MINING" to setOf(Hardcore.Mode.DEATH_PENALTY, Hardcore.Mode.VAMPIRISM), "SWORDS" to setOf(Hardcore.Mode.VAMPIRISM)),
            percent = mapOf(Hardcore.Mode.DEATH_PENALTY to 30.0, Hardcore.Mode.VAMPIRISM to 12.5),
            threshold = mapOf(Hardcore.Mode.DEATH_PENALTY to 100),
        )
        assertEquals(
            listOf(Hardcore(Hardcore.Mode.DEATH_PENALTY, 30.0, 100), Hardcore(Hardcore.Mode.VAMPIRISM, 12.5, 0)),
            config.read("MINING"),
        )
        assertEquals(listOf(Hardcore.Mode.VAMPIRISM), config.read("SWORDS").map { it.mode })
        assertEquals(emptyList(), config.read("FISHING"))
    }

    @Test
    fun `none on a child skill, none for a share of 0`() {
        val config = Config(on = mapOf("SMELTING" to Hardcore.Mode.entries.toSet(), "MINING" to Hardcore.Mode.entries.toSet()))
        assertEquals(emptyList(), config.read("SMELTING", child = true))
        config.percent = mapOf(Hardcore.Mode.DEATH_PENALTY to 0.0, Hardcore.Mode.VAMPIRISM to 5.0)
        assertEquals(listOf(Hardcore.Mode.VAMPIRISM), config.read("MINING").map { it.mode })
    }

    @Test
    fun `read anew each time - a change while the server runs shows on the next page`() {
        val config = Config()
        assertEquals(emptyList(), config.read("MINING"))
        config.on = mapOf("MINING" to setOf(Hardcore.Mode.DEATH_PENALTY))
        config.percent = mapOf(Hardcore.Mode.DEATH_PENALTY to 50.0, Hardcore.Mode.VAMPIRISM to 5.0)
        assertEquals(listOf(Hardcore(Hardcore.Mode.DEATH_PENALTY, 50.0, 0)), config.read("MINING"))
    }

    @Test
    fun `on the skill's page - one line each, after the other lines of the first block, with the share and threshold`() {
        val none = summary(Screens.skill(page(emptyList()), LocaleTest.englishWords, false, clicks))
        val modes = listOf(Hardcore(Hardcore.Mode.DEATH_PENALTY, 75.0, 0), Hardcore(Hardcore.Mode.VAMPIRISM, 5.0, 0))
        for (bedrock in listOf(false, true)) {
            val lines = summary(Screens.skill(page(modes), LocaleTest.englishWords, bedrock, clicks))
            assertEquals(none, lines.dropLast(2))
            assertEquals(modes.map { plain(Extras.hardcoreLine(it)) }, lines.takeLast(2).map { it.replace("%%", "%") })
        }
        // A share and a threshold as the plugin writes numbers elsewhere: no "75.0"
        val shares = listOf(75.0 to 0, 12.5 to 0, 75.0 to 250)
        for ((percent, threshold) in shares) {
            val death = plain(Extras.hardcoreLine(Hardcore(Hardcore.Mode.DEATH_PENALTY, percent, threshold)))
            assertTrue(Format.chance(percent) in death, death)
            assertTrue(!death.contains(".0"), death)
            if (threshold > 0) assertTrue(Format.number(threshold) in death, death)
        }
        // Vampirism counts from the first level above its threshold, as HardcoreManager does
        val vampirism = plain(Extras.hardcoreLine(Hardcore(Hardcore.Mode.VAMPIRISM, 5.0, 250)))
        assertTrue(Format.number(251) in vampirism && Format.chance(5.0) in vampirism, vampirism)
        // A threshold changes the line
        val plainLine = plain(Extras.hardcoreLine(Hardcore(Hardcore.Mode.DEATH_PENALTY, 75.0, 0)))
        assertTrue(plainLine != plain(Extras.hardcoreLine(Hardcore(Hardcore.Mode.DEATH_PENALTY, 75.0, 250))))
    }

    @Test
    fun `not on another player's page - the line speaks to the viewer`() {
        val modes = listOf(Hardcore(Hardcore.Mode.DEATH_PENALTY, 75.0, 0))
        val notch = Nav.Player("Notch", Nav.Overview)
        val theirs = summary(Screens.skill(page(modes).copy(player = "Notch"), LocaleTest.englishWords, false, clicks, of = notch))
        val without = summary(Screens.skill(page(emptyList()).copy(player = "Notch"), LocaleTest.englishWords, false, clicks, of = notch))
        assertEquals(without, theirs)
    }

    /** mcMMO's defaults (75 %, 5 %), without a threshold and with a three-digit one; vampirism's then reads four digits. */
    @Test
    fun `every line fits one body line, in every bundled language`() {
        val failures = mutableListOf<String>()
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            for (threshold in listOf(0, 100, 999)) {
                for (mode in listOf(Hardcore(Hardcore.Mode.DEATH_PENALTY, 75.0, threshold), Hardcore(Hardcore.Mode.VAMPIRISM, 5.0, threshold))) {
                    val line = plain(Extras.hardcoreLine(mode))
                    if (!Extras.fitsOneLine(line)) failures += "$name: \"$line\" ${LabelWidth.of(line)} px > ${Screens.BODY_WIDTH}"
                }
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
