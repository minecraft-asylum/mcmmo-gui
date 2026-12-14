package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.Palette
import io.github.kraftlin.config.ConfigException
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import java.nio.file.Files
import java.time.Duration
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfigTest {

    private val dir = Files.createTempDirectory("mcmmo-gui-config")
    private val file = dir.resolve("config.yml")
    private val warnings = mutableListOf<String>()
    private val logger = Logger.getAnonymousLogger().apply {
        useParentHandlers = false
        addHandler(object : Handler() {
            override fun publish(record: LogRecord) { warnings += record.message }
            override fun flush() {}
            override fun close() {}
        })
    }

    @AfterTest
    fun cleanUp() {
        dir.toFile().deleteRecursively()
    }

    /** The plugin's start: read, then the missing settings written. */
    private fun started(): Config = Config(file, logger).apply { saveDefaults() }

    private fun restarted(): Config = Config(file, logger)

    /** Every setting the plugin has, by its path in the file. */
    private val paths = listOf(
        "locale", "redirect-mcmmo-commands", "party", "fix-party-size-counting", "icons",
        "colors.text", "colors.highlight", "colors.link", "colors.soft", "colors.spotlight", "colors.numbers",
        "updates.check", "updates.auto-update", "updates.auto-update-delay",
    )

    /** The line of [path]'s key, by its indentation under its section. */
    private fun keyLine(lines: List<String>, path: String): Int {
        val parts = path.split('.')
        var from = 0
        for ((depth, part) in parts.withIndex()) {
            val indent = "  ".repeat(depth)
            from = (from until lines.size).firstOrNull { lines[it].startsWith("$indent$part:") }
                ?: throw AssertionError("no $path in\n${lines.joinToString("\n")}")
        }
        return from
    }

    private fun assertCommented(text: String, paths: List<String>) {
        val lines = text.lines()
        for (path in paths) {
            val line = keyLine(lines, path)
            assertTrue(line > 0 && lines[line - 1].trim().startsWith("#"), "$path has no comment above it:\n$text")
        }
    }

    private fun assertDefaults(config: Config) {
        assertEquals("auto", config.locale)
        assertTrue(config.redirectMcmmoCommands)
        assertTrue(config.party)
        assertTrue(config.fixPartySizeCounting)
        assertTrue(config.icons)
        assertTrue(config.checkUpdates)
        assertFalse(config.autoUpdate)
        assertEquals(Duration.ofDays(3), config.autoUpdateDelay)
        assertEquals(Palette.DEFAULT, config.palette { throw AssertionError(it) })
    }

    @Test
    fun `a fresh install gets every setting with its default and a comment`() {
        assertDefaults(started())
        val text = file.readText()
        assertCommented(text, paths)
        // The colours as config.yml names them, the hex one in quotes
        assertTrue(Regex("""^ {2}link: (['"])#8FD8F0\1$""", RegexOption.MULTILINE).containsMatchIn(text), text)
        assertDefaults(restarted())
        assertEquals(emptyList(), warnings)
    }

    @Test
    fun `a 1_3_2 config keeps the admin's values and comments and gains the new settings with comments`() {
        val old = javaClass.classLoader.getResource("config-1.3.2.yml")!!.readText()
            .replace("locale: auto", "locale: de # ours")
            .replace("icons: true", "# Admin: no icons until the resource pack is updated\nicons: false")
            .replace("auto-update: false", "auto-update: true")
            .replace("auto-update-delay: 3d", "auto-update-delay: 12h")
        file.writeText(old)

        val config = started()
        assertEquals("de", config.locale)
        assertFalse(config.icons)
        assertTrue(config.autoUpdate)
        assertEquals(Duration.ofHours(12), config.autoUpdateDelay)
        assertTrue(config.redirectMcmmoCommands && config.party && config.fixPartySizeCounting && config.checkUpdates)
        assertEquals(Palette.DEFAULT, config.palette { throw AssertionError(it) })

        val text = file.readText()
        // Every line of the old file is still there: values, the admin's comments, the old explanations
        val kept = old.lines().filter { it.isNotBlank() }
        assertEquals(emptyList(), kept.filter { it !in text.lines() }, text)
        assertCommented(text, paths)
        assertEquals(emptyList(), warnings)

        // A second start changes nothing
        started()
        assertEquals(text, file.readText())
    }

    @Test
    fun `colours - an unquoted #RRGGBB, which YAML reads as a comment, is said and keeps the default`() {
        file.writeText("colors:\n  text: #3B2A1A\n  highlight: \"#9A2A1A\"\n  link: dark_blue\n  soft: beige\n")
        val palette = started().palette(warnings::add)
        assertEquals(Palette.DEFAULT.copy(highlight = TextColor.color(0x9A2A1A), link = NamedTextColor.DARK_BLUE), palette)
        assertEquals(2, warnings.size, warnings.toString())
        assertTrue(warnings[0].startsWith("colors.text: ") && "needs quotes" in warnings[0], warnings.toString())
        assertTrue(warnings[1].startsWith("colors.soft: \"beige\"") && warnings[1].endsWith("using gray"), warnings.toString())
        // The ones the file lacked are added
        assertCommented(file.readText(), listOf("colors.spotlight", "colors.numbers"))
    }

    @Test
    fun `a duration that isn't one keeps 3 days and says so`() {
        file.writeText("updates:\n  auto-update-delay: soon\n")
        assertEquals(Duration.ofDays(3), started().autoUpdateDelay)
        assertTrue(warnings.single().contains("auto-update-delay"), warnings.toString())
    }

    @Test
    fun `a file that isn't YAML is left alone`() {
        val broken = "locale: de\nicons: [\n"
        file.writeText(broken)
        assertFailsWith<ConfigException> { started() }
        assertEquals(broken, file.readText())
    }

    @Test
    fun `a 1_3_2 file that can't be written keeps its values and reads the new settings' defaults`() {
        val old = javaClass.classLoader.getResource("config-1.3.2.yml")!!.readText().replace("locale: auto", "locale: de")
        file.writeText(old)
        assertTrue(file.toFile().setWritable(false), "this test needs a file it can make read-only")
        try {
            val config = Config(file, logger)
            assertFailsWith<ConfigException> { config.saveDefaults() }
            assertEquals("de", config.locale)
            assertTrue(config.party)
            assertTrue(config.fixPartySizeCounting)
            assertEquals(Palette.DEFAULT, config.palette { throw AssertionError(it) })
            assertEquals(old, file.readText())
        } finally {
            file.toFile().setWritable(true)
        }
    }

    @Test
    fun `a complete file that can't be written starts without a word`() {
        started()
        val complete = file.readText()
        assertTrue(file.toFile().setWritable(false), "this test needs a file it can make read-only")
        try {
            warnings.clear()
            started()
            assertEquals(complete, file.readText())
            assertEquals(emptyList(), warnings)
        } finally {
            file.toFile().setWritable(true)
        }
    }
}
