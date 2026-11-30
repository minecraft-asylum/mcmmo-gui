package de.devsylum.mcmmogui.update

import java.net.ConnectException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateFailureTest {

    @Test
    fun `only a 404 from Modrinth means not listed yet`() {
        assertTrue(UpdateChecker.notListedYet(ModrinthStatus(404)))
        for (status in listOf(403, 410, 429, 500, 503)) assertFalse(UpdateChecker.notListedYet(ModrinthStatus(status)))
        assertFalse(UpdateChecker.notListedYet(ConnectException("refused")))
        assertFalse(UpdateChecker.notListedYet(IllegalStateException("Modrinth answered 404")))
    }

    @Test
    fun `both messages send admins to the manual download page`() {
        assertTrue(UpdateChecker.NOT_LISTED_YET.endsWith(Release.DOWNLOAD_PAGE))
        val other = UpdateChecker.couldNotCheck(ModrinthStatus(503))
        assertTrue(other.startsWith("Could not check for new versions (Modrinth answered 503)."))
        assertTrue(other.endsWith(Release.DOWNLOAD_PAGE))
    }
}
