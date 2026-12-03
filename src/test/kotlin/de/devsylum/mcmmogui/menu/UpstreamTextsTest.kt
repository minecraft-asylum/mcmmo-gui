package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.locale.LocaleLoader
import de.devsylum.mcmmogui.text.Guide
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Legacy
import java.util.Locale
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The texts of our pull requests on mcMMO (resources/upstream), against what LocaleLoader gives: a small table for the
 * rule, the bundled tables against the mcMMO the plugin compiles against (2.3.002, on the test classpath).
 */
class UpstreamTextsTest {

    /** LocaleLoader's own: & codes, [[NAMES]] and &#RRGGBB as § codes. */
    private val colors: (String) -> String = LocaleLoader::addColors

    private val table = mapOf(
        "en_US" to mapOf(
            "Guides.Mining.Section.0" to UpstreamTexts.Text("&3Old:\n&eStock text.", "&3New:\n&eOur text."),
            "Guides.Maces.Section.1" to UpstreamTexts.Text(null, "&3About Maces:\n&eAdded."),
        ),
        "de" to mapOf(
            "Commands.XPGain.Maces" to UpstreamTexts.Text("Attacking Monsters", "Monster angreifen"),
            "Maces.SubSkill.Crush.Name" to UpstreamTexts.Text("Crush", "Zermalmen"),
            "Guides.Mining.Section.0" to UpstreamTexts.Text("&3Alt:\n&eAlter Text.", "&3Neu:\n&eUnser Text."),
        ),
    )

    private val texts = UpstreamTexts(table::getValue, colors)

    private fun shown(locale: Locale, key: String, file: String) = texts.apply(locale, key, colors(file))

    @Test
    fun `mcMMO's stock text - ours`() {
        assertEquals("§3New:\n§eOur text.", shown(Locale.US, "Guides.Mining.Section.0", "&3Old:\n&eStock text."))
        assertEquals("§3Neu:\n§eUnser Text.", shown(Locale.GERMAN, "Guides.Mining.Section.0", "&3Alt:\n&eAlter Text."))
    }

    @Test
    fun `an admin's override - theirs`() {
        assertEquals("§3Old:\n§eOur server's text.", shown(Locale.US, "Guides.Mining.Section.0", "&3Old:\n&eOur server's text."))
        // An override that only recolours the stock text is theirs too
        assertEquals("§6Old:\n§eStock text.", shown(Locale.US, "Guides.Mining.Section.0", "&6Old:\n&eStock text."))
    }

    @Test
    fun `mcMMO changed the text itself - theirs`() {
        assertEquals("§3Old:\n§eA later mcMMO's text.", shown(Locale.US, "Guides.Mining.Section.0", "&3Old:\n&eA later mcMMO's text."))
        assertEquals("Mit Waffen angreifen", shown(Locale.GERMAN, "Commands.XPGain.Maces", "Mit Waffen angreifen"))
    }

    @Test
    fun `a key mcMMO has no text for - ours, until it has one`() {
        assertEquals("§3About Maces:\n§eAdded.", texts.apply(Locale.US, "Guides.Maces.Section.1", "!Guides.Maces.Section.1!"))
        assertEquals("§3About Maces:\n§eTheirs.", shown(Locale.US, "Guides.Maces.Section.1", "&3About Maces:\n&eTheirs."))
    }

    @Test
    fun `German mcMMO lacks - its English stock gives our German`() {
        assertEquals("Monster angreifen", shown(Locale.GERMAN, "Commands.XPGain.Maces", "Attacking Monsters"))
        assertEquals("Zermalmen", shown(Locale.GERMANY, "Maces.SubSkill.Crush.Name", "Crush"))
    }

    @Test
    fun `a German name mcMMO has is kept, and the bundled table has none of them`() {
        assertEquals("Bergung", shown(Locale.GERMAN, "Overhaul.Name.Salvage", "Bergung"))
        val names = UpstreamTexts.bundled("de").filterKeys(::isName)
        assertTrue(names.isNotEmpty())
        // Each name the table brings is one mcMMO 2.3.002 has no German for: its stock is the English it falls back to
        assertEquals(emptyList(), names.keys.filter { de.containsKey(it) }, "names mcMMO has in German")
        assertEquals(emptyList(), names.filter { (key, text) -> text.stock != en.getProperty(key) }.keys.toList())
        // And the English table brings no name in place of one mcMMO has
        assertEquals(emptyList(), UpstreamTexts.bundled("en_US").filterKeys(::isName).keys.filter { en.containsKey(it) })
    }

    @Test
    fun `other languages are untouched, even where mcMMO falls back to the English stock`() {
        for (locale in listOf(Locale.FRENCH, Locale.of("pt", "BR"), Locale.JAPAN, Locale.of("cy"))) {
            assertEquals("§3Old:\n§eStock text.", shown(locale, "Guides.Mining.Section.0", "&3Old:\n&eStock text."), "$locale")
            assertEquals("Attacking Monsters", shown(locale, "Commands.XPGain.Maces", "Attacking Monsters"), "$locale")
        }
        val bundled = UpstreamTexts(UpstreamTexts::bundled, colors)
        for ((key, text) in UpstreamTexts.bundled("en_US")) {
            val stock = text.stock?.let(colors) ?: "!$key!"
            assertEquals(stock, bundled.apply(Locale.FRENCH, key, stock), key)
        }
    }

    @Test
    fun `mcMMO 2_2 - none, from 2_3_000 the bundled tables`() {
        for (version in listOf("2.2.040", "2.2.054", "2.2.999")) assertNull(UpstreamTexts.forMcmmo(version, colors), version)
        for (version in listOf("2.3.000", "2.3.002", "2.4.000")) assertNotNull(UpstreamTexts.forMcmmo(version, colors), version)
        val key = UpstreamTexts.bundled("en_US").entries.first { it.value.stock != null }
        val stock = colors(key.value.stock!!)
        assertEquals(colors(key.value.ours), UpstreamTexts.forMcmmo("2.3.002", colors)!!.apply(Locale.US, key.key, stock))
    }

    @Test
    fun `the language follows the bundle mcMMO loaded`() {
        assertEquals("en_US", UpstreamTexts.language(Locale.US))
        assertEquals("en_US", UpstreamTexts.language(Locale.UK))
        assertEquals("de", UpstreamTexts.language(Locale.GERMAN))
        assertEquals("de", UpstreamTexts.language(Locale.GERMANY))
        assertNull(UpstreamTexts.language(Locale.of("nl")))
    }

    /**
     * Every stock text in the tables is what mcMMO 2.3.002 ships: its own, for German its English where it has no
     * German, or none at all. When the plugin moves to a release that shipped a pull request, this fails for its
     * keys: the tables are then due for removal (scripts/upstream-texts/README.md).
     */
    @Test
    fun `every stock text is what mcMMO 2_3_002 ships, and each applies there`() {
        val counts = sortedMapOf<String, Int>()
        val unread = sortedSetOf<String>()
        val bundled = UpstreamTexts(UpstreamTexts::bundled, colors)
        for ((language, locale) in listOf("en_US" to Locale.US, "de" to Locale.GERMAN)) {
            val own = if (language == "de") de else en
            val table = UpstreamTexts.bundled(language)
            assertTrue(table.isNotEmpty(), language)
            for ((key, text) in table) {
                val shipped = own.getProperty(key) ?: en.getProperty(key)
                assertEquals(shipped, text.stock, "$language $key")
                // What LocaleLoader.getString gives for it on a server without overrides
                val current = shipped?.let(colors) ?: "!$key!"
                assertEquals(colors(text.ours), bundled.apply(locale, key, current), "$language $key")
                if (read(key)) counts.merge("$language ${kind(key)}", 1) { a, b -> a + b } else unread += key
            }
        }
        println("Applied on mcMMO 2.3.002, by language and kind: $counts; keys of sub-skills 2.3.002 doesn't have: $unread")
        assertEquals(setOf("de description", "de guide", "de name", "en_US guide"), counts.keys)
    }

    @Test
    fun `the tables hold only keys the menus show`() {
        for (language in UpstreamTexts.LANGUAGES) {
            for (key in UpstreamTexts.bundled(language).keys) assertNotNull(kind(key), "$language $key")
        }
    }

    /** As LocaleTest checks mcMMO's own: each section reads as paragraphs, no colour codes left, nothing empty. */
    @Test
    fun `every guide section of ours reads as paragraphs without colour codes`() {
        for (language in UpstreamTexts.LANGUAGES) {
            val guides = UpstreamTexts.bundled(language).filterKeys { it.startsWith("Guides.") }
            assertTrue(guides.size > 50, "$language: ${guides.size}")
            for ((key, text) in guides) {
                val blocks = Guide.blocks(colors(text.ours))
                assertTrue(blocks.isNotEmpty(), "$language $key")
                assertTrue(blocks.none { '§' in it.text || it.text.isBlank() }, "$language $key: $blocks")
                assertTrue(blocks.first().heading, "$language $key starts with a heading: $blocks")
            }
        }
    }

    /** A skill's guide pages, ours where they apply, run on from section 0 as McmmoSource.guideSections reads them. */
    @Test
    fun `with ours every skill's guide runs on without a gap`() {
        val bundled = UpstreamTexts(UpstreamTexts::bundled, colors)
        for ((language, locale) in listOf("en_US" to Locale.US, "de" to Locale.GERMAN)) {
            val own = if (language == "de") de else en
            val skills = UpstreamTexts.bundled(language).keys.filter { it.startsWith("Guides.") }.map { it.split('.')[1] }.toSet()
            for (skill in skills) {
                val sections = (0 until 10).map { i ->
                    val key = "Guides.$skill.Section.$i"
                    bundled.apply(locale, key, (own.getProperty(key) ?: en.getProperty(key))?.let(colors) ?: "!$key!")
                }
                val shown = sections.takeWhile { !it.startsWith("!") }
                assertTrue(shown.isNotEmpty(), "$language $skill")
                assertTrue(sections.drop(shown.size).all { it.startsWith("!") }, "$language $skill has a gap after section ${shown.size - 1}")
            }
        }
    }

    /**
     * LocaleTest's check of mcMMO's own names. Two of the German pull request's names are longer: on a button they
     * scroll, as any label too long for it. Listed here so that a shorter name in the pull request shows up as a change.
     */
    @Test
    fun `every German skill name of ours fits a grid button with a four-digit level, as mcMMO's own, but two`() {
        val names = UpstreamTexts.bundled("de").filterKeys { it.startsWith("Overhaul.Name.") }
        assertTrue(names.isNotEmpty())
        val tooLong = names.filter { (_, text) ->
            !LabelWidth.fits(LabelWidth.of(Legacy.strip(colors(text.ours)) + " 1.000"), Screens.GRID_BUTTON_WIDTH)
        }.mapValues { (_, text) -> text.ours }
        assertEquals(mapOf("Overhaul.Name.Crossbows" to "Armbrustschießen", "Overhaul.Name.Maces" to "Streitkolbenkampf"), tooLong)
    }

    private companion object {
        private fun locale(name: String): Properties = Properties().apply {
            checkNotNull(UpstreamTextsTest::class.java.getResourceAsStream("/com/gmail/nossr50/locale/locale_$name.properties")) { name }
                .reader(Charsets.UTF_8).use { load(it) }
        }

        val de = locale("de")
        val en = locale("en_US")

        /** mcMMO 2.3.002's sub-skills' locale keys (SubSkillType.getLocaleKeyRoot): ARCHERY_ARROW_RETRIEVAL → Archery.SubSkill.ArrowRetrieval. */
        private val subSkills: Set<String> = Class.forName("com.gmail.nossr50.datatypes.skills.SubSkillType", false, UpstreamTextsTest::class.java.classLoader)
            .fields.filter { it.isEnumConstant }.map { field ->
                val words = field.name.split('_').map { it.lowercase().replaceFirstChar(Char::uppercaseChar) }
                words.first() + ".SubSkill." + words.drop(1).joinToString("")
            }.toSet()

        /** Whether the menus read [key] on mcMMO 2.3.002: a sub-skill's only where it has the sub-skill. */
        fun read(key: String): Boolean = ".SubSkill." !in key || key.substringBeforeLast('.') in subSkills

        fun isName(key: String) = key.startsWith("Overhaul.Name.") || (".SubSkill." in key && key.endsWith(".Name"))

        /** The kinds scripts/upstream-texts takes; null for any other key. */
        fun kind(key: String): String? = when {
            key.matches(Regex("Guides\\.[A-Z][a-z]+\\.Section\\.\\d+")) -> "guide"
            key.matches(Regex("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Description")) || key.matches(Regex("Commands\\.XPGain\\.[A-Z][a-z]+")) -> "description"
            key.matches(Regex("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Name")) || key.matches(Regex("Overhaul\\.Name\\.[A-Z][a-z]+")) -> "name"
            else -> null
        }
    }
}
