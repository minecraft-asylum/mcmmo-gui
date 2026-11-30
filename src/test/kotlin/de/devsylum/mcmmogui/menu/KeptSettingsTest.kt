package de.devsylum.mcmmogui.menu

import kotlin.test.Test
import kotlin.test.assertEquals

class KeptSettingsTest {

    private val defaults = Switches(abilities = true, notifications = true, sound = true, xpBars = true)

    @Test
    fun `each setting reads its own switch`() {
        val s = Switches(abilities = true, notifications = false, sound = null, xpBars = true)
        assertEquals(listOf(true, false, null, true), Setting.entries.map { it.of(s) })
        assertEquals(4, Setting.entries.map { it.key }.toSet().size)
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
        val hidden = defaults.copy(abilities = null, xpBars = null)
        val stored = mapOf(Setting.ABILITIES to false, Setting.XP_BARS to false)
        assertEquals(emptyMap(), KeptSettings.toRestore(stored, hidden))
        assertEquals(mapOf(Setting.NOTIFICATIONS to true, Setting.SOUND to true), KeptSettings.toStore(stored, hidden))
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
        val stored = mapOf(Setting.ABILITIES to false, Setting.SOUND to false, Setting.NOTIFICATIONS to true, Setting.XP_BARS to true)
        val restored = KeptSettings.toRestore(stored, defaults).entries.fold(defaults) { s, (setting, on) ->
            when (setting) {
                Setting.ABILITIES -> s.copy(abilities = on)
                Setting.NOTIFICATIONS -> s.copy(notifications = on)
                Setting.SOUND -> s.copy(sound = on)
                Setting.XP_BARS -> s.copy(xpBars = on)
            }
        }
        assertEquals(emptyMap(), KeptSettings.toStore(stored, restored))
    }

    @Test
    fun `a switch whose restore failed keeps its stored value until it is flipped in the menu`() {
        val stored = mapOf(Setting.XP_BARS to false, Setting.ABILITIES to true)
        // The XP bars' restore failed: mcMMO has them on, its default, which is not the player's choice
        assertEquals(mapOf(Setting.NOTIFICATIONS to true, Setting.SOUND to true), KeptSettings.toStore(stored, defaults, setOf(Setting.XP_BARS)))
        // Flipped in the menu: that switch counts as changed, and is the player's again
        assertEquals(setOf(Setting.XP_BARS), KeptSettings.changed(defaults, defaults.copy(xpBars = false)))
        assertEquals(emptySet(), KeptSettings.changed(defaults, defaults))
        assertEquals(setOf(Setting.SOUND), KeptSettings.changed(defaults, defaults.copy(sound = null)))
    }
}
