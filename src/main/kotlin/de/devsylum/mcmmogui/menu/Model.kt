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
)

/** [player] null: the viewer's own. */
data class Overview(
    val power: Int,
    val powerRank: Int?,
    val skills: List<SkillEntry>,
    val player: String? = null,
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
)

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
    data class Row(val rank: Int, val name: String, val uuid: UUID?, val value: Int, val self: Boolean, val marked: Boolean = false)
}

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
    ): Board {
        val first = firstOf(page)
        val rows = top.take(SIZE).mapIndexed { i, (name, value) -> row(first + i, name, value, viewer, marked, uuidOf) }
        val listed = rows.any { it.self }
        val self = if (page == 1 && !listed && ownRank != null && ownRank > rows.size && ownValue > 0) {
            row(ownRank, viewer, ownValue, viewer, marked, uuidOf)
        } else null
        return Board(skillId, title, rows, self, page, hasNext, marked, markNotice)
    }

    private fun row(rank: Int, name: String, value: Int, viewer: String, marked: String?, uuidOf: (String) -> UUID?) = Board.Row(
        rank, name, uuidOf(name), value,
        self = name.equals(viewer, ignoreCase = true),
        marked = marked != null && name.equals(marked, ignoreCase = true),
    )
}
