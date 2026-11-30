package de.devsylum.mcmmogui.menu

import java.sql.SQLException
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A read that throws must still answer, or the player is left on a click that went nowhere. */
class SkillMenuTest {

    private val logged = ArrayList<String>()
    private val logger = Logger.getAnonymousLogger().apply {
        useParentHandlers = false
        addHandler(object : Handler() {
            override fun publish(record: LogRecord) { logged += record.message }
            override fun flush() {}
            override fun close() {}
        })
    }

    @Test
    fun `an answer is passed on`() {
        assertEquals(3, SkillMenu.attempt(logger, "places of a") { 3 })
        assertEquals(emptyList(), logged)
    }

    @Test
    fun `a database that didn't answer is null and logged`() {
        assertNull(SkillMenu.attempt(logger, "places of a") { throw SQLException("timeout") })
        assertTrue(logged.single().contains("places of a"))
    }

    @Test
    fun `an mcMMO whose API differs is null and logged, not thrown`() {
        // mcMMO below 2.2.040: PlayerStat is a class without playerName()
        val missing = NoSuchMethodError("'java.lang.String com.gmail.nossr50.datatypes.database.PlayerStat.playerName()'")
        assertNull(SkillMenu.attempt(logger, "leaderboard power/1") { throw missing })
        assertTrue(logged.single().contains("playerName"))
        assertNull(SkillMenu.attempt<Int>(logger, "profile of a") { throw NoClassDefFoundError("com/gmail/nossr50/datatypes/player/PlayerProfile") })
        assertEquals(2, logged.size)
    }

    @Test
    fun `a switch fires the line a player types, and runs mcMMO's own command unless a listener changed it`() {
        assertEquals("/mcability", SkillMenu.typed(Action.Abilities))
        assertEquals("/mmoxpbar disable", SkillMenu.typed(Action.XpBars(on = false)))
        assertEquals("mcmmo:mcability", SkillMenu.dispatched(Action.Abilities, "/mcability"))
        assertEquals("mcmmo:mmoxpbar reset", SkillMenu.dispatched(Action.XpBars(on = true), "/mmoxpbar reset"))
        // A listener that rewrote the line gets what it wrote, as for a typed command
        assertEquals("othercmd", SkillMenu.dispatched(Action.Notifications, "/othercmd"))
    }
}
