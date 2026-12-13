package de.devsylum.mcmmogui

import com.gmail.nossr50.datatypes.party.PartyFeature
import com.gmail.nossr50.datatypes.player.PlayerProfile
import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import de.devsylum.mcmmogui.menu.Ability
import de.devsylum.mcmmogui.menu.Access
import de.devsylum.mcmmogui.menu.AccessView
import de.devsylum.mcmmogui.menu.Action
import de.devsylum.mcmmogui.menu.AllianceView
import de.devsylum.mcmmogui.menu.Avail
import de.devsylum.mcmmogui.menu.Boards
import de.devsylum.mcmmogui.menu.Candidate
import de.devsylum.mcmmogui.menu.ClickGate
import de.devsylum.mcmmogui.menu.Clicks
import de.devsylum.mcmmogui.menu.Extras
import de.devsylum.mcmmogui.menu.InvitationView
import de.devsylum.mcmmogui.menu.InviteView
import de.devsylum.mcmmogui.menu.Leaving
import de.devsylum.mcmmogui.menu.McmmoExtras
import de.devsylum.mcmmogui.menu.McmmoSkills
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.MemberCard
import de.devsylum.mcmmogui.menu.Nav
import de.devsylum.mcmmogui.menu.NoParty
import de.devsylum.mcmmogui.menu.Notice
import de.devsylum.mcmmogui.menu.OfferView
import de.devsylum.mcmmogui.menu.PartyAction
import de.devsylum.mcmmogui.menu.PartyEntry
import de.devsylum.mcmmogui.menu.PartyHome
import de.devsylum.mcmmogui.menu.PartyInfo
import de.devsylum.mcmmogui.menu.PartyLink
import de.devsylum.mcmmogui.menu.PartyMember
import de.devsylum.mcmmogui.menu.PartyNav
import de.devsylum.mcmmogui.menu.PartyScreens
import de.devsylum.mcmmogui.menu.PartySource
import de.devsylum.mcmmogui.menu.PendingKind
import de.devsylum.mcmmogui.menu.RequestView
import de.devsylum.mcmmogui.menu.Screen
import de.devsylum.mcmmogui.menu.Screens
import de.devsylum.mcmmogui.menu.SettingsView
import de.devsylum.mcmmogui.menu.Switches
import de.devsylum.mcmmogui.menu.TeleportMode
import de.devsylum.mcmmogui.menu.TeleportTarget
import de.devsylum.mcmmogui.menu.Words
import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.text.McmmoText
import java.util.UUID
import java.util.logging.Logger

/**
 * Builds every screen for a made-up player, as Java and as Bedrock, into the platform's dialog, and says what fails.
 * Asks mcMMO's database on the main thread, a few reads. The party screens are built for a made-up party, with
 * mcMMO's feature names and unlock levels.
 */
class SelfCheck(
    private val source: McmmoSource,
    private val extras: McmmoExtras,
    private val platform: Platform,
    private val logger: Logger = Logger.getLogger("mcMMO-GUI"),
) {

    private var screens = 0
    private val failures = mutableListOf<String>()

    /** Returns the number of failures. */
    fun run(report: (String) -> Unit): Int {
        val gate = ClickGate<Nav>()
        val clicks = gate.show(UUID(0, 0)).let { shown -> Clicks { shown.add(it) } }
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
            screen("overview with the party and settings links") {
                Screens.overview(source.overview(subject, ranks).copy(settings = true), words, bedrock, clicks, party = PartyLink(PartyScreens.link(), PartyNav.Home(Nav.Overview)))
            }
            extras(words, bedrock, clicks)
        }
        step("mcMMO's texts") {
            val missing = McmmoText.entries.filter { it.missing() }
            check(missing.isEmpty()) { "not in this mcMMO's locale, shown as !Key!: " + missing.joinToString { it.key } }
        }
        val features = step("party features") { partyFeatures() }
        if (features != null) for (bedrock in listOf(false, true)) {
            for ((what, build) in partyScreens(features, words, bedrock, clicks)) screen("party: $what") { build().let { if (bedrock) Screens.forBedrock(it) else Screens.forJava(it) } }
        }
        return finish(report)
    }

    /** mcMMO's names for the party features and their unlock levels; chat from level 0, as the menu shows it. */
    private fun partyFeatures(): List<Triple<PartyFeature, String, Int>> {
        val party = PartySource(logger, source)
        return listOf(PartyFeature.CHAT, PartyFeature.TELEPORT, PartyFeature.ALLIANCE, PartyFeature.XP_SHARE).map { feature ->
            Triple(feature, party.featureName(feature), if (feature == PartyFeature.CHAT) 0 else party.unlock(feature))
        }
    }

    /** Every party screen, for a party of five with one member offline and one in the Nether, the viewer leading. */
    private fun partyScreens(features: List<Triple<PartyFeature, String, Int>>, words: Words, bedrock: Boolean, clicks: Clicks): List<Pair<String, () -> Screen>> {
        fun uuid(n: Int) = UUID(0, 100L + n)
        val members = listOf(
            PartyMember(uuid(0), NAME, leader = true, self = true, online = true),
            PartyMember(uuid(1), "Lichtung", leader = false, self = false, online = true, distance = 18, shares = true),
            PartyMember(uuid(2), "Moosbeere", leader = false, self = false, online = true, otherWorld = true, shares = false),
            PartyMember(uuid(3), "Quarzquelle", leader = false, self = false, online = false, offlineMillis = 2 * 86_400_000L),
            PartyMember(uuid(4), "Kristallkatzenfl", leader = false, self = false, online = true, distance = 300, shares = false),
        )
        val level = 4
        fun ladder(level: Int, shown: List<Triple<PartyFeature, String, Int>>) = shown.map { (_, name, at) ->
            val unlocked = level >= at
            Ability(name, "", if (unlocked) -1 else 0, if (unlocked) 0 else 1, at, null)
        }
        val ladder = ladder(level, features)
        val info = PartyInfo(PARTY, level, 1240, 4200, Access.INVITE_ONLY, members, maxSize = 8, ally = "Steinbruch", xpShare = true)
        val home = PartyNav.Home(pending = false)
        val settings = PartyNav.Settings(home)
        val entry = PartyEntry("Steinbruch", "Ahornblatt", 6, 4, 3, 8)
        val entries = listOf(entry, entry.copy(name = "Feuerkesselwacht", password = true), entry.copy(name = "Nordlicht", members = 8, avail = Avail.Greyed("…")))
        val notice = listOf(Notice(PartyScreens.t("created", PARTY), true))
        val greyed = Avail.Greyed(PartyScreens.t("leader-only"))
        val homeView = PartyHome(info, ladder, Avail.Ready, false, true, Avail.Ready, null, listOf(PendingKind.INVITATION to "Steinbruch"), notice, 7)
        return listOf(
            "party screen" to { PartyScreens.home(homeView, home, words, bedrock, clicks) },
            "party screen from the overview" to { PartyScreens.home(homeView.copy(invite = greyed, teleport = greyed), PartyNav.Home(Nav.Overview), words, bedrock, clicks) },
            "no party" to {
                val start = ladder(0, features.filter { it.first != PartyFeature.ALLIANCE })
                PartyScreens.noParty(NoParty(start, true, NAME.take(16), 0, listOf(PendingKind.INVITATION to PARTY)), home, words, bedrock, clicks)
            },
            "invitation" to {
                val view = InvitationView(entry, "Lichtung", PARTY, Leaving.Successor("Moosbeere", false), Avail.Ready, chooseLeader = true)
                PartyScreens.invitation(view, PartyNav.Pending(PendingKind.INVITATION), bedrock, clicks)
            },
            "alliance offer" to { PartyScreens.offer(OfferView(entry, PARTY, Avail.Ready), PartyNav.Pending(PendingKind.ALLIANCE), bedrock, clicks) },
            "teleport request" to { PartyScreens.request(RequestView("Lichtung", 252, Avail.Ready), PartyNav.Pending(PendingKind.TELEPORT), bedrock, clicks) },
            "name the party" to { PartyScreens.nameParty(PartyNav.NameParty(PartyScreens.t("name.taken", PARTY), "", home), clicks) },
            "open parties" to { PartyScreens.openParties(entries, PartyNav.OpenParties(1, home), bedrock, clicks) },
            "open parties, in a party" to { PartyScreens.openParties(entries, PartyNav.OpenParties(1, home), bedrock, clicks, PARTY) },
            "join with password" to { PartyScreens.joinPassword(PartyNav.JoinPassword("Feuerkesselwacht", null, "", home), clicks) },
            "invite players" to {
                val candidates = (1..14).map { Candidate("Spieler$it", UUID(0, 200L + it), if (it < 4) it * 12 else null, invited = it == 2) }
                PartyScreens.invite(InviteView(candidates, 1, null, notice), PartyNav.Invite(1, null, home), bedrock, clicks)
            },
            "find a player" to { PartyScreens.findPlayer(PartyNav.FindPlayer(null, "Lich", PartyNav.Invite(1, null, home)), clicks) },
            "teleport pick" to {
                val targets = members.filter { it.online && !it.self }.map { TeleportTarget(it.name, it.uuid, Avail.Ready) }
                PartyScreens.teleportPick(targets, emptyList(), PartyNav.TeleportPick(home), bedrock, clicks)
            },
            "member card" to { PartyScreens.memberCard(MemberCard(members[1], 2940, Avail.Ready, Avail.Ready, Avail.Ready, Avail.Ready), PartyNav.Member(members[1].uuid, home), bedrock, clicks) },
            "offline member card" to { PartyScreens.memberCard(MemberCard(members[3], null, greyed, Avail.Ready, greyed, greyed, 7), PartyNav.Member(members[3].uuid, home), bedrock, clicks) },
            "members" to { PartyScreens.members(info, PartyNav.Members(1, home), 7, bedrock, clicks) },
            "choose a new leader" to { PartyScreens.leaderPick(info, PartyNav.LeaderPick(home, home), bedrock, clicks) },
            "settings" to {
                val view = SettingsView(
                    info, true, Avail.Ready, Avail.Ready, Avail.Greyed(PartyScreens.t("unlocks-at", 10)), 50, false, 75, Avail.Ready,
                    TeleportMode.ASK, Avail.Ready, TeleportMode.ON, true, Avail.Ready,
                )
                PartyScreens.settings(view, settings, bedrock, clicks)
            },
            "who can join" to { PartyScreens.whoCanJoin(AccessView(info, Avail.Ready, Avail.Ready, Avail.Ready), PartyNav.WhoCanJoin(settings), bedrock, clicks) },
            "set a password" to { PartyScreens.setPassword(PartyNav.SetPassword(null, "", PartyNav.WhoCanJoin(settings)), clicks) },
            "rename" to { PartyScreens.rename(PartyNav.Rename(null, null, settings), PARTY, clicks) },
            // mcMMO has no length limit: a typed /party create can name a party longer than the field takes
            "rename, a name over 16 characters" to { PartyScreens.rename(PartyNav.Rename(null, null, settings), "Feuerkesselwachtturm", clicks) },
            "alliance" to { PartyScreens.alliance(AllianceView(info, entry, Avail.Ready, Avail.Ready), PartyNav.Alliance(settings), clicks) },
            "offer an alliance" to { PartyScreens.allyPick(entries, PartyNav.AllyPick(1, PartyNav.Alliance(settings)), bedrock, clicks) },
        ) + listOf(
            PartyAction.Leave, PartyAction.Disband, PartyAction.Remove(members[1].uuid, "Lichtung"), PartyAction.MakeLeader(members[1].uuid, "Lichtung"), PartyAction.EndAlliance,
        ).map { action ->
            "confirm ${action.javaClass.simpleName}" to { PartyScreens.confirm(PartyNav.Confirm(action, settings), info, Leaving.Successor("Lichtung", true), true, clicks) }
        } + ("leave, the successor offline" to { PartyScreens.confirm(PartyNav.Confirm(PartyAction.Leave, settings), info, Leaving.Successor("Quarzquelle", false), true, clicks) }) +
            ("confirm joining another party" to {
                PartyScreens.confirm(PartyNav.Confirm(PartyAction.Join("Steinbruch", confirmed = true), home), info, Leaving.Successor("Lichtung", true), true, clicks)
            }) +
            ("confirm accepting, the successor offline" to {
                val pending = PartyNav.Pending(PendingKind.INVITATION)
                PartyScreens.confirm(PartyNav.Confirm(PartyAction.Accept(confirmed = true), pending), info, Leaving.Successor("Quarzquelle", false), true, clicks, "Steinbruch")
            })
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
        private const val PARTY = "Bergwerk"
    }
}
