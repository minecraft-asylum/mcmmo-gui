package de.devsylum.mcmmogui

import kotlin.test.Test
import kotlin.test.assertEquals

class PartySizeTest {

    private val bergwerk = PartySize.Party("Bergwerk", exists = true, members = 8)

    @Test
    fun `party accept - full counts every member, and the bypass permission doesn't help, as in mcMMO's accept`() {
        assertEquals(PartySize.Decision.FullOnAccept, PartySize.decide("Bergwerk", bergwerk, bergwerk, 8, bypass = true))
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Bergwerk", bergwerk.copy(members = 7), bergwerk, 8, bypass = false))
    }

    @Test
    fun `party accept of a disbanded party - refused, whatever the limit`() {
        assertEquals(PartySize.Decision.Disbanded, PartySize.decide("bergwerk", bergwerk.copy(exists = false), null, -1, bypass = false))
    }

    @Test
    fun `party join - full counts every member, the bypass permission counts`() {
        assertEquals(PartySize.Decision.FullOnJoin, PartySize.decide("Bergwerk", null, bergwerk, 8, bypass = false))
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Bergwerk", null, bergwerk, 8, bypass = true))
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Bergwerk", null, bergwerk.copy(members = 3), 8, bypass = false))
    }

    @Test
    fun `no limit, create and rename - left alone`() {
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Bergwerk", null, bergwerk, -1, bypass = false))
        // No party has the name yet
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Neu", null, null, 8, bypass = false))
        // An invitation elsewhere doesn't make this an accept
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Neu", bergwerk, null, 8, bypass = false))
    }

    private val stack = "com.gmail.nossr50.commands.party."

    @Test
    fun `which command fired it - the innermost of mcMMO's party subcommands`() {
        assertEquals(PartySize.Via.ACCEPT, PartySize.via(listOf("${stack}PartyAcceptCommand", "${stack}PartyCommand")))
        assertEquals(PartySize.Via.JOIN, PartySize.via(listOf("${stack}PartyJoinCommand", "${stack}PartyCommand")))
        assertEquals(PartySize.Via.OTHER, PartySize.via(listOf("${stack}PartyRenameCommand", "${stack}PartyCommand")))
        assertEquals(PartySize.Via.OTHER, PartySize.via(listOf("${stack}PartyCreateCommand", "${stack}PartyCommand")))
        assertEquals(PartySize.Via.UNKNOWN, PartySize.via(listOf("${stack}PartyCommand")))
        assertEquals(PartySize.Via.UNKNOWN, PartySize.via(emptyList()))
    }

    @Test
    fun `rename or create to the name of a disbanded party one was invited to - left alone`() {
        val gone = bergwerk.copy(exists = false)
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Bergwerk", gone, null, 8, bypass = false, via = PartySize.Via.OTHER))
        // Without knowing the command it is taken for the accept, as before
        assertEquals(PartySize.Decision.Disbanded, PartySize.decide("Bergwerk", gone, null, 8, bypass = false, via = PartySize.Via.UNKNOWN))
    }

    @Test
    fun `typed party join into a party one is also invited to - the join's rules, bypass included`() {
        assertEquals(PartySize.Decision.Allow, PartySize.decide("Bergwerk", bergwerk, bergwerk, 8, bypass = true, via = PartySize.Via.JOIN))
        assertEquals(PartySize.Decision.FullOnJoin, PartySize.decide("Bergwerk", bergwerk, bergwerk, 8, bypass = false, via = PartySize.Via.JOIN))
    }

    @Test
    fun `party accept of the party one is in already - refused, so a party of one isn't deleted`() {
        val one = bergwerk.copy(members = 1)
        assertEquals(PartySize.Decision.AlreadyIn, PartySize.decide("Bergwerk", one, one, -1, bypass = false, via = PartySize.Via.ACCEPT, inInvited = true))
    }
}
