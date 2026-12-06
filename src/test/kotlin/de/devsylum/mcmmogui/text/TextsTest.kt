package de.devsylum.mcmmogui.text

import java.io.File
import java.util.Locale
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextsTest {

    @AfterTest
    fun english() {
        Texts.current = Texts.load(Locale.US)
    }

    private fun bundled(name: String): Properties = Properties().apply {
        checkNotNull(TextsTest::class.java.getResourceAsStream("/locales/locale_$name.properties")) { name }.reader(Charsets.UTF_8).use { load(it) }
    }

    private val placeholder = Regex("\\{\\d}")

    /** Tile names (menu.tile-name.<name>) are a language's own, not translations of English ones. */
    @Test
    fun `every bundled locale has every English text, with the same placeholders`() {
        val english = bundled("en_US")
        for (name in Texts.BUNDLED) {
            val locale = bundled(name)
            assertEquals(english.stringPropertyNames(), locale.stringPropertyNames().filterNot { it.startsWith("menu.tile-name.") }.toSet(), name)
            for (key in english.stringPropertyNames()) {
                val expected = placeholder.findAll(english.getProperty(key)).map { it.value }.toSet()
                assertEquals(expected, placeholder.findAll(locale.getProperty(key)).map { it.value }.toSet(), "$name $key")
            }
        }
    }

    @Test
    fun `English is the default, also for a language the plugin doesn't bundle`() {
        assertEquals("Page 3", Texts.load(Locale.US).get("menu.page", "3"))
        assertEquals("Page 3", Texts.load(Locale.of("eo")).get("menu.page", "3"))
        assertEquals("en_US", Texts.load(Locale.of("eo")).resolved)
    }

    @Test
    fun `mcMMO's locale codes find their bundle - de_DE the German one, pt_BR its own`() {
        assertEquals("Seite 3", Texts.load(Texts.parse("de_DE")).get("menu.page", "3"))
        assertEquals("Página 3", Texts.load(Texts.parse("pt_BR")).get("menu.page", "3"))
        assertEquals("de", Texts.load(Texts.parse("de_DE")).resolved)
        assertEquals("pt_BR", Texts.load(Texts.parse("pt_BR")).resolved)
        assertEquals(listOf("de_DE", "de"), Texts.candidates(Texts.parse("de_DE")))
        assertEquals(listOf("cy"), Texts.candidates(Texts.parse("cy")))
    }

    @Test
    fun `the server's override comes first, the rest stays the locale's`() {
        val file = File.createTempFile("override", ".properties").apply { deleteOnExit() }
        file.writeText("menu.page=S. {0}\n", Charsets.UTF_8)
        val texts = Texts.load(Locale.GERMANY, file)
        assertEquals("S. 3", texts.get("menu.page", "3"))
        assertEquals("Noch niemand.", texts.get("menu.nobody"))
    }

    @Test
    fun `apostrophes stay as written`() {
        assertEquals("Nobody is on page 4.", Texts.load(Locale.US).get("menu.nobody-on-page", "4"))
        assertTrue(Texts.load(Locale.FRANCE).get("menu.no-place", "Notch").startsWith("Notch n'a pas"))
    }

    @Test
    fun `numbers in the language's format`() {
        Texts.current = Texts.load(Locale.US)
        assertEquals("1,234,567", Format.number(1234567))
        Texts.current = Texts.load(Locale.GERMANY)
        assertEquals("1.234.567", Format.number(1234567))
    }
}
