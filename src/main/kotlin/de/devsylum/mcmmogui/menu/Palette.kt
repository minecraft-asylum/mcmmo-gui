package de.devsylum.mcmmogui.menu

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.KeybindComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.configuration.Configuration
import java.util.Locale

/**
 * The menus' text colours by what they mark, config.yml's `colors`. Every screen takes its colours from here, through
 * [Screens.TEXT], [Screens.HIGHLIGHT], [Screens.LINK], [Screens.SOFT], [Screens.FAINT], [Screens.SPOTLIGHT] and
 * [Screens.NUMBERS]:
 *
 * - [text]: names, values, headings, what a screen has to say, and whatever mcMMO's own text leaves uncoloured.
 * - [highlight]: the one thing on a screen to look at: the next upgrade, the player a leaderboard was opened for, an
 *   invitation to accept.
 * - [link]: clickable text, the viewer's own leaderboard row, and the actions among the party screens' player tiles.
 * - [soft]: what is said beside something else: labels, details, descriptions, ranks; greyed-out buttons and
 *   offline players.
 * - [faint]: separators between links, levels still at 0, the unlock levels of abilities further off.
 * - [spotlight]: above highlight, for the very few things that should stand out from everything else, in a colour a
 *   palette can set apart from its highlight: an announced XP event (the overview's line, a skill page's and a skill
 *   tooltip's "XP ×2 right now") and an invitation or alliance offer waiting for the viewer on the party screen. Gold
 *   by default, like highlight's: a palette that changes highlight keeps its XP event gold unless it sets this too.
 * - [numbers]: the levels on the overview's skill tiles, nothing else. Soft by default, which they already were. A
 *   level at 0 and a greyed-out tile keep faint.
 *
 * What a colour states stays fixed: green for done (the tick, the XP bar, a setting changed), red for why something
 * can't be done and for the buttons that ask first. So do the colours that are mcMMO's (rarities, its colour codes) and
 * the items' (potion tints).
 *
 * Bedrock players always get [DEFAULT]: Geyser's forms look the same on every server, and [Screens.forBedrock]'s
 * dark shades for its light buttons are matched to the defaults.
 */
data class Palette(
    val text: TextColor = NamedTextColor.WHITE,
    val highlight: TextColor = NamedTextColor.GOLD,
    val link: TextColor = TextColor.color(0x8FD8F0),
    val soft: TextColor = NamedTextColor.GRAY,
    val faint: TextColor = NamedTextColor.DARK_GRAY,
    val spotlight: TextColor = NamedTextColor.GOLD,
    val numbers: TextColor = NamedTextColor.GRAY,
) {

    /**
     * [screen] with [text] wherever it leaves the colour to the client, tooltips included: the client's own is white,
     * which the default needs no pass for. Icons and heads are left alone, since a coloured parent would tint them.
     */
    fun apply(screen: Screen): Screen {
        if (text.value() == NamedTextColor.WHITE.value()) return screen
        return screen.copy(
            title = tinted(screen.title),
            body = screen.body.map { it.copy(text = tinted(it.text)) },
            inputs = screen.inputs.map { it.copy(label = tinted(it.label)) },
            buttons = screen.buttons.map(::tinted),
            exit = screen.exit?.let(::tinted),
        )
    }

    private fun tinted(button: Button): Button =
        button.copy(label = tinted(button.label), tooltip = button.tooltip?.let { tinted(it) }, reason = button.reason?.let { tinted(it) })

    /**
     * Only parts with words in them take [text], and only where nothing above them is coloured: the roots that hold an
     * icon beside its text (Component.textOfChildren) are empty, so the icon stays untinted.
     */
    internal fun tinted(c: Component, inherited: Boolean = false): Component {
        val own = c.color() != null
        val words = !own && !inherited && hasWords(c)
        var out = if (words) c.color(text) else c
        if (c.children().isNotEmpty()) out = out.children(c.children().map { tinted(it, inherited || own || words) })
        val hover = c.hoverEvent()
        if (hover != null && hover.action() == HoverEvent.Action.SHOW_TEXT) {
            out = out.hoverEvent(HoverEvent.showText(tinted(hover.value() as Component)))
        }
        return out
    }

    private fun hasWords(c: Component): Boolean = when (c) {
        is TextComponent -> c.content().isNotEmpty()
        is TranslatableComponent, is KeybindComponent -> true
        else -> false
    }

    companion object {
        val DEFAULT = Palette()

        /** config.yml's, read at startup. */
        @Volatile
        var configured: Palette = DEFAULT

        private val current = ThreadLocal<Palette>()

        /** The palette the screen being built is for ([using]); [configured] outside one. */
        val active: Palette get() = current.get() ?: configured

        /** [build] run for [palette]: what it builds reads [active]. Screens are built on the thread that shows them. */
        fun <T> using(palette: Palette, build: () -> T): T {
            val before = current.get()
            current.set(palette)
            try {
                return build()
            } finally {
                if (before == null) current.remove() else current.set(before)
            }
        }

        val KEYS = listOf("text", "highlight", "link", "soft", "faint", "spotlight", "numbers")

        /**
         * config.yml's `colors` ([of]). A key missing from a `colors` section the file has counts as empty: it was most
         * likely an unquoted "#RRGGBB", which YAML reads as a comment. Bukkit then writes the default back into the file.
         */
        fun read(config: Configuration, warn: (String) -> Unit): Palette {
            val written = config.contains(SECTION, true)
            val values = KEYS.associateWith { key ->
                if (written && !config.contains("$SECTION.$key", true)) "" else config.getString("$SECTION.$key")
            }
            return of(values, warn)
        }

        private const val SECTION = "colors"

        /**
         * The palette [values] name, by [KEYS]; a missing value keeps the default. An empty one, or one that names no
         * colour, keeps it too, and [warn] says so.
         */
        fun of(values: Map<String, String?>, warn: (String) -> Unit = {}): Palette {
            fun pick(key: String, default: TextColor): TextColor {
                val value = values[key]?.trim() ?: return default
                val problem = if (value.isEmpty()) "has no value (a \"#RRGGBB\" needs quotes, or YAML reads it as a comment)"
                else "\"$value\" is no colour (a name such as gold or dark_aqua, or \"#RRGGBB\" in quotes)"
                return parse(value) ?: default.also { warn("colors.$key: $problem; using ${name(it)}") }
            }
            return Palette(
                pick("text", DEFAULT.text), pick("highlight", DEFAULT.highlight), pick("link", DEFAULT.link),
                pick("soft", DEFAULT.soft), pick("faint", DEFAULT.faint), pick("spotlight", DEFAULT.spotlight),
                pick("numbers", DEFAULT.numbers),
            )
        }

        private val HEX = Regex("#?([0-9a-fA-F]{6})")

        /** A colour name (gold, dark_gray, dark_grey) or #RRGGBB; null for anything else. */
        fun parse(value: String): TextColor? {
            val v = value.trim()
            HEX.matchEntire(v)?.let { return TextColor.color(it.groupValues[1].toInt(16)) }
            val name = v.lowercase(Locale.ROOT).replace(' ', '_').replace("grey", "gray")
            return NamedTextColor.NAMES.value(name)
        }

        /** As config.yml would name it. */
        fun name(color: TextColor): String =
            (color as? NamedTextColor)?.let { NamedTextColor.NAMES.key(it) } ?: color.asHexString().uppercase(Locale.ROOT)
    }
}
