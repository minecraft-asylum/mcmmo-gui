package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.Boards
import de.devsylum.mcmmogui.menu.Nav
import de.devsylum.mcmmogui.menu.PartyNav
import java.util.Locale
import kotlin.math.abs

/**
 * Which of mcMMO's player commands open a screen instead of answering in chat. Every form
 * the menu has no screen for, and every command the player may not run, stays with mcMMO, whose answer (an error
 * included) is the right one. Pure; [CommandRedirect] asks the server.
 */
object Redirect {

    /** Ids are PrimarySkillType names. */
    interface Skills {
        /** `mining` → MINING; null for a command that is no skill's. */
        fun ofCommand(command: String): String?

        fun match(name: String): String?

        fun isChild(id: String): Boolean

        fun hasGuide(id: String): Boolean
    }

    /**
     * [message] arrives after mcMMO's own listener has turned a localized skill command into the English one
     * (`/bergbau ?` → `/mining ?`). [command]: mcMMO's plugin.yml name the server runs for a label, aliases and
     * namespaces resolved; null for no command of mcMMO's. [mayRun] is not asked for `/inspect`, which Peek decides.
     * [others]: who `/mcrank <name>` means, null where mcMMO would refuse it. [partyOn]: whether the party screens are
     * on for this player. [from23]: mcMMO 2.3.000 or newer, where bare `/mmoxpbar` opens Settings; before, mcMMO keeps
     * it. Null leaves the line to the server.
     */
    fun forMessage(
        message: String,
        command: (String) -> String?,
        skills: Skills,
        mayRun: (String) -> Boolean,
        others: (String) -> String? = { it },
        partyOn: () -> Boolean = { false },
        from23: Boolean = false,
        menuOn: () -> Boolean,
    ): Hit? {
        if (!message.startsWith("/")) return null
        val parts = message.substring(1).split(' ').filter { it.isNotEmpty() }
        val label = parts.firstOrNull()?.lowercase(Locale.ENGLISH) ?: return null
        val name = command(label) ?: return null
        val nav = target(name, parts.drop(1), skills, from23) ?: return null
        if (nav is PartyNav && !partyOn()) return null
        if (nav !is Nav.Player && !mayRun(name)) return null
        val shown = if (nav is Nav.Ranks && nav.name != null) Nav.Ranks(others(nav.name) ?: return null) else nav
        return if (menuOn()) Hit(name, shown) else null
    }

    data class Hit(val command: String, val nav: Nav)

    /**
     * Whom a typed `/party invite <name>` invites, as typed; null for any other line. Split as the server splits it
     * for mcMMO, which wants exactly the two arguments. [command] as for [forMessage].
     */
    fun typedInvite(message: String, command: (String) -> String?): String? {
        if (!message.startsWith("/")) return null
        val parts = message.substring(1).split(' ')
        if (parts.size != 3 || parts[2].isEmpty() || !parts[1].equals("invite", ignoreCase = true)) return null
        return parts[2].takeIf { command(parts[0].lowercase(Locale.ENGLISH)) == PARTY }
    }

    fun target(command: String, args: List<String>, skills: Skills, from23: Boolean = false): Nav? = when (command) {
        // Every form that changes something stays with mcMMO
        MMOXPBAR -> if (from23 && args.isEmpty()) Nav.Preferences(Nav.Overview) else null
        // A number alone is a page of the overall list, not a skill
        MCTOP -> when {
            args.isEmpty() -> Nav.Top(null, Nav.Overview)
            args.size == 1 && page(args[0]) != null -> Nav.Top(null, Nav.Overview, page(args[0]))
            args.size == 1 || args.size == 2 && page(args[1]) != null ->
                skills.match(args[0])?.takeUnless(skills::isChild)?.let { Nav.Top(it, Nav.Overview, args.getOrNull(1)?.let(::page) ?: 1) }
            else -> null
        }
        MCRANK -> when (args.size) {
            0 -> Nav.Ranks(null)
            1 -> Nav.Ranks(args[0])
            else -> null
        }
        // Without a name mcMMO shows its usage
        INSPECT -> if (args.size == 1) Nav.Player(args[0], Nav.Overview) else null
        MCMMO, MCSTATS -> if (args.isEmpty()) Nav.Overview else null
        // Only what shows the party; every subcommand that does something stays mcMMO's
        PARTY -> if (args.isEmpty() || args.size == 1 && args[0].lowercase(Locale.ENGLISH) in PARTY_SHOWS) PartyNav.Home() else null
        else -> skills.ofCommand(command)?.let { skill ->
            when {
                args.isEmpty() -> Nav.Skill(skill)
                args[0] == GUIDE && (args.size == 1 || args.size == 2 && page(args[1]) != null) && skills.hasGuide(skill) -> Nav.Guide(skill)
                else -> null
            }
        }
    }

    /** As mcMMO reads a page: StringUtils.isInt, and /mctop takes the absolute value. */
    private fun page(arg: String): Int? = arg.toIntOrNull()?.let { abs(it).coerceIn(1, Boards.MAX_PAGE) }

    const val MCTOP = "mctop"
    const val MCRANK = "mcrank"
    const val INSPECT = "inspect"
    const val MCMMO = "mcmmo"
    const val MCSTATS = "mcstats"
    const val PARTY = "party"
    private val PARTY_SHOWS = setOf("info", "help", "?")
    const val MMOXPBAR = "mmoxpbar"
    private const val GUIDE = "?"
}
