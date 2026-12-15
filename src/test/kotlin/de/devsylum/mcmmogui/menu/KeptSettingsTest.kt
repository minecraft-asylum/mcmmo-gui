package de.devsylum.mcmmogui.menu

import kotlin.test.Test
import kotlin.test.assertEquals

class KeptSettingsTest {

    private val defaults = Switches(abilities = true, notifications = true, sound = true, xpBars = true, teleports = true, teleportConfirm = true)

    @Test
    fun `each setting reads its own switch`() {
        val s = Switches(abilities = true, notifications = false, sound = null, xpBars = true, teleports = false, teleportConfirm = null)
        assertEquals(listOf(true, false, null, true, false, null), Setting.entries.map { it.of(s) })
        assertEquals(6, Setting.entries.map { it.key }.toSet().size)
    }

    @Test
    fun `at join, only stored switches that differ from mcMMO's are put back`() {
        val stored = mapOf(Setting.ABILITIES to false, Setting.NOTIFICATIONS to true, Setting.XP_BARS to false)
        assertEquals(mapOf(Setting.ABILITIES to false, Setting.XP_BARS to false), KeptSettings.toRestore(stored, defaults))
        // Nothing stored yet: nothing changes
        assertEquals(emptyMap(), KeptSettings.toRestore(emptyMap(), defaults))
        // Back to on, where something else left it off
        assertEquals(mapOf(Setting.SOUND to true), KeptSettings.toRestore(mapOf(Setting.SOUND to true), defaults.copy(sound = false)))
    }

    @Test
    fun `a switch Settings hides is neither restored nor stored, and keeps its stored value`() {
        val hidden = defaults.copy(abilities = null, xpBars = null, teleports = null)
        val stored = mapOf(Setting.ABILITIES to false, Setting.XP_BARS to false, Setting.TELEPORTS to false)
        assertEquals(emptyMap(), KeptSettings.toRestore(stored, hidden))
        assertEquals(mapOf(Setting.NOTIFICATIONS to true, Setting.SOUND to true, Setting.TELEPORT_CONFIRM to true), KeptSettings.toStore(stored, hidden))
        assertEquals(emptyMap(), KeptSettings.toStore(emptyMap(), Switches()))
    }

    @Test
    fun `what mcMMO has is stored where it differs from what is stored, by either path`() {
        // First save: every shown switch, the defaults included, so a later default on the server can't change them
        assertEquals(Setting.entries.associateWith { true }, KeptSettings.toStore(emptyMap(), defaults))
        // /mcnotify typed since: only that one is written
        val stored = Setting.entries.associateWith { true }
        assertEquals(mapOf(Setting.NOTIFICATIONS to false), KeptSettings.toStore(stored, defaults.copy(notifications = false)))
        assertEquals(emptyMap(), KeptSettings.toStore(stored, defaults))
    }

    @Test
    fun `a restore followed by a save writes nothing`() {
        val stored = mapOf(
            Setting.ABILITIES to false, Setting.SOUND to false, Setting.NOTIFICATIONS to true, Setting.XP_BARS to true,
            Setting.TELEPORTS to false, Setting.TELEPORT_CONFIRM to false,
        )
        val restored = KeptSettings.toRestore(stored, defaults).entries.fold(defaults) { s, (setting, on) ->
            when (setting) {
                Setting.ABILITIES -> s.copy(abilities = on)
                Setting.NOTIFICATIONS -> s.copy(notifications = on)
                Setting.SOUND -> s.copy(sound = on)
                Setting.XP_BARS -> s.copy(xpBars = on)
                Setting.TELEPORTS -> s.copy(teleports = on)
                Setting.TELEPORT_CONFIRM -> s.copy(teleportConfirm = on)
            }
        }
        assertEquals(emptyMap(), KeptSettings.toStore(stored, restored))
    }

    @Test
    fun `a switch whose restore failed keeps its stored value until it is flipped in the menu`() {
        val stored = mapOf(Setting.XP_BARS to false, Setting.ABILITIES to true)
        // The XP bars' restore failed: mcMMO has them on, its default, which is not the player's choice
        assertEquals(
            mapOf(Setting.NOTIFICATIONS to true, Setting.SOUND to true, Setting.TELEPORTS to true, Setting.TELEPORT_CONFIRM to true),
            KeptSettings.toStore(stored, defaults, setOf(Setting.XP_BARS)),
        )
        // Flipped in the menu: that switch counts as changed, and is the player's again
        assertEquals(setOf(Setting.XP_BARS), KeptSettings.changed(defaults, defaults.copy(xpBars = false)))
        assertEquals(emptySet(), KeptSettings.changed(defaults, defaults))
        assertEquals(setOf(Setting.SOUND), KeptSettings.changed(defaults, defaults.copy(sound = null)))
    }

    @Test
    fun `the party teleport settings are kept like the others, but give the menu's Settings no switch`() {
        // /ptp toggle typed, then logged out: stored; at the next login, put back
        val stored = Setting.entries.associateWith { true }
        assertEquals(mapOf(Setting.TELEPORTS to false), KeptSettings.toStore(stored, defaults.copy(teleports = false)))
        assertEquals(mapOf(Setting.TELEPORTS to false, Setting.TELEPORT_CONFIRM to false), KeptSettings.toRestore(mapOf(Setting.TELEPORTS to false, Setting.TELEPORT_CONFIRM to false), defaults))
        assertEquals(setOf(Setting.TELEPORT_CONFIRM), KeptSettings.changed(defaults, defaults.copy(teleportConfirm = false)))
        assertEquals(false, Switches(teleports = true, teleportConfirm = true).any)
    }

    /** The platform's task: how often it was cancelled. */
    private class Scheduled : de.devsylum.mcmmogui.platform.Task {
        var cancels = 0
        override fun cancel() {
            cancels++
        }
    }

    @Test
    fun `a wait cancelled before its task is scheduled stops the task once it is`() {
        // A second join or a quit came between registering the wait and the platform handing back the task
        val wait = KeptSettings.Wait()
        wait.cancel()
        val task = Scheduled()
        wait.started(task)
        assertEquals(1, task.cancels)
    }

    @Test
    fun `a wait cancelled after its task is scheduled stops the task, and one never cancelled leaves it running`() {
        val wait = KeptSettings.Wait()
        val task = Scheduled()
        wait.started(task)
        assertEquals(0, task.cancels)
        wait.cancel()
        assertEquals(1, task.cancels)
    }
}
