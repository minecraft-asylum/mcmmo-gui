package de.devsylum.mcmmogui.text

import java.util.Properties
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every mcMMO text the menus read, in the locales of the oldest mcMMO supported (2.2.040), the last 2.2 and the one
 * compiled against:
 * LocaleLoader falls back to en_US, so the key must be there, and no language may ask for a placeholder the menu
 * doesn't pass, or it shows as "{1}".
 */
class McmmoTextTest {

    /** "2.2.040" → its jar, from the test task. */
    private val jars: Map<String, String> = checkNotNull(System.getProperty("mcmmo.jars")) { "run by Gradle's test task" }
        .split(';').associate { it.substringBefore('=') to it.substringAfter('=') }

    private fun locales(jar: String): Map<String, Properties> = ZipFile(jar).use { zip ->
        zip.entries().asSequence()
            .filter { it.name.startsWith("com/gmail/nossr50/locale/locale_") && it.name.endsWith(".properties") }
            .associate { entry ->
                entry.name.substringAfterLast("locale_").removeSuffix(".properties") to
                    Properties().apply { zip.getInputStream(entry).reader(Charsets.UTF_8).use { load(it) } }
            }
    }

    /** Read elsewhere, by key: the skill pages, the frame's words, the size listener. */
    private val otherKeys = listOf(
        "Profile.PendingLoad", "Commands.NoConsole", "JSON.Hover.Mystery", "Effects.SubSkills.Overhaul", "Commands.Stats.Self.Overhaul",
        "Commands.Cooldowns.Row.Y", "Commands.Cooldowns.Row.N", "Commands.mcrank.Unranked", "Commands.NotLoaded", "Commands.XPGain.Child",
        "Overhaul.mcMMO.MmoInfo.Wiki", "JSON.Hover.Rank", "JSON.Hover.NextRank", "JSON.LevelRequirement",
        "Commands.Party.Invite.Accepted", "Commands.Party.PartyFull.InviteAccept",
    )

    private val placeholder = Regex("\\{(\\d+)")

    @Test
    fun `every linked mcMMO jar is there`() {
        assertEquals(3, jars.size, "$jars")
        assertTrue("2.2.040" in jars, "$jars")
    }

    @Test
    fun `every mcMMO text the menus use is in every linked version, with no placeholder the menu doesn't fill`() {
        val failures = mutableListOf<String>()
        for ((version, jar) in jars) {
            val locales = locales(jar)
            val english = checkNotNull(locales["en_US"]) { "$version has no en_US" }
            assertTrue(locales.size >= 20, "$version: ${locales.keys}")
            for (key in McmmoText.entries.map { it.key } + otherKeys) {
                if (english.getProperty(key) == null) failures += "$version: $key is missing"
            }
            for (text in McmmoText.entries) for ((language, properties) in locales) {
                val line = properties.getProperty(text.key) ?: continue
                val asked = placeholder.findAll(line).map { it.groupValues[1].toInt() }.toSet()
                if (asked.any { it >= text.args }) failures += "$version $language: ${text.key} asks for $asked, the menu passes ${text.args}"
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
