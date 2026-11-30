package de.devsylum.mcmmogui

import com.gmail.nossr50.datatypes.player.PlayerProfile
import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import com.gmail.nossr50.util.skills.SkillTools
import de.devsylum.mcmmogui.menu.Boards
import de.devsylum.mcmmogui.menu.ClickGate
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.Nav
import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Screens
import de.devsylum.mcmmogui.platform.Platform
import java.util.UUID

/**
 * Builds every screen for a made-up player, as Java and as Bedrock, into the platform's dialog, and says what fails.
 * Asks mcMMO's database on the main thread, a few reads.
 */
class SelfCheck(private val source: McmmoSource, private val platform: Platform) {

    private var screens = 0
    private val failures = mutableListOf<String>()

    /** Returns the number of failures. */
    fun run(report: (String) -> Unit): Int {
        val gate = ClickGate<Nav>()
        val clicks = gate.show(UUID(0, 0)).let { shown -> de.devsylum.mcmmogui.menu.Clicks { shown.add(it) } }
        val profile = PlayerProfile(NAME, UUID(0, 1), true, 100)
        val subject = McmmoSource.Subject(NAME, profile, null, null)
        val ranks = step("places") { source.readRanks(NAME) }
        val words = step("mcMMO's words") { source.words() } ?: return finish(report)
        val tabs = step("leaderboard tabs") { source.tabs() } ?: emptyList()
        // A name that is no skill, as in `/skills <player>`: mcMMO 2.2's matchSkill would warn in the console for it
        step("skill matching") { source.match(NAME) }
        for (bedrock in listOf(false, true)) {
            screen("overview") { Screens.overview(source.overview(subject, ranks), words, bedrock, clicks) }
            screen("another player's overview") {
                val of = Nav.Player(NAME, Nav.Overview)
                Screens.overview(source.overview(subject, ranks, NAME), words, bedrock, clicks, of = of)
            }
            val shown = step("skills") { source.overview(subject, ranks).skills.map { it.id }.toSet() } ?: emptySet()
            for (skill in PrimarySkillType.entries) {
                if (skill.name !in shown) continue
                screen("${skill.name} page") { Screens.skill(source.page(subject, skill, ranks), words, bedrock, clicks) }
                if (source.guideSections(skill).isNotEmpty()) {
                    screen("${skill.name} guide") { Screens.guide(source.guide(skill)!!, words, bedrock, clicks) }
                }
            }
            for (tab in tabs) {
                val skill = tab.skillId?.let(PrimarySkillType::valueOf)?.takeUnless(SkillTools::isChildSkill)
                if (tab.skillId != null && skill == null) continue
                screen("${tab.skillId ?: "power level"} leaderboard") {
                    val page = source.readPage(skill, 1, Boards.SIZE)
                    val board = Boards.of(tab.skillId, tab.title, page.rows, NAME, 0, null, platform::cachedUuid, 1, page.hasNext)
                    Screens.board(board, tabs, Nav.Overview, bedrock, clicks)
                }
            }
            screen("places") { Screens.ranks(source.ranks(NAME, ranks ?: emptyMap()), clicks) }
        }
        return finish(report)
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
