package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.platform.Bungee
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.McmmoText
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** In German, whose words are longest, with mcMMO 2.3.002's German locale for the frame's words and mcMMO's texts. */
class PartyScreensTest {

    @kotlin.test.BeforeTest
    fun german() {
        Texts.current = Texts.load(java.util.Locale.GERMANY)
        McmmoText.lookup = LocaleTest.germanMcmmo
    }

    @kotlin.test.AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    private companion object {
        const val NOT_LEADER = "Nur der Anführer kann das"
    }

    private var n = 0
    private val clicks = Clicks { Key.key("mcmmo-gui", "menu.1/${n++}") }
    private val words = LocaleTest.germanWords

    private fun plain(c: Component): String = buildString {
        fun walk(x: Component) {
            if (x is TextComponent) append(x.content())
            if (x is TranslatableComponent) append("{${x.key()}}")
            x.children().forEach(::walk)
        }
        walk(c)
    }

    private fun colours(c: Component): List<TextColor> = buildList {
        fun walk(x: Component) {
            x.color()?.let(::add)
            x.children().forEach(::walk)
        }
        walk(c)
    }

    private fun hasObject(c: Component): Boolean = c is ObjectComponent || c.children().any(::hasObject)

    private fun hovers(c: Component): List<Component> = buildList {
        fun walk(x: Component) {
            (x.hoverEvent()?.value() as? Component)?.let(::add)
            x.children().forEach(::walk)
        }
        walk(c)
    }

    private fun labels(s: Screen) = s.buttons.map { plain(it.label).trim() }

    private fun body(s: Screen) = s.body.joinToString("\n") { plain(it.text) }

    private fun uuid(name: String) = UUID.nameUUIDFromBytes(name.toByteArray())

    private fun member(name: String, leader: Boolean = false, self: Boolean = false, online: Boolean = true, distance: Int? = 18, offline: Long? = null) =
        PartyMember(uuid(name), name, leader, self, online, if (online) distance else null, false, offline)

    private val members = listOf(
        member("Funkenflug", leader = true, self = true, distance = null),
        member("Lichtung"),
        member("Quarzquelle", online = false, offline = 2 * 86_400_000L),
        member("Moosbeere", distance = null).copy(otherWorld = true),
        member("Glutnest", online = false, offline = 5 * 3_600_000L),
    )

    private val bergwerk = PartyInfo("Bergwerk", 4, 1240, 4200, Access.INVITE_ONLY, members, maxSize = -1)

    private fun features(level: Int) = listOf("Party Chat" to 0, "Party Teleport" to 2, "Alliances" to 5, "XP Sharing" to 10).map { (name, at) ->
        val unlocked = level >= at
        Ability(name, "Beschreibung", if (unlocked) -1 else 0, if (unlocked) 0 else 1, at, null)
    }

    private fun home(party: PartyInfo = bergwerk, invite: Avail? = Avail.Ready, chat: Boolean? = false, teleport: Avail? = Avail.Ready, direct: String? = null, notices: List<Notice> = emptyList()) =
        PartyHome(party, features(party.level), invite, party.members.size == 1, chat, teleport, direct, notices = notices, autoKickDays = 7)

    private val byCommand = PartyNav.Home()
    /** Where the party screen's own buttons lead back to: itself, without what is waiting first. */
    private val here = byCommand.copy(pending = false)
    private val fromSkills = PartyNav.Home(Nav.Overview)

    @Test
    fun `the party screen - four functions in order, then the leader, the members online, those offline`() {
        val screen = PartyScreens.home(home(), byCommand, words, bedrock = false, clicks)
        assertEquals(4, screen.columns)
        assertEquals(
            listOf("+ Einladen »", "Party-Chat: Aus", "Teleport »", "Einstellungen »", "Funkenflug", "Lichtung", "Moosbeere", "Glutnest", "Quarzquelle"),
            labels(screen),
        )
        assertTrue(screen.buttons.all { it.width == 100 })
        assertEquals("Bergwerk", plain(screen.title).trim())
        assertEquals("Fertig", plain(screen.exit!!.label))
        val text = body(screen)
        assertTrue(text.contains("Level 4 · 1.240 / 4.200 XP"), text)
        assertTrue(text.contains("29 %"), text)
        // The access says what it means without "Beitritt:" before it
        assertTrue(text.contains("Nur mit Einladung · Anführer: Funkenflug · 3 von 5 online"), text)
        // Offline members grey
        assertTrue(Screens.UNAVAILABLE in colours(screen.buttons[7].label))
        assertFalse(Screens.UNAVAILABLE in colours(screen.buttons[5].label))
    }

    @Test
    fun `the party screen - opened from the overview it ends with « Back, by command with Done`() {
        val screen = PartyScreens.home(home(), fromSkills, words, bedrock = false, clicks)
        assertNull(screen.exit)
        assertEquals("« Zurück", plain(screen.buttons.last().label))
        assertEquals(Nav.Overview, screen.buttons.last().nav)
    }

    @Test
    fun `the ladder - unlocked ticked, the next in gold, every other one named with its level`() {
        val text = body(PartyScreens.home(home(), byCommand, words, bedrock = false, clicks))
        assertTrue(text.contains("✔ Party Chat\n✔ Party Teleport\nAlliances · Level-Voraussetzung: 5\nXP Sharing · Level-Voraussetzung: 10"), text)
        val screen = PartyScreens.home(home(), byCommand, words, bedrock = false, clicks)
        val gold = screen.body.flatMap { colours(it.text) }.count { it == NamedTextColor.GOLD }
        assertEquals(2, gold, "the next unlock, its name and its level")
        assertTrue(screen.buttons.none { NamedTextColor.GOLD in colours(it.label) })
    }

    @Test
    fun `alone in the party, + Invite is the gold highlight`() {
        val alone = bergwerk.copy(members = members.take(1))
        val screen = PartyScreens.home(home(alone), byCommand, words, bedrock = false, clicks)
        assertTrue(NamedTextColor.GOLD in colours(screen.buttons[0].label))
    }

    @Test
    fun `a greyed button - grey, its reason in the tooltip, a click shows it again on top`() {
        val reason = "Nur der Anführer kann einladen, solange nur auf Einladung beigetreten wird"
        val screen = PartyScreens.home(home(invite = Avail.Greyed(reason)), byCommand, words, bedrock = false, clicks)
        val invite = screen.buttons[0]
        assertEquals(Nav.Again(reason), invite.nav)
        assertEquals(listOf(Screens.UNAVAILABLE), colours(invite.label))
        assertTrue(plain(invite.tooltip!!).contains(reason))
        val bedrock = Screens.forBedrock(PartyScreens.home(home(invite = Avail.Greyed(reason)), byCommand, words, bedrock = true, clicks))
        assertEquals("+ Einladen »\n$reason", plain(bedrock.buttons[0].label))
    }

    @Test
    fun `hidden is left out - no chat, no teleport where the server or the permissions have none`() {
        val screen = PartyScreens.home(home(invite = null, chat = null, teleport = null), byCommand, words, bedrock = false, clicks)
        assertEquals("Einstellungen »", labels(screen).first())
    }

    @Test
    fun `teleport - straight to the one other member online, a pick list with more`() {
        val direct = PartyScreens.home(home(direct = "Lichtung"), byCommand, words, bedrock = false, clicks)
        assertEquals("Teleport", labels(direct)[2])
        assertEquals(PartyNav.Act(PartyAction.Teleport("Lichtung"), here), direct.buttons[2].nav)
        // The label names nobody; the tooltip says whom it goes to
        assertEquals("Teleport zu Lichtung", plain(direct.buttons[2].tooltip!!))
        assertNull(PartyScreens.home(home(), byCommand, words, bedrock = false, clicks).buttons[2].tooltip)
        val pick = PartyScreens.home(home(), byCommand, words, bedrock = false, clicks)
        assertEquals(PartyNav.TeleportPick(here), pick.buttons[2].nav)
    }

    @Test
    fun `party chat on - the button says so, and only the button`() {
        val screen = PartyScreens.home(home(chat = true), byCommand, words, bedrock = false, clicks)
        assertEquals("Party-Chat: An", labels(screen)[1])
        assertEquals(body(PartyScreens.home(home(chat = false), byCommand, words, bedrock = false, clicks)), body(screen))
    }

    @Test
    fun `more than eight members - seven and the way to all of them`() {
        val many = bergwerk.copy(members = members + (1..7).map { member("Spieler$it", online = it % 2 == 0) })
        val screen = PartyScreens.home(home(many), byCommand, words, bedrock = false, clicks)
        assertEquals(4 + 7 + 1, screen.buttons.size)
        assertEquals("Alle 12 Mitglieder »", labels(screen).last())
        val list = PartyScreens.members(many, PartyNav.Members(1, byCommand), 7, bedrock = false, clicks)
        assertEquals(12 + 1, list.buttons.size)
        // Online first, then by name
        assertEquals(listOf("Funkenflug", "Lichtung", "Moosbeere", "Spieler2", "Spieler4", "Spieler6"), labels(list).take(6))
    }

    @Test
    fun `members - the tooltip says where they are and how long someone has been away`() {
        val screen = PartyScreens.home(home(), byCommand, words, bedrock = false, clicks)
        fun tip(i: Int) = plain(screen.buttons[i].tooltip!!)
        assertTrue(tip(4).contains("Anführer · Du"), tip(4))
        assertTrue(tip(5).contains("Online · 18 Blöcke entfernt"), tip(5))
        assertTrue(tip(6).contains("Online · in einer anderen Welt"), tip(6))
        assertTrue(tip(8).contains("Seit 2 Tagen offline"), tip(8))
        assertTrue(tip(8).contains("Verlässt die Party nach etwa 7 Tagen offline"), tip(8))
        assertTrue(tip(7).contains("Seit 5 Stunden offline"), tip(7))
    }

    @Test
    fun `members on Bedrock - no heads, leader and offline in the label`() {
        val screen = PartyScreens.home(home(), byCommand, words, bedrock = true, clicks)
        assertEquals("Funkenflug (Anführer)", labels(screen)[4])
        assertEquals("Quarzquelle (Offline)", labels(screen)[8])
        assertTrue(screen.buttons.none { hasObject(it.label) })
        assertFalse(hasObject(screen.title))
    }

    @Test
    fun `heads before names on Java, dropped where a 16-letter name fills the button`() {
        val long = bergwerk.copy(members = members + member("Wasserwerferwoge"))
        val screen = PartyScreens.home(home(long), byCommand, words, bedrock = false, clicks)
        assertTrue(hasObject(screen.buttons[5].label))
        val long16 = screen.buttons.first { plain(it.label).trim() == "Wasserwerferwoge" }
        assertFalse(hasObject(long16.label))
        for (button in screen.buttons) {
            val width = LabelWidth.of(plain(button.label).trim()) + (if (hasObject(button.label)) LabelWidth.ICON else 0)
            assertTrue(LabelWidth.fits(width, button.width), "${plain(button.label)}: $width px")
        }
    }

    @Test
    fun `a level-up - the green line on top`() {
        val line = PartyScreens.t("leveled", "Bergwerk", "2", "Party Teleport")
        val screen = PartyScreens.home(home(notices = listOf(Notice(line, true))), byCommand, words, bedrock = false, clicks)
        assertTrue(body(screen).startsWith("✔ Bergwerk hat Level 2 erreicht: Party Teleport freigeschaltet."), body(screen))
        assertTrue(NamedTextColor.GREEN in colours(screen.body.first().text))
    }

    // ---- no party

    private val noParty = NoParty(features(0).filter { it.name != "Alliances" }, create = true, defaultName = "Funkenflug", open = 2)

    @Test
    fun `no party - no unlock list, Create and the open parties`() {
        val screen = PartyScreens.noParty(noParty, byCommand, words, bedrock = false, clicks)
        assertEquals("Party", plain(screen.title))
        // Without a party, ✔ and levels would read as the player's own
        assertFalse(body(screen).contains("Level"), body(screen))
        assertFalse(body(screen).contains("✔"), body(screen))
        assertEquals(listOf("Party gründen »", "Offene Partys (2) »"), labels(screen).map { it.trim() })
        // As mcMMO's /party create: the player names the party first, no default name
        assertEquals(PartyNav.NameParty(null, "", here), screen.buttons[0].nav)
        assertEquals("Fertig", plain(screen.exit!!.label))
        assertNull(screen.buttons[0].tooltip)
    }

    @Test
    fun `no party - no open party greys the button with its reason, no permission hides it`() {
        val none = PartyScreens.noParty(noParty.copy(open = 0), byCommand, words, bedrock = false, clicks)
        assertEquals("Offene Partys", labels(none)[1])
        assertEquals(Nav.Again("Gerade gibt es keine offene Party"), none.buttons[1].nav)
        assertEquals(1, PartyScreens.noParty(noParty.copy(open = null), byCommand, words, bedrock = false, clicks).buttons.size)
    }

    @Test
    fun `an invitation already shown - a gold line on Java, the first button on Bedrock`() {
        val view = noParty.copy(pending = listOf(PendingKind.INVITATION to "Bergwerk"))
        val java = PartyScreens.noParty(view, byCommand, words, bedrock = false, clicks)
        assertTrue(body(java).contains("Einladung in Bergwerk »"))
        assertEquals(2, java.buttons.size)
        val bedrock = PartyScreens.noParty(view, byCommand, words, bedrock = true, clicks)
        assertEquals("Einladung in Bergwerk »", labels(bedrock).first())
        assertEquals(PartyNav.Pending(PendingKind.INVITATION, null), bedrock.buttons.first().nav)
    }

    @Test
    fun `an invitation waiting - in spotlight, gold unless set`() {
        val view = noParty.copy(pending = listOf(PendingKind.INVITATION to "Bergwerk"))
        val teal = Palette(highlight = TextColor.color(0x54D6C8))
        fun shown(p: Palette) = Palette.using(p) { PartyScreens.noParty(view, byCommand, words, bedrock = false, clicks).body.flatMap { colours(it.text) } }
        assertTrue(NamedTextColor.GOLD in shown(teal) && teal.highlight !in shown(teal), shown(teal).toString())
        val purple = teal.copy(spotlight = NamedTextColor.LIGHT_PURPLE)
        assertTrue(purple.spotlight in shown(purple) && NamedTextColor.GOLD !in shown(purple), shown(purple).toString())
        // Bedrock keeps the defaults, whatever config.yml sets
        val magenta = TextColor.color(0xFF00FF)
        val bedrock = SkillMenu.styled(bedrock = true, teal.copy(spotlight = magenta)) { PartyScreens.noParty(view, byCommand, words, bedrock = true, clicks) }
        val first = bedrock.buttons.first().label
        assertTrue(magenta !in colours(first) && colours(first).isNotEmpty(), colours(first).toString())
    }

    // ---- pending

    private val entry = PartyEntry("Bergwerk", "Funkenflug", 4, 5, 3, -1)

    private fun invitation(current: String? = "Steinbruch", leaving: Leaving? = Leaving.Successor("Moosbeere", online = false), choose: Boolean = true, join: Avail? = Avail.Ready) =
        InvitationView(entry, "Lichtung", current, leaving, join, choose)

    private val invitationNav = PartyNav.Pending(PendingKind.INVITATION)

    @Test
    fun `an invitation in a party - no exit action, Join in red and asked first, the consequence for the own party`() {
        val screen = PartyScreens.invitation(invitation(), invitationNav, bedrock = false, clicks)
        assertNull(screen.exit, "Escape and X decide nothing")
        assertEquals(listOf("Bergwerk beitreten", "Ablehnen", "Neuen Anführer wählen »", "Deine Party »"), labels(screen))
        // Accepting leaves the own party: red, as every button that leads to a confirmation
        assertEquals(listOf(NamedTextColor.RED), colours(screen.buttons[0].label))
        val text = body(screen)
        assertTrue(text.contains("Einladung in Bergwerk"), text)
        assertTrue(text.contains("Anführer: Funkenflug · Level 4 · 3 von 5 online"), text)
        assertTrue(text.contains("Lichtung hat dich eingeladen."), text)
        assertTrue(text.contains("Du verlässt Steinbruch. Moosbeere (Offline) wird Anführer."), text)
        assertEquals(PartyNav.Confirm(PartyAction.Accept(confirmed = true), invitationNav), screen.buttons[0].nav)
        assertEquals(PartyNav.Act(PartyAction.Later, PartyNav.Home(null, pending = false)), screen.buttons[3].nav)
    }

    @Test
    fun `an invitation in no party - Join in gold without a confirmation, Later, no consequence, no new leader to choose`() {
        val screen = PartyScreens.invitation(invitation(current = null, leaving = null, choose = false), invitationNav, bedrock = false, clicks)
        assertEquals(listOf("Bergwerk beitreten", "Ablehnen", "Später"), labels(screen))
        assertEquals(listOf(NamedTextColor.GOLD), colours(screen.buttons[0].label))
        assertEquals(PartyNav.Act(PartyAction.Accept(), PartyNav.Home(null, pending = false)), screen.buttons[0].nav)
    }

    @Test
    fun `an invitation to a full party - Join greyed with the count`() {
        val screen = PartyScreens.invitation(invitation(join = Avail.Greyed(PartyRules.full("Bergwerk", 8, 8))), invitationNav, bedrock = false, clicks)
        assertEquals(Nav.Again("Bergwerk ist voll (8 von 8)"), screen.buttons[0].nav)
        assertFalse(NamedTextColor.GOLD in colours(screen.buttons[0].label))
        assertFalse(NamedTextColor.RED in colours(screen.buttons[0].label))
    }

    @Test
    fun `a long party name - Join alone rather than a label that scrolls`() {
        val long = invitation().copy(party = entry.copy(name = "Feuerkesselwacht"))
        val label = labels(PartyScreens.invitation(long, invitationNav, bedrock = false, clicks))[0]
        assertTrue(LabelWidth.fits(LabelWidth.of(label), 150), label)
    }

    @Test
    fun `the last member leaving - the party is deleted with its level`() {
        val screen = PartyScreens.invitation(invitation(leaving = Leaving.Deleted("Steinbruch", 4), choose = false), invitationNav, bedrock = false, clicks)
        assertTrue(body(screen).contains("Steinbruch wird samt Level 4 gelöscht."))
    }

    // ---- joined as the language writes it

    @Test
    fun `a list - the locale's separators, Chinese and Japanese with 、`() {
        val items = listOf("A", "B", "C")
        assertEquals("A, B und C", PartyScreens.joinAnd(items))
        assertEquals("A und B", PartyScreens.joinAnd(items.take(2)))
        assertEquals("A", PartyScreens.joinAnd(items.take(1)))
        Texts.current = Texts.load(java.util.Locale.SIMPLIFIED_CHINESE)
        assertEquals("A、B和C", PartyScreens.joinAnd(items))
        Texts.current = Texts.load(java.util.Locale.JAPAN)
        assertEquals("A、B、C", PartyScreens.joinAnd(items))
    }

    @Test
    fun `two sentences in one line - no space between them in Chinese and Japanese`() {
        assertTrue(body(PartyScreens.invitation(invitation(), invitationNav, bedrock = false, clicks)).contains("Du verlässt Steinbruch. Moosbeere"))
        Texts.current = Texts.load(java.util.Locale.SIMPLIFIED_CHINESE)
        val chinese = body(PartyScreens.invitation(invitation(), invitationNav, bedrock = false, clicks))
        assertTrue(chinese.contains("你将离开 Steinbruch。Moosbeere"), chinese)
    }

    @Test
    fun `a label and its text - the full-width colon in Chinese`() {
        val view = AccessView(bergwerk, Avail.Ready, Avail.Ready, Avail.Ready)
        val self = PartyNav.WhoCanJoin(PartyNav.Settings(byCommand))
        Texts.current = Texts.load(java.util.Locale.SIMPLIFIED_CHINESE)
        val body = body(PartyScreens.whoCanJoin(view, self, bedrock = false, clicks))
        assertTrue(body.startsWith(PartyScreens.t("access.anyone") + "：") && ": " !in body, body)
    }

    @Test
    fun `mcMMO's names inside our sentences - without the full stop Spanish ends them with`() {
        assertEquals("Alianzas", McmmoText.inSentence("Alianzas."))
        assertEquals("Compartir XP", McmmoText.inSentence("Compartir XP. "))
        assertEquals("Gruppenchat", McmmoText.inSentence("Gruppenchat"))
        Texts.current = Texts.load(java.util.Locale.of("es"))
        val spanish = listOf("Chat de fiesta.", "Alianzas.").map { Ability(it, "", -1, 0, 0, null) }
        val body = body(PartyScreens.noParty(noParty.copy(features = spanish), byCommand, words, bedrock = false, clicks))
        assertTrue(body.contains("Los grupos ofrecen: Chat de fiesta y Alianzas.") && ".." !in body, body)
    }

    @Test
    fun `a teleport request and an alliance offer - no exit action, Accept in gold, three buttons`() {
        val request = PartyScreens.request(RequestView("Lichtung", 252, Avail.Ready), PartyNav.Pending(PendingKind.TELEPORT), bedrock = false, clicks)
        assertNull(request.exit)
        assertEquals(listOf("Annehmen", "Ablehnen", "Deine Party »"), labels(request))
        assertTrue(body(request).contains("Lichtung möchte sich zu dir teleportieren.\nDie Anfrage läuft in 4:12 ab."))
        val hurt = PartyScreens.request(RequestView("Lichtung", 252, Avail.Greyed("Warte 41s")), PartyNav.Pending(PendingKind.TELEPORT), bedrock = false, clicks)
        assertEquals(Nav.Again("Warte 41s"), hurt.buttons[0].nav)

        val offer = PartyScreens.offer(OfferView(entry.copy(name = "Steinbruch"), "Bergwerk", Avail.Ready), PartyNav.Pending(PendingKind.ALLIANCE), bedrock = false, clicks)
        assertNull(offer.exit)
        assertEquals(listOf("Annehmen", "Ablehnen", "Deine Party »"), labels(offer))
        assertTrue(body(offer).contains("Bündnisangebot von Steinbruch\nAnführer: Funkenflug · Level 4"), body(offer))
    }

    @Test
    fun `invitation, offer and request say the same on Bedrock - nothing is explained only in a tooltip`() {
        val pending = listOf(
            { b: Boolean -> PartyScreens.request(RequestView("Lichtung", 252, Avail.Ready), PartyNav.Pending(PendingKind.TELEPORT), b, clicks) },
            { b: Boolean -> PartyScreens.invitation(invitation(), invitationNav, b, clicks) },
            { b: Boolean -> PartyScreens.offer(OfferView(entry, "Steinbruch", Avail.Ready), PartyNav.Pending(PendingKind.ALLIANCE), b, clicks) },
        )
        for (screen in pending) assertEquals(body(screen(false)), body(screen(true)))
    }

    // ---- text fields

    @Test
    fun `text-field screens - one field, exactly one action and « Back, the typed value back after an error`() {
        val home = PartyNav.Home(pending = false)
        val name = PartyNav.NameParty("Party Funkenflug ist bereits vorhanden!", "", home)
        val screens = listOf(
            PartyScreens.nameParty(name, clicks),
            PartyScreens.joinPassword(PartyNav.JoinPassword("Nordwacht", "Dieses Passwort ist nicht korrekt.", "geheim", home), clicks),
            PartyScreens.findPlayer(PartyNav.FindPlayer(null, "Lich", home), clicks),
            PartyScreens.setPassword(PartyNav.SetPassword(null, "", home), clicks),
            PartyScreens.rename(PartyNav.Rename(null, null, home), "Bergwerk", clicks),
        )
        for (screen in screens) {
            assertEquals(1, screen.inputs.size, plain(screen.title))
            assertEquals(PartyScreens.INPUT, screen.inputs.single().key)
            assertEquals(2, screen.buttons.size)
            assertIs<PartyNav.Submit>(screen.buttons[0].nav)
            assertEquals("« Zurück", plain(screen.buttons[1].label))
            assertNull(screen.exit)
        }
        assertEquals("Party Funkenflug ist bereits vorhanden!\n1–16 Buchstaben, Ziffern, _ und -", body(screens[0]))
        // The title is the action
        assertEquals(listOf("Party benennen", "Nordwacht beitreten", "Spieler suchen", "Passwort festlegen", "Party umbenennen"), screens.map { plain(it.title) })
        assertEquals(listOf("Party gründen", "Beitreten", "Suchen", "Passwort festlegen", "Party umbenennen"), screens.map { plain(it.buttons[0].label) })
        assertEquals("Wer das Passwort dieser Party kennt, kann beitreten.", body(screens[1]).substringAfter("\n"))
        assertTrue(NamedTextColor.RED in colours(screens[0].body.single().text))
        assertEquals(16, screens[0].inputs.single().maxLength)
        assertEquals("geheim", screens[1].inputs.single().initial)
        assertEquals("Lich", screens[2].inputs.single().initial)
        assertEquals("Bergwerk", screens[4].inputs.single().initial)
        assertEquals(PartyNav.Submit(name), screens[0].buttons[0].nav)
    }

    // ---- lists

    @Test
    fun `open parties - the state word stays, the count goes first, a long name is shortened`() {
        assertEquals("Steinbruch · 4/8", PartyScreens.entryLabel("Steinbruch", null, "4/8"))
        assertEquals("Nordwacht · Passwort · 2/7", PartyScreens.entryLabel("Nordwacht", "Passwort", "2/7"))
        assertEquals("Nordwacht · Passwort", PartyScreens.entryLabel("Nordwacht", "Passwort", "2 online"))
        assertEquals("Feuerkesselwacht · Passwort", PartyScreens.entryLabel("Feuerkesselwacht", "Passwort", "5/8"))
        val cut = PartyScreens.entryLabel("Feuerkesselwacht", "Passwort", "5/8", width = 110)
        assertTrue(cut.endsWith("… · Passwort"), cut)
        assertTrue(LabelWidth.fits(LabelWidth.of(cut), 110), cut)
    }

    @Test
    fun `open parties - full ones greyed with the count, password ones ask for it, no limit counts who is online`() {
        val entries = listOf(
            PartyEntry("Steinbruch", "Ahornblatt", 6, 4, 3, -1),
            PartyEntry("Nordwacht", "Sternfall", 9, 7, 2, -1, password = true),
            PartyEntry("Nordlicht", "Notch", 3, 8, 1, 8, avail = Avail.Greyed("Nordlicht ist voll (8 von 8)")),
        )
        val self = PartyNav.OpenParties(1, PartyNav.Home(pending = false))
        val screen = PartyScreens.openParties(entries, self, bedrock = false, clicks)
        assertEquals(listOf("Steinbruch · 3 online", "Nordwacht · Passwort", "Nordlicht · voll · 8/8", "« Zurück"), labels(screen))
        assertEquals(PartyNav.Act(PartyAction.Join("Steinbruch"), PartyNav.Home(pending = false)), screen.buttons[0].nav)
        assertEquals(PartyNav.JoinPassword("Nordwacht", null, "", self), screen.buttons[1].nav)
        assertEquals(Nav.Again("Nordlicht ist voll (8 von 8)"), screen.buttons[2].nav)
        val bedrock = PartyScreens.openParties(entries, self, bedrock = true, clicks)
        assertEquals("Steinbruch · 3 online\n3 von 4 online · Level 6", labels(bedrock)[0])
        assertTrue(screen.buttons.none { NamedTextColor.RED in colours(it.label) }, "in no party nothing is left: no confirmation")
    }

    @Test
    fun `open parties while in one - joining leaves it, so red and asked first, after the password where there is one`() {
        val entries = listOf(PartyEntry("Steinbruch", "Ahornblatt", 6, 4, 3, -1), PartyEntry("Nordwacht", "Sternfall", 9, 7, 2, -1, password = true))
        val self = PartyNav.OpenParties(1, PartyNav.Home(pending = false))
        val screen = PartyScreens.openParties(entries, self, bedrock = false, clicks, current = "Bergwerk")
        assertEquals(PartyNav.Confirm(PartyAction.Join("Steinbruch", confirmed = true), self), screen.buttons[0].nav)
        assertEquals(PartyNav.JoinPassword("Nordwacht", null, "", self), screen.buttons[1].nav)
        assertTrue(screen.buttons.dropLast(1).all { colours(it.label) == listOf(NamedTextColor.RED) })
    }

    @Test
    fun `invite players - Find first, twelve a page, the page links in the body on Java, buttons on Bedrock`() {
        val candidates = (1..15).map { Candidate("Spieler$it", uuid("Spieler$it"), if (it < 3) it * 10 else null, invited = it == 4) }
        val self = PartyNav.Invite(1, null, PartyNav.Home(pending = false))
        val java = PartyScreens.invite(InviteView(candidates, 1, null, listOf(Notice(PartyScreens.t("created", "Funkenflug"), true))), self, bedrock = false, clicks)
        assertEquals(1 + 12 + 1, java.buttons.size)
        assertEquals("Spieler suchen »", labels(java).first())
        assertTrue(body(java).startsWith("✔ Party Funkenflug gegründet."), body(java))
        assertTrue(body(java).contains("Seite 1"))
        assertTrue(Screens.UNAVAILABLE in colours(java.buttons[4].label), "invited, still clickable to send again")
        assertEquals(PartyNav.Act(PartyAction.Invite("Spieler4"), self), java.buttons[4].nav)
        val bedrock = PartyScreens.invite(InviteView(candidates, 1, null), self, bedrock = true, clicks)
        assertEquals(1 + 12 + 1 + 1, bedrock.buttons.size)
        val filtered = PartyScreens.invite(InviteView(emptyList(), 1, "Lich"), self.copy(filter = "Lich"), bedrock = false, clicks)
        assertEquals("Spieler einladen · Lich", plain(filtered.title))
        assertTrue(body(filtered).contains("Niemand online passt zu „Lich“."))
        // What the screen has to say is white, as everywhere a list is empty
        assertEquals(listOf(NamedTextColor.WHITE), colours(filtered.body.single().text))
        assertEquals(listOf(NamedTextColor.WHITE), colours(PartyScreens.invite(InviteView(emptyList(), 1, null), self, bedrock = false, clicks).body.single().text))
    }

    // ---- the member card, settings

    @Test
    fun `the member card - teleport, skills, make leader, remove, each by its rule`() {
        val lichtung = members[1]
        val card = MemberCard(lichtung, 2940, Avail.Ready, Avail.Ready, Avail.Ready, Avail.Ready)
        val self = PartyNav.Member(lichtung.uuid, byCommand)
        val screen = PartyScreens.memberCard(card, self, bedrock = false, clicks)
        assertEquals(listOf("Teleport", "Skills »", "Zum Anführer machen", "Aus Party entfernen", "« Zurück"), labels(screen).map { it.trim() })
        assertEquals(Nav.Player("Lichtung", self), screen.buttons[1].nav)
        assertEquals(PartyNav.Confirm(PartyAction.MakeLeader(lichtung.uuid, "Lichtung"), self), screen.buttons[2].nav)
        assertTrue(body(screen).contains("Gesamtlevel 2.940"))
        // Both lead to a confirmation: red; Teleport and Skills don't
        assertEquals(listOf(NamedTextColor.RED), colours(screen.buttons[2].label))
        assertEquals(listOf(NamedTextColor.RED), colours(screen.buttons[3].label))
        assertFalse(NamedTextColor.RED in colours(screen.buttons[0].label) + colours(screen.buttons[1].label))
        val notLeader = Avail.Greyed(PartyScreens.t("leader-only"))
        val asMember = PartyScreens.memberCard(card.copy(makeLeader = notLeader, remove = notLeader, skills = null), self, bedrock = false, clicks)
        assertEquals(listOf("Teleport", "Zum Anführer machen", "Aus Party entfernen", "« Zurück"), labels(asMember))
        assertEquals(Nav.Again("Nur der Anführer kann das"), asMember.buttons[1].nav)
        // An offline member: the greyed Teleport says why
        val quarz = members.first { it.name == "Quarzquelle" }
        val offline = PartyScreens.memberCard(card.copy(member = quarz, teleport = Avail.Greyed("Quarzquelle ist nicht online!")), PartyNav.Member(quarz.uuid, byCommand), bedrock = false, clicks)
        assertEquals(Nav.Again("Quarzquelle ist nicht online!"), offline.buttons[0].nav)
    }

    private fun settings(leads: Boolean, avail: (Avail) -> Avail? = { it }) = SettingsView(
        party = bergwerk, viewerLeads = leads,
        whoCanJoin = avail(if (leads) Avail.Ready else Avail.Greyed(NOT_LEADER)),
        rename = avail(if (leads) Avail.Ready else Avail.Greyed(NOT_LEADER)),
        xpShare = avail(Avail.Greyed(if (leads) "Ab Party-Level 10" else NOT_LEADER)),
        xpShareBonus = 50, xpShareUpTo = false, xpShareRange = 75,
        alliance = avail(Avail.Greyed(if (leads) "Ab Party-Level 5" else NOT_LEADER)),
        teleports = TeleportMode.ASK, teleportsAvail = Avail.Ready, teleportsNext = TeleportMode.ON,
        leave = true, disband = if (leads) Avail.Ready else Avail.Greyed(NOT_LEADER),
    )

    @Test
    fun `settings - the leader's and a member's, greyed with the reason, hidden without permission`() {
        val self = PartyNav.Settings(byCommand)
        val leader = PartyScreens.settings(settings(leads = true), self, bedrock = false, clicks)
        assertEquals(
            listOf(
                // » where a screen follows; a switch, and what leads to a confirmation (red), go without
                "Beitritt: Nur Einladung »", "Party umbenennen »", "XP teilen: Aus", "Bündnis »", "Teleports zu mir: Anfrage",
                "Party verlassen", "Party auflösen", "« Zurück",
            ),
            labels(leader).map { it.trim() },
        )
        assertEquals("Bergwerk · Level 4", body(leader))
        assertTrue(plain(leader.buttons[2].tooltip!!).contains("steigen insgesamt um 50 % und werden gleichmäßig auf alle im Umkreis von 75 Blöcken verteilt"))
        assertTrue(plain(leader.buttons[2].tooltip!!).startsWith("Erfahrungsteilung"), "mcMMO's name heads it")
        // One teleport setting: what it does now, and where a click takes it
        assertEquals(
            "Teleports zu mir\nAnfrage – Party-Mitglieder können sich zu dir teleportieren, sobald du zustimmst.\n" +
                "Als Nächstes: An – Party-Mitglieder teleportieren sich ohne Nachfrage zu dir.",
            plain(leader.buttons[4].tooltip!!),
        )
        assertEquals(PartyNav.Act(PartyAction.TeleportsToMe(TeleportMode.ON), self), leader.buttons[4].nav)
        // Leaving and disbanding in red, greyed like any other button where the viewer may not
        assertEquals(setOf(NamedTextColor.RED), colours(leader.buttons[5].label).toSet())
        assertEquals(setOf(NamedTextColor.RED), colours(leader.buttons[6].label).toSet())
        // Only what leads to a confirmation is red
        assertTrue(leader.buttons.take(5).none { NamedTextColor.RED in colours(it.label) })
        val member = PartyScreens.settings(settings(leads = false), self, bedrock = false, clicks)
        assertEquals("Bergwerk · Level 4 · Anführer: Funkenflug", body(member))
        val disband = member.buttons.first { plain(it.label) == "Party auflösen" }
        assertEquals(Nav.Again(NOT_LEADER), disband.nav)
        assertFalse(NamedTextColor.RED in colours(disband.label), "greyed, not red")
        // Bedrock has no tooltips: the same in the body
        val bedrock = PartyScreens.settings(settings(leads = true), self, bedrock = true, clicks)
        assertTrue(body(bedrock).contains("Teleports zu mir\nAnfrage – Party-Mitglieder"), body(bedrock))
        assertTrue(body(bedrock).contains("Als Nächstes: An – "), body(bedrock))
    }

    @Test
    fun `teleports to me - each state's label and help, the last state leads round to the first`() {
        val self = PartyNav.Settings(byCommand)
        for ((mode, next) in listOf(TeleportMode.OFF to TeleportMode.ASK, TeleportMode.ASK to TeleportMode.ON, TeleportMode.ON to TeleportMode.OFF)) {
            val screen = PartyScreens.settings(settings(leads = false).copy(teleports = mode, teleportsNext = next), self, bedrock = false, clicks)
            val button = screen.buttons.first { it.nav is PartyNav.Act && it.nav.action is PartyAction.TeleportsToMe }
            assertEquals(PartyNav.Act(PartyAction.TeleportsToMe(next), self), button.nav)
            assertEquals(PartyScreens.teleportsLabel(mode), plain(button.label))
        }
        assertEquals(listOf("Teleports zu mir: Aus", "Teleports zu mir: Anfrage", "Teleports zu mir: An"), TeleportMode.entries.map(PartyScreens::teleportsLabel))
        // Greyed: the reason, nothing to switch. Java's tooltip keeps what the setting does now; neither says what comes next
        val greyedView = settings(leads = true).copy(teleportsAvail = Avail.Greyed("Ab Party-Level 2"))
        val greyed = PartyScreens.settings(greyedView, self, bedrock = false, clicks)
        val button = greyed.buttons.first { plain(it.label).startsWith("Teleports") }
        assertEquals(Nav.Again("Ab Party-Level 2"), button.nav)
        assertEquals(
            "Teleports zu mir\nAnfrage – Party-Mitglieder können sich zu dir teleportieren, sobald du zustimmst.\nAb Party-Level 2",
            plain(button.tooltip!!),
        )
        val bedrock = PartyScreens.settings(greyedView, self, bedrock = true, clicks)
        assertTrue(body(bedrock).contains("Teleports zu mir\nAnfrage – Party-Mitglieder"), body(bedrock))
        assertFalse(body(bedrock).contains("Als Nächstes"), body(bedrock))
        // Hidden without either permission
        val hidden = PartyScreens.settings(settings(leads = true).copy(teleports = null, teleportsAvail = null), self, bedrock = false, clicks)
        assertTrue(labels(hidden).none { it.startsWith("Teleports") })
    }

    @Test
    fun `who can join - the current option ticked, Password » asks for one`() {
        val view = AccessView(bergwerk, Avail.Ready, Avail.Ready, Avail.Ready)
        val self = PartyNav.WhoCanJoin(PartyNav.Settings(byCommand))
        val screen = PartyScreens.whoCanJoin(view, self, bedrock = true, clicks)
        assertEquals(listOf("✔ Nur Einladung", "Alle", "Passwort »", "« Zurück"), labels(screen))
        assertEquals(self, screen.buttons[0].nav)
        assertEquals(PartyNav.Act(PartyAction.Anyone, self), screen.buttons[1].nav)
        assertEquals(PartyNav.SetPassword(null, "", self), screen.buttons[2].nav)
        assertTrue(body(screen).contains("Alle: steht unter „Offene Partys“, und jedes Mitglied kann einladen."))
    }

    @Test
    fun `the alliance - its effect, the ally or the way to one`() {
        val self = PartyNav.Alliance(PartyNav.Settings(byCommand))
        val none = PartyScreens.alliance(AllianceView(bergwerk, null, Avail.Ready, Avail.Ready), self, clicks)
        assertEquals(listOf("Bündnis anbieten »", "« Zurück"), labels(none))
        assertTrue(body(none).contains("Bergwerk hat keinen Verbündeten."))
        val allied = PartyScreens.alliance(AllianceView(bergwerk.copy(ally = "Steinbruch"), entry.copy(name = "Steinbruch"), Avail.Ready, Avail.Ready), self, clicks)
        assertEquals(listOf("Bündnis beenden", "« Zurück"), labels(allied))
        assertEquals(listOf(NamedTextColor.RED), colours(allied.buttons[0].label), "it asks first")
        val pick = PartyScreens.allyPick(listOf(entry.copy(name = "Steinbruch", avail = Avail.Greyed("Unter Party-Level 5"))), PartyNav.AllyPick(1, self), bedrock = false, clicks)
        assertEquals("Steinbruch · 3 online", labels(pick)[0])
        assertEquals(Nav.Again("Unter Party-Level 5"), pick.buttons[0].nav)
    }

    // ---- confirmations

    @Test
    fun `confirmations - two buttons, the second a harmless Cancel that Escape runs too`() {
        val settings = PartyNav.Settings(byCommand)
        for (action in listOf(PartyAction.Leave, PartyAction.Disband, PartyAction.Remove(members[1].uuid, "Lichtung"), PartyAction.MakeLeader(members[1].uuid, "Lichtung"), PartyAction.EndAlliance)) {
            val screen = PartyScreens.confirm(PartyNav.Confirm(action, settings), bergwerk.copy(ally = "Steinbruch"), Leaving.Successor("Lichtung", true), true, clicks)
            assertTrue(screen.confirmation, "$action")
            assertEquals(2, screen.buttons.size)
            assertEquals("Abbrechen", plain(screen.buttons[1].label))
            assertEquals(settings, screen.buttons[1].nav)
            assertEquals(PartyNav.Act(action, (screen.buttons[0].nav as PartyNav.Act).then), screen.buttons[0].nav)
        }
        val leave = PartyScreens.confirm(PartyNav.Confirm(PartyAction.Leave, settings), bergwerk, Leaving.Successor("Lichtung", true), true, clicks)
        assertEquals("Bergwerk verlassen?", plain(leave.title))
        // The body says what the click does, right above the buttons: the title is at the top and only extra
        assertEquals("Bergwerk verlassen?\nLichtung wird Anführer.", body(leave))
        assertEquals("Bergwerk verlassen?", body(PartyScreens.confirm(PartyNav.Confirm(PartyAction.Leave, settings), bergwerk, null, true, clicks)))
        // Disbanding: what is lost
        val disband = PartyScreens.confirm(PartyNav.Confirm(PartyAction.Disband, settings), bergwerk, null, true, clicks)
        assertEquals("Bergwerk auflösen?\nBergwerk wird samt Level 4 gelöscht.", body(disband))
        fun confirm(action: PartyAction) = body(PartyScreens.confirm(PartyNav.Confirm(action, settings), bergwerk.copy(ally = "Steinbruch"), null, true, clicks))
        // Removing: just the question, online or offline
        assertEquals("Lichtung entfernen?", confirm(PartyAction.Remove(members[1].uuid, "Lichtung")))
        assertEquals("Quarzquelle entfernen?", confirm(PartyAction.Remove(members[2].uuid, "Quarzquelle")))
        // mcMMO only swaps the leader: the old one stays a member
        assertEquals("Lichtung zum Anführer machen?\nDu bleibst als Mitglied in der Party.", confirm(PartyAction.MakeLeader(members[1].uuid, "Lichtung")))
        assertEquals("Bündnis mit Steinbruch beenden?\nMitglieder von Bergwerk und Steinbruch können sich wieder gegenseitig verletzen.", confirm(PartyAction.EndAlliance))
        // A confirmation's body is white throughout
        for (action in listOf(PartyAction.Leave, PartyAction.Disband, PartyAction.Remove(members[2].uuid, "Quarzquelle"), PartyAction.MakeLeader(members[1].uuid, "Lichtung"), PartyAction.EndAlliance)) {
            val screen = PartyScreens.confirm(PartyNav.Confirm(action, settings), bergwerk.copy(ally = "Steinbruch"), Leaving.Successor("Lichtung", false), true, clicks)
            assertEquals(setOf(NamedTextColor.WHITE), colours(screen.body.single().text).toSet(), "$action")
        }
        assertEquals("Party auflösen", plain(disband.buttons[0].label))
        // Red means a confirmation: every confirmation's action in red, as the button that led there
        for (action in listOf(PartyAction.Leave, PartyAction.Disband, PartyAction.Remove(members[1].uuid, "Lichtung"), PartyAction.MakeLeader(members[1].uuid, "Lichtung"), PartyAction.EndAlliance)) {
            val screen = PartyScreens.confirm(PartyNav.Confirm(action, settings), bergwerk.copy(ally = "Steinbruch"), null, true, clicks)
            assertEquals(listOf(NamedTextColor.RED), colours(screen.buttons[0].label), "$action")
            assertEquals(emptyList(), colours(screen.buttons[1].label), "Cancel")
        }
        // Left, the way into a party: the party screen by command, Done
        assertEquals(PartyNav.Home(pending = false), (leave.buttons[0].nav as PartyNav.Act).then)
    }

    @Test
    fun `joining another party while in one - its own confirmation, saying what is lost`() {
        val open = PartyNav.OpenParties(1, PartyNav.Home(pending = false))
        val join = PartyAction.Join("Steinbruch", confirmed = true)
        val screen = PartyScreens.confirm(PartyNav.Confirm(join, open), bergwerk, Leaving.Successor("Lichtung", true), true, clicks)
        assertTrue(screen.confirmation)
        assertEquals("Steinbruch beitreten?", plain(screen.title))
        assertEquals("Steinbruch beitreten?\nDu verlässt Bergwerk. Lichtung wird Anführer.", body(screen))
        assertEquals(listOf("Steinbruch beitreten", "Abbrechen"), labels(screen))
        assertEquals(listOf(NamedTextColor.RED), colours(screen.buttons[0].label))
        assertEquals(PartyNav.Act(join, PartyNav.Home(pending = false)), screen.buttons[0].nav)
        assertEquals(open, screen.buttons[1].nav)
        // The last one out: the party goes, with its level
        val last = PartyScreens.confirm(PartyNav.Confirm(join, open), bergwerk, Leaving.Deleted("Bergwerk", 4), true, clicks)
        assertEquals("Steinbruch beitreten?\nBergwerk wird samt Level 4 gelöscht.", body(last))
        // Accepting an invitation as leader, the successor offline: the way to hand the lead on first, as when leaving
        val accept = PartyNav.Confirm(PartyAction.Accept(confirmed = true), invitationNav)
        val offline = PartyScreens.confirm(accept, bergwerk, Leaving.Successor("Quarzquelle", false), true, clicks, joining = "Steinbruch")
        assertEquals(listOf("Steinbruch beitreten", "Neuen Anführer wählen »", "Abbrechen"), labels(offline))
        assertEquals("Steinbruch beitreten?\nDu verlässt Bergwerk. Quarzquelle (Offline) wird Anführer.", body(offline))
        assertEquals(PartyNav.LeaderPick(accept, accept), offline.buttons[1].nav)
        assertEquals(PartyNav.Act(PartyAction.Accept(confirmed = true), PartyNav.Home(null, pending = false)), offline.buttons[0].nav)
    }

    @Test
    fun `leaving as the leader with the successor offline - a third choice, so no exit action`() {
        val nav = PartyNav.Confirm(PartyAction.Leave, PartyNav.Settings(byCommand))
        val screen = PartyScreens.confirm(nav, bergwerk, Leaving.Successor("Quarzquelle", false), true, clicks)
        assertFalse(screen.confirmation)
        assertNull(screen.exit)
        assertEquals(listOf("Party verlassen", "Neuen Anführer wählen »", "Abbrechen"), labels(screen))
        assertEquals(PartyNav.LeaderPick(nav, nav), screen.buttons[1].nav)
        assertEquals("Bergwerk verlassen?\nQuarzquelle (Offline) wird Anführer.", body(screen))
    }

    // ---- across every screen

    private fun everyScreen(bedrock: Boolean): List<Screen> {
        val home = PartyNav.Home(pending = false)
        val settings = PartyNav.Settings(home)
        val entries = listOf(entry, entry.copy(name = "Nordwacht", password = true))
        return listOf(
            PartyScreens.home(home(), home, words, bedrock, clicks),
            PartyScreens.home(home(), fromSkills, words, bedrock, clicks),
            PartyScreens.noParty(noParty, home, words, bedrock, clicks),
            PartyScreens.invitation(invitation(), invitationNav, bedrock, clicks),
            PartyScreens.offer(OfferView(entry, "Steinbruch", Avail.Ready), PartyNav.Pending(PendingKind.ALLIANCE), bedrock, clicks),
            PartyScreens.request(RequestView("Lichtung", 100, Avail.Ready), PartyNav.Pending(PendingKind.TELEPORT), bedrock, clicks),
            PartyScreens.openParties(entries, PartyNav.OpenParties(1, home), bedrock, clicks),
            PartyScreens.openParties(entries, PartyNav.OpenParties(1, home), bedrock, clicks, "Steinbruch"),
            PartyScreens.invite(InviteView(listOf(Candidate("Notch", uuid("Notch"), 12, false)), 1, null), PartyNav.Invite(1, null, home), bedrock, clicks),
            PartyScreens.teleportPick(listOf(TeleportTarget("Lichtung", uuid("Lichtung"), Avail.Ready)), emptyList(), PartyNav.TeleportPick(home), bedrock, clicks),
            PartyScreens.memberCard(MemberCard(members[1], 100, Avail.Ready, Avail.Ready, Avail.Ready, Avail.Ready), PartyNav.Member(members[1].uuid, home), bedrock, clicks),
            PartyScreens.members(bergwerk, PartyNav.Members(1, home), 7, bedrock, clicks),
            PartyScreens.leaderPick(bergwerk, PartyNav.LeaderPick(home, home), bedrock, clicks),
            PartyScreens.settings(settings(true), settings, bedrock, clicks),
            PartyScreens.whoCanJoin(AccessView(bergwerk, Avail.Ready, Avail.Ready, Avail.Ready), PartyNav.WhoCanJoin(settings), bedrock, clicks),
            PartyScreens.alliance(AllianceView(bergwerk, null, Avail.Ready, Avail.Ready), PartyNav.Alliance(settings), clicks),
            PartyScreens.alliance(AllianceView(bergwerk.copy(ally = "Steinbruch"), entry.copy(name = "Steinbruch"), Avail.Ready, Avail.Ready), PartyNav.Alliance(settings), clicks),
            PartyScreens.allyPick(entries, PartyNav.AllyPick(1, PartyNav.Alliance(settings)), bedrock, clicks),
            PartyScreens.confirm(PartyNav.Confirm(PartyAction.Disband, settings), bergwerk, null, true, clicks),
            PartyScreens.nameParty(PartyNav.NameParty(null, "", home), clicks),
            PartyScreens.joinPassword(PartyNav.JoinPassword("Nordwacht", null, "", home), clicks),
            PartyScreens.findPlayer(PartyNav.FindPlayer(null, "", home), clicks),
            PartyScreens.setPassword(PartyNav.SetPassword(null, "", home), clicks),
            PartyScreens.rename(PartyNav.Rename(null, null, home), "Bergwerk", clicks),
            PartyScreens.confirm(PartyNav.Confirm(PartyAction.Join("Nordwacht", confirmed = true), home), bergwerk, Leaving.Successor("Lichtung", false), true, clicks),
            PartyScreens.confirm(PartyNav.Confirm(PartyAction.Accept(confirmed = true), invitationNav), bergwerk, Leaving.Deleted("Bergwerk", 4), false, clicks, "Feuerkesselwacht"),
        ) + listOf(PartyAction.Leave, PartyAction.Remove(members[1].uuid, "Lichtung"), PartyAction.MakeLeader(members[1].uuid, "Lichtung"), PartyAction.EndAlliance).map {
            PartyScreens.confirm(PartyNav.Confirm(it, settings), bergwerk.copy(ally = "Steinbruch"), Leaving.Successor("Lichtung", false), true, clicks)
        }
    }

    private fun texts(screen: Screen): List<Component> =
        listOfNotNull(screen.title, screen.exit?.label) + screen.body.map { it.text } + screen.buttons.flatMap { listOfNotNull(it.label, it.tooltip) } +
            screen.inputs.map { it.label }

    @Test
    fun `every text is in the locale - no key shows, ours or mcMMO's`() {
        for (bedrock in listOf(false, true)) for (screen in everyScreen(bedrock)) for (c in texts(screen) + texts(screen).flatMap(::hovers)) {
            assertFalse(Regex("\\b(party|menu)\\.[a-z]").containsMatchIn(plain(c)), plain(c))
            assertFalse(Regex("![A-Za-z]+\\.[A-Za-z.]+!").containsMatchIn(plain(c)), plain(c))
        }
    }

    @Test
    fun `no button label is wider than its button`() {
        for (screen in everyScreen(bedrock = false)) for (button in screen.buttons) {
            val width = LabelWidth.of(plain(button.label).trim()) + (if (hasObject(button.label)) LabelWidth.ICON else 0)
            assertTrue(LabelWidth.fits(width, button.width), "${plain(screen.title)}: ${plain(button.label)} $width px")
        }
    }

    @Test
    fun `« Back is always a button, the exit only ever Done - Escape never goes back or decides`() {
        for (bedrock in listOf(false, true)) for (screen in everyScreen(bedrock)) {
            val exit = screen.exit
            assertTrue(exit == null || exit.nav == Nav.Close, plain(screen.title))
        }
    }

    @Test
    fun `every party screen becomes a Spigot dialog, and on Bedrock a form that closes on a tap`() {
        for (screen in everyScreen(bedrock = false)) assertNotNull(Bungee.dialog(screen))
        for (screen in everyScreen(bedrock = true).map(Screens::forBedrock)) {
            assertTrue(screen.closeOnClick)
            assertNotNull(Bungee.dialog(screen))
        }
    }

    @Test
    fun `the party screen a sub-screen belongs to - along its « Back links`() {
        val settings = PartyNav.Settings(fromSkills)
        assertEquals(PartyNav.Home(Nav.Overview, pending = false), PartyScreens.homeOf(PartyNav.SetPassword(null, "", PartyNav.WhoCanJoin(settings))))
        assertEquals(PartyNav.Home(null, pending = false), PartyScreens.homeOf(PartyNav.Pending(PendingKind.INVITATION)))
        assertEquals(PartyNav.Home(pending = false), PartyScreens.homeOf(Nav.Overview))
    }

    @Test
    fun `the overview's link - Party, or Party and its name`() {
        assertEquals("Party", PartyScreens.link())
    }

    @Test
    fun `on Bedrock every percent sign is doubled, the bar's too`() {
        val screen = Screens.forBedrock(PartyScreens.home(home(), byCommand, words, bedrock = true, clicks))
        assertTrue(body(screen).contains("29 %%"), body(screen))
        val java = PartyScreens.home(home(), byCommand, words, bedrock = false, clicks)
        assertTrue(java.body.flatMap { hovers(it.text) }.isNotEmpty(), "the ladder's descriptions as hover text on Java")
    }

    // ---- review of 30 Nov

    @Test
    fun `a text field's starting value never exceeds its limit - a long party name, what a Bedrock form sent back`() {
        val home = PartyNav.Home(pending = false)
        val long = "Feuerkesselwachtturm"
        val screens = listOf(
            PartyScreens.rename(PartyNav.Rename(null, null, home), long, clicks),
            PartyScreens.rename(PartyNav.Rename("Höchstens 16 Zeichen.", long, home), "Bergwerk", clicks),
            PartyScreens.nameParty(PartyNav.NameParty("Höchstens 16 Zeichen.", long, home), clicks),
            PartyScreens.findPlayer(PartyNav.FindPlayer("Höchstens 16 Zeichen.", long, home), clicks),
            PartyScreens.setPassword(PartyNav.SetPassword("Höchstens 32 Zeichen.", "p".repeat(40), home), clicks),
            PartyScreens.joinPassword(PartyNav.JoinPassword("Nordwacht", "Falsches Passwort.", "p".repeat(300), home), clicks),
        )
        for (screen in screens) {
            val input = screen.inputs.single()
            assertTrue(input.initial.length <= input.maxLength, "${plain(screen.title)}: ${input.initial.length} > ${input.maxLength}")
            // Spigot's conversion builds it, as Paper's builder would
            Bungee.dialog(screen)
        }
        assertEquals("Feuerkesselwach", screens[0].inputs.single().initial.dropLast(1))
        assertEquals(16, screens[0].inputs.single().initial.length)
    }

    @Test
    fun `join with password takes a password longer than the menu sets, as typed party password allows`() {
        val screen = PartyScreens.joinPassword(PartyNav.JoinPassword("Nordwacht", null, "", PartyNav.Home(pending = false)), clicks)
        assertEquals(PartyScreens.JOIN_PASSWORD_MAX, screen.inputs.single().maxLength)
        assertEquals(PartyRules.PASSWORD_MAX, PartyScreens.setPassword(PartyNav.SetPassword(null, "", PartyNav.Home(pending = false)), clicks).inputs.single().maxLength)
    }

    @Test
    fun `leaving without the owner permission or anyone online - the plain confirmation`() {
        val nav = PartyNav.Confirm(PartyAction.Leave, PartyNav.Settings(byCommand))
        val screen = PartyScreens.confirm(nav, bergwerk, Leaving.Successor("Quarzquelle", false), chooseLeader = false, clicks)
        assertTrue(screen.confirmation)
        assertEquals(listOf("Party verlassen", "Abbrechen"), labels(screen))
        assertTrue(body(screen).contains("Quarzquelle (Offline) wird Anführer."))
    }

    @Test
    fun `on Bedrock the body names whom the direct teleport goes to`() {
        val bedrock = PartyScreens.home(home(direct = "Lichtung"), byCommand, words, bedrock = true, clicks)
        assertTrue(body(bedrock).contains("Teleport zu Lichtung"), body(bedrock))
        val java = PartyScreens.home(home(direct = "Lichtung"), byCommand, words, bedrock = false, clicks)
        assertFalse(body(java).contains("Teleport zu Lichtung"))
        // Greyed: the reason is on the button, nothing is asked
        val greyed = PartyScreens.home(home(direct = "Lichtung", teleport = Avail.Greyed("Warte 1:12")), byCommand, words, bedrock = true, clicks)
        assertFalse(body(greyed).contains("Teleport zu Lichtung"))
    }

    @Test
    fun `invite players on Bedrock - an invited player says so in the label`() {
        val candidates = listOf(Candidate("Lichtung", uuid("Lichtung"), 12, invited = true), Candidate("Notch", uuid("Notch"), 20, invited = false))
        val screen = PartyScreens.invite(InviteView(candidates, 1, null), PartyNav.Invite(1, null, byCommand), bedrock = true, clicks)
        assertEquals(listOf("Spieler suchen »", "Lichtung (eingeladen)", "Notch"), labels(screen).take(3))
    }

    @Test
    fun `the title's bell is the one icon - no party button carries one, and icons off takes the bell too`() {
        fun sprites(screen: Screen) = screen.buttons.filter { it.nav !is PartyNav.Member }.count { hasObject(it.label) }
        val self = PartyNav.Settings(byCommand)
        val card = MemberCard(members[1], 100, Avail.Ready, Avail.Ready, Avail.Ready, Avail.Ready)
        val view = AccessView(bergwerk, Avail.Ready, Avail.Ready, Avail.Ready)
        val screens = listOf(
            PartyScreens.home(home(), byCommand, words, bedrock = false, clicks),
            PartyScreens.noParty(noParty, byCommand, words, bedrock = false, clicks),
            PartyScreens.settings(settings(true), self, bedrock = false, clicks),
            PartyScreens.whoCanJoin(view, PartyNav.WhoCanJoin(self), bedrock = false, clicks),
            PartyScreens.memberCard(card, PartyNav.Member(card.member.uuid, byCommand), bedrock = false, clicks),
        )
        assertEquals(0, screens.sumOf(::sprites))
        assertTrue(hasObject(PartyScreens.home(home(), byCommand, words, bedrock = false, clicks, icons = true).title), "the bell")
        assertFalse(hasObject(PartyScreens.home(home(), byCommand, words, bedrock = false, clicks, icons = false).title))
    }

    @Test
    fun `teleport and new-leader pick lists - twelve a page, as every other list`() {
        val many = bergwerk.copy(members = members + (1..20).map { member("Spieler$it") })
        val targets = many.members.filter { it.online && !it.self }.map { TeleportTarget(it.name, it.uuid, Avail.Ready) }
        val pick = PartyScreens.teleportPick(targets, emptyList(), PartyNav.TeleportPick(byCommand), bedrock = false, clicks)
        assertEquals(PartyScreens.TILE_PAGE + 1, pick.buttons.size)
        assertTrue(body(pick).contains("Seite 1"))
        val second = PartyScreens.teleportPick(targets, emptyList(), PartyNav.TeleportPick(byCommand, page = 2), bedrock = true, clicks)
        assertEquals(targets.size - PartyScreens.TILE_PAGE + 1 + 1, second.buttons.size)
        val leaders = PartyScreens.leaderPick(many, PartyNav.LeaderPick(byCommand, byCommand), bedrock = true, clicks)
        assertEquals(PartyScreens.TILE_PAGE + 1 + 1, leaders.buttons.size, "a page, the next page, « Back")
        assertEquals(PartyNav.LeaderPick(byCommand, byCommand, page = 2), leaders.buttons[PartyScreens.TILE_PAGE].nav)
    }

    @Test
    fun `who can join - the password option in use, without the permission to set one, only shows the state`() {
        val withPassword = bergwerk.copy(access = Access.PASSWORD)
        val self = PartyNav.WhoCanJoin(PartyNav.Settings(byCommand))
        val screen = PartyScreens.whoCanJoin(AccessView(withPassword, Avail.Ready, Avail.Ready, null), self, bedrock = false, clicks)
        val chosen = screen.buttons.first { plain(it.label).startsWith("✔") }
        assertEquals(self, chosen.nav)
        val permitted = PartyScreens.whoCanJoin(AccessView(withPassword, Avail.Ready, Avail.Ready, Avail.Ready), self, bedrock = false, clicks)
        assertIs<PartyNav.SetPassword>(permitted.buttons.first { plain(it.label).startsWith("✔") }.nav)
    }

    // ---- heads

    private fun face(c: Component): net.kyori.adventure.text.`object`.PlayerHeadObjectContents {
        fun find(x: Component): ObjectComponent? = x as? ObjectComponent ?: x.children().firstNotNullOfOrNull(::find)
        return checkNotNull(find(c)).contents() as net.kyori.adventure.text.`object`.PlayerHeadObjectContents
    }

    /**
     * The 26.3 client takes a head with a name and an id for a complete profile and looks nothing up: without a skin,
     * a default one. So never both without the skin.
     */
    @Test
    fun `heads - an online player's skin as sent, else a Mojang UUID alone, else the name alone`() {
        val mojang = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")
        val offline = uuid("Lichtung")
        val signed = face(Screens.head("Notch", mojang, Skin("dGV4dHVyZXM=", "c2ln")))
        assertEquals("Notch", signed.name())
        assertEquals(mojang, signed.id())
        assertEquals(listOf(Triple("textures", "dGV4dHVyZXM=", "c2ln")), signed.profileProperties().map { Triple(it.name(), it.value(), it.signature()) })
        assertNull(face(Screens.head("Notch", mojang, Skin("dGV4dHVyZXM=", null))).profileProperties().single().signature())
        val byId = face(Screens.head("Notch", mojang, null))
        assertNull(byId.name())
        assertEquals(mojang, byId.id())
        for (uuid in listOf(offline, null)) {
            val byName = face(Screens.head("Lichtung", uuid, null))
            assertEquals("Lichtung", byName.name())
            assertNull(byName.id())
        }
        // Through the screens: a member online with their skin, one offline by name (an offline-mode UUID here)
        val online = members[1].copy(skin = Skin("dGV4dHVyZXM=", "c2ln"))
        val screen = PartyScreens.home(home(bergwerk.copy(members = listOf(members[0], online) + members.drop(2))), byCommand, words, bedrock = false, clicks)
        val heads = screen.buttons.filter { hasObject(it.label) }.map { face(it.label) }
        assertEquals(1, heads.count { it.profileProperties().isNotEmpty() })
        assertTrue(heads.none { it.name() != null && it.id() != null && it.profileProperties().isEmpty() }, "$heads")
    }
}
