package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.LabelWidth
import de.devsylum.mcmmogui.text.Legacy
import de.devsylum.mcmmogui.text.Sprites
import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.text.icon
import de.devsylum.mcmmogui.platform.Features
import net.kyori.adventure.key.Key
import net.kyori.adventure.nbt.api.BinaryTagHolder
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents
import java.util.Locale
import java.util.UUID

/** Where a click leads; « Back leads to `back`. */
sealed interface Nav {
    data object Overview : Nav
    /** [of]: another player's page. */
    data class Skill(val id: String, val of: Player? = null) : Nav
    data class Guide(val id: String, val back: Nav = Skill(id)) : Nav
    /** [id] null is the power level. [page] null: the page [mark] stands on. [mark] is kept while paging and across tabs. */
    data class Top(val id: String?, val back: Nav, val page: Int? = 1, val mark: String? = null) : Nav
    data class Player(val name: String, val back: Nav) : Nav
    /** [name] null: the viewer's own. */
    data class Ranks(val name: String?) : Nav
    data object Close : Nav
    /**
     * The same dialog again: what a greyed-out button does, since a dialog can't disable one. [reason]: why it is
     * greyed, shown on top of the screen again where the screen has a line for it (the party screens).
     */
    data class Again(val reason: String? = null) : Nav
    /** The viewer's own rank only. */
    data class Treasures(val kind: TreasureKind, val back: Nav) : Nav
    /** One row of [of] as a list: Bedrock and clients without icons. */
    data class TreasureRow(val of: Treasures, val row: Int) : Nav
    data class Preferences(val back: Nav) : Nav
    /** Runs [action], then draws [then]; recorded as [then], so Again never runs it twice. */
    data class Run(val action: Action, val then: Nav) : Nav
}

fun interface Clicks {
    fun key(nav: Nav): Key
}

/** A dialog, before a Platform turns it into its own. */
data class Screen(
    val title: Component,
    val body: List<Body>,
    val buttons: List<Button>,
    val columns: Int,
    /**
     * What Escape on Java and the form's X on Bedrock do, shown as the dialog's own exit button. Only ever closing:
     * « Back is one of [buttons]. Null: they close the menu, and the server hears nothing.
     */
    val exit: Button?,
    /** Bedrock's form closes on every tap anyway; see [Screens.forBedrock]. */
    val closeOnClick: Boolean = false,
    /** Text fields, between the body and the buttons. Their values come with the click. */
    val inputs: List<Input> = emptyList(),
    /**
     * A confirmation: exactly two [buttons], yes and no, and Escape runs the second. Only where the second is a
     * harmless Cancel.
     */
    val confirmation: Boolean = false,
)

data class Body(val text: Component, val width: Int)

/** [reason]: why a greyed-out button is greyed. Java shows it in the [tooltip]; Bedrock, which has none, under the label. */
data class Button(val label: Component, val tooltip: Component?, val width: Int, val nav: Nav, val key: Key, val reason: Component? = null)

/** The overview's way to the party screens. */
data class PartyLink(val label: String, val nav: Nav)

/** A one-line text field; its value arrives with the click under [key]. */
data class Input(val key: String, val label: Component, val initial: String, val maxLength: Int, val width: Int = Screens.INPUT_WIDTH)

/**
 * Bedrock players get no sprites or heads (Geyser's forms can't draw them), and buttons instead of clickable text.
 * The colours are roles ([Palette]): config.yml's on Java, the defaults on Bedrock. The defaults are chosen for Java's
 * dark dialog. Geyser's form body is dark too, but its buttons are light:
 * [forBedrock] adapts the button labels' colours, doubles every "%" so that Bedrock shows it, and lets the form
 * close on a tap.
 */
object Screens {

    @Volatile
    var features: Features = Features.ALL

    // Four 110 px buttons a row and five rows fit a 480×270 GUI: 1920×1080 at GUI scale 4
    const val COLUMNS = 4
    const val GRID_BUTTON_WIDTH = 110

    /** The overview's tiles: four to a row fit every 16:9 screen at Auto GUI scale (measured in the 26.3 client). */
    const val OVERVIEW_BUTTON_WIDTH = 100
    const val BUTTON_WIDTH = 150
    const val BODY_WIDTH = 340
    const val INPUT_WIDTH = 200

    // The roles, in the colours of the palette the screen is built for (Palette.active): config.yml's on Java
    val TEXT: TextColor get() = Palette.active.text
    val HIGHLIGHT: TextColor get() = Palette.active.highlight
    val LINK: TextColor get() = Palette.active.link
    val SOFT: TextColor get() = Palette.active.soft
    val FAINT: TextColor get() = Palette.active.faint
    val SPOTLIGHT: TextColor get() = Palette.active.spotlight
    val NUMBERS: TextColor get() = Palette.active.numbers
    /** A greyed-out label: soft, with the reason in [UNAVAILABLE_HINT]. */
    val UNAVAILABLE: TextColor get() = SOFT

    // Fixed: what they state is the same on every server
    val UNAVAILABLE_HINT: TextColor = NamedTextColor.RED
    /** Done, unlocked, more: the tick, a setting changed, a boost in effect. */
    val DONE: TextColor = NamedTextColor.GREEN

    // In the server's language like every other label, not the client's (gui.back, gui.done, book.page_button.*): the
    // words are the client's own, taken into each locale file
    val BACK: Component get() = text("« " + Texts.current.get("menu.back"))
    val CLOSE: Component get() = text(Texts.current.get("menu.done"))
    val CANCEL: Component get() = text(Texts.current.get("menu.cancel"))
    val PREVIOUS_PAGE: Component get() = text("« " + Texts.current.get("menu.page.previous"))
    val NEXT_PAGE: Component get() = text(Texts.current.get("menu.page.next") + " »")

    const val MORE = " »"
    val LEADERBOARD: String get() = Texts.current.get("menu.leaderboard")
    val GUIDE: String get() = Texts.current.get("menu.guide")
    val POWER_LEVEL: String get() = Texts.current.get("menu.power-level")
    val NO_BOARD: String get() = Texts.current.get("menu.no-board")
    val NO_GUIDE: String get() = Texts.current.get("menu.no-guide")
    val NOBODY: String get() = Texts.current.get("menu.nobody")
    val NOT_LOADED: String get() = Texts.current.get("menu.not-loaded.board")
    val NOT_LOADED_LEVELS: String get() = Texts.current.get("menu.not-loaded.levels")
    val NOT_LOADED_RANKS: String get() = Texts.current.get("menu.not-loaded.ranks")
    /** mcMMO's JSON.Hover.Mystery, where its locale has none. */
    const val HIDDEN = "???"
    const val SEPARATOR = " · "
    private val EMPTY_PAYLOAD: BinaryTagHolder = BinaryTagHolder.binaryTagHolder("{}")
    private const val LEADERBOARD_ICON = "oak_sign"
    private const val GUIDE_ICON = "book"

    fun place(rank: Int): String = Texts.current.get("menu.place", Format.number(rank))

    fun level(level: Int): String = Texts.current.get("menu.level", Format.number(level))

    /** At the level cap there is nothing to count towards: the level alone. */
    fun levelXp(level: Int, xp: Int, needed: Int): String =
        if (needed <= 0) level(level) else Texts.current.get("menu.level-xp", Format.number(level), Format.number(xp), Format.number(needed))

    fun powerLevel(power: Int): String = Texts.current.get("menu.power-level.value", Format.number(power))

    /** "Mining", or "Mining · Notch" for another player's. */
    fun titled(title: String, player: String?): String = if (player == null) title else title + SEPARATOR + player

    fun guideTitle(skill: String): String = Texts.current.get("menu.title.guide", skill)

    /** [skill] null: the power level. */
    fun boardTitle(skill: String?): String = Texts.current.get("menu.title.leaderboard", skill ?: POWER_LEVEL)

    fun overviewTitle(player: String?): String = titled(Texts.current.get("menu.title.skills"), player)

    fun ranksTitle(player: String?): String = titled(Texts.current.get("menu.title.rankings"), player)

    fun notEnabledFor(player: String): String = Texts.current.get("menu.not-enabled-for", player)

    fun page(page: Int): String = Texts.current.get("menu.page", Format.number(page))

    fun noPlace(player: String): String = Texts.current.get("menu.no-place", player)

    private fun nobodyOn(page: Int): String = Texts.current.get("menu.nobody-on-page", Format.number(page))

    internal fun sprites(icons: Boolean, bedrock: Boolean) = icons && !bedrock && features.objects

    internal fun sprite(item: String): Component? = Sprites.of(item)?.component(features.itemAtlas)

    /**
     * [of]: another player's overview. [party]: the way to the party screens, own overview only: a link beside
     * Settings under the power level on Java, a tile beside Settings on Bedrock.
     */
    fun overview(
        overview: Overview, words: Words, bedrock: Boolean, clicks: Clicks, icons: Boolean = true, of: Nav.Player? = null,
        party: PartyLink? = null,
    ): Screen {
        val sprites = sprites(icons, bedrock)
        val power = text(powerLevel(overview.power)).let { line ->
            if (overview.powerRank == null) line else Component.textOfChildren(line, text(SEPARATOR, SOFT), text(place(overview.powerRank)))
        }
        val board = if (of == null) Nav.Top(null, Nav.Overview) else Nav.Top(null, of, null, of.name)
        var buttons = overview.skills.map { skillButton(it, words, !sprites, clicks, of) } +
            button(iconLabel(LEADERBOARD + MORE, LEADERBOARD_ICON, OVERVIEW_BUTTON_WIDTH, !sprites), null, OVERVIEW_BUTTON_WIDTH, board, clicks)
        val title = text(overviewTitle(overview.player))
        // Boosts and settings are the viewer's own: none of it on another player's overview
        val boost = overview.boosts?.takeIf { of == null }?.let { Extras.overviewBoostLine(it, bedrock) }
        val settings = overview.settings && of == null
        val partyLink = party?.takeIf { of == null }
        // The XP event (or the player's own perk) above the power level, Party and Settings as links under it.
        // Bedrock's forms have no clickable text, so there they are tiles after the leaderboard.
        val settingsNav = Nav.Preferences(Nav.Overview)
        val ways = listOfNotNull(partyLink?.let { it.label to it.nav }, if (settings) Extras.PREFERENCES to settingsNav else null)
        val links = if (bedrock) emptyList() else ways.map { (label, nav) -> link(text(label + MORE, LINK, TextDecoration.UNDERLINED), nav, clicks) }
        val link = links.singleOrNull() ?: links.takeIf { it.isNotEmpty() }?.let { Component.join(JoinConfiguration.separator(text(SEPARATOR, FAINT)), it) }
        if (bedrock) buttons = buttons + ways.map { (label, nav) -> button(text(label + MORE), null, OVERVIEW_BUTTON_WIDTH, nav, clicks) }
        val body = listOf(Body(lines(listOfNotNull(boost, power, link)), BODY_WIDTH))
        if (of != null) return withBack(title, body, buttons, COLUMNS, of.back, clicks)
        return Screen(title, body, buttons, COLUMNS, button(CLOSE, null, BUTTON_WIDTH, Nav.Close, clicks))
    }

    /**
     * « Back goes one step back and is the last of the buttons, as wide as they are. It is not the exit action, so
     * Escape and Bedrock's X close the whole menu.
     */
    internal fun withBack(title: Component, body: List<Body>, buttons: List<Button>, columns: Int, back: Nav, clicks: Clicks): Screen {
        val width = buttons.map { it.width }.distinct().singleOrNull() ?: BUTTON_WIDTH
        return Screen(title, body, buttons + button(BACK, null, width, back, clicks), columns, exit = null)
    }

    /**
     * A skill's name on its tile: the locale's shorter one (`menu.tile-name.<name>`) where the name with its level
     * doesn't fit, otherwise the name. Only for exactly that name, so an admin's own name or another mcMMO's is shown
     * as it is. The tooltip, titles and everything else keep the name.
     */
    fun tileName(name: String): String = Texts.current.find("menu.tile-name.$name") ?: name

    internal fun skillButton(entry: SkillEntry, words: Words, noIcon: Boolean, clicks: Clicks, of: Nav.Player? = null): Button {
        val level = " " + Format.number(entry.level)
        val shown = tileName(entry.name)
        val sprite = if (noIcon) null else sprite(entry.icon)
        val withIcon = sprite != null && LabelWidth.fits(LabelWidth.ICON + LabelWidth.of(shown + level), OVERVIEW_BUTTON_WIDTH)
        val nameColor = if (entry.enabled) null else UNAVAILABLE
        val levelColor = if (!entry.enabled || entry.level == 0) FAINT else NUMBERS
        val name = Component.textOfChildren(text(shown, nameColor), text(level, levelColor))
        val label = if (withIcon) Component.textOfChildren(sprite, text(" "), name) else name
        if (entry.enabled) return button(label, skillTooltip(entry, words, of?.name), OVERVIEW_BUTTON_WIDTH, Nav.Skill(entry.id, of), clicks)
        return button(label, skillTooltip(entry, words, of?.name), OVERVIEW_BUTTON_WIDTH, Nav.Again(), clicks, notEnabled(words, of?.name))
    }

    /** Why a skill is greyed out: for another player, that it isn't theirs. */
    private fun notEnabled(words: Words, player: String?): Component = text(player?.let(::notEnabledFor) ?: words.noPermission, UNAVAILABLE_HINT)

    internal fun skillTooltip(entry: SkillEntry, words: Words, player: String? = null): Component {
        val lines = mutableListOf<Component>(header(entry.name))
        if (!entry.enabled) return lines(lines + notEnabled(words, player))
        lines += levelLines(entry, words)
        entry.boost?.let { lines += Extras.tooltipBoostLine(it) }
        entry.rank?.let { lines += text(place(it), SOFT) }
        if (entry.abilitiesOff) lines += Extras.abilitiesOffTooltip()
        return lines(lines)
    }

    /** A child skill has no XP of its own: its parents' levels instead of the bar. */
    private fun levelLines(entry: SkillEntry, words: Words): List<Component> {
        val xpGain = entry.xpGain?.let { text(it, SOFT) }
        if (entry.child) {
            val parents = entry.parents.joinToString(SEPARATOR) { (name, lvl) -> "$name ${Format.number(lvl)}" }
            return listOfNotNull(text(level(entry.level)), xpGain, parents.ifEmpty { null }?.let { text(it, SOFT) })
        }
        val needed = entry.xpToNext ?: return listOfNotNull(text(level(entry.level)), xpGain)
        val fraction = Format.fraction(entry.xp, needed)
        return listOfNotNull(
            text(levelXp(entry.level, entry.xp, needed)),
            Component.textOfChildren(Format.bar(fraction), text(" " + Format.percent(fraction), SOFT)),
            xpGain,
        )
    }

    /** [of]: another player's page. */
    fun skill(page: SkillPage, words: Words, bedrock: Boolean, clicks: Clicks, icons: Boolean = true, of: Nav.Player? = null): Screen {
        val noIcon = !sprites(icons, bedrock)
        val entry = page.skill
        val self = Nav.Skill(entry.id, of)
        val summary = levelLines(entry, words).toMutableList()
        if (!entry.child) {
            val place = entry.rank?.let { SEPARATOR + place(it) } ?: ""
            summary[0] = summary[0].append(text(place, SOFT))
        }
        // Under the XP line and its bar: the viewer's own page only
        val boost = entry.boost?.takeIf { of == null }
        boost?.let { summary.add(if ((entry.xpToNext ?: 0) > 0) 2 else 1, Extras.skillBoostLine(it)) }
        page.cooldown?.let { summary += text(it, SOFT) }
        // The viewer's perks where they apply: Fast Recovery and Endurance under the super ability's cooldown, Luck
        // on each skill it covers
        page.boosts?.takeIf { of == null }?.let { boosts ->
            if (page.cooldown != null) {
                boosts.cooldown?.let { summary += Extras.cooldownPerkLine(boosts.names, it) }
                boosts.endurance?.let { summary += Extras.endurancePerkLine(boosts.names, it) }
            }
            if (entry.name in boosts.luck) summary += Extras.luckLine(boosts.names)
        }
        // What a death costs in this skill, where mcMMO's hardcore modes are on for it
        if (of == null) page.hardcore.forEach { summary += Extras.hardcoreLine(it) }

        val body = mutableListOf(Body(lines(summary), BODY_WIDTH))
        if (page.abilities.isNotEmpty()) {
            val off = if (entry.abilitiesOff && of == null) listOf(Extras.abilitiesOffLine(bedrock, clicks, self)) else emptyList()
            body += Body(lines(listOf(header(page.abilitiesHeader)) + off + abilityLines(page.abilities, words, bedrock, page.hiddenName)), BODY_WIDTH)
        }
        val stats = page.stats.flatMap { it.split('\n') }.filter { Legacy.strip(it).isNotBlank() }
        if (stats.isNotEmpty()) {
            body += Body(lines(listOf(header(page.statsHeader)) + stats.map(::statLine)), BODY_WIDTH)
        }

        val guide = if (page.guideSections > 0) {
            button(iconLabel(GUIDE + MORE, GUIDE_ICON, BUTTON_WIDTH, noIcon), null, BUTTON_WIDTH, Nav.Guide(entry.id, self), clicks)
        } else {
            unavailable(GUIDE + MORE, NO_GUIDE, clicks)
        }
        val board = if (!entry.child) {
            val board = if (of == null) Nav.Top(entry.id, self) else Nav.Top(entry.id, self, null, of.name)
            button(iconLabel(LEADERBOARD + MORE, LEADERBOARD_ICON, BUTTON_WIDTH, noIcon), null, BUTTON_WIDTH, board, clicks)
        } else {
            unavailable(LEADERBOARD + MORE, NO_BOARD, clicks)
        }
        val name = text(titled(entry.name, page.player))
        val title = (if (noIcon) null else sprite(entry.icon))?.let { Component.textOfChildren(it, text(" "), name) } ?: name
        val own = if (of != null) emptyList() else page.treasures.map { (kind, name) -> Extras.treasureButton(kind, name, noIcon, clicks, self) }
        return withBack(title, body, own + listOf(guide, board), 2, of ?: Nav.Overview, clicks)
    }

    /**
     * The first locked ability is always named, even when a further rank comes first. Every other locked one shows only
     * the level it unlocks at, as mcMMO hides them: no name or description, in the hover text neither. [named] names
     * every one.
     */
    internal fun abilityLines(
        abilities: List<Ability>, words: Words, bedrock: Boolean = false, hidden: String = HIDDEN, named: Boolean = false,
    ): List<Component> {
        val sorted = abilities.sortedWith(compareBy<Ability> { it.unlockLevel }.thenBy { it.name })
        val next = next(sorted)
        val firstLocked = sorted.firstOrNull { !it.unlocked }
        return sorted.map { ability ->
            val highlight = ability == next
            // [named]: nothing is a secret (the party's features)
            val secret = !named && !ability.unlocked && !highlight && ability != firstLocked
            val line = if (ability.unlocked) {
                val parts = mutableListOf<Component>(text("✔ ", DONE), text(ability.name, if (highlight) HIGHLIGHT else null))
                if (ability.maxRank > 1) parts += text(SEPARATOR + words.rank(ability.rank, ability.maxRank), SOFT)
                ability.nextLevel?.let { parts += text(SEPARATOR + words.nextRank(it), if (highlight) HIGHLIGHT else SOFT) }
                Component.textOfChildren(*parts.toTypedArray())
            } else {
                Component.textOfChildren(
                    text(if (secret) hidden else ability.name, if (highlight) HIGHLIGHT else SOFT),
                    text(SEPARATOR + words.levelRequirement(ability.unlockLevel), if (highlight) HIGHLIGHT else FAINT),
                )
            }
            // Geyser's form shows no hover text: there the description goes under the line
            if (bedrock && !secret && ability.description.isNotBlank()) Component.textOfChildren(line, Component.newline(), text(ability.description, SOFT))
            else line.hoverEvent(HoverEvent.showText(if (secret) hiddenTooltip(ability, words, hidden) else abilityTooltip(ability, words)))
        }
    }

    /** The lowest level at which a locked ability or a further rank comes. */
    internal fun next(abilities: List<Ability>): Ability? = abilities
        .mapNotNull { a -> (if (a.unlocked) a.nextLevel else a.unlockLevel)?.let { a to it } }
        .minByOrNull { it.second }?.first

    private fun abilityTooltip(ability: Ability, words: Words): Component {
        val lines = mutableListOf<Component>(header(ability.name))
        if (ability.description.isNotBlank()) lines += text(ability.description)
        if (ability.maxRank > 1 && ability.unlocked) lines += text(words.rank(ability.rank, ability.maxRank), SOFT)
        if (!ability.unlocked) lines += text(words.levelRequirement(ability.unlockLevel), SOFT)
        return lines(lines)
    }

    private fun hiddenTooltip(ability: Ability, words: Words, hidden: String): Component =
        lines(listOf(header(hidden), text(words.levelRequirement(ability.unlockLevel), SOFT)))

    internal fun statLine(line: String): Component {
        val (label, value) = Legacy.labelValue(line)
        return if (value == null) text(label, SOFT) else Component.textOfChildren(text("$label: ", SOFT), text(value))
    }

    /** All sections on one page, which the client scrolls. No wiki link on Bedrock: Geyser's forms can't open one. */
    fun guide(guide: GuidePage, words: Words, bedrock: Boolean, clicks: Clicks, back: Nav = Nav.Skill(guide.skillId)): Screen {
        val wiki = if (bedrock) null else wikiUrl(guide.skillId)?.let { wikiLine(words.wiki, it) }
        return withBack(text(guide.title), listOf(Body(guideText(guide.blocks, wiki), BODY_WIDTH)), emptyList(), 1, back, clicks)
    }

    internal fun guideText(blocks: List<de.devsylum.mcmmogui.text.Guide.Block>, wiki: Component? = null): Component {
        val lines = blocks.flatMapIndexed { i, block ->
            if (!block.heading) listOf(text(block.text))
            else listOfNotNull(if (i > 0) Component.empty() else null, header(block.text))
        }
        return lines(if (wiki == null) lines else lines + Component.empty() + wiki)
    }

    /** The skills with a page at wiki.mcmmo.org/skills/<skill>. The wiki renders client-side, so it can't be probed. */
    private val WIKI_PAGES = setOf(
        "acrobatics", "alchemy", "archery", "axes", "crossbows", "excavation", "fishing", "herbalism", "maces", "mining",
        "repair", "salvage", "smelting", "spears", "swords", "taming", "tridents", "unarmed", "woodcutting",
    )

    internal fun wikiUrl(skillId: String): String? =
        skillId.lowercase(Locale.ROOT).takeIf { it in WIKI_PAGES }?.let { "https://wiki.mcmmo.org/skills/$it" }

    /** The server never hears this click; under afterAction NONE the guide stays on screen. */
    private fun wikiLine(label: String, url: String): Component =
        text(label, LINK, TextDecoration.UNDERLINED).clickEvent(ClickEvent.openUrl(url)).hoverEvent(HoverEvent.showText(text(url)))

    fun board(board: Board, tabs: List<Tab>, back: Nav, bedrock: Boolean, clicks: Clicks, notice: String? = null): Screen {
        val body = mutableListOf<Body>()
        val title = if (board.page > 1) board.title + SEPARATOR + page(board.page) else board.title
        if (!bedrock) body += Body(tabLine(board, tabs, back, clicks), BODY_WIDTH)
        if (notice != null) {
            body += Body(text(notice, UNAVAILABLE_HINT), BODY_WIDTH)
            return withBack(text(title), body, if (bedrock) tabButtons(board, tabs, back, clicks) else emptyList(), 2, back, clicks)
        }
        board.markNotice?.let { body += Body(text(it, SOFT), BODY_WIDTH) }
        body += Body(boardLines(board, bedrock, back, clicks), BODY_WIDTH)
        val pages = pages(board)
        if (!bedrock && pages.isNotEmpty()) {
            val links = pages.map { (label, n) -> link(label.color(LINK), pageNav(board, back, n), clicks) }
            body += Body(Component.join(JoinConfiguration.separator(text(SEPARATOR, FAINT)), links), BODY_WIDTH)
        }
        val buttons = if (!bedrock) emptyList() else {
            pages.map { (label, n) -> button(label, null, BUTTON_WIDTH, pageNav(board, back, n), clicks) } +
                listOfNotNull(board.self?.let { button(text(place(it.rank) + MORE), null, BUTTON_WIDTH, ownPlace(board, it, back), clicks) }) +
                tabButtons(board, tabs, back, clicks)
        }
        return withBack(text(title), body, buttons, 2, back, clicks)
    }

    internal fun pages(board: Board): List<Pair<Component, Int>> = buildList {
        val page = board.page
        // Past the end, the pages before may be empty too: only the way back to the first
        if (board.rows.isEmpty()) {
            if (page > 1) add(text(page(1)) to 1)
            return@buildList
        }
        if (page > 2) add(text(page(1)) to 1)
        if (page > 1) add(PREVIOUS_PAGE to page - 1)
        if (board.hasNext) add(NEXT_PAGE to page + 1)
    }

    private fun pageNav(board: Board, back: Nav, page: Int) = Nav.Top(board.skillId, back, page, board.marked)

    private fun ownPlace(board: Board, self: Board.Row, back: Nav) = Nav.Top(board.skillId, back, Boards.pageOf(self.rank), self.name)

    private fun tabTarget(tab: Tab, board: Board, back: Nav) =
        if (board.marked != null) Nav.Top(tab.skillId, back, null, board.marked) else Nav.Top(tab.skillId, back)

    private fun tabButtons(board: Board, tabs: List<Tab>, back: Nav, clicks: Clicks) =
        tabs.filter { it.skillId != board.skillId }.map { button(text(it.label), null, BUTTON_WIDTH, tabTarget(it, board, back), clicks) }

    private fun tabLine(board: Board, tabs: List<Tab>, back: Nav, clicks: Clicks): Component {
        val parts = tabs.map { tab ->
            if (tab.skillId == board.skillId) text(tab.label, TEXT, TextDecoration.UNDERLINED)
            else link(text(tab.label, LINK), tabTarget(tab, board, back), clicks, tab.title)
        }
        return Component.join(JoinConfiguration.separator(text(SEPARATOR, FAINT)), parts)
    }

    internal fun boardLines(board: Board, bedrock: Boolean, back: Nav = Nav.Overview, clicks: Clicks? = null): Component {
        if (board.rows.isEmpty() && board.self == null) {
            return text(if (board.page > 1) nobodyOn(board.page) else NOBODY, TEXT)
        }
        val lines = board.rows.map { row(it, bedrock) }.toMutableList()
        board.self?.let {
            lines += text("…", SOFT)
            val line = row(it, bedrock)
            lines += if (bedrock || clicks == null) line else link(line, ownPlace(board, it, back), clicks)
        }
        return lines(lines)
    }

    /** Siblings, not children: a head takes the colour of the text it is a child of. */
    private fun row(row: Board.Row, bedrock: Boolean): Component {
        val color = when {
            row.marked -> HIGHLIGHT
            row.self -> LINK
            else -> null
        }
        val parts = mutableListOf<Component>(text(Format.number(row.rank) + ". ", color ?: SOFT))
        if (!bedrock && features.objects) {
            parts += head(row.name, row.uuid, row.skin)
            parts += text(" ")
        }
        parts += text(row.name, color ?: TEXT)
        parts += text(SEPARATOR + Format.number(row.value), SOFT)
        return Component.textOfChildren(*parts.toTypedArray())
    }

    /**
     * A player's face, as the 26.3 client draws a head object (ResolvableProfile, read in its bytecode): a profile with
     * both a name and an id counts as complete, so the client looks nothing up, and without a skin it draws one of the
     * default skins, picked by the id's hash. That was every party head and every leaderboard row with a known UUID. A
     * profile with only a name or only an id is looked up: in the tab list first (the server's own profile, skin
     * included), then at Mojang, by name or by id.
     *
     * So: with [skin], the online player's own (Player#getPlayerProfile), all three, drawn as sent. Without it, a
     * Mojang UUID (version 4) alone, which finds the skin even after a rename. Anything else, an offline-mode UUID
     * (version 3, no account behind it) or none, the name alone, which Mojang answers with that name's skin.
     */
    internal fun head(name: String, uuid: UUID?, skin: Skin?): Component {
        val head = ObjectContents.playerHead().hat(true)
        when {
            skin != null && uuid != null -> head.name(name).id(uuid).profileProperty(
                if (skin.signature == null) PlayerHeadObjectContents.property(TEXTURES, skin.value)
                else PlayerHeadObjectContents.property(TEXTURES, skin.value, skin.signature),
            )
            uuid != null && uuid.version() == MOJANG_UUID -> head.id(uuid)
            else -> head.name(name)
        }
        return icon(head.build())
    }

    private const val TEXTURES = "textures"
    private const val MOJANG_UUID = 4

    fun ranks(ranks: Ranks, clicks: Clicks, notice: String? = null): Screen {
        val exit = button(CLOSE, null, BUTTON_WIDTH, Nav.Close, clicks)
        val body = if (notice != null) text(notice, UNAVAILABLE_HINT) else lines(ranks.lines.map { text(it) })
        return Screen(text(ranks.title), listOf(Body(body, BODY_WIDTH)), emptyList(), 2, exit)
    }

    internal fun button(label: Component, tooltip: Component?, width: Int, nav: Nav, clicks: Clicks, reason: Component? = null) =
        Button(label, tooltip, width, nav, clicks.key(nav), reason)

    /** Greyed out, the reason in the tooltip and, on Bedrock, under the label ([Button.reason]). */
    private fun unavailable(label: String, reason: String, clicks: Clicks) =
        text(reason, UNAVAILABLE_HINT).let { button(text(label, UNAVAILABLE), it, BUTTON_WIDTH, Nav.Again(), clicks, it) }

    internal fun iconLabel(label: String, icon: String, width: Int, noIcon: Boolean): Component {
        val sprite = if (noIcon) null else sprite(icon)
        return if (sprite != null && LabelWidth.fits(LabelWidth.ICON + LabelWidth.of(label), width)) {
            Component.textOfChildren(sprite, text(" "), text(label))
        } else text(label)
    }

    /** The whole of [label] is the link. */
    internal fun linkTo(label: Component, nav: Nav, clicks: Clicks, hover: Component?): Component {
        val link = label.clickEvent(ClickEvent.custom(clicks.key(nav), EMPTY_PAYLOAD))
        return if (hover == null) link else link.hoverEvent(HoverEvent.showText(hover))
    }

    internal fun link(label: Component, nav: Nav, clicks: Clicks, hover: String? = null): Component {
        // (Key, BinaryTagHolder) is the one form Adventure 4.23 to 5.2 all have
        val link = label.clickEvent(ClickEvent.custom(clicks.key(nav), EMPTY_PAYLOAD))
        return if (hover == null) link else link.hoverEvent(HoverEvent.showText(text(hover)))
    }

    /**
     * Geyser's form is light where Java's dialog is dark: a light grey panel, whose own text is white, and light grey
     * buttons with dark grey text. So the body's text turns black, white takes the form's own colour, and every other
     * colour its dark shade; gold, which has none among the codes Bedrock knows, turns dark purple. Hover texts stay
     * as they are: a form shows none.
     * Grey on the light grey (#C6C6C6) is 1.4:1, gold 1.1:1; dark grey 4.4:1, dark purple 3.7:1. Dark green is only
     * 1.8:1, but the darkest green there is, and marks only the tick and the bar, whose empty part turns the paler grey.
     *
     * The form closes on a tap whatever the dialog says. Under after_action NONE Geyser then shows the same form again,
     * and when the next dialog comes it closes that one and sends the new one straight after. The Bedrock client can
     * drop the new form while it is still closing the old one; Geyser takes that for the X and runs the exit action,
     * which used to be « Back. Under CLOSE Geyser sends only the new form, once it comes.
     *
     * Every "%" is doubled: see [percents].
     */
    fun forBedrock(screen: Screen): Screen = screen.copy(
        title = percents(screen.title),
        body = screen.body.map { it.copy(text = percents(it.text)) },
        inputs = screen.inputs.map { it.copy(label = percents(it.label)) },
        buttons = screen.buttons.map { it.copy(label = percents(onLight(withReason(it), null))) },
        exit = screen.exit?.let { it.copy(label = percents(onLight(it.label, null))) },
        closeOnClick = true,
    )

    /**
     * The Java client draws a warning button right of a server dialog's title and centres the two together, so the
     * title alone sits left of the middle. [centredTitle] moves it back; Bedrock's form has no such button.
     */
    fun forJava(screen: Screen): Screen = screen.copy(title = centredTitle(screen.title))

    /**
     * [title] behind [TITLE_SPACER] px of the default font's spaces: a bold space advances 5 px (4 px and the bold
     * offset, 26.3's EmptyGlyph), so six make the 30 px exactly. Plain text: no font, no resource pack. A pack that
     * hides the warning button can't be seen from the server, so every Java title gets it: with such a pack the title
     * is centred; without one it is centred too, the button 10 px to its right.
     */
    internal fun centredTitle(title: Component): Component =
        Component.textOfChildren(text(" ".repeat(TITLE_SPACER / BOLD_SPACE)).decorate(TextDecoration.BOLD), title)

    /** The warning button and the gap before it: the width the title is centred together with. */
    internal const val TITLE_SPACER = 30

    /** The default font's space, bold: 4 px and the bold offset. */
    private const val BOLD_SPACE = 5

    /** A greyed-out button's reason as a second line: Geyser's form neither greys a button nor shows a tooltip. */
    private fun withReason(button: Button): Component =
        button.reason?.let { Component.textOfChildren(button.label, Component.newline(), it.color(UNAVAILABLE_HINT)) } ?: button.label

    /**
     * The Bedrock client reads a form's text as one of its format strings, in which "%" starts a translation key or an
     * argument, and a "%" that is neither is dropped: "30 %" showed as "30", mcMMO's "12.50%" as "12.50". Its literal
     * percent is "%%", as in its own lang files (`options.percent.format=%s%%`). Geyser passes the dialog's text on as
     * it is (it doubles "%" itself only for the scoreboard, death messages and boss bars, GeyserMC/Geyser#6437).
     */
    internal fun percents(c: Component): Component {
        val own = if (c is TextComponent && '%' in c.content()) c.content(c.content().replace("%", "%%")) else c
        return if (own.children().isEmpty()) own else own.children(own.children().map(::percents))
    }

    private val ON_LIGHT: Map<Int, TextColor> = mapOf(
        Palette.DEFAULT.soft to NamedTextColor.DARK_GRAY,
        Palette.DEFAULT.highlight to NamedTextColor.DARK_PURPLE,
        Palette.DEFAULT.link to NamedTextColor.DARK_BLUE,
        DONE to NamedTextColor.DARK_GREEN,
        NamedTextColor.RED to NamedTextColor.DARK_RED,
    ).mapKeys { it.key.value() }

    /** [text]: what white becomes, null for the form's own text colour. */
    private fun onLight(c: Component, text: TextColor?): Component {
        if (Format.isEmptyPart(c)) return c.color(NamedTextColor.GRAY)
        val color = c.color()?.let { if (it.value() == NamedTextColor.WHITE.value()) text else ON_LIGHT[it.value()] ?: it }
        return c.color(color).children(c.children().map { onLight(it, text) })
    }

    internal fun header(text: String): Component = text(text, TEXT, TextDecoration.BOLD)

    internal fun lines(lines: List<Component>): Component = Component.join(JoinConfiguration.newlines(), lines)
}
