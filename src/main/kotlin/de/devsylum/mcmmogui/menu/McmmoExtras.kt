package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.commands.XprateCommand
import com.gmail.nossr50.config.SoundConfig
import com.gmail.nossr50.config.experience.ExperienceConfig
import com.gmail.nossr50.config.treasure.FishingTreasureConfig
import com.gmail.nossr50.config.treasure.TreasureConfig
import com.gmail.nossr50.datatypes.player.McMMOPlayer
import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import com.gmail.nossr50.datatypes.skills.SubSkillType
import com.gmail.nossr50.datatypes.treasure.Rarity
import com.gmail.nossr50.datatypes.treasure.Treasure
import com.gmail.nossr50.locale.LocaleLoader
import com.gmail.nossr50.mcMMO
import com.gmail.nossr50.util.Permissions
import com.gmail.nossr50.util.random.ProbabilityUtil
import com.gmail.nossr50.util.skills.PerksUtils
import com.gmail.nossr50.util.skills.RankUtils
import com.gmail.nossr50.util.sounds.SoundType
import de.devsylum.mcmmogui.McmmoVersion
import de.devsylum.mcmmogui.text.Legacy
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import org.bukkit.Material
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.lang.reflect.Field
import java.util.logging.Logger
import kotlin.math.roundToInt

/**
 * McmmoSource's reads for the treasure views, Your settings and the boost lines. Main thread. mcMMO's public API has none of
 * it (no treasures, rates, perks or switches in com.gmail.nossr50.api), so these are mcMMO's internals, each read
 * the way mcMMO's own commands read it.
 */
class McmmoExtras(private val logger: Logger, mcmmoVersion: String, private val source: McmmoSource) {

    // First: every read below, startRate's included, logs through optional()
    private val broken = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** mcMMO 2.3.000+: the level-up sound switch, a quiet `/mmoxpbar disable`, per-skill rates and since when. */
    val from23 = McmmoVersion.atLeast(mcmmoVersion, "2.3.000")

    /** The fallback for normal: the global rate when the plugin started, should mcMMO's own not be readable. */
    private val startRate: Double = optional("XP rate", 1.0) { ExperienceConfig.getInstance().experienceGainsGlobalMultiplier }

    // ---------- Treasures ----------

    /** The views this player has on their own [skill] page, with mcMMO's name for each. */
    fun treasureLinks(player: Player, mmo: McMMOPlayer, skill: PrimarySkillType): List<Pair<TreasureKind, String>> =
        TreasureKind.of(skill.name).mapNotNull { kind -> treasures(player, mmo, kind)?.let { kind to it.name } }

    /** Null where it is hidden: off on the server, no permission, nothing configured. */
    fun treasures(player: Player, mmo: McMMOPlayer, kind: TreasureKind): TreasurePage? = optional("${kind.name.lowercase()} treasures", null) {
        val sub = SubSkillType.valueOf(kind.subSkill)
        // A skill the player may not use is greyed out on the overview; its page has no treasures either
        if (!player.hasPermission(Nodes.skill(PrimarySkillType.valueOf(kind.skillId)))) return@optional null
        if (!Permissions.isSubSkillEnabled(player, sub)) return@optional null
        val skill = PrimarySkillType.valueOf(kind.skillId)
        val level = mmo.getSkillLevel(skill)
        // The Lucky perk raises the static chances Shake, Archaeology and Hylian Luck roll; Treasure Hunter's rarity
        // rates are no such roll (FishingManager), so Fishing is shown as it is
        val lucky = Permissions.lucky(player, skill)
        when (kind) {
            TreasureKind.FISHING -> fishing(sub, mmo.fishingManager.lootTier, level)
            TreasureKind.SHAKE -> shake(sub, RankUtils.getRank(player, sub), level, lucky)
            TreasureKind.ARCHAEOLOGY -> byLevel(kind, sub, level, TreasureConfig.getInstance().excavationMap, null, lucky)
            TreasureKind.HYLIAN_LUCK -> byLevel(
                kind, sub, level, TreasureConfig.getInstance().hylianMap,
                // isSkillRNGSuccessful applies the Lucky perk the same way
                optional("Hylian Luck chance", null) { ProbabilityUtil.chanceOfSuccessPercentage(mmo, sub, lucky) * 100.0 }?.coerceAtMost(100.0),
                lucky,
            )
        }
    }

    /** For SelfCheck, without a player: every view at its last rank, at a level past every treasure's. */
    fun checkTreasures(): List<TreasurePage> = TreasureKind.entries.mapNotNull { kind ->
        val sub = SubSkillType.valueOf(kind.subSkill)
        val top = RankUtils.getHighestRank(sub)
        when (kind) {
            TreasureKind.FISHING -> fishing(sub, top, Int.MAX_VALUE)
            TreasureKind.SHAKE -> shake(sub, top, Int.MAX_VALUE, false)
            TreasureKind.ARCHAEOLOGY -> byLevel(kind, sub, Int.MAX_VALUE, TreasureConfig.getInstance().excavationMap, null, false)
            TreasureKind.HYLIAN_LUCK -> byLevel(kind, sub, Int.MAX_VALUE, TreasureConfig.getInstance().hylianMap, 10.0, false)
        }
    }

    private fun subName(sub: SubSkillType): String = Legacy.strip(sub.localeName).trim()

    /**
     * As FishingCommand reads its drop-rate line: getItemDropRate at the player's loot tier, so the two agree. Below
     * rank 1, rank 1. Items are copied from fishingRewards, whose stacks mcMMO changes after every catch.
     */
    private fun fishing(sub: SubSkillType, tier: Int, level: Int): TreasurePage? {
        if (!mcMMO.p.generalConfig.fishingDropsEnabled) return null
        val config = FishingTreasureConfig.getInstance()
        val max = RankUtils.getHighestRank(sub)
        val shown = tier.coerceIn(1, maxOf(1, max))
        val names = Extras.rarityNames(LocaleLoader.getString("Fishing.SubSkill.TreasureHunter.Stat.Extra"))
        val rows = Extras.RARITIES.mapIndexed { i, (rarity, _) ->
            val r = enumValueOf<Rarity>(rarity)
            val (name, colour) = names?.get(i) ?: (Extras.rarityFallback(i) to Extras.rarityColour(i))
            TreasureRow(text(name), colour, config.getItemDropRate(shown, r), config.fishingRewards[r].orEmpty().map { copy(it.drop) })
        }
        if (rows.all { it.items.isEmpty() }) return null
        return TreasurePage(
            kind = TreasureKind.FISHING,
            name = subName(sub),
            rank = shown,
            maxRank = max,
            level = level,
            nextLevel = if (shown < max) RankUtils.getRankUnlockLevel(sub, shown + 1) else null,
            chance = TreasureMath.total(rows.map { (it.rate ?: 0.0) to it.items.isNotEmpty() }),
            rows = rows,
            unlockLevel = if (tier < 1) RankUtils.getRankUnlockLevel(sub, 1) else null,
        )
    }

    /**
     * Shake's chance per mob reeled in follows its rank (FishingManager.getShakeChance), raised by the Lucky perk;
     * which item comes is TreasureMath.shake, over the whole list. A player's "INVENTORY" entry (mcMMO's BEDROCK
     * stand-in for stealing from their inventory) takes its share of the roll but is no item, so it is not shown.
     */
    private fun shake(sub: SubSkillType, rank: Int, level: Int, lucky: Boolean): TreasurePage? {
        val map = FishingTreasureConfig.getInstance().shakeMap
        val max = RankUtils.getHighestRank(sub)
        val shown = rank.coerceIn(1, maxOf(1, max))
        val rows = map.entries
            .filter { it.key.name != "UNKNOWN" }
            .sortedBy { it.key.name }
            .mapNotNull { (type, list) ->
                val shares = TreasureMath.shake(list.map { it.dropChance })
                val items = list.zip(shares)
                    .filterNot { (treasure, _) -> type == EntityType.PLAYER && treasure.drop.type == Material.BEDROCK }
                    .mapNotNull { (treasure, share) -> if (share > 0.0) copy(treasure.drop, share) else null }
                if (items.isEmpty()) null else TreasureRow(Component.translatable(type.translationKey), items = items)
            }
        if (rows.isEmpty()) return null
        return TreasurePage(
            kind = TreasureKind.SHAKE,
            name = subName(sub),
            rank = shown,
            maxRank = max,
            level = level,
            nextLevel = if (shown < max) RankUtils.getRankUnlockLevel(sub, shown + 1) else null,
            chance = TreasureMath.lucky(mcMMO.p.advancedConfig.getShakeChance(shown), lucky),
            rows = rows,
            unlockLevel = if (rank < 1) RankUtils.getRankUnlockLevel(sub, 1) else null,
        )
    }

    /**
     * Archaeology and Hylian Luck: TreasureMath.byLevel, blocks in mcMMO's key order. Hylian Luck can't trigger below
     * its rank 1 (HerbalismManager.canUseHylianLuck), so there it has no chance to show, only the level it comes at.
     * A row is named by one of its blocks (mcMMO expands Hylian Luck's Pots into every potted plant), the others listed
     * where there is room.
     */
    private fun byLevel(
        kind: TreasureKind, sub: SubSkillType, level: Int, map: Map<String, List<Treasure>>, chance: Double?, lucky: Boolean,
    ): TreasurePage? {
        val entries = map.entries.sortedBy { it.key }.associateTo(LinkedHashMap()) { (block, list) ->
            block to list.map { TreasureMath.Entry(it, it.dropLevel, it.dropChance) }
        }
        val gate = if (kind == TreasureKind.HYLIAN_LUCK) RankUtils.getRankUnlockLevel(sub, 1) else 0
        val levels = TreasureMath.byLevel(entries, level, gate, kind == TreasureKind.HYLIAN_LUCK, lucky) ?: return null
        val droppers = if (kind == TreasureKind.HYLIAN_LUCK) droppers("Hylian_Luck") else emptyMap()
        val rows = levels.groups.map { group ->
            val names = group.blocks.map(::blockName)
            val first = TreasureMath.shortest(group.blocks)
            val words = TreasureMath.sharedDroppers(group.items.map { (treasure, _) -> treasure.drop.type.name }, droppers)
            TreasureRow(
                names[first],
                items = group.items.map { (treasure, share) -> copy(treasure.drop, share) },
                others = names.filterIndexed { i, _ -> i != first },
                group = Extras.groupName(words),
            )
        }
        return TreasurePage(
            kind = kind,
            name = subName(sub),
            rank = 0,
            maxRank = 0,
            level = level,
            nextLevel = levels.nextLevel,
            chance = if (levels.unlockLevel != null && kind == TreasureKind.HYLIAN_LUCK) null else chance,
            rows = rows,
            unlockLevel = levels.unlockLevel,
        )
    }

    /**
     * Each treasure's Drops_From as the server's treasures.yml writes it, by material name: "Bushes", "Flowers",
     * "Pots" are the words mcMMO expands into blocks (TreasureConfig.registerHylianDrops), which the menu then names
     * a row by instead of one of its blocks. Read from the YAML mcMMO loaded, which TreasureConfig keeps no getter for.
     */
    private fun droppers(section: String): Map<String, List<String>> = optional("$section's Drops_From", emptyMap()) {
        val yaml = Reflection.loadedYaml?.get(TreasureConfig.getInstance()) as? org.bukkit.configuration.ConfigurationSection
            ?: return@optional emptyMap()
        val entries = yaml.getConfigurationSection(section) ?: return@optional emptyMap()
        val out = LinkedHashMap<String, MutableList<String>>()
        for (key in entries.getKeys(false)) {
            val material = Material.matchMaterial(key.substringBefore('|')) ?: continue
            val list = out.getOrPut(material.name) { mutableListOf() }
            for (word in entries.getStringList("$key.Drops_From")) if (word !in list) list += word
        }
        out
    }

    /** In the client's words; mcMMO's keys are material names written "Grass_Block". */
    private fun blockName(block: String): Component =
        Material.matchMaterial(block)?.let { Component.translatable(it.translationKey) } ?: text(block.replace('_', ' '))

    /**
     * Type, amount, custom name and a potion's kind only; the stack itself is never kept, shown or changed. A potion
     * is named and coloured as Minecraft does it from its base type and effects, which mcMMO sets on the stack's
     * PotionMeta from the config's PotionData.
     */
    private fun copy(stack: ItemStack, chance: Double? = null): TreasureItem {
        val type = stack.type
        val id = type.name.lowercase(java.util.Locale.ROOT)
        val meta = stack.itemMeta
        val name = meta?.takeIf { it.hasDisplayName() }?.let { @Suppress("DEPRECATION") Legacy.strip(it.displayName).trim() }
        val potion = (meta as? PotionMeta)?.takeIf { id in Potions.ITEMS }?.let { potion(type, it) }
        return TreasureItem(
            id, potion?.first ?: type.translationKey, maxOf(1, stack.amount), name?.ifEmpty { null }, chance, potion?.second,
        )
    }

    /** The potion's name key and colour; null where this server's API can't tell. */
    private fun potion(type: Material, meta: PotionMeta): Pair<String, Int>? = optional("potion data", null) {
        val base = meta.basePotionType
        val effects = (base?.potionEffects.orEmpty() + meta.customEffects).map { Potions.Effect(it.type.color.asRGB(), it.amplifier, it.hasParticles()) }
        val custom = if (meta.hasColor()) meta.color?.asRGB() else null
        // Bukkit deprecates PotionType's key for the registry's; it is the same name, in every release
        @Suppress("DEPRECATION") val key = base?.key?.key
        Potions.translationKey(type.translationKey, key) to Potions.color(custom, effects)
    }

    // ---------- Your settings ----------

    /**
     * Each switch hidden unless the player may run its command (as CommandRedirect decides "may run") and the server
     * has its feature on. /mcability's command permission also lets in holders of only its `.others` node, while the
     * player's own switch needs mcmmo.commands.mcability (McabilityCommand's hasSelfPermission), so that is asked too. The level-up sound and XP bars need mcMMO 2.3.000: its `/mmoxpbar disable` before that posts
     * a chat line per skill.
     */
    fun switches(player: Player, mmo: McMMOPlayer): Switches = optional("switches", Switches()) {
        val general = mcMMO.p.generalConfig
        Switches(
            abilities = if (general.abilitiesEnabled && source.mayRun(player, "mcability") && Permissions.mcability(player)) mmo.abilityUse else null,
            notifications = if (source.mayRun(player, "mcnotify")) mmo.useChatNotifications() else null,
            sound = if (from23 && general.levelUpSoundsEnabled && SoundConfig.getInstance().getIsEnabled(SoundType.LEVEL_UP) &&
                source.mayRun(player, "mclevelupsound")
            ) Gated.levelUpSounds(mmo) else null,
            xpBars = if (from23 && ExperienceConfig.getInstance().isExperienceBarsEnabled && source.mayRun(player, "mmoxpbar")) barsOn(mmo) else null,
            sneakOnly = general.abilitiesOnlyActivateWhenSneaking,
            reminder = mcMMO.p.advancedConfig.allowPlayerTips(),
        )
    }

    /** Off: every non-child skill's bar disabled, what `/mmoxpbar disable` leaves. Null when it can't be read. */
    private fun barsOn(mmo: McMMOPlayer): Boolean? = optional("XP bar state", null) {
        @Suppress("UNCHECKED_CAST")
        val disabled = Reflection.disabledBars?.get(mmo.experienceBarManager) as? Set<PrimarySkillType> ?: return@optional null
        TreasureMath.barsOn(disabled, McmmoSkills.nonChild)
    }

    /** Whether a skill page says abilities are off: while they are, on a skill with a super ability. */
    fun abilitiesOff(switches: Switches, skill: PrimarySkillType): Boolean =
        switches.abilities == false && optional("super abilities", false) { mcMMO.p.skillTools.getSuperAbility(skill) != null }

    fun blastMining(): String = optional("Blast Mining's name", "Blast Mining") { subName(SubSkillType.MINING_BLAST_MINING) }

    // ---------- Boosts ----------

    /**
     * /xprate per skill (getExperienceGainsMultiplier, 2.3.000+; before, the global rate), against the rate the
     * server started with (XprateCommand's ORIGINAL_XP_RATE, what /xprate compares against); an event only while
     * mcMMO says one runs (`/xprate <rate> false` changes the rate quietly). Since when: the global rate's time while
     * it differs, else the earliest of the per-skill rates', as `/xprate show` gives each. XP perks from
     * getXpPerkMultiplier where mcMMO has it, else as mcMMO's login message asks them.
     */
    fun boosts(player: Player, mmo: McMMOPlayer): Boosts = optional("boosts", Boosts()) {
        val skills = source.skills()
        val nonChild = skills.filterNot(McmmoSkills::isChild).sortedWith(compareBy(McmmoSource.COLLATOR) { source.name(it) })
        val experience = ExperienceConfig.getInstance()
        val normal = normal()
        val global = experience.experienceGainsGlobalMultiplier
        val rates = nonChild.associate { source.name(it) to (Gated.rate(experience, it) ?: global) }
        val set = if (global != normal) Gated.since(experience)
        else nonChild.filter { (Gated.rate(experience, it) ?: global) != normal }.mapNotNull { Gated.since(experience, it) }.filter { it > 0 }.minOrNull()
        val since = set?.takeIf { it > 0 }?.let { System.currentTimeMillis() - it }
        val perks = nonChild.mapNotNull { skill -> perk(player, mmo, skill)?.let { source.name(skill) to it } }.toMap()
        val cooldown = (100 - (PerksUtils.handleCooldownPerks(player, COOLDOWN_PROBE) * 100.0 / COOLDOWN_PROBE).roundToInt()).takeIf { it > 0 }
        Boosts(
            rates = rates,
            normal = normal,
            announced = optional("XP event", true) { mcMMO.p.isXPEventEnabled },
            since = since,
            perks = perks,
            luck = skills.filter { Permissions.lucky(player, it) }.map(source::name).sortedWith(McmmoSource.COLLATOR),
            cooldown = cooldown,
            endurance = PerksUtils.handleActivationPerks(player, 0, 0).takeIf { it > 0 },
            names = PerkNames(
                xp = word("Perks.XP.Name", "Experience"),
                lucky = word("Perks.Lucky.Name", "Luck"),
                cooldowns = word("Perks.Cooldowns.Name", "Fast Recovery"),
                activation = word("Perks.ActivationTime.Name", "Endurance"),
            ),
        )
    }

    /** For SelfCheck, without a player: the server's rates, with an event, perks and the other boosts made up. */
    fun checkBoosts(): Boosts {
        val nonChild = source.skills().filterNot(McmmoSkills::isChild).map(source::name)
        val normal = normal()
        val experience = ExperienceConfig.getInstance()
        val rates = source.skills().filterNot(McmmoSkills::isChild).associate { source.name(it) to (Gated.rate(experience, it) ?: experience.experienceGainsGlobalMultiplier) }
        return Boosts(
            rates = if (rates.values.any { it != normal }) rates else nonChild.associateWith { normal * 2 },
            normal = normal,
            since = 80 * 60_000L,
            perks = nonChild.associateWith { 1.5 },
            luck = nonChild.take(2),
            cooldown = 50,
            endurance = 4,
        )
    }

    /** No boost line on a skill at its level cap, which gains nothing. */
    fun capped(mmo: McMMOPlayer, skill: PrimarySkillType): Boolean = optional("level cap", false) { mmo.hasReachedLevelCap(skill) }

    private fun word(key: String, fallback: String): String =
        LocaleLoader.getString(key).takeUnless(Legacy::missing)?.let { Legacy.strip(it).trim() } ?: fallback

    private fun rounded(x: Double): Double = Math.round(x * 100) / 100.0

    /** Null where it can't be read without side effects: handleXpPerks prints debug lines in mcMMO's debug mode. */
    private fun perk(player: Player, mmo: McMMOPlayer, skill: PrimarySkillType): Double? = optional("XP perk", null) {
        Gated.xpPerk(player, skill) ?: if (mmo.isDebugMode) null else rounded(PerksUtils.handleXpPerks(player, 1f, skill).toDouble())
    }

    /** The rate /xprate compares against; the startup capture if mcMMO's can't be read. */
    fun normal(): Double = optional("normal XP rate", startRate) {
        val executor = mcMMO.p.getCommand("xprate")?.executor as? XprateCommand
        executor?.let { Reflection.originalXpRate?.getDouble(it) } ?: startRate
    }

    /** Members only some releases have: one handle each, looked up once, null where missing. LinkageTest checks the same list. */
    internal inner class GatedMembers {
        private fun handle(member: Member, gated: Boolean = true): MethodHandle? = if (gated && !from23) null else lookup(member)

        private val useLevelUpSounds = handle(LEVEL_UP_SOUNDS)
        private val multiplier = handle(SKILL_RATE)
        private val globalSet = handle(GLOBAL_RATE_SET)
        private val skillSet = handle(SKILL_RATE_SET)
        // In no release yet (mcMMO's master after 2.3.002), so asked whatever the version
        private val xpPerk = handle(XP_PERK, gated = false)

        fun levelUpSounds(mmo: McMMOPlayer): Boolean? = useLevelUpSounds?.invokeWithArguments(mmo) as Boolean?

        fun rate(config: ExperienceConfig, skill: PrimarySkillType): Double? = multiplier?.invokeWithArguments(config, skill) as Double?

        fun since(config: ExperienceConfig): Long? = globalSet?.invokeWithArguments(config) as Long?

        fun since(config: ExperienceConfig, skill: PrimarySkillType): Long? = skillSet?.invokeWithArguments(config, skill) as Long?

        fun xpPerk(player: Player, skill: PrimarySkillType): Double? = xpPerk?.invokeWithArguments(player, skill) as Double?
    }

    private val Gated = GatedMembers()

    /** Private fields mcMMO has no getter for, from [FIELDS]; LinkageTest checks them in every release linked against. */
    internal object Reflection {
        val disabledBars: Field? = field(DISABLED_BARS)
        val originalXpRate: Field? = field(ORIGINAL_XP_RATE)
        val loadedYaml: Field? = field(LOADED_YAML)
    }

    /** [fallback] if a change in mcMMO broke [read], logged once per [what]. */
    private fun <T> optional(what: String, fallback: T, read: () -> T): T = try {
        read()
    } catch (e: Exception) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    } catch (e: LinkageError) {
        if (broken.add(what)) logger.warning("Could not read mcMMO's $what, going without: $e")
        fallback
    }

    /** A method or field by its class file name and descriptor, as LinkageTest reads them. */
    internal data class Member(val owner: String, val name: String, val descriptor: String = "", val static: Boolean = false) {
        override fun toString() = "$owner.$name$descriptor"
    }

    companion object {
        /** handleCooldownPerks works in whole seconds: 12 divides by 2, 3 and 4 alike. */
        private const val COOLDOWN_PROBE = 12

        private const val EXPERIENCE = "com/gmail/nossr50/config/experience/ExperienceConfig"
        private const val SKILL = "Lcom/gmail/nossr50/datatypes/skills/PrimarySkillType;"

        internal val LEVEL_UP_SOUNDS = Member("com/gmail/nossr50/datatypes/player/McMMOPlayer", "useLevelUpSounds", "()Z")
        internal val SKILL_RATE = Member(EXPERIENCE, "getExperienceGainsMultiplier", "($SKILL)D")
        internal val GLOBAL_RATE_SET = Member(EXPERIENCE, "getExperienceGainsGlobalMultiplierSetMillis", "()J")
        internal val SKILL_RATE_SET = Member(EXPERIENCE, "getExperienceGainsSkillMultiplierSetMillis", "($SKILL)J")

        /** The handles behind `from23`: each there from mcMMO 2.3.000. */
        internal val GATED_MEMBERS = listOf(LEVEL_UP_SOUNDS, SKILL_RATE, GLOBAL_RATE_SET, SKILL_RATE_SET)

        /** PerksUtils.getXpPerkMultiplier: on mcMMO's master, in no release up to 2.3.002. */
        internal val XP_PERK = Member("com/gmail/nossr50/util/skills/PerksUtils", "getXpPerkMultiplier", "(Lorg/bukkit/entity/Player;${SKILL})D", static = true)

        internal val DISABLED_BARS = Member("com/gmail/nossr50/util/experience/ExperienceBarManager", "disabledBars")
        internal val ORIGINAL_XP_RATE = Member("com/gmail/nossr50/commands/XprateCommand", "ORIGINAL_XP_RATE")
        /** BukkitConfig's YamlConfiguration as loaded: the treasures' Drops_From words before mcMMO expands them. */
        internal val LOADED_YAML = Member("com/gmail/nossr50/config/BukkitConfig", "config")
        internal val FIELDS = listOf(DISABLED_BARS, ORIGINAL_XP_RATE, LOADED_YAML)

        private fun owner(member: Member, loader: ClassLoader): Class<*> = Class.forName(member.owner.replace('/', '.'), false, loader)

        /** The handle for [member] as [loader] has it, null where it is missing. */
        internal fun lookup(member: Member, loader: ClassLoader = McmmoExtras::class.java.classLoader): MethodHandle? = try {
            val owner = owner(member, loader)
            val type = MethodType.fromMethodDescriptorString(member.descriptor, loader)
            val lookup = MethodHandles.publicLookup()
            if (member.static) lookup.findStatic(owner, member.name, type) else lookup.findVirtual(owner, member.name, type)
        } catch (_: ReflectiveOperationException) {
            null
        } catch (_: LinkageError) {
            null
        } catch (_: RuntimeException) {
            null
        }

        /** The private field [member] names, made readable; null where it is missing. */
        internal fun field(member: Member, loader: ClassLoader = McmmoExtras::class.java.classLoader): Field? = try {
            owner(member, loader).getDeclaredField(member.name).apply { isAccessible = true }
        } catch (_: ReflectiveOperationException) {
            null
        } catch (_: LinkageError) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }
}
