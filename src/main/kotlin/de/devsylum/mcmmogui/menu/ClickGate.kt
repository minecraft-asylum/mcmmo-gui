package de.devsylum.mcmmogui.menu

import net.kyori.adventure.key.Key
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * One click per shown dialog. Under after_action NONE (Java) a dialog stays on screen until the server sends the next
 * one, so a second click can arrive meanwhile. Each shown dialog's keys carry its instance number; only the first click on
 * the player's current instance counts.
 */
class ClickGate<A>(private val namespace: String = NAMESPACE) {

    inner class Shown internal constructor(internal val instance: Int) {
        private val actions = mutableListOf<A>()
        private var consumed = false

        @Synchronized
        fun add(action: A): Key {
            actions += action
            return key(instance, actions.size - 1)
        }

        @Synchronized
        internal fun take(index: Int): A? {
            if (consumed || index !in actions.indices) return null
            consumed = true
            return actions[index]
        }
    }

    // One counter for all players: a key of another player's dialog, or from before a reload, never matches
    private val instances = AtomicInteger()
    private val current = ConcurrentHashMap<UUID, Shown>()

    /** Any older dialog of [player]'s is stale from now on. */
    fun show(player: UUID): Shown = Shown(instances.incrementAndGet()).also { current[player] = it }

    /** Null: not ours, an older dialog, or a second click. */
    fun accept(player: UUID, key: Key): A? {
        if (key.namespace() != namespace) return null
        val match = VALUE.matchEntire(key.value()) ?: return null
        val shown = current[player] ?: return null
        if (shown.instance != match.groupValues[1].toInt()) return null
        return shown.take(match.groupValues[2].toInt())
    }

    fun forget(player: UUID) {
        current.remove(player)
    }

    private fun key(instance: Int, action: Int): Key = Key.key(namespace, "menu.$instance/$action")

    companion object {
        const val NAMESPACE = "mcmmo-gui"
        private val VALUE = Regex("menu\\.(\\d{1,9})/(\\d{1,4})")
    }
}
