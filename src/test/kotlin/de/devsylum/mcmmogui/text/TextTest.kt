package de.devsylum.mcmmogui.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextTest {

    @kotlin.test.BeforeTest
    fun german() {
        Texts.current = Texts.load(java.util.Locale.GERMANY)
    }

    @kotlin.test.AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    @Test
    fun `colour codes go, the words stay`() {
        assertEquals("Gesamtlevel: 12", Legacy.strip("§4Gesamtlevel: §a12"))
        assertEquals("Rot", Legacy.strip("§x§f§f§0§0§0§0Rot"))
    }

    @Test
    fun `chat headers lose their decoration`() {
        assertEquals("Bergbau Anleitung", Legacy.headerTitle("§6-=§aBergbau Anleitung§6=-"))
        assertEquals("mcMMO Bergbau Bestenliste", Legacy.headerTitle("--mcMMO §9Bergbau§e Bestenliste--"))
    }

    @Test
    fun `stat lines split into label and value`() {
        assertEquals("Doppelte Drops Chance" to "12.50%", Legacy.labelValue("§3Doppelte Drops Chance: §a12.50%"))
        assertEquals("Gesperrt bis Level 10" to null, Legacy.labelValue("§7Gesperrt bis Level 10"))
    }

    @Test
    fun `a missing key comes back as !key!`() {
        assertTrue(Legacy.missing("!Guides.Smelting.Section.9!"))
        assertFalse(Legacy.missing("Bergbau"))
    }

    @Test
    fun `numbers the German way`() {
        assertEquals("1.234.567", Format.number(1234567))
        assertEquals("0", Format.number(0))
    }

    @Test
    fun `percent never claims 0 or 100 when it isn't`() {
        assertEquals("1 %", Format.percent(0.001))
        assertEquals("99 %", Format.percent(0.999))
        assertEquals("50 %", Format.percent(0.5))
        assertEquals(0.0, Format.fraction(5, 0))
    }

    @Test
    fun `a guide section becomes paragraphs, chat line breaks joined`() {
        val section = "§3Über Bergbau:\n§eIm Bergbau musst du Steine und Erze sammeln. Du erhältst\n§eab und zu zusätzliche Drops.\n\n" +
            "§3XP-Zuwachs:\n§eUm Erfahrung zu sammeln musst du mit der Spitzhacke abbauen.\n§eNur bestimmte Blöcke geben XP."
        assertEquals(
            listOf(
                Guide.Block(true, "Über Bergbau:"),
                Guide.Block(false, "Im Bergbau musst du Steine und Erze sammeln. Du erhältst ab und zu zusätzliche Drops."),
                Guide.Block(true, "XP-Zuwachs:"),
                Guide.Block(false, "Um Erfahrung zu sammeln musst du mit der Spitzhacke abbauen. Nur bestimmte Blöcke geben XP."),
            ),
            Guide.blocks(section),
        )
    }

    @Test
    fun `a line in another colour is a paragraph of its own`() {
        val blocks = Guide.blocks("§eText eins\n§cAchtung!\n§eText zwei")
        assertEquals(listOf("Text eins", "Achtung!", "Text zwei"), blocks.map { it.text })
    }

    @Test
    fun `every skill icon has a sprite`() {
        for (item in listOf("feather", "brewing_stand", "bow", "iron_axe", "crossbow", "iron_shovel", "fishing_rod", "wheat", "mace",
            "iron_pickaxe", "iron_block", "gold_block", "furnace", "iron_spear", "iron_sword", "bone", "trident", "leather", "copper_axe", "oak_sign", "book")) {
            assertTrue(Sprites.of(item) != null, item)
        }
        assertNull(Sprites.of("no_such_item"))
    }
}
