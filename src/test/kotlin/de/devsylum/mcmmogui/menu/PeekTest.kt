package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.menu.Peek.Decision.Refused
import de.devsylum.mcmmogui.menu.Peek.Decision.Shown
import de.devsylum.mcmmogui.menu.Peek.Refusal
import kotlin.test.Test
import kotlin.test.assertEquals

/** mcMMO 2.3.002's InspectCommand, as Peek reads it. */
class PeekTest {

    // A viewer who may run /inspect and nothing more, looking at someone online, in sight and near
    private val base = Peek.Facts(
        inspect = true, inspectFar = false, inspectHidden = false,
        placeholder = false, online = true, seen = true, near = true,
    )

    private val live = Shown(live = true)

    private fun decide(f: Peek.Facts) = Peek.decide(f)

    @Test
    fun `online, in sight and near - shown, live`() {
        assertEquals(live, decide(base))
    }

    @Test
    fun `without inspect's permission - nothing`() {
        assertEquals(Refused(Refusal.NO_PERMISSION), decide(base.copy(inspect = false)))
    }

    @Test
    fun `too far - only with the far permission`() {
        val far = base.copy(near = false)
        assertEquals(Refused(Refusal.TOO_FAR), decide(far))
        assertEquals(live, decide(far.copy(inspectFar = true)))
    }

    @Test
    fun `offline - only with the far permission, read from the database`() {
        val offline = base.copy(online = false, seen = true, near = false)
        assertEquals(Refused(Refusal.OFFLINE), decide(offline))
        assertEquals(Shown(live = false), decide(offline.copy(inspectFar = true)))
    }

    @Test
    fun `hidden - treated as offline`() {
        val hidden = base.copy(seen = false)
        assertEquals(Refused(Refusal.OFFLINE), decide(hidden))
        // With the far permission: their live data, and no distance check
        assertEquals(Shown(live = true), decide(hidden.copy(inspectFar = true, near = false)))
        // inspect.hidden: like anyone in sight, the distance counts again
        assertEquals(live, decide(hidden.copy(inspectHidden = true)))
        assertEquals(Refused(Refusal.TOO_FAR), decide(hidden.copy(inspectHidden = true, near = false)))
    }

    @Test
    fun `mcMMO's placeholder name - nobody, after the permission`() {
        val placeholder = base.copy(placeholder = true, online = false)
        assertEquals(Refused(Refusal.DOES_NOT_EXIST), decide(placeholder.copy(inspectFar = true)))
        assertEquals(Refused(Refusal.NO_PERMISSION), decide(placeholder.copy(inspect = false)))
    }
}
