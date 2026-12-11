package de.devsylum.mcmmogui.update

import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.ClickEvent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The update notices: the command that installs the update, no link to a page. */
class UpdateNoticeTest {

    private val english = Texts.load(Locale.US)
    private val german = Texts.load(Texts.parse("de_DE"))

    private fun version(v: String, games: String = "\"26.3\"") = """
        {"version_number": "$v", "version_type": "release", "date_published": "2027-01-10T12:00:00Z",
         "game_versions": [$games], "loaders": ["paper"],
         "files": [{"url": "https://cdn.modrinth.com/x/$v.jar", "filename": "mcMMO-GUI-$v.jar", "primary": true,
                    "hashes": {"sha512": "ab12"}}]}
    """

    private fun updates(current: String, vararg versions: String) =
        Updates(current, "26.3", "paper", Release.parseList("[" + versions.joinToString(",") + "]")!!)

    private fun plain(c: Component) = (c as TextComponent).content()

    @Test
    fun `the plugin's own command, which no other plugin's skills takes`() {
        assertEquals("/mcmmo-gui:skills update", UpdateChecker.updateCommand("mcMMO-GUI"))
    }

    @Test
    fun `the console - the version, the running one and the command, no link`() {
        val lines = UpdateChecker.announcements(english, updates("1.3.0", version("1.3.1")), null, "1.3.0")
        assertEquals(listOf("mcMMO GUI 1.3.1 is available (installed: 1.3.0). Run /skills update to install it on the next restart."), lines)
        val deutsch = UpdateChecker.announcements(german, updates("1.3.0", version("1.3.1")), null, "1.3.0")
        assertEquals(listOf("mcMMO GUI 1.3.1 ist verfügbar (installiert: 1.3.0). Mit /skills update installierst du es beim nächsten Neustart."), deutsch)
    }

    @Test
    fun `the console says each version once`() {
        val first = updates("1.3.0", version("1.3.1"))
        assertEquals(emptyList(), UpdateChecker.announcements(english, updates("1.3.0", version("1.3.1")), first, "1.3.0"))
        assertEquals(1, UpdateChecker.announcements(english, updates("1.3.0", version("1.3.2"), version("1.3.1")), first, "1.3.0").size)
        assertEquals(emptyList(), UpdateChecker.announcements(english, updates("1.3.1", version("1.3.1")), null, "1.3.1"))
    }

    @Test
    fun `a new major version - the same line`() {
        val lines = UpdateChecker.announcements(english, updates("1.3.0", version("2.0.0"), version("1.3.1")), null, "1.3.0")
        assertEquals(listOf("mcMMO GUI 2.0.0 is available (installed: 1.3.0). Run /skills update to install it on the next restart."), lines)
    }

    @Test
    fun `a newer release that doesn't run here - the console names the newest that does`() {
        val lines = UpdateChecker.announcements(english, updates("1.3.0", version("2.0.0", games = "\"26.4\""), version("1.3.1")), null, "1.3.0")
        assertEquals(listOf("mcMMO GUI 1.3.1 is available (installed: 1.3.0). Run /skills update to install it on the next restart."), lines)
        assertEquals(emptyList(), UpdateChecker.announcements(english, updates("1.3.1", version("2.0.0", games = "\"26.4\""), version("1.3.1")), null, "1.3.1"))
    }

    @Test
    fun `on join - clicking runs the plugin's own update command, and the hover says what that does`() {
        val release = updates("1.3.0", version("1.3.1")).newest!!
        val notice = UpdateChecker.availableNotice(english, release, "1.3.0", "/mcmmo-gui:skills update")
        assertEquals("mcMMO GUI 1.3.1 is available (installed: 1.3.0). Run /skills update to install it on the next restart.", plain(notice))
        val click = notice.clickEvent()!!
        assertEquals(ClickEvent.Action.RUN_COMMAND, click.action())
        assertEquals("/mcmmo-gui:skills update", (click.payload() as ClickEvent.Payload.Text).value())
        val hover = notice.hoverEvent()!!.value() as Component
        assertEquals("Download now, install on the next restart.", plain(hover))
        assertEquals(
            "Jetzt herunterladen, beim nächsten Neustart installieren.",
            plain(UpdateChecker.availableNotice(german, release, "1.3.0", "/mcmmo-gui:skills update").hoverEvent()!!.value() as Component),
        )
    }

    @Test
    fun `no bundled language links the page any more`() {
        for (name in Texts.BUNDLED) {
            val line = Texts.load(Texts.parse(name)).get("update.available", "1.3.1", "1.3.0", "https://example.org/page")
            assertFalse(line.contains("example.org"), "$name: $line")
            assertTrue(line.contains("/skills update"), "$name: $line")
            // The hover is filled in without arguments, so a placeholder would show as written
            val hover = Texts.load(Texts.parse(name)).get("update.click")
            assertFalse(hover.contains("{"), "$name: $hover")
        }
    }
}
