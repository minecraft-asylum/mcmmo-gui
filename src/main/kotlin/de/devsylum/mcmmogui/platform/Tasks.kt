package de.devsylum.mcmmogui.platform

import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import java.time.Duration

/**
 * Where the plugin's code runs. On Folia each player belongs to the thread of the region they are in, and the
 * server's own work (the console) to its global region thread; Paper and Spigot run both on their one main thread.
 * Paper's API has Folia's schedulers, which map onto that main thread on Paper, so the Paper platform uses them
 * everywhere and the Spigot one Bukkit's scheduler ([Platform.tasks]).
 */
interface Tasks {

    /**
     * On [sender]'s thread from the next tick: a player's own (an entity's), a command block's region's, the global one
     * for the console. Dropped where a player has left by then.
     */
    fun later(sender: CommandSender, task: () -> Unit)

    /** Right away where this thread is [player]'s, else as [later]. */
    fun now(player: Player, task: () -> Unit)

    /**
     * On [player]'s thread, [delay] ticks (at least 1) from now and then every [period], until cancelled or the player
     * has left. [task] gets its own handle.
     */
    fun repeat(player: Player, delay: Long, period: Long, task: (Task) -> Unit): Task

    /** Off the server's threads: for whatever blocks (mcMMO's database, player files, the internet). */
    fun async(task: () -> Unit)

    /** Off the server's threads, after [delay] and then every [period]. */
    fun repeatAsync(delay: Duration, period: Duration, task: () -> Unit)
}

fun interface Task {
    fun cancel()
}

/**
 * A repeating task's handle as both platforms make it: cancelled from inside its run or from anywhere else, and
 * before the platform has handed back its own handle too ([started]), as can happen once it runs on another thread.
 */
class Repeating(private val task: (Task) -> Unit) : Task {

    @Volatile
    private var cancelled = false
    @Volatile
    private var stop: (() -> Unit)? = null

    val isCancelled: Boolean get() = cancelled

    /** The platform's own way to stop it, once the platform has scheduled it. */
    fun started(stop: () -> Unit) {
        this.stop = stop
        if (cancelled) stop()
    }

    /** Each run, from the platform. */
    fun tick() {
        if (cancelled) stop?.invoke() else task(this)
    }

    override fun cancel() {
        cancelled = true
        stop?.invoke()
    }
}
