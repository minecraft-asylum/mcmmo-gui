package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.Boards
import de.devsylum.mcmmogui.menu.Nav
import de.devsylum.mcmmogui.menu.PartyNav
import java.util.Locale
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class RedirectTest {

    /** mcMMO 2.3.002's German locale (General.Locale: de_DE): skills with names of their own. */
    private val de: Properties = Properties().apply {
        checkNotNull(RedirectTest::class.java.getResourceAsStream("/com/gmail/nossr50/locale/locale_de.properties")) { "mcMMO's locale_de is not on the test classpath" }
            .reader(Charsets.UTF_8).use { load(it) }
    }

    private val all = listOf(
        "ACROBATICS", "ALCHEMY", "ARCHERY", "AXES", "CROSSBOWS", "EXCAVATION", "FISHING", "HERBALISM", "MACES", "MINING",
        "REPAIR", "SALVAGE", "SMELTING", "SPEARS", "SWORDS", "TAMING", "TRIDENTS", "UNARMED", "WOODCUTTING",
    )

    private fun capitalized(id: String) = id.lowercase(Locale.ENGLISH).replaceFirstChar { it.uppercaseChar() }

    /** Like McmmoSource: English, or the locale's name (Overhaul.Name.<Skill>, what mcMMO's matchSkill reads). */
    private inner class Skills(
        private val withCommand: List<String> = all,
        private val withoutGuide: Set<String> = emptySet(),
    ) : Redirect.Skills {
        override fun ofCommand(command: String) = withCommand.firstOrNull { it.lowercase(Locale.ENGLISH) == command }
        override fun match(name: String) = all.firstOrNull {
            it.equals(name, ignoreCase = true) || de.getProperty("Overhaul.Name.${capitalized(it)}")?.equals(name, ignoreCase = true) == true
        }
        override fun isChild(id: String) = id == "SALVAGE" || id == "SMELTING"
        override fun hasGuide(id: String) = id !in withoutGuide
    }

    /** What the command map holds for mcMMO (plugin.yml names and aliases, each also as mcmmo:<name>). */
    private val commands: Map<String, String> = buildMap {
        val names = listOf("mctop", "mcrank", "mcmmo", "mcstats", "inspect", "mcability", "mcnotify", "party", "addxp", "mmoedit", "ptp", "xprate", "mmoxpbar") +
            all.map { it.lowercase(Locale.ENGLISH) }
        for (name in names) put(name, name)
        put("stats", "mcstats")
        put("notify", "mcnotify")
        put("mcinspect", "inspect")
        put("mmoinspect", "inspect")
        put("mcxprate", "xprate")
        put("xpbarsettings", "mmoxpbar")
        for ((label, name) in toList()) put("mcmmo:$label", name)
    }

    private val everything: (String) -> Boolean = { true }

    private fun open(
        message: String,
        skills: Redirect.Skills = Skills(),
        commands: Map<String, String> = this.commands,
        mayRun: (String) -> Boolean = everything,
        on: Boolean = true,
        party: Boolean = false,
        from23: Boolean = true,
    ): Nav? = Redirect.forMessage(message, commands::get, skills, mayRun, partyOn = { party }, from23 = from23) { on }?.nav

    @Test
    fun `mctop opens the leaderboard, overall or a skill's`() {
        assertEquals(Nav.Top(null, Nav.Overview), open("/mctop"))
        assertEquals(Nav.Top("MINING", Nav.Overview), open("/mctop mining"))
        assertEquals(Nav.Top("MINING", Nav.Overview), open("/mctop Bergbau"))
    }

    @Test
    fun `mctop with a page opens that page, overall or a skill's`() {
        assertEquals(Nav.Top(null, Nav.Overview, 2), open("/mctop 2"))
        assertEquals(Nav.Top("MINING", Nav.Overview, 3), open("/mctop mining 3"))
        assertEquals(Nav.Top("MINING", Nav.Overview, 3), open("/mctop Bergbau 3"))
        assertEquals(Nav.Top(null, Nav.Overview, 2), open("/mctop -2"))
        assertEquals(Nav.Top("MINING", Nav.Overview, 4), open("/mctop mining -4"))
        assertEquals(Nav.Top(null, Nav.Overview, 5), open("/mctop +5"))
        // Page 0 is the first; past what the menu opens, its last
        assertEquals(Nav.Top(null, Nav.Overview, 1), open("/mctop 0"))
        assertEquals(Nav.Top(null, Nav.Overview, Boards.MAX_PAGE), open("/mctop ${Int.MAX_VALUE}"))
        assertEquals(Nav.Top(null, Nav.Overview, 1), open("/mctop ${Int.MIN_VALUE}"))
    }

    @Test
    fun `inspect with a name opens that player's view`() {
        val notch = Nav.Player("Notch", Nav.Overview)
        for (line in listOf("/inspect Notch", "/mcinspect Notch", "/mmoinspect Notch", "/mcmmo:inspect Notch")) {
            assertEquals(notch, open(line), line)
        }
        // The name as typed: mcMMO matches it when the screen opens, and decides there whether it is shown
        assertEquals(Nav.Player("no", Nav.Overview), open("/inspect no"))
    }

    @Test
    fun `inspect with a name asks inspect's rules when the screen opens, not here`() {
        // Whether the player may inspect, and mcMMO's refusal where not, is the screen's to decide (Peek, SkillMenu)
        assertEquals(Nav.Player("Notch", Nav.Overview), open("/inspect Notch", mayRun = { false }))
        assertNull(open("/inspect"))
        assertNull(open("/inspect Notch Jeb"))
    }

    @Test
    fun `mcrank opens the places, the own or a player's, never the player's view`() {
        assertEquals(Nav.Ranks(null), open("/mcrank"))
        assertEquals(Nav.Ranks(null), open("/mcmmo:mcrank"))
        assertEquals(Nav.Ranks("Notch"), open("/mcrank Notch"))
        assertEquals(Nav.Ranks("Notch"), open("/mcmmo:mcrank Notch"))
    }

    @Test
    fun `mcrank with a name asks mcrank's rules, and where mcMMO would refuse, mcMMO answers`() {
        fun mcrank(line: String, mayRun: (String) -> Boolean = everything, others: (String) -> String?) =
            Redirect.forMessage(line, commands::get, skills = Skills(), mayRun = mayRun, others = others) { true }?.nav
        // The name as mcMMO matches it: an online player by the start of their name
        assertEquals(Nav.Ranks("Notch"), mcrank("/mcrank no") { if (it == "no") "Notch" else it })
        // mcrank.others, a placeholder name, too far: mcMMO's refusal
        assertNull(mcrank("/mcrank Notch") { null })
        // Without /mcrank's permission at all, the server refuses, as before; /inspect's doesn't count
        assertNull(mcrank("/mcrank Notch", mayRun = { it == "inspect" }) { it })
        assertNull(open("/mcrank", mayRun = { it == "inspect" }))
        assertEquals(Nav.Ranks(null), open("/mcrank", mayRun = { it == "mcrank" }))
        // Their own places need no others rule: mcMMO doesn't ask it without a name
        assertEquals(Nav.Ranks(null), mcrank("/mcrank") { null })
    }

    @Test
    fun `mcmmo and mcstats open the overview`() {
        assertEquals(Nav.Overview, open("/mcmmo"))
        assertEquals(Nav.Overview, open("/mcstats"))
        assertEquals(Nav.Overview, open("/stats"))
    }

    @Test
    fun `a skill command opens its page, with a question mark its guide`() {
        assertEquals(Nav.Skill("MINING"), open("/mining"))
        assertEquals(Nav.Guide("MINING"), open("/mining ?"))
        // A child skill has its page and guide, only no leaderboard
        assertEquals(Nav.Skill("SALVAGE"), open("/salvage"))
        assertEquals(Nav.Guide("SALVAGE"), open("/salvage ?"))
        // A page of the guide: the whole guide, the menu shows it on one page, whichever page was asked for
        assertEquals(Nav.Guide("MINING"), open("/mining ? 2"))
        assertEquals(Nav.Guide("MINING"), open("/mining ? 99"))
        assertEquals(Nav.Guide("MINING"), open("/mining ? -1"))
        for (id in all) assertEquals(Nav.Skill(id), open("/" + id.lowercase(Locale.ENGLISH)), id)
    }

    @Test
    fun `namespaced, upper case and extra spaces behave like the command`() {
        assertEquals(Nav.Top(null, Nav.Overview), open("/mcmmo:mctop"))
        assertEquals(Nav.Guide("MINING"), open("/mcmmo:mining ?"))
        assertEquals(Nav.Top("MINING", Nav.Overview), open("/MCTOP  Mining "))
    }

    @Test
    fun `forms the menu has no screen for stay with mcMMO`() {
        for (line in listOf(
            "/mcrank Notch Jeb",
            "/mctop mining x",
            "/mctop mining 2.5",
            "/mctop mining 2 3",
            "/mctop salvage",
            "/mctop smelting",
            "/mctop salvage 2",
            "/mctop gibtsnicht",
            "/mctop gibtsnicht 2",
            "/mining ? x",
            "/mining ? 2 3",
            // mcMMO shows a guide page for any first word with a page; the menu takes only its "?"
            "/mining x 2",
            "/mining keep",
            "/mining x",
            "/mcmmo help",
            "/mcmmo ?",
            "/mcstats Notch",
        )) assertNull(open(line), line)
    }

    @Test
    fun `mcMMO's other commands stay with mcMMO`() {
        for (line in listOf(
            "/mcability", "/mcnotify", "/notify", "/party", "/party create x",
            "/ptp Notch", "/addxp Notch mining 10", "/mmoedit Notch mining 10",
        )) assertNull(open(line), line)
    }

    @Test
    fun `a command that isn't mcMMO's, or that the player may not run, stays`() {
        assertNull(open("/spawn"))
        assertNull(open("/stats", commands = commands - "stats"))
        assertNull(open("/mctop", commands = commands - "mctop"))
        assertNull(open("/mining", commands = commands - "mining"))
        assertNull(open("/"))
        assertNull(open("mctop"))
        for (line in listOf("/mctop", "/mctop mining", "/stats", "/mcmmo", "/mining", "/mining ?")) {
            assertNull(open(line, mayRun = { false }), line)
        }
        assertNull(open("/stats", mayRun = { it != "mcstats" }))
    }

    @Test
    fun `a skill command nothing runs, or a skill without a guide, stays`() {
        // Spears below 1.21.11: in mcMMO's plugin.yml, without an executor
        assertNull(open("/spears", Skills(withCommand = all - "SPEARS")))
        assertNull(open("/mining ?", Skills(withoutGuide = setOf("MINING"))))
        assertEquals(Nav.Skill("MINING"), open("/mining", Skills(withoutGuide = setOf("MINING"))))
    }

    @Test
    fun `with the menu off every line stays with mcMMO`() {
        for (line in listOf(
            "/mctop", "/mctop mining", "/mctop 2", "/mctop mining 2", "/mcrank", "/mcrank Notch", "/inspect Notch", "/mcmmo", "/mcstats", "/stats",
            "/mining", "/mining ?", "/mining ? 2",
        )) {
            assertNull(open(line, on = false), line)
        }
    }

    @Test
    fun `whether the menu is on is asked only for a line it would answer`() {
        var asked = false
        for (line in listOf("/spawn", "/mcrank Notch Jeb", "/inspect", "/mining ? x", "/mctop mining x")) {
            assertNull(Redirect.forMessage(line, commands::get, Skills(), everything) { asked = true; true }, line)
        }
        assertNull(Redirect.forMessage("/mctop", commands::get, Skills(), { false }) { asked = true; true })
        assertFalse(asked)
    }

    /**
     * mcMMO's PlayerListener.onPlayerCommandPreprocess (LOW), when the locale isn't en_US: the first word, if it is a
     * skill's `<Skill>.SkillName`, becomes the English command; the arguments are kept.
     */
    private fun mcmmoRewrite(message: String, override: Map<String, String> = emptyMap()): String {
        val names = HashMap<String, String>()
        for (id in all) {
            val key = "${capitalized(id)}.SkillName"
            val name = (override[key] ?: de.getProperty(key) ?: continue).lowercase(Locale.ENGLISH)
            names.putIfAbsent(name, id.lowercase(Locale.ENGLISH))
        }
        val command = message.substring(1).split(" ")[0]
        val replacement = names[command.lowercase(Locale.ENGLISH)] ?: return message
        return "/" + replacement + message.substring(1 + command.length)
    }

    @Test
    fun `a German skill command opens after mcMMO's rewrite`() {
        assertEquals("/mining ?", mcmmoRewrite("/bergbau ?"))
        assertEquals(Nav.Guide("MINING"), open(mcmmoRewrite("/bergbau ?")))
        assertEquals(Nav.Skill("MINING"), open(mcmmoRewrite("/Bergbau")))
        assertEquals(Nav.Skill("HERBALISM"), open(mcmmoRewrite("/kräuterkunde")))
        // The command is <Skill>.SkillName, not the name the menu shows (Overhaul.Name: Schwertkampf)
        assertEquals(Nav.Skill("SWORDS"), open(mcmmoRewrite("/schwert")))
        assertEquals(Nav.Guide("MINING"), open(mcmmoRewrite("/bergbau ? 2")))
        // Arguments the menu has no screen for still pass, rewritten or not
        assertNull(open(mcmmoRewrite("/bergbau ? x")))
    }

    @Test
    fun `a skill renamed in the locale override follows mcMMO's rewrite`() {
        val renamed = mapOf("Salvage.SkillName" to "Verwertung")
        assertEquals(Nav.Skill("SALVAGE"), open(mcmmoRewrite("/verwertung", renamed)))
        assertEquals(Nav.Guide("SALVAGE"), open(mcmmoRewrite("/Verwertung ?", renamed)))
    }

    @Test
    fun `a German name mcMMO didn't rewrite is no command`() {
        // en_US locale, or mcMMO's listener didn't run: /bergbau isn't registered, the server says so
        assertNull(open("/bergbau"))
    }

    @Test
    fun `with the party screens on, what shows the party opens them - every other party command stays mcMMO's`() {
        for (line in listOf("/party", "/party info", "/party help", "/party ?", "/PARTY INFO", "/mcmmo:party")) {
            assertEquals(PartyNav.Home(), open(line, party = true), line)
        }
        for (line in listOf(
            "/party create Bergwerk", "/party join Notch", "/party accept", "/party invite Notch", "/party quit", "/party info Notch",
            "/party alliance", "/ptp", "/ptp Notch", "/ptp accept",
        )) assertNull(open(line, party = true), line)
        assertNull(open("/party", party = false))
        assertNull(open("/party", party = true, mayRun = { it != "party" }))
    }

    @Test
    fun `a typed party invite names whom it invites, any other line nobody`() {
        val command = { label: String -> commands[label] }
        assertEquals("Notch", Redirect.typedInvite("/party invite Notch", command))
        assertEquals("not", Redirect.typedInvite("/mcmmo:PARTY INVITE not", command))
        for (line in listOf(
            "/party invite", "/party invite Notch extra", "/party invite  Notch", "/party join Notch", "/party", "/ptp Notch",
            "/plot invite Notch", "party invite Notch",
        )) assertNull(Redirect.typedInvite(line, command), line)
    }

    @Test
    fun `bare mmoxpbar opens Settings from mcMMO 2_3_000 on, every xprate stays with mcMMO`() {
        for (line in listOf("/xprate", "/xprate show", "/XPRATE SHOW", "/mcxprate", "/mcmmo:xprate show")) assertNull(open(line), line)
        for (line in listOf("/mmoxpbar", "/xpbarsettings", "/mcmmo:mmoxpbar")) assertEquals(Nav.Preferences(Nav.Overview), open(line), line)
    }

    @Test
    fun `every form that changes something stays with mcMMO`() {
        for (line in listOf("/xprate 2", "/xprate 2 true", "/xprate reset", "/xprate clear", "/xprate mining 3", "/xprate show mining",
            "/mmoxpbar disable", "/mmoxpbar reset", "/mmoxpbar hide mining", "/mcability", "/mcnotify")) {
            assertNull(open(line), line)
        }
    }

    @Test
    fun `on mcMMO 2_2 mmoxpbar stays with mcMMO, and only for those who may run it`() {
        assertNull(open("/mmoxpbar", from23 = false))
        assertNull(open("/mmoxpbar", mayRun = { it != "mmoxpbar" }))
        assertNull(open("/mmoxpbar", on = false))
    }
}
