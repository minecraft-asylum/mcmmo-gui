package de.devsylum.mcmmogui

import com.gmail.nossr50.datatypes.player.PlayerProfile
import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import de.devsylum.mcmmogui.menu.Boards
import de.devsylum.mcmmogui.menu.ClickGate
import de.devsylum.mcmmogui.menu.McmmoSkills
import de.devsylum.mcmmogui.menu.Action
import de.devsylum.mcmmogui.menu.Clicks
import de.devsylum.mcmmogui.menu.Extras
import de.devsylum.mcmmogui.menu.McmmoExtras
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.Switches
import de.devsylum.mcmmogui.menu.Words
import de.devsylum.mcmmogui.menu.Nav
import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Screens
import de.devsylum.mcmmogui.platform.Platform
import java.util.UUID

/**
 * Builds every screen for a made-up player, as Java and as Bedrock, into the platform's dialog, and says what fails.
 * Asks mcMMO's database on the main thread, a few reads.
 */
class SelfCheck(private val source: McmmoSource, private val extras: McmmoExtras, private val platform: Platform) {

    private var screens = 0
    private val failures = mutableListOf<String>()

    /** Returns the number of failures. */
    fun run(report: (String) -> Unit): Int {
        val gate = ClickGate<Nav>()
        val clicks = gate.show(UUID(0, 0)).let { shown -> de.devsylum.mcmmogui.menu.Clicks { shown.add(it) } }
        val profile = PlayerProfile(NAME, UUID(0, 1), true, 100)
        val subject = McmmoSource.Subject(NAME, profile, null, null)
        step("mcMMO's members reached by name") { extras.missingMembers().let { check(it.isEmpty()) { "missing: $it" } } }
        val ranks = step("places") { source.readRanks(NAME) }
        val words = step("mcMMO's words") { source.words() } ?: return finish(report)
        val tabs = step("leaderboard tabs") { source.tabs() } ?: emptyList()
        for (bedrock in listOf(false, true)) {
            screen("overview") { Screens.overview(source.overview(subject, ranks), words, bedrock, clicks) }
            // The viewer's own boosts and the settings link, from the server's rates with an event and perks made up
            val boosts = step("boosts") { extras.checkBoosts() }
            if (boosts != null) {
                screen("overview with boosts") {
                    val overview = source.overview(subject, ranks)
                    val skills = overview.skills.map { it.copy(boost = if (it.child) null else boosts.of(it.name)) }
                    Screens.overview(overview.copy(skills = skills, boosts = boosts, settings = true), words, bedrock, clicks)
                }
            }
            screen("another player's overview") {
                val of = Nav.Player(NAME, Nav.Overview)
                Screens.overview(source.overview(subject, ranks, NAME), words, bedrock, clicks, of = of)
            }
            val shown = step("skills") { source.overview(subject, ranks).skills.map { it.id }.toSet() } ?: emptySet()
            for (skill in PrimarySkillType.entries) {
                if (skill.name !in shown) continue
                screen("${skill.name} page") { Screens.skill(source.page(subject, skill, ranks), words, bedrock, clicks) }
                if (boosts != null) screen("${skill.name} page with boosts") {
                    val page = source.page(subject, skill, ranks)
                    val entry = page.skill.copy(boost = if (page.skill.child) null else boosts.of(page.skill.name))
                    Screens.skill(page.copy(skill = entry, boosts = boosts), words, bedrock, clicks)
                }
                if (source.guideSections(skill).isNotEmpty()) {
                    screen("${skill.name} guide") { Screens.guide(source.guide(skill)!!, words, bedrock, clicks) }
                }
            }
            for (tab in tabs) {
                val skill = tab.skillId?.let(PrimarySkillType::valueOf)?.takeUnless(McmmoSkills::isChild)
                if (tab.skillId != null && skill == null) continue
                screen("${tab.skillId ?: "power level"} leaderboard") {
                    val page = source.readPage(skill, 1, Boards.SIZE)
                    val board = Boards.of(tab.skillId, tab.title, page.rows, NAME, 0, null, platform::cachedUuid, 1, page.hasNext)
                    Screens.board(board, tabs, Nav.Overview, bedrock, clicks)
                }
            }
            screen("places") { Screens.ranks(source.ranks(NAME, ranks ?: emptyMap()), clicks) }
            extras(words, bedrock, clicks)
        }
        return finish(report)
    }

    /**
     * The treasure views and Settings from mcMMO's config as it stands, for a made-up viewer at levels
     * that reach every treasure: each holds everything the server has on. The parts that read an online player's
     * permissions and switches are built from their models, with every switch and boost on.
     */
    private fun extras(words: Words, bedrock: Boolean, clicks: Clicks) {
        val back = Nav.Overview
        val pages = step("treasures") { extras.checkTreasures() } ?: emptyList()
        for (page in pages) {
            val of = Nav.Treasures(page.kind, back)
            screen("${page.kind.name} treasures") { Extras.treasures(page, words, bedrock, clicks, back) }
            screen("${page.kind.name} treasures without icons") { Extras.treasures(page, words, bedrock, clicks, back, icons = false) }
            for ((i, _) in Extras.rows(page)) {
                screen("${page.kind.name} treasures, row $i") { Extras.treasureRow(page, i, words, clicks, of)!! }
            }
        }
        val all = Switches(abilities = true, notifications = false, sound = true, xpBars = true, sneakOnly = true, reminder = true)
        screen("your settings") { Extras.preferences(all, bedrock, clicks, back, null, extras.blastMining()) }
        screen("your settings after a click") {
            Extras.preferences(all, bedrock, clicks, back, Extras.feedback(Action.Notifications, all), extras.blastMining())
        }
    }

    private fun finish(report: (String) -> Unit): Int {
        failures.forEach { report("failed: $it") }
        report("mcMMO GUI check: $screens screens built on ${platform.name}, ${failures.size} failed")
        return failures.size
    }

    private fun screen(what: String, build: () -> Screen) {
        step(what) { platform.dialog(build()) }?.let { screens++ }
    }

    private fun <T> step(what: String, run: () -> T): T? = try {
        run()
    } catch (e: Throwable) {
        failures += "$what: $e"
        null
    }

    companion object {
        const val ARGUMENT = "check"
        private const val NAME = "mcMMO-GUI-check"
    }
}
