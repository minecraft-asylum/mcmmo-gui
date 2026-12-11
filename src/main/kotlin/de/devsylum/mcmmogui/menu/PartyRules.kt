package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.McmmoText
import de.devsylum.mcmmogui.text.Texts
import java.util.Locale

/**
 * The party menus' decisions that need no server: names, and which buttons are greyed and why. When several reasons
 * apply, the first in the availability table wins. Pure; PartySource gathers the facts.
 */
object PartyRules {

    const val NAME_MAX = 16
    const val PASSWORD_MAX = 32

    /** What PtpCommand reads as its own subcommand before it reads a player's name. */
    private val PTP_WORDS = setOf("toggle", "accept", "acceptany", "acceptall")

    /** Letters of any script (umlauts included), digits, _ and -. */
    private val NAME = Regex("[\\p{L}\\p{N}_-]+")

    private fun t(key: String, vararg args: Any): String = Texts.current.get("party.$key", *args)

    /**
     * Null when [name] may be used. [taken] compares ignoring case, as mcMMO does; [current] is the party's own name
     * when renaming.
     */
    fun nameError(name: String, taken: (String) -> Boolean, current: String? = null): String? = when {
        name.isEmpty() -> t("name.empty")
        name.length > NAME_MAX -> t("name.long", NAME_MAX)
        !NAME.matches(name) -> t("name.characters")
        current != null && current.equals(name, ignoreCase = true) -> t("name.same")
        taken(name) -> t("name.taken", name)
        else -> null
    }

    /**
     * The name "Create a party" uses: the player's, without Floodgate's [prefix], the characters the rule doesn't allow
     * left out, cut to [NAME_MAX]. Empty when nothing is left.
     */
    fun defaultName(player: String, prefix: String?): String {
        val bare = if (!prefix.isNullOrEmpty() && player.startsWith(prefix)) player.substring(prefix.length) else player
        return bare.filter { NAME.matches(it.toString()) }.take(NAME_MAX)
    }

    /** A password goes into a command line, and mcMMO reads "clear" and "reset" as removing it. */
    fun passwordError(password: String): String? = when {
        password.isEmpty() -> t("password.empty")
        password.length > PASSWORD_MAX -> t("name.long", PASSWORD_MAX)
        password.any { it.isWhitespace() } -> t("password.spaces")
        password.equals("clear", ignoreCase = true) || password.equals("reset", ignoreCase = true) -> t("password.reserved", password)
        else -> null
    }

    /** mcMMO's state; a stored password counts only while the party is locked. */
    fun access(locked: Boolean, password: String?): Access = when {
        !locked -> Access.ANYONE
        password == null -> Access.INVITE_ONLY
        else -> Access.PASSWORD
    }

    /** `ptp <name>` runs PtpCommand's subcommand for these names, so nobody can be teleported to by them. */
    fun ptpWord(name: String): Boolean = name.lowercase(Locale.ROOT) in PTP_WORDS

    /**
     * Who may invite: anyone while the party is open, the leader otherwise (PartyManager.canInvite). Full counts every
     * member, online or not.
     */
    fun invite(permitted: Boolean, leads: Boolean, access: Access, party: String, members: Int, maxSize: Int): Avail? = when {
        !permitted -> null
        access != Access.ANYONE && !leads -> Avail.Greyed(t(if (access == Access.PASSWORD) "invite.leader-only.password" else "invite.leader-only"))
        maxSize >= 1 && members >= maxSize -> Avail.Greyed(full(party, members, maxSize))
        else -> Avail.Ready
    }

    fun full(party: String, members: Int, maxSize: Int) = t("full", party, Format.number(members), Format.number(maxSize))

    /** What a teleport request depends on, as PtpCommand checks it. */
    data class TeleportFacts(
        val permitted: Boolean,
        val level: Int,
        val unlockLevel: Int,
        /** WorldGuard's mcMMO flag and mcMMO's world blacklist allow it where the viewer stands. */
        val allowedHere: Boolean,
        /** Seconds left of mcMMO's timers: after taking damage, after the last teleport. */
        val hurt: Int = 0,
        val cooldown: Int = 0,
    )

    data class TargetFacts(
        val name: String,
        val online: Boolean,
        val accepts: Boolean = true,
        val world: Boolean = true,
        /** The target's open request names the viewer. */
        val waiting: Boolean = false,
    )

    /** The tile (no target yet, or [target] when exactly one is online) and each member's own button. */
    fun teleport(f: TeleportFacts, target: TargetFacts?, nobodyOnline: Boolean = false): Avail? = when {
        !f.permitted -> null
        f.level < f.unlockLevel -> Avail.Greyed(unlocksAt(f.unlockLevel))
        !f.allowedHere -> Avail.Greyed(t("teleport.here"))
        nobodyOnline -> Avail.Greyed(t("leader-pick.nobody"))
        target != null && !target.online -> Avail.Greyed(t("offline", target.name))
        target != null && ptpWord(target.name) -> Avail.Greyed(t("teleport.reserved", target.name))
        target != null && !target.accepts -> Avail.Greyed(t("teleport.disabled", target.name))
        target != null && !target.world -> Avail.Greyed(t("teleport.world"))
        target != null && target.waiting -> Avail.Greyed(t("teleport.waiting", target.name))
        f.hurt > 0 -> Avail.Greyed(t("teleport.hurt", clock(f.hurt)))
        f.cooldown > 0 -> Avail.Greyed(t("teleport.cooldown", clock(f.cooldown)))
        else -> Avail.Ready
    }

    /**
     * Accepting a request: mcMMO checks the main flag, the blacklist and the damage timer of the one accepting, then,
     * with Commands.ptp.World_Based_Permissions, the requester's world permissions ([world] false: [from] lacks them).
     */
    fun acceptTeleport(permitted: Boolean, allowedHere: Boolean, hurt: Int, world: Boolean = true, from: String = ""): Avail? = when {
        !permitted -> null
        !allowedHere -> Avail.Greyed(t("teleport.here"))
        hurt > 0 -> Avail.Greyed(t("teleport.hurt", clock(hurt)))
        !world -> Avail.Greyed(t("request.world", from))
        else -> Avail.Ready
    }

    /** The /ptp subcommand that flips whether teleports to the player are on. */
    const val PTP_TOGGLE = "toggle"

    /** The /ptp subcommand that flips whether they need the player's confirmation; its permission is `acceptall`'s. */
    const val PTP_CONFIRM = "acceptany"

    /**
     * mcMMO's commands from [enabled] and [confirm] to [to], in order: `toggle` where on/off differs, `acceptany` where
     * the confirmation differs and matters (OFF keeps it as it is). mcMMO keeps the two apart.
     */
    fun teleportSteps(enabled: Boolean, confirm: Boolean, to: TeleportMode): List<String> = listOfNotNull(
        if (enabled != to.enabled) PTP_TOGGLE else null,
        if (to.confirm != null && to.confirm != confirm) PTP_CONFIRM else null,
    )

    /**
     * The next of OFF → ASK → ON → OFF from where it stands, skipping a state whose steps need a permission the player
     * lacks ([mayToggle]: /ptp toggle; [mayConfirm]: /ptp acceptany). Null where no other can be reached.
     */
    fun nextTeleportMode(enabled: Boolean, confirm: Boolean, mayToggle: Boolean, mayConfirm: Boolean): TeleportMode? {
        val order = TeleportMode.entries
        val now = TeleportMode.of(enabled, confirm).ordinal
        return (1 until order.size).map { order[(now + it) % order.size] }.firstOrNull { to ->
            teleportSteps(enabled, confirm, to).all { if (it == PTP_TOGGLE) mayToggle else mayConfirm }
        }
    }

    /**
     * "Teleports to me": shown with either subcommand's permission; PtpCommand checks the flag, the blacklist and the
     * level before them. Greyed without a permission where the one the player has reaches no other state.
     */
    fun teleportMode(mayToggle: Boolean, mayConfirm: Boolean, enabled: Boolean, confirm: Boolean, allowedHere: Boolean, level: Int, unlockLevel: Int): Avail? =
        when (val avail = teleportSwitch(mayToggle || mayConfirm, allowedHere, level, unlockLevel)) {
            Avail.Ready -> if (nextTeleportMode(enabled, confirm, mayToggle, mayConfirm) == null) Avail.Greyed(McmmoText.NO_PERMISSION.get()) else avail
            else -> avail
        }

    /** PtpCommand's checks before its subcommands: the flag, the blacklist, the level. */
    fun teleportSwitch(permitted: Boolean, allowedHere: Boolean, level: Int, unlockLevel: Int): Avail? = when {
        !permitted -> null
        !allowedHere -> Avail.Greyed(t("teleport.here"))
        level < unlockLevel -> Avail.Greyed(unlocksAt(unlockLevel))
        else -> Avail.Ready
    }

    /** Settings only the leader may change: "Only the leader…" comes before the level. */
    fun leaderSetting(permitted: Boolean, leads: Boolean, level: Int = 0, unlockLevel: Int = 0): Avail? = when {
        !permitted -> null
        !leads -> Avail.Greyed(t("leader-only"))
        level < unlockLevel -> Avail.Greyed(unlocksAt(unlockLevel))
        else -> Avail.Ready
    }

    /** Alliances do nothing while members of one party may hurt each other (Party.FriendlyFire): then hidden. */
    fun alliance(permitted: Boolean, friendlyFire: Boolean, leads: Boolean, level: Int, unlockLevel: Int): Avail? =
        if (friendlyFire) null else leaderSetting(permitted, leads, level, unlockLevel)

    /** [party] in the alliance picker; parties without an online leader aren't listed. */
    fun allyCandidate(party: String, level: Int, unlockLevel: Int, hasAlly: Boolean): Avail = when {
        level < unlockLevel -> Avail.Greyed(t("alliance.below", Format.number(unlockLevel)))
        hasAlly -> Avail.Greyed(t("alliance.ours-allied", party))
        else -> Avail.Ready
    }

    /**
     * Accepting an offer from [offerer], which was disbanded meanwhile unless it [exists]. mcMMO lets only the leader
     * use `party alliance`, and the offer stays with the player after leadership moves on.
     */
    fun acceptAlliance(
        permitted: Boolean, leads: Boolean, offerer: String, exists: Boolean, offererAllied: Boolean, ownAllied: Boolean, own: String, level: Int, unlockLevel: Int,
    ): Avail? = when {
        !permitted -> null
        !leads -> Avail.Greyed(t("leader-only"))
        !exists -> Avail.Greyed(t("gone", offerer))
        offererAllied -> Avail.Greyed(t("alliance.ours-allied", offerer))
        ownAllied -> Avail.Greyed(t("alliance.ours-allied", own))
        level < unlockLevel -> Avail.Greyed(unlocksAt(unlockLevel))
        else -> Avail.Ready
    }

    /** "Who can join": the permission node it needs and mcMMO's command line for it, as mcMMO stores [locked] and [password]. */
    fun accessCommand(wanted: Access, hasPassword: Boolean, password: String? = null): Pair<String, String> = when (wanted) {
        // Clearing a stored password locks too; `party lock` would leave it in place
        Access.INVITE_ONLY -> if (hasPassword) "password" to "party password clear" else "lock" to "party lock"
        Access.ANYONE -> "unlock" to "party unlock"
        Access.PASSWORD -> "password" to "party password ${requireNotNull(password)}"
    }

    /** mcMMO joins through a member's name: one the joiner can see online, the leader first. Null: nobody. */
    fun <P> joinThrough(visible: List<P>, isLeader: (P) -> Boolean): P? = visible.firstOrNull(isLeader) ?: visible.firstOrNull()

    /** An invitation or offer as /party finds it. */
    enum class Waiting { NONE, GONE, OWN, NEW, SHOWN }

    /**
     * What an invitation or offer is: [exists] by identity among mcMMO's parties, [own] the viewer's own party (an
     * invitation mcMMO never cleared because the player joined another way), [shown] opened once already.
     */
    fun waiting(present: Boolean, exists: Boolean, own: Boolean, shown: Boolean): Waiting = when {
        !present -> Waiting.NONE
        !exists -> Waiting.GONE
        own -> Waiting.OWN
        shown -> Waiting.SHOWN
        else -> Waiting.NEW
    }

    /**
     * What /party opens: a valid teleport request, then a new invitation, then a new offer, then the party screen or
     * the way into one (null). [pending] false (Later, « Your party) goes straight to that.
     */
    fun route(pending: Boolean, request: Boolean, invitation: Waiting, offer: Waiting): PendingKind? = when {
        !pending -> null
        request -> PendingKind.TELEPORT
        invitation == Waiting.NEW -> PendingKind.INVITATION
        offer == Waiting.NEW -> PendingKind.ALLIANCE
        else -> null
    }

    fun unlocksAt(level: Int) = t("unlocks-at", Format.number(level))

    /** 0:41, 4:12, 12:00 */
    fun clock(seconds: Int): String = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)

    private val CLOCK = Regex("""\d+:\d{2}""")

    /** Two greyed reasons for the same thing, a [clock] in them aside: "Wait 0:06" and, a second later, "Wait 0:05". */
    fun sameReason(a: String, b: String): Boolean = a == b || CLOCK.replace(a, "") == CLOCK.replace(b, "")

    /** "5 hours", "2 days": the largest unit that fits, at least a minute. */
    fun duration(millis: Long): String {
        val minutes = (millis / 60_000).coerceAtLeast(1)
        val hours = minutes / 60
        val days = hours / 24
        return when {
            days >= 1 -> if (days == 1L) t("time.day") else t("time.days", Format.number(days.toInt()))
            hours >= 1 -> if (hours == 1L) t("time.hour") else t("time.hours", Format.number(hours.toInt()))
            else -> if (minutes == 1L) t("time.minute") else t("time.minutes", Format.number(minutes.toInt()))
        }
    }

    /**
     * XP sharing's bonus, as ShareHandler computes it: min(base + n × increase, cap) for n players near, the sharer
     * included. Returns the percent with two players, or the cap's with "up to" (true) where more players raise it.
     */
    fun shareBonus(base: Double, increase: Double, cap: Double): Pair<Int, Boolean> {
        fun percent(bonus: Double) = Math.round((bonus - 1) * 100).toInt().coerceAtLeast(0)
        val two = minOf(base + 2 * increase, cap)
        return if (two < cap && increase > 0) percent(cap) to true else percent(two) to false
    }
}
