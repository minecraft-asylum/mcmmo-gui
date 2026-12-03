package de.devsylum.mcmmogui.update

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.http.HttpClient
import java.nio.file.Files
import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DownloadTest {

    private val jar = "a jar's bytes".toByteArray()
    private lateinit var server: HttpServer
    private lateinit var folder: File
    private val http = HttpClient.newHttpClient()

    @BeforeTest
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val found = exchange.requestURI.path == "/mcMMO-GUI.jar"
            exchange.sendResponseHeaders(if (found) 200 else 404, if (found) jar.size.toLong() else -1)
            if (found) exchange.responseBody.write(jar)
            exchange.close()
        }
        server.start()
        folder = Files.createTempDirectory("update").toFile()
    }

    @AfterTest
    fun stop() {
        server.stop(0)
        folder.deleteRecursively()
    }

    private fun url(path: String) = "http://127.0.0.1:${server.address.port}/$path"

    private fun hash(algorithm: String) = HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(jar))

    @Test
    fun `a download that matches its SHA-256 or SHA-512 replaces the staged jar`() {
        val target = File(folder, "mcMMO-GUI.jar")
        for (algorithm in listOf("SHA-256", "SHA-512")) {
            target.writeText("old")
            UpdateChecker.download(http, "test", Release.File(url("mcMMO-GUI.jar"), "mcMMO-GUI.jar", algorithm, hash(algorithm).uppercase()), target)
            assertContentEquals(jar, target.readBytes())
        }
        assertEquals(listOf("mcMMO-GUI.jar"), folder.list()!!.toList())
    }

    @Test
    fun `a download that doesn't match is thrown away`() {
        val target = File(folder, "mcMMO-GUI.jar")
        target.writeText("old")
        // 1.2.0's SHA-256 on Hangar, which these bytes aren't
        val wrong = Release.File(url("mcMMO-GUI.jar"), "mcMMO-GUI.jar", "SHA-256", "23552c223ed6ed685cfd2a8a9755612bd1bb85f0057d8dfc3c1a05c3e8042699")
        val e = assertFailsWith<IllegalStateException> { UpdateChecker.download(http, "test", wrong, target) }
        assertEquals("the download doesn't match its SHA-256", e.message)
        val missing = Release.File(url("gone.jar"), "gone.jar", "SHA-256", hash("SHA-256"))
        assertEquals(404, assertFailsWith<HttpStatus> { UpdateChecker.download(http, "test", missing, target) }.status)
        assertEquals("old", target.readText())
        assertTrue(folder.list()!!.none { it.endsWith(".part") })
    }
}
