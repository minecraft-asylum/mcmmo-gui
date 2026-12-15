package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.datatypes.party.Party
import org.bukkit.entity.Player
import java.util.UUID

/**
 * mcMMO keeps its parties in plain collections (PartyManager's ArrayList of parties, a party's LinkedHashMap of
 * members and ArrayList of those online). On Paper only the main thread changes them; on Folia a player in another
 * region joins, leaves or disbands on their own thread while a menu reads them here, and the read throws
 * ConcurrentModificationException. mcMMO's own commands share that, so it can't be prevented from outside, only
 * absorbed: every read of those collections copies them, and is read again on a ConcurrentModificationException.
 */
internal object Snapshot {

    const val TRIES = 3

    /** [read], again on a ConcurrentModificationException; the last try's is thrown. [read] must copy what it reads. */
    fun <T> of(read: () -> T): T {
        repeat(TRIES - 1) {
            try {
                return read()
            } catch (_: ConcurrentModificationException) {
                // Another region's thread changed it meanwhile
            }
        }
        return read()
    }

    /** A party's members, in mcMMO's order (who joined first), as UUID to the name mcMMO has. */
    fun members(party: Party): List<Pair<UUID, String>> = of { party.members.entries.map { it.key to it.value } }

    /** A party's online members that [viewer] can see; mcMMO builds a new list, from the live one. */
    fun visible(party: Party, viewer: Player): List<Player> = of { party.getVisibleMembers(viewer) }
}
