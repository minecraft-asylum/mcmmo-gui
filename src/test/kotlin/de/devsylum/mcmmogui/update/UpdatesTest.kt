package de.devsylum.mcmmogui.update

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {

    private fun version(v: String, type: String = "release", games: String = "\"1.21.8\", \"26.3\"", loaders: String = "\"paper\", \"spigot\"") = """
        {"version_number": "$v", "version_type": "$type", "date_published": "2027-01-10T12:00:00Z",
         "game_versions": [$games], "loaders": [$loaders],
         "files": [{"url": "https://cdn.modrinth.com/x/$v.jar", "filename": "mcMMO-GUI-$v.jar", "primary": true,
                    "hashes": {"sha512": "ab12", "sha1": "cd"}}]}
    """

    private fun list(vararg versions: String) = Release.parseList("[" + versions.joinToString(",") + "]")!!

    @Test
    fun `Modrinth's version list`() {
        val release = list(version("1.2.0")).single()
        assertEquals("1.2.0", release.version)
        assertEquals(listOf("paper", "spigot"), release.loaders)
        assertEquals(Release.RemoteFile("https://cdn.modrinth.com/x/1.2.0.jar", "mcMMO-GUI-1.2.0.jar", Release.Checksum.SHA_512, "ab12"), release.file)
        assertEquals("https://modrinth.com/plugin/mcmmo-gui/version/1.2.0", release.page)
        assertNull(Release.parseList("{\"error\": \"not_found\"}"))
        assertEquals(emptyList(), Release.parseList("[{\"version_number\": \"1.0.0\"}]"))
    }

    @Test
    fun `semantic versions, a dev build before its release`() {
        assertTrue(Updates.isNewer("1.2.0", "1.10.0"))
        assertTrue(Updates.isNewer("1.2.1-dev.5+3f2a9c1d", "1.2.1"))
        assertTrue(Updates.isNewer("1.2.0", "1.2.1-dev.5+3f2a9c1d"))
        assertTrue(Updates.isNewer("1.2.1-dev.5", "1.2.1-dev.12"))
        assertEquals(0, Updates.compare("1.2.0+abc", "1.2.0"))
    }

    @Test
    fun `the update - newest release on the running major for this server, never a beta`() {
        val releases = list(version("1.3.0"), version("1.4.0", type = "beta"), version("1.3.5", games = "\"26.3\""), version("1.1.0"))
        assertEquals("1.3.5", Updates("1.2.0", "26.3", "paper", releases).update?.version)
        // 1.3.5 isn't listed for 1.21.8
        assertEquals("1.3.0", Updates("1.2.0", "1.21.8", "paper", releases).update?.version)
        assertNull(Updates("1.3.5", "26.3", "paper", releases).update)
        assertNull(Updates("1.2.0", "26.3", "folia", releases).update)
    }

    @Test
    fun `a new major version is announced, not offered`() {
        val releases = list(version("2.0.0"), version("1.3.0"))
        val updates = Updates("1.2.0", "26.3", "spigot", releases)
        assertEquals("1.3.0", updates.update?.version)
        assertEquals("2.0.0", updates.newMajor?.version)
    }

    @Test
    fun `staged by hand - the newest release for this server, a new major version too`() {
        val releases = list(version("3.0.0", games = "\"26.4\""), version("2.1.0", type = "beta"), version("2.0.0"), version("1.3.0"))
        val updates = Updates("1.2.0", "26.3", "paper", releases)
        assertEquals("1.3.0", updates.update?.version)
        assertEquals("2.0.0", updates.newest?.version)
        // 3.0.0 is announced, but doesn't run here
        assertEquals("3.0.0", updates.newMajor?.version)
        assertEquals("1.3.0", Updates("1.2.0", "26.3", "paper", list(version("1.3.0"))).newest?.version)
        assertNull(Updates("2.0.0", "26.3", "paper", releases).newest)
        assertNull(Updates("1.2.0", "26.3", "folia", releases).newest)
    }

    @Test
    fun `the server's Minecraft version as Modrinth names it`() {
        assertEquals("1.21.8", UpdateChecker.minecraftVersion("1.21.8-R0.1-SNAPSHOT"))
        assertEquals("26.3", UpdateChecker.minecraftVersion("26.3.build.265-stable"))
        assertEquals("26.3", UpdateChecker.minecraftVersion("26.3-R0.1-SNAPSHOT"))
    }

    @Test
    fun `the auto-update delay`() {
        assertEquals(Duration.ofDays(3), UpdateChecker.parseDuration("3d"))
        assertEquals(Duration.ofHours(12), UpdateChecker.parseDuration("12h"))
        assertEquals(Duration.ofDays(2), UpdateChecker.parseDuration("2"))
        assertNull(UpdateChecker.parseDuration("soon"))
    }
}
