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
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

/**
 * The treasure views, Your settings and Boosts, and the lines that lead to them from the overview and the skill pages.
 * Pure, like [Screens]; the plugin's locale words every sentence, mcMMO's names the things.
 */
object Extras {

    /** Items whose sprite is only drawn with a tint the item's own data gives: named instead. */
    private val TINTED = setOf("potion", "splash_potion", "lingering_potion", "tipped_arrow")

    /** Leather armour's default dye: its sprite is grey, Minecraft tints it. */
    val LEATHER: TextColor = TextColor.color(0xA06540)
    val DONE: TextColor = NamedTextColor.GREEN

    const val TREASURE_ICON = "heart_of_the_sea"
    const val BOOSTS_ICON = "experience_bottle"

    private fun t(key: String, vararg args: Any): String = Texts.current.get(key, *args)

    /** [key]'s sentence with its `{n}` filled from [values]: the words soft, the values (chances, odds) in white. */
    internal fun phrase(key: String, vararg values: String): Component {
        val template = t(key)
        val parts = mutableListOf<Component>()
        var at = 0
        for (match in PLACEHOLDER.findAll(template)) {
            if (match.range.first > at) parts += text(template.substring(at, match.range.first), SOFT)
            parts += text(values.getOrElse(match.groupValues[1].toInt()) { match.value }, NamedTextColor.WHITE)
            at = match.range.last + 1
        }
        if (at < template.length) parts += text(template.substring(at), SOFT)
        return Component.textOfChildren(*parts.toTypedArray())
    }

    private val PLACEHOLDER = Regex("\\{(\\d+)\\}")

    val BOOSTS: String get() = t("menu.title.boosts")
    val PREFERENCES: String get() = t("menu.title.preferences")
    val TREASURES: String get() = t("menu.treasures")

    /** The six rarities in the order mcMMO's stat line has them, with mcMMO's colour codes for them. */
    val RARITIES = listOf("COMMON" to '7', "UNCOMMON" to 'a', "RARE" to '9', "EPIC" to 'd', "LEGENDARY" to '6', "MYTHIC" to 'b')

    /**
     * The rarities' names and colours from mcMMO's `Fishing.SubSkill.TreasureHunter.Stat.Extra` ("Drop Rate: §7Common:
     * §e{0} §aUncommon: §e{1}…"), in [RARITIES]' order; Common in white, since its grey reads as greyed out. Null where
     * the template has another shape.
     */
    fun rarityNames(template: String): List<Pair<String, TextColor>>? {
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

    fun rarityColour(index: Int, code: Char = RARITIES[index].second): TextColor =
        if (index == 0) NamedTextColor.WHITE else CODES[code] ?: NamedTextColor.WHITE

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

    /** Gold only for an announced event that raises XP. */
    private fun gold(boosts: Boosts): Boolean = boosts.announced && boosts.rates.values.none { it < boosts.normal }

    private fun capitalized(s: String): String = s.replaceFirstChar { it.titlecase(Texts.current.locale) }

    private fun together(boosts: Boosts): Map<String, Double> = boosts.rates.keys.associateWith(boosts::together)

    /**
     * Gold and "XP event" while mcMMO announced one (white for one below normal, which only mcMMO 2.2 allows); a rate
     * changed without an event (`/xprate <rate> false`) in white and neutral words; soft for a perk alone.
     */
    internal fun boostText(boosts: Boosts): Component? = when {
        boosts.event -> {
            val event = rates(boosts.rates, boosts.normal)
            val kind = if (boosts.announced) "event" else "rate"
            val line = if (boosts.xpPerk) t("menu.boosts.line.$kind-perk", event, rates(together(boosts), boosts.normal, short = true))
            else t("menu.boosts.line.$kind", event)
            text(line, if (gold(boosts)) Screens.HIGHLIGHT else NamedTextColor.WHITE)
        }
        boosts.xpPerk -> text(t("menu.boosts.line.perk", rates(boosts.perks, 1.0, short = true)), SOFT)
        else -> null
    }

    /** Under the power level: the whole line opens Boosts; on Bedrock plain text, its button does that. */
    fun overviewBoostLine(boosts: Boosts, bedrock: Boolean, clicks: Clicks, back: Nav = Nav.Overview): Component? {
        val line = boostText(boosts) ?: return null
        if (bedrock) return line
        return linkTo(line.append(text(MORE)).decorate(TextDecoration.UNDERLINED), Nav.Boosts(back), clicks, boostsHint())
    }

    private fun boostsHint(): Component = lines(listOf(header(BOOSTS), text(t("menu.boosts.hint"))))

    /** A skill page's line under the XP bar: what the skill gains right now, and from what. */
    fun skillBoostLine(boost: SkillBoost, bedrock: Boolean, clicks: Clicks, back: Nav): Component {
        val line = if (boost.event == null) {
            text(t("menu.boosts.line.perk", Format.rate(boost.perk ?: 1.0)), SOFT)
        } else {
            val now = text(t("menu.boosts.skill.now", Format.rate(boost.total)), if (boost.belowNormal) NamedTextColor.WHITE else DONE)
            if (boost.perk == null) now
            else Component.textOfChildren(
                now,
                text(
                    SEPARATOR + t(if (boost.announced) "menu.boosts.skill.event" else "menu.boosts.skill.rate", Format.rate(boost.event)) + ", " +
                        t("menu.boosts.skill.perk", Format.rate(boost.perk)),
                    if (bedrock) SOFT else LINK,
                ),
            )
        }
        if (bedrock) return line
        return linkTo(line.append(text(MORE, LINK)).decorate(TextDecoration.UNDERLINED), Nav.Boosts(back), clicks, boostsHint())
    }

    /** The overview's skill tooltips: one line, without the parts. */
    fun tooltipBoostLine(boost: SkillBoost): Component =
        if (boost.event == null) text(t("menu.boosts.line.perk", Format.rate(boost.perk ?: 1.0)), SOFT)
        else text(t("menu.boosts.skill.now", Format.rate(boost.total)), if (boost.belowNormal) NamedTextColor.WHITE else DONE)

    /** "Your settings »" under the power level; Bedrock gets a button instead. */
    fun settingsLink(clicks: Clicks, back: Nav = Nav.Overview): Component =
        linkTo(text(PREFERENCES + MORE, LINK, TextDecoration.UNDERLINED), Nav.Preferences(back), clicks, settingsHint())

    private fun settingsHint(): Component = lines(listOf(header(PREFERENCES), text(t("menu.preferences.hint"))))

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
        val label = Screens.iconLabel(treasureLabel(kind, name), TREASURE_ICON, Screens.BUTTON_WIDTH, noIcon)
        val tooltip = lines(listOf(header(name), text(t("menu.treasures.hint"))))
        return button(label, tooltip, Screens.BUTTON_WIDTH, Nav.Treasures(kind, back), clicks)
    }

    private fun title(page: TreasurePage, words: Words, icon: Boolean, row: Component? = null): Component {
        val name = row ?: text(page.name)
        val rank = if (page.kind.byRank && page.maxRank > 0) text(SEPARATOR + words.rank(page.rank, page.maxRank), SOFT) else null
        val sprite = if (icon) Screens.sprite(TREASURE_ICON) else null
        return Component.textOfChildren(*listOfNotNull(sprite, sprite?.let { text(" ") }, name, rank).toTypedArray())
    }

    /** "Your rank · Next upgrade at level 500", "Level 420 · More from level 500", or the level the first comes at. */
    internal fun where(page: TreasurePage, words: Words): Component {
        page.unlockLevel?.let { return text(words.levelRequirement(it), SOFT) }
        val start = if (page.kind.byRank) t("menu.treasures.your-rank") else Screens.level(page.level)
        val next = page.nextLevel?.let { if (page.kind.byRank) words.nextRank(it) else t("menu.treasures.more-from", Format.number(it)) }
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
                text(Format.chance(chance), NamedTextColor.WHITE, TextDecoration.BOLD),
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

    /** The row's name, "+3 more" where it stands for several blocks: short enough for a button. */
    internal fun rowName(row: TreasureRow): Component {
        val name = if (row.others.isEmpty()) row.name
        else Component.textOfChildren(row.name, text(" " + t("menu.treasures.more-blocks", Format.number(row.others.size))))
        return name.colorIfAbsent(row.color ?: NamedTextColor.WHITE)
    }

    /** Every block a row stands for, where it stands for several. */
    private fun allBlocks(row: TreasureRow): Component? =
        if (row.others.isEmpty()) null else Component.join(net.kyori.adventure.text.JoinConfiguration.separator(text(", ")), listOf(row.name) + row.others)

    /** Fishing: "Common 3.5 % · each about 1 in 57"; the others name the mob, the blocks, the plants. */
    internal fun rowLine(kind: TreasureKind, row: TreasureRow): Component {
        val rate = row.rate ?: return allBlocks(row)?.let { rowName(row).hoverEvent(HoverEvent.showText(lines(listOf(header(t("menu.treasures.blocks")), it)))) } ?: rowName(row)
        return Component.textOfChildren(
            rowName(row),
            text(" " + Format.chance(rate), NamedTextColor.WHITE),
            text(SEPARATOR, SOFT),
            phrase("menu.treasures.each", Format.oneIn(rate / row.items.size)),
        )
    }

    private fun itemHover(kind: TreasureKind, row: TreasureRow, item: TreasureItem): Component = lines(
        listOfNotNull(
            itemName(item).colorIfAbsent(NamedTextColor.WHITE).decorate(TextDecoration.BOLD),
            if (row.rate != null) rowName(row) else item.chance?.let { chanceText(kind, it) },
        ),
    )

    /** Each icon is a sibling of the coloured text, never its child; an item without a sprite is named after the icons. */
    internal fun iconLine(kind: TreasureKind, row: TreasureRow): Component {
        val parts = mutableListOf<Component>()
        val unnamed = mutableListOf<Component>()
        for (item in row.items) {
            val sprite = if (item.id in TINTED) null else Screens.sprite(item.id)
            if (sprite == null) {
                unnamed += itemName(item).hoverEvent(HoverEvent.showText(itemHover(kind, row, item)))
                continue
            }
            val tinted = if (item.id.startsWith("leather_")) sprite.color(LEATHER) else sprite
            if (parts.isNotEmpty()) parts += text(" ")
            parts += tinted.hoverEvent(HoverEvent.showText(itemHover(kind, row, item)))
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
            val name = if (bedrock) rowName(row).color(null) else rowName(row)
            val label = if (row.rate == null) name
            else Component.textOfChildren(name, text(SEPARATOR + Format.chance(row.rate), if (bedrock) null else NamedTextColor.WHITE))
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

    // ---------- Your settings ----------

    private class Switch(val name: String, val on: Boolean, val action: Action, val onText: Component, val offText: String, val bedrock: String)

    private fun switches(s: Switches, blastMining: String): List<Switch> = buildList {
        s.abilities?.let { on ->
            val key = Component.keybind("key.use", NamedTextColor.WHITE)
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
            feedback == null -> text(t("menu.preferences.note"), SOFT)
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
            button(text(t("menu.preferences.state", s.name, state(s.on)), NamedTextColor.WHITE), tooltip, Screens.BUTTON_WIDTH, Nav.Run(s.action, self), clicks)
        }
        return Screens.withBack(text(PREFERENCES), body, buttons, 2, back, clicks)
    }

    // ---------- Boosts ----------

    /** "For everyone", "Yours", "Together", each only where it applies. */
    fun boosts(boosts: Boosts, bedrock: Boolean, clicks: Clicks, back: Nav, icons: Boolean = true): Screen {
        val body = mutableListOf<Body>()
        if (boosts.event) {
            val head = Component.textOfChildren(
                text(t("menu.boosts.everyone"), if (gold(boosts)) Screens.HIGHLIGHT else NamedTextColor.WHITE, TextDecoration.BOLD),
                boosts.since?.let { text(SEPARATOR + t("menu.boosts.running", Format.duration(it)), SOFT) } ?: Component.empty(),
            )
            body += Body(lines(listOf(head, text(capitalized(rates(boosts.rates, boosts.normal))))), Screens.BODY_WIDTH)
        }
        val yours = mutableListOf<Component>()
        val names = boosts.names
        if (boosts.xpPerk) yours += text(names.xp + ": " + rates(boosts.perks, 1.0))
        if (boosts.luck.isNotEmpty()) {
            yours += Component.textOfChildren(text(names.lucky + ": " + boosts.luck.joinToString(", ")), text(SEPARATOR + t("menu.boosts.luck"), SOFT))
        }
        boosts.cooldown?.let { yours += Component.textOfChildren(text(names.cooldowns + ": "), text(t("menu.boosts.cooldowns", Format.wholePercent(it)), SOFT)) }
        boosts.endurance?.let { yours += Component.textOfChildren(text(names.activation + ": "), text(t("menu.boosts.endurance", Format.number(it)), SOFT)) }
        if (yours.isNotEmpty()) body += Body(lines(listOf(header(t("menu.boosts.yours"))) + yours), Screens.BODY_WIDTH)
        if (boosts.event && boosts.xpPerk) {
            body += Body(lines(listOf(header(t("menu.boosts.together")), text(capitalized(rates(together(boosts), boosts.normal)), DONE))), Screens.BODY_WIDTH)
        }
        if (body.isEmpty()) body += Body(text(t("menu.boosts.none"), SOFT), Screens.BODY_WIDTH)
        val sprite = if (Screens.sprites(icons, bedrock)) Screens.sprite(BOOSTS_ICON) else null
        val title = if (sprite == null) text(BOOSTS) else Component.textOfChildren(sprite, text(" "), text(BOOSTS))
        return Screens.withBack(title, body, emptyList(), 1, back, clicks)
    }

    /** For the locale test: a status line must stay one line in the body. */
    internal fun fitsOneLine(text: String): Boolean = LabelWidth.of(text) <= Screens.BODY_WIDTH
}
