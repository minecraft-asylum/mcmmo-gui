package de.devsylum.mcmmogui

import com.gmail.nossr50.api.PartyAPI
import com.gmail.nossr50.events.party.McMMOPartyChangeEvent
import com.gmail.nossr50.mcMMO
import com.gmail.nossr50.util.player.UserManager
import de.devsylum.mcmmogui.menu.McmmoLocale
import de.devsylum.mcmmogui.menu.Nodes
import de.devsylum.mcmmogui.menu.Snapshot
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

/**
 * config.yml's `fix-party-size-counting`: a party is full when its members reach Party.MaxSize, online or not, for
 * typed /party join and /party accept as for the menu. mcMMO counts online members on join and all members on accept,
 * and checks both only after it has taken the player out of their party, so switching into a full party (or into a
 * disbanded one, by an old invitation) leaves them in none.
 *
 * mcMMO fires the event before it removes the player from their old party, so cancelling keeps them where they are.
 * Accept, join, create and rename all fire it; where the player's invitation names the target, the command on the call
 * stack tells them apart, so a rename or create to a disbanded party's name isn't taken for its accept.
 *
 * mcMMO internals, as no API has them: the player's invitation and party (McMMOPlayer, through UserManager), and a
 * party by name (PartyManager.getParty). Its messages are mcMMO's own, read through [locale].
 */
internal class PartySizeListener(private val locale: McmmoLocale) : Listener {

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onPartyChange(event: McMMOPartyChangeEvent) {
        val reason = event.reason
        if (reason != McMMOPartyChangeEvent.EventReason.JOINED_PARTY && reason != McMMOPartyChangeEvent.EventReason.CHANGED_PARTIES) return
        val target = event.newParty ?: return
        val player = event.player
        val mmo = UserManager.getPlayer(player) ?: return
        val manager = mcMMO.p.partyManager
        val invite = mmo.partyInvite
        // The event looks the same for accept, join, create and rename; only when an invitation names the target does
        // it matter which command fired it
        val via = if (invite != null && invite.name.equals(target, ignoreCase = true)) PartySize.via(callers()) else PartySize.Via.UNKNOWN
        val decision = PartySize.decide(
            target = target,
            invite = invite?.let { PartySize.Party(it.name, Snapshot.of { PartyAPI.getParties().any { p -> p === it } }, it.members.size) },
            // PartyAPI has no Party by name; its by-name calls return names or online members only
            existing = Snapshot.of { manager.getParty(target) }?.let { PartySize.Party(it.name, true, it.members.size) },
            maxSize = PartyAPI.getMaxPartySize(),
            bypass = player.hasPermission(Nodes.PARTY_SIZE_BYPASS),
            via = via,
            inInvited = invite != null && invite === mmo.party,
        )
        when (decision) {
            PartySize.Decision.Allow -> return
            PartySize.Decision.Disbanded -> {
                mmo.removePartyInvite()
                player.sendMessage(locale.raw("Party.Disband"))
            }
            PartySize.Decision.AlreadyIn -> {
                mmo.removePartyInvite()
                player.sendMessage(locale.raw("Commands.Party.Invite.Accepted", invite!!.name))
            }
            PartySize.Decision.FullOnAccept -> player.sendMessage(
                locale.raw("Commands.Party.PartyFull.InviteAccept", invite!!.name, PartyAPI.getMaxPartySize().toString()),
            )
            PartySize.Decision.FullOnJoin -> player.sendMessage(locale.raw("Commands.Party.PartyFull", Snapshot.of { manager.getParty(target) }?.name ?: target))
        }
        event.isCancelled = true
    }

    /** The classes calling, innermost first; only mcMMO's party commands matter. */
    private fun callers(): List<String> = StackWalker.getInstance().walk { frames ->
        frames.map { it.className }.filter { it.startsWith(PartySize.COMMANDS) }.limit(4).toList()
    }
}

/** [PartySizeListener]'s decision. Pure. */
object PartySize {

    const val COMMANDS = "com.gmail.nossr50.commands.party."

    /** [exists]: by identity among mcMMO's parties (Party.equals compares names). */
    data class Party(val name: String, val exists: Boolean, val members: Int)

    enum class Decision { Allow, Disbanded, AlreadyIn, FullOnAccept, FullOnJoin }

    /** Which of mcMMO's commands fired the event. UNKNOWN (another plugin calling mcMMO, or classes renamed) counts as accept. */
    enum class Via { ACCEPT, JOIN, OTHER, UNKNOWN }

    /** [callers]: class names, innermost first: the first of mcMMO's party subcommands decides. */
    fun via(callers: List<String>): Via {
        for (name in callers) {
            when (name.removePrefix(COMMANDS)) {
                "PartyAcceptCommand" -> return Via.ACCEPT
                "PartyJoinCommand" -> return Via.JOIN
                "PartyCreateCommand", "PartyRenameCommand" -> return Via.OTHER
            }
        }
        return Via.UNKNOWN
    }

    /**
     * [target]: the event's new party name. [invite]: the player's pending invitation; when it names [target] and
     * [via] is accept, this is /party accept. [existing]: the party of that name, null for a name no party has (create,
     * rename). [inInvited]: the invitation is to the party the player is in already, which mcMMO never clears when they
     * joined it another way; accepting it would take them out and back in, and delete a party of one.
     */
    fun decide(
        target: String, invite: Party?, existing: Party?, maxSize: Int, bypass: Boolean, via: Via = Via.UNKNOWN, inInvited: Boolean = false,
    ): Decision {
        if (invite != null && invite.name.equals(target, ignoreCase = true) && (via == Via.ACCEPT || via == Via.UNKNOWN)) {
            if (!invite.exists) return Decision.Disbanded
            if (inInvited) return Decision.AlreadyIn
            // mcMMO's accept ignores the bypass permission too
            return if (maxSize >= 1 && invite.members >= maxSize) Decision.FullOnAccept else Decision.Allow
        }
        if (via == Via.OTHER || existing == null || maxSize < 1) return Decision.Allow
        return if (existing.members >= maxSize && !bypass) Decision.FullOnJoin else Decision.Allow
    }
}
