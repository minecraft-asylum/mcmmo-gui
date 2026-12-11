package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.locale.LocaleLoader
import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.text.Guide
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Legacy
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Against the locales mcMMO 2.3.002 ships: German (General.Locale: de_DE), whose words are longest, and English. */
class LocaleTest {

    @kotlin.test.BeforeTest
    fun german() {
        Texts.current = Texts.load(java.util.Locale.GERMANY)
    }

    @kotlin.test.AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    companion object {
        private fun locale(name: String): Properties = Properties().apply {
            checkNotNull(LocaleTest::class.java.getResourceAsStream("/com/gmail/nossr50/locale/locale_$name.properties")) { "mcMMO's locale_$name is not on the test classpath" }
                .reader(Charsets.UTF_8).use { load(it) }
        }

        private val de = locale("de")
        private val en = locale("en_US")

        /** What LocaleLoader makes of a line: & codes as § codes; a key the German locale lacks from en_US, as LocaleLoader. */
        fun get(key: String): String? = (de.getProperty(key) ?: en.getProperty(key))?.let(::codes)

        private fun codes(line: String) = line.replace(Regex("&([0-9a-fk-orA-FK-OR])"), "§$1")

        val germanWords: Words by lazy { Words.read { checkNotNull(get(it)) { it } } }

        /** For McmmoText: LocaleLoader.getString on a German server, "!Key!" where mcMMO has none. */
        val germanMcmmo: (String, Array<out Any>) -> String = { key, args ->
            val line = get(key) ?: "!$key!"
            java.text.MessageFormat(line.replace("'", "''"), java.util.Locale.US).format(args)
        }

        val englishWords: Words by lazy { Words.read { checkNotNull(en.getProperty(it)?.let(::codes)) { it } } }
    }

    private val skills = listOf(
        "Acrobatics", "Alchemy", "Archery", "Axes", "Crossbows", "Excavation", "Fishing", "Herbalism", "Maces", "Mining",
        "Repair", "Salvage", "Smelting", "Spears", "Swords", "Taming", "Tridents", "Unarmed", "Woodcutting",
    )

    @Test
    fun `every guide section reads as paragraphs without colour codes`() {
        var sections = 0
        for (skill in skills) {
            for (i in 0 until 10) {
                val section = get("Guides.$skill.Section.$i") ?: break
                sections++
                val blocks = Guide.blocks(section)
                assertTrue(blocks.isNotEmpty(), "$skill $i")
                assertTrue(blocks.none { '§' in it.text || it.text.isBlank() }, "$skill $i: $blocks")
            }
        }
        assertTrue(sections > 50, "only $sections sections")
    }

    /**
     * Each skill's tile, as the overview shows it on mcMMO 2.3.002 in every language: mcMMO's name, ours where mcMMO
     * has none (UpstreamTexts), the locale's tile name where it sets one (menu.tile-name). Every one fits with a
     * three-digit level but those in [scrollFromLevel1]; from level 1,000 those in [scrollFromLevel1000] scroll. None
     * of them has a natural shorter form, and a tile name would replace the name at every level, so they are left to
     * scroll rather than forced.
     */
    @Test
    fun `every skill name fits its tile with a three-digit level, in every language`() {
        val upstream = UpstreamTexts(UpstreamTexts::bundled, LocaleLoader::addColors)
        // By language, the tiles that scroll at a level: 999 and 1,000 as the locale writes them
        val scrolls = listOf(999, 1000).associateWith { sortedMapOf<String, Set<String>>() }
        for (name in Texts.BUNDLED) {
            val locale = Texts.parse(name)
            Texts.current = Texts.load(locale)
            val mcmmo = locale(name)
            for (skill in skills) {
                val key = "Overhaul.Name.$skill"
                val tile = Screens.tileName(Legacy.strip(upstream.apply(locale, key, LocaleLoader.addColors(mcmmo.getProperty(key) ?: en.getProperty(key)))))
                for ((level, scrolling) in scrolls) {
                    val label = tile + " " + Format.number(level)
                    if (!LabelWidth.fits(LabelWidth.of(label), Screens.OVERVIEW_BUTTON_WIDTH)) scrolling[name] = scrolling[name].orEmpty() + tile
                }
            }
        }
        assertEquals<Map<String, Set<String>>>(scrollFromLevel1, scrolls.getValue(999), "at level 999")
        assertEquals<Map<String, Set<String>>>(scrollFromLevel1000, scrolls.getValue(1000), "at level 1,000")
    }

    /** By language, the tiles that scroll at any level: mcMMO's name, too long for a tile, with no natural shorter form. */
    private val scrollFromLevel1: Map<String, Set<String>> = sortedMapOf(
        // Salvage: "Bontás" or "Hasznosítás" would read as something else
        "hu_HU" to setOf("Újrahasznosítás"),
    )

    /**
     * By language, the tiles that scroll from level 1,000 on: mcMMO's own names but the lt_LT three (already its tile
     * names), none with a shorter form players would know. German has tile names for all of its (locale_de).
     */
    private val scrollFromLevel1000: Map<String, Set<String>> = sortedMapOf(
        "es" to setOf("Herboristería", "Recuperación", "Domesticación"),
        "fr" to setOf("Herboristerie", "Récupération", "Apprivoisement", "Bûcheronnage"),
        "hu_HU" to setOf("Újrahasznosítás"),
        "it" to setOf("Domesticazione"),
        "lt_LT" to setOf("Lankininkystė", "Prijaukinimas", "Beginklė kova"),
        "pl" to setOf("Niezręczność"),
        "pt_BR" to setOf("Adestramento"),
        "ru" to setOf("Травничество", "Лесорубство"),
    )

    @Test
    fun `the places of a player come out clean`() {
        assertTrue(Legacy.strip(get("Commands.mcrank.Unranked")!!).trim() == "Ohne Rang")
        assertTrue(Legacy.strip(get("Commands.DoesNotExist")!!).trim() == "Spieler in Datenbank nicht vorhanden!")
    }

    @Test
    fun `mcMMO's refusals come out clean`() {
        fun clean(key: String, arg: String = "Notch") = Legacy.strip(get(key)!!.replace("{0}", arg)).trim()
        assertTrue(clean("Inspect.Offline") == "Du hast nicht die Rechte um Offline-Spieler zu inspizieren!")
        assertTrue(clean("Inspect.TooFar") == "Du bist zu weit entfernt um den Spieler zu inspizieren!")
        assertTrue(clean("mcMMO.NoPermission") == "Unzureichende Berechtigungen.")
        assertTrue(clean("Commands.NotLoaded") == "Spielerprofil wurde noch nicht geladen.")
    }

    @Test
    fun `mcMMO's name for a locked ability is the hidden placeholder`() {
        assertTrue(Legacy.strip(get("JSON.Hover.Mystery")!!).trim() == Screens.HIDDEN)
    }

    @Test
    fun `the frame's words come out clean, in German and in English`() {
        fun check(words: Words, expected: List<String>) = kotlin.test.assertEquals(
            expected,
            listOf(
                words.noPermission, words.wiki, words.rank(2, 5), words.nextRank(250), words.levelRequirement(350),
            ),
        )
        check(
            germanWords,
            listOf(
                "Unzureichende Berechtigungen.", "Lese über diesen Skill im Wiki!", "Rang: 2/5", "Nächstes Upgrade bei Level 250",
                "Level-Voraussetzung: 350",
            ),
        )
        check(
            englishWords,
            listOf(
                "Insufficient permissions.", "View this skill on the wiki!", "Rank: 2/5", "Next upgrade at level 250",
                "Level Requirement: 350",
            ),
        )
    }

    @Test
    fun `the leaderboard and guide buttons fit with their icon`() {
        for (locale in listOf(java.util.Locale.GERMANY, java.util.Locale.US)) {
            Texts.current = Texts.load(locale)
            for (label in listOf(Screens.LEADERBOARD, Screens.GUIDE)) {
                assertTrue(LabelWidth.fits(LabelWidth.ICON + LabelWidth.of(label + Screens.MORE), Screens.GRID_BUTTON_WIDTH), label)
            }
        }
    }

    /** PartySource.featureName reads these through McmmoText: German servers get German names. */
    @Test
    fun `mcMMO's German locale names the party features`() {
        fun name(key: String) = Legacy.strip(get("Party.Feature.$key")!!).trim()
        kotlin.test.assertEquals(
            listOf("Gruppenchat", "Gruppenteleport", "Bündnisse", "Erfahrungsteilung"),
            listOf("Chat", "Teleport", "Alliance", "XpShare").map(::name),
        )
    }

    @Test
    fun `mcMMO's console refusal comes out clean`() {
        assertTrue(Legacy.strip(get("Commands.NoConsole")!!).trim() == "Dieser Befehl kann nicht aus der Konsole verwendet werden.")
    }

    /**
     * Every party button label, at the width it gets, with the arrow, icon, count or example name it is shown with. A
     * screen's title doubles as its form's button and as the tile that leads there.
     */
    private val partyLabels: List<Triple<String, Int, (String) -> String>> = buildList {
        fun add(key: String, width: Int, show: (String) -> String = { it }) = add(Triple(key, width, show))
        val more = { s: String -> s + Screens.MORE }
        for (key in listOf("party.chat.off", "party.chat.on", "party.accept", "party.decline", "party.later")) add(key, 110)
        for (key in listOf("party.invite", "party.title.find", "party.teleport", "party.settings", "party.your-party")) add(key, 110, more)
        // The overview's Party tile on Bedrock
        add("party.link.none", Screens.OVERVIEW_BUTTON_WIDTH, more)
        add("party.members.all", 110) { more(it.replace("{0}", "12")) }
        // Buttons that lead to another screen, a text field's included: the arrow, no icon
        for (key in listOf("party.create", "party.rename", "menu.title.skills", "party.access.password")) add(key, 150, more)
        add("party.access.password", 150) { "✔ " + more(it) }
        add("party.title.open", 150) { more("$it (12)") }
        for (key in listOf(
            "party.title.open", "party.join.short", "party.decline", "party.title.find", "party.title.password", "party.xp-share.on",
            "party.xp-share.off", "party.leave",
            "party.disband", "party.make-leader", "party.remove", "party.teleport", "party.end-alliance", "party.later", "party.your-party",
        )) add(key, 150)
        for (key in listOf("party.choose-leader", "party.alliance", "party.alliance.offer", "party.your-party")) add(key, 150, more)
        for (key in listOf("party.access.invite-only", "party.access.anyone")) add(key, 150) { "✔ $it" }
        // The frame's own words: « Back as narrow as a tile, Done and Cancel at 150 px. The page words are links on Java
        // and Bedrock buttons, neither measured
        add("menu.back", Screens.OVERVIEW_BUTTON_WIDTH) { "« $it" }
        for (key in listOf("menu.done", "menu.cancel")) add(key, 150)
    }

    @Test
    fun `every party button label fits its button, in every bundled language`() {
        val failures = mutableListOf<String>()
        for (name in Texts.BUNDLED) {
            val texts = Properties().apply {
                checkNotNull(LocaleTest::class.java.getResourceAsStream("/locales/locale_$name.properties")) { name }.reader(Charsets.UTF_8).use { load(it) }
            }
            fun check(label: String, width: Int) {
                if (!LabelWidth.fits(LabelWidth.of(label), width)) failures += "$name: \"$label\" ${LabelWidth.of(label)} px > ${width - 4}"
            }
            for ((key, width, show) in partyLabels) check(show(checkNotNull(texts.getProperty(key)) { "$name $key" }), width)
            for (access in listOf("invite-only", "anyone", "password")) {
                check(texts.getProperty("party.who-can-join").replace("{0}", texts.getProperty("party.access.$access")) + Screens.MORE, 150)
            }
            // "Teleports to me: Ask me", in each of its three states
            for (mode in listOf("off", "ask", "on")) {
                check(texts.getProperty("party.ptp.label").replace("{0}", texts.getProperty("party.ptp.$mode")), 150)
            }
            // Joining from the confirmation, where the name doesn't make it too long; "Join" alone otherwise
            check(texts.getProperty("party.join.short"), 150)
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    /**
     * Settings keeps its height: the status line is one line, the note as each green line that replaces it, in every
     * bundled language (with the hourly reminder where it is added). Each switch's label fits its 150 px button,
     * whichever its state.
     */
    @Test
    fun `Settings - every label fits its button, the note and every green line one body line`() {
        val on = Switches(abilities = true, notifications = true, sound = true, xpBars = true, reminder = true)
        val off = Switches(abilities = false, notifications = false, sound = false, xpBars = false, reminder = true)
        val actions = listOf(Action.Abilities, Action.Notifications, Action.LevelUpSound, Action.XpBars(on = true))
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            for (state in listOf(on, off)) {
                for (button in Extras.preferences(state, bedrock = false, Clicks { net.kyori.adventure.key.Key.key("t", "t") }, Nav.Overview).buttons) {
                    val label = Legacy.strip(plain(button.label))
                    assertTrue(LabelWidth.fits(LabelWidth.of(label), Screens.BUTTON_WIDTH), "$name: $label, ${LabelWidth.of(label)} px")
                }
                for (action in actions) {
                    val line = Extras.feedback(action, state)!!
                    assertTrue(Extras.fitsOneLine(line), "$name: $line, ${LabelWidth.of(line)} px")
                }
            }
            for (line in listOf(Texts.current.get("menu.preferences.note"), Extras.refused())) {
                assertTrue(Extras.fitsOneLine(line), "$name: $line, ${LabelWidth.of(line)} px")
            }
        }
    }

    @Test
    fun `the treasure buttons fit with their icon, in German and in English`() {
        for (locale in listOf(java.util.Locale.GERMANY, java.util.Locale.US)) {
            Texts.current = Texts.load(locale)
            val shake = Legacy.strip(get("Fishing.SubSkill.Shake.Name")!!)
            for ((kind, label) in listOf(TreasureKind.FISHING to "", TreasureKind.SHAKE to shake, TreasureKind.SHAKE to "Shake")) {
                val text = Extras.treasureLabel(kind, label)
                assertTrue(LabelWidth.fits(LabelWidth.ICON + LabelWidth.of(text), Screens.BUTTON_WIDTH), text)
            }
        }
    }

    private fun plain(c: net.kyori.adventure.text.Component): String = buildString {
        fun walk(x: net.kyori.adventure.text.Component) {
            if (x is net.kyori.adventure.text.TextComponent) append(x.content())
            x.children().forEach(::walk)
        }
        walk(c)
    }

    @Test
    fun `the frame's own words fit, in every bundled language`() {
        val failures = mutableListOf<String>()
        for (name in Texts.BUNDLED) {
            val texts = Properties().apply {
                checkNotNull(LocaleTest::class.java.getResourceAsStream("/locales/locale_$name.properties")) { name }.reader(Charsets.UTF_8).use { load(it) }
            }
            fun word(key: String): String = checkNotNull(texts.getProperty(key)?.takeIf { it.isNotBlank() }) { "$name $key" }
            fun check(label: String, width: Int) {
                if (!LabelWidth.fits(LabelWidth.of(label), width)) failures += "$name: \"$label\" ${LabelWidth.of(label)} px > ${width - 4}"
            }
            check("« " + word("menu.back"), Screens.OVERVIEW_BUTTON_WIDTH)
            for (key in listOf("menu.done", "menu.cancel")) check(word(key), Screens.BUTTON_WIDTH)
            for (key in listOf("menu.page.previous", "menu.page.next")) word(key)
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
