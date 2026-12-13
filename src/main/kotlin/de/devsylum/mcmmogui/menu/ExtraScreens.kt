package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.menu.Screens.LINK
import de.devsylum.mcmmogui.menu.Screens.MORE
import de.devsylum.mcmmogui.menu.Screens.SEPARATOR
import de.devsylum.mcmmogui.menu.Screens.SOFT
import de.devsylum.mcmmogui.menu.Screens.button
import de.devsylum.mcmmogui.menu.Screens.header
import de.devsylum.mcmmogui.menu.Screens.lines
import de.devsylum.mcmmogui.menu.Screens.linkTo
import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.text.icon
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents

/**
 * The treasure views, Settings and Boosts, and the lines that lead to them from the overview and the skill pages.
 * Pure, like [Screens]; the plugin's locale words every sentence, mcMMO's names the things.
 */
object Extras {

    /** Leather armour's default dye: its sprite is grey, Minecraft tints it. */
    val LEATHER: TextColor = TextColor.color(0xA06540)
    val DONE: TextColor get() = Screens.DONE

    /**
     * Mob heads have no sprite: the client draws them as a model of the mob's head. A player-head object can show a
     * face from any skin, so each gets the skin of Mojang's own head account for it (MHF_Creeper and so on), given
     * as its texture so that no client has to look the name up. The entity textures themselves don't work: the head
     * object reads a 64×64 skin, and the creeper's and skeletons' are 64×32.
     */
    private val HEADS: Map<String, Triple<String, String, String>> = mapOf(
        "creeper_head" to Triple("MHF_Creeper", "057b1c47-1321-4863-a6fe-8887f9ec265f", "ba5e95735a3f3772b1b485e1502807ae396a72c61bfd36ab41fa71bec2f64aa2"),
        "skeleton_skull" to Triple("MHF_Skeleton", "a3f427a8-18c5-49c5-a4fb-64c6e0e1e0a8", "22795c3c6f36d67decf9a3195e128040bec5226b055f2b16d46fa19a9180e023"),
        "wither_skeleton_skull" to Triple("MHF_WSkeleton", "7ed571a5-9fb8-416c-8b9d-fb2f446ab5b2", "ba96e9d76bed30090ce6e2d8425996594eec6d68ac88cf07356e9814834243ec"),
        "zombie_head" to Triple("MHF_Zombie", "daca2c3d-719b-41f5-b624-e4039e6c04bd", "d97e4259379a06f24843c1bb42f2df35c13f801ad079f715bded488db8f57c3"),
    )

    /** The face of a mob head ([HEADS]), null for any other item. Only where the client draws objects. */
    internal fun head(item: String): Component? {
        val (name, id, hash) = HEADS[item] ?: return null
        val textures = """{"textures":{"SKIN":{"url":"http://textures.minecraft.net/texture/$hash"}}}"""
        val value = java.util.Base64.getEncoder().encodeToString(textures.toByteArray(Charsets.UTF_8))
        return icon(
            ObjectContents.playerHead().name(name).id(java.util.UUID.fromString(id))
                .profileProperty(PlayerHeadObjectContents.property("textures", value)).hat(true).build(),
        )
    }

    /** An item's icon: its sprite, a potion's tinted in its colour as Minecraft tints it, a mob head's face. */
    internal fun icon(item: TreasureItem): Component? {
        head(item.id)?.let { return it }
        val sprite = Screens.sprite(item.id) ?: return null
        // A potion without readable data as the client draws one without any: water blue
        val tint = item.tint ?: Potions.BASE_COLOR.takeIf { item.id in Potions.ITEMS }
        return when {
            tint != null -> sprite.color(TextColor.color(tint))
            item.id.startsWith("leather_") -> sprite.color(LEATHER)
            else -> sprite
        }
    }

    /** Hylian Luck's Drops_From words for blocks (TreasureConfig.registerHylianDrops), by the plugin's word for each. */
    private val GROUPS = setOf("bushes", "flowers", "pots")

    /** A row's name from the Drops_From its items share, where those are all group words; else null. */
    fun groupName(words: List<String>): Component? {
        if (words.isEmpty() || words.any { it.lowercase(java.util.Locale.ROOT) !in GROUPS }) return null
        return text(words.joinToString(", ") { t("menu.treasures.group." + it.lowercase(java.util.Locale.ROOT)) })
    }

    private fun t(key: String, vararg args: Any): String = Texts.current.get(key, *args)

    /** [key]'s sentence with its `{n}` filled from [values]: the words soft, the values (chances, odds) in white. */
    internal fun phrase(key: String, vararg values: String): Component {
        val template = t(key)
        val parts = mutableListOf<Component>()
        var at = 0
        for (match in PLACEHOLDER.findAll(template)) {
            if (match.range.first > at) parts += text(template.substring(at, match.range.first), SOFT)
            parts += text(values.getOrElse(match.groupValues[1].toInt()) { match.value }, Screens.TEXT)
            at = match.range.last + 1
        }
        if (at < template.length) parts += text(template.substring(at), SOFT)
        return Component.textOfChildren(*parts.toTypedArray())
    }

    private val PLACEHOLDER = Regex("\\{(\\d+)\\}")

    val PREFERENCES: String get() = t("menu.title.preferences")
    val TREASURES: String get() = t("menu.treasures")

    /** The six rarities in the order mcMMO's stat line has them, with mcMMO's colour codes for them. */
    val RARITIES = listOf("COMMON" to '7', "UNCOMMON" to 'a', "RARE" to '9', "EPIC" to 'd', "LEGENDARY" to '6', "MYTHIC" to 'b')

    /**
     * The rarities' names and colours from mcMMO's `Fishing.SubSkill.TreasureHunter.Stat.Extra` ("Drop Rate: §7Common:
     * §e{0} §aUncommon: §e{1}…"), in [RARITIES]' order; Common in the text colour, since its grey reads as greyed out. Null where
     * the template has another shape.
     */
    fun rarityNames(template: String): List<Pair<String, TextColor?>>? {
        val names = (0 until RARITIES.size).map { i ->
            val before = template.substringBefore("{$i}", "").ifEmpty { return null }
            val segment = before.substringAfterLast("{${i - 1}}")
            val match = NAME.findAll(segment).lastOrNull() ?: return null
            val name = de.devsylum.mcmmogui.text.Legacy.strip(match.groupValues[2]).trim().ifEmpty { return null }
            name to rarityColour(i, match.groupValues[1].lowercase().single())
        }
        return names
    }

    // A colour code, then the name and its colon, then the value's own code
    private val NAME = Regex("[§&]([0-9a-fA-F])([^§&{}\\n]+?):\\s*(?:[§&][0-9a-fk-orA-FK-OR]\\s*)*$")

    /** Null: the text colour, Common's ([rarityNames]) and that of a code that names none. */
    fun rarityColour(index: Int, code: Char = RARITIES[index].second): TextColor? = if (index == 0) null else CODES[code]

    private val CODES: Map<Char, TextColor> = mapOf(
        '0' to NamedTextColor.BLACK, '1' to NamedTextColor.DARK_BLUE, '2' to NamedTextColor.DARK_GREEN, '3' to NamedTextColor.DARK_AQUA,
        '4' to NamedTextColor.DARK_RED, '5' to NamedTextColor.DARK_PURPLE, '6' to NamedTextColor.GOLD, '7' to NamedTextColor.GRAY,
        '8' to NamedTextColor.DARK_GRAY, '9' to NamedTextColor.BLUE, 'a' to NamedTextColor.GREEN, 'b' to NamedTextColor.AQUA,
        'c' to NamedTextColor.RED, 'd' to NamedTextColor.LIGHT_PURPLE, 'e' to NamedTextColor.YELLOW, 'f' to NamedTextColor.WHITE,
    )

    /** The plugin's own word for a rarity, where mcMMO's locale has none to read. */
    fun rarityFallback(index: Int): String = t("menu.rarity." + RARITIES[index].first.lowercase())

    // ---------- Boost lines ----------

    /**
     * "every skill ×2", or "Mining ×3 · every other skill ×2". Skills at [neutral] go unnamed: they have no boost.
     * [short]: just "×2" when every skill has the same.
     */
    fun rates(values: Map<String, Double>, neutral: Double, short: Boolean = false): String {
        if (values.isEmpty()) return ""
        val distinct = values.values.distinct()
        if (distinct.size == 1) {
            val rate = Format.rate(distinct.single())
            return if (short) rate else t("menu.boosts.every-skill", rate)
        }
        val counts = values.values.groupingBy { it }.eachCount()
        // The most common rate is "every other skill"; on a tie, the neutral one, which then needs no words
        val common = counts.entries.maxWith(compareBy<Map.Entry<Double, Int>> { it.value }.thenBy { if (it.key == neutral) 1 else 0 }).key
        val parts = values.filter { it.value != common }.map { (name, rate) -> name + " " + Format.rate(rate) }.toMutableList()
        if (common != neutral) parts += t("menu.boosts.every-other-skill", Format.rate(common))
        return parts.joinToString(SEPARATOR)
    }

    /** Spotlight only for an announced event that raises XP. */
    private fun spotlit(boosts: Boosts): Boolean = boosts.announced && boosts.rates.values.none { it < boosts.normal }

    /** "XP ×2 right now": green for a boost in effect, spotlight for an announced event, white for one below normal. */
    private fun nowColor(boost: SkillBoost): TextColor = when {
        boost.belowNormal -> Screens.TEXT
        boost.announced -> Screens.SPOTLIGHT
        else -> DONE
    }

    private fun capitalized(s: String): String = s.replaceFirstChar { it.titlecase(Texts.current.locale) }

    private fun together(boosts: Boosts): Map<String, Double> = boosts.rates.keys.associateWith(boosts::together)

    /**
     * Spotlight and "XP event" while mcMMO announced one (white for one below normal, which only mcMMO 2.2 allows); a
     * rate changed without an event (`/xprate <rate> false`) in white and neutral words; soft for a perk alone.
     */
    internal fun boostText(boosts: Boosts): Component? = when {
        boosts.event -> {
            val event = rates(boosts.rates, boosts.normal)
            val kind = if (boosts.announced) "event" else "rate"
            val line = if (boosts.xpPerk) t("menu.boosts.line.$kind-perk", event, rates(together(boosts), boosts.normal, short = true))
            else t("menu.boosts.line.$kind", event)
            text(line, if (spotlit(boosts)) Screens.SPOTLIGHT else Screens.TEXT)
        }
        boosts.xpPerk -> text(t("menu.boosts.line.perk", rates(boosts.perks, 1.0, short = true)), SOFT)
        else -> null
    }

    /**
     * Under the power level, not a link: the event in spotlight (white for a quiet rate change), or the player's own XP
     * perk alone in soft. Its hover says since when the event runs (mcMMO 2.3+) and, where the rate is per skill,
     * which skills; Bedrock, without hover, gets the line alone.
     */
    fun overviewBoostLine(boosts: Boosts, bedrock: Boolean): Component? {
        val line = boostText(boosts) ?: return null
        return if (bedrock) line else line.hoverEvent(HoverEvent.showText(boostHover(boosts)))
    }

    internal fun boostHover(boosts: Boosts): Component {
        val lines = mutableListOf<Component>()
        if (boosts.event) {
            lines += header(t(if (boosts.announced) "menu.boosts.event" else "menu.boosts.rate"))
            boosts.since?.let { lines += text(running(it), SOFT) }
            lines += perSkill(boosts.rates, boosts.normal)
            if (boosts.xpPerk) lines += Component.textOfChildren(text(boosts.names.xp + ": "), text(rates(boosts.perks, 1.0, short = true), SOFT))
        } else {
            lines += header(boosts.names.xp)
            lines += text(t("menu.boosts.perk.hint"), SOFT)
            lines += perSkill(boosts.perks, 1.0)
        }
        return lines(lines)
    }

    /** Where skills differ: each rate with its skills, highest first. Nothing where every skill has the same. */
    private fun perSkill(values: Map<String, Double>, neutral: Double): List<Component> {
        if (values.values.distinct().size < 2) return emptyList()
        return values.filter { it.value != neutral }.entries.groupBy({ it.value }, { it.key }).entries.sortedByDescending { it.key }
            .map { (rate, skills) -> Component.textOfChildren(text(Format.rate(rate) + " ", Screens.TEXT), text(skills.joinToString(", "), SOFT)) }
    }

    /** "Running for 1 h 20 min"; "Just started" for less than a minute, which would read "0 min". */
    internal fun running(millis: Long): String =
        if (millis < 60_000) t("menu.boosts.just-started") else capitalized(t("menu.boosts.running", Format.duration(millis)))

    /** A skill page's line under the XP bar: what the skill gains right now, and from what. Not a link. */
    fun skillBoostLine(boost: SkillBoost): Component {
        if (boost.event == null) return text(t("menu.boosts.line.perk", Format.rate(boost.perk ?: 1.0)), SOFT)
        val now = text(t("menu.boosts.skill.now", Format.rate(boost.total)), nowColor(boost))
        if (boost.perk == null) return now
        return Component.textOfChildren(
            now,
            text(
                SEPARATOR + t(if (boost.announced) "menu.boosts.skill.event" else "menu.boosts.skill.rate", Format.rate(boost.event)) + ", " +
                    t("menu.boosts.skill.perk", Format.rate(boost.perk)),
                SOFT,
            ),
        )
    }

    /** Luck on the page of a skill it covers: "Luck: abilities that work by chance trigger a third more often". */
    fun luckLine(names: PerkNames): Component = perkLine(names.lucky, t("menu.boosts.luck"))

    /** Fast Recovery under the cooldown line it shortens. */
    fun cooldownPerkLine(names: PerkNames, percent: Int): Component = perkLine(names.cooldowns, t("menu.boosts.cooldowns", Format.wholePercent(percent)))

    /** Endurance under the super ability's cooldown line: it lasts longer. */
    fun endurancePerkLine(names: PerkNames, seconds: Int): Component = perkLine(names.activation, t("menu.boosts.endurance", Format.number(seconds)))

    /**
     * "Death penalty: you lose 75 % of your levels when you die", "Vampirism: a player who kills you takes 5 % of your
     * levels": one body line each, in every bundled language (HardcoreTest). With a threshold, the levels above it
     * (death penalty) or the level it starts at (vampirism: once the levels are above it).
     */
    fun hardcoreLine(mode: Hardcore): Component {
        val share = Format.chance(mode.percent)
        return when (mode.mode) {
            Hardcore.Mode.DEATH_PENALTY -> perkLine(
                t("menu.hardcore.death-penalty"),
                if (mode.threshold > 0) t("menu.hardcore.death-penalty.above", share, Format.number(mode.threshold))
                else t("menu.hardcore.death-penalty.line", share),
            )
            Hardcore.Mode.VAMPIRISM -> perkLine(
                t("menu.hardcore.vampirism"),
                if (mode.threshold > 0) t("menu.hardcore.vampirism.from", share, Format.number(mode.threshold + 1))
                else t("menu.hardcore.vampirism.line", share),
            )
        }
    }

    private fun perkLine(name: String, what: String): Component = Component.textOfChildren(text("$name: "), text(what, SOFT))

    /** The overview's skill tooltips: one line, without the parts. */
    fun tooltipBoostLine(boost: SkillBoost): Component =
        if (boost.event == null) text(t("menu.boosts.line.perk", Format.rate(boost.perk ?: 1.0)), SOFT)
        else text(t("menu.boosts.skill.now", Format.rate(boost.total)), nowColor(boost))


    /** Under Abilities, while abilities are off: mcMMO itself says nothing when a tool doesn't ready. */
    fun abilitiesOffLine(bedrock: Boolean, clicks: Clicks, back: Nav): Component {
        val off = t("menu.preferences.abilities-off")
        if (bedrock) return text(off, Screens.UNAVAILABLE_HINT)
        val hover = lines(listOf(header(off), text(t("menu.preferences.abilities-off.hint"))))
        return linkTo(
            Component.textOfChildren(text(off, Screens.UNAVAILABLE_HINT), text(SEPARATOR + PREFERENCES + MORE, LINK)).decorate(TextDecoration.UNDERLINED),
            Nav.Preferences(back), clicks, hover,
        )
    }

    fun abilitiesOffTooltip(): Component = text(t("menu.preferences.abilities-off"), Screens.UNAVAILABLE_HINT)

    // ---------- Treasures ----------

    /** The label on its skill's page: Fishing's Treasure Hunter, Archaeology and Hylian Luck read "Treasures", Shake its own name. */
    fun treasureLabel(kind: TreasureKind, name: String): String = (if (kind == TreasureKind.SHAKE) name else TREASURES) + MORE

    fun treasureButton(kind: TreasureKind, name: String, noIcon: Boolean, clicks: Clicks, back: Nav): Button {
        val label = Screens.iconLabel(treasureLabel(kind, name), kind.icon, Screens.BUTTON_WIDTH, noIcon)
        val tooltip = lines(listOf(header(name), text(t("menu.treasures.hint"))))
        return button(label, tooltip, Screens.BUTTON_WIDTH, Nav.Treasures(kind, back), clicks)
    }

    private fun title(page: TreasurePage, words: Words, icon: Boolean, row: Component? = null): Component {
        val name = row ?: text(page.name)
        val rank = if (page.kind.byRank && page.maxRank > 0) text(SEPARATOR + words.rank(page.rank, page.maxRank), SOFT) else null
        val sprite = if (icon) Screens.sprite(page.kind.icon) else null
        return Component.textOfChildren(*listOfNotNull(sprite, sprite?.let { text(" ") }, name, rank).toTypedArray())
    }

    /**
     * "Next upgrade at level 500" (the rank is in the title; none at the top rank), "Level 420 · More from level 500",
     * or the level the first comes at.
     */
    internal fun where(page: TreasurePage, words: Words): Component? {
        page.unlockLevel?.let { return text(words.levelRequirement(it), SOFT) }
        if (page.kind.byRank) return page.nextLevel?.let { text(words.nextRank(it), SOFT) }
        val next = page.nextLevel?.let { t("menu.treasures.more-from", Format.number(it)) }
        val start = Screens.level(page.level)
        return if (next == null) text(start) else Component.textOfChildren(text(start), text(SEPARATOR + next, SOFT))
    }

    internal fun summary(page: TreasurePage): Component? {
        val chance = page.chance ?: return if (page.kind == TreasureKind.ARCHAEOLOGY) text(t("menu.treasures.summary.archaeology"), SOFT) else null
        val key = when (page.kind) {
            TreasureKind.FISHING -> "menu.treasures.summary.fishing"
            TreasureKind.SHAKE -> "menu.treasures.summary.shake"
            TreasureKind.HYLIAN_LUCK -> "menu.treasures.summary.hylian"
            TreasureKind.ARCHAEOLOGY -> "menu.treasures.summary.archaeology"
        }
        val template = t(key)
        val about = if (chance > 0.0) Component.textOfChildren(text(" "), phrase("menu.treasures.about", Format.oneIn(chance))) else null
        return Component.textOfChildren(
            *listOfNotNull(
                text(template.substringBefore("{0}")),
                text(Format.chance(chance), Screens.TEXT, TextDecoration.BOLD),
                text(template.substringAfter("{0}", "")),
                about,
            ).toTypedArray(),
        )
    }

    /** The rows that have something in them: a rarity without items gives nothing. */
    internal fun rows(page: TreasurePage): List<IndexedValue<TreasureRow>> = page.rows.withIndex().filter { it.value.items.isNotEmpty() }

    fun itemName(item: TreasureItem): Component {
        val name = item.customName?.let { text(it) } ?: Component.translatable(item.translationKey)
        return if (item.amount > 1) Component.textOfChildren(name, text(" ×" + Format.number(item.amount))) else name
    }

    /** "25 % of shakes", "0.13 % per block", "50 % of finds": the chance in white, the words soft. */
    internal fun chanceText(kind: TreasureKind, chance: Double): Component = when (kind) {
        TreasureKind.SHAKE -> phrase("menu.treasures.of-shakes", Format.chance(chance))
        TreasureKind.HYLIAN_LUCK -> phrase("menu.treasures.of-finds", Format.chance(chance))
        else -> phrase("menu.treasures.per-block", Format.chance(chance))
    }

    /** The row's group name, or its block's with "+3 more" where it stands for several: short enough for a button. */
    internal fun rowName(row: TreasureRow): Component {
        val name = if (row.group != null) row.group
        else if (row.others.isEmpty()) row.name
        else Component.textOfChildren(row.name, text(" " + t("menu.treasures.more-blocks", Format.number(row.others.size))))
        return name.colorIfAbsent(row.color ?: Screens.TEXT)
    }

    /**
     * Where the text can wrap (a body line, a Bedrock button): the group name, or every block written out. Archaeology's
     * config has no group words, so a row of blocks with the same treasures is named by all of them.
     */
    /** Up to this many blocks are written out; more get "+N more" and the full list in the hover. */
    private const val WRITTEN_OUT = 4

    internal fun fullName(row: TreasureRow): Component {
        if (row.group != null || row.others.isEmpty() || row.others.size > WRITTEN_OUT - 1) return rowName(row)
        val all = Component.join(net.kyori.adventure.text.JoinConfiguration.separator(text(", ")), listOf(row.name) + row.others)
        return all.colorIfAbsent(row.color ?: Screens.TEXT)
    }

    /** Every block a row stands for, where it stands for several. */
    private fun allBlocks(row: TreasureRow): Component? =
        if (row.others.isEmpty()) null else Component.join(net.kyori.adventure.text.JoinConfiguration.separator(text(", ")), listOf(row.name) + row.others)

    /** Fishing: "Common 3.5 % · each about 1 in 57"; the others name the mob, the blocks, the plants. */
    internal fun rowLine(kind: TreasureKind, row: TreasureRow): Component {
        val rate = row.rate ?: return fullName(row).let { name ->
            // Shortened (a group word, or "+N more"): every block in the hover
            if (name == rowName(row)) allBlocks(row)?.let { name.hoverEvent(HoverEvent.showText(lines(listOf(header(t("menu.treasures.blocks")), it)))) } ?: name
            else name
        }
        return Component.textOfChildren(
            rowName(row),
            text(" " + Format.chance(rate), Screens.TEXT),
            text(SEPARATOR, SOFT),
            phrase("menu.treasures.each", Format.oneIn(rate / row.items.size)),
        )
    }

    private fun itemHover(kind: TreasureKind, row: TreasureRow, item: TreasureItem): Component = lines(
        listOfNotNull(
            itemName(item).colorIfAbsent(Screens.TEXT).decorate(TextDecoration.BOLD),
            if (row.rate != null) rowName(row) else item.chance?.let { chanceText(kind, it) },
        ),
    )

    /**
     * Each icon is a sibling of the coloured text, never its child, which would tint it; an item without an icon is
     * named after the icons.
     */
    internal fun iconLine(kind: TreasureKind, row: TreasureRow): Component {
        val parts = mutableListOf<Component>()
        val unnamed = mutableListOf<Component>()
        for (item in row.items) {
            val icon = icon(item)
            if (icon == null) {
                unnamed += itemName(item).hoverEvent(HoverEvent.showText(itemHover(kind, row, item)))
                continue
            }
            if (parts.isNotEmpty()) parts += text(" ")
            parts += icon.hoverEvent(HoverEvent.showText(itemHover(kind, row, item)))
        }
        if (unnamed.isNotEmpty()) {
            if (parts.isNotEmpty()) parts += text(" ")
            parts += Component.join(net.kyori.adventure.text.JoinConfiguration.separator(text(", ", SOFT)), unnamed).color(SOFT)
        }
        return Component.textOfChildren(*parts.toTypedArray())
    }

    /**
     * The viewer's rank only. With icons: every row with its items as icons, each with its hover. Bedrock and clients
     * without icons: a button per row, which lists it.
     */
    fun treasures(page: TreasurePage, words: Words, bedrock: Boolean, clicks: Clicks, back: Nav, icons: Boolean = true): Screen {
        val sprites = Screens.sprites(icons, bedrock)
        val self = Nav.Treasures(page.kind, back)
        val head = Body(lines(listOfNotNull(where(page, words), summary(page))), Screens.BODY_WIDTH)
        val rows = rows(page)
        if (sprites) {
            val lines = rows.flatMap { (_, row) -> listOf(rowLine(page.kind, row), iconLine(page.kind, row)) }
            val body = if (lines.isEmpty()) listOf(head) else listOf(head, Body(lines(lines), Screens.BODY_WIDTH))
            return Screens.withBack(title(page, words, true), body, emptyList(), 1, back, clicks)
        }
        val buttons = rows.map { (i, row) ->
            val name = if (bedrock) fullName(row).color(null) else rowName(row)
            val label = if (row.rate == null) name
            else Component.textOfChildren(name, text(SEPARATOR + Format.chance(row.rate), if (bedrock) null else Screens.TEXT))
            button(label, null, Screens.BUTTON_WIDTH, Nav.TreasureRow(self, i), clicks)
        }
        return Screens.withBack(title(page, words, false), listOf(head), buttons, 2, back, clicks)
    }

    /** One row as a list: Fishing says the chance once, the others give each item's. */
    fun treasureRow(page: TreasurePage, index: Int, words: Words, clicks: Clicks, of: Nav.Treasures): Screen? {
        val row = page.rows.getOrNull(index)?.takeIf { it.items.isNotEmpty() } ?: return null
        val lines = mutableListOf<Component>()
        allBlocks(row)?.let { lines += Component.textOfChildren(text(t("menu.treasures.blocks") + ": ", SOFT), it) }
        row.rate?.let { rate ->
            lines += phrase("menu.treasures.rarity.summary", Format.chance(rate), Format.number(row.items.size), Format.oneIn(rate / row.items.size))
        }
        for (item in row.items) {
            lines += if (item.chance == null) itemName(item)
            else Component.textOfChildren(itemName(item), text(SEPARATOR, SOFT), chanceText(page.kind, item.chance))
        }
        return Screens.withBack(title(page, words, false, rowName(row).color(null)), listOf(Body(lines(lines), Screens.BODY_WIDTH)), emptyList(), 1, of, clicks)
    }

    // ---------- Settings ----------

    private class Switch(val name: String, val on: Boolean, val action: Action, val onText: Component, val offText: String, val bedrock: String)

    private fun switches(s: Switches, blastMining: String): List<Switch> = buildList {
        s.abilities?.let { on ->
            val key = Component.keybind("key.use", Screens.TEXT)
            val trigger = if (s.sneakOnly) split(t("menu.preferences.sneak-and"), key) else key
            add(
                Switch(
                    t("menu.preferences.abilities"), on, Action.Abilities,
                    split(t("menu.preferences.abilities.on"), trigger),
                    t("menu.preferences.abilities.off", blastMining),
                    t(if (s.sneakOnly) "menu.preferences.abilities.on.bedrock-sneak" else "menu.preferences.abilities.on.bedrock"),
                ),
            )
        }
        s.notifications?.let { on ->
            val off = t("menu.preferences.notifications.off") + if (s.reminder) " " + t("menu.preferences.notifications.reminder") else ""
            val onText = t("menu.preferences.notifications.on")
            add(Switch(t("menu.preferences.notifications"), on, Action.Notifications, text(onText), off, onText))
        }
        s.sound?.let { on ->
            val onText = t("menu.preferences.sound.on")
            add(Switch(t("menu.preferences.sound"), on, Action.LevelUpSound, text(onText), t("menu.preferences.sound.off"), onText))
        }
        s.xpBars?.let { on ->
            val onText = t("menu.preferences.xp-bars.on")
            add(Switch(t("menu.preferences.xp-bars"), on, Action.XpBars(!on), text(onText), t("menu.preferences.xp-bars.off"), onText))
        }
    }

    /** [template] with its `{0}` replaced by [part]. */
    private fun split(template: String, part: Component): Component =
        Component.textOfChildren(text(template.substringBefore("{0}")), part, text(template.substringAfter("{0}", "")))

    /** Another plugin cancelled the click's command: mcMMO never ran it. */
    fun refused(): String = t("menu.preferences.refused")

    fun state(on: Boolean): String = t(if (on) "menu.preferences.on" else "menu.preferences.off")

    /** "✔ Skill messages are off." and so on, after [action] left the switches at [now]. */
    fun feedback(action: Action, now: Switches): String? {
        fun line(key: String, on: Boolean?): String? = on?.let { t("menu.preferences.done.$key." + if (it) "on" else "off") }
        return when (action) {
            Action.Abilities -> line("abilities", now.abilities)
            Action.Notifications -> line("notifications", now.notifications)?.let {
                if (now.notifications == false && now.reminder) it + " " + t("menu.preferences.notifications.reminder") else it
            }
            Action.LevelUpSound -> line("sound", now.sound)
            is Action.XpBars -> line("xp-bars", now.xpBars)
        }
    }

    /**
     * Two columns, one button per switch, "Name: State". One status line, always there: the soft note, or for one
     * redraw [feedback], so the switches never move. Bedrock, without tooltips, gets what each does in the body.
     */
    fun preferences(
        switches: Switches, bedrock: Boolean, clicks: Clicks, back: Nav, feedback: String? = null, blastMining: String = "", refused: Boolean = false,
    ): Screen {
        val self = Nav.Preferences(back)
        val list = switches(switches, blastMining)
        val status = when {
            feedback == null -> text(t("menu.preferences.note"), Screens.TEXT)
            refused -> text(feedback, Screens.UNAVAILABLE_HINT)
            else -> text(feedback, DONE)
        }
        val body = if (!bedrock) listOf(Body(status, Screens.BODY_WIDTH))
        else listOf(
            Body(
                lines(list.map { Component.textOfChildren(header(it.name), Component.newline(), text(it.bedrock), text(" "), text(it.offText, SOFT)) }),
                Screens.BODY_WIDTH,
            ),
            Body(status, Screens.BODY_WIDTH),
        )
        val buttons = list.map { s ->
            val tooltip = lines(listOf(header(s.name), s.onText, text(s.offText, SOFT)))
            button(text(t("menu.preferences.state", s.name, state(s.on)), Screens.TEXT), tooltip, Screens.BUTTON_WIDTH, Nav.Run(s.action, self), clicks)
        }
        return Screens.withBack(text(PREFERENCES), body, buttons, 2, back, clicks)
    }

    /** For the locale test: a status line must stay one line in the body. */
    internal fun fitsOneLine(text: String): Boolean = LabelWidth.of(text) <= Screens.BODY_WIDTH
}
