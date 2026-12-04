package de.devsylum.mcmmogui.menu

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.Locale
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** LocaleKeys against mcMMO 2.3.002's bundles (on the test classpath) and an override file as an admin writes it. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class LocaleKeysTest {

    private val dir: Path = createTempDirectory("locales")
    private val file: Path = dir.resolve(LocaleKeys.OVERRIDE_FILE)
    private var generation: Int? = 0
    private val keys = LocaleKeys(LocaleKeys.bundles(javaClass.classLoader), { file }, { generation })

    @AfterTest
    fun cleanUp() = dir.deleteRecursively()

    @Test
    fun `a key in mcMMO's bundle of the locale, or only in its English one`() {
        assertTrue(keys.has(Locale.GERMAN, "Overhaul.Name.Mining"))
        // mcMMO 2.3.002 has no German name for Maces: LocaleLoader falls back to its English, without a warning
        assertTrue(keys.has(Locale.GERMAN, "Overhaul.Name.Maces"))
        assertTrue(keys.has(Locale.US, "Overhaul.Name.Maces"))
        // A locale mcMMO has no bundle for: ResourceBundle falls back as LocaleLoader's does
        assertTrue(keys.has(Locale.of("xx"), "Overhaul.Name.Mining"))
    }

    @Test
    fun `a key mcMMO has nowhere`() {
        // A guide section mcMMO 2.3.002 lacks, and a stat line of a later mcMMO
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        assertFalse(keys.has(Locale.US, "Swords.SubSkill.Rupture.Stat.Later"))
    }

    @Test
    fun `a key only the admin's override has - asked, so their text wins`() {
        file.writeText("# mcMMO Locale Override File\nGuides.Maces.Section.9=&3Unser Server:\\n&eÄnderungen.\n")
        assertTrue(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.8"))
    }

    @Test
    fun `the override file is read again when mcMMO reloads its locale`() {
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        // Written, not reloaded: mcMMO still has the locale it read, and so does this
        file.writeText("Guides.Maces.Section.9=Neu\n")
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        generation = 1
        assertTrue(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        Files.delete(file)
        generation = 2
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
    }

    @Test
    fun `without the generation, the file's time and size`() {
        generation = null
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        file.writeText("Guides.Maces.Section.9=Neu\n")
        assertTrue(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        file.writeText("Guides.Maces.Section.8=Neu\n")
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000))
        assertFalse(keys.has(Locale.GERMAN, "Guides.Maces.Section.9"))
        assertTrue(keys.has(Locale.GERMAN, "Guides.Maces.Section.8"))
    }

    @Test
    fun `an override file mcMMO can't read counts as none`() {
        Files.write(file, byteArrayOf('A'.code.toByte(), '='.code.toByte(), 0xC3.toByte(), 0x28))
        assertFalse(keys.has(Locale.GERMAN, "A"))
        assertTrue(keys.has(Locale.GERMAN, "Overhaul.Name.Mining"))
    }
}
