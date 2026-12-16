package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.api.ChatAPI
import com.gmail.nossr50.api.PartyAPI
import com.gmail.nossr50.datatypes.party.Party
import com.gmail.nossr50.datatypes.party.PartyFeature
import com.gmail.nossr50.datatypes.party.ShareMode
import com.gmail.nossr50.datatypes.player.McMMOPlayer
import com.gmail.nossr50.events.party.McMMOPartyAllianceChangeEvent
import com.gmail.nossr50.events.party.McMMOPartyChangeEvent
import com.gmail.nossr50.mcMMO
import com.gmail.nossr50.util.player.UserManager
import de.devsylum.mcmmogui.Redirect
import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.platform.Tasks
import de.devsylum.mcmmogui.text.Format
import de.devsylum.mcmmogui.text.McmmoText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.plugin.Plugin
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** What the party screens need of the menu they are part of: one click gate, one « Back chain. */
interface MenuHost {
    fun show(player: Player, nav: Nav, build: (Clicks) -> Screen)
    fun close(player: Player)
    fun open(player: Player, nav: Nav)
}

/**
 * The party screens: what to show, and what a click does. Every click checks again against mcMMO's live state, runs
 * mcMMO's own command (or its API where there is none) and redraws with one green or red line on top. On the
 * player's thread, as mcMMO runs its own commands; on Folia players in other regions click at the same time.
 *
 * mcMMO internals, as no API has them: a player's invitation, alliance offer and teleport record (McMMOPlayer, through
 * UserManager); handing leadership to an offline member and removing a hidden one (PartyManager, see there); the
 * Party objects PartyAPI.getParties() hands out, with their PartyFeature and ShareMode. Everything else of mcMMO's
 * goes through [PartySource].
 */
class PartyMenu(
    private val plugin: Plugin,
    private val tasks: Tasks,
    private val source: PartySource,
    private val platform: Platform,
    private val host: MenuHost,
    /** Whether a typed /party opens the menu; the chat lines' [Open party menu] runs it then, where it is mcMMO's. */
    private val redirecting: Boolean,
    /** config.yml's `icons`. */
    private val icons: Boolean = true,
    /** KeptSettings: before a teleport setting is switched, and after, with what changed. */
    private val switching: (Player, McMMOPlayer) -> Unit = { _, _ -> },
    private val switched: (Player, Set<Setting>) -> Unit = { _, _ -> },
) : Listener {

    /** Per player, in memory, cleared on quit. Touched on the player's thread only, [shownInvite] aside. */
    private class State {
        val notices = mutableListOf<Notice>()
        /** Also cleared from the thread of whoever invites the player. */
        @Volatile
        var shownInvite: Party? = null
        var shownOffer: Party? = null
        var levelOf: Party? = null
        var level = 0
        /** A greyed button's reason, shown on the redraw only while that button is still greyed for it. */
        var again: String? = null
    }

    private val states = ConcurrentHashMap<UUID, State>()

    /** Invitations the menu sent: invitee → inviter and party, for naming the inviter. */
    private val sent = ConcurrentHashMap<UUID, Pair<String, Party>>()

    private fun state(player: Player) = states.getOrPut(player.uniqueId) { State() }

    private fun t(key: String, vararg args: Any) = PartyScreens.t(key, *args)

    fun available(player: Player): Boolean = source.permitted(player)

    /** The overview's link, or null where the party screens are hidden for [player]. */
    fun link(player: Player): PartyLink? =
        if (!available(player)) null else PartyLink(PartyScreens.link(), PartyNav.Home(Nav.Overview))

    fun notice(player: Player, notice: Notice) {
        state(player).notices += notice
    }

    private fun refuse(player: Player, reason: String) = notice(player, Notice(reason, good = false))

    /**
     * A greyed button was clicked. Dialogs don't update while open, so the click may come from a screen that no longer
     * applies: its reason goes on top of the redraw only if the redrawn screen still greys a button for it, a countdown
     * in it aside.
     */
    fun again(player: Player, reason: String) {
        state(player).again = reason
    }

    /** Shown once. */
    private fun notices(player: Player): List<Notice> = state(player).notices.let { list -> list.toList().also { list.clear() } }

    fun forget(id: UUID) {
        states.remove(id)
        sent.remove(id)
    }

    /** Whatever the screen didn't place itself goes on top: a greyed button's reason on a list, say. */
    private fun show(player: Player, nav: Nav, build: (Clicks) -> Screen) {
        val again = state(player).again.also { state(player).again = null }
        host.show(player, nav) { clicks ->
            val screen = build(clicks)
            // As the redrawn button says it: a countdown in the reason has moved on since
            val still = again?.let { clicked ->
                screen.buttons.firstNotNullOfOrNull { button -> (button.nav as? Nav.Again)?.reason?.takeIf { PartyRules.sameReason(it, clicked) } }
            }
            screen.withNotices(listOfNotNull(still?.let { Notice(it, good = false) }) + notices(player))
        }
    }

    fun open(player: Player, mmo: McMMOPlayer, nav: PartyNav, words: Words, bedrock: Boolean) {
        if (!available(player)) return host.close(player)
        when (nav) {
            is PartyNav.Home -> home(player, mmo, nav, words, bedrock)
            is PartyNav.Pending -> pending(player, mmo, nav, words, bedrock)
            is PartyNav.Act -> act(player, mmo, nav)
            is PartyNav.Submit -> submit(player, mmo, nav)
            is PartyNav.OpenParties -> {
                val entries = source.openParties(player, mmo.party)
                val current = mmo.party?.name
                show(player, nav) { PartyScreens.openParties(entries, nav, bedrock, it, current) }
            }
            is PartyNav.NameParty -> show(player, nav) { PartyScreens.nameParty(nav, it) }
            is PartyNav.JoinPassword -> show(player, nav) { PartyScreens.joinPassword(nav, it) }
            is PartyNav.Confirm -> confirm(player, mmo, nav, bedrock)
            else -> inParty(player, mmo, nav, bedrock)
        }
    }

    /**
     * Joining another party is asked only while in one. Out of it meanwhile (left by command, removed, disbanded),
     * nothing is lost any more and the join runs as clicked; one that can't happen is said before anything is asked.
     */
    private fun confirm(player: Player, mmo: McMMOPlayer, nav: PartyNav.Confirm, bedrock: Boolean) {
        val action = nav.action
        if (action is PartyAction.Join || action is PartyAction.Accept) {
            if (mmo.party == null) return act(player, mmo, PartyNav.Act(action, nav.back))
            if (action is PartyAction.Join) {
                val check = joinCheck(player, mmo, action, nav.back)
                if (check is JoinCheck.Stop) return finish(player, check.outcome, nav.back)
            }
        }
        inParty(player, mmo, nav, bedrock)
    }

    /** The screens of one's own party; out of one (kicked meanwhile), the way into one. */
    private fun inParty(player: Player, mmo: McMMOPlayer, nav: PartyNav, bedrock: Boolean) {
        val party = mmo.party ?: run {
            refuse(player, t("not-in-party"))
            return host.open(player, PartyScreens.homeOf(nav))
        }
        when (nav) {
            is PartyNav.Invite -> {
                val candidates = source.candidates(player, party, { invited(it, party) }, nav.filter)
                val view = InviteView(candidates, nav.page, nav.filter, notices(player))
                show(player, nav) { PartyScreens.invite(view, nav, bedrock, it) }
            }
            is PartyNav.FindPlayer -> show(player, nav) { PartyScreens.findPlayer(nav, it) }
            is PartyNav.TeleportPick -> {
                val targets = source.teleportTargets(player, mmo, party)
                val shown = notices(player)
                show(player, nav) { PartyScreens.teleportPick(targets, shown, nav, bedrock, it) }
            }
            is PartyNav.Member -> {
                val card = source.card(player, mmo, party, nav.uuid, notices(player)) ?: run {
                    refuse(player, t("member.gone"))
                    return host.open(player, nav.back)
                }
                show(player, nav) { PartyScreens.memberCard(card, nav, bedrock, it) }
            }
            is PartyNav.Members -> {
                val info = source.info(player, party)
                show(player, nav) { PartyScreens.members(info, nav, source.autoKickDays(), bedrock, it) }
            }
            is PartyNav.LeaderPick -> {
                val info = source.info(player, party)
                show(player, nav) { PartyScreens.leaderPick(info, nav, bedrock, it) }
            }
            is PartyNav.Settings -> {
                val view = source.settings(player, mmo, party, notices(player))
                show(player, nav) { PartyScreens.settings(view, nav, bedrock, it) }
            }
            is PartyNav.WhoCanJoin -> {
                val view = source.access(player, party, notices(player))
                show(player, nav) { PartyScreens.whoCanJoin(view, nav, bedrock, it) }
            }
            is PartyNav.SetPassword -> show(player, nav) { PartyScreens.setPassword(nav, it) }
            is PartyNav.Rename -> show(player, nav) { PartyScreens.rename(nav, party.name, it) }
            is PartyNav.Alliance -> {
                val view = source.alliance(player, party, notices(player))
                show(player, nav) { PartyScreens.alliance(view, nav, it) }
            }
            is PartyNav.AllyPick -> {
                val entries = source.allyCandidates(player, party)
                show(player, nav) { PartyScreens.allyPick(entries, nav, bedrock, it) }
            }
            is PartyNav.Confirm -> {
                val info = source.info(player, party)
                val leaving = source.leaving(player, party)
                val chooseLeader = source.chooseLeader(player, party, leaving)
                // Joining another party: the one it would be
                val joining = when (val action = nav.action) {
                    is PartyAction.Join -> action.party
                    is PartyAction.Accept -> mmo.partyInvite?.takeIf { it !== party && source.exists(it) }?.name ?: run {
                        refuse(player, t("gone.invitation"))
                        return host.open(player, PartyScreens.homeOf(nav))
                    }
                    else -> null
                }
                show(player, nav) { PartyScreens.confirm(nav, info, leaving, chooseLeader, it, joining) }
            }
            else -> host.open(player, PartyScreens.homeOf(nav))
        }
    }

    private fun invited(uuid: UUID, party: Party): Boolean {
        val (_, to) = sent[uuid] ?: return false
        return to === party && UserManager.getPlayer(uuid.let(Bukkit::getPlayer) ?: return false)?.partyInvite === party
    }

    // ---- /party: what is waiting

    private fun home(player: Player, mmo: McMMOPlayer, nav: PartyNav.Home, words: Words, bedrock: Boolean) {
        val st = state(player)
        // A request from someone gone: cleared, and said why
        val record = mmo.partyTeleportRecord
        val valid = source.validRequest(player, mmo)
        if (record != null && record.hasRequest() && valid == null) {
            val from = record.requestor?.name
            val expired = source.requestExpired(mmo)
            record.removeRequest()
            if (!expired && from != null) refuse(player, t("request.gone", from))
        }
        // An alliance offer means nothing out of a party: dropped without a word
        if (mmo.partyAllianceInvite != null && mmo.party == null) {
            mmo.removePartyAllianceInvite()
            st.shownOffer = null
        }
        val invite = mmo.partyInvite
        val offer = mmo.partyAllianceInvite
        val invitation = waiting(invite, mmo, st.shownInvite)
        val offered = waiting(offer, mmo, st.shownOffer)
        val route = PartyRules.route(nav.pending, valid != null, invitation, offered)
        if (route == PendingKind.TELEPORT) return pending(player, mmo, PartyNav.Pending(PendingKind.TELEPORT, nav.back), words, bedrock)

        // Gone: cleared, and said why. The own party's (the player joined it another way, which mcMMO doesn't clear):
        // cleared silently, since accepting it would take them out and back in, or delete a party of one
        if (invite != null && (invitation == PartyRules.Waiting.GONE || invitation == PartyRules.Waiting.OWN)) {
            clearInvitation(player, mmo)
            if (invitation == PartyRules.Waiting.GONE) refuse(player, t("gone", invite.name))
        }
        if (offer != null && (offered == PartyRules.Waiting.GONE || offered == PartyRules.Waiting.OWN)) {
            clearOffer(player, mmo)
            if (offered == PartyRules.Waiting.GONE) refuse(player, t("gone", offer.name))
        }
        if (route != null) return pending(player, mmo, PartyNav.Pending(route, nav.back), words, bedrock)

        val links = buildList {
            mmo.partyInvite?.let { add(PendingKind.INVITATION to it.name) }
            mmo.partyAllianceInvite?.let { add(PendingKind.ALLIANCE to it.name) }
        }
        val here = nav.copy(pending = false)
        val party = mmo.party
        if (party == null) {
            val view = source.noParty(player, defaultName(player), links, notices(player))
            return show(player, here) { PartyScreens.noParty(view, here, words, bedrock, it) }
        }
        levelUp(player, party)
        val view = source.home(player, mmo, party, links, notices(player))
        show(player, here) { PartyScreens.home(view, here, words, bedrock, it, icons) }
    }

    private fun waiting(party: Party?, mmo: McMMOPlayer, shown: Party?): PartyRules.Waiting =
        PartyRules.waiting(party != null, party != null && source.exists(party), party != null && party === mmo.party, party != null && party === shown)

    /** mcMMO keeps no other trace of an invitation: a new one from the same party opens first again. */
    private fun clearInvitation(player: Player, mmo: McMMOPlayer) {
        mmo.removePartyInvite()
        sent.remove(player.uniqueId)
        state(player).shownInvite = null
    }

    private fun clearOffer(player: Player, mmo: McMMOPlayer) {
        mmo.removePartyAllianceInvite()
        state(player).shownOffer = null
    }

    /** mcMMO tells only the leader by default; everyone gets the line on their next party screen. */
    private fun levelUp(player: Player, party: Party) {
        val st = state(player)
        if (st.levelOf === party && party.level > st.level) {
            val unlocked = source.shownFeatures(player).filter { (_, at) -> at > st.level && at <= party.level }.map { McmmoText.inSentence(source.featureName(it.first)) }
            val line = if (unlocked.isEmpty()) t("leveled.plain", party.name, Format.number(party.level))
            else t("leveled", party.name, Format.number(party.level), PartyScreens.joinAnd(unlocked))
            notice(player, Notice(line, good = true))
        }
        st.levelOf = party
        st.level = party.level
    }

    private fun defaultName(player: Player): String = PartyRules.defaultName(player.name, source.floodgatePrefix())

    private fun pending(player: Player, mmo: McMMOPlayer, nav: PartyNav.Pending, words: Words, bedrock: Boolean) {
        val st = state(player)
        val fallback = PartyNav.Home(nav.back, pending = false)
        when (nav.kind) {
            PendingKind.TELEPORT -> {
                val from = source.validRequest(player, mmo) ?: return home(player, mmo, fallback, words, bedrock)
                val view = source.request(player, mmo, from, notices(player))
                show(player, nav) { PartyScreens.request(view, nav, bedrock, it) }
            }
            PendingKind.INVITATION -> {
                val invite = mmo.partyInvite?.takeIf { source.exists(it) && it !== mmo.party } ?: return home(player, mmo, fallback, words, bedrock)
                st.shownInvite = invite
                val by = sent[player.uniqueId]?.takeIf { it.second === invite }?.first
                val view = source.invitation(player, mmo, invite, by, notices(player))
                show(player, nav) { PartyScreens.invitation(view, nav, bedrock, it) }
            }
            PendingKind.ALLIANCE -> {
                val offer = mmo.partyAllianceInvite?.takeIf { mmo.party != null && it !== mmo.party && source.exists(it) }
                    ?: return home(player, mmo, fallback, words, bedrock)
                st.shownOffer = offer
                val view = source.offer(player, mmo, offer, notices(player))
                show(player, nav) { PartyScreens.offer(view, nav, bedrock, it) }
            }
        }
    }

    // ---- text fields

    private fun submit(player: Player, mmo: McMMOPlayer, nav: PartyNav.Submit) {
        val typed = nav.typed.trim()
        fun again(form: PartyNav) = host.open(player, form)
        // A refusal from the action itself reopens the field with what was just typed, not what it was opened with
        when (val form = withTyped(nav.form, typed)) {
            is PartyNav.NameParty -> {
                val error = PartyRules.nameError(typed, source::taken)
                if (error != null) return again(form.copy(error = error, typed = typed))
                act(player, mmo, PartyNav.Act(PartyAction.Create(typed), PartyNav.Invite(1, null, PartyScreens.homeOf(form))), form)
            }
            is PartyNav.JoinPassword -> {
                val party = source.byName(form.party)
                if (party != null && party.isLocked && party.password != null && party.password != typed) {
                    return again(form.copy(error = t("join-password.wrong"), typed = typed))
                }
                // Its confirmation's Cancel comes back here, as the list's comes back to the list
                act(player, mmo, PartyNav.Act(PartyAction.Join(form.party, typed), form), form)
            }
            is PartyNav.FindPlayer -> {
                val list = form.back as? PartyNav.Invite ?: PartyNav.Invite(1, null, PartyScreens.homeOf(form))
                if (typed.isEmpty()) return host.open(player, list.copy(page = 1, filter = null))
                // Bedrock's form has no length limit; no name is longer
                if (typed.length > PartyRules.NAME_MAX) return again(form.copy(error = t("name.long", PartyRules.NAME_MAX)))
                // A full name filters like a partial one: the player picks from the list either way
                host.open(player, list.copy(page = 1, filter = typed))
            }
            is PartyNav.SetPassword -> {
                val error = PartyRules.passwordError(typed)
                if (error != null) return again(form.copy(error = error, typed = typed))
                act(player, mmo, PartyNav.Act(PartyAction.Password(typed), form.back), form)
            }
            is PartyNav.Rename -> {
                val party = mmo.party ?: return again(nav.form)
                val error = PartyRules.nameError(typed, source::taken, party.name)
                if (error != null) return again(form.copy(error = error, typed = typed))
                act(player, mmo, PartyNav.Act(PartyAction.Rename(typed), form.back), form)
            }
            else -> again(form)
        }
    }

    private fun withTyped(form: PartyNav, typed: String): PartyNav = when (form) {
        is PartyNav.NameParty -> form.copy(typed = typed)
        is PartyNav.JoinPassword -> form.copy(typed = typed)
        is PartyNav.FindPlayer -> form.copy(typed = typed)
        is PartyNav.SetPassword -> form.copy(typed = typed)
        is PartyNav.Rename -> form.copy(typed = typed)
        else -> form
    }

    // ---- clicks that change something

    private sealed interface Outcome {
        data class Done(val notice: Notice?, val then: Nav? = null) : Outcome
        data class Refused(val reason: String, val then: Nav? = null) : Outcome
        /** Something else answers in chat: mcMMO's message, a teleport's warmup. */
        data object Close : Outcome
    }

    private fun done(text: String, then: Nav? = null, more: String? = null) = Outcome.Done(Notice(text, true, more), then)

    /** [form]: the text-field screen it came from, which a refusal reopens with what was typed. */
    private fun act(player: Player, mmo: McMMOPlayer, nav: PartyNav.Act, form: PartyNav? = null) {
        val outcome = try {
            perform(player, mmo, nav.action, nav.then)
        } catch (e: Exception) {
            plugin.logger.warning("The party menu could not run ${nav.action} for ${player.name}: $e")
            Outcome.Close
        } catch (e: LinkageError) {
            plugin.logger.warning("The party menu could not run ${nav.action} for ${player.name}: $e")
            Outcome.Close
        }
        finish(player, outcome, nav.then, form)
    }

    /** [then]: where the outcome goes unless it names a screen. */
    private fun finish(player: Player, outcome: Outcome, then: Nav, form: PartyNav? = null) {
        when (outcome) {
            Outcome.Close -> host.close(player)
            is Outcome.Done -> {
                outcome.notice?.let { notice(player, it) }
                host.open(player, outcome.then ?: then)
            }
            is Outcome.Refused -> {
                if (form != null && outcome.then == null) return host.open(player, withError(form, outcome.reason))
                refuse(player, outcome.reason)
                host.open(player, outcome.then ?: then)
            }
        }
    }

    private fun withError(form: PartyNav, error: String): Nav = when (form) {
        is PartyNav.NameParty -> form.copy(error = error)
        is PartyNav.JoinPassword -> form.copy(error = error)
        is PartyNav.FindPlayer -> form.copy(error = error)
        is PartyNav.SetPassword -> form.copy(error = error)
        is PartyNav.Rename -> form.copy(error = error)
        else -> form
    }

    private fun perform(player: Player, mmo: McMMOPlayer, action: PartyAction, then: Nav): Outcome {
        val party = mmo.party
        fun needParty(): Party = party ?: throw Refusal(t("not-in-party"), PartyScreens.homeOf(then))
        fun check(avail: Avail?) {
            when (avail) {
                null -> throw Refusal(McmmoText.NO_PERMISSION.get())
                is Avail.Greyed -> throw Refusal(avail.reason)
                Avail.Ready -> Unit
            }
        }
        return try {
            when (action) {
                PartyAction.Later -> Outcome.Done(null)
                is PartyAction.Create -> {
                    // The default name empty or taken: the name screen, with the reason on it
                    val error = PartyRules.nameError(action.name, source::taken)
                    if (error != null) return Outcome.Done(null, PartyNav.NameParty(error, "", PartyScreens.homeOf(then)))
                    command(player, "party create ${action.name}") { mmo.party?.name == action.name }
                        ?: done(t("created", action.name))
                }
                is PartyAction.Join -> join(player, mmo, action, then)
                is PartyAction.Accept -> {
                    val invite = mmo.partyInvite ?: return Outcome.Refused(t("gone.invitation"))
                    if (!source.exists(invite)) {
                        clearInvitation(player, mmo)
                        return Outcome.Refused(t("gone", invite.name))
                    }
                    // Already in it: mcMMO would take them out and back in, and delete a party of one
                    if (invite === party) {
                        clearInvitation(player, mmo)
                        return Outcome.Done(null, PartyScreens.homeOf(then))
                    }
                    // mcMMO's accept ignores the bypass permission
                    full(invite)?.let { return Outcome.Refused(it) }
                    // Accepting takes the player out of their party: asked first, where a click came without (a screen
                    // drawn before they joined one)
                    if (party != null && !action.confirmed) return Outcome.Done(null, PartyNav.Confirm(PartyAction.Accept(confirmed = true), then))
                    val outcome = command(player, "party accept") { mmo.party === invite } ?: done(t("joined", invite.name), PartyScreens.homeOf(then))
                    if (mmo.partyInvite == null) state(player).shownInvite = null
                    outcome
                }
                PartyAction.Decline -> {
                    clearInvitation(player, mmo)
                    done(t("invitation.declined"), PartyScreens.homeOf(then).copy(pending = true))
                }
                is PartyAction.Invite -> {
                    val own = needParty()
                    val target = Bukkit.getPlayerExact(action.name)?.takeIf { source.visible(player, it) }
                    val targetMmo = target?.let(UserManager::getPlayer) ?: return Outcome.Refused(t("offline", action.name))
                    if (own.hasMember(target.uniqueId)) return Outcome.Refused(t("invite.member", target.name))
                    check(PartyRules.invite(source.may(player, "invite"), source.leads(own, player), source.access(own), own.name, own.members.size, source.maxSize()))
                    command(player, "party invite ${target.name}") { targetMmo.partyInvite === own } ?: run {
                        sent[target.uniqueId] = player.name to own
                        // A new invitation opens first again, even from a party that invited before
                        states[target.uniqueId]?.shownInvite = null
                        chatLine(target, invitation = own)
                        done(t("invited", target.name))
                    }
                }
                PartyAction.ToggleChat -> {
                    needParty()
                    if (!source.chatShown(player)) return Outcome.Refused(McmmoText.NO_PERMISSION.get())
                    if (cancels.watch { ChatAPI.togglePartyChat(player) }) return Outcome.Refused(t("blocked"))
                    done(t(if (source.chatting(player)) "chat.on" else "chat.off"))
                }
                is PartyAction.Teleport -> {
                    val own = needParty()
                    val uuid = Snapshot.members(own).firstOrNull { it.second.equals(action.name, ignoreCase = true) }?.first
                        ?: return Outcome.Refused(t("member.gone"))
                    check(PartyRules.teleport(source.teleportFacts(player, mmo, own), source.targetFacts(player, uuid, action.name)))
                    val target = source.onlineMember(player, uuid)!!
                    val asks = source.asksFirst(target)
                    when (val ran = run(player, "ptp ${target.name}")) {
                        is Outcome.Refused -> ran
                        else -> if (asks && source.waitingFor(player, target)) {
                            chatLine(target, teleport = true)
                            done(t("teleport.waiting", target.name))
                        } else Outcome.Close
                    }
                }
                PartyAction.AcceptTeleport -> {
                    val from = source.validRequest(player, mmo) ?: return Outcome.Refused(t("request.none"), PartyScreens.homeOf(then))
                    check(source.acceptTeleport(player, mmo, from))
                    // Accepted, the menu closes: mcMMO's warmup message for whoever comes is the next thing to read
                    run(player, "ptp accept") ?: Outcome.Close.also { plugin.logger.fine("${from.name} teleports to ${player.name}") }
                }
                PartyAction.DeclineTeleport -> {
                    mmo.partyTeleportRecord?.removeRequest()
                    done(t("request.declined"), PartyScreens.homeOf(then))
                }
                is PartyAction.XpShare -> {
                    val own = needParty()
                    check(PartyRules.leaderSetting(source.may(player, "xpshare"), source.leads(own, player), own.level, source.unlock(PartyFeature.XP_SHARE)))
                    val mode = if (action.on) ShareMode.EQUAL else ShareMode.NONE
                    command(player, "party xpshare ${if (action.on) "equal" else "none"}") { own.xpShareMode == mode }
                        ?: done(t(if (action.on) "xp-share.on" else "xp-share.off"))
                }
                PartyAction.InviteOnly, PartyAction.Anyone, is PartyAction.Password -> access(player, needParty(), action)
                is PartyAction.Rename -> {
                    val own = needParty()
                    check(PartyRules.leaderSetting(source.may(player, "rename"), source.leads(own, player)))
                    PartyRules.nameError(action.name, source::taken, own.name)?.let { return Outcome.Refused(it) }
                    command(player, "party rename ${action.name}") { own.name == action.name } ?: done(t("renamed", action.name))
                }
                is PartyAction.MakeLeader -> {
                    val own = needParty()
                    if (!source.leads(own, player)) return Outcome.Refused(t("leader-only"))
                    if (!source.may(player, "owner")) return Outcome.Refused(McmmoText.NO_PERMISSION.get())
                    if (!own.hasMember(action.uuid)) return Outcome.Refused(t("member.gone"))
                    val online = source.onlineMember(player, action.uuid)
                    // mcMMO resolves a typed name loosely; an offline member is promoted by UUID, which PartyAPI's
                    // setPartyLeader (by name, deprecated) can't do
                    if (online != null) command(player, "party owner ${online.name}") { own.leader.uniqueId == action.uuid } ?: done(t("leader.made", online.name))
                    else {
                        cancels.watch { mcMMO.p.partyManager.setPartyLeader(action.uuid, own) }
                        if (own.leader.uniqueId == action.uuid) done(t("leader.made", action.name)) else Outcome.Close
                    }
                }
                is PartyAction.Remove -> {
                    val own = needParty()
                    if (!source.leads(own, player)) return Outcome.Refused(t("leader-only"))
                    if (!source.may(player, "kick")) return Outcome.Refused(McmmoText.NO_PERMISSION.get())
                    if (!own.hasMember(action.uuid)) return done(t("removed", action.name))
                    val online = source.onlineMember(player, action.uuid)
                    // Told by mcMMO only where the confirmation said so: online and visible. A vanished member is offline
                    // to the leader, so removed as mcMMO's kick does it, without its message. PartyManager's: PartyAPI's
                    // removeFromParty fires no kick event and takes online players only
                    if (online != null) command(player, "party kick ${online.name}") { !own.hasMember(action.uuid) } ?: done(t("removed", online.name))
                    else {
                        val hidden = Bukkit.getPlayer(action.uuid)
                        val manager = mcMMO.p.partyManager
                        val blocked = cancels.watch {
                            if (hidden == null) manager.removeFromParty(Bukkit.getOfflinePlayer(action.uuid), own)
                            else if (manager.handlePartyChangeEvent(hidden, own.name, null, McMMOPartyChangeEvent.EventReason.KICKED_FROM_PARTY)) {
                                UserManager.getPlayer(hidden)?.let(manager::processPartyLeaving)
                                manager.removeFromParty(hidden, own)
                            }
                        }
                        when {
                            !own.hasMember(action.uuid) -> done(t("removed", action.name))
                            blocked -> Outcome.Refused(t("blocked"))
                            else -> Outcome.Close
                        }
                    }
                }
                PartyAction.Leave -> {
                    // A party of one is deleted with it, as the confirmation said
                    val own = needParty()
                    command(player, "party quit") { mmo.party == null } ?: done(t("left", own.name), PartyScreens.homeOf(then))
                }
                PartyAction.Disband -> {
                    val own = needParty()
                    if (!source.leads(own, player)) return Outcome.Refused(t("leader-only"))
                    command(player, "party disband") { !source.exists(own) } ?: done(t("disbanded", own.name), PartyScreens.homeOf(then))
                }
                is PartyAction.TeleportsToMe -> teleportsToMe(player, mmo, needParty(), action.to)
                is PartyAction.OfferAlliance -> offerAlliance(player, mmo, needParty(), action)
                PartyAction.AcceptAlliance -> {
                    val own = needParty()
                    val offer = mmo.partyAllianceInvite ?: return Outcome.Refused(t("gone.offer"), PartyScreens.homeOf(then))
                    // From the own party (the player switched into the one that offered): mcMMO would ally it with itself
                    if (offer === own) {
                        clearOffer(player, mmo)
                        return Outcome.Done(null, PartyScreens.homeOf(then))
                    }
                    check(
                        PartyRules.acceptAlliance(
                            source.may(player, "alliance"), source.leads(own, player), offer.name, source.exists(offer),
                            offer.ally != null && offer.ally !== own, own.ally != null, own.name, own.level, source.unlock(PartyFeature.ALLIANCE),
                        ),
                    )
                    val outcome = command(player, "party alliance accept") { own.ally === offer } ?: done(t("alliance.formed", own.name, offer.name))
                    if (mmo.partyAllianceInvite == null) state(player).shownOffer = null
                    outcome
                }
                PartyAction.DeclineAlliance -> {
                    clearOffer(player, mmo)
                    done(t("offer.declined"), PartyScreens.homeOf(then).copy(pending = true))
                }
                PartyAction.EndAlliance -> {
                    val own = needParty()
                    val ally = own.ally ?: return Outcome.Done(null)
                    // mcMMO refuses every `party alliance …` below the unlock level, ending one included
                    check(PartyRules.alliance(source.may(player, "alliance"), false, source.leads(own, player), own.level, source.unlock(PartyFeature.ALLIANCE)))
                    command(player, "party alliance disband") { own.ally == null } ?: done(t("alliance.ended", ally.name))
                }
            }
        } catch (r: Refusal) {
            Outcome.Refused(r.reason, r.then)
        }
    }

    private class Refusal(val reason: String, val then: Nav? = null) : RuntimeException(reason, null, false, false)

    /**
     * "Teleports to me" to [to], the state the button showed a click leads to: mcMMO's own /ptp toggle and /ptp
     * acceptany as the player, each only where it changes something (PartyRules.teleportSteps). A state changed
     * meanwhile by a typed command is taken as it is now, so the steps go from there. Whatever changed is kept
     * (KeptSettings), a step that didn't land included what the steps before it changed.
     */
    private fun teleportsToMe(player: Player, mmo: McMMOPlayer, own: Party, to: TeleportMode): Outcome {
        // A restore still waiting for mcMMO runs first: the steps go from the player's kept settings, and the change
        // lands on them
        switching(player, mmo)
        val record = mmo.partyTeleportRecord ?: return Outcome.Close
        val mayToggle = player.hasPermission(Nodes.PTP) && player.hasPermission("${Nodes.PTP}.toggle")
        val mayConfirm = player.hasPermission(Nodes.PTP) && player.hasPermission("${Nodes.PTP}.acceptall")
        when (val avail = PartyRules.teleportSwitch(mayToggle || mayConfirm, source.teleportAllowedHere(player), own.level, source.unlock(PartyFeature.TELEPORT))) {
            null -> return Outcome.Refused(McmmoText.NO_PERMISSION.get())
            is Avail.Greyed -> return Outcome.Refused(avail.reason)
            Avail.Ready -> Unit
        }
        val steps = PartyRules.teleportSteps(record.isEnabled, record.isConfirmRequired, to)
        if (steps.any { if (it == PartyRules.PTP_TOGGLE) !mayToggle else !mayConfirm }) return Outcome.Refused(McmmoText.NO_PERMISSION.get())
        val changed = mutableSetOf<Setting>()
        for (step in steps) {
            val toggle = step == PartyRules.PTP_TOGGLE
            val before = if (toggle) record.isEnabled else record.isConfirmRequired
            val outcome = command(player, "ptp $step") { (if (toggle) record.isEnabled else record.isConfirmRequired) != before }
            if (outcome != null) {
                if (changed.isNotEmpty()) switched(player, changed)
                return outcome
            }
            changed += if (toggle) Setting.TELEPORTS else Setting.TELEPORT_CONFIRM
        }
        if (changed.isNotEmpty()) switched(player, changed)
        return done(PartyScreens.teleportsLabel(TeleportMode.of(record.isEnabled, record.isConfirmRequired)))
    }

    private fun full(party: Party): String? {
        val max = source.maxSize()
        return if (max >= 1 && party.members.size >= max) PartyRules.full(party.name, party.members.size, max) else null
    }

    /** What stops joining [action]'s party, or whom it goes through. */
    private sealed interface JoinCheck {
        class Stop(val outcome: Outcome) : JoinCheck
        class Through(val target: Party, val member: Player) : JoinCheck
    }

    /** Asked before the confirmation is shown and again on its click: nothing is confirmed that can't happen. */
    private fun joinCheck(player: Player, mmo: McMMOPlayer, action: PartyAction.Join, then: Nav): JoinCheck {
        fun stop(outcome: Outcome) = JoinCheck.Stop(outcome)
        val target = source.byName(action.party) ?: return stop(Outcome.Refused(t("gone", action.party)))
        val home = PartyScreens.homeOf(then)
        if (mmo.party === target) return stop(Outcome.Done(null, home))
        if (!source.may(player, "join")) return stop(Outcome.Refused(McmmoText.NO_PERMISSION.get()))
        // As mcMMO's /party join and the size listener: the bypass permission joins a full party
        if (!source.bypassesLimit(player)) full(target)?.let { return stop(Outcome.Refused(it)) }
        if (target.isLocked && target.password == null) return stop(Outcome.Refused(t("join.invite-only", target.name)))
        if (target.isLocked && action.password == null) return stop(Outcome.Done(null, PartyNav.JoinPassword(target.name, null, "", then)))
        if (target.isLocked && action.password != target.password) return stop(Outcome.Refused(t("join-password.wrong")))
        val through = PartyRules.joinThrough(Snapshot.visible(target, player).filter { it != player }) { it.uniqueId == target.leader.uniqueId }
            ?: return stop(Outcome.Refused(t("join.nobody", target.name)))
        return JoinCheck.Through(target, through)
    }

    private fun join(player: Player, mmo: McMMOPlayer, action: PartyAction.Join, then: Nav): Outcome {
        val check = joinCheck(player, mmo, action, then)
        if (check is JoinCheck.Stop) return check.outcome
        val (target, through) = (check as JoinCheck.Through).let { it.target to it.member }
        // Joining takes the player out of their party: asked first, once nothing else stands in the way
        if (mmo.party != null && !action.confirmed) return Outcome.Done(null, PartyNav.Confirm(action.copy(confirmed = true), then))
        val password = if (target.isLocked) " ${action.password}" else ""
        return command(player, "party join ${through.name}$password") { mmo.party === target } ?: done(t("joined", target.name), PartyScreens.homeOf(then))
    }

    /** Invite only: `party password clear` where a password is stored (it also locks), else `party lock`. */
    private fun access(player: Player, party: Party, action: PartyAction): Outcome {
        val leads = source.leads(party, player)
        val wanted = when (action) {
            PartyAction.InviteOnly -> Access.INVITE_ONLY
            PartyAction.Anyone -> Access.ANYONE
            is PartyAction.Password -> {
                PartyRules.passwordError(action.password)?.let { return Outcome.Refused(it) }
                Access.PASSWORD
            }
            else -> return Outcome.Close
        }
        val (node, line) = PartyRules.accessCommand(wanted, party.password != null, (action as? PartyAction.Password)?.password)
        when (val avail = PartyRules.leaderSetting(source.may(player, node), leads)) {
            null -> return Outcome.Refused(McmmoText.NO_PERMISSION.get())
            is Avail.Greyed -> return Outcome.Refused(avail.reason)
            Avail.Ready -> Unit
        }
        if (source.access(party) == wanted && action !is PartyAction.Password) return Outcome.Done(null)
        val name = t("access.${if (wanted == Access.INVITE_ONLY) "invite-only" else if (wanted == Access.ANYONE) "anyone" else "password"}")
        return command(player, line) { source.access(party) == wanted && (action !is PartyAction.Password || party.password == action.password) }
            ?: done(t("who-can-join", name))
    }

    private fun offerAlliance(player: Player, mmo: McMMOPlayer, own: Party, action: PartyAction.OfferAlliance): Outcome {
        val unlock = source.unlock(PartyFeature.ALLIANCE)
        when (val avail = PartyRules.alliance(source.may(player, "alliance"), source.friendlyFire(), source.leads(own, player), own.level, unlock)) {
            null -> return Outcome.Refused(McmmoText.NO_PERMISSION.get())
            is Avail.Greyed -> return Outcome.Refused(avail.reason)
            Avail.Ready -> Unit
        }
        if (own.ally != null) return Outcome.Refused(t("alliance.ours-allied", own.name))
        val target = source.byName(action.party)?.takeIf { it !== own } ?: return Outcome.Refused(t("gone", action.party))
        (PartyRules.allyCandidate(target.name, target.level, unlock, target.ally != null) as? Avail.Greyed)?.let { return Outcome.Refused(it.reason) }
        val leader = source.onlineMember(player, target.leader.uniqueId) ?: return Outcome.Refused(t("alliance.leader-offline", target.name))
        val leaderMmo = UserManager.getPlayer(leader) ?: return Outcome.Refused(t("alliance.leader-offline", target.name))
        return command(player, "party alliance invite ${leader.name}") { leaderMmo.partyAllianceInvite === own } ?: done(t("alliance.offered", target.name))
    }

    // ---- running mcMMO's commands

    /** Whether a plugin cancels mcMMO's party events while the menu runs something. */
    private val cancels = CancelWatch()

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    fun onPartyChange(event: McMMOPartyChangeEvent) {
        if (event.isCancelled) cancels.cancelled()
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    fun onAllianceChange(event: McMMOPartyAllianceChangeEvent) {
        if (event.isCancelled) cancels.cancelled()
    }

    /**
     * A typed `/party invite`. mcMMO sets the invitation again, the same one where that party invited before, so
     * nothing else tells it from the one already shown: as for one the menu sent, a new invitation opens first again.
     * Only where mcMMO would set it; a refused re-invite leaves the shown one as it was.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTypedInvite(event: PlayerCommandPreprocessEvent) {
        val typed = Redirect.typedInvite(event.message) { label -> Bukkit.getPluginCommand(label)?.takeIf { it.plugin === mcMMO.p }?.name?.lowercase(Locale.ENGLISH) }
            ?: return
        val player = event.player
        val mmo = UserManager.getPlayer(player) ?: return
        val own = mmo.party ?: return
        val target = Bukkit.getPlayerExact(source.matchedName(typed)) ?: return
        if (!source.invites(player, mmo, target)) return
        // mcMMO runs the command after this event, on the inviter's thread
        tasks.later(player) {
            if (target.isOnline && UserManager.getPlayer(target)?.partyInvite === own) states[target.uniqueId]?.shownInvite = null
        }
    }

    /**
     * mcMMO's command, as if typed: the command-preprocess event other plugins listen to first, then the line it leaves.
     * Namespaced, so other plugins' aliases (Asylum's /p is PlotSquared's) can't catch it.
     */
    private fun run(player: Player, line: String): Outcome? {
        val event = PlayerCommandPreprocessEvent(player, "/mcmmo:$line")
        Bukkit.getPluginManager().callEvent(event)
        if (event.isCancelled) return Outcome.Refused(t("blocked"))
        val message = event.message.removePrefix("/")
        // Dispatching writes no "issued server command" line
        plugin.logger.info("${player.name} (menu): /$message")
        val blocked = cancels.watch { Bukkit.dispatchCommand(player, message) }
        return if (blocked) Outcome.Refused(t("blocked")) else null
    }

    /**
     * Runs [line]; null when [changed] says mcMMO's state changed, else the outcome: blocked by another plugin, or
     * unexplained, which closes the menu so mcMMO's chat message is seen.
     */
    private fun command(player: Player, line: String, changed: () -> Boolean): Outcome? {
        val ran = run(player, line)
        // What changed counts, whatever was cancelled: mcMMO fires CREATED_PARTY after creating, and ignores a cancel
        if (changed()) return null
        return ran ?: Outcome.Close
    }

    /**
     * Java only: beside mcMMO's message, one line to open the menu, with [Join …] for someone in no party, [Accept]
     * for a teleport request. Only for what the menu sent.
     */
    private fun chatLine(target: Player, invitation: Party? = null, teleport: Boolean = false) {
        if (SkillMenu.isBedrock(target) || !available(target)) return
        // /party only where it is mcMMO's, which the redirect then opens; another plugin's /party would get the click
        val open = if (redirecting && Bukkit.getPluginCommand("party")?.plugin === mcMMO.p) "/party" else "/mcmmo-gui:skills party"
        val parts = mutableListOf<Component>(button(t("chat-line.open"), open))
        if (invitation != null && !PartyAPI.inParty(target) && target.hasPermission("${Nodes.PARTY}.accept")) {
            parts += button("[" + t("join", invitation.name) + "]", "/mcmmo:party accept")
        }
        if (teleport && target.hasPermission("${Nodes.PTP}.accept")) parts += button("[" + t("accept") + "]", "/mcmmo:ptp accept")
        platform.send(target, Component.join(net.kyori.adventure.text.JoinConfiguration.separator(text(" ")), parts))
    }

    private fun button(label: String, command: String): Component =
        text(label, NamedTextColor.GREEN).clickEvent(ClickEvent.runCommand(command)).hoverEvent(HoverEvent.showText(text(command, NamedTextColor.GRAY)))

    private fun Screen.withNotices(notices: List<Notice>): Screen {
        if (notices.isEmpty()) return this
        val lines = notices.map { text(if (it.good) "✔ " + it.text else it.text, if (it.good) Screens.DONE else Screens.UNAVAILABLE_HINT) }
        return copy(body = listOf(Body(Screens.lines(lines), Screens.BODY_WIDTH)) + body)
    }
}
