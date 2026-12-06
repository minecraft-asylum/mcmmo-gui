package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.text.Guide
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Legacy
import java.util.Properties
import kotlin.test.Test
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
     * A three-digit level: at 1.000 and above, Bogenschießen, Kräuterkunde and Schwertkampf scroll on their tile, as
     * mcMMO names them; a shorter tile name for them would go in locale_de.properties (menu.tile-name).
     */
    @Test
    fun `every German skill name fits its tile with a three-digit level`() {
        for (skill in skills) {
            val label = Screens.tileName(Legacy.strip(get("Overhaul.Name.$skill") ?: continue)) + " 999"
            assertTrue(LabelWidth.fits(LabelWidth.of(label), Screens.OVERVIEW_BUTTON_WIDTH), "$label: ${LabelWidth.of(label)} px")
        }
    }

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

    @Test
    fun `mcMMO's console refusal comes out clean`() {
        assertTrue(Legacy.strip(get("Commands.NoConsole")!!).trim() == "Dieser Befehl kann nicht aus der Konsole verwendet werden.")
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
}
