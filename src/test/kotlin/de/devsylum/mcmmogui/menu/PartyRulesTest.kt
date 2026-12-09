package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** In German. */
class PartyRulesTest {

    @kotlin.test.BeforeTest
    fun german() {
        Texts.current = Texts.load(java.util.Locale.GERMANY)
    }

    @kotlin.test.AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    private companion object {
        const val HURT_41 = "Du wurdest verletzt, warte 0:41"
        const val NOT_LEADER = "Nur der Anführer kann das"
    }

    private val taken = setOf("bergwerk")
    private fun isTaken(name: String) = name.lowercase() in taken

    @Test
    fun `names - 1 to 16 letters (umlauts too), digits, _ and -, compared ignoring case`() {
        assertNull(PartyRules.nameError("Steinbruch", ::isTaken))
        assertNull(PartyRules.nameError("Größte_Höhle-2", ::isTaken))
        assertEquals("Gib einen Namen ein.", PartyRules.nameError("", ::isTaken))
        assertEquals("Höchstens 16 Zeichen.", PartyRules.nameError("Feuerkesselwachten", ::isTaken))
        assertEquals("Nur Buchstaben, Ziffern, _ und -.", PartyRules.nameError("Berg.werk", ::isTaken))
        assertEquals("Nur Buchstaben, Ziffern, _ und -.", PartyRules.nameError("Berg werk", ::isTaken))
        assertEquals("BERGWERK ist schon vergeben. Wähle einen anderen Namen.", PartyRules.nameError("BERGWERK", ::isTaken))
    }

    @Test
    fun `renaming - a case-only change is refused as mcMMO does, the own name isn't taken`() {
        assertEquals("So heißt die Party schon.", PartyRules.nameError("bergwerk", ::isTaken, current = "Bergwerk"))
        assertNull(PartyRules.nameError("Bergwerk2", ::isTaken, current = "Bergwerk"))
    }

    @Test
    fun `the default name - without Floodgate's prefix, cleaned, cut to 16`() {
        assertEquals("Funkenflug", PartyRules.defaultName("Funkenflug", "."))
        assertEquals("Funkenflug", PartyRules.defaultName(".Funkenflug", "."))
        assertEquals("BedrockSpieler12", PartyRules.defaultName("*Bedrock Spieler 123", "*"))
        assertEquals("Rotkehlchen_", PartyRules.defaultName("Rotkehlchen_", null))
        assertEquals("", PartyRules.defaultName(".", "."))
    }

    @Test
    fun `passwords - not empty, no spaces, not mcMMO's words for removing one`() {
        assertNull(PartyRules.passwordError("geheim42"))
        assertEquals("Gib ein Passwort ein.", PartyRules.passwordError(""))
        assertEquals("Keine Leerzeichen.", PartyRules.passwordError("ge heim"))
        assertEquals("„clear“ kann kein Passwort sein.", PartyRules.passwordError("clear"))
        assertEquals("„RESET“ kann kein Passwort sein.", PartyRules.passwordError("RESET"))
        // A Bedrock form has no length limit of its own
        assertNull(PartyRules.passwordError("a".repeat(32)))
        assertEquals("Höchstens 32 Zeichen.", PartyRules.passwordError("a".repeat(33)))
    }

    @Test
    fun `who can join is mcMMO's lock flag and password - unlocked ignores a stored password`() {
        assertEquals(Access.INVITE_ONLY, PartyRules.access(locked = true, password = null))
        assertEquals(Access.PASSWORD, PartyRules.access(locked = true, password = "x"))
        assertEquals(Access.ANYONE, PartyRules.access(locked = false, password = "x"))
        assertEquals(Access.ANYONE, PartyRules.access(locked = false, password = null))
    }

    @Test
    fun `inviting - hidden without permission, the leader-only reason before full`() {
        assertNull(PartyRules.invite(false, true, Access.ANYONE, "Bergwerk", 1, -1))
        assertEquals(Avail.Ready, PartyRules.invite(true, false, Access.ANYONE, "Bergwerk", 3, -1))
        assertEquals(
            Avail.Greyed("Bei „Nur Einladung“ kann nur der Anführer einladen"),
            PartyRules.invite(true, false, Access.INVITE_ONLY, "Bergwerk", 8, 8),
        )
        assertEquals(Avail.Greyed("Bergwerk ist voll (8 von 8)"), PartyRules.invite(true, true, Access.INVITE_ONLY, "Bergwerk", 8, 8))
        assertEquals(Avail.Ready, PartyRules.invite(true, true, Access.INVITE_ONLY, "Bergwerk", 7, 8))
    }

    @Test
    fun `inviting - a password party says password, as its settings do`() {
        assertEquals(
            Avail.Greyed("Bei „Passwort“ kann nur der Anführer einladen"),
            PartyRules.invite(true, false, Access.PASSWORD, "Bergwerk", 2, 8),
        )
        assertEquals(Avail.Ready, PartyRules.invite(true, true, Access.PASSWORD, "Bergwerk", 2, 8))
    }

    @Test
    fun `a clicked reason with a countdown is the same reason a second later`() {
        fun reason(f: PartyRules.TeleportFacts) = (PartyRules.teleport(f, lichtung) as Avail.Greyed).reason
        val clicked = reason(ready.copy(cooldown = 6))
        assertTrue(PartyRules.sameReason(reason(ready.copy(cooldown = 5)), clicked))
        assertTrue(PartyRules.sameReason(reason(ready.copy(hurt = 9)), reason(ready.copy(hurt = 70))))
        assertTrue(PartyRules.sameReason("Ab Party-Level 2", "Ab Party-Level 2"))
        // A different reason stays different
        assertFalse(PartyRules.sameReason(reason(ready.copy(hurt = 5)), clicked))
        assertFalse(PartyRules.sameReason("Ab Party-Level 2", "Ab Party-Level 5"))
    }

    private val ready = PartyRules.TeleportFacts(permitted = true, level = 4, unlockLevel = 2, allowedHere = true)
    private val lichtung = PartyRules.TargetFacts("Lichtung", online = true)

    @Test
    fun `teleport - every reason in the table's order, the first that applies wins`() {
        assertEquals(Avail.Ready, PartyRules.teleport(ready, lichtung))
        assertNull(PartyRules.teleport(ready.copy(permitted = false), lichtung))
        assertEquals(Avail.Greyed("Ab Party-Level 2"), PartyRules.teleport(ready.copy(level = 1, allowedHere = false, hurt = 30), lichtung))
        assertEquals(Avail.Greyed("Party-Teleport ist hier nicht erlaubt"), PartyRules.teleport(ready.copy(allowedHere = false), lichtung.copy(online = false)))
        assertEquals(Avail.Greyed("Sonst ist niemand aus der Party online."), PartyRules.teleport(ready, null, nobodyOnline = true))
        assertEquals(Avail.Greyed("Lichtung ist offline"), PartyRules.teleport(ready, lichtung.copy(online = false, accepts = false)))
        assertEquals(Avail.Greyed("Lichtung nimmt keine Teleports an"), PartyRules.teleport(ready, lichtung.copy(accepts = false, world = false)))
        assertEquals(Avail.Greyed("In diese Welt darfst du dich nicht teleportieren"), PartyRules.teleport(ready, lichtung.copy(world = false, waiting = true)))
        assertEquals(Avail.Greyed("Anfrage gesendet, warte auf Lichtung"), PartyRules.teleport(ready.copy(hurt = 41), lichtung.copy(waiting = true)))
        assertEquals(Avail.Greyed(HURT_41), PartyRules.teleport(ready.copy(hurt = 41, cooldown = 72), lichtung))
        assertEquals(Avail.Greyed("Warte 1:12"), PartyRules.teleport(ready.copy(cooldown = 72), lichtung))
        // The tile with several online: no target yet
        assertEquals(Avail.Ready, PartyRules.teleport(ready, null))
    }

    @Test
    fun `teleport - a member named like one of ptp's subcommands can't be asked, since ptp would run the subcommand`() {
        for (name in listOf("Accept", "toggle", "ACCEPTANY", "acceptall")) {
            assertEquals(Avail.Greyed("Zu einem Spieler namens $name kann mcMMO nicht teleportieren"), PartyRules.teleport(ready, lichtung.copy(name = name)))
        }
        assertEquals(Avail.Ready, PartyRules.teleport(ready, lichtung.copy(name = "Accepted")))
        // Offline says more than the name
        assertEquals(Avail.Greyed("toggle ist offline"), PartyRules.teleport(ready, lichtung.copy(name = "toggle", online = false)))
    }

    @Test
    fun `accepting a request and the switches - mcMMO's checks before them`() {
        assertNull(PartyRules.acceptTeleport(false, true, 0))
        assertEquals(Avail.Greyed(HURT_41), PartyRules.acceptTeleport(true, true, 41, world = false, from = "Lichtung"))
        // World_Based_Permissions: mcMMO removes the request, then tells only the requester
        assertEquals(Avail.Greyed("Lichtung darf sich nicht in diese Welt teleportieren"), PartyRules.acceptTeleport(true, true, 0, world = false, from = "Lichtung"))
        assertEquals(Avail.Ready, PartyRules.acceptTeleport(true, true, 0))
        assertEquals(Avail.Greyed("Party-Teleport ist hier nicht erlaubt"), PartyRules.teleportSwitch(true, false, 0, 2))
        assertEquals(Avail.Greyed("Ab Party-Level 2"), PartyRules.teleportSwitch(true, true, 0, 2))
        assertEquals(Avail.Ready, PartyRules.teleportSwitch(true, true, 2, 2))
    }

    @Test
    fun `teleports to me - Off, Ask me, On and round, each through mcMMO's own two toggles`() {
        // mcMMO's (enabled, confirm) as each state reads it; Off whatever the confirmation
        assertEquals(TeleportMode.OFF, TeleportMode.of(false, true))
        assertEquals(TeleportMode.OFF, TeleportMode.of(false, false))
        assertEquals(TeleportMode.ASK, TeleportMode.of(true, true))
        assertEquals(TeleportMode.ON, TeleportMode.of(true, false))
        // As many commands as the step takes, toggle first
        assertEquals(listOf("toggle"), PartyRules.teleportSteps(false, true, TeleportMode.ASK))
        assertEquals(listOf("toggle", "acceptany"), PartyRules.teleportSteps(false, false, TeleportMode.ASK))
        assertEquals(listOf("acceptany"), PartyRules.teleportSteps(true, true, TeleportMode.ON))
        // Off keeps the confirmation as it is: both settings stay remembered
        assertEquals(listOf("toggle"), PartyRules.teleportSteps(true, false, TeleportMode.OFF))
        assertEquals(emptyList(), PartyRules.teleportSteps(true, true, TeleportMode.ASK))
        // The round with both permissions
        assertEquals(TeleportMode.ASK, PartyRules.nextTeleportMode(false, false, true, true))
        assertEquals(TeleportMode.ON, PartyRules.nextTeleportMode(true, true, true, true))
        assertEquals(TeleportMode.OFF, PartyRules.nextTeleportMode(true, false, true, true))
    }

    @Test
    fun `teleports to me - with one of the two permissions, the states it can reach, greyed where none`() {
        // Only /ptp toggle: off and back to the confirmation the player has
        assertEquals(TeleportMode.ON, PartyRules.nextTeleportMode(false, false, true, false))
        assertEquals(TeleportMode.OFF, PartyRules.nextTeleportMode(true, true, true, false))
        // Only /ptp acceptany: Ask me and On while on, nothing while off
        assertEquals(TeleportMode.ON, PartyRules.nextTeleportMode(true, true, false, true))
        assertEquals(TeleportMode.ASK, PartyRules.nextTeleportMode(true, false, false, true))
        assertNull(PartyRules.nextTeleportMode(false, true, false, true))
        de.devsylum.mcmmogui.text.McmmoText.lookup = LocaleTest.germanMcmmo
        assertEquals(Avail.Greyed("Unzureichende Berechtigungen."), PartyRules.teleportMode(false, true, false, true, true, 2, 2))
        assertEquals(Avail.Ready, PartyRules.teleportMode(false, true, true, true, true, 2, 2))
        assertNull(PartyRules.teleportMode(false, false, true, true, true, 2, 2))
        // mcMMO's own checks first
        assertEquals(Avail.Greyed("Ab Party-Level 2"), PartyRules.teleportMode(true, true, true, true, true, 0, 2))
    }

    @Test
    fun `leader settings - for a member only the leader, even below the level`() {
        assertEquals(Avail.Greyed(NOT_LEADER), PartyRules.leaderSetting(true, false, 4, 10))
        assertEquals(Avail.Greyed("Ab Party-Level 10"), PartyRules.leaderSetting(true, true, 4, 10))
        assertEquals(Avail.Greyed(NOT_LEADER), PartyRules.alliance(true, false, false, 6, 5))
        assertNull(PartyRules.leaderSetting(false, true))
    }

    @Test
    fun `alliances - hidden where friendly fire is on, since they would change nothing`() {
        assertNull(PartyRules.alliance(true, friendlyFire = true, leads = true, level = 10, unlockLevel = 5))
        assertEquals(Avail.Ready, PartyRules.alliance(true, friendlyFire = false, leads = true, level = 5, unlockLevel = 5))
        // About the other party, whose level the entry doesn't show
        assertEquals(Avail.Greyed("Unter Party-Level 5"), PartyRules.allyCandidate("Steinbruch", 3, 5, hasAlly = true))
        assertEquals(Avail.Greyed("Steinbruch hat schon einen Verbündeten"), PartyRules.allyCandidate("Steinbruch", 6, 5, hasAlly = true))
        // Disbanded meanwhile: named still
        assertEquals(Avail.Greyed("Steinbruch gibt es nicht mehr."), PartyRules.acceptAlliance(true, true, "Steinbruch", false, false, false, "Bergwerk", 5, 5))
        assertEquals(
            Avail.Greyed("Steinbruch hat schon einen Verbündeten"),
            PartyRules.acceptAlliance(true, true, "Steinbruch", true, true, false, "Bergwerk", 5, 5),
        )
        assertEquals(Avail.Greyed("Ab Party-Level 5"), PartyRules.acceptAlliance(true, true, "Steinbruch", true, false, false, "Bergwerk", 4, 5))
        // The offer stays with a leader who handed leadership on; mcMMO's `party alliance` is the leader's
        assertEquals(Avail.Greyed(NOT_LEADER), PartyRules.acceptAlliance(true, false, "Steinbruch", true, false, false, "Bergwerk", 5, 5))
        assertNull(PartyRules.acceptAlliance(false, false, "Steinbruch", true, false, false, "Bergwerk", 5, 5))
    }

    @Test
    fun `XP sharing's bonus - mcMMO's defaults reach the cap with one member near`() {
        assertEquals(50 to false, PartyRules.shareBonus(1.1, 1.05, 1.5))
        // A config where more players raise it: the cap, as "up to"
        assertEquals(50 to true, PartyRules.shareBonus(1.1, 0.05, 1.5))
        assertEquals(0 to false, PartyRules.shareBonus(1.0, 0.0, 1.0))
    }

    @Test
    fun `times - a clock for timers, the largest unit for how long someone is away`() {
        assertEquals("0:41", PartyRules.clock(41))
        assertEquals("4:12", PartyRules.clock(252))
        assertEquals("1 Minute", PartyRules.duration(10_000))
        assertEquals("5 Stunden", PartyRules.duration(5 * 3_600_000L + 120_000))
        assertEquals("1 Tag", PartyRules.duration(30 * 3_600_000L))
        assertEquals("7 Tagen", PartyRules.duration(7 * 86_400_000L))
    }

    @Test
    fun `who can join - the node and mcMMO's line for each choice`() {
        assertEquals("lock" to "party lock", PartyRules.accessCommand(Access.INVITE_ONLY, hasPassword = false))
        // `party lock` would keep a stored password; clearing it locks as well
        assertEquals("password" to "party password clear", PartyRules.accessCommand(Access.INVITE_ONLY, hasPassword = true))
        assertEquals("unlock" to "party unlock", PartyRules.accessCommand(Access.ANYONE, hasPassword = true))
        assertEquals("password" to "party password geheim42", PartyRules.accessCommand(Access.PASSWORD, hasPassword = false, password = "geheim42"))
    }

    @Test
    fun `joining - through the leader where the joiner sees them, else the first member they see`() {
        assertEquals("Lichtung", PartyRules.joinThrough(listOf("Moosbeere", "Lichtung")) { it == "Lichtung" })
        assertEquals("Moosbeere", PartyRules.joinThrough(listOf("Moosbeere", "Glutnest")) { it == "Lichtung" })
        assertNull(PartyRules.joinThrough(emptyList<String>()) { true })
    }

    @Test
    fun `what waits - gone, the own party, new or shown`() {
        assertEquals(PartyRules.Waiting.NONE, PartyRules.waiting(present = false, exists = false, own = false, shown = false))
        assertEquals(PartyRules.Waiting.GONE, PartyRules.waiting(present = true, exists = false, own = true, shown = true))
        assertEquals(PartyRules.Waiting.OWN, PartyRules.waiting(present = true, exists = true, own = true, shown = false))
        assertEquals(PartyRules.Waiting.SHOWN, PartyRules.waiting(present = true, exists = true, own = false, shown = true))
        assertEquals(PartyRules.Waiting.NEW, PartyRules.waiting(present = true, exists = true, own = false, shown = false))
    }

    @Test
    fun `what party opens - the request, then a new invitation, then a new offer, then the party`() {
        val new = PartyRules.Waiting.NEW
        val shown = PartyRules.Waiting.SHOWN
        assertEquals(PendingKind.TELEPORT, PartyRules.route(pending = true, request = true, invitation = new, offer = new))
        assertEquals(PendingKind.INVITATION, PartyRules.route(pending = true, request = false, invitation = new, offer = new))
        assertEquals(PendingKind.ALLIANCE, PartyRules.route(pending = true, request = false, invitation = shown, offer = new))
        assertNull(PartyRules.route(pending = true, request = false, invitation = shown, offer = shown))
        // Gone and own are cleared, never opened
        assertNull(PartyRules.route(pending = true, request = false, invitation = PartyRules.Waiting.OWN, offer = PartyRules.Waiting.GONE))
        // Later and « Your party: straight to the party
        assertNull(PartyRules.route(pending = false, request = true, invitation = new, offer = new))
    }
}
