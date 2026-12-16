package de.devsylum.mcmmogui.update

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.ConnectException
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateSourcesTest {

    // Hangar's answer of 2026-12-03, descriptions cut to their first line
    private val hangar = checkNotNull(javaClass.getResource("/update/hangar-versions.json")).readText()

    private val modrinth = """[{"version_number": "1.3.0", "version_type": "release", "date_published": "2027-01-10T12:00:00Z",
        "game_versions": ["26.3"], "loaders": ["paper", "spigot"],
        "files": [{"url": "https://cdn.modrinth.com/x/1.3.0.jar", "filename": "mcMMO-GUI-1.3.0.jar", "hashes": {"sha512": "ab12"}}]}]"""

    /** Answers by host, and records what was asked. */
    private class Fake(val modrinth: () -> String, val hangar: () -> String) : (URI) -> String {
        val asked = mutableListOf<String>()
        override fun invoke(uri: URI): String {
            asked += uri.host
            return when (uri.host) {
                "api.modrinth.com" -> modrinth()
                "hangar.papermc.io" -> hangar()
                else -> error("unexpected $uri")
            }
        }
    }

    private fun status(host: String, status: Int): Nothing = throw HttpStatus(URI.create("https://$host/"), status)

    @Test
    fun `Modrinth lists the project - Hangar is never asked`() {
        val get = Fake({ modrinth }, { error("asked Hangar") })
        val releases = UpdateChecker.releases(get)
        assertEquals(listOf("1.3.0"), releases.map { it.version })
        assertEquals(listOf("api.modrinth.com"), get.asked)
    }

    @Test
    fun `Modrinth answers 404 - Hangar's list`() {
        val get = Fake({ status("api.modrinth.com", 404) }, { hangar })
        val releases = UpdateChecker.releases(get)
        assertEquals(listOf("1.2.0", "1.1.0", "1.0.0"), releases.map { it.version })
        assertEquals(listOf("api.modrinth.com", "hangar.papermc.io"), get.asked)
    }

    @Test
    fun `any other Modrinth failure is a failure - no Hangar`() {
        for (status in listOf(403, 410, 429, 500, 503)) {
            val get = Fake({ status("api.modrinth.com", status) }, { hangar })
            val e = assertFailsWith<HttpStatus> { UpdateChecker.releases(get) }
            assertEquals(status, e.status)
            assertEquals(listOf("api.modrinth.com"), get.asked)
        }
        val offline = Fake({ throw ConnectException("refused") }, { hangar })
        assertFailsWith<ConnectException> { UpdateChecker.releases(offline) }
        val garbled = Fake({ "<html>" }, { hangar })
        assertFailsWith<IllegalStateException> { UpdateChecker.releases(garbled) }
        assertEquals(listOf("api.modrinth.com"), offline.asked)
        assertEquals(listOf("api.modrinth.com"), garbled.asked)
    }

    @Test
    fun `a Hangar failure during the fallback is a failure`() {
        val down = Fake({ status("api.modrinth.com", 404) }, { status("hangar.papermc.io", 502) })
        val e = assertFailsWith<HttpStatus> { UpdateChecker.releases(down) }
        assertEquals("Could not check for new versions (hangar.papermc.io answered 502). Check for them here: ${Release.DOWNLOAD_PAGE}",
            UpdateChecker.couldNotCheck(e))
        assertFailsWith<IOException> { UpdateChecker.releases(Fake({ status("api.modrinth.com", 404) }, { throw IOException("timeout") })) }
        val garbled = assertFailsWith<IllegalStateException> { UpdateChecker.releases(Fake({ status("api.modrinth.com", 404) }, { "[]" })) }
        assertEquals("Hangar sent no version list", garbled.message)
    }

    @Test
    fun `Hangar's version list`() {
        val release = Release.parseHangar(hangar)!!.first()
        assertEquals("1.2.0", release.version)
        assertEquals("release", release.type)
        assertEquals(java.time.Instant.parse("2026-11-30T20:53:28.133751Z"), release.published)
        assertEquals(listOf("paper", "spigot", "folia"), release.loaders)
        assertTrue("26.3" in release.gameVersions && "1.21.7" in release.gameVersions && "1.21.6" !in release.gameVersions)
        assertEquals(
            Release.RemoteFile(
                "https://hangarcdn.papermc.io/plugins/minoneer/mcMMO-GUI/versions/1.2.0/PAPER/mcMMO-GUI-1.2.0.jar", "mcMMO-GUI-1.2.0.jar",
                Release.Checksum.SHA_256, "23552c223ed6ed685cfd2a8a9755612bd1bb85f0057d8dfc3c1a05c3e8042699",
            ),
            release.file,
        )
        assertEquals("https://hangar.papermc.io/minoneer/mcMMO-GUI/versions/1.2.0", release.page)
        assertNull(Release.parseHangar("[]"))
        assertNull(Release.parseHangar("{\"message\": \"not found\"}"))
        assertEquals(emptyList(), Release.parseHangar("{\"result\": [{\"name\": \"1.3.0\"}]}"))
        // An external download is no file to verify
        val external = hangar.replace("\"downloadUrl\": \"https://hangarcdn.papermc.io/plugins/minoneer/mcMMO-GUI/versions/1.2.0/PAPER/mcMMO-GUI-1.2.0.jar\"", "\"downloadUrl\": null")
        assertNull(Release.parseHangar(external)!!.first().file)
    }

    @Test
    fun `Hangar's channels, platforms and missing Paper versions`() {
        val newest = { edit: (JsonObject) -> Unit ->
            val json = JsonParser.parseString(hangar).asJsonObject
            edit(json.getAsJsonArray("result")[0].asJsonObject)
            json.toString()
        }
        val original = Release.parseHangar(hangar)!!
        // A newer snapshot is no update
        val snapshot = Release.parseHangar(JsonParser.parseString(hangar).asJsonObject.also { json ->
            val result = json.getAsJsonArray("result")
            val copy = result[0].deepCopy().asJsonObject
            copy.addProperty("name", "1.3.0")
            copy.getAsJsonObject("channel").addProperty("name", "Snapshot")
            result.asList().add(0, copy)
        }.toString())!!
        assertEquals(listOf("1.3.0", "1.2.0", "1.1.0", "1.0.0"), snapshot.map { it.version })
        assertEquals("snapshot", snapshot.first().type)
        assertEquals("1.2.0", Updates("1.1.0", "26.3", "paper", snapshot).newest?.version)
        // Another platform changes nothing
        val velocity = Release.parseHangar(newest {
            it.getAsJsonObject("platformDependencies").add("VELOCITY", JsonParser.parseString("[\"3.4\"]"))
            it.getAsJsonObject("downloads").add("VELOCITY", JsonParser.parseString(
                "{\"fileInfo\": {\"name\": \"v.jar\", \"sha256Hash\": \"00\"}, \"downloadUrl\": \"https://hangarcdn.papermc.io/v.jar\"}"))
        })!!
        assertEquals(original, velocity)
        // No Paper versions listed: left out
        val noPaper = Release.parseHangar(newest { it.getAsJsonObject("platformDependencies").remove("PAPER") })!!
        assertEquals(listOf("1.1.0", "1.0.0"), noPaper.map { it.version })
    }

    @Test
    fun `Hangar's releases fit the server's Minecraft version`() {
        val releases = Release.parseHangar(hangar)!!
        assertEquals("1.2.0", Updates("1.1.0", "26.3", "paper", releases).newest?.version)
        assertEquals("1.2.0", Updates("1.0.0", "1.21.7", "paper", releases).newest?.version)
        // The same jar runs on Spigot
        assertEquals("1.2.0", Updates("1.1.0", "1.21.8", "spigot", releases).newest?.version)
        // Hangar lists Paper's versions only, from 1.21.7
        assertNull(Updates("1.1.0", "1.21.6", "spigot", releases).newest)
        assertNull(Updates("1.1.0", "26.4", "paper", releases).newest)
        assertNull(Updates("1.2.0", "26.3", "paper", releases).newest)
        // Hangar has no Folia flag per version: a Folia server runs a release that declares Folia, so any newer one counts
        assertEquals("1.2.0", Updates("1.1.0", "26.3", "folia", releases).newest?.version)
        assertNull(Updates("1.1.0", "26.4", "folia", releases).newest)
    }
}
