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
    fun `Chinese and Japanese lines join without a space, Korean and Latin ones with one`() {
        // zh_CN as mcMMO writes it, half-width punctuation; a break mid-sentence, after "." and before a Latin word
        val zhCN = "§3如何使用暴走钻头:\n§e一旦进入这种状态,你约有4秒的时间让工具\n§e点击与挖掘技能兼容的方块,\n" +
            "§e这样就会激活暴走钻头技能.\n§e它能让你远距离引爆TNT.\n§e只有这样\n§eTNT 才能"
        assertEquals(
            listOf(
                Guide.Block(true, "如何使用暴走钻头:"),
                Guide.Block(false, "一旦进入这种状态,你约有4秒的时间让工具点击与挖掘技能兼容的方块,这样就会激活暴走钻头技能.它能让你远距离引爆TNT. 只有这样 TNT 才能"),
            ),
            Guide.blocks(zhCN),
        )
        // zh_TW: full-width marks, a translator's space after one goes as well
        assertEquals(
            listOf("掉落頻率取決於寶藏的稀有度和你的淘金者階級。階級越高，找到好寶藏的機率就越大。例如 ：拆解鐵鎬"),
            Guide.blocks("§e掉落頻率取決於寶藏的稀有度\n§e和你的淘金者階級。階級越高，\n§e找到好寶藏的機率就越大。\n§e例如 ： 拆解鐵鎬").map { it.text },
        )
        val jaJP = "§3採掘について：\n§eスーパーブレイカーは、採掘スキルに結びついた\n§eクールダウン付きのアビリティです。\n§e土と砂利では\n§e見つかる宝が違います。"
        assertEquals(
            listOf(
                Guide.Block(true, "採掘について："),
                Guide.Block(false, "スーパーブレイカーは、採掘スキルに結びついたクールダウン付きのアビリティです。土と砂利では見つかる宝が違います。"),
            ),
            Guide.blocks(jaJP),
        )
        assertEquals(listOf("채광은 돌과 광석을 캐는 기술입니다. 경험치를 얻으려면"), Guide.blocks("§e채광은 돌과 광석을\n§e캐는 기술입니다.\n§e경험치를 얻으려면").map { it.text })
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

    @Test
    fun `chances - up to two decimals, never zero for one above nothing, in the language's format`() {
        assertEquals("3,5 %", Format.chance(3.5))
        assertEquals("0,01 %", Format.chance(0.01))
        assertEquals("0,01 %", Format.chance(0.0001))
        assertEquals("8,61 %", Format.chance(8.6125))
        assertEquals("0 %", Format.chance(0.0))
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("2.75 %", Format.chance(2.75))
    }

    @Test
    fun `odds - two significant figures, 1 in 1 for a sure thing`() {
        assertEquals(12, Format.odds(8.61))
        assertEquals(12_000, Format.odds(0.1 / 12))
        assertEquals(760, Format.odds(0.1316))
        assertEquals(1, Format.odds(100.0))
        assertEquals(2, Format.odds(50.0))
        assertEquals(0, Format.odds(0.0))
        assertEquals("1\u00A0von\u00A012.000", Format.oneIn(0.1 / 12))
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("1\u00A0in\u00A012,000", Format.oneIn(0.1 / 12))
    }

    @Test
    fun `odds never break across a line, in any bundled language`() {
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            val odds = Format.oneIn(0.1 / 12)
            assertTrue(' ' !in odds, "$name: $odds")
        }
        Texts.current = Texts.load(java.util.Locale.US)
    }

    @Test
    fun `rates and durations - the plugin's decimal sign, mcMMO's 1_5x not copied`() {
        assertEquals("×1,5", Format.rate(1.5))
        assertEquals("×2", Format.rate(2.0))
        assertEquals("×1,1", Format.rate(1.1000000238418579))
        // The units are the locale's
        assertEquals("1 Std. 20 Min.", Format.duration(80 * 60_000L))
        assertEquals("5 Min.", Format.duration(5 * 60_000L + 59_000))
        assertEquals("2 Std.", Format.duration(120 * 60_000L))
        assertEquals("2 Tg. 3 Std.", Format.duration((51 * 60 + 7) * 60_000L))
        assertEquals("3 Tg.", Format.duration(72 * 60 * 60_000L))
        assertEquals("50 %", Format.wholePercent(50))
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("×1.5", Format.rate(1.5))
        assertEquals("1 h 20 min", Format.duration(80 * 60_000L))
        assertEquals("2 d 3 h", Format.duration((51 * 60 + 7) * 60_000L))
        assertEquals("1,234 d", Format.duration(1234L * 24 * 60 * 60_000L))
    }
}
