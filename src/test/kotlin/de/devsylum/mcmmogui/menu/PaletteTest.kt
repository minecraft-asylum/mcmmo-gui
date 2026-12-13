package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.icon
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.`object`.ObjectContents
import org.bukkit.configuration.file.YamlConfiguration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PaletteTest {

    private val clicks = Clicks { Key.key("mcmmo-gui", "test") }
    private val parchment = Palette(
        text = TextColor.color(0x3B2A1A), highlight = TextColor.color(0x9A2A1A), link = NamedTextColor.DARK_BLUE,
        soft = TextColor.color(0x6B5A48), faint = TextColor.color(0x9C8B78),
    )

    /** Each piece of text with the colour it shows in: its own, else its parent's, else null (the client's). */
    private fun shown(c: Component, inherited: TextColor? = null): List<Pair<String, TextColor?>> = buildList {
        val colour = c.color() ?: inherited
        if (c is net.kyori.adventure.text.TextComponent && c.content().isNotEmpty()) add(c.content() to colour)
        if (c is ObjectComponent) add("<icon>" to colour)
        c.children().forEach { addAll(shown(it, colour)) }
    }

    @Test
    fun `colour names, hex codes with or without #, grey for gray, and nothing else`() {
        assertEquals(NamedTextColor.GOLD, Palette.parse("gold"))
        assertEquals(NamedTextColor.DARK_GRAY, Palette.parse(" Dark_Grey "))
        assertEquals(TextColor.color(0x8FD8F0), Palette.parse("#8fd8f0"))
        assertEquals(TextColor.color(0x54D6C8), Palette.parse("54D6C8"))
        assertNull(Palette.parse("orange"))
        assertNull(Palette.parse("#FFF"))
        assertNull(Palette.parse("&6"))
    }

    @Test
    fun `config - each key on its own, a missing one keeps the default, a wrong one too and says so`() {
        val warnings = mutableListOf<String>()
        val palette = Palette.of(mapOf("highlight" to "#54D6C8", "soft" to "beige", "link" to null), warnings::add)
        assertEquals(Palette.DEFAULT.copy(highlight = TextColor.color(0x54D6C8)), palette)
        assertEquals(1, warnings.size)
        assertTrue(warnings.single().startsWith("colors.soft: \"beige\""), warnings.single())
        assertTrue(warnings.single().endsWith("using gray"), warnings.single())
        assertEquals(Palette.DEFAULT, Palette.of(emptyMap()))
    }

    @Test
    fun `config - spotlight is gold unless set, also where highlight is set, and none is no colour`() {
        assertEquals(NamedTextColor.GOLD, Palette.DEFAULT.spotlight)
        assertEquals(NamedTextColor.GOLD, Palette.of(mapOf("highlight" to "#54D6C8")) { throw AssertionError(it) }.spotlight)
        assertEquals(NamedTextColor.LIGHT_PURPLE, Palette.of(mapOf("spotlight" to "light_purple")).spotlight)
        val warnings = mutableListOf<String>()
        assertEquals(Palette.DEFAULT, Palette.of(mapOf("spotlight" to "none"), warnings::add))
        assertTrue(warnings.single().startsWith("colors.spotlight: \"none\"") && warnings.single().endsWith("using gold"), warnings.single())
    }

    @Test
    fun `config - numbers is gray unless set, also where soft is set`() {
        assertEquals(NamedTextColor.GRAY, Palette.DEFAULT.numbers)
        assertEquals(NamedTextColor.GRAY, Palette.of(mapOf("soft" to "#6B5A48")) { throw AssertionError(it) }.numbers)
        assertEquals(NamedTextColor.AQUA, Palette.of(mapOf("numbers" to "aqua")).numbers)
    }

    @Test
    fun `config file - an unquoted #RRGGBB, which YAML reads as a comment, is said, but an older file without colors is fine`() {
        fun loaded(file: String) = YamlConfiguration().apply {
            setDefaults(YamlConfiguration().apply { loadFromString(javaClass.classLoader.getResource("config.yml")!!.readText()) })
            options().copyDefaults(true)
            loadFromString(file)
        }
        val warnings = mutableListOf<String>()
        val file = "colors:\n  text: #3B2A1A\n  highlight: \"#9A2A1A\"\n  link: dark_blue\n  soft: gray\n  faint: dark_gray\n  spotlight: gold\n  numbers: gray\n"
        val palette = Palette.read(loaded(file), warnings::add)
        assertEquals(Palette.DEFAULT.copy(highlight = TextColor.color(0x9A2A1A), link = NamedTextColor.DARK_BLUE), palette)
        assertTrue(warnings.single().startsWith("colors.text: ") && "needs quotes" in warnings.single(), warnings.toString())

        warnings.clear()
        assertEquals(Palette.DEFAULT, Palette.read(loaded("icons: true\n"), warnings::add))
        assertEquals(emptyList(), warnings)
    }

    @Test
    fun `the config's defaults are today's colours`() {
        val config = javaClass.classLoader.getResourceAsStream("config.yml")!!.bufferedReader().readText()
        val values = Palette.KEYS.associateWith { key ->
            Regex("""^  $key: (.+)$""", RegexOption.MULTILINE).find(config)!!.groupValues[1].trim().removeSurrounding("\"")
        }
        assertEquals(Palette.DEFAULT, Palette.of(values) { throw AssertionError(it) })
    }

    @Test
    fun `screens built for a palette take its colours, outside one the configured`() {
        val ability = listOf(Ability("Sprengbergbau", "TNT", rank = 2, maxRank = 8, unlockLevel = 100, nextLevel = 250))
        val words = LocaleTest.germanWords
        val built = Palette.using(parchment) { Screens.abilityLines(ability, words) }.single()
        assertTrue(parchment.highlight in shown(built).map { it.second })
        assertTrue(NamedTextColor.GOLD !in shown(built).map { it.second })
        assertEquals(NamedTextColor.GOLD, Screens.HIGHLIGHT)
        try {
            Palette.configured = parchment
            assertEquals(parchment.highlight, Screens.HIGHLIGHT)
            // Bedrock's screens are built for the default
            assertEquals(NamedTextColor.GOLD, Palette.using(Palette.DEFAULT) { Screens.HIGHLIGHT })
        } finally {
            Palette.configured = Palette.DEFAULT
        }
    }

    @Test
    fun `a Java viewer gets the configured palette and its text colour, a Bedrock viewer the defaults`() {
        val ability = listOf(Ability("Sprengbergbau", "TNT", rank = 2, maxRank = 8, unlockLevel = 100, nextLevel = 250))
        val build = { Screen(text("Bergbau"), listOf(Body(Screens.abilityLines(ability, LocaleTest.germanWords).single(), 340)), emptyList(), 1, exit = null) }

        val java = SkillMenu.styled(bedrock = false, parchment, build)
        // the title behind the Java spacer (Screens.forJava), in the text colour
        assertEquals(Screens.centredTitle(text("Bergbau", parchment.text)), java.title)
        val javaColours = shown(java.body.single().text).map { it.second }
        assertTrue(parchment.highlight in javaColours && NamedTextColor.GOLD !in javaColours, javaColours.toString())

        val bedrock = SkillMenu.styled(bedrock = true, parchment, build)
        assertNull(bedrock.title.color())
        val bedrockColours = shown(bedrock.body.single().text).map { it.second }
        assertTrue(NamedTextColor.GOLD in bedrockColours && parchment.highlight !in bedrockColours, bedrockColours.toString())
    }

    @Test
    fun `the default text colour leaves the screen as it is`() {
        val screen = Screen(text("Bergbau"), listOf(Body(text("x"), 340)), emptyList(), 2, exit = null)
        assertSame(screen, Palette.DEFAULT.apply(screen))
    }

    @Test
    fun `another text colour goes where the screen leaves it to the client, tooltips included, never onto an icon`() {
        val sprite = icon(ObjectContents.sprite(Key.key("items"), Key.key("item/iron_pickaxe")))
        val tile = Component.textOfChildren(sprite, text(" "), Component.textOfChildren(text("Bergbau"), text(" 996", Screens.SOFT)))
        val hover = Component.textOfChildren(text("Level 996"), text(" · Platz 5", Screens.SOFT))
        val body = Component.textOfChildren(text("Sprengbergbau").hoverEvent(HoverEvent.showText(hover)), text(" · Rang 2/8", Screens.SOFT))
        val button = Button(tile, Screens.header("Bergbau"), 100, Nav.Overview, clicks.key(Nav.Overview))
        val screen = parchment.apply(Screen(text("Fähigkeiten"), listOf(Body(body, 340)), listOf(button), 4, exit = null))

        assertEquals(listOf("Fähigkeiten" to parchment.text), shown(screen.title))
        val label = shown(screen.buttons.single().label)
        assertEquals(listOf("<icon>" to null, " " to parchment.text, "Bergbau" to parchment.text, " 996" to NamedTextColor.GRAY), label)
        // Set explicitly in the text colour (header) or already coloured: as built
        assertEquals(listOf("Bergbau" to NamedTextColor.WHITE), shown(screen.buttons.single().tooltip!!))
        val line = screen.body.single().text
        assertEquals(listOf("Sprengbergbau" to parchment.text, " · Rang 2/8" to NamedTextColor.GRAY), shown(line))
        val tip = line.children().first().hoverEvent()!!.value() as Component
        assertEquals(listOf("Level 996" to parchment.text, " · Platz 5" to NamedTextColor.GRAY), shown(tip))
    }
}
