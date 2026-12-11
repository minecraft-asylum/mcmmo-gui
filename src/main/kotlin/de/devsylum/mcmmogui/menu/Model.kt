package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.Guide
import de.devsylum.mcmmogui.text.Legacy
import java.text.MessageFormat
import java.util.Locale
import java.util.UUID

/** [id] is mcMMO's PrimarySkillType name. */
data class SkillEntry(
    val id: String,
    val name: String,
    val icon: String,
    val level: Int,
    val xp: Int,
    // Null when mcMMO can't count it (McmmoSource.xpToNext): the level alone, without XP and bar
    val xpToNext: Int?,
    // Salvage and Smelting: no XP of their own, no leaderboard
    val child: Boolean = false,
    val parents: List<Pair<String, Int>> = emptyList(),
    val xpGain: String? = null,
    val enabled: Boolean = true,
    // Null when unranked or not loaded
    val rank: Int? = null,
    // The viewer's own, not a child skill, below its level cap, and only while a boost applies to it
    val boost: SkillBoost? = null,
    // The viewer's own skill with a super ability, while the viewer has abilities switched off (/mcability)
    val abilitiesOff: Boolean = false,
)

/** [player] null: the viewer's own. [boosts] and [settings]: the viewer's own only. */
data class Overview(
    val power: Int,
    val powerRank: Int?,
    val skills: List<SkillEntry>,
    val player: String? = null,
    val boosts: Boosts? = null,
    // Whether "Settings" has a switch to show
    val settings: Boolean = false,
)

data class Ability(
    val name: String,
    val description: String,
    // 0 locked, -1 for an ability without ranks
    val rank: Int,
    val maxRank: Int,
    val unlockLevel: Int,
    // Null at the last rank or without ranks
    val nextLevel: Int?,
) {
    val unlocked: Boolean get() = rank != 0
}

data class SkillPage(
    val skill: SkillEntry,
    val abilities: List<Ability>,
    val abilitiesHeader: String,
    val statsHeader: String,
    val stats: List<String>,
    val cooldown: String?,
    val guideSections: Int,
    val hiddenName: String = Screens.HIDDEN,
    // Null: the viewer's own
    val player: String? = null,
    // The treasure views this page links to, with mcMMO's name for each; the viewer's own page only
    val treasures: List<Pair<TreasureKind, String>> = emptyList(),
    val boosts: Boosts? = null,
    // mcMMO's hardcore modes on for this skill; the viewer's own page only
    val hardcore: List<Hardcore> = emptyList(),
)

/**
 * One of mcMMO's hardcore modes, switched on for a skill: on death the player loses [percent] of their levels above
 * [threshold] ([Mode.DEATH_PENALTY]); a player who kills them takes [percent] of their levels, once those are above
 * [threshold] ([Mode.VAMPIRISM]). As HardcoreManager counts them.
 */
data class Hardcore(val mode: Mode, val percent: Double, val threshold: Int) {
    enum class Mode { DEATH_PENALTY, VAMPIRISM }

    companion object {
        /**
         * The modes on for one skill, from what mcMMO's config answers for it now ([on]) and for every skill
         * ([percent], [threshold]). A child skill has none: HardcoreManager goes over the non-child skills only. A share
         * of 0 takes nothing.
         */
        fun of(child: Boolean, on: (Mode) -> Boolean, percent: (Mode) -> Double, threshold: (Mode) -> Int): List<Hardcore> =
            if (child) emptyList()
            else Mode.entries.filter(on).map { Hardcore(it, percent(it), threshold(it)) }.filter { it.percent > 0.0 }
    }
}

data class GuidePage(
    val skillId: String,
    val title: String,
    val blocks: List<Guide.Block>,
)

/**
 * The words mcMMO's locale has for what the screens show of it, as /<skill> words them. Templates keep mcMMO's `{0}`
 * placeholders for [fill]. The frame itself (titles, the level line, the buttons) is the plugin's own: mcMMO's
 * headers are written for chat, in capitals and with banners.
 */
data class Words(
    val noPermission: String,
    val wiki: String,
    val rank: String,
    val nextRank: String,
    val levelRequirement: String,
) {
    fun rank(rank: Int, of: Int) = fill(this.rank, "$rank/$of")

    fun nextRank(level: Int) = fill(nextRank, Format.number(level))

    fun levelRequirement(level: Int) = "$levelRequirement: ${Format.number(level)}"

    companion object {
        /** [locale] as LocaleLoader.getString(key), colour codes as §. */
        fun read(locale: (String) -> String): Words {
            fun text(key: String) = Legacy.strip(locale(key)).trim()
            return Words(
                noPermission = text("mcMMO.NoPermission"),
                wiki = text("Overhaul.mcMMO.MmoInfo.Wiki").trim('[', ']', ' '),
                rank = locale("JSON.Hover.Rank"),
                nextRank = locale("JSON.Hover.NextRank"),
                levelRequirement = text("JSON.LevelRequirement"),
            )
        }

        /** As LocaleLoader fills a template, quotes included; numbers come already formatted. */
        fun fill(template: String, vararg args: String): String =
            Legacy.strip(MessageFormat(template.replace("'", "''"), Locale.US).format(args)).trim()
    }
}

/** [skillId] null: the power level. */
data class Tab(val skillId: String?, val label: String, val icon: String?, val title: String = label)

data class Board(
    val skillId: String?,
    val title: String,
    val rows: List<Row>,
    // The viewer below the shown rows; only on the first page
    val self: Row?,
    val page: Int = 1,
    val hasNext: Boolean = false,
    val marked: String? = null,
    // Why [marked] is not on the page
    val markNotice: String? = null,
) {
    /** [skin]: an online player's, for the head ([Screens.head]). */
    data class Row(
        val rank: Int, val name: String, val uuid: UUID?, val value: Int, val self: Boolean, val marked: Boolean = false, val skin: Skin? = null,
    )
}

/**
 * A player's skin as their profile carries it: Minecraft's `textures` property, base64, with Mojang's signature on an
 * online-mode server (or behind a proxy that forwards it), none where a plugin made it up.
 */
data class Skin(val value: String, val signature: String?)

data class Ranks(
    val title: String,
    val lines: List<String>,
)

object Boards {

    /** As mcMMO's /mctop, so `/mctop 3` is the same page in both. */
    const val SIZE = 10

    /** Far beyond any server, and no int overflow in the offset. */
    const val MAX_PAGE = 100_000

    fun pageOf(rank: Int): Int = (rank - 1) / SIZE + 1

    fun firstOf(page: Int): Int = (page - 1) * SIZE + 1

    /** [ownRank]: null or below 1 when unranked. */
    fun of(
        skillId: String?,
        title: String,
        top: List<Pair<String, Int>>,
        viewer: String,
        ownValue: Int,
        ownRank: Int?,
        uuidOf: (String) -> UUID? = { null },
        page: Int = 1,
        hasNext: Boolean = false,
        marked: String? = null,
        markNotice: String? = null,
        /** An online player's skin, by name. */
        skinOf: (String) -> Skin? = { null },
    ): Board {
        val first = firstOf(page)
        val rows = top.take(SIZE).mapIndexed { i, (name, value) -> row(first + i, name, value, viewer, marked, uuidOf, skinOf) }
        val listed = rows.any { it.self }
        val self = if (page == 1 && !listed && ownRank != null && ownRank > rows.size && ownValue > 0) {
            row(ownRank, viewer, ownValue, viewer, marked, uuidOf, skinOf)
        } else null
        return Board(skillId, title, rows, self, page, hasNext, marked, markNotice)
    }

    private fun row(rank: Int, name: String, value: Int, viewer: String, marked: String?, uuidOf: (String) -> UUID?, skinOf: (String) -> Skin?) = Board.Row(
        rank, name, uuidOf(name), value,
        self = name.equals(viewer, ignoreCase = true),
        marked = marked != null && name.equals(marked, ignoreCase = true),
        skin = skinOf(name),
    )
}

/**
 * The treasure views, each reached from its skill's page ([skillId]). [subSkill] is mcMMO's SubSkillType name.
 * [byRank]: what can drop follows the sub-skill's rank (Fishing's loot tier, Shake's chance); otherwise each
 * treasure has a level of its own.
 */
enum class TreasureKind(val subSkill: String, val skillId: String, val byRank: Boolean, val icon: String) {
    FISHING("FISHING_TREASURE_HUNTER", "FISHING", true, "fishing_rod"),
    SHAKE("FISHING_SHAKE", "FISHING", true, "lead"),
    ARCHAEOLOGY("EXCAVATION_ARCHAEOLOGY", "EXCAVATION", false, "brush"),
    HYLIAN_LUCK("HERBALISM_HYLIAN_LUCK", "HERBALISM", false, "poppy"),
    ;

    companion object {
        fun of(skillId: String): List<TreasureKind> = entries.filter { it.skillId == skillId }
    }
}

/**
 * What the menu keeps of one of mcMMO's treasures: copied on the main thread, never the stack itself, which mcMMO
 * changes after every catch. [id]: the item's key ("diamond_sword"), for its sprite. [translationKey]: the name the
 * client gives that very item, a potion's with its effect ("item.minecraft.splash_potion.effect.healing").
 */
data class TreasureItem(
    val id: String,
    val translationKey: String,
    val amount: Int = 1,
    val customName: String? = null,
    // Its own chance in percent, where every item rolls apart; null where the row's rate is shared evenly (Fishing)
    val chance: Double? = null,
    // A potion's or tipped arrow's colour (RGB), which Minecraft tints its sprite with
    val tint: Int? = null,
)

/**
 * A rarity (Fishing), or what the items come from: a mob (Shake), blocks (Archaeology), plants (Hylian Luck). Where
 * several blocks give the same, [name] is one of them and [others] the rest, which only the row's own list names.
 * [group]: the name mcMMO's config gives those blocks together (Hylian Luck's "Pots"), shown instead of [name].
 */
data class TreasureRow(
    val name: net.kyori.adventure.text.Component,
    val color: net.kyori.adventure.text.format.TextColor? = null,
    // Fishing: the rarity's share of catches, split evenly among its items
    val rate: Double? = null,
    val items: List<TreasureItem>,
    val others: List<net.kyori.adventure.text.Component> = emptyList(),
    val group: net.kyori.adventure.text.Component? = null,
)

/**
 * The viewer's own rank or level only. [rank] is the one shown: below the first, the first, with [unlockLevel] the
 * level it comes at. [maxRank] 0: a view by level. [nextLevel]: the next rank's, or the next treasure's.
 * [chance]: Fishing of catches, Shake of mobs reeled in, Hylian Luck of plants broken; Archaeology rolls every
 * treasure on its own (null).
 */
data class TreasurePage(
    val kind: TreasureKind,
    val name: String,
    val rank: Int,
    val maxRank: Int,
    val level: Int,
    val nextLevel: Int?,
    val chance: Double?,
    val rows: List<TreasureRow>,
    val unlockLevel: Int? = null,
)

/** mcMMO's personal switches; null where the switch is hidden (no permission, off on the server, older mcMMO). */
data class Switches(
    val abilities: Boolean? = null,
    val notifications: Boolean? = null,
    val sound: Boolean? = null,
    val xpBars: Boolean? = null,
    // Abilities ready only while sneaking (Abilities.Activation.Only_Activate_When_Sneaking)
    val sneakOnly: Boolean = false,
    // mcMMO reminds a player with messages off once an hour (Feedback.PlayerTips)
    val reminder: Boolean = false,
    // The two party teleport settings (/ptp toggle, /ptp acceptany): on the party's Settings, not on these. Kept
    // across logins with the others; null without /ptp's permission for it or with mcMMO's party system off
    val teleports: Boolean? = null,
    val teleportConfirm: Boolean? = null,
) {
    /** Whether the menu's Settings has a switch: the party teleport settings are the party screens'. */
    val any: Boolean get() = listOfNotNull(abilities, notifications, sound, xpBars).isNotEmpty()
}

/** What a button runs: one of mcMMO's own commands, as the player. Shared with the party menus. */
sealed interface Action {
    /** Without the slash; run namespaced, `mcmmo:<command>`. */
    val command: String

    data object Abilities : Action {
        override val command = "mcability"
    }

    data object Notifications : Action {
        override val command = "mcnotify"
    }

    data object LevelUpSound : Action {
        override val command = "mclevelupsound"
    }

    /** Off: `disable`; on: `reset`, which also clears per-skill show choices (mcMMO can't put one skill back). */
    data class XpBars(val on: Boolean) : Action {
        override val command = "mmoxpbar " + if (on) "reset" else "disable"
    }
}

/**
 * XP boosts as they stand for the viewer. [rates]: each non-child skill's /xprate rate (by skill name, in the
 * menu's order); any rate other than [normal], the rate the server started with, is a boost, and an XP event while
 * mcMMO has one [announced] (`/xprate <rate> false` changes a rate without one). [perks]: each skill's
 * XP perk, 1.0 for none. [since]: how long the event has run (mcMMO 2.3.000+). [luck]: the skills the Lucky perk
 * covers. [cooldown]: percent shorter; [endurance]: seconds longer.
 */
data class Boosts(
    val rates: Map<String, Double> = emptyMap(),
    val normal: Double = 1.0,
    val announced: Boolean = true,
    val since: Long? = null,
    val perks: Map<String, Double> = emptyMap(),
    val luck: List<String> = emptyList(),
    val cooldown: Int? = null,
    val endurance: Int? = null,
    // mcMMO's names: Perks.XP.Name, Perks.Lucky.Name, Perks.Cooldowns.Name, Perks.ActivationTime.Name
    val names: PerkNames = PerkNames(),
) {
    val event: Boolean get() = rates.values.any { it != normal }
    val xpPerk: Boolean get() = perks.values.any { it != 1.0 }

    /** What a skill gains: the event's rate where one runs, times the perk. */
    fun together(skill: String): Double = (rates[skill] ?: normal) * (perks[skill] ?: 1.0)

    /** For one skill's line: null when nothing applies to it. */
    fun of(skill: String): SkillBoost? {
        val rate = rates[skill]?.takeIf { it != normal }
        val perk = perks[skill]?.takeIf { it != 1.0 }
        if (rate == null && perk == null) return null
        return SkillBoost(rate, perk, (rate ?: normal) * (perk ?: 1.0), rate != null && rate < normal, announced)
    }
}

data class PerkNames(
    val xp: String = "Experience",
    val lucky: String = "Luck",
    val cooldowns: String = "Fast Recovery",
    val activation: String = "Endurance",
)

/**
 * [event]: the /xprate rate, where it differs from normal; [perk]: the XP perk; [total]: what the XP line says.
 * [announced]: the rate is an XP event mcMMO announced, not a quiet change.
 */
data class SkillBoost(val event: Double?, val perk: Double?, val total: Double, val belowNormal: Boolean = false, val announced: Boolean = true)
