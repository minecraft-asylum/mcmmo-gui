package de.devsylum.mcmmogui

import org.bukkit.plugin.Plugin
import org.bukkit.plugin.PluginManager
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class McmmoVersionTest {
    @Test
    fun `2_2_040 and newer`() {
        assertTrue(McmmoVersion.supported("2.2.040"))
        assertTrue(McmmoVersion.supported("2.2.054"))
        assertTrue(McmmoVersion.supported("2.3.000"))
        assertTrue(McmmoVersion.supported("2.3.002"))
        assertTrue(McmmoVersion.supported("2.4.001-SNAPSHOT"))
        assertFalse(McmmoVersion.supported("2.2.038"))
        assertFalse(McmmoVersion.supported("2.2.000-RC1"))
        assertFalse(McmmoVersion.supported("2.1.231"))
        // A version mcMMO doesn't write as numbers: not refused
        assertTrue(McmmoVersion.supported("dev"))
    }

    @Test
    fun `before 2_3_000, where McmmoSource names skills itself`() {
        assertFalse(McmmoVersion.atLeast("2.2.040", "2.3.000"))
        assertFalse(McmmoVersion.atLeast("2.2.054", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("2.3.000", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("2.3.002", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("2.10.000", "2.3.000"))
        assertTrue(McmmoVersion.atLeast("dev", "2.3.000"))
    }

    private fun plugins(mcmmo: Boolean?): PluginManager =
        Proxy.newProxyInstance(PluginManager::class.java.classLoader, arrayOf(PluginManager::class.java)) { _, method, args ->
            check(method.name == "getPlugin" && args[0] == "mcMMO") { "asked the plugin manager: ${method.name}" }
            mcmmo?.let { enabled ->
                Proxy.newProxyInstance(Plugin::class.java.classLoader, arrayOf(Plugin::class.java)) { _, asked, _ ->
                    check(asked.name == "isEnabled") { "asked mcMMO: ${asked.name}" }
                    enabled
                }
            }
        } as PluginManager

    @Test
    fun `mcMMO GUI starts only beside a running mcMMO`() {
        assertTrue(McmmoGuiPlugin.mcmmoRunning(plugins(mcmmo = true)))
        // mcMMO's own start failed: it is still listed, but off
        assertFalse(McmmoGuiPlugin.mcmmoRunning(plugins(mcmmo = false)))
        assertFalse(McmmoGuiPlugin.mcmmoRunning(plugins(mcmmo = null)))
    }
}
