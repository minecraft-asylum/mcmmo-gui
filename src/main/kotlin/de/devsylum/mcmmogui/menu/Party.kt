package de.devsylum.mcmmogui.menu

import java.util.UUID

/**
 * The party screens' targets. [back] is where « Back leads; on [Home], null means the screen ends with Done (opened by
 * /party) instead of « Back (opened from the overview).
 */
sealed interface PartyNav : Nav {
    /**
     * What /party opens: a valid teleport request, then an invitation or alliance offer not shown yet, then the party
     * screen or the way into one. [pending] false skips the first three (Later, « Your party).
     */
    data class Home(val back: Nav? = null, val pending: Boolean = true) : PartyNav

    data class Pending(val kind: PendingKind, val back: Nav? = null) : PartyNav

    data class OpenParties(val page: Int, val back: Nav) : PartyNav

    /** The text-field screens come back after an error with [typed] and the [error] on top. */
    data class NameParty(val error: String?, val typed: String, val back: Nav) : PartyNav

    data class JoinPassword(val party: String, val error: String?, val typed: String, val back: Nav) : PartyNav

    data class Invite(val page: Int, val filter: String?, val back: Nav) : PartyNav

    data class FindPlayer(val error: String?, val typed: String, val back: Nav) : PartyNav

    data class TeleportPick(val back: Nav, val page: Int = 1) : PartyNav

    data class Member(val uuid: UUID, val back: Nav) : PartyNav

    data class Members(val page: Int, val back: Nav) : PartyNav

    /** Who leads the party when the leader goes; [then] is the screen the choice was asked on. */
    data class LeaderPick(val then: Nav, val back: Nav, val page: Int = 1) : PartyNav

    data class Settings(val back: Nav) : PartyNav

    data class WhoCanJoin(val back: Nav) : PartyNav

    data class SetPassword(val error: String?, val typed: String, val back: Nav) : PartyNav

    /** [typed] null: the party's name. */
    data class Rename(val error: String?, val typed: String?, val back: Nav) : PartyNav

    data class Alliance(val back: Nav) : PartyNav

    data class AllyPick(val page: Int, val back: Nav) : PartyNav

    /** Asks before [action]; Cancel and Escape go [back]. */
    data class Confirm(val action: PartyAction, val back: Nav) : PartyNav

    /** A click that changes something: checked, run, then [then] with the outcome on top. */
    data class Act(val action: PartyAction, val then: Nav) : PartyNav

    /** A text-field screen's button; [form] is that screen, [typed] what came with the click. */
    data class Submit(val form: PartyNav, val typed: String = "") : PartyNav
}

enum class PendingKind { TELEPORT, INVITATION, ALLIANCE }

/** What each button runs: mcMMO's command, or its API where it has none. */
sealed interface PartyAction {
    data class Create(val name: String) : PartyAction
    /**
     * Through an online member of [party] the joiner can see, picked when it runs. [confirmed]: a viewer in a party
     * has confirmed leaving it; without, they are asked first, after the password.
     */
    data class Join(val party: String, val password: String? = null, val confirmed: Boolean = false) : PartyAction
    /** The invitation; [confirmed] as for [Join]. */
    data class Accept(val confirmed: Boolean = false) : PartyAction
    data object Decline : PartyAction
    /** Nothing: the invitation, offer or request counts as shown. */
    data object Later : PartyAction
    data class Invite(val name: String) : PartyAction
    data object ToggleChat : PartyAction
    data class Teleport(val name: String) : PartyAction
    data object AcceptTeleport : PartyAction
    data object DeclineTeleport : PartyAction
    data class XpShare(val on: Boolean) : PartyAction
    data object InviteOnly : PartyAction
    data object Anyone : PartyAction
    data class Password(val password: String) : PartyAction
    data class Rename(val name: String) : PartyAction
    data class MakeLeader(val uuid: UUID, val name: String) : PartyAction
    data class Remove(val uuid: UUID, val name: String) : PartyAction
    data object Leave : PartyAction
    data object Disband : PartyAction
    /** "Teleports to me" to [to]: mcMMO's /ptp toggle and /ptp acceptany, as many as it takes. */
    data class TeleportsToMe(val to: TeleportMode) : PartyAction
    /** To [party]'s leader, who must be online. */
    data class OfferAlliance(val party: String) : PartyAction
    data object AcceptAlliance : PartyAction
    data object DeclineAlliance : PartyAction
    data object EndAlliance : PartyAction
}

/** A button's state. Null where a button is hidden: no permission, or the server has the feature off. */
sealed interface Avail {
    data object Ready : Avail
    data class Greyed(val reason: String) : Avail
}

/**
 * "Teleports to me", one button for mcMMO's two settings: OFF, /ptp toggle off; ASK, on with requests to confirm; ON,
 * on without (/ptp acceptany). A click moves to the next, in this order and round.
 */
enum class TeleportMode(val enabled: Boolean, val confirm: Boolean?) {
    OFF(false, null),
    ASK(true, true),
    ON(true, false),
    ;

    companion object {
        fun of(enabled: Boolean, confirm: Boolean): TeleportMode = if (!enabled) OFF else if (confirm) ASK else ON
    }
}

/** mcMMO's lock flag and password: locked without password, unlocked, locked with password. */
enum class Access { INVITE_ONLY, ANYONE, PASSWORD }

/** A line of green (done) or red (refused) on top of the next screen; [more] follows it in grey. */
data class Notice(val text: String, val good: Boolean, val more: String? = null)

data class PartyMember(
    val uuid: UUID,
    val name: String,
    val leader: Boolean,
    val self: Boolean,
    /** Online and visible to the viewer: a vanished member is offline to them. */
    val online: Boolean,
    /** From the viewer, in the same world. */
    val distance: Int? = null,
    /** Online in another world than the viewer's. */
    val otherWorld: Boolean = false,
    /** Since when offline; null when online or unknown. */
    val offlineMillis: Long? = null,
    /** Within XP sharing's range; null while XP sharing is off, or for the viewer. */
    val shares: Boolean? = null,
    /** While online and visible: their skin, for the head. */
    val skin: Skin? = null,
)

data class PartyInfo(
    val name: String,
    val level: Int,
    val xp: Int,
    /** 0 at the level cap. */
    val xpToNext: Int,
    val access: Access,
    val members: List<PartyMember>,
    /** mcMMO's Party.MaxSize; below 1 for no limit. */
    val maxSize: Int,
    val ally: String? = null,
    val xpShare: Boolean = false,
) {
    val leader: PartyMember? get() = members.firstOrNull { it.leader }
    val online: Int get() = members.count { it.online }
    val full: Boolean get() = maxSize >= 1 && members.size >= maxSize
}

/** mcMMO's Commands.ptp settings and the timing, as the screens word them. */
data class TeleportTimes(val warmup: Int, val share: Double)

/** The party screen. [teleportTo]: the one other member online, whom the tile asks directly. */
data class PartyHome(
    val party: PartyInfo,
    val features: List<Ability>,
    val invite: Avail?,
    /** Gold while the viewer is alone in the party. */
    val inviteHighlight: Boolean,
    /** Null: hidden. */
    val chat: Boolean?,
    val teleport: Avail?,
    val teleportTo: String?,
    /** Invitations and offers already shown once, still open. */
    val pending: List<Pair<PendingKind, String>> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val autoKickDays: Int? = null,
)

data class NoParty(
    /** The ladder at level 0: chat, teleport, XP sharing, as the viewer may use them. */
    val features: List<Ability>,
    val create: Boolean,
    val defaultName: String,
    /** Null: hidden; the number of open parties otherwise. */
    val open: Int?,
    val pending: List<Pair<PendingKind, String>> = emptyList(),
    val notices: List<Notice> = emptyList(),
)

/** An entry of the open-parties or the alliance list. [online] counts the members the viewer can see. */
data class PartyEntry(
    val name: String,
    val leader: String,
    val level: Int,
    val members: Int,
    val online: Int,
    val maxSize: Int,
    val password: Boolean = false,
    val avail: Avail = Avail.Ready,
)

/** An invitation. [current]: the viewer's party, null in none. [leaving]: what happens to it. */
data class InvitationView(
    val party: PartyEntry,
    val invitedBy: String?,
    val current: String?,
    val leaving: Leaving?,
    val join: Avail?,
    /** "Choose a new leader »": the viewer leads, may hand leadership on, the successor is offline and someone else is online. */
    val chooseLeader: Boolean,
    val notices: List<Notice> = emptyList(),
)

/** What leaving a party does to it. */
sealed interface Leaving {
    data class Successor(val name: String, val online: Boolean) : Leaving
    data class Deleted(val party: String, val level: Int) : Leaving
    data object Nothing : Leaving
}

data class OfferView(val from: PartyEntry, val own: String, val accept: Avail?, val notices: List<Notice> = emptyList())

data class RequestView(val from: String, val expiresIn: Int, val accept: Avail?, val notices: List<Notice> = emptyList())

/** A player the viewer could invite. [invited]: by the menu, still open. */
data class Candidate(val name: String, val uuid: UUID, val distance: Int?, val invited: Boolean, val skin: Skin? = null)

data class InviteView(val candidates: List<Candidate>, val page: Int, val filter: String?, val notices: List<Notice> = emptyList())

data class TeleportTarget(val name: String, val uuid: UUID, val avail: Avail, val skin: Skin? = null)

data class MemberCard(
    val member: PartyMember,
    val power: Int?,
    val teleport: Avail?,
    /** Hidden without /inspect's permission; greyed for its other refusals. */
    val skills: Avail?,
    val makeLeader: Avail?,
    val remove: Avail?,
    val autoKickDays: Int? = null,
    val notices: List<Notice> = emptyList(),
)

data class SettingsView(
    val party: PartyInfo,
    val viewerLeads: Boolean,
    val whoCanJoin: Avail?,
    val rename: Avail?,
    val xpShare: Avail?,
    /** "XP earned near party members is raised by …": the bonus and range from mcMMO's config. */
    val xpShareBonus: Int,
    val xpShareUpTo: Boolean,
    val xpShareRange: Int,
    val alliance: Avail?,
    /** "Teleports to me" as it stands; null: hidden. */
    val teleports: TeleportMode?,
    val teleportsAvail: Avail?,
    /** Where a click takes it: the next in the round the viewer's permissions reach. */
    val teleportsNext: TeleportMode?,
    val leave: Boolean,
    val disband: Avail?,
    val notices: List<Notice> = emptyList(),
)

/** Who can join: each option hidden without its permission, or greyed for a member. */
data class AccessView(
    val party: PartyInfo,
    val inviteOnly: Avail?,
    val anyone: Avail?,
    val password: Avail?,
    val notices: List<Notice> = emptyList(),
)

data class AllianceView(
    val party: PartyInfo,
    val ally: PartyEntry?,
    val offer: Avail?,
    val end: Avail?,
    val notices: List<Notice> = emptyList(),
)
