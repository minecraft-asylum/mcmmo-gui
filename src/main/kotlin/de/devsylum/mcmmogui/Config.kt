package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.Palette
import de.devsylum.mcmmogui.update.UpdateChecker
import io.github.kraftlin.config.AbstractConfig
import io.github.kraftlin.config.wrapConfig
import net.kyori.adventure.text.format.TextColor
import java.nio.file.Path
import java.time.Duration
import java.util.logging.Logger

/**
 * config.yml. [saveDefaults] writes each setting the file lacks, with its comments, and keeps what the admin wrote,
 * comments included. The file is read once, at startup.
 */
class Config(file: Path, logger: Logger) : AbstractConfig(wrapConfig(file, logger)) {

    val locale: String by config(
        "locale", "auto",
        "mcMMO GUI. Changes take effect at the next restart.",
        "",
        "Language of the menus. auto: mcMMO's language. Or one of: en_US, cs_CZ, cy, da, de, es, fi, fr, hu_HU, it, ja_JP,",
        "ko, lt_LT, nl, pl, pt_BR, ru, sv, th_TH, zh_CN, zh_TW.",
        "To customize texts, add them with their keys to plugins/mcMMO-GUI/locale_override.properties. All keys:",
        "https://github.com/minecraft-asylum/mcmmo-gui/blob/main/src/main/resources/locales/locale_en_US.properties",
        "Skill names, descriptions and guides come from mcMMO, so mcMMO's own locale overrides apply to them.",
    )

    val redirectMcmmoCommands: Boolean by config(
        "redirect-mcmmo-commands", true,
        "Whether /mcstats, /mcmmo, /mctop, /mcrank, /inspect <player>, /<skill>, /<skill> ? and, with the party screens,",
        "/party, /party info and /party help open the menu.",
        "false: they work as in mcMMO.",
    )

    val party: Boolean by config(
        "party", true,
        "Party screens. false: no party menu, /party answers in chat as mcMMO has it",
        "(fix-party-size-counting below still applies to typed commands).",
    )

    val fixPartySizeCounting: Boolean by config(
        "fix-party-size-counting", true,
        "A party is full when its members reach mcMMO's Party.MaxSize, online or",
        "offline, on every path: the menu, /party join and /party accept. A player",
        "who tries to join a full or disbanded party stays in their old one.",
        "Applies with party: false too. false: typed commands count as mcMMO does",
        "(the menu still counts all members).",
    )

    val icons: Boolean by config(
        "icons", true,
        "Item icons before the skill names. Bedrock players and Minecraft below 1.21.9 never get them.",
    )

    private val colors = LinkedHashMap<String, String?>()

    init {
        val default = Palette.DEFAULT
        color(
            "text", default.text,
            "The menus' text colours, by what they mark: a name (gold, aqua, dark_gray, …) or \"#RRGGBB\" in quotes. With a",
            "resource pack that restyles the dialogs, match them to its background. Green (done) and red (why not, asks first)",
            "stay, as do mcMMO's own colours. Bedrock players keep the defaults: Geyser's forms look the same everywhere.",
            "",
            "text: names, values, headings, and mcMMO's text where it has no colour of its own.",
        )
        color(
            "highlight", default.highlight,
            "The one thing on a screen to look at: the next upgrade, the player you came from, an invitation's Accept.",
        )
        color("link", default.link, "Clickable text, your own leaderboard row, and the party actions beside its members.")
        color(
            "soft", default.soft,
            "Labels, details and descriptions; separators, levels at 0, abilities further off; greyed-out buttons and offline",
            "members.",
        )
        color(
            "spotlight", default.spotlight,
            "Above highlight, for the few things that should stand out from all else: an XP event (the overview's line, a",
            "skill page's \"XP ×2 right now\"), an invitation or alliance offer waiting for you.",
        )
        color("numbers", default.numbers, "The levels on the overview's skill tiles.")
    }

    val checkUpdates: Boolean by config("updates.check", true, "Check for new versions and inform operators.")

    val autoUpdate: Boolean by config("updates.auto-update", false, "Install new releases automatically at the next restart.")

    val autoUpdateDelay: Duration by config(
        "updates.auto-update-delay", Duration.ofDays(3),
        { "${it.toDays()}d" },
        { UpdateChecker.parseDuration(it) ?: throw IllegalArgumentException("a number of days, hours or minutes: 3d, 12h, 30m") },
        "How long a release must be out before it's installed automatically.",
    )

    /** `colors`, by [Palette.of]: what it can't read keeps the default, and [warn] says so. */
    fun palette(warn: (String) -> Unit): Palette = Palette.of(colors, warn)

    /**
     * Read as written before its default is registered: only then does a key without a value read as empty rather than
     * as the default. That is what an unquoted "#RRGGBB" leaves, since YAML reads it as a comment. A key the file lacks
     * is null and keeps the default quietly; saveDefaults adds it.
     */
    private fun color(key: String, default: TextColor, vararg comments: String) {
        val path = "colors.$key"
        colors[key] = if (path in configWrapper.getKeys(deep = true)) configWrapper.getString(path) else null
        config(path, Palette.name(default), *comments)
    }
}
