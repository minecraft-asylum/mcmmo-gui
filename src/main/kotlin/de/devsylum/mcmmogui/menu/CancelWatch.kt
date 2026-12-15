package de.devsylum.mcmmogui.menu

/**
 * Whether an event was cancelled while the menu ran something ([watch]), per thread: mcMMO fires its events on the
 * thread that runs its command, and on Folia players in other regions run theirs at the same moment, so one player's
 * cancelled event must not count for another's command.
 */
class CancelWatch {

    // Null while nothing is watched on this thread
    private val seen = ThreadLocal<Boolean?>()

    /** Runs [run]; true when [cancelled] was called on this thread meanwhile. A watch inside another counts for both. */
    fun watch(run: () -> Unit): Boolean {
        val outer = seen.get()
        seen.set(false)
        var cancelled = false
        try {
            run()
        } finally {
            cancelled = seen.get() == true
            if (outer == null) seen.remove() else seen.set(outer || cancelled)
        }
        return cancelled
    }

    /** From the event listener: counts only inside a [watch] on this thread. */
    fun cancelled() {
        if (seen.get() != null) seen.set(true)
    }
}
