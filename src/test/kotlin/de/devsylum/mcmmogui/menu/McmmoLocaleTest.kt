package de.devsylum.mcmmogui.menu

import java.nio.file.Path
import java.text.MessageFormat
import java.util.Collections
import java.util.Enumeration
import java.util.Locale
import java.util.ResourceBundle
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * How McmmoLocale puts UpstreamTexts and LocaleKeys together, against a LocaleLoader made of a map: which text the
 * menus get, and which keys LocaleLoader is asked for.
 */
class McmmoLocaleTest {

    /** What mcMMO has, overrides included: LocaleLoader's texts, and the keys LocaleKeys finds in its bundles. */
    private val mcmmo = mutableMapOf(
        "Commands.XPGain.Maces" to "Stock XP",
        "Commands.Cooldowns.Row.Y" to "{0} ready",
        "Maces.SubSkill.Crush.Name" to "Crush",
        "Maces.SubSkill.Crush.Stat" to "Crush Damage",
        "Guides.Maces.Section.0" to "Stock 0",
        "Guides.Maces.Section.1" to "Stock 1",
    )

    /** Every key LocaleLoader was asked for. */
    private val asked = mutableListOf<String>()

    private val getString: (String, Array<out Any>) -> String = { key, args ->
        asked += key
        val text = mcmmo[key] ?: "!$key!"
        // As LocaleLoader formats arguments: a text without placeholders comes back as it is
        if (args.isEmpty()) text else MessageFormat.format(text, *args)
    }

    private var locale: Locale = Locale.GERMAN
    private var localesAsked = 0

    private val ours = mapOf(
        "Commands.XPGain.Maces" to UpstreamTexts.Text("Stock XP", "Unser XP"),
        "Maces.SubSkill.Crush.Name" to UpstreamTexts.Text("Crush", "Zerschmettern"),
        "Maces.SubSkill.Crush.Stat" to UpstreamTexts.Text("Crush Damage", "Zerschmetterschaden"),
        // A stat line of a later mcMMO than the one running
        "Maces.SubSkill.Crush.Stat.Later" to UpstreamTexts.Text("Later Line", "Spätere Zeile"),
        "Guides.Maces.Section.0" to UpstreamTexts.Text("Stock 0", "Ours 0"),
        "Guides.Maces.Section.1" to UpstreamTexts.Text("Stock 1", "Ours 1"),
        // A section the pull request adds, which mcMMO has nowhere
        "Guides.Maces.Section.2" to UpstreamTexts.Text(null, "Ours 2"),
    )

    private val upstream = UpstreamTexts({ language -> if (language == "de") ours else emptyMap() }, { it })

    /** mcMMO's bundle as LocaleKeys sees it: the keys of [mcmmo]. */
    private val bundle = object : ResourceBundle() {
        override fun handleGetObject(key: String): Any? = mcmmo[key]
        override fun getKeys(): Enumeration<String> = Collections.enumeration(mcmmo.keys)
        override fun handleKeySet(): Set<String> = mcmmo.keys
    }

    private var overrideLooked = 0
    private var bundleBroken = false

    private val keys: ((Throwable) -> Unit) -> LocaleKeys? = { failed ->
        LocaleKeys(
            { if (bundleBroken) error("bundle broken") else bundle },
            { overrideLooked++; Path.of("/nonexistent/${LocaleKeys.OVERRIDE_FILE}") },
            { 0 },
            failed,
        )
    }

    private val warnings = mutableListOf<String>()
    private val logger = Logger.getAnonymousLogger().apply {
        useParentHandlers = false
        addHandler(object : Handler() {
            override fun publish(record: LogRecord) {
                warnings += record.message
            }

            override fun flush() {}
            override fun close() {}
        })
    }

    private fun texts(upstream: UpstreamTexts? = this.upstream, keys: ((Throwable) -> Unit) -> LocaleKeys? = this.keys) =
        McmmoLocale(upstream, keys, getString, { localesAsked++; locale }, logger)

    @Test
    fun `on enable, mcMMO's locale is loaded and the override file read`() {
        texts()
        assertEquals(1, localesAsked)
        assertEquals(1, overrideLooked)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `a text without arguments is ours while mcMMO shows its stock one, and an admin's wins`() {
        val texts = texts()
        assertEquals("Unser XP", texts.text("Commands.XPGain.Maces"))
        mcmmo["Commands.XPGain.Maces"] = "Admin XP"
        assertEquals("Admin XP", texts.text("Commands.XPGain.Maces"))
    }

    @Test
    fun `a language without a table of ours is mcMMO's`() {
        locale = Locale.of("nl")
        val texts = texts()
        assertEquals("Stock XP", texts.text("Commands.XPGain.Maces"))
        assertEquals("Crush", texts.named("Maces.SubSkill.Crush.Name", "Crush"))
        assertEquals(listOf("Stock 0", "Stock 1"), texts.guideSections("Maces"))
    }

    @Test
    fun `a text with arguments, and a raw one, are LocaleLoader's as they stand`() {
        val texts = texts()
        // Stock, and still not replaced: only a text read without arguments is
        assertEquals("Stock XP", texts.text("Commands.XPGain.Maces", 3))
        assertEquals("Stock XP", texts.raw("Commands.XPGain.Maces"))
        assertEquals("Crush ready", texts.raw("Commands.Cooldowns.Row.Y", "Crush"))
    }

    @Test
    fun `a name mcMMO's API gives is ours while it is stock`() {
        val texts = texts()
        assertEquals("Zerschmettern", texts.named("Maces.SubSkill.Crush.Name", "Crush"))
        assertEquals("Quetschen", texts.named("Maces.SubSkill.Crush.Name", "Quetschen"))
        // named takes mcMMO's text as given, without asking LocaleLoader
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `a guide is ours as a whole, and mcMMO's as soon as one section is not stock`() {
        val texts = texts()
        assertEquals(listOf("Ours 0", "Ours 1", "Ours 2"), texts.guideSections("Maces"))
        mcmmo["Guides.Maces.Section.1"] = "Admin 1"
        assertEquals(listOf("Stock 0", "Admin 1"), texts.guideSections("Maces"))
    }

    @Test
    fun `stat lines take our label where mcMMO's is stock`() {
        val texts = texts()
        val lines = listOf("§3Crush Damage: §a5", "§3Other: §a1")
        assertEquals(listOf("§3Zerschmetterschaden: §a5", "§3Other: §a1"), texts.stats("Maces", lines))
        mcmmo["Maces.SubSkill.Crush.Stat"] = "Admin Damage"
        assertEquals(lines, texts.stats("Maces", lines))
    }

    @Test
    fun `a key mcMMO has nowhere is never asked for, and the guide ends there`() {
        val texts = texts()
        texts.guideSections("Maces")
        mcmmo["Guides.Maces.Section.1"] = "Admin 1"
        texts.guideSections("Maces")
        texts.stats("Maces", listOf("§3Crush Damage: §a5"))
        assertTrue(asked.none { it == "Guides.Maces.Section.2" || it == "Guides.Maces.Section.3" }, "$asked")
        assertFalse("Maces.SubSkill.Crush.Stat.Later" in asked, "$asked")
        assertTrue("Guides.Maces.Section.1" in asked)
    }

    @Test
    fun `on mcMMO 2_2 every read is LocaleLoader's`() {
        val texts = texts(upstream = null, keys = { null })
        assertFalse(texts.showsOurs)
        assertEquals("Stock XP", texts.text("Commands.XPGain.Maces"))
        assertEquals("Crush", texts.named("Maces.SubSkill.Crush.Name", "Crush"))
        assertEquals(listOf("§3Crush Damage: §a5"), texts.stats("Maces", listOf("§3Crush Damage: §a5")))
        assertEquals(listOf("Stock 0", "Stock 1"), texts.guideSections("Maces"))
        // Without LocaleKeys, LocaleLoader is asked where the guide ends, as before 2.3
        assertTrue("Guides.Maces.Section.2" in asked)
        assertEquals(0, overrideLooked)
    }

    @Test
    fun `a broken table goes without ours, said once`() {
        val broken = UpstreamTexts({ error("table broken") }, { it })
        val texts = texts(upstream = broken)
        assertTrue(texts.showsOurs)
        repeat(2) {
            assertEquals("Stock XP", texts.text("Commands.XPGain.Maces"))
            assertEquals(listOf("Stock 0", "Stock 1"), texts.guideSections("Maces"))
        }
        assertEquals(2, warnings.size, "$warnings")
        assertTrue(warnings[0].startsWith("Could not read mcMMO's locale for the pull requests' texts, going without:"))
        assertTrue(warnings[1].startsWith("Could not read mcMMO's locale for the pull requests' guides, going without:"))
    }

    @Test
    fun `broken locale keys ask LocaleLoader, said once`() {
        bundleBroken = true
        val texts = texts()
        texts.guideSections("Maces")
        texts.guideSections("Maces")
        assertTrue("Guides.Maces.Section.2" in asked)
        assertEquals(1, warnings.count { it.startsWith("Could not read mcMMO's locale keys, going without:") }, "$warnings")
    }
}
