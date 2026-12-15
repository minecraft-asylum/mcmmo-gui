package de.devsylum.mcmmogui

import com.gmail.nossr50.locale.LocaleLoader
import de.devsylum.mcmmogui.menu.KeptSettings
import de.devsylum.mcmmogui.menu.McmmoExtras
import de.devsylum.mcmmogui.menu.McmmoSource
import de.devsylum.mcmmogui.menu.Palette
import de.devsylum.mcmmogui.menu.Screens
import de.devsylum.mcmmogui.menu.SkillMenu
import de.devsylum.mcmmogui.platform.Features
import de.devsylum.mcmmogui.platform.Platform
import de.devsylum.mcmmogui.text.McmmoText
import de.devsylum.mcmmogui.text.Texts
import de.devsylum.mcmmogui.update.UpdateChecker
import io.github.kraftlin.config.ConfigException
import org.bstats.bukkit.Metrics
import org.bstats.charts.SimplePie
import org.bukkit.plugin.PluginManager
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.util.Locale

class McmmoGuiPlugin : JavaPlugin() {

    lateinit var platform: Platform
        private set
    lateinit var source: McmmoSource
        private set
    lateinit var extras: McmmoExtras
        private set
    lateinit var command: MenuCommand
        private set
    var redirecting = false
        private set
    private lateinit var kept: KeptSettings

    override fun onEnable() {
        // Before anything touches mcMMO's classes: they can no longer be loaded once it is off
        if (!mcmmoRunning(server.pluginManager)) {
            logger.severe("mcMMO is not running (see its errors above), and mcMMO GUI needs it. Disabling.")
            server.pluginManager.disablePlugin(this)
            return
        }
        platform = Platform.detect(logger) ?: run {
            logger.severe("This server has no dialogs: mcMMO GUI needs Paper 1.21.7+ or Spigot 1.21.6+. Disabling.")
            server.pluginManager.disablePlugin(this)
            return
        }
        val config = try {
            Config(dataFolder.toPath().resolve("config.yml"), logger)
        } catch (e: ConfigException) {
            logger.severe("${e.message} Disabling.")
            server.pluginManager.disablePlugin(this)
            return
        }
        try {
            config.saveDefaults()
        } catch (e: ConfigException) {
            // The settings were read and the missing ones have their defaults; only writing them into the file failed
            logger.warning("${e.message} Running with the defaults for the settings config.yml lacks.")
        }

        Texts.current = loadTexts(config.locale)
        Screens.features = Features.ofServer()
        Palette.configured = config.palette(logger::warning)
        val mcmmo = server.pluginManager.getPlugin("mcMMO")?.description?.version ?: "?"
        if (!McmmoVersion.supported(mcmmo)) {
            logger.warning("mcMMO $mcmmo is older than ${McmmoVersion.MINIMUM}, which mcMMO GUI needs; some screens may not open.")
        }
        // Folia runs the Paper platform: Paper's dialogs, Folia's schedulers, which Paper has too
        val software = if (Platform.folia()) "Folia" else platform.name
        logger.info(
            "$software ${UpdateChecker.minecraftVersion(server.bukkitVersion)}, mcMMO $mcmmo, texts: ${Texts.current.resolved}" +
                (if (Screens.features.objects) "" else ", without icons and heads (Minecraft 1.21.9+ draws them)"),
        )

        source = McmmoSource(logger, mcmmo)
        // McmmoLocale is the one reader of mcMMO's locale: no arguments through LocaleLoader's one-argument overload,
        // and our pull requests' texts where they apply
        McmmoText.lookup = { key, args -> source.locale.text(key, *args) }
        extras = McmmoExtras(logger, mcmmo, source)
        val tasks = platform.tasks(this)
        kept = KeptSettings(this, tasks, source, extras)
        server.pluginManager.registerEvents(kept, this)
        kept.start()
        redirecting = config.redirectMcmmoCommands
        val menu = SkillMenu(
            this, source, extras, platform, tasks, icons = config.icons, partyScreens = config.party, redirecting = redirecting,
            switching = kept::switching, switched = kept::chosen,
        )
        server.pluginManager.registerEvents(menu, this)
        menu.party?.let { server.pluginManager.registerEvents(it, this) }
        platform.listenClicks(this, menu::onClick)
        if (redirecting) server.pluginManager.registerEvents(CommandRedirect(tasks, menu, source, extras), this)
        if (config.fixPartySizeCounting) server.pluginManager.registerEvents(PartySizeListener(source.locale), this)

        val updates = UpdateChecker(this, platform, tasks, file, config.autoUpdate, config.autoUpdateDelay)
        command = MenuCommand(menu, source, extras, platform, updates)
        val own = checkNotNull(getCommand(MenuCommand.NAME)) { "plugin.yml has no /${MenuCommand.NAME}" }
        own.setExecutor(command)
        own.tabCompleter = command
        own.description = Texts.current.get("command.description")
        // Bukkit leaves a name to the plugin that registered it as its own command first
        val names = listOf(own.name) + declaredAliases()
        val taken = names.filter { server.getPluginCommand(it) !== own }
        if (taken.isNotEmpty()) {
            val open = (names - taken.toSet()).map { "/$it" } + "/${name.lowercase(Locale.ROOT)}:${own.name}"
            logger.info("Another plugin has /${taken.joinToString(", /")}; ${open.joinToString(", ")} open the menu.")
        }

        // /skills update asks Modrinth either way
        if (config.checkUpdates) updates.start()
        metrics(mcmmo)
    }

    override fun onDisable() {
        if (::kept.isInitialized) kept.saveAll()
    }

    /** As plugin.yml lists them: Bukkit drops an alias another plugin has from the command's own list. */
    private fun declaredAliases(): List<String> = when (val aliases = description.commands[MenuCommand.NAME]?.get("aliases")) {
        is List<*> -> aliases.map { it.toString().lowercase(Locale.ROOT) }
        is String -> listOf(aliases.lowercase(Locale.ROOT))
        else -> emptyList()
    }

    /** [setting]: config.yml's `locale`. */
    private fun loadTexts(setting: String): Texts {
        val locale = if (setting.isBlank() || setting.trim().equals("auto", ignoreCase = true)) {
            runCatching { LocaleLoader.getCurrentLocale() }.getOrNull() ?: Locale.US
        } else Texts.parse(setting)
        return Texts.load(locale, File(dataFolder, Texts.OVERRIDE))
    }

    private fun metrics(mcmmo: String) {
        val metrics = Metrics(this, BSTATS_ID)
        metrics.addCustomChart(SimplePie("language") { Texts.current.resolved })
        metrics.addCustomChart(SimplePie("mcmmo_version") { mcmmo })
    }

    companion object {
        const val BSTATS_ID = 35736

        /** mcMMO turns itself off when its own start fails, and Bukkit still enables the plugins that depend on it. */
        fun mcmmoRunning(plugins: PluginManager): Boolean = plugins.getPlugin("mcMMO")?.isEnabled == true
    }
}

/**
 * From 2.2.040 on, everything mcMMO GUI calls in mcMMO is there (LinkageTest): leaderboard rows got their accessors in
 * 2.2.040. Peek follows 2.3's /inspect, which is stricter than 2.2's.
 */
object McmmoVersion {
    const val MINIMUM = "2.2.040"

    fun supported(version: String): Boolean = atLeast(version, MINIMUM)

    /** A version mcMMO doesn't write as numbers counts as new enough. */
    fun atLeast(version: String, minimum: String): Boolean {
        val numbers = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)").find(version)?.groupValues?.drop(1)?.map { it.toInt() } ?: return true
        val floor = minimum.split('.').map { it.toInt() }
        for (i in 0 until 3) if (numbers[i] != floor[i]) return numbers[i] > floor[i]
        return true
    }
}
