package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.text.LabelWidth
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.CharacterAndFormat
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreensTest {

    @kotlin.test.BeforeTest
    fun german() {
        Texts.current = Texts.load(java.util.Locale.GERMANY)
    }

    @kotlin.test.AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    private val clicks = Clicks { Key.key("mcmmo-gui", "test") }

    /** mcMMO 2.3.002's German locale, as McmmoSource.words reads it. */
    private val words = LocaleTest.germanWords

    /** The text of a component and its children, sprites and heads left out; Minecraft's own words as {key}. */
    private fun plain(c: Component): String = buildString {
        fun walk(x: Component) {
            if (x is TextComponent) append(x.content())
            if (x is TranslatableComponent) append("{${x.key()}}")
            x.children().forEach(::walk)
        }
        walk(c)
    }

    /** Every colour used in [c] and its children (hover texts not included). */
    private fun colours(c: Component): List<TextColor> = buildList {
        fun walk(x: Component) {
            x.color()?.let(::add)
            x.children().forEach(::walk)
        }
        walk(c)
    }

    private fun hasObject(c: Component): Boolean = c is ObjectComponent || c.children().any(::hasObject)

    // The 19 skills as mcMMO 2.3.002's German locale names them (the four newest only in English), levels as on a
    // well-played account (RetroMode: up to 1000)
    private val names = listOf(
        "Akrobatik", "Alchemie", "Crossbows", "Axtkampf", "Bergbau", "Bergung", "Bogenschießen", "Tridents", "Faustkampf",
        "Graben", "Holzfällen", "Maces", "Kräuterkunde", "Reparatur", "Schmelzen", "Schwertkampf", "Spears", "Zähmen", "Angeln",
    )
    private val skills = names.mapIndexed { i, name ->
        SkillEntry(id = "SKILL$i", name = name, icon = "iron_pickaxe", level = 1000 - i, xp = 1234, xpToNext = 4567, rank = i + 1)
    }
    private val overview = Overview(12345, 7, skills)

    /** Each piece of text in [c] with the colour it shows in: its own, else its parent's, else the body's white. */
    private fun shown(c: Component, inherited: TextColor = NamedTextColor.WHITE): List<Pair<String, TextColor>> = buildList {
        val colour = c.color() ?: inherited
        if (c is TextComponent && c.content().isNotEmpty()) add(c.content() to colour)
        c.children().forEach { addAll(shown(it, colour)) }
    }

    @Test
    fun `overview - every skill and the leaderboard, four 100 px tiles a row, Done in the footer`() {
        val screen = Screens.overview(overview, words, bedrock = false, clicks)
        assertEquals(4, screen.columns)
        assertEquals(20, screen.buttons.size)
        assertTrue(screen.buttons.all { it.width == 100 })
        assertEquals(5, screen.buttons.chunked(screen.columns).size)
        assertEquals(Nav.Top(null, Nav.Overview), screen.buttons.last().nav)
        assertTrue(screen.buttons.none { it.nav == Nav.Close })
        assertEquals("Skills", plain(screen.title))
        assertEquals("Gesamtlevel 12.345 · Platz 7", plain(screen.body.single().text))
        assertEquals(Nav.Close, screen.exit!!.nav)
        assertEquals("Fertig", plain(screen.exit.label))
    }

    @Test
    fun `overview - a tile shows the locale's shorter name for exactly that name, the tooltip the name`() {
        fun tile(name: String, bedrock: Boolean = false, of: Nav.Player? = null): Button {
            val entry = SkillEntry("CROSSBOWS", name, "crossbow", 1000, 0, 100)
            return Screens.overview(Overview(1000, null, listOf(entry)), words, bedrock, clicks, of = of).buttons.first()
        }
        for (bedrock in listOf(false, true)) {
            for (of in listOf(null, Nav.Player("Notch", Nav.Overview))) {
                val button = tile("Armbrustschießen", bedrock, of)
                assertEquals("Armbrust 1.000", plain(button.label).trim())
                assertEquals("Armbrustschießen", plain(button.tooltip!!).lines().first())
            }
        }
        assertEquals("Streitkolben 1.000", plain(tile("Streitkolbenkampf").label).trim())
        // An admin's own name, or the name in another language, as it is
        assertEquals("Armbrustschießen! 1.000", plain(tile("Armbrustschießen!").label).trim())
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("Armbrustschießen 1,000", plain(tile("Armbrustschießen").label).trim())
    }

    @Test
    fun `overview - the place after the power level is white, only the separator soft`() {
        val screen = Screens.overview(overview, words, bedrock = false, clicks)
        assertEquals(
            listOf("Gesamtlevel 12.345" to NamedTextColor.WHITE, " · " to Screens.SOFT, "Platz 7" to NamedTextColor.WHITE),
            shown(screen.body.single().text),
        )
    }

    @Test
    fun `numbers - the overview's tile levels only, level 0 and greyed-out tiles faint, the power level and place not`() {
        val aqua = NamedTextColor.AQUA
        val zero = skills[0].copy(level = 0)
        val off = skills[1].copy(enabled = false)
        val screen = Palette.using(Palette(numbers = aqua)) {
            Screens.overview(overview.copy(skills = listOf(skills[4], zero, off)), words, bedrock = false, clicks)
        }
        assertEquals(" 996" to aqua, shown(screen.buttons[0].label).last())
        assertEquals(" 0" to Palette.DEFAULT.faint, shown(screen.buttons[1].label).last())
        assertEquals(" 999" to Palette.DEFAULT.faint, shown(screen.buttons[2].label).last())
        assertEquals(
            listOf("Gesamtlevel 12.345" to NamedTextColor.WHITE, " · " to NamedTextColor.GRAY, "Platz 7" to NamedTextColor.WHITE),
            shown(screen.body.single().text),
        )
        // The overview only: the tile's tooltip keeps its colours
        assertTrue(aqua !in colours(screen.buttons[0].tooltip!!))
    }

    @Test
    fun `overview - Settings is a link under the power level on Java, a tile after the leaderboard on Bedrock`() {
        val java = Screens.overview(overview.copy(settings = true), words, bedrock = false, clicks)
        assertEquals(20, java.buttons.size)
        assertTrue(java.buttons.none { it.nav is Nav.Preferences })
        assertEquals(listOf("Gesamtlevel 12.345 · Platz 7", Extras.PREFERENCES + Screens.MORE), plain(java.body.single().text).split("\n"))
        val link = java.body.single().text.children().last()
        assertEquals(Screens.LINK, link.color())
        assertEquals(Nav.Close, java.exit!!.nav)
        val bedrock = Screens.overview(overview.copy(settings = true), words, bedrock = true, clicks)
        assertEquals(21, bedrock.buttons.size)
        assertEquals(listOf(Nav.Top(null, Nav.Overview), Nav.Preferences(Nav.Overview)), bedrock.buttons.takeLast(2).map { it.nav })
        assertEquals(Extras.PREFERENCES + Screens.MORE, plain(bedrock.buttons.last().label))
        assertTrue(bedrock.buttons.all { it.width == 100 })
        assertEquals("Gesamtlevel 12.345 · Platz 7", plain(bedrock.body.single().text))
        assertEquals(Nav.Close, bedrock.exit!!.nav)
    }

    @Test
    fun `overview - no label wider than the button, the icon goes first`() {
        val screen = Screens.overview(overview, words, bedrock = false, clicks)
        for (button in screen.buttons) {
            val width = LabelWidth.of(plain(button.label).trimStart()) + (if (hasObject(button.label)) LabelWidth.ICON else 0)
            assertTrue(LabelWidth.fits(width, Screens.OVERVIEW_BUTTON_WIDTH), "${plain(button.label)}: $width px")
        }
        // A short name keeps its icon, a long one loses it rather than scroll
        assertTrue(hasObject(screen.buttons[names.indexOf("Bergbau")].label))
        assertFalse(hasObject(Screens.skillButton(skills[0].copy(name = "Wildkräuterkunde"), words, noIcon = false, clicks).label))
    }

    @Test
    fun `overview - no gold anywhere`() {
        val screen = Screens.overview(overview, words, bedrock = false, clicks)
        assertFalse(screen.buttons.any { NamedTextColor.GOLD in colours(it.label) })
    }

    @Test
    fun `icons switched off - no sprite anywhere, labels just name and level`() {
        val screen = Screens.overview(overview, words, bedrock = false, clicks, icons = false)
        assertFalse(screen.buttons.any { hasObject(it.label) })
        assertEquals("Bergbau 996", plain(screen.buttons[names.indexOf("Bergbau")].label))
        assertEquals("Bestenliste »", plain(screen.buttons.single { it.nav == Nav.Top(null, Nav.Overview) }.label))
        val page = Screens.skill(SkillPage(skills[4], abilities, "Fähigkeiten", "Statistiken", emptyList(), null, 6), words, bedrock = false, clicks, icons = false)
        assertFalse(hasObject(page.title))
        assertFalse(page.buttons.any { hasObject(it.label) })
        assertTrue(hasObject(Screens.skill(SkillPage(skills[4], abilities, "F", "S", emptyList(), null, 6), words, bedrock = false, clicks).title))
    }

    @Test
    fun `overview on Bedrock - text only, no sprites`() {
        val screen = Screens.overview(overview, words, bedrock = true, clicks)
        assertFalse(screen.buttons.any { hasObject(it.label) })
    }

    @Test
    fun `a skill without mcMMO's permission is greyed out, its click shows the overview again`() {
        val button = Screens.skillButton(skills[0].copy(enabled = false), words, noIcon = false, clicks)
        assertEquals(Nav.Again(), button.nav)
        assertTrue(Screens.UNAVAILABLE in colours(button.label))
        assertTrue(plain(button.tooltip!!).contains(words.noPermission))
    }

    @Test
    fun `the tooltip has level, XP, bar and place`() {
        val text = plain(Screens.skillTooltip(skills[4], words))
        assertTrue(text.contains("Level 996 · 1.234 / 4.567 XP"), text)
        assertTrue(text.contains("27 %"), text)
        assertTrue(text.contains("Platz 5"), text)
    }

    private val abilities = listOf(
        Ability("Doppelte Drops", "Verdoppelt den Ertrag", rank = 1, maxRank = 1, unlockLevel = 1, nextLevel = null),
        Ability("Super-Brecher", "Schneller abbauen", rank = 1, maxRank = 1, unlockLevel = 50, nextLevel = null),
        Ability("Sprengbergbau", "TNT", rank = 2, maxRank = 8, unlockLevel = 100, nextLevel = 250),
        Ability("Größere Bomben", "Größere Explosionen", rank = 0, maxRank = 1, unlockLevel = 350, nextLevel = null),
        Ability("Ohne Ränge", "", rank = -1, maxRank = 0, unlockLevel = 0, nextLevel = null),
    )

    @Test
    fun `what unlocks next is the lowest level still to come`() {
        assertEquals("Sprengbergbau", Screens.next(abilities)?.name)
        assertEquals("Größere Bomben", Screens.next(abilities.map { if (it.name == "Sprengbergbau") it.copy(nextLevel = null) else it })?.name)
        assertNull(Screens.next(abilities.filter { it.rank != 0 && it.nextLevel == null }))
    }

    @Test
    fun `a skill's page - one gold highlight, the next unlock`() {
        val page = SkillPage(skills[4], abilities, "Fähigkeiten", "Statistiken", listOf("§3Doppelte Drops Chance: §a12.50%"), "Super-Brecher - Bereit!", 6)
        val screen = Screens.skill(page, words, bedrock = false, clicks)
        val lines = Screens.abilityLines(abilities, words)
        val gold = lines.filter { NamedTextColor.GOLD in colours(it) }
        assertEquals(1, gold.size)
        assertTrue(plain(gold.single()).startsWith("✔ Sprengbergbau · Rang: 2/8 · Nächstes Upgrade bei Level 250"), plain(gold.single()))
        assertEquals(listOf("✔ Ohne Ränge", "✔ Doppelte Drops", "✔ Super-Brecher"), lines.take(3).map(::plain))
        // Sprengbergbau's next rank comes first, but Größere Bomben is the first locked ability: named, not gold
        assertEquals("Größere Bomben · Level-Voraussetzung: 350", plain(lines.last()))
        assertFalse(NamedTextColor.GOLD in colours(lines.last()))
        assertTrue(lines.all { it.hoverEvent()?.action() == HoverEvent.Action.SHOW_TEXT })
        assertEquals(listOf(Nav.Guide(skills[4].id), Nav.Top(skills[4].id, Nav.Skill(skills[4].id)), Nav.Overview), screen.buttons.map { it.nav })
        assertNull(screen.exit)
        assertTrue(screen.body.joinToString("\n") { plain(it.text) }.contains("Doppelte Drops Chance: 12.50%"))
    }

    @Test
    fun `on Bedrock, which shows no hover text, the description is under the ability`() {
        val line = Screens.abilityLines(abilities, words, bedrock = true).first { plain(it).contains("Doppelte Drops") }
        assertEquals("✔ Doppelte Drops\nVerdoppelt den Ertrag", plain(line).replace(Regex("\\s*\n"), "\n").trim())
    }

    private fun allText(c: Component): String {
        val hover = (c.hoverEvent()?.value() as? Component)?.let(::plain) ?: ""
        return plain(c) + "\n" + hover + c.children().joinToString("") { allText(it) }
    }

    private fun locked(name: String, level: Int, maxRank: Int = 1, description: String = "$name erklärt") =
        Ability(name, description, rank = 0, maxRank = maxRank, unlockLevel = level, nextLevel = null)

    private fun unlocked(name: String, level: Int, description: String = "$name erklärt") =
        Ability(name, description, rank = 1, maxRank = 1, unlockLevel = level, nextLevel = null)

    private val mixed = listOf(
        locked("Verborgen Zwei", 400),
        unlocked("Offen", 1),
        locked("Als Nächstes", 100),
        locked("Verborgen Eins", 250),
    )

    @Test
    fun `one unlocked, the next by name in gold, the two after it hidden`() {
        val lines = Screens.abilityLines(mixed, words)
        assertEquals(listOf("✔ Offen", "Als Nächstes · Level-Voraussetzung: 100", "??? · Level-Voraussetzung: 250", "??? · Level-Voraussetzung: 400"), lines.map(::plain))
        assertEquals(listOf(false, true, false, false), lines.map { NamedTextColor.GOLD in colours(it) })
        // The next one explains itself on hover; the hidden ones say only what their line says
        assertTrue(allText(lines[1]).contains("Als Nächstes erklärt"))
        for (line in lines.drop(2)) {
            assertEquals(HoverEvent.Action.SHOW_TEXT, line.hoverEvent()?.action())
            assertFalse(allText(line).contains("Verborgen"), allText(line))
        }
        assertEquals("???\nLevel-Voraussetzung: 250", plain(lines[2].hoverEvent()!!.value() as Component))
    }

    @Test
    fun `on Bedrock the hidden ones get no description under the line`() {
        val lines = Screens.abilityLines(mixed, words, bedrock = true)
        assertTrue(plain(lines[1]).contains("Als Nächstes erklärt"))
        assertEquals(listOf("??? · Level-Voraussetzung: 250", "??? · Level-Voraussetzung: 400"), lines.drop(2).map(::plain))
        assertFalse(lines.any { allText(it).contains("Verborgen") })
    }

    @Test
    fun `all unlocked - every one by name, nothing hidden, nothing gold`() {
        val lines = Screens.abilityLines(listOf(unlocked("Erste", 1), unlocked("Zweite", 50), unlocked("Dritte", 100)), words)
        assertEquals(listOf("✔ Erste", "✔ Zweite", "✔ Dritte"), lines.map(::plain))
        assertFalse(lines.any { "???" in allText(it) || NamedTextColor.GOLD in colours(it) })
    }

    @Test
    fun `none unlocked - the first by name in gold, every other one hidden`() {
        val lines = Screens.abilityLines(listOf(locked("Später", 300), locked("Zuerst", 10), locked("Danach", 20)), words)
        assertEquals(listOf("Zuerst · Level-Voraussetzung: 10", "??? · Level-Voraussetzung: 20", "??? · Level-Voraussetzung: 300"), lines.map(::plain))
        assertTrue(NamedTextColor.GOLD in colours(lines[0]))
        assertFalse(lines.drop(1).any { allText(it).contains("Danach") || allText(it).contains("Später") })
    }

    @Test
    fun `multi-rank - one line per ability, a further rank that comes next still names the first locked ability`() {
        val ranked = Ability("Gestuft", "Gestuft erklärt", rank = 2, maxRank = 5, unlockLevel = 10, nextLevel = 60)
        val lines = Screens.abilityLines(listOf(ranked, locked("Neu", 80), locked("Mehrrangig", 120, maxRank = 4)), words)
        assertEquals(listOf("✔ Gestuft · Rang: 2/5 · Nächstes Upgrade bei Level 60", "Neu · Level-Voraussetzung: 80", "??? · Level-Voraussetzung: 120"), lines.map(::plain))
        // The named one is not the highlight: the rank is gold, the new ability grey
        assertTrue(NamedTextColor.GOLD in colours(lines[0]))
        assertFalse(NamedTextColor.GOLD in colours(lines[1]))
        assertTrue(NamedTextColor.GOLD in colours(lines[0]))
        // Once the ranks are done, the next locked one is named again, a locked multi-rank one like any other
        val done = Screens.abilityLines(listOf(ranked.copy(rank = 5, nextLevel = null), locked("Mehrrangig", 120, maxRank = 4), locked("Neu", 200)), words)
        assertEquals(listOf("✔ Gestuft · Rang: 5/5", "Mehrrangig · Level-Voraussetzung: 120", "??? · Level-Voraussetzung: 200"), done.map(::plain))
    }

    @Test
    fun `mcMMO's placeholder from the locale is used, on every variant of the page`() {
        val child = SkillEntry("SALVAGE", "Bergung", "grindstone", 0, 0, 0, child = true, parents = listOf("Reparatur" to 0, "Angeln" to 0))
        for ((entry, bedrock, icons) in listOf(Triple(skills[4], false, true), Triple(skills[4], false, false), Triple(skills[4], true, true), Triple(child, false, true))) {
            val screen = Screens.skill(SkillPage(entry, mixed, "Fähigkeiten", "Statistiken", emptyList(), null, 2, hiddenName = "?!?"), words, bedrock, clicks, icons)
            val text = screen.body.joinToString("\n") { allText(it.text) }
            assertTrue(text.contains("?!? · Level-Voraussetzung: 250") && text.contains("Als Nächstes · Level-Voraussetzung: 100"), text)
            assertFalse(text.contains("Verborgen"), "${entry.name} bedrock=$bedrock icons=$icons: $text")
        }
    }

    @Test
    fun `a child skill - parents' levels instead of XP, no leaderboard`() {
        val salvage = SkillEntry("SALVAGE", "Bergung", "grindstone", 450, 0, 0, child = true, parents = listOf("Reparatur" to 400, "Angeln" to 500))
        val screen = Screens.skill(SkillPage(salvage, emptyList(), "Fähigkeiten", "Statistiken", emptyList(), null, 2), words, bedrock = false, clicks)
        assertTrue(plain(screen.body.first().text).contains("Reparatur 400 · Angeln 500"))
        assertEquals(Nav.Again(), screen.buttons[1].nav)
        assertEquals(Screens.NO_BOARD, plain(screen.buttons[1].tooltip!!))
    }

    private val childGain = "Levelerhalt durch Verbesserung der Elternskills"
    private val salvage = SkillEntry(
        "SALVAGE", "Bergung", "grindstone", 450, 0, 0, child = true, parents = listOf("Reparatur" to 400, "Angeln" to 500), xpGain = childGain,
    )

    @Test
    fun `a child skill's page - level, then that it follows its parents, then their levels, on every variant`() {
        for ((bedrock, icons) in listOf(false to true, false to false, true to true)) {
            val screen = Screens.skill(SkillPage(salvage, emptyList(), "Fähigkeiten", "Statistiken", emptyList(), null, 2), words, bedrock, clicks, icons)
            assertEquals(listOf("Level 450", childGain, "Reparatur 400 · Angeln 500"), plain(screen.body.first().text).split('\n'), "bedrock=$bedrock icons=$icons")
        }
    }

    @Test
    fun `a child skill's tooltip - the same order as its page`() {
        assertEquals(listOf("Bergung", "Level 450", childGain, "Reparatur 400 · Angeln 500"), plain(Screens.skillTooltip(salvage, words)).split('\n'))
    }

    @Test
    fun `a primary skill's page - level and place, the bar, how it gains XP, the cooldown`() {
        val mining = skills[4].copy(xpGain = "Erze und Steine abbauen")
        for ((bedrock, icons) in listOf(false to true, false to false, true to true)) {
            val screen = Screens.skill(SkillPage(mining, emptyList(), "Fähigkeiten", "Statistiken", emptyList(), "Abklingzeit 5 s", 2), words, bedrock, clicks, icons)
            val lines = plain(screen.body.first().text).split('\n')
            assertEquals(4, lines.size, lines.toString())
            assertEquals("Level 996 · 1.234 / 4.567 XP · Platz 5", lines[0])
            assertTrue(lines[1].endsWith("27 %"), lines[1])
            assertEquals(listOf("Erze und Steine abbauen", "Abklingzeit 5 s"), lines.drop(2))
        }
        val tooltip = plain(Screens.skillTooltip(mining, words)).split('\n')
        assertEquals(listOf("Bergbau", "Level 996 · 1.234 / 4.567 XP"), tooltip.take(2))
        assertEquals(listOf("Erze und Steine abbauen", "Platz 5"), tooltip.drop(3))
    }

    @Test
    fun `XP mcMMO can't count - the level alone, no bar, on the page and in the tooltip`() {
        val mining = skills[4].copy(xpToNext = null, xpGain = "Erze und Steine abbauen")
        val screen = Screens.skill(SkillPage(mining, emptyList(), "Fähigkeiten", "Statistiken", emptyList(), null, 2), words, false, clicks)
        assertEquals(listOf("Level 996 · Platz 5", "Erze und Steine abbauen"), plain(screen.body.first().text).split('\n'))
        assertEquals(listOf("Bergbau", "Level 996", "Erze und Steine abbauen", "Platz 5"), plain(Screens.skillTooltip(mining, words)).split('\n'))
    }

    @Test
    fun `the level line - the plugin's own, in English too, the level alone at the cap`() {
        assertEquals("Level 996 · 1.234 / 4.567 XP", Screens.levelXp(996, 1234, 4567))
        assertEquals("Level 1.000", Screens.levelXp(1000, 0, 0))
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("Level 650 · 10,094 / 14,020 XP", Screens.levelXp(650, 10094, 14020))
        assertEquals("Power Level 3,510", Screens.powerLevel(3510))
    }

    @Test
    fun `the titles - one pattern, the skill named as everywhere else, in English and in German`() {
        assertEquals(
            listOf("Skills", "Skills · Notch", "Bergbau-Anleitung", "Bergbau-Bestenliste", "Gesamtlevel-Bestenliste", "Platzierungen · Notch"),
            listOf(
                Screens.overviewTitle(null), Screens.overviewTitle("Notch"), Screens.guideTitle("Bergbau"), Screens.boardTitle("Bergbau"),
                Screens.boardTitle(null), Screens.ranksTitle("Notch"),
            ),
        )
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals(
            listOf("Skills", "Skills · Notch", "Mining Guide", "Mining Leaderboard", "Power Level Leaderboard", "Rankings", "Leaderboard", "Guide"),
            listOf(
                Screens.overviewTitle(null), Screens.overviewTitle("Notch"), Screens.guideTitle("Mining"), Screens.boardTitle("Mining"),
                Screens.boardTitle(null), Screens.ranksTitle(null), Screens.LEADERBOARD, Screens.GUIDE,
            ),
        )
    }

    private val guideBlocks = listOf(
        de.devsylum.mcmmogui.text.Guide.Block(true, "Über Bergbau:"),
        de.devsylum.mcmmogui.text.Guide.Block(false, "Text."),
        de.devsylum.mcmmogui.text.Guide.Block(true, "XP-Zuwachs:"),
        de.devsylum.mcmmogui.text.Guide.Block(false, "Mehr."),
        de.devsylum.mcmmogui.text.Guide.Block(true, "Wie funktioniert der Superbrecher?"),
        de.devsylum.mcmmogui.text.Guide.Block(false, "So."),
    )

    @Test
    fun `guide - one page, every heading bold with an empty line above, no page buttons`() {
        val screen = Screens.guide(GuidePage("MINING", "Bergbau Anleitung", guideBlocks), words, bedrock = false, clicks)
        assertEquals(listOf(Nav.Skill("MINING")), screen.buttons.map { it.nav })
        assertNull(screen.exit)
        val body = screen.body.single().text
        assertEquals("Über Bergbau:\nText.\n\nXP-Zuwachs:\nMehr.\n\nWie funktioniert der Superbrecher?\nSo.\n\n${words.wiki}", plain(body))
        val headings = body.children().filter { it is TextComponent && it.content().endsWith(":") || (it as? TextComponent)?.content()?.endsWith("?") == true }
        assertEquals(3, headings.size)
        assertTrue(headings.all { it.hasDecoration(net.kyori.adventure.text.format.TextDecoration.BOLD) })
    }

    private fun clickable(c: Component): List<Component> = buildList {
        fun walk(x: Component) {
            if (x.clickEvent() != null) add(x)
            x.children().forEach(::walk)
        }
        walk(c)
    }

    @Test
    fun `guide - every skill mcMMO has links to its page on the wiki`() {
        for (skill in com.gmail.nossr50.datatypes.skills.PrimarySkillType.entries) {
            assertEquals("https://wiki.mcmmo.org/skills/${skill.name.lowercase()}", Screens.wikiUrl(skill.name), skill.name)
        }
        assertEquals("https://wiki.mcmmo.org/skills/crossbows", Screens.wikiUrl("CROSSBOWS"))
    }

    @Test
    fun `guide - the wiki link ends the page, underlined, with an empty line above and the address as hover text`() {
        val body = Screens.guide(GuidePage("SALVAGE", "Verwerten Anleitung", guideBlocks), words, bedrock = false, clicks).body.single().text
        assertTrue(plain(body).endsWith("So.\n\n${words.wiki}"), plain(body))
        val link = clickable(body).single()
        assertEquals(words.wiki, plain(link))
        val click = link.clickEvent()!!
        assertEquals(net.kyori.adventure.text.event.ClickEvent.Action.OPEN_URL, click.action())
        assertEquals("https://wiki.mcmmo.org/skills/salvage", (click.payload() as net.kyori.adventure.text.event.ClickEvent.Payload.Text).value())
        assertTrue(link.hasDecoration(net.kyori.adventure.text.format.TextDecoration.UNDERLINED))
        assertEquals(Screens.LINK, link.color())
        val hover = link.hoverEvent()!!
        assertEquals(HoverEvent.Action.SHOW_TEXT, hover.action())
        assertEquals("https://wiki.mcmmo.org/skills/salvage", plain(hover.value() as Component))
    }

    @Test
    fun `guide - a skill without a wiki page gets no link`() {
        assertNull(Screens.wikiUrl("NOT_A_SKILL"))
        val body = Screens.guide(GuidePage("NOT_A_SKILL", "Anleitung", guideBlocks), words, bedrock = false, clicks).body.single().text
        assertEquals("Über Bergbau:\nText.\n\nXP-Zuwachs:\nMehr.\n\nWie funktioniert der Superbrecher?\nSo.", plain(body))
        assertTrue(clickable(body).isEmpty())
    }

    @Test
    fun `guide - no wiki link on Bedrock, whose form can't open one`() {
        val body = Screens.guide(GuidePage("MINING", "Bergbau Anleitung", guideBlocks), words, bedrock = true, clicks).body.single().text
        assertEquals("Über Bergbau:\nText.\n\nXP-Zuwachs:\nMehr.\n\nWie funktioniert der Superbrecher?\nSo.", plain(body))
        assertTrue(clickable(body).isEmpty())
    }

    private val tabs = listOf(
        Tab(null, "Gesamtlevel", null, "mcMMO Power-Level Bestenliste"),
        Tab("MINING", "Bergbau", "iron_pickaxe", "mcMMO Bergbau Bestenliste"),
        Tab("FISHING", "Angeln", "fishing_rod", "mcMMO Angeln Bestenliste"),
    )

    @Test
    fun `leaderboard - the viewer below the top gets a line of their own`() {
        val top = (1..10).map { "Spieler$it" to 1000 - it }
        val board = Boards.of("MINING", "mcMMO Bergbau Bestenliste", top, viewer = "Ich", ownValue = 50, ownRank = 42)
        assertEquals(Board.Row(42, "Ich", null, 50, true), board.self)
        val text = plain(Screens.boardLines(board, bedrock = true))
        assertTrue(text.endsWith("…\n42. Ich · 50"), text)
        assertNull(Boards.of("MINING", "t", top, viewer = "spieler3", ownValue = 997, ownRank = 3).self)
        assertNull(Boards.of("MINING", "t", top, viewer = "Ich", ownValue = 0, ownRank = null).self)
    }

    @Test
    fun `leaderboard - tabs as text on Java, as buttons on Bedrock`() {
        val board = Boards.of("MINING", "mcMMO Bergbau Bestenliste", emptyList(), "Ich", 0, null)
        val java = Screens.board(board, tabs, Nav.Overview, bedrock = false, clicks)
        assertEquals(listOf("« Zurück"), java.buttons.map { plain(it.label) })
        assertEquals("Gesamtlevel · Bergbau · Angeln", plain(java.body.first().text))
        assertEquals(Screens.NOBODY, plain(java.body.last().text))
        assertEquals(
            listOf("mcMMO Power-Level Bestenliste", "mcMMO Angeln Bestenliste"),
            clickable(java.body.first().text).map { plain(it.hoverEvent()!!.value() as Component) },
        )
        val bedrock = Screens.board(board, tabs, Nav.Overview, bedrock = true, clicks)
        assertEquals(listOf(Nav.Top(null, Nav.Overview), Nav.Top("FISHING", Nav.Overview), Nav.Overview), bedrock.buttons.map { it.nav })
        assertNull(bedrock.exit)
        // Minecraft's words on Bedrock too: Geyser renders them from Java's language files
        assertEquals("« Zurück", plain(bedrock.buttons.last().label))
    }

    private class Recording : Clicks {
        val navs = mutableListOf<Nav>()
        override fun key(nav: Nav): Key = Key.key("mcmmo-gui", "test/" + navs.size).also { navs += nav }
        fun of(c: Component): Nav? = (c.clickEvent()?.payload() as? net.kyori.adventure.text.event.ClickEvent.Payload.Custom)
            ?.key()?.value()?.removePrefix("test/")?.toInt()?.let(navs::get)
    }

    private val page3 = (21..30).map { "Spieler$it" to 1000 - it }

    @Test
    fun `leaderboard - a page further down counts on from its first place, the own line only on the first`() {
        val board = Boards.of("MINING", "mcMMO Bergbau Bestenliste", page3, viewer = "Ich", ownValue = 50, ownRank = 42, page = 3, hasNext = true)
        assertEquals((21..30).toList(), board.rows.map { it.rank })
        assertNull(board.self)
        val first = Boards.of("MINING", "t", (1..10).map { "Spieler$it" to 1000 - it }, viewer = "Ich", ownValue = 50, ownRank = 42)
        assertEquals(42, first.self?.rank)
        assertEquals(5, Boards.pageOf(42))
        assertEquals(4, Boards.pageOf(40))
        assertEquals(1, Boards.pageOf(1))
        assertEquals(21, Boards.firstOf(3))
    }

    @Test
    fun `leaderboard - the pages within reach`() {
        fun pages(page: Int, hasNext: Boolean, rows: List<Pair<String, Int>> = page3) =
            Screens.pages(Boards.of(null, "t", rows, "Ich", 0, null, page = page, hasNext = hasNext)).map { plain(it.first) to it.second }
        assertEquals(emptyList(), pages(1, hasNext = false))
        assertEquals(listOf("Nächste Seite »" to 2), pages(1, hasNext = true))
        assertEquals(listOf("« Vorherige Seite" to 1, "Nächste Seite »" to 3), pages(2, hasNext = true))
        assertEquals(listOf("Seite 1" to 1, "« Vorherige Seite" to 2, "Nächste Seite »" to 4), pages(3, hasNext = true))
        assertEquals(listOf("Seite 1" to 1, "« Vorherige Seite" to 6), pages(7, hasNext = false))
        // Past the end: nobody there, only the way back to the top
        assertEquals(listOf("Seite 1" to 1), pages(50, hasNext = false, rows = emptyList()))
        val empty = Boards.of(null, "t", emptyList(), "Ich", 0, null, page = 50)
        assertEquals("Auf Seite 50 steht niemand.", plain(Screens.boardLines(empty, bedrock = false)))
    }

    @Test
    fun `leaderboard - the pages as links on Java, as buttons on Bedrock, the page in the title`() {
        val board = Boards.of("MINING", "mcMMO Bergbau Bestenliste", page3, "Ich", 0, null, page = 3, hasNext = true, marked = "Spieler25")
        val clicks = Recording()
        val java = Screens.board(board, tabs, Nav.Overview, bedrock = false, clicks)
        assertEquals("mcMMO Bergbau Bestenliste · Seite 3", plain(java.title))
        val pager = java.body.last().text
        assertEquals("Seite 1 · « Vorherige Seite · Nächste Seite »", plain(pager))
        assertEquals(
            listOf(1, 2, 4).map { Nav.Top("MINING", Nav.Overview, it, "Spieler25") },
            clickable(pager).map { clicks.of(it) },
        )
        assertTrue(clickable(pager).none { it.hoverEvent() != null })
        val bedrock = Screens.board(board, tabs, Nav.Overview, bedrock = true, Recording())
        assertEquals(listOf("Seite 1", "« Vorherige Seite", "Nächste Seite »"), bedrock.buttons.take(3).map { plain(it.label) })
        assertEquals(Nav.Top("MINING", Nav.Overview, 4, "Spieler25"), bedrock.buttons[2].nav)
        val single = Screens.board(Boards.of("MINING", "t", page3.take(3), "Ich", 0, null), tabs, Nav.Overview, bedrock = false, clicks)
        assertEquals(2, single.body.size)
    }

    @Test
    fun `leaderboard - the own line below the top opens the page the place is on`() {
        val top = (1..10).map { "Spieler$it" to 1000 - it }
        val board = Boards.of("MINING", "t", top, viewer = "Ich", ownValue = 50, ownRank = 42, hasNext = true)
        val clicks = Recording()
        val lines = Screens.boardLines(board, bedrock = false, Nav.Skill("MINING"), clicks)
        val own = clickable(lines).single()
        assertEquals(Nav.Top("MINING", Nav.Skill("MINING"), 5, "Ich"), clicks.of(own))
        assertNull(own.hoverEvent())
        assertTrue(plain(own).startsWith("42. "))
        val bedrock = Screens.board(board, tabs, Nav.Skill("MINING"), bedrock = true, Recording())
        val button = bedrock.buttons.single { plain(it.label) == "Platz 42 »" }
        assertEquals(Nav.Top("MINING", Nav.Skill("MINING"), 5, "Ich"), button.nav)
    }

    @Test
    fun `leaderboard - the highlighted player in gold, the screen's one highlight`() {
        val board = Boards.of("MINING", "t", page3, viewer = "Spieler22", ownValue = 0, ownRank = null, page = 3, marked = "spieler25")
        assertEquals("Spieler25", board.rows.single { it.marked }.name)
        for (bedrock in listOf(false, true)) {
            val lines = Screens.boardLines(board, bedrock).children().filter { plain(it).isNotEmpty() }
            assertEquals(listOf("Spieler25"), lines.filter { Screens.HIGHLIGHT in colours(it) }.map { plain(it).substringAfter(". ").substringBefore(" ·").trim() })
            // The viewer's own line stays in the link colour; only their own line below the top is clickable
            assertTrue(Screens.LINK in colours(lines.single { plain(it).contains("Spieler22") }))
            assertTrue(lines.none { it.hoverEvent() != null || it.clickEvent() != null })
        }
        val own = Boards.of("MINING", "t", page3, viewer = "Spieler25", ownValue = 0, ownRank = null, page = 3, marked = "Spieler25")
        val line = Screens.boardLines(own, bedrock = false).children().single { plain(it).contains("Spieler25") }
        assertTrue(Screens.HIGHLIGHT in colours(line))
        assertFalse(Screens.LINK in colours(line))
    }

    @Test
    fun `leaderboard - with a highlighted player, the tabs open the page that player stands on there`() {
        val board = Boards.of("MINING", "t", page3, "Ich", 0, null, page = 3, marked = "Notch")
        val clicks = Recording()
        val java = Screens.board(board, tabs, Nav.Overview, bedrock = false, clicks)
        assertEquals(
            listOf(Nav.Top(null, Nav.Overview, null, "Notch"), Nav.Top("FISHING", Nav.Overview, null, "Notch")),
            clickable(java.body.first().text).map { clicks.of(it) },
        )
        val plainBoard = Boards.of("MINING", "t", page3, "Ich", 0, null, page = 3)
        val bedrock = Screens.board(plainBoard, tabs, Nav.Overview, bedrock = true, Recording())
        assertEquals(listOf(Nav.Top(null, Nav.Overview), Nav.Top("FISHING", Nav.Overview)), bedrock.buttons.dropLast(1).takeLast(2).map { it.nav })
    }

    @Test
    fun `leaderboard - a highlighted player not on the board says why above the first page`() {
        val board = Boards.of("MINING", "t", page3.take(3), "Ich", 0, null, marked = "Notch", markNotice = "Notch hat in dieser Bestenliste keinen Platz.")
        val screen = Screens.board(board, tabs, Nav.Overview, bedrock = false, Recording())
        assertEquals("Notch hat in dieser Bestenliste keinen Platz.", plain(screen.body[1].text))
    }

    private val notch = Nav.Player("Notch", Nav.Overview)
    private val notchOverview = overview.copy(player = "Notch")

    @Test
    fun `another player - the same overview, their skills open their pages, the leaderboard at their place`() {
        val own = Screens.overview(overview, words, bedrock = false, clicks)
        val screen = Screens.overview(notchOverview, words, bedrock = false, clicks, of = notch)
        assertEquals("Skills · Notch", plain(screen.title))
        assertEquals(own.body.map { plain(it.text) }, screen.body.map { plain(it.text) })
        // The own overview's skills and leaderboard, then « Back as a tile in place of the Done footer
        val grid = own.buttons
        assertEquals(Nav.Close, own.exit!!.nav)
        assertEquals(grid.map { plain(it.label) } + "« Zurück", screen.buttons.map { plain(it.label) })
        assertEquals(grid.map { plain(it.tooltip ?: Component.empty()) }, screen.buttons.dropLast(1).map { plain(it.tooltip ?: Component.empty()) })
        assertEquals(skills.map { Nav.Skill(it.id, notch) }, screen.buttons.dropLast(2).map { it.nav })
        assertEquals(Nav.Top(null, notch, null, "Notch"), screen.buttons[screen.buttons.size - 2].nav)
        assertEquals(Nav.Overview, screen.buttons.last().nav)
        assertTrue(screen.buttons.all { it.width == 100 })
        assertTrue(screen.buttons.none { it.nav == Nav.Close || it.nav is Nav.Preferences })
        assertNull(screen.exit)
        // The same on Bedrock: no place on the buttons, as on the own overview
        val bedrock = Screens.overview(notchOverview, words, bedrock = true, clicks, of = notch)
        assertEquals(Screens.overview(overview, words, bedrock = true, clicks).buttons.map { plain(it.label) } + "« Zurück", bedrock.buttons.map { plain(it.label) })
    }

    @Test
    fun `another player - a skill they lack mcMMO's permission for is greyed out, for them`() {
        val button = Screens.skillButton(skills[0].copy(enabled = false), words, noIcon = false, clicks, notch)
        assertEquals(Nav.Again(), button.nav)
        assertTrue(Screens.UNAVAILABLE in colours(button.label))
        assertTrue(plain(button.tooltip!!).contains("Für Notch nicht freigeschaltet."))
        assertFalse(plain(button.tooltip).contains(words.noPermission))
    }

    @Test
    fun `another player's skill page - the same page, their name in the title, the leaderboard at their place`() {
        val page = SkillPage(skills[4], abilities, "Fähigkeiten", "Statistiken", listOf("§3Doppelte Drops Chance: §a12.50%"), null, 6, player = "Notch")
        val self = Nav.Skill(skills[4].id, notch)
        for (bedrock in listOf(false, true)) {
            val screen = Screens.skill(page, words, bedrock, clicks, of = notch)
            assertEquals("Bergbau · Notch", plain(screen.title).trim())
            assertEquals(listOf(Nav.Guide(skills[4].id, self), Nav.Top(skills[4].id, self, null, "Notch"), notch), screen.buttons.map { it.nav })
            assertNull(screen.exit)
            val own = Screens.skill(page.copy(player = null), words, bedrock, clicks)
            assertEquals(own.body.map { plain(it.text) }, screen.body.map { plain(it.text) })
        }
        val child = Screens.skill(page.copy(skill = skills[4].copy(child = true)), words, bedrock = false, clicks, of = notch)
        assertEquals(Nav.Again(), child.buttons[1].nav)
    }

    @Test
    fun `a guide goes back to the page it was opened from`() {
        val guide = GuidePage("MINING", "Bergbau Anleitung", guideBlocks)
        assertEquals(Nav.Skill("MINING"), Screens.guide(guide, words, bedrock = false, clicks).buttons.single().nav)
        val theirs = Nav.Skill("MINING", notch)
        assertEquals(theirs, Screens.guide(guide, words, bedrock = false, clicks, theirs).buttons.single().nav)
    }

    private val ranks = Ranks(
        title = "Platzierungen · Notch",
        lines = listOf("Gesamtlevel · Platz 1.234", "Angeln · Ohne Rang", "Bergbau · Platz 42"),
    )

    @Test
    fun `places - one line per leaderboard, plain text, the same on Bedrock`() {
        val clicks = Recording()
        val screen = Screens.ranks(ranks, clicks)
        assertEquals("Platzierungen · Notch", plain(screen.title))
        assertEquals(ranks.lines, plain(screen.body.single().text).split("\n"))
        assertTrue(screen.buttons.isEmpty())
        assertTrue(clickable(screen.body.single().text).isEmpty())
        assertFalse(Screens.HIGHLIGHT in colours(screen.body.single().text))
        assertEquals(Nav.Close, screen.exit!!.nav)
        assertEquals("Fertig", plain(screen.exit.label))
    }

    @Test
    fun `places - when the database didn't answer, the screen says so`() {
        val screen = Screens.ranks(ranks, clicks, Screens.NOT_LOADED_RANKS)
        assertEquals(Screens.NOT_LOADED_RANKS, plain(screen.body.single().text))
        assertEquals(Nav.Close, screen.exit!!.nav)
    }

    /** As Geyser's MessageTranslator writes a form's text: legacy codes, with Bedrock's own colours added. */
    private val geyser = LegacyComponentSerializer.legacySection().toBuilder().formats(
        CharacterAndFormat.defaults() - CharacterAndFormat.STRIKETHROUGH - CharacterAndFormat.UNDERLINED + listOf(
            'g' to 0xDDD605, 'h' to 0xE3D4D1, 'i' to 0xCECACA, 'j' to 0x443A3B, 'm' to 0x971607, 'n' to 0xB4684D,
            'p' to 0xDEB12D, 'q' to 0x11A036, 's' to 0x2CBAA8, 't' to 0x21497B, 'u' to 0x9A5CC6, 'v' to 0xEB7214,
        ).map { (c, rgb) -> CharacterAndFormat.characterAndFormat(c, TextColor.color(rgb)) },
    ).build()

    /**
     * Below 3:1 on the form's light grey (#C6C6C6), Bedrock's own shades included. Dark green (1.8:1) is the darkest
     * green there is, so it stays, for the tick and the bar only.
     */
    private val tooLight = "7fe6abcd9ghipnqsuv".toSet()

    /** The bar's empty part left out: it is meant to be pale. */
    private fun codes(c: Component): Set<Char> = Regex("§(.)(?!\\|)").findAll(geyser.serialize(c)).map { it.groupValues[1][0] }.toSet()

    @Test
    fun `on Bedrock the buttons' colours read on their light grey, the dark body keeps Java's`() {
        val mining = skills[4].copy(xpGain = "Erze und Steine abbauen")
        val page = SkillPage(mining, abilities, "Fähigkeiten", "Statistiken", listOf("§3Doppelte Drops: §a12 %"), "Abklingzeit 5 s", 6)
        val board = Boards.of("MINING", "t", page3, viewer = "Spieler22", ownValue = 0, ownRank = null, page = 3, marked = "Spieler25")
        val below = Boards.of("MINING", "t", (1..10).map { "Spieler$it" to 1000 - it }, viewer = "Ich", ownValue = 50, ownRank = 42)
        val original = listOf(
            Screens.overview(overview.copy(skills = skills + skills[0].copy(level = 0) + skills[1].copy(enabled = false)), words, bedrock = true, clicks),
            Screens.skill(page, words, bedrock = true, clicks),
            Screens.skill(SkillPage(salvage, emptyList(), "F", "S", emptyList(), null, 0), words, bedrock = true, clicks),
            Screens.guide(GuidePage("MINING", "Bergbau Anleitung", guideBlocks), words, bedrock = true, clicks),
            Screens.board(board, tabs, Nav.Overview, bedrock = true, clicks),
            Screens.board(below, tabs, Nav.Overview, bedrock = true, clicks),
            Screens.board(Board("MINING", "t", emptyList(), null), tabs, Nav.Overview, bedrock = true, clicks, words.noPermission),
            Screens.ranks(ranks, clicks),
            Screens.ranks(ranks, clicks, Screens.NOT_LOADED_RANKS),
        )
        val screens = original.map(Screens::forBedrock)
        for ((before, screen) in original.zip(screens)) {
            assertEquals(before.body.map { colours(it.text) }, screen.body.map { colours(it.text) })
            assertEquals(before.body.map { plain(it.text).replace("%", "%%") }, screen.body.map { plain(it.text) })
            for (label in screen.buttons.map { it.label } + listOfNotNull(screen.exit?.label)) {
                assertTrue(codes(label).none { it in tooLight }, geyser.serialize(label))
            }
        }
        val bergbau = screens[0].buttons[names.indexOf("Bergbau")].label
        assertEquals("Bergbau§8 996", geyser.serialize(bergbau))
    }

    private fun everyScreen(bedrock: Boolean): List<Screen> {
        val page = SkillPage(skills[4], abilities, "Fähigkeiten", "Statistiken", emptyList(), null, 6)
        val board = Boards.of("MINING", "t", page3, viewer = "Ich", ownValue = 0, ownRank = null, page = 3, hasNext = true)
        return listOf(
            Screens.overview(overview, words, bedrock, clicks),
            Screens.overview(overview.copy(settings = true), words, bedrock, clicks),
            Screens.overview(notchOverview, words, bedrock, clicks, of = notch),
            Screens.skill(page, words, bedrock, clicks),
            Screens.skill(page, words, bedrock, clicks, of = notch),
            Screens.guide(GuidePage("MINING", "Bergbau Anleitung", guideBlocks), words, bedrock, clicks),
            Screens.board(board, tabs, Nav.Skill("MINING"), bedrock, clicks),
            Screens.board(Board("MINING", "t", emptyList(), null), tabs, Nav.Overview, bedrock, clicks, words.noPermission),
            Screens.ranks(ranks, clicks),
        )
    }

    @Test
    fun `Escape and Bedrock's X close the whole menu - « Back is a button, never the exit`() {
        for (bedrock in listOf(false, true)) {
            for (screen in everyScreen(bedrock)) {
                val exit = screen.exit
                assertTrue(exit == null || exit.nav == Nav.Close, plain(screen.title))
                assertTrue(screen.buttons.isNotEmpty() || exit != null, plain(screen.title))
                val backs = screen.buttons.filter { plain(it.label) == "« Zurück" }
                val last = screen.buttons.lastOrNull()
                when {
                    exit != null -> assertTrue(backs.isEmpty())
                    // Without a footer the last tile is the way out: « Back, or Done on the own overview
                    last?.nav == Nav.Close -> {
                        assertEquals("Fertig", plain(last.label), plain(screen.title))
                        assertTrue(backs.isEmpty(), plain(screen.title))
                    }
                    else -> assertEquals(listOf(last), backs, plain(screen.title))
                }
            }
        }
    }

    @Test
    fun `on Bedrock a tap lets the form close, on Java the dialog stays until the next one replaces it`() {
        for (screen in everyScreen(bedrock = true)) {
            assertFalse(screen.closeOnClick)
            assertTrue(Screens.forBedrock(screen).closeOnClick)
        }
        assertTrue(everyScreen(bedrock = false).none { it.closeOnClick })
    }

    @Test
    fun `on Java every title is behind 30 px of bold default-font spaces, the rest of the screen as built`() {
        for (screen in everyScreen(bedrock = false)) {
            val java = Screens.forJava(screen)
            assertEquals(screen.copy(title = java.title), java)
            val (spacer, title) = java.title.children()
            assertEquals(screen.title, title)
            spacer as TextComponent
            assertEquals(" ".repeat(Screens.TITLE_SPACER / 5), spacer.content())
            assertEquals(TextDecoration.State.TRUE, spacer.decoration(TextDecoration.BOLD))
            // plain text in the default font: nothing a resource pack has to supply
            assertNull(spacer.font())
            assertTrue(spacer.children().isEmpty())
            // the bold is the spacer's own: nothing on the parent the title would inherit
            assertNull(java.title.color())
            assertTrue(java.title.decorations().values.none { it == TextDecoration.State.TRUE })
        }
    }

    @Test
    fun `on Bedrock the title gets no spacer - the form has no warning button`() {
        for (screen in everyScreen(bedrock = true)) {
            assertEquals(Screens.percents(screen.title), Screens.forBedrock(screen).title)
        }
    }

    @Test
    fun `on Bedrock every percent sign is doubled, which the client shows as one - Java keeps it single`() {
        val page = SkillPage(skills[4], abilities, "Fähigkeiten", "Statistiken", listOf("§3Doppelte Drops Chance: §a12.50%"), null, 6)
        val java = Screens.skill(page, words, bedrock = true, clicks)
        val bedrock = Screens.forBedrock(java)
        val before = java.body.joinToString("\n") { plain(it.text) }
        val after = bedrock.body.joinToString("\n") { plain(it.text) }
        assertTrue(before.contains("27 %") && before.contains("12.50%"), before)
        assertFalse(before.contains("%%"), before)
        assertTrue(after.contains("27 %%") && after.contains("Doppelte Drops Chance: 12.50%%"), after)
        assertEquals(before.count { it == '%' } * 2, after.count { it == '%' })
        assertTrue(Regex("(?<!%)%(?!%)").find(geyser.serialize(bedrock.body.map { it.text }.let(::lines))) == null)

        val labelled = Screen(text("50 % XP"), emptyList(), listOf(button("Rabatt 10%")), 1, exit = button("100 %"))
        val form = Screens.forBedrock(labelled)
        assertEquals("50 %% XP", plain(form.title))
        assertEquals("Rabatt 10%%", plain(form.buttons.single().label))
        assertEquals("100 %%", plain(form.exit!!.label))
        assertEquals(Component.text("ohne Prozent"), Screens.percents(Component.text("ohne Prozent")))
    }

    private fun lines(lines: List<Component>): Component = Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines)

    private fun text(s: String): Component = Component.text(s)

    private fun button(label: String) = Button(Component.text(label), Component.text("Tooltip 5 %"), 100, Nav.Again(), Key.key("mcmmo-gui", "test"))

    @Test
    fun `on Java the colours stay as they are`() {
        val screen = Screens.overview(overview, words, bedrock = false, clicks)
        assertTrue(Screens.SOFT in colours(screen.buttons[names.indexOf("Bergbau")].label))
        assertNull(screen.body.single().text.color())
    }

    @Test
    fun `below 1_21_9 no screen has a sprite or a head, not even inside a title or a tooltip`() {
        Screens.features = de.devsylum.mcmmogui.platform.Features(objects = false, itemAtlas = false)
        try {
            fun all(screen: Screen) = listOfNotNull(screen.title, screen.exit?.label) + screen.body.map { it.text } + screen.buttons.flatMap { listOfNotNull(it.label, it.tooltip) }
            val page = SkillPage(skills[4], emptyList(), "Fähigkeiten", "Statistiken", emptyList(), null, 3)
            val board = Boards.of("MINING", "t", (1..10).map { "P$it" to it }, "Ich", 5, 42)
            val tabs = listOf(Tab(null, "Gesamt", null), Tab("MINING", "Bergbau", "iron_pickaxe"))
            val screens = listOf(
                Screens.overview(overview, words, bedrock = false, clicks),
                Screens.skill(page, words, bedrock = false, clicks),
                Screens.board(board, tabs, Nav.Overview, bedrock = false, clicks),
            )
            for (screen in screens) assertTrue(all(screen).none(::hasObject), plain(screen.title))
        } finally {
            Screens.features = de.devsylum.mcmmogui.platform.Features.ALL
        }
    }

    @Test
    fun `the skill page's and the overview's greyed-out buttons give Bedrock their reason too`() {
        val child = Screens.skill(SkillPage(skills[4].copy(child = true), abilities, "F", "S", emptyList(), null, 0), words, bedrock = true, clicks)
        val board = Screens.forBedrock(child).buttons.single { plain(it.label).startsWith(Screens.LEADERBOARD) }
        assertEquals(Screens.LEADERBOARD + Screens.MORE + "\n" + Screens.NO_BOARD, plain(board.label))
        val tile = Screens.forBedrock(Screens.overview(overview.copy(skills = listOf(skills[0].copy(enabled = false))), words, bedrock = true, clicks))
        assertTrue(plain(tile.buttons.first().label).endsWith("\n" + words.noPermission), plain(tile.buttons.first().label))
        // Java: the tooltip, as before
        assertNull(Screens.overview(overview, words, bedrock = false, clicks).buttons.first().reason)
    }

    @Test
    fun `an empty leaderboard says so in the text colour, not as a side note`() {
        val board = Boards.of("MINING", "t", emptyList(), "Ich", 0, null)
        assertEquals(listOf(Screens.TEXT), colours(Screens.boardLines(board, bedrock = false)))
    }

    @Test
    fun `a greyed-out button's reason - in the tooltip on Java, a dark red second line on Bedrock`() {
        val reason = Component.text("Nur der Anführer", Screens.UNAVAILABLE_HINT)
        val button = Button(Component.text("+ Einladen", Screens.UNAVAILABLE), reason, 110, Nav.Again("Nur der Anführer"), Key.key("mcmmo-gui", "t"), reason)
        val screen = Screen(Component.text("t"), emptyList(), listOf(button), 4, exit = null)
        assertEquals("+ Einladen", plain(screen.buttons.single().label))
        val bedrock = Screens.forBedrock(screen).buttons.single().label
        assertEquals("+ Einladen\nNur der Anführer", plain(bedrock))
        assertTrue(NamedTextColor.DARK_RED in colours(bedrock))
        assertFalse(NamedTextColor.RED in colours(bedrock))
    }

    @Test
    fun `the overview's party link - beside Settings under the power level on Java, a tile beside Settings on Bedrock, never on another player's`() {
        val party = PartyNav.Home(Nav.Overview)
        val link = PartyLink("Party: Bergwerk", party)
        val settings = overview.copy(settings = true)
        val java = Screens.overview(settings, words, bedrock = false, clicks, party = link)
        assertEquals(20, java.buttons.size)
        assertTrue(java.buttons.none { it.nav is PartyNav || it.nav is Nav.Preferences })
        assertEquals(
            listOf("Gesamtlevel 12.345 · Platz 7", "Party: Bergwerk" + Screens.MORE + " · " + Extras.PREFERENCES + Screens.MORE),
            plain(java.body.single().text).split("\n"),
        )
        // Main's link style for both, main's separator between them
        val shownParts = shown(java.body.single().text)
        assertEquals(Screens.LINK, shownParts.single { it.first == "Party: Bergwerk" + Screens.MORE }.second)
        assertEquals(Screens.LINK, shownParts.single { it.first == Extras.PREFERENCES + Screens.MORE }.second)
        assertEquals(Screens.FAINT, shownParts.last { it.first == " · " }.second)
        // Party alone where Settings has nothing to show
        val alone = Screens.overview(overview, words, bedrock = false, clicks, party = link)
        assertEquals(listOf("Gesamtlevel 12.345 · Platz 7", "Party: Bergwerk" + Screens.MORE), plain(alone.body.single().text).split("\n"))
        val bedrock = Screens.overview(settings, words, bedrock = true, clicks, party = link)
        assertEquals(22, bedrock.buttons.size)
        assertEquals(listOf(Nav.Top(null, Nav.Overview), party, Nav.Preferences(Nav.Overview)), bedrock.buttons.takeLast(3).map { it.nav })
        assertEquals("Party: Bergwerk" + Screens.MORE, plain(bedrock.buttons[bedrock.buttons.size - 2].label))
        assertTrue(bedrock.buttons.all { it.width == 100 })
        assertEquals("Gesamtlevel 12.345 · Platz 7", plain(bedrock.body.single().text))
        val bedrockAlone = Screens.overview(overview, words, bedrock = true, clicks, party = link)
        assertEquals(party, bedrockAlone.buttons.last().nav)
        val other = Screens.overview(notchOverview.copy(settings = true), words, bedrock = false, clicks, of = notch, party = link)
        assertFalse(plain(other.body.single().text).contains("Bergwerk"))
        assertTrue(other.buttons.none { it.nav is PartyNav })
        val otherBedrock = Screens.overview(notchOverview.copy(settings = true), words, bedrock = true, clicks, of = notch, party = link)
        assertTrue(otherBedrock.buttons.none { it.nav is PartyNav || it.nav is Nav.Preferences })
    }


    @Test
    fun `leaderboard - an online player's head with their skin, the others looked up by the client`() {
        val mojang = java.util.UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")
        val other = java.util.UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6")
        val board = Boards.of(
            "MINING", "t", listOf("Notch" to 1000, "jeb_" to 900, "Lichtung" to 800), "Ich", 0, null,
            uuidOf = { mapOf("Notch" to mojang, "jeb_" to other)[it] },
        ) { name -> if (name == "Notch") Skin("dGV4dHVyZXM=", "c2ln") else null }
        assertEquals(listOf(Skin("dGV4dHVyZXM=", "c2ln"), null, null), board.rows.map { it.skin })
        val java = Screens.board(board, tabs, Nav.Overview, bedrock = false, clicks)
        fun objects(x: Component): List<ObjectComponent> = (if (x is ObjectComponent) listOf(x) else emptyList()) + x.children().flatMap(::objects)
        val heads = java.body.flatMap { objects(it.text) }.map { it.contents() as net.kyori.adventure.text.`object`.PlayerHeadObjectContents }
        assertEquals(3, heads.size)
        assertEquals(listOf(1, 0, 0), heads.map { it.profileProperties().size })
        assertEquals(listOf(other, null), heads.drop(1).map { it.id() })
        assertEquals(listOf(null, "Lichtung"), heads.drop(1).map { it.name() })
        assertTrue(heads.none { it.name() != null && it.id() != null && it.profileProperties().isEmpty() }, "$heads")
    }

    private fun face(c: Component): net.kyori.adventure.text.`object`.PlayerHeadObjectContents {
        fun find(x: Component): ObjectComponent? = x as? ObjectComponent ?: x.children().firstNotNullOfOrNull(::find)
        return checkNotNull(find(c)).contents() as net.kyori.adventure.text.`object`.PlayerHeadObjectContents
    }
}
