package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.locale.LocaleLoader
import de.devsylum.mcmmogui.text.Guide
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Legacy
import de.devsylum.mcmmogui.text.Texts
import java.util.Locale
import java.util.Properties
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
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
            "Guides.Mining.Section.1" to UpstreamTexts.Text("&3More:\n&eStock more.", "&3More:\n&eOur more."),
            "Guides.Maces.Section.0" to UpstreamTexts.Text("&3About Maces:\n&eStock.", "&3About Maces:\n&eOurs."),
            "Guides.Maces.Section.1" to UpstreamTexts.Text(null, "&3Crushing:\n&eAdded."),
        ),
        "de" to mapOf(
            "Commands.XPGain.Maces" to UpstreamTexts.Text("Attacking Monsters", "Monster angreifen"),
            "Maces.SubSkill.Crush.Name" to UpstreamTexts.Text("Crush", "Zermalmen"),
            "Maces.SubSkill.Crush.Stat" to UpstreamTexts.Text("Crush Damage", "Zermalmen Schaden"),
            "Maces.SubSkill.Cripple.Stat" to UpstreamTexts.Text("Cripple Chance", "Lähmen Chance"),
            "Maces.SubSkill.Cripple.Stat.Extra" to UpstreamTexts.Text(
                "[[DARK_AQUA]]Cripple Duration: &e{0}s&a vs Players, &e{1}s&a vs Mobs.",
                "&3Lähmen Dauer: &e{0}s&a gegen Spieler, &e{1}s&a gegen Monster.",
            ),
            "Crossbows.SubSkill.TrickShot.Stat" to UpstreamTexts.Text("Trick Shot Max Bounces", "Trickschuss Abpraller"),
            "Crossbows.SubSkill.TrickShot.Stat.Extra" to UpstreamTexts.Text("Trick Shot Max Bounces: &a{0}", "Trickschuss Abpraller: &a{0}"),
            "Guides.Mining.Section.0" to UpstreamTexts.Text("&3Alt:\n&eAlter Text.", "&3Neu:\n&eUnser Text."),
        ),
    )

    private val texts = UpstreamTexts({ table[it].orEmpty() }, colors)

    private fun shown(locale: Locale, key: String, file: String) = texts.apply(locale, key, colors(file))

    /** LocaleLoader.getString as a server with [file]'s texts (as the file writes them) gives them: `!key!` for one it lacks. */
    private fun loader(file: Map<String, String?>): (String) -> String = { key -> file[key]?.let(colors) ?: "!$key!" }

    /**
     * McmmoLocale over [texts], with [read] as LocaleLoader.getString in [locale] and [keys] as its LocaleKeys (none: every
     * key is asked). A warning fails the test, so a table that throws isn't hidden behind McmmoLocale's fallback.
     */
    private fun mcmmoLocale(texts: UpstreamTexts, locale: Locale, read: (String) -> String, keys: LocaleKeys? = null) =
        McmmoLocale(texts, { keys }, { key, _ -> read(key) }, { locale }, strict)

    /** The guide's sections as McmmoLocale.guideSections reads them, with ours where they apply. */
    private fun guide(texts: UpstreamTexts, locale: Locale, skill: String, read: (String) -> String): List<String> =
        mcmmoLocale(texts, locale, read).guideSections(skill)

    private val stockMining = mapOf("Guides.Mining.Section.0" to "&3Old:\n&eStock text.", "Guides.Mining.Section.1" to "&3More:\n&eStock more.")
    private val stockMaces = mapOf("Guides.Maces.Section.0" to "&3About Maces:\n&eStock.")

    @Test
    fun `mcMMO's stock text - ours`() {
        assertEquals(listOf("§3New:\n§eOur text.", "§3More:\n§eOur more."), guide(texts, Locale.US, "Mining", loader(stockMining)))
        assertEquals(listOf("§3Neu:\n§eUnser Text."), guide(texts, Locale.GERMAN, "Mining", loader(mapOf("Guides.Mining.Section.0" to "&3Alt:\n&eAlter Text."))))
    }

    @Test
    fun `an admin's override - theirs`() {
        assertEquals("§3Mehr Text", shown(Locale.GERMAN, "Commands.XPGain.Maces", "&3Mehr Text"))
        // An override that only recolours the stock text is theirs too
        assertEquals("§6Attacking Monsters", shown(Locale.GERMAN, "Commands.XPGain.Maces", "&6Attacking Monsters"))
    }

    @Test
    fun `an admin's override of one section keeps the whole guide theirs`() {
        // A guide we replace: their section 0 and mcMMO's section 1, none of ours between them
        val overridden = stockMining + ("Guides.Mining.Section.0" to "&3Old:\n&eOur server's text.")
        assertEquals(listOf("§3Old:\n§eOur server's text.", "§3More:\n§eStock more."), guide(texts, Locale.US, "Mining", loader(overridden)))
        // Only recoloured
        val recoloured = stockMining + ("Guides.Mining.Section.1" to "&6More:\n&eStock more.")
        assertEquals(listOf("§3Old:\n§eStock text.", "§6More:\n§eStock more."), guide(texts, Locale.US, "Mining", loader(recoloured)))
        // A guide we extend: their section 0, and not our section 1 written to follow ours
        val extended = mapOf("Guides.Maces.Section.0" to "&3About Maces:\n&eOur server's.")
        assertEquals(listOf("§3About Maces:\n§eOur server's."), guide(texts, Locale.US, "Maces", loader(extended)))
        // Or a section of their own where we add one
        val added = stockMaces + ("Guides.Maces.Section.1" to "&3Ours:\n&eOur server's.")
        assertEquals(listOf("§3About Maces:\n§eStock.", "§3Ours:\n§eOur server's."), guide(texts, Locale.US, "Maces", loader(added)))
    }

    @Test
    fun `mcMMO changed the text itself - theirs`() {
        val shipped = stockMining + ("Guides.Mining.Section.0" to "&3Old:\n&eA later mcMMO's text.")
        assertEquals(listOf("§3Old:\n§eA later mcMMO's text.", "§3More:\n§eStock more."), guide(texts, Locale.US, "Mining", loader(shipped)))
        assertEquals("Mit Waffen angreifen", shown(Locale.GERMAN, "Commands.XPGain.Maces", "Mit Waffen angreifen"))
        // A later mcMMO that ships fewer sections than ours: none of ours appended to its guide
        val shorter = mapOf("Guides.Maces.Section.0" to "&3About Maces:\n&eShipped.")
        assertEquals(listOf("§3About Maces:\n§eShipped."), guide(texts, Locale.US, "Maces", loader(shorter)))
    }

    @Test
    fun `a section mcMMO has no text for - ours, until it has one`() {
        assertEquals(listOf("§3About Maces:\n§eOurs.", "§3Crushing:\n§eAdded."), guide(texts, Locale.US, "Maces", loader(stockMaces)))
        val shipped = stockMaces + ("Guides.Maces.Section.1" to "&3Crushing:\n&eTheirs.")
        assertEquals(listOf("§3About Maces:\n§eStock.", "§3Crushing:\n§eTheirs."), guide(texts, Locale.US, "Maces", loader(shipped)))
    }

    @Test
    fun `German mcMMO lacks - its English stock gives our German`() {
        assertEquals("Monster angreifen", shown(Locale.GERMAN, "Commands.XPGain.Maces", "Attacking Monsters"))
        assertEquals("Zermalmen", shown(Locale.GERMANY, "Maces.SubSkill.Crush.Name", "Crush"))
    }

    private val stockStats = mapOf(
        "Maces.SubSkill.Crush.Stat" to "Crush Damage",
        "Maces.SubSkill.Cripple.Stat" to "Cripple Chance",
        "Maces.SubSkill.Cripple.Stat.Extra" to "[[DARK_AQUA]]Cripple Duration: &e{0}s&a vs Players, &e{1}s&a vs Mobs.",
        "Crossbows.SubSkill.TrickShot.Stat" to "Trick Shot Max Bounces",
        "Crossbows.SubSkill.TrickShot.Stat.Extra" to "Trick Shot Max Bounces: &a{0}",
    )

    /** As SkillCommand.getStatMessage writes them: the label into `&3{0}: &a{1}`, a whole line into `&3{0}`. */
    private val maces = listOf(
        "§3Crush Damage: §a4.5",
        "§3Cripple Chance: §a12.50%§7 (Lucky: 16.67%)",
        "§3§3Cripple Duration: §e2s§a vs Players, §e4s§a vs Mobs.",
        "§3Limit Break Max DMG: §a3",
    )

    @Test
    fun `stat labels and lines mcMMO shows stock - ours, with its values`() {
        assertEquals(
            listOf(
                "§3Zermalmen Schaden: §a4.5",
                "§3Lähmen Chance: §a12.50%§7 (Lucky: 16.67%)",
                "§3§3Lähmen Dauer: §e2s§a gegen Spieler, §e4s§a gegen Monster.",
                "§3Limit Break Max DMG: §a3",
            ),
            texts.stats(Locale.GERMAN, "Maces", maces, loader(stockStats)),
        )
        // A line that ends in a value takes the rest of the line with it; the label alone fits the same line
        assertEquals(listOf("§3Trickschuss Abpraller: §a3§7 (+1)"), texts.stats(Locale.GERMAN, "Crossbows", listOf("§3Trick Shot Max Bounces: §a3§7 (+1)"), loader(stockStats)))
    }

    @Test
    fun `stat lines - theirs where overridden, untouched for other skills and languages`() {
        val recoloured = stockStats + ("Maces.SubSkill.Cripple.Stat.Extra" to "&bCripple Duration: &e{0}s&a vs Players, &e{1}s&a vs Mobs.")
        assertEquals(maces[2], texts.stats(Locale.GERMAN, "Maces", maces, loader(recoloured))[2])
        // mcMMO would write the admin's label into the line; ours isn't put in its place either way
        val wucht = listOf("§3Wucht: §a4.5", maces[0])
        assertEquals(wucht, texts.stats(Locale.GERMAN, "Maces", wucht, loader(stockStats + ("Maces.SubSkill.Crush.Stat" to "Wucht"))))
        assertEquals(maces, texts.stats(Locale.of("nl"), "Maces", maces, loader(stockStats)))
        assertEquals(maces, texts.stats(Locale.GERMAN, "Swords", maces, loader(stockStats)))
        // Only at the start of a line, and only a whole label
        val elsewhere = listOf("§3Bonus: §aCrush Damage", "§3Crush Damage Bonus: §a1")
        assertEquals(elsewhere, texts.stats(Locale.GERMAN, "Maces", elsewhere, loader(stockStats)))
    }

    @Test
    fun `a name or stat label mcMMO has in the language is kept, and the bundled tables have none of them`() {
        assertEquals("Bergung", shown(Locale.GERMAN, "Overhaul.Name.Salvage", "Bergung"))
        assertTrue(UpstreamTexts.bundled("de").keys.let { keys -> keys.any(::isName) && keys.any { kind(it) == "stat" } })
        // The one exception: de replaces a broken German line of mcMMO's (its {2} shows as it is, the values sit wrong)
        val broken = mapOf("de" to listOf("Swords.SubSkill.Rupture.Stat.Extra"))
        for (language in UpstreamTexts.LANGUAGES - "en_US") {
            val labels = UpstreamTexts.bundled(language).filterKeys { isName(it) || kind(it) == "stat" }
            // Each one a table brings is one mcMMO 2.3.002 has no text of the language for (none, or its English as it
            // stands): its stock is the English it shows
            val translated = labels.keys.filter { key -> own.getValue(language).getProperty(key).let { it != null && it != en.getProperty(key) } }
            val expected = broken[language].orEmpty()
            assertEquals(expected, translated, "names mcMMO has in $language")
            assertEquals(expected, labels.filter { (key, text) -> text.stock != en.getProperty(key) }.keys.toList(), language)
        }
        // And the English table brings none in place of one mcMMO has
        assertEquals(emptyList(), UpstreamTexts.bundled("en_US").filterKeys { isName(it) || kind(it) == "stat" }.keys.filter { en.containsKey(it) })
    }

    /** Languages without a table: the others weren't done; pt, ja, hu and zh are not mcMMO's bundles. */
    private val untouched = listOf(Locale.of("nl"), Locale.of("cy"), Locale.CHINESE, Locale.of("pt"), Locale.of("pt", "PT"), Locale.JAPANESE, Locale.of("hu"))

    @Test
    fun `languages without a table are untouched, even where mcMMO falls back to the English stock`() {
        for (locale in untouched) {
            assertEquals(listOf("§3Old:\n§eStock text.", "§3More:\n§eStock more."), guide(texts, locale, "Mining", loader(stockMining)), "$locale")
            assertEquals("Attacking Monsters", shown(locale, "Commands.XPGain.Maces", "Attacking Monsters"), "$locale")
            assertEquals(maces, texts.stats(locale, "Maces", maces, loader(stockStats)), "$locale")
        }
        val bundled = UpstreamTexts(UpstreamTexts::bundled, colors)
        val english = UpstreamTexts.bundled("en_US")
        for (locale in untouched) {
            assertNull(UpstreamTexts.language(locale), "$locale")
            for (skill in english.keys.filter { it.startsWith("Guides.") }.map { it.split('.')[1] }.toSet()) {
                assertEquals(emptyMap(), bundled.guide(locale, skill) { key -> english[key]?.stock?.let(colors) ?: "!$key!" }, "$locale $skill")
            }
        }
    }

    @Test
    fun `mcMMO 2_2 - none, from 2_3_000 the bundled tables`() {
        for (version in listOf("2.2.040", "2.2.054", "2.2.999")) assertNull(UpstreamTexts.forMcmmo(version, colors), version)
        for (version in listOf("2.3.000", "2.3.002", "2.4.000")) assertNotNull(UpstreamTexts.forMcmmo(version, colors), version)
        val guide = UpstreamTexts.forMcmmo("2.3.002", colors)!!.guide(Locale.US, "Mining") { key -> en.getProperty(key)?.let(colors) ?: "!$key!" }
        assertEquals(colors(UpstreamTexts.bundled("en_US").getValue("Guides.Mining.Section.0").ours), guide["Guides.Mining.Section.0"])
    }

    @Test
    fun `the language follows the bundle mcMMO loaded`() {
        assertEquals("en_US", UpstreamTexts.language(Locale.US))
        assertEquals("en_US", UpstreamTexts.language(Locale.UK))
        assertEquals("de", UpstreamTexts.language(Locale.GERMAN))
        assertEquals("de", UpstreamTexts.language(Locale.GERMANY))
        assertEquals("zh_CN", UpstreamTexts.language(Locale.SIMPLIFIED_CHINESE))
        assertEquals("zh_TW", UpstreamTexts.language(Locale.TRADITIONAL_CHINESE))
        // As mcMMO makes General.Locale a Locale (language and country), and ResourceBundle finds its bundle
        for ((setting, language) in mapOf(
            "pt_BR" to "pt_BR", "zh_CN" to "zh_CN", "zh_TW" to "zh_TW", "ja_JP" to "ja_JP", "hu_HU" to "hu_HU", "lt_LT" to "lt_LT", "ru" to "ru",
            "fr_CA" to "fr", "es_ES" to "es", "ko_KR" to "ko",
        )) assertEquals(language, UpstreamTexts.language(Texts.parse(setting)), setting)
        assertNull(UpstreamTexts.language(Locale.of("nl")))
        // One table per file in resources/upstream
        val files = java.io.File(javaClass.getResource("/upstream")!!.toURI()).list()!!.map { it.removePrefix("locale_").removeSuffix(".properties") }
        assertEquals(files.sorted(), UpstreamTexts.LANGUAGES.sorted())
    }

    /** A table's language as mcMMO's General.Locale setting gives it. */
    private fun setting(language: String): Locale = Texts.parse(language).also { assertEquals(language, UpstreamTexts.language(it)) }

    /**
     * Every stock text in the tables is what mcMMO 2.3.002 ships: its own, its English where it has none in the
     * language, or none at all. When the plugin moves to a release that shipped a pull request, this fails for its
     * keys: the tables are then due for removal.
     */
    @Test
    fun `every stock text is what mcMMO 2_3_002 ships, and each applies there`() {
        val counts = sortedMapOf<String, Int>()
        val unread = sortedSetOf<String>()
        val bundled = UpstreamTexts(UpstreamTexts::bundled, colors)
        for (language in UpstreamTexts.LANGUAGES) {
            val locale = setting(language)
            val table = UpstreamTexts.bundled(language)
            assertTrue(table.isNotEmpty(), language)
            val loader = { key: String -> shipped(language, key)?.let(colors) ?: "!$key!" }
            for ((key, text) in table) {
                val shipped = shipped(language, key)
                assertEquals(shipped, text.stock, "$language $key")
                val ours = colors(text.ours)
                when (kind(key)) {
                    "guide" -> assertEquals(ours, bundled.guide(locale, key.split('.')[1], loader)[key], "$language $key")
                    // The line mcMMO writes: a label into its template, a line with its values in place
                    "stat" -> {
                        val values = listOf("7", "8", "9")
                        fun fill(text: String) = Regex("\\{(\\d+)}").replace(text) { values[it.groupValues[1].toInt()] }
                        // A label goes into the language's own template: ru's is `&6{0}: &3{1}`, zh_TW's `&3{0} ： &a{1}`
                        val template = colors(shipped(language, "Ability.Generic.Template")!!)
                        fun label(text: String) = template.replace("{0}", text).replace("{1}", "7")
                        val (line, expected) = when {
                            ".Combat." in key -> colors(shipped!!) to ours
                            '{' in shipped!! -> "§3" + fill(colors(shipped)) to "§3" + fill(ours)
                            else -> label(colors(shipped)) to label(ours)
                        }
                        assertEquals(listOf(expected), bundled.stats(locale, key.substringBefore('.'), listOf(line), loader), "$language $key")
                    }
                    else -> assertEquals(ours, bundled.apply(locale, key, loader(key)), "$language $key")
                }
                if (read(key)) counts.merge("$language ${kind(key)}", 1) { a, b -> a + b } else unread += key
            }
        }
        println("Applied on mcMMO 2.3.002, by language and kind: $counts; keys of sub-skills 2.3.002 doesn't have: $unread")
        // Each language's texts by kind, so a kind that stops applying somewhere fails here ("description" holds the XP sources)
        val expected = mapOf(
            "de" to "description=31 guide=90 name=18 stat=22",
            "en_US" to "guide=79",
            "es" to "description=4 guide=79 name=4 stat=4",
            "fr" to "description=21 guide=79 name=19 stat=26",
            "hu_HU" to "description=18 guide=79 name=18 stat=21",
            "it" to "description=6 guide=79 name=6 stat=5",
            "ja_JP" to "description=4 guide=79 name=4 stat=4",
            "ko" to "description=18 guide=79 name=20 stat=18",
            "lt_LT" to "description=19 guide=79 name=18 stat=21",
            "pl" to "description=20 guide=80 name=20 stat=20",
            "pt_BR" to "description=4 guide=79 name=4 stat=4",
            "ru" to "description=18 guide=79 name=18 stat=18",
            "zh_CN" to "guide=79",
            "zh_TW" to "description=12 guide=79 name=9 stat=10",
        ).flatMap { (language, kinds) -> kinds.split(' ').map { "$language ${it.substringBefore('=')}" to it.substringAfter('=').toInt() } }.toMap()
        assertEquals(UpstreamTexts.LANGUAGES.toSet(), expected.keys.map { it.substringBefore(' ') }.toSet())
        assertEquals(expected.toSortedMap(), counts)
    }

    @Test
    fun `the tables hold only keys the menus show`() {
        for (language in UpstreamTexts.LANGUAGES) {
            for (key in UpstreamTexts.bundled(language).keys) assertNotNull(kind(key), "$language $key")
        }
    }

    /**
     * Each file parses into pairs, every stock line with its text of ours, and each text of ours has the placeholders of
     * its English: our English text where we have one, else mcMMO's.
     */
    @Test
    fun `every text of ours has its stock line's partner and the English placeholders`() {
        val english = UpstreamTexts.bundled("en_US")
        val placeholders = { text: String -> Regex("\\{\\d+}").findAll(text).map { it.value }.sorted().toList() }
        for (language in UpstreamTexts.LANGUAGES) {
            val file = Properties()
            javaClass.getResourceAsStream("/upstream/locale_$language.properties")!!.reader(Charsets.UTF_8).use(file::load)
            val names = file.stringPropertyNames()
            assertEquals(emptyList(), names.filterNot { it.startsWith("ours.") || it.startsWith("stock.") }, language)
            assertEquals(emptyList(), names.filter { it.startsWith("stock.") && "ours." + it.removePrefix("stock.") !in names }, language)
            for ((key, text) in UpstreamTexts.bundled(language)) {
                val source = english[key]?.ours ?: en.getProperty(key)
                assertNotNull(source, "$language $key has no English")
                assertEquals(placeholders(source), placeholders(text.ours), "$language $key")
            }
        }
    }

    /** As LocaleTest checks mcMMO's own: each section reads as paragraphs, no colour codes left, nothing empty. */
    @Test
    fun `every guide section of ours reads as paragraphs without colour codes`() {
        for (language in UpstreamTexts.LANGUAGES) {
            val guides = UpstreamTexts.bundled(language).filterKeys { it.startsWith("Guides.") }
            // Every table carries the guide sections our English pull request corrects or adds, in its language
            assertTrue(guides.size > 50, "$language: ${guides.size}")
            for ((key, text) in guides) {
                val blocks = Guide.blocks(colors(text.ours))
                assertTrue(blocks.isNotEmpty(), "$language $key")
                assertTrue(blocks.none { '§' in it.text || it.text.isBlank() }, "$language $key: $blocks")
                assertTrue(blocks.first().heading, "$language $key starts with a heading: $blocks")
            }
        }
    }

    /** A skill's guide pages, ours where they apply, run on from section 0 as McmmoLocale.guideSections reads them. */
    @Test
    fun `with ours every skill's guide runs on without a gap`() {
        val bundled = UpstreamTexts(UpstreamTexts::bundled, colors)
        for (language in UpstreamTexts.LANGUAGES) {
            val locale = setting(language)
            val skills = UpstreamTexts.bundled(language).keys.filter { it.startsWith("Guides.") }.map { it.split('.')[1] }.toSet()
            for (skill in skills) {
                val loader = { key: String -> shipped(language, key)?.let(colors) ?: "!$key!" }
                val ours = bundled.guide(locale, skill, loader)
                assertTrue(ours.isNotEmpty(), "$language $skill")
                val sections = (0 until 10).map { "Guides.$skill.Section.$it" }.map { ours[it] ?: loader(it) }
                val shown = sections.takeWhile { !it.startsWith("!") }
                assertTrue(shown.isNotEmpty(), "$language $skill")
                assertTrue(sections.drop(shown.size).all { it.startsWith("!") }, "$language $skill has a gap after section ${shown.size - 1}")
            }
        }
    }

    /**
     * Where the German pull request renames something mcMMO has a name for, the menus keep mcMMO's name, and so do the
     * texts of ours: none uses the pull request's name.
     */
    @Test
    fun `our German texts call things by mcMMO's names`() {
        val table = UpstreamTexts.bundled("de")
        for ((renamed, kept) in mapOf(
            "Verwertung" to "Bergung", "Blutung" to "Entzweiung", "Super-Brecher" to "Superbrecher", "Meisterangler" to "Superangel",
            "Fischermahlzeit" to "Fischers-Diät", "Kunst des Schmelzens" to "Kunst des Bergbaus",
        )) {
            val word = Regex("(?<!\\p{L})" + Regex.escape(renamed) + "(?!\\p{L})")
            // Rupture's stat lines speak of the bleeding itself: Blutung, by choice
            val bleeding = if (renamed == "Blutung") table.filterKeys { it.startsWith("Swords.") && ".Rupture." in it && (".Stat" in it || ".Note" in it) } else emptyMap()
            assertEquals(emptyList(), table.filterKeys { it !in bleeding }.filterValues { word.containsMatchIn(Legacy.strip(colors(it.ours)).replace(Regex("\\s+"), " ")) }.keys.toList(), renamed)
            assertTrue(table.values.any { kept in it.ours }, kept)
        }
        // Rupture's stat lines say Blutung, the effect; its name elsewhere stays mcMMO's Entzweiung
        assertEquals("&3Blutung, Schaden je Tick: &e{0}&a gegen Spieler, &e{1}&a gegen Monster.", table.getValue("Swords.SubSkill.Rupture.Stat.TickDamage").ours)
        assertTrue(table.getValue("Guides.Swords.Section.3").ours.contains("Entzweiung"))
    }

    /**
     * As McmmoLocale reads them, through LocaleKeys.read, the tables never ask LocaleLoader for a key it would warn about:
     * one mcMMO 2.3.002 has no text for and that doesn't contain "Guides" (LocaleLoader.getRawString). The bundled tables
     * bring none today (the keys 2.3.002 lacks are guide sections, which it doesn't warn about), so a stat line of a later
     * mcMMO stands in for the case that must stay silent, and is asked for without LocaleKeys. LocaleKeys agrees with
     * mcMMO's bundles on every key of the tables.
     */
    @Test
    fun `the tables ask LocaleLoader for no key mcMMO 2_3_002 would warn about`() {
        val keys = LocaleKeys(LocaleKeys.bundles(javaClass.classLoader), { java.nio.file.Path.of("no-such-dir", LocaleKeys.OVERRIDE_FILE) }, { 0 })
        val later = "Swords.SubSkill.Rupture.Stat.Later"
        val tables = { language: String -> UpstreamTexts.bundled(language) + (later to UpstreamTexts.Text("&3Later", "&3Später")) }
        val texts = UpstreamTexts(tables, colors)
        for (language in UpstreamTexts.LANGUAGES) {
            val locale = setting(language)
            val table = tables(language)
            for (key in table.keys) assertEquals(shipped(language, key) != null, keys.has(locale, key), "$language $key")
            /** The keys LocaleLoader would warn about, reading the tables as McmmoLocale does, with or without LocaleKeys. */
            fun warned(guarded: Boolean): Set<String> {
                val warned = sortedSetOf<String>()
                val ask = { key: String ->
                    shipped(language, key)?.let(colors) ?: "!$key!".also { if ("Guides" !in key) warned += key }
                }
                val reader = mcmmoLocale(texts, locale, ask, keys.takeIf { guarded })
                for (skill in table.keys.map { it.substringBefore('.') }.toSet() + table.keys.filter { it.startsWith("Guides.") }.map { it.split('.')[1] }) {
                    reader.guideSections(skill)
                    reader.stats(skill, listOf("§3Line: §a1"))
                }
                return warned
            }
            assertEquals(emptySet(), warned(guarded = true), language)
            assertEquals(setOf(later), warned(guarded = false), language)
        }
    }

    private companion object {
        private fun mcmmo(name: String): Properties = Properties().apply {
            checkNotNull(UpstreamTextsTest::class.java.getResourceAsStream("/com/gmail/nossr50/locale/locale_$name.properties")) { name }
                .reader(Charsets.UTF_8).use { load(it) }
        }

        val de = mcmmo("de")
        val en = mcmmo("en_US")

        /** mcMMO 2.3.002's own bundle for each table's language. */
        val own: Map<String, Properties> = UpstreamTexts.LANGUAGES.associateWith(::mcmmo)

        /** LocaleLoader.getString on a 2.3.002 server without overrides, set to [language]: its own text, else its English. */
        fun shipped(language: String, key: String): String? = own.getValue(language).getProperty(key) ?: en.getProperty(key)

        /** A logger that fails the test on any record: McmmoLocale only logs when it goes without a text. */
        val strict: Logger = Logger.getAnonymousLogger().apply {
            useParentHandlers = false
            addHandler(object : Handler() {
                override fun publish(record: LogRecord): Unit = throw AssertionError(record.message)
                override fun flush() {}
                override fun close() {}
            })
        }

        /** mcMMO 2.3.002's sub-skills' locale keys (SubSkillType.getLocaleKeyRoot): ARCHERY_ARROW_RETRIEVAL → Archery.SubSkill.ArrowRetrieval. */
        private val subSkills: Set<String> = Class.forName("com.gmail.nossr50.datatypes.skills.SubSkillType", false, UpstreamTextsTest::class.java.classLoader)
            .fields.filter { it.isEnumConstant }.map { field ->
                val words = field.name.split('_').map { it.lowercase().replaceFirstChar(Char::uppercaseChar) }
                words.first() + ".SubSkill." + words.drop(1).joinToString("")
            }.toSet()

        /** Whether the menus read [key] on mcMMO 2.3.002: a sub-skill's only where it has the sub-skill. */
        fun read(key: String): Boolean = ".SubSkill." !in key || key.split('.').take(3).joinToString(".") in subSkills

        fun isName(key: String) = key.startsWith("Overhaul.Name.") || (".SubSkill." in key && key.endsWith(".Name"))

        /** The kinds of keys the tables hold; null for any other key. */
        fun kind(key: String): String? = when {
            key.matches(Regex("Guides\\.[A-Z][a-z]+\\.Section\\.\\d+")) -> "guide"
            key.matches(Regex("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Description")) || key.matches(Regex("Commands\\.XPGain\\.[A-Z][a-z]+")) -> "description"
            key.matches(Regex("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Name")) || key.matches(Regex("Overhaul\\.Name\\.[A-Z][a-z]+")) -> "name"
            key.matches(Regex("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Stat(\\.[A-Za-z0-9]+)?")) -> "stat"
            key.matches(Regex("[A-Z][a-z]+\\.Combat\\.[A-Za-z]+\\.Note(\\.[A-Za-z]+)*")) -> "stat"
            else -> null
        }
    }
}
