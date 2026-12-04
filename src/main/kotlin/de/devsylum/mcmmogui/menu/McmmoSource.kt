package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.commands.skills.SkillCommand
import com.gmail.nossr50.api.ExperienceAPI
import com.gmail.nossr50.api.SkillAPI
import com.gmail.nossr50.api.exceptions.McMMOPlayerNotFoundException
import com.gmail.nossr50.datatypes.player.McMMOPlayer
import com.gmail.nossr50.datatypes.player.PlayerProfile
import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import com.gmail.nossr50.datatypes.skills.SubSkillType
import com.gmail.nossr50.listeners.InteractionManager
import com.gmail.nossr50.locale.LocaleLoader
import com.gmail.nossr50.mcMMO
import com.gmail.nossr50.util.Permissions
import com.gmail.nossr50.util.commands.CommandUtils
import com.gmail.nossr50.util.player.UserManager
import com.gmail.nossr50.util.skills.RankUtils
import com.gmail.nossr50.util.skills.SkillTools
import de.devsylum.mcmmogui.McmmoVersion
import de.devsylum.mcmmogui.text.Guide
import de.devsylum.mcmmogui.text.Legacy
import de.devsylum.mcmmogui.text.Sprites
import de.devsylum.mcmmogui.text.Texts
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.entity.Player
import java.text.Collator
import java.util.Locale
import java.util.logging.Logger

/**
 * The only class that talks to mcMMO. Main thread, except [readRanks], [readPage] and [readProfile], which ask the
 * database and must run off it.
 *
 * Through mcMMO's API (ExperienceAPI, SkillAPI) where it covers the read. The rest has none: profiles read from the
 * database, leaderboards and places, skill and sub-skill names, ranks, stat lines, cooldowns and locale texts.
 */
class McmmoSource(private val logger: Logger, mcmmoVersion: String) {

    /** mcMMO before 2.3.000, which [name] and [xpToNext] work around. */
    private val before23 = !McmmoVersion.atLeast(mcmmoVersion, "2.3.000")

    private val tools: SkillTools get() = mcMMO.p.skillTools

    /** What [optional] has said it goes without, each once; before [keys], which uses it while it is set up. */
    private val broken = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Our pull requests' texts while mcMMO lacks them; null on 2.2. */
    private val upstream: UpstreamTexts? = UpstreamTexts.forMcmmo(mcmmoVersion, LocaleLoader::addColors)

    /** Which keys mcMMO has a text for, so that the pull requests' keys it lacks are never asked for ([mcmmoText]); null on 2.2. */
    private val keys: LocaleKeys? = upstream?.let {
        val generation = if (McmmoMembers.LOCALE_GENERATION.expectedIn(mcmmoVersion)) McmmoMembers.method(McmmoMembers.LOCALE_GENERATION) else null
        LocaleKeys(
            LocaleKeys.bundles(mcMMO::class.java.classLoader),
            // Where LocaleLoader reads it: the directory ends in a separator
            { java.nio.file.Paths.get(mcMMO.getLocalesDirectory() + LocaleKeys.OVERRIDE_FILE) },
            { generation?.invokeWithArguments() as Int? },
            { e -> if (broken.add(LOCALE_KEYS)) logger.warning("Could not read mcMMO's $LOCALE_KEYS, going without: $e") },
        ).also { keys ->
            // The override file as mcMMO read it: getCurrentLocale loads mcMMO's locale where nothing has yet
            optional(LOCALE_KEYS, Unit) {
                LocaleLoader.getCurrentLocale()
                keys.load()
            }
        }
    }

    private val icons: Icons
        get() = optional("anvil icons", Icons()) {
            Icons(
                repairAnvil = mcMMO.p.generalConfig.repairAnvilMaterial?.name,
                salvageAnvil = mcMMO.p.generalConfig.salvageAnvilMaterial?.name,
            )
        }

    /** Null until mcMMO has loaded the profile, which it does async on join. */
    fun profile(player: Player): McMMOPlayer? = UserManager.getPlayer(player)

    fun pendingLoad(): String = text("Profile.PendingLoad")

    fun words(): Words = Words.read { LocaleLoader.getString(it) }

    fun noConsole(): String = text("Commands.NoConsole")

    /** mcMMO's own answer to a name that is no skill. */
    fun invalidSkill(): String = text("Commands.Skill.Invalid")

    /** mcMMO's word for a player's name in its usage lines. */
    fun playerWord(): String = text("Commands.Usage.Player")

    /** mcMMO's "Proper usage is /[command] <[argument]>", in its own red. */
    fun usage(command: String, argument: String): Component =
        LegacyComponentSerializer.legacySection().deserialize(LocaleLoader.getString("Commands.Usage.1", command, "<$argument>"))

    /**
     * [player] and [mmo] are null for a player read from the database: then every skill and ability counts as theirs,
     * as /inspect lists an offline player's, and there are no stats or cooldown.
     */
    class Subject(val name: String, val profile: PlayerProfile, val player: Player?, val mmo: McMMOPlayer?) {
        /** mcMMO couldn't count this player's XP to the next level ([xpToNext]); not asked again for them. */
        internal var xpUnknown = false
    }

    fun own(player: Player, mmo: McMMOPlayer) = Subject(player.name, mmo.profile, player, mmo)

    fun overview(subject: Subject, ranks: Map<PrimarySkillType?, Int>?, player: String? = null): Overview {
        val skills = skills()
            .map { entry(subject, it, ranks) }
            .sortedWith(compareBy(COLLATOR) { it.name })
        // As InspectCommand sums it: online only the skills the player may use, offline all
        val power = subject.player?.let(ExperienceAPI::getPowerLevel) ?: McmmoSkills.nonChild.sumOf { subject.profile.getSkillLevel(it) }
        return Overview(
            power = power,
            powerRank = ranks?.get(null)?.takeIf { it > 0 },
            skills = skills,
            player = player,
        )
    }

    fun entry(subject: Subject, skill: PrimarySkillType, ranks: Map<PrimarySkillType?, Int>?): SkillEntry {
        val profile = subject.profile
        val child = McmmoSkills.isChild(skill)
        val cap = ExperienceAPI.getLevelCap(skill.name)
        val level = profile.getSkillLevel(skill)
        return SkillEntry(
            id = skill.name,
            name = name(skill),
            icon = icons.of(skill),
            level = level,
            xp = if (child) 0 else profile.getSkillXpLevel(skill),
            xpToNext = if (child || (cap in 1..level)) 0 else xpToNext(subject, skill),
            child = child,
            parents = if (child) tools.getChildSkillParents(skill).map { name(it) to profile.getSkillLevel(it) } else emptyList(),
            xpGain = text(if (child) "Commands.XPGain.Child" else "Commands.XPGain." + capitalized(skill)),
            enabled = subject.player?.hasPermission(Nodes.skill(skill)) ?: true,
            rank = if (child) null else ranks?.get(skill)?.takeIf { it > 0 },
        )
    }

    /** mcMMO's getXpToLevel; null when mcMMO 2.2 can't count it. */
    private fun xpToNext(subject: Subject, skill: PrimarySkillType): Int? {
        if (!before23) return subject.profile.getXpToLevel(skill)
        // Workaround for mcMMO 2.2 with Experience_Formula.Cumulative_Curve on: its getXpToLevel asks the online player
        // for the power level, and for anyone who isn't online it logs a warning and throws a NullPointerException
        // (2.3 counts the profile's levels instead). The screen then goes without the XP line, and mcMMO isn't asked
        // again for that player on this screen, so it warns once, not once per skill.
        if (subject.xpUnknown) return null
        return try {
            subject.profile.getXpToLevel(skill)
        } catch (_: NullPointerException) {
            subject.xpUnknown = true
            null
        }
    }

    fun name(skill: PrimarySkillType): String = Legacy.strip(
        // Workaround for mcMMO 2.2, whose getLocalizedSkillName reads the chat headers' name, in capitals (MINING):
        // the key 2.3's reads
        if (before23) LocaleLoader.getString("Overhaul.Name." + capitalized(skill))
        else upstream("Overhaul.Name." + capitalized(skill), tools.getLocalizedSkillName(skill)),
    )

    /** An ability's name, as the abilities list shows it. */
    fun name(sub: SubSkillType): String = Legacy.strip(upstream(sub.localeKeyRoot + NAME, sub.localeName)).trim()

    /**
     * As /mctop reads a skill: English, the locale's name, or the enum name; only the skills this mcMMO runs. On mcMMO
     * 2.2, matchSkill warns in the console for a name that is no skill, as in `/skills <player>`.
     */
    fun match(name: String): PrimarySkillType? =
        (PrimarySkillType.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: tools.matchSkill(name))
            ?.takeIf(::hasCommand)
            // A name the menus show that mcMMO doesn't have (UpstreamTexts)
            ?: upstream?.let { skills().firstOrNull { name(it).equals(name, ignoreCase = true) } }

    /** The skills this mcMMO runs here, in enum order. */
    fun skills(): List<PrimarySkillType> = PrimarySkillType.entries.filter(::hasCommand)

    fun page(subject: Subject, skill: PrimarySkillType, ranks: Map<PrimarySkillType?, Int>?, player: String? = null): SkillPage =
        SkillPage(
            skill = entry(subject, skill, ranks),
            abilities = abilities(subject, skill),
            abilitiesHeader = text("Effects.SubSkills.Overhaul"),
            statsHeader = text("Commands.Stats.Self.Overhaul"),
            stats = stats(subject, skill),
            cooldown = cooldown(subject, skill),
            guideSections = guideSections(skill).size,
            hiddenName = hiddenName(),
            player = player,
        )

    fun hiddenName(): String = LocaleLoader.getString("JSON.Hover.Mystery")
        .takeUnless(Legacy::missing)?.let { Legacy.strip(it).trim() }?.ifEmpty { null } ?: Screens.HIDDEN

    /** The selection /<skill> lists (TextComponentFactory.appendSubSkillTextComponents). */
    fun abilities(subject: Subject, skill: PrimarySkillType): List<Ability> {
        val player = subject.player
        val level = subject.profile.getSkillLevel(skill)
        fun enabled(sub: SubSkillType) = player == null || Permissions.isSubSkillEnabled(player, sub)
        val abilities = mutableListOf<Ability>()
        for (sub in SubSkillType.entries) {
            if (sub.parentSkill != skill || !enabled(sub) || InteractionManager.hasSubSkill(sub)) continue
            abilities += ability(sub, sub.localeName, sub.localeDescription, sub.numRanks, level) { RankUtils.getRankUnlockLevel(sub, it) }
        }
        // Sub-skills mcMMO built as classes (Acrobatics' Roll) are not in SubSkillType's list above
        for (sub in InteractionManager.getSubSkillList()) {
            if (sub.primarySkill != skill || !enabled(sub.subSkillType)) continue
            abilities += ability(sub.subSkillType, sub.niceName, sub.subSkillType.localeDescription, sub.numRanks, level) { RankUtils.getRankUnlockLevel(sub, it) }
        }
        return abilities
    }

    /**
     * The rank as RankUtils.getRank counts it, which needs the player online. [localeName] and [localeDescription] are
     * mcMMO's, read under [sub]'s keys (Roll's too, which reads them itself).
     */
    private fun ability(sub: SubSkillType, localeName: String, localeDescription: String, ranks: Int, level: Int, levelOf: (Int) -> Int): Ability {
        val name = Legacy.strip(upstream(sub.localeKeyRoot + NAME, localeName))
        val description = clean(upstream(sub.localeKeyRoot + DESCRIPTION, localeDescription))
        // No ranks: unlocked from the start, and the rank config has no unlock level to ask for
        if (ranks <= 0) return Ability(name, description, -1, 0, 0, null)
        val rank = (ranks downTo 1).firstOrNull { level >= levelOf(it) } ?: 0
        return Ability(
            name = name,
            description = description,
            rank = rank,
            maxRank = ranks,
            unlockLevel = levelOf(1),
            nextLevel = if (rank in 1 until ranks) levelOf(rank + 1) else null,
        )
    }

    private fun clean(text: String): String =
        if (Legacy.missing(text)) "" else text.split('\n').joinToString(" ") { Legacy.strip(it).trim() }.trim()

    /**
     * mcMMO computes a skill's stat lines only inside its skill command (the protected SkillCommand.statsDisplay), so
     * they are read from the command's executor by reflection.
     */
    fun stats(subject: Subject, skill: PrimarySkillType): List<String> {
        val player = subject.player ?: return emptyList()
        val mmo = subject.mmo ?: return emptyList()
        if (statsBroken) return emptyList()
        return try {
            val command = mcMMO.p.getCommand(skill.toString().lowercase(Locale.ENGLISH))?.executor as? SkillCommand
                ?: return emptyList()
            val level = mmo.getSkillLevel(skill).toFloat()
            val lucky = player.hasPermission(Nodes.lucky(skill))
            // What PerksUtils.handleActivationPerks checks: any of the longer super ability perks
            val endurance = Nodes.ENDURANCE.any(player::hasPermission)
            val members = Reflection.members ?: error("SkillCommand's members are missing: ${McmmoMembers.STAT_LINES}")
            members.mmoPlayer.set(command, mmo)
            members.permissionsCheck.invokeWithArguments(command, player)
            members.dataCalculations.invokeWithArguments(command, player, level)
            @Suppress("UNCHECKED_CAST")
            val lines = members.statsDisplay.invokeWithArguments(command, player, level, endurance, lucky) as List<String>
            val texts = upstream ?: return lines
            optional("locale for the pull requests' stat lines", lines) {
                texts.stats(LocaleLoader.getCurrentLocale(), capitalized(skill), lines, ::mcmmoText)
            }
        } catch (e: Exception) {
            statsBroken = true
            logger.warning("Could not read mcMMO's stat lines; skill pages go without them: $e")
            emptyList()
        } catch (e: LinkageError) {
            statsBroken = true
            logger.warning("Could not read mcMMO's stat lines; skill pages go without them: $e")
            emptyList()
        }
    }

    @Volatile
    private var statsBroken = false

    /** SkillCommand's protected members, from McmmoMembers (LinkageTest checks them in every release); null where one is missing. */
    private object Reflection {
        class Members(
            val mmoPlayer: java.lang.reflect.Field,
            val permissionsCheck: java.lang.invoke.MethodHandle,
            val dataCalculations: java.lang.invoke.MethodHandle,
            val statsDisplay: java.lang.invoke.MethodHandle,
        )

        val members: Members? = run {
            Members(
                McmmoMembers.field(McmmoMembers.COMMAND_PLAYER) ?: return@run null,
                McmmoMembers.method(McmmoMembers.PERMISSIONS_CHECK) ?: return@run null,
                McmmoMembers.method(McmmoMembers.DATA_CALCULATIONS) ?: return@run null,
                McmmoMembers.method(McmmoMembers.STATS_DISPLAY) ?: return@run null,
            )
        }
    }

    fun cooldown(subject: Subject, skill: PrimarySkillType): String? = optional("cooldowns", null) {
        cooldownLine(subject, skill)
    }

    private fun cooldownLine(subject: Subject, skill: PrimarySkillType): String? {
        val player = subject.player ?: return null
        val mmo = subject.mmo ?: return null
        val ability = tools.getSuperAbility(skill) ?: return null
        if (!ability.getPermissions(player) || !tools.isSuperAbilityUnlocked(skill, player)) return null
        val seconds = mmo.calculateTimeRemaining(ability)
        // The super ability's name is its sub-skill's (Mining.SubSkill.SuperBreaker.Name), as the abilities list shows it;
        // abilities mcMMO only reserves (Maces' and others') have none
        val localized = ability.localizedName
        val name = ability.subSkillTypeDefinition?.let { upstream(it.localeKeyRoot + NAME, localized) } ?: localized
        val line = if (seconds <= 0) text("Commands.Cooldowns.Row.Y", name)
        else text("Commands.Cooldowns.Row.N", name, seconds)
        return line.trim()
    }

    /**
     * As SkillGuideCommand reads them: up to the first missing one. Our pull request's guide, while mcMMO shows its
     * stock text for every section of it (UpstreamTexts.guide).
     */
    fun guideSections(skill: PrimarySkillType): List<String> {
        val ours = upstream?.let { texts ->
            optional("locale for the pull requests' guides", emptyMap()) {
                texts.guide(LocaleLoader.getCurrentLocale(), capitalized(skill), ::mcmmoText)
            }
        }.orEmpty()
        val sections = mutableListOf<String>()
        for (i in 0 until MAX_GUIDE_SECTIONS) {
            val key = "Guides." + capitalized(skill) + ".Section." + i
            val section = ours[key] ?: mcmmoText(key)
            if (section.startsWith("!")) break
            sections += section
        }
        return sections
    }

    fun guide(skill: PrimarySkillType): GuidePage? {
        val sections = guideSections(skill).ifEmpty { return null }
        return GuidePage(
            skillId = skill.name,
            title = Screens.guideTitle(name(skill)),
            blocks = sections.flatMap { Guide.blocks(it) },
        )
    }

    fun tabs(): List<Tab> = listOf(Tab(null, Screens.POWER_LEVEL, null, boardTitle(null))) + McmmoSkills.nonChild
        .filter(::hasCommand)
        .map { Tab(it.name, name(it), icons.of(it), boardTitle(it)) }
        .sortedWith(compareBy(COLLATOR) { it.label })

    fun boardTitle(skill: PrimarySkillType?): String = Screens.boardTitle(skill?.let(::name))

    fun mayRead(player: Player, skill: PrimarySkillType?): Boolean = skill == null || player.hasPermission(Nodes.mctop(skill))

    /**
     * Whether there is a next page is asked as a page of size one: MySQL and the flat file both count a page's offset
     * as (page - 1) × size.
     */
    fun readPage(skill: PrimarySkillType?, page: Int, size: Int): BoardPage {
        val db = mcMMO.getDatabaseManager()
        val rows = db.readLeaderboard(skill, page, size).map { it.playerName() to it.value() }
        val more = rows.size == size && db.readLeaderboard(skill, page * size + 1, 1).isNotEmpty()
        return BoardPage(rows, more)
    }

    data class BoardPage(val rows: List<Pair<String, Int>>, val hasNext: Boolean)

    /** The power level under null. */
    fun readRanks(name: String): Map<PrimarySkillType?, Int> = mcMMO.getDatabaseManager().readRank(name)

    /** [player] null: the viewer's own. */
    fun ranks(player: String?, places: Map<PrimarySkillType?, Int>): Ranks {
        val unranked = text("Commands.mcrank.Unranked")
        return Ranks(
            title = Screens.ranksTitle(player),
            lines = tabs().map { tab ->
                val place = places[tab.skillId?.let(PrimarySkillType::valueOf)]?.takeIf { it > 0 }?.let(Screens::place) ?: unranked
                tab.label + Screens.SEPARATOR + place
            },
        )
    }

    fun doesNotExist(): String = text("Commands.DoesNotExist")

    data class Lookup(val name: String, val decision: Peek.Decision, val online: McMMOPlayer?)

    /** As /inspect checks it; online means mcMMO has the player with their data loaded. */
    fun lookup(viewer: Player, typed: String): Lookup {
        val matched = matchedName(typed)
        val mmo = UserManager.getOfflinePlayer(matched)
        val target = mmo?.player
        val facts = Peek.Facts(
            inspect = mcMMO.p.getCommand(INSPECT)?.testPermissionSilent(viewer) == true,
            inspectFar = viewer.hasPermission(Nodes.INSPECT_FAR),
            inspectHidden = viewer.hasPermission(Nodes.INSPECT_HIDDEN),
            placeholder = isPlaceholder(matched),
            online = target != null,
            seen = target == null || viewer.canSee(target),
            near = target != null && isNear(viewer, target),
        )
        return Lookup(target?.name ?: matched, Peek.decide(facts), mmo)
    }

    fun refusalMessage(why: Peek.Refusal): Component = chat(
        when (why) {
            Peek.Refusal.NO_PERMISSION -> "mcMMO.NoPermission"
            Peek.Refusal.DOES_NOT_EXIST -> "Commands.DoesNotExist"
            Peek.Refusal.OFFLINE -> "Inspect.Offline"
            Peek.Refusal.TOO_FAR -> "Inspect.TooFar"
        },
    )

    fun notLoadedMessage(): Component = chat("Commands.NotLoaded")

    private fun chat(key: String): Component = LegacyComponentSerializer.legacySection().deserialize(LocaleLoader.getString(key))

    /** Not loaded when the database has none. */
    fun readProfile(name: String): PlayerProfile = mcMMO.getDatabaseManager().loadPlayerProfile(name)

    /** 0 once mcMMO no longer has [player]'s data (they left while the board loaded), which shows no own row. */
    fun ownValue(player: Player, skill: PrimarySkillType?): Int = try {
        if (skill == null) ExperienceAPI.getPowerLevel(player) else ExperienceAPI.getLevel(player, skill)
    } catch (_: McMMOPlayerNotFoundException) {
        0
    }

    /**
     * Whether mcMMO runs [skill] here: it gives the command of each skill it runs a SkillCommand, and skips the others,
     * whose command is still in its plugin.yml, and Bukkit then answers the plugin itself as the executor. So Maces on
     * Paper 26.x with mcMMO 2.2.040–2.2.049, which read 26.x as Minecraft 0.0.0, and Spears there from 2.2.049.
     */
    private fun hasCommand(skill: PrimarySkillType): Boolean {
        // Some releases (2.2.046–2.2.048) run a Spears command below 1.21.11 too, where no spear exists to level it with
        if (skill.name == "SPEARS" && org.bukkit.Material.getMaterial("IRON_SPEAR") == null) return false
        return mcMMO.p.getCommand(skill.toString().lowercase(Locale.ENGLISH))?.executor is SkillCommand
    }

    /** McmmoReleasesTest checks every key the menu reads in each mcMMO release: add a new key there too. */
    private fun text(key: String, vararg args: Any): String =
        Legacy.strip(if (args.isEmpty()) localized(key) else LocaleLoader.getString(key, *args)).trim()

    /** LocaleLoader.getString, or our pull request's text while mcMMO shows its stock one (UpstreamTexts). */
    private fun localized(key: String): String = upstream(key, LocaleLoader.getString(key))

    /**
     * LocaleLoader.getString for a key the pull requests' texts make the menus read, where mcMMO has a text for it; else
     * `!key!`, as LocaleLoader answers, without asking it, as it would warn in the console (LocaleKeys). On mcMMO 2.2,
     * and if LocaleKeys fails, LocaleLoader is asked.
     */
    private fun mcmmoText(key: String): String {
        val keys = keys ?: return LocaleLoader.getString(key)
        return keys.read(LocaleLoader.getCurrentLocale(), key) { LocaleLoader.getString(it) }
    }

    /** [current], mcMMO's text for [key], or ours in its place. */
    private fun upstream(key: String, current: String): String {
        val texts = upstream ?: return current
        return optional("locale for the pull requests' texts", current) { texts.apply(LocaleLoader.getCurrentLocale(), key, current) }
    }

    /** As StringUtils.getCapitalized writes a skill in mcMMO's locale keys. */
    private fun capitalized(skill: PrimarySkillType): String =
        skill.toString().lowercase(Locale.ENGLISH).replaceFirstChar { it.uppercaseChar() }

    /** Whether [player] may run mcMMO's command [name], as Bukkit would decide when they type it. */
    fun mayRun(player: Player, name: String): Boolean = mcMMO.p.getCommand(name)?.testPermissionSilent(player) == true

    fun matchedName(typed: String): String = optional("name matching", typed) { CommandUtils.getMatchedPlayerName(typed) }

    /** As Misc.isNear. */
    fun isNear(viewer: Player, other: Player): Boolean {
        if (viewer.world != other.world) return false
        val distance = optional("inspect distance", DEFAULT_INSPECT_DISTANCE) { mcMMO.p.generalConfig.inspectDistance }
        return viewer.location.distanceSquared(other.location) < distance * distance
    }

    /** mcMMO's name for players who lost theirs to someone else. */
    fun isPlaceholder(name: String): Boolean = PLACEHOLDER_NAMES.any { it.equals(name, ignoreCase = true) }


    /** For what only decorates a screen: [fallback] if a change in mcMMO broke [read], logged once per [what]. */
    private fun <T> optional(what: String, fallback: T, read: () -> T): T = try {
        read()
    } catch (e: Exception) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    } catch (e: LinkageError) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    }

    companion object {
        private const val INSPECT = "inspect"
        private const val MAX_GUIDE_SECTIONS = 10
        private const val LOCALE_KEYS = "locale keys"
        private const val NAME = ".Name"
        private const val DESCRIPTION = ".Description"
        private const val DEFAULT_INSPECT_DISTANCE = 30.0

        private val PLACEHOLDER_NAMES = listOf("_INVALID_OLD_USERNAME_", "_INVALID_OLD_USERNAME_'")

        internal val COLLATOR: Collator get() = Collator.getInstance(Texts.current.locale)
    }
}

/** mcMMO's skill lists, from its SkillAPI (enum names, in enum order). */
object McmmoSkills {
    val nonChild: List<PrimarySkillType> by lazy { SkillAPI.getNonChildSkills().map(PrimarySkillType::valueOf) }
    private val children: Set<PrimarySkillType> by lazy { SkillAPI.getChildSkills().mapTo(HashSet(), PrimarySkillType::valueOf) }

    fun isChild(skill: PrimarySkillType): Boolean = skill in children
}

/** mcMMO's documented permission nodes, stable where its Permissions class's methods are not. */
object Nodes {
    const val INSPECT_FAR = "mcmmo.commands.inspect.far"
    const val INSPECT_HIDDEN = "mcmmo.commands.inspect.hidden"
    const val MCRANK_OTHERS = "mcmmo.commands.mcrank.others"
    const val MCRANK_FAR = "mcmmo.commands.mcrank.others.far"

    /** PerksUtils.handleActivationPerks */
    val ENDURANCE = listOf("twelveseconds", "eightseconds", "fourseconds").map { "mcmmo.perks.activationtime.$it" }

    private fun id(skill: PrimarySkillType) = skill.toString().lowercase(Locale.ENGLISH)

    fun skill(skill: PrimarySkillType) = "mcmmo.skills." + id(skill)

    fun mctop(skill: PrimarySkillType) = "mcmmo.commands.mctop." + id(skill)

    fun lucky(skill: PrimarySkillType) = "mcmmo.perks.lucky." + id(skill)
}

/**
 * Repair and Salvage show the block their anvil is made of in mcMMO's config. Keyed by name, so a skill a later mcMMO
 * adds gets [DEFAULT] instead of breaking.
 */
class Icons(repairAnvil: String? = null, salvageAnvil: String? = null) {

    private val repair = drawable(repairAnvil) ?: REPAIR_DEFAULT
    private val salvage = drawable(salvageAnvil) ?: SALVAGE_DEFAULT

    private fun drawable(item: String?): String? = item?.lowercase()?.takeIf { Sprites.of(it) != null }

    fun of(skill: PrimarySkillType): String = of(skill.name)

    fun of(id: String): String = when (id) {
        "REPAIR" -> repair
        "SALVAGE" -> salvage
        else -> ITEMS[id] ?: DEFAULT
    }

    companion object {
        const val REPAIR_DEFAULT = "iron_block"
        const val SALVAGE_DEFAULT = "gold_block"
        const val DEFAULT = "experience_bottle"

        private val ITEMS = mapOf(
            "ACROBATICS" to "feather",
            "ALCHEMY" to "brewing_stand",
            "ARCHERY" to "bow",
            "AXES" to "iron_axe",
            "CROSSBOWS" to "crossbow",
            "EXCAVATION" to "iron_shovel",
            "FISHING" to "fishing_rod",
            "HERBALISM" to "wheat",
            "MACES" to "mace",
            "MINING" to "iron_pickaxe",
            "SMELTING" to "furnace",
            "SPEARS" to "iron_spear",
            "SWORDS" to "iron_sword",
            "TAMING" to "bone",
            "TRIDENTS" to "trident",
            "UNARMED" to "leather",
            "WOODCUTTING" to "copper_axe",
        )
    }
}
