package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.KeybindComponent
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The treasure views, Settings, the boost lines, and the lines and buttons that lead to them. German, as ScreensTest. */
class ExtrasTest {

    @kotlin.test.BeforeTest
    fun german() {
        Texts.current = Texts.load(java.util.Locale.GERMANY)
    }

    @kotlin.test.AfterTest
    fun english() {
        Texts.current = Texts.load(java.util.Locale.US)
    }

    /** Each key names its target, so a test can find what a click or a link leads to. */
    private val targets = mutableMapOf<Key, Nav>()
    private val clicks = Clicks { nav -> Key.key("mcmmo-gui", "t${targets.size}").also { targets[it] = nav } }

    private val words = LocaleTest.germanWords

    private fun plain(c: Component): String = buildString {
        fun walk(x: Component) {
            if (x is TextComponent) append(x.content())
            if (x is TranslatableComponent) append("{${x.key()}}")
            if (x is KeybindComponent) append("[${x.keybind()}]")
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

    private fun objects(c: Component): List<ObjectComponent> = buildList {
        fun walk(x: Component) {
            if (x is ObjectComponent) add(x)
            x.children().forEach(::walk)
        }
        walk(c)
    }

    private fun decorations(c: Component): Set<TextDecoration> = buildSet {
        fun walk(x: Component) {
            addAll(x.decorations().filterValues { it == TextDecoration.State.TRUE }.keys)
            x.children().forEach(::walk)
        }
        walk(c)
    }

    private fun body(screen: Screen): String = screen.body.joinToString("\n") { plain(it.text) }

    /** Where a link in [c] leads, or null. */
    private fun linkTarget(c: Component): Nav? {
        val click = c.clickEvent() ?: return c.children().firstNotNullOfOrNull(::linkTarget)
        assertEquals(ClickEvent.Action.CUSTOM, click.action())
        return targets[(click.payload() as ClickEvent.Payload.Custom).key()]
    }

    // ---------- Treasures ----------

    private fun item(id: String, amount: Int = 1, chance: Double? = null) =
        TreasureItem(id, "item.minecraft.$id", amount, chance = chance)

    /** A Splash Potion of Healing as McmmoExtras copies it: named and coloured by its potion. */
    private val healing = TreasureItem(
        "splash_potion", Potions.translationKey("item.minecraft.splash_potion", "healing"), chance = 1.0,
        tint = Potions.color(null, listOf(Potions.Effect(0xF82423, 0))),
    )

    /** mcMMO's default fishing treasures at RetroMode rank 3 (Fishing 420), three rarities shortened. */
    private val fishing = TreasurePage(
        kind = TreasureKind.FISHING,
        name = "Schatz-Jäger",
        rank = 3,
        maxRank = 8,
        level = 420,
        nextLevel = 500,
        chance = 3.5 + 2.75 + 1.0,
        rows = listOf(
            TreasureRow(Component.text("Üblich"), NamedTextColor.WHITE, 3.5, listOf(item("leather_boots"), item("wooden_sword"), item("lapis_lazuli", 20))),
            TreasureRow(Component.text("Unüblich"), NamedTextColor.GREEN, 2.75, listOf(item("iron_ingot", 5), item("potion"))),
            TreasureRow(Component.text("Selten"), NamedTextColor.BLUE, 1.25, emptyList()),
            TreasureRow(Component.text("Episch"), NamedTextColor.LIGHT_PURPLE, 1.0, listOf(item("diamond", 5))),
        ),
    )

    private val back = Nav.Skill("FISHING")

    @Test
    fun `treasures - title with the rank, where the player stands, the total, then each rarity with its icons`() {
        val screen = Extras.treasures(fishing, words, bedrock = false, clicks, back)
        assertEquals("Schatz-Jäger · Rang: 3/8", plain(screen.title).trim())
        assertEquals(1, objects(screen.title).size)
        val lines = body(screen).split("\n")
        assertEquals("Nächstes Upgrade bei Level 500", lines[0])
        assertEquals("Ein Schatz in 7,25 % deiner Fänge (etwa 1\u00A0von\u00A014)", lines[1])
        // A rarity without items is left out, of the rows and the total
        assertEquals(
            listOf("Üblich 3,5 % · je etwa 1\u00A0von\u00A086", "", "Unüblich 2,75 % · je etwa 1\u00A0von\u00A073", "", "Episch 1 % · je etwa 1\u00A0von\u00A0100", ""),
            lines.drop(2).map { it.trim() },
        )
        assertEquals(listOf(back), screen.buttons.map { it.nav })
        assertNull(screen.exit)
    }

    @Test
    fun `treasures - Common and every chance in white, the other rarities in mcMMO's colours`() {
        val rows = Extras.treasures(fishing, words, bedrock = false, clicks, back).body[1].text
        val common = Extras.rowLine(TreasureKind.FISHING, fishing.rows[0])
        // The name and the rate, then the soft connecting words around the odds, which are white again
        assertEquals(listOf(NamedTextColor.WHITE, NamedTextColor.WHITE, Screens.SOFT, Screens.SOFT, NamedTextColor.WHITE), colours(common))
        assertEquals(NamedTextColor.GREEN, colours(Extras.rowLine(TreasureKind.FISHING, fishing.rows[1])).first())
        assertFalse(NamedTextColor.GRAY in colours(rows).filter { it != Screens.SOFT })
    }

    @Test
    fun `treasures - each icon a sibling of the text, its hover the item and amount, leather in its dye`() {
        val icons = Extras.iconLine(TreasureKind.FISHING, fishing.rows[0])
        val sprites = objects(icons)
        assertEquals(3, sprites.size)
        assertTrue(icons.children().containsAll(sprites), "icons are the line's own children")
        assertEquals(Extras.LEATHER, sprites[0].color())
        assertNull(sprites[1].color())
        val hover = sprites[2].hoverEvent()!!.value() as Component
        assertEquals("{item.minecraft.lapis_lazuli} ×20\nÜblich", plain(hover))
        // An item without an icon is named after the icons
        val row = TreasureRow(Component.text("Wesen"), items = listOf(item("bone"), item("dragon_head")))
        assertEquals(" {item.minecraft.dragon_head}", plain(Extras.iconLine(TreasureKind.SHAKE, row)))
    }

    @Test
    fun `potions - the bottle's sprite in the potion's colour, Minecraft's name for that potion in its hover`() {
        val witch = TreasureRow(Component.text("Hexe"), items = listOf(item("glass_bottle", chance = 7.0), healing))
        val icons = objects(Extras.iconLine(TreasureKind.SHAKE, witch))
        assertEquals(2, icons.size, "no names after the icons")
        assertEquals(TextColor.color(0xF82423), icons[1].color())
        assertEquals("{item.minecraft.splash_potion.effect.healing}", plain(icons[1].hoverEvent()!!.value() as Component).substringBefore('\n'))
        // Its list names it the same way
        val page = fishing.copy(kind = TreasureKind.SHAKE, rows = listOf(witch))
        assertTrue(body(Extras.treasureRow(page, 0, words, clicks, Nav.Treasures(TreasureKind.SHAKE, back))!!).contains("{item.minecraft.splash_potion.effect.healing}"))
        // A potion whose data couldn't be read is drawn as the client draws one without: water blue
        assertEquals(TextColor.color(Potions.BASE_COLOR), objects(Extras.iconLine(TreasureKind.FISHING, fishing.rows[1]))[1].color())
    }

    @Test
    fun `mob heads - each a face from Mojang's head account, its name in the hover`() {
        val row = TreasureRow(Component.text("Zombie"), items = listOf(item("rotten_flesh"), item("zombie_head")))
        val icons = objects(Extras.iconLine(TreasureKind.SHAKE, row))
        assertEquals(2, icons.size)
        val head = icons[1].contents() as net.kyori.adventure.text.`object`.PlayerHeadObjectContents
        assertEquals("MHF_Zombie", head.name())
        val textures = String(java.util.Base64.getDecoder().decode(head.profileProperties().single().value()))
        assertTrue(textures.contains("textures.minecraft.net/texture/"), textures)
        assertNull(icons[1].color(), "a head takes no tint")
        assertEquals("{item.minecraft.zombie_head}", plain(icons[1].hoverEvent()!!.value() as Component).substringBefore('\n'))
        for (id in listOf("creeper_head", "skeleton_skull", "wither_skeleton_skull")) assertNotNull(Extras.head(id), id)
        assertNull(Extras.head("dragon_head"))
    }

    @Test
    fun `every icon carries the half-strength shadow, on buttons and inline`() {
        val tile = Screens.skillButton(SkillEntry(id = "MINING", name = "Bergbau", icon = "iron_pickaxe", level = 10, xp = 1, xpToNext = 2, rank = 1), words, noIcon = false, clicks)
        val treasures = Extras.treasureButton(TreasureKind.FISHING, "Schätze", noIcon = false, clicks, back)
        val heads = TreasureRow(Component.text("Zombie"), items = listOf(item("rotten_flesh"), item("zombie_head")))
        val icons = objects(tile.label) + objects(treasures.label) +
            objects(Extras.treasures(fishing, words, bedrock = false, clicks, back).title) +
            objects(Extras.iconLine(TreasureKind.FISHING, fishing.rows[0])) + objects(Extras.iconLine(TreasureKind.SHAKE, heads)) +
            Screens.head("Notch", null, null)
        assertTrue(icons.size > 6)
        assertTrue(icons.all { it.shadowColor() == de.devsylum.mcmmogui.text.ICON_SHADOW }, "${icons.map { it.shadowColor() }}")
        assertTrue(de.devsylum.mcmmogui.text.ICON_SHADOW.alpha() in 1 until 0xFF)
    }

    @Test
    fun `each treasure view has its own icon, on its button and in its title`() {
        val icons = TreasureKind.entries.map { it.icon }
        assertEquals(icons.size, icons.toSet().size)
        for (icon in icons) assertNotNull(de.devsylum.mcmmogui.text.Sprites.of(icon), icon)
        val title = Extras.treasures(fishing, words, bedrock = false, clicks, back).title
        val sprite = objects(title).single().contents() as net.kyori.adventure.text.`object`.SpriteObjectContents
        assertEquals("item/fishing_rod", sprite.sprite().value())
    }

    @Test
    fun `treasures without icons and on Bedrock - a button per rarity with its chance, each opening the list`() {
        for (bedrock in listOf(false, true)) {
            val screen = Extras.treasures(fishing, words, bedrock, clicks, back, icons = false)
            assertEquals(1, screen.body.size)
            assertEquals(2, screen.columns)
            assertEquals(listOf("Üblich · 3,5 %", "Unüblich · 2,75 %", "Episch · 1 %", "« Zurück"), screen.buttons.map { plain(it.label) })
            assertTrue(screen.buttons.all { it.width == Screens.BUTTON_WIDTH })
            val of = Nav.Treasures(TreasureKind.FISHING, back)
            assertEquals(listOf(Nav.TreasureRow(of, 0), Nav.TreasureRow(of, 1), Nav.TreasureRow(of, 3), back), screen.buttons.map { it.nav })
            assertTrue(objects(screen.title).isEmpty())
            // In the form's own text colour on Bedrock
            if (bedrock) assertTrue(screen.buttons.dropLast(1).all { colours(it.label).isEmpty() }, "uncoloured")
        }
    }

    @Test
    fun `a rarity's list - the chance once, then the names in config order`() {
        val of = Nav.Treasures(TreasureKind.FISHING, back)
        val screen = Extras.treasureRow(fishing, 0, words, clicks, of)!!
        assertEquals("Üblich · Rang: 3/8", plain(screen.title))
        assertEquals(
            "3,5 % deiner Fänge · 3 Gegenstände, je etwa 1\u00A0von\u00A086\n{item.minecraft.leather_boots}\n{item.minecraft.wooden_sword}\n{item.minecraft.lapis_lazuli} ×20",
            body(screen),
        )
        assertEquals(listOf<Nav>(of), screen.buttons.map { it.nav })
        assertNull(Extras.treasureRow(fishing, 2, words, clicks, of), "an empty rarity has no list")
        assertNull(Extras.treasureRow(fishing, 9, words, clicks, of))
    }

    @Test
    fun `treasures - below rank 1 the first rank, with the level it comes at, and no next upgrade at the last`() {
        val below = fishing.copy(rank = 1, unlockLevel = 10)
        assertEquals("Level-Voraussetzung: 10", plain(Extras.where(below, words)!!))
        assertEquals(null, Extras.where(fishing.copy(rank = 8, nextLevel = null), words))
    }

    private val archaeology = TreasurePage(
        kind = TreasureKind.ARCHAEOLOGY,
        name = "Archäologie",
        rank = 0,
        maxRank = 0,
        level = 420,
        nextLevel = 500,
        chance = null,
        rows = listOf(
            TreasureRow(Component.text("Kies"), items = listOf(item("gunpowder", chance = 10.0), item("diamond", chance = 0.13))),
        ),
    )

    @Test
    fun `by level - Archaeology lists what the level reaches, each item with its own chance`() {
        val screen = Extras.treasures(archaeology, words, bedrock = false, clicks, Nav.Skill("EXCAVATION"))
        assertEquals("Archäologie", plain(screen.title).trim())
        val lines = body(screen).split("\n")
        assertEquals("Level 420 · Mehr ab Level 500", lines[0])
        assertEquals(Texts.current.get("menu.treasures.summary.archaeology"), lines[1])
        assertEquals("Kies", lines[2])
        val hover = objects(Extras.iconLine(TreasureKind.ARCHAEOLOGY, archaeology.rows[0]))[1].hoverEvent()!!.value() as Component
        assertEquals("{item.minecraft.diamond}\n0,13 % pro Block", plain(hover))
        val list = Extras.treasureRow(archaeology, 0, words, clicks, Nav.Treasures(TreasureKind.ARCHAEOLOGY, Nav.Overview))!!
        assertEquals("{item.minecraft.gunpowder} · 10 % pro Block\n{item.minecraft.diamond} · 0,13 % pro Block", body(list))
    }

    @Test
    fun `by level - Hylian Luck says how often it finds something, below the first treasure the level that brings it`() {
        val hylian = archaeology.copy(kind = TreasureKind.HYLIAN_LUCK, name = "Hylian Glück", chance = 2.5, level = 5, unlockLevel = 10, nextLevel = null)
        val lines = body(Extras.treasures(hylian, words, bedrock = false, clicks, Nav.Overview)).split("\n")
        assertEquals("Level-Voraussetzung: 10", lines[0])
        assertEquals("Schatzchance mit dem Schwert: 2,5 % (etwa 1\u00A0von\u00A040)", lines[1])
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("Treasure chance with a sword: 2.5 % (about 1\u00A0in\u00A040)", plain(Extras.summary(hylian)!!))
    }

    /** White for every number a treasure view gives: the item's chance, the rarity's share, the odds. */
    private fun whiteParts(c: Component): List<String> = buildList {
        fun walk(x: Component) {
            if (x is TextComponent && x.color() == NamedTextColor.WHITE && x.content().isNotBlank()) add(x.content().trim())
            x.children().forEach(::walk)
        }
        walk(c)
    }

    @Test
    fun `treasures - every chance in white, only the words around it soft`() {
        val hover = objects(Extras.iconLine(TreasureKind.ARCHAEOLOGY, archaeology.rows[0]))[1].hoverEvent()!!.value() as Component
        assertEquals(listOf("0,13 %"), whiteParts(hover.children().last()))
        val list = Extras.treasureRow(archaeology, 0, words, clicks, Nav.Treasures(TreasureKind.ARCHAEOLOGY, Nav.Overview))!!
        assertEquals(listOf("10 %", "0,13 %"), whiteParts(list.body.single().text))
        val rarity = Extras.treasureRow(fishing, 0, words, clicks, Nav.Treasures(TreasureKind.FISHING, back))!!.body.single().text
        assertEquals(listOf("3,5 %", "3", "1\u00A0von\u00A086"), whiteParts(rarity).take(3))
        assertEquals(listOf("7,25 %", "1\u00A0von\u00A014"), whiteParts(Extras.summary(fishing)!!))
        // No grey anywhere but the soft words
        for (c in listOf(hover, list.body.single().text, rarity)) assertFalse(NamedTextColor.GRAY in colours(c).filter { it != Screens.SOFT })
    }

    /** Hylian Luck's Pots: mcMMO makes one block per potted plant, all with the same list. */
    private val pots = TreasureRow(
        Component.translatable("block.minecraft.flower_pot"),
        items = listOf(item("melon_slice", chance = 10.0)),
        others = (1..39).map { Component.translatable("block.minecraft.potted_plant_$it") },
    )

    @Test
    fun `a row for many blocks - named by one with the count, all of them in its hover and its list`() {
        val page = archaeology.copy(kind = TreasureKind.HYLIAN_LUCK, chance = 5.0, rows = listOf(pots))
        assertEquals("{block.minecraft.flower_pot} +39 weitere", plain(Extras.rowName(pots)))
        val line = Extras.rowLine(TreasureKind.HYLIAN_LUCK, pots)
        assertEquals("{block.minecraft.flower_pot} +39 weitere", plain(line))
        val hover = plain(line.hoverEvent()!!.value() as Component)
        assertTrue(hover.startsWith("Blöcke\n{block.minecraft.flower_pot}, {block.minecraft.potted_plant_1}, "), hover)
        assertTrue(hover.endsWith("{block.minecraft.potted_plant_39}"), hover)
        for (bedrock in listOf(false, true)) {
            val screen = Extras.treasures(page, words, bedrock, clicks, Nav.Overview, icons = false)
            assertEquals("{block.minecraft.flower_pot} +39 weitere", plain(screen.buttons.first().label))
        }
        val list = Extras.treasureRow(page, 0, words, clicks, Nav.Treasures(TreasureKind.HYLIAN_LUCK, Nav.Overview))!!
        assertTrue(body(list).startsWith("Blöcke: {block.minecraft.flower_pot}, {block.minecraft.potted_plant_1}"), body(list))
        assertEquals("{block.minecraft.flower_pot} +39 weitere", plain(list.title).trim())
    }

    @Test
    fun `a row for up to four blocks - every block written out where the text can wrap`() {
        val sand = TreasureRow(
            Component.translatable("block.minecraft.sand"),
            items = listOf(item("glowstone_dust", chance = 5.0)),
            others = listOf("red_sand", "coarse_dirt", "podzol").map { Component.translatable("block.minecraft.$it") },
        )
        val all = "{block.minecraft.sand}, {block.minecraft.red_sand}, {block.minecraft.coarse_dirt}, {block.minecraft.podzol}"
        assertEquals(all, plain(Extras.rowLine(TreasureKind.ARCHAEOLOGY, sand)))
        val page = archaeology.copy(rows = listOf(sand))
        assertEquals(all, plain(Extras.treasures(page, words, true, clicks, Nav.Overview, icons = false).buttons.first().label))
        // A Java button can't wrap: there it stays short
        assertEquals("{block.minecraft.sand} +3 weitere", plain(Extras.treasures(page, words, false, clicks, Nav.Overview, icons = false).buttons.first().label))
    }

    @Test
    fun `a row mcMMO's config names by group - the group's word, the blocks still in its hover`() {
        val group = pots.copy(group = Extras.groupName(listOf("Pots")))
        assertEquals("Blumentöpfe", plain(Extras.rowName(group)))
        val line = Extras.rowLine(TreasureKind.HYLIAN_LUCK, group)
        assertEquals("Blumentöpfe", plain(line))
        assertTrue(plain(line.hoverEvent()!!.value() as Component).startsWith("Blöcke\n{block.minecraft.flower_pot}, "))
        assertEquals("Büsche, Blumen", plain(Extras.groupName(listOf("Bushes", "Flowers"))!!))
        // A plain block, or nothing in common: the block's own name, as before
        assertNull(Extras.groupName(listOf("Short_Grass")))
        assertNull(Extras.groupName(listOf("Pots", "Short_Grass")))
        assertNull(Extras.groupName(emptyList()))
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            for (word in listOf("bushes", "flowers", "pots")) {
                val label = Texts.current.get("menu.treasures.group.$word")
                assertTrue(LabelWidth.fits(LabelWidth.of(label), Screens.BUTTON_WIDTH), "$name: $label")
            }
        }
    }

    /**
     * The block names are the client's to translate, so the server can't measure them; mcMMO's default groups are
     * named by their shortest block (TreasureMath.shortest), and that name in English with the count fits a 150 px
     * button in every bundled language's words.
     */
    @Test
    fun `a row's button label fits with the count, in every bundled language`() {
        val groups = listOf(
            listOf("Flower_Pot", "Potted_Flowering_Azalea_Bush", "Potted_Crimson_Fungus", "Potted_Mangrove_Propagule"),
            listOf("Fern", "Short_Grass", "Dark_Oak_Sapling", "Dead_Bush", "Cherry_Sapling", "Pale_Oak_Sapling"),
            listOf("Allium", "Azure_Bluet", "Lily_Of_The_Valley", "Cornflower", "Oxeye_Daisy"),
            listOf("Coarse_Dirt", "Podzol", "Rooted_Dirt", "Mycelium", "Dirt_Path", "Grass_Block", "Mud", "Dirt"),
        )
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            for (group in groups) {
                val shown = group[TreasureMath.shortest(group)].replace('_', ' ')
                val label = shown + " " + Texts.current.get("menu.treasures.more-blocks", "39")
                assertTrue(de.devsylum.mcmmogui.text.LabelWidth.fits(LabelWidth.of(label), Screens.BUTTON_WIDTH), "$name: $label, ${LabelWidth.of(label)} px")
            }
        }
    }

    @Test
    fun `the rarities' names and colours come from mcMMO's stat line, in English and German`() {
        val en = Extras.rarityNames("Drop Rate: §7Common: §e{0} §aUncommon: §e{1}\n§9Rare: §e{2} §dEpic: §e{3} §6Legendary: §e{4} §bMythic: §e{5}")!!
        assertEquals(listOf("Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"), en.map { it.first })
        assertEquals(
            // Common: the text colour, as its grey would read as greyed out
            listOf(null, NamedTextColor.GREEN, NamedTextColor.BLUE, NamedTextColor.LIGHT_PURPLE, NamedTextColor.GOLD, NamedTextColor.AQUA),
            en.map { it.second },
        )
        val de = Extras.rarityNames(LocaleTest.get("Fishing.SubSkill.TreasureHunter.Stat.Extra")!!)!!
        assertEquals(listOf("Üblich", "Unüblich", "Selten", "Episch", "Legendär", "Mythic"), de.map { it.first })
        assertNull(Extras.rarityNames("Drop Rate: {0}"))
        assertEquals("Gewöhnlich", Extras.rarityFallback(0))
    }

    @Test
    fun `the Fishing page - Treasures and Shake before Guide and Leaderboard, Bedrock gets no other`() {
        val entry = SkillEntry("FISHING", "Angeln", "fishing_rod", 420, 1230, 5160)
        val page = SkillPage(entry, emptyList(), "F", "S", emptyList(), null, 3, treasures = listOf(TreasureKind.FISHING to "Schatz-Jäger", TreasureKind.SHAKE to "Reißen"))
        val self = Nav.Skill("FISHING")
        for (bedrock in listOf(false, true)) {
            val screen = Screens.skill(page, words, bedrock, clicks)
            assertEquals(
                listOf(Nav.Treasures(TreasureKind.FISHING, self), Nav.Treasures(TreasureKind.SHAKE, self), Nav.Guide("FISHING", self), Nav.Top("FISHING", self), Nav.Overview),
                screen.buttons.map { it.nav },
            )
            assertEquals(listOf("Schätze »", "Reißen »"), screen.buttons.take(2).map { plain(it.label).trim() })
        }
        // Not on another player's page
        val other = Screens.skill(page.copy(player = "Notch"), words, bedrock = false, clicks, of = Nav.Player("Notch", Nav.Overview))
        assertTrue(other.buttons.none { it.nav is Nav.Treasures })
    }

    // ---------- Settings ----------

    private val all = Switches(abilities = true, notifications = true, sound = true, xpBars = true, reminder = true)

    @Test
    fun `settings - one button per switch with its state, each running mcMMO's command, then « Back`() {
        val self = Nav.Preferences(Nav.Overview)
        val screen = Extras.preferences(all.copy(notifications = false), bedrock = false, clicks, Nav.Overview)
        assertEquals("Einstellungen", plain(screen.title))
        assertEquals(
            listOf("Superfähigkeiten: An", "Skill-Nachrichten: Aus", "Level-up-Sound: An", "XP-Leisten: An", "« Zurück"),
            screen.buttons.map { plain(it.label) },
        )
        assertEquals(
            listOf(
                Nav.Run(Action.Abilities, self), Nav.Run(Action.Notifications, self), Nav.Run(Action.LevelUpSound, self),
                Nav.Run(Action.XpBars(on = false), self), Nav.Overview,
            ),
            screen.buttons.map { it.nav },
        )
        assertEquals(2, screen.columns)
        assertTrue(screen.buttons.all { it.width == 150 })
        assertEquals("Diese Einstellungen bleiben auch nach dem Ausloggen erhalten.", body(screen))
        assertEquals("mcmmo:mmoxpbar reset".removePrefix("mcmmo:"), Action.XpBars(on = true).command)
    }

    @Test
    fun `settings - a hidden switch has no button, the others keep their order`() {
        val screen = Extras.preferences(Switches(notifications = true), bedrock = false, clicks, Nav.Overview)
        assertEquals(listOf("Skill-Nachrichten: An", "« Zurück"), screen.buttons.map { plain(it.label) })
    }

    @Test
    fun `settings - the green line takes the note's place for one redraw, the body keeps its height`() {
        val now = all.copy(notifications = false)
        val line = Extras.feedback(Action.Notifications, now)!!
        assertEquals("✔ Skill-Nachrichten sind aus. mcMMO erinnert dich stündlich.", line)
        val screen = Extras.preferences(now, bedrock = false, clicks, Nav.Overview, line)
        assertEquals(1, screen.body.size)
        assertEquals(line, body(screen))
        assertEquals(listOf(Extras.DONE), colours(screen.body.single().text))
        assertEquals("✔ Superfähigkeiten sind aus.", Extras.feedback(Action.Abilities, all.copy(abilities = false)))
        assertEquals("✔ XP-Leisten sind aus.", Extras.feedback(Action.XpBars(on = false), all.copy(xpBars = false)))
        // Without mcMMO's hourly tips, no reminder
        assertEquals("✔ Skill-Nachrichten sind aus.", Extras.feedback(Action.Notifications, now.copy(reminder = false)))
    }

    @Test
    fun `settings - a click another plugin cancelled says so in the status line, in red, and keeps the switches`() {
        val screen = Extras.preferences(all, bedrock = false, clicks, Nav.Overview, Extras.refused(), refused = true)
        assertEquals("Der Server hat das abgelehnt.", body(screen))
        assertEquals(listOf(Screens.UNAVAILABLE_HINT), colours(screen.body.single().text))
        assertEquals(5, screen.buttons.size)
    }

    @Test
    fun `settings - the abilities tooltip names the player's own key, after sneak where abilities need it, and what Off costs`() {
        val plainTooltip = plain(Extras.preferences(all, bedrock = false, clicks, Nav.Overview, blastMining = "Sprengabbau").buttons[0].tooltip!!)
        assertTrue(plainTooltip.contains("An: [key.use] mit einem Werkzeug"), plainTooltip)
        assertTrue(plainTooltip.contains("Sprengabbau geht weiterhin"), plainTooltip)
        val sneak = plain(Extras.preferences(all.copy(sneakOnly = true), bedrock = false, clicks, Nav.Overview).buttons[0].tooltip!!)
        assertTrue(sneak.contains("An: Schleichen und [key.use] mit einem Werkzeug"), sneak)
    }

    @Test
    fun `settings on Bedrock - what each switch does and costs in the body, never a key`() {
        val screen = Extras.preferences(all.copy(sneakOnly = true), bedrock = true, clicks, Nav.Overview, blastMining = "Sprengabbau")
        val text = body(screen)
        assertTrue(text.contains("Schleichen und ein Werkzeug benutzen"), text)
        assertFalse(text.contains("[key.use]"), text)
        assertTrue(text.contains("Aus: Werkzeuge werden nie bereit"), text)
        assertTrue(text.endsWith("Diese Einstellungen bleiben auch nach dem Ausloggen erhalten."), text)
    }

    // ---------- Boosts ----------

    private val names = listOf("Angeln", "Bergbau", "Graben", "Holzfällen")

    private fun boosts(event: Map<String, Double> = emptyMap(), perk: Double = 1.0, normal: Double = 1.0) = Boosts(
        rates = names.associateWith { event[it] ?: normal },
        normal = normal,
        perks = names.associateWith { perk },
        names = PerkNames("Erfahrung", "Glück", "Schnelle Erholung", "Ausdauer"),
    )

    @Test
    fun `rates - one for every skill, or the others named and the rest as every other skill, normal ones unnamed`() {
        assertEquals("alle Skills ×2", Extras.rates(names.associateWith { 2.0 }, 1.0))
        assertEquals("×2", Extras.rates(names.associateWith { 2.0 }, 1.0, short = true))
        assertEquals("Bergbau ×3", Extras.rates(names.associateWith { if (it == "Bergbau") 3.0 else 1.0 }, 1.0))
        assertEquals("Bergbau ×3 · alle anderen Skills ×2", Extras.rates(names.associateWith { if (it == "Bergbau") 3.0 else 2.0 }, 1.0))
        assertEquals("×1,5", Extras.rates(mapOf("Angeln" to 1.5), 1.0, short = true))
    }

    @Test
    fun `the event's hover - since when, and per skill which, highest first`() {
        val b = boosts(event = names.associateWith { if (it == "Bergbau") 3.0 else 2.0 }, perk = 1.5).copy(since = 80 * 60_000L)
        assertEquals(
            "XP-Event\nLäuft seit 1 Std. 20 Min.\n×3 Bergbau\n×2 Angeln, Graben, Holzfällen\nErfahrung: ×1,5",
            plain(Extras.boostHover(b)),
        )
        // One rate for every skill needs no list; mcMMO 2.2 has no time
        assertEquals("XP-Event", plain(Extras.boostHover(boosts(event = names.associateWith { 2.0 }))))
        assertEquals("XP-Rate", plain(Extras.boostHover(boosts(event = names.associateWith { 2.0 }).copy(announced = false))))
        val perk = plain(Extras.boostHover(boosts(perk = 1.5)))
        assertEquals("Erfahrung\n${Texts.current.get("menu.boosts.perk.hint")}", perk)
    }

    @Test
    fun `an event that just started - never 0 min`() {
        assertEquals("Gerade gestartet", Extras.running(59_000))
        assertEquals("Läuft seit 1 Min.", Extras.running(60_000))
        Texts.current = Texts.load(java.util.Locale.US)
        assertEquals("Just started", Extras.running(0))
        assertEquals("Running for 2 h", Extras.running(120 * 60_000L))
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            assertFalse(Extras.running(10_000).contains('0'), name)
        }
    }

    @Test
    fun `a rate changed without an event - a boost in neutral words, never gold or called an event`() {
        val quiet = boosts(event = names.associateWith { 2.0 }).copy(announced = false)
        assertTrue(quiet.event, "still a boost")
        val line = Extras.boostText(quiet)!!
        assertEquals("XP-Rate: alle Skills ×2", plain(line))
        assertFalse(Screens.HIGHLIGHT in colours(line))
        assertEquals("XP-Rate: alle Skills ×2, mit deinem Bonus ×3", plain(Extras.boostText(quiet.copy(perks = names.associateWith { 1.5 }))!!))
        val skill = quiet.copy(perks = names.associateWith { 1.5 }).of("Bergbau")!!
        assertFalse(skill.announced)
        val page = SkillPage(mining.copy(boost = skill), emptyList(), "F", "S", emptyList(), null, 3)
        assertEquals("XP jetzt ×3 · Server-Rate ×2, dein Bonus ×1,5", plain(Screens.skill(page, words, bedrock = false, clicks).body[0].text).split("\n")[2])
        // An announced one is gold, as before
        assertTrue(Screens.HIGHLIGHT in colours(Extras.boostText(quiet.copy(announced = true))!!))
        // The server's own normal is no boost
        assertFalse(boosts(normal = 2.0).event)
    }

    private val skills = names.mapIndexed { i, name -> SkillEntry("SKILL$i", name, "iron_pickaxe", 100, 10, 100) }

    @Test
    fun `the overview - the gold event line above the power level, a hover but no link, Settings as the link under it`() {
        val b = boosts(event = names.associateWith { 2.0 }, perk = 1.5).copy(since = 5 * 60_000L)
        val screen = Screens.overview(Overview(3510, 36, skills, boosts = b, settings = true), words, bedrock = false, clicks)
        val text = plain(screen.body.single().text).split("\n")
        assertEquals(listOf("★ XP-Event: alle Skills ×2, mit deinem Bonus ×3", "Gesamtlevel 3.510 · Platz 36", Extras.PREFERENCES + Screens.MORE), text)
        val lines = screen.body.single().text.children()
        val event = lines.first()
        assertNull(linkTarget(event))
        assertFalse(TextDecoration.UNDERLINED in decorations(event))
        assertTrue(plain(event.hoverEvent()!!.value() as Component).contains("Läuft seit 5 Min."))
        assertTrue(Screens.HIGHLIGHT in colours(event))
        assertEquals(Nav.Preferences(Nav.Overview), linkTarget(lines.last()))
        // Skills and the leaderboard as tiles, Done in the footer
        assertEquals(skills.size + 1, screen.buttons.size)
        assertTrue(screen.buttons.none { it.nav is Nav.Preferences || it.nav == Nav.Close })
        assertTrue(screen.buttons.all { it.width == Screens.OVERVIEW_BUTTON_WIDTH })
        assertEquals(Nav.Close, screen.exit!!.nav)
    }

    @Test
    fun `the overview - Settings fits a 100 px tile in every bundled language, and no link without a setting`() {
        for (name in Texts.BUNDLED) {
            Texts.current = Texts.load(Texts.parse(name))
            val label = Extras.PREFERENCES + Screens.MORE
            assertTrue(LabelWidth.fits(LabelWidth.of(label), Screens.OVERVIEW_BUTTON_WIDTH), "$name: $label, ${LabelWidth.of(label)} px")
        }
        val none = Screens.overview(Overview(1_234_567, 1_234, skills, settings = false), words, bedrock = false, clicks)
        assertTrue(none.buttons.none { it.nav is Nav.Preferences })
        assertNull(linkTarget(none.body.single().text))
        assertEquals(Nav.Close, none.exit!!.nav)
    }

    @Test
    fun `the overview - a perk alone is a soft line above the power level, no gold, no link, and nothing at all without a boost`() {
        val perk = Screens.overview(Overview(100, null, skills, boosts = boosts(perk = 1.5)), words, bedrock = false, clicks)
        assertEquals("Deine XP: ×1,5\nGesamtlevel 100", plain(perk.body.single().text))
        assertFalse(Screens.HIGHLIGHT in colours(perk.body.single().text))
        assertNull(linkTarget(perk.body.single().text))
        assertNotNull(perk.body.single().text.children().first().hoverEvent())
        assertEquals("Gesamtlevel 100", plain(Screens.overview(Overview(100, null, skills, boosts = boosts()), words, false, clicks).body.single().text))
    }

    @Test
    fun `another player's overview - no boosts, no settings`() {
        val b = boosts(event = names.associateWith { 2.0 })
        val screen = Screens.overview(Overview(100, null, skills, "Notch", b, true), words, false, clicks, of = Nav.Player("Notch", Nav.Overview))
        assertEquals("Gesamtlevel 100", plain(screen.body.single().text))
        assertTrue(screen.buttons.none { it.nav is Nav.Preferences })
    }

    @Test
    fun `the overview on Bedrock - the event as plain text, Settings as a tile after the leaderboard, no links`() {
        val b = boosts(event = names.associateWith { 2.0 })
        val screen = Screens.overview(Overview(100, null, skills, boosts = b, settings = true), words, bedrock = true, clicks)
        assertEquals(listOf(Nav.Top(null, Nav.Overview), Nav.Preferences(Nav.Overview)), screen.buttons.takeLast(2).map { it.nav })
        assertEquals(Extras.PREFERENCES + Screens.MORE, plain(screen.buttons.last().label))
        assertEquals(skills.size + 2, screen.buttons.size)
        assertEquals(Nav.Close, screen.exit!!.nav)
        assertNull(linkTarget(screen.body.single().text))
        assertEquals("★ XP-Event: alle Skills ×2\nGesamtlevel 100", plain(screen.body.single().text))
        val none = Screens.overview(Overview(100, null, skills, boosts = boosts()), words, bedrock = true, clicks)
        assertTrue(none.buttons.none { it.nav is Nav.Preferences })
    }

    private val mining = SkillEntry("MINING", "Bergbau", "iron_pickaxe", 650, 4210, 14020)

    @Test
    fun `a skill page - what it gains right now under the bar, and from what, in one colour each and no link`() {
        val entry = mining.copy(boost = SkillBoost(event = 3.0, perk = 1.5, total = 4.5))
        val page = SkillPage(entry, emptyList(), "F", "S", emptyList(), null, 3)
        for (bedrock in listOf(false, true)) {
            val screen = Screens.skill(page, words, bedrock, clicks)
            val lines = plain(screen.body[0].text).split("\n")
            assertEquals("XP jetzt ×4,5 · Event ×3, dein Bonus ×1,5", lines[2])
            assertNull(linkTarget(screen.body[0].text))
            assertFalse(Screens.LINK in colours(screen.body[0].text))
            assertTrue(screen.buttons.none { plain(it.label).contains("Boost") })
        }
        // The overview's tooltip says the same, without the parts
        assertTrue(plain(Screens.skillTooltip(entry, words)).contains("XP jetzt ×4,5"))
        val perk = Screens.skill(page.copy(skill = mining.copy(boost = SkillBoost(null, 1.5, 1.5))), words, false, clicks)
        assertEquals("Deine XP: ×1,5", plain(perk.body[0].text).split("\n")[2])
    }

    @Test
    fun `spotlight - the XP event in it wherever it shows, gold unless set, a quiet rate and one below normal not`() {
        val teal = Palette(highlight = TextColor.color(0x54D6C8))
        val event = boosts(event = names.associateWith { 2.0 })
        val announced = SkillBoost(event = 2.0, perk = null, total = 2.0)
        val quiet = announced.copy(announced = false)
        val below = SkillBoost(event = 0.5, perk = null, total = 0.5, belowNormal = true)
        val overview = { b: Boosts -> Screens.overview(Overview(100, null, skills, boosts = b), words, bedrock = false, clicks).body.single().text.children().first() }
        val page = { b: SkillBoost -> Screens.skill(SkillPage(mining.copy(boost = b), emptyList(), "F", "S", emptyList(), null, 3), words, false, clicks).body[0].text }
        Palette.using(teal) {
            assertTrue(NamedTextColor.GOLD in colours(overview(event)) && teal.highlight !in colours(overview(event)))
            assertEquals(listOf<TextColor>(NamedTextColor.GOLD), colours(Extras.skillBoostLine(announced)))
            assertTrue(NamedTextColor.GOLD in colours(page(announced)))
            assertEquals(listOf<TextColor>(NamedTextColor.GOLD), colours(Extras.tooltipBoostLine(announced)))
            assertEquals(listOf(Extras.DONE), colours(Extras.skillBoostLine(quiet)))
            assertEquals(listOf(Screens.TEXT), colours(Extras.tooltipBoostLine(below)))
            assertFalse(NamedTextColor.GOLD in colours(Extras.boostText(event.copy(announced = false))!!))
        }
        // A spotlight set: all three in it
        val purple = NamedTextColor.LIGHT_PURPLE
        Palette.using(teal.copy(spotlight = purple)) {
            assertTrue(purple in colours(overview(event)) && NamedTextColor.GOLD !in colours(overview(event)))
            assertEquals(listOf<TextColor>(purple), colours(Extras.skillBoostLine(announced)))
            assertEquals(listOf<TextColor>(purple), colours(Extras.tooltipBoostLine(announced)))
        }
    }

    @Test
    fun `a skill page - Luck where it covers the skill, Fast Recovery and Endurance under the cooldown`() {
        val b = boosts().copy(luck = listOf("Bergbau"), cooldown = 50, endurance = 4)
        val page = SkillPage(mining, emptyList(), "F", "S", emptyList(), "Super-Brecher ist bereit!", 3, boosts = b)
        val lines = plain(Screens.skill(page, words, bedrock = false, clicks).body[0].text).split("\n")
        assertEquals(
            listOf(
                "Super-Brecher ist bereit!", "Schnelle Erholung: Abklingzeiten 50 % kürzer", "Ausdauer: Superfähigkeiten halten 4 s länger",
                "Glück: Fähigkeiten, die vom Zufall abhängen, lösen ein Drittel öfter aus",
            ),
            lines.takeLast(4),
        )
        // No super ability, no cooldown perks; a skill Luck doesn't cover, no Luck
        val plainPage = plain(Screens.skill(page.copy(cooldown = null, skill = mining.copy(name = "Graben")), words, false, clicks).body[0].text)
        assertFalse(plainPage.contains("Erholung") || plainPage.contains("Ausdauer") || plainPage.contains("Glück"), plainPage)
        // Not on another player's page
        val other = plain(Screens.skill(page.copy(player = "Notch"), words, false, clicks, of = Nav.Player("Notch", Nav.Overview)).body[0].text)
        assertFalse(other.contains("Glück"), other)
    }

    @Test
    fun `abilities off - a line under Abilities that links to Settings, and in the tooltip`() {
        val ability = Ability("Super-Brecher", "Schneller abbauen", 1, 1, 5, null)
        val page = SkillPage(mining.copy(abilitiesOff = true), listOf(ability), "Fähigkeiten", "S", emptyList(), null, 3)
        val screen = Screens.skill(page, words, bedrock = false, clicks)
        val block = screen.body[1].text
        assertEquals("Fähigkeiten\nSuperfähigkeiten sind aus · Einstellungen »\n✔ Super-Brecher", plain(block))
        assertEquals(Nav.Preferences(Nav.Skill("MINING")), linkTarget(block))
        assertTrue(plain(Screens.skillTooltip(mining.copy(abilitiesOff = true), words)).contains("Superfähigkeiten sind aus"))
        assertFalse(plain(Screens.skill(page.copy(skill = mining), words, false, clicks).body[1].text).contains("aus"))
    }

    // ---------- Bedrock ----------

    private val geyser = LegacyComponentSerializer.legacySection()

    @Test
    fun `on Bedrock every new screen is readable on the light buttons and keeps its percent signs`() {
        val screens = listOf(
            Extras.treasures(fishing, words, bedrock = true, clicks, back),
            Extras.treasureRow(fishing, 0, words, clicks, Nav.Treasures(TreasureKind.FISHING, back))!!,
            Extras.preferences(all, bedrock = true, clicks, Nav.Overview),
            Screens.overview(Overview(100, null, skills, boosts = boosts(perk = 1.5).copy(cooldown = 50), settings = true), words, bedrock = true, clicks),
        ).map(Screens::forBedrock)
        for (screen in screens) {
            for (label in screen.buttons.map { it.label }) {
                val codes = Regex("§(.)").findAll(geyser.serialize(label)).map { it.groupValues[1][0] }.toSet()
                assertTrue(codes.none { it in "7fe6abcd9" }, geyser.serialize(label))
            }
            assertTrue(Regex("(?<!%)%(?!%)").find(body(screen)) == null, body(screen))
        }
        assertTrue(body(screens[0]).contains("7,25 %%"))
    }

    @Test
    fun `every new button label fits its button`() {
        val all = listOf(
            Extras.treasures(fishing, words, bedrock = false, clicks, back, icons = false),
            Extras.preferences(this.all.copy(notifications = false), bedrock = false, clicks, Nav.Overview),
        )
        for (screen in all) for (button in screen.buttons) {
            assertTrue(LabelWidth.fits(LabelWidth.of(plain(button.label)), button.width), plain(button.label))
        }
        assertNotNull(Extras.treasureButton(TreasureKind.FISHING, "Schatz-Jäger", noIcon = false, clicks, back).tooltip)
    }
}
