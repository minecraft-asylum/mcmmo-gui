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
import com.gmail.nossr50.util.experience.ExperienceBarManager
import com.gmail.nossr50.util.random.ProbabilityUtil
import com.gmail.nossr50.util.skills.PerksUtils
import com.gmail.nossr50.util.skills.RankUtils
import com.gmail.nossr50.util.sounds.SoundType
import de.devsylum.mcmmogui.McmmoVersion
import de.devsylum.mcmmogui.text.Legacy
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.JoinConfiguration
import org.bukkit.Material
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.lang.reflect.Field
import java.util.logging.Logger
import kotlin.math.roundToInt

/**
 * McmmoSource's reads for the treasure views, Your settings and Boosts. Main thread. mcMMO's public API has none of
 * it (no treasures, rates, perks or switches in com.gmail.nossr50.api), so these are mcMMO's internals, each read
 * the way mcMMO's own commands read it.
 */
class McmmoExtras(private val logger: Logger, mcmmoVersion: String, private val source: McmmoSource) {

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
        val level = mmo.getSkillLevel(PrimarySkillType.valueOf(kind.skillId))
        when (kind) {
            TreasureKind.FISHING -> fishing(sub, mmo.fishingManager.lootTier, level)
            TreasureKind.SHAKE -> shake(sub, RankUtils.getRank(player, sub), level)
            TreasureKind.ARCHAEOLOGY -> byLevel(kind, sub, level, TreasureConfig.getInstance().excavationMap, null)
            TreasureKind.HYLIAN_LUCK -> byLevel(
                kind, sub, level, TreasureConfig.getInstance().hylianMap,
                optional("Hylian Luck chance", null) { ProbabilityUtil.chanceOfSuccessPercentage(mmo, sub, false) * 100.0 },
            )
        }
    }

    /** For SelfCheck, without a player: every view at its last rank, at a level past every treasure's. */
    fun checkTreasures(): List<TreasurePage> = TreasureKind.entries.mapNotNull { kind ->
        val sub = SubSkillType.valueOf(kind.subSkill)
        val top = RankUtils.getHighestRank(sub)
        when (kind) {
            TreasureKind.FISHING -> fishing(sub, top, Int.MAX_VALUE)
            TreasureKind.SHAKE -> shake(sub, top, Int.MAX_VALUE)
            TreasureKind.ARCHAEOLOGY -> byLevel(kind, sub, Int.MAX_VALUE, TreasureConfig.getInstance().excavationMap, null)
            TreasureKind.HYLIAN_LUCK -> byLevel(kind, sub, Int.MAX_VALUE, TreasureConfig.getInstance().hylianMap, 10.0)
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
            chance = rows.filter { it.items.isNotEmpty() }.sumOf { it.rate ?: 0.0 },
            rows = rows,
            unlockLevel = if (tier < 1) RankUtils.getRankUnlockLevel(sub, 1) else null,
        )
    }

    /**
     * Shake's chance per mob reeled in follows its rank (FishingManager.getShakeChance); which item comes is each
     * one's Drop_Chance, walked in config order (Fishing.chooseDrop), so a list adding up past 100 cuts the last ones
     * short. A player's "INVENTORY" entry (mcMMO's BEDROCK stand-in for stealing from their inventory) is no item.
     */
    private fun shake(sub: SubSkillType, rank: Int, level: Int): TreasurePage? {
        val map = FishingTreasureConfig.getInstance().shakeMap
        val max = RankUtils.getHighestRank(sub)
        val shown = rank.coerceIn(1, maxOf(1, max))
        val rows = map.entries
            .filter { it.key.name != "UNKNOWN" }
            .sortedBy { it.key.name }
            .mapNotNull { (type, list) ->
                var left = 100.0
                val items = list.filterNot { type == EntityType.PLAYER && it.drop.type == Material.BEDROCK }.mapNotNull { treasure ->
                    val chance = treasure.dropChance.coerceIn(0.0, left)
                    left -= chance
                    if (chance > 0.0) copy(treasure.drop, chance) else null
                }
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
            chance = mcMMO.p.advancedConfig.getShakeChance(shown),
            rows = rows,
            unlockLevel = if (rank < 1) RankUtils.getRankUnlockLevel(sub, 1) else null,
        )
    }

    /**
     * Archaeology and Hylian Luck: each treasure has a level of its own (Level_Requirement), and is listed under the
     * blocks it comes from, blocks with the same list in one row. Below the first treasure's level (or Hylian Luck's
     * unlock), what comes first. Archaeology rolls each treasure on its own per block; Hylian Luck walks the list and
     * the first success wins (HerbalismManager.processHylianLuck), so an item's chance is what the ones before it
     * leave: with mcMMO's default 100 % each, only the first of a list ever comes, and the others aren't listed.
     */
    private fun byLevel(kind: TreasureKind, sub: SubSkillType, level: Int, map: Map<String, List<Treasure>>, chance: Double?): TreasurePage? {
        if (map.values.all { it.isEmpty() }) return null
        val sequential = kind == TreasureKind.HYLIAN_LUCK
        val levels = map.values.flatten().map { it.dropLevel }
        val gate = if (sequential) RankUtils.getRankUnlockLevel(sub, 1) else 0
        val first = maxOf(gate, levels.min())
        val shown = maxOf(level, first)
        val lists = LinkedHashMap<List<TreasureItem>, MutableList<String>>()
        for ((block, treasures) in map.entries.sortedBy { it.key }) {
            val eligible = treasures.filter { it.dropLevel <= shown }
            val items = if (sequential) {
                var left = 1.0
                eligible.mapNotNull { treasure ->
                    val p = treasure.dropChance.coerceIn(0.0, 100.0) / 100.0
                    val chance = left * p * 100.0
                    left *= 1.0 - p
                    if (chance > 0.0) copy(treasure.drop, chance) else null
                }
            } else eligible.filter { it.dropChance > 0.0 }.map { copy(it.drop, it.dropChance) }
            if (items.isNotEmpty()) lists.getOrPut(items) { mutableListOf() } += block
        }
        if (lists.isEmpty()) return null
        val rows = lists.map { (items, blocks) -> TreasureRow(blockNames(blocks), items = items) }
        return TreasurePage(
            kind = kind,
            name = subName(sub),
            rank = 0,
            maxRank = 0,
            level = level,
            nextLevel = (levels + gate).filter { it > shown }.minOrNull(),
            chance = chance,
            rows = rows,
            unlockLevel = if (level < first) first else null,
        )
    }

    /** "Dirt, Coarse Dirt, Podzol" in the client's words; mcMMO's keys are material names written "Grass_Block". */
    private fun blockNames(blocks: List<String>): Component = Component.join(
        JoinConfiguration.separator(text(", ")),
        blocks.map { block -> Material.matchMaterial(block)?.let { Component.translatable(it.translationKey) } ?: text(block.replace('_', ' ')) },
    )

    /** Type, amount and custom name only; the stack itself is never kept, shown or changed. */
    private fun copy(stack: ItemStack, chance: Double? = null): TreasureItem {
        val type = stack.type
        val name = stack.itemMeta?.takeIf { it.hasDisplayName() }?.let { @Suppress("DEPRECATION") Legacy.strip(it.displayName).trim() }
        return TreasureItem(type.name.lowercase(java.util.Locale.ROOT), type.translationKey, maxOf(1, stack.amount), name?.ifEmpty { null }, chance)
    }

    // ---------- Your settings ----------

    /**
     * Each switch hidden unless the player may run its command (as CommandRedirect decides "may run") and the server
     * has its feature on. The level-up sound and XP bars need mcMMO 2.3.000: its `/mmoxpbar disable` before that posts
     * a chat line per skill.
     */
    fun switches(player: Player, mmo: McMMOPlayer): Switches = optional("switches", Switches()) {
        val general = mcMMO.p.generalConfig
        Switches(
            abilities = if (general.abilitiesEnabled && source.mayRun(player, "mcability")) mmo.abilityUse else null,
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
        !McmmoSkills.nonChild.all { it in disabled }
    }

    /** Whether a skill page says abilities are off: while they are, on a skill with a super ability. */
    fun abilitiesOff(switches: Switches, skill: PrimarySkillType): Boolean =
        switches.abilities == false && optional("super abilities", false) { mcMMO.p.skillTools.getSuperAbility(skill) != null }

    fun blastMining(): String = optional("Blast Mining's name", "Blast Mining") { subName(SubSkillType.MINING_BLAST_MINING) }

    // ---------- Boosts ----------

    /**
     * /xprate per skill (getExperienceGainsMultiplier, 2.3.000+; before, the global rate), against the rate the
     * server started with (XprateCommand's ORIGINAL_XP_RATE, what /xprate compares against). Perks asked as mcMMO's
     * login message asks them.
     */
    fun boosts(player: Player, mmo: McMMOPlayer): Boosts = optional("boosts", Boosts()) {
        val skills = source.skills()
        val nonChild = skills.filterNot(McmmoSkills::isChild).sortedWith(compareBy(McmmoSource.COLLATOR) { source.name(it) })
        val experience = ExperienceConfig.getInstance()
        val normal = normal()
        val global = experience.experienceGainsGlobalMultiplier
        val rates = nonChild.associate { source.name(it) to (Gated.rate(experience, it) ?: global) }
        val since = if (global != normal) Gated.since(experience)?.takeIf { it > 0 }?.let { System.currentTimeMillis() - it } else null
        // handleXpPerks prints debug lines for a player in mcMMO's debug mode
        val perks = if (mmo.isDebugMode) emptyMap() else nonChild.associate { source.name(it) to rounded(PerksUtils.handleXpPerks(player, 1f, it).toDouble()) }
        val cooldown = (100 - (PerksUtils.handleCooldownPerks(player, COOLDOWN_PROBE) * 100.0 / COOLDOWN_PROBE).roundToInt()).takeIf { it > 0 }
        Boosts(
            rates = rates,
            normal = normal,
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

    /** The rate /xprate compares against; the startup capture if mcMMO's can't be read. */
    fun normal(): Double = optional("normal XP rate", startRate) {
        val executor = mcMMO.p.getCommand("xprate")?.executor as? XprateCommand
        executor?.let { Reflection.originalXpRate?.getDouble(it) } ?: startRate
    }

    /** Members only some releases have: one handle each, looked up once, null where missing. LinkageTest lists them. */
    internal inner class GatedMembers {
        private val lookup = MethodHandles.publicLookup()

        private fun handle(owner: Class<*>, name: String, type: MethodType): MethodHandle? =
            if (!from23) null else try {
                lookup.findVirtual(owner, name, type)
            } catch (_: ReflectiveOperationException) {
                null
            }

        private val useLevelUpSounds = handle(McMMOPlayer::class.java, "useLevelUpSounds", MethodType.methodType(Boolean::class.javaPrimitiveType))
        private val multiplier = handle(
            ExperienceConfig::class.java, "getExperienceGainsMultiplier",
            MethodType.methodType(Double::class.javaPrimitiveType, PrimarySkillType::class.java),
        )
        private val setMillis = handle(ExperienceConfig::class.java, "getExperienceGainsGlobalMultiplierSetMillis", MethodType.methodType(Long::class.javaPrimitiveType))

        fun levelUpSounds(mmo: McMMOPlayer): Boolean? = useLevelUpSounds?.invokeWithArguments(mmo) as Boolean?

        fun rate(config: ExperienceConfig, skill: PrimarySkillType): Double? = multiplier?.invokeWithArguments(config, skill) as Double?

        fun since(config: ExperienceConfig): Long? = setMillis?.invokeWithArguments(config) as Long?
    }

    private val Gated = GatedMembers()

    /** Private fields mcMMO has no getter for; LinkageTest checks them in every release linked against. */
    internal object Reflection {
        private fun field(owner: Class<*>, name: String): Field? = try {
            owner.getDeclaredField(name).apply { isAccessible = true }
        } catch (_: ReflectiveOperationException) {
            null
        } catch (_: RuntimeException) {
            null
        }

        val disabledBars: Field? = field(ExperienceBarManager::class.java, "disabledBars")
        val originalXpRate: Field? = field(XprateCommand::class.java, "ORIGINAL_XP_RATE")
    }

    private val broken = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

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

    companion object {
        /** handleCooldownPerks works in whole seconds: 12 divides by 2, 3 and 4 alike. */
        private const val COOLDOWN_PROBE = 12

        /** What the gated handles need; LinkageTest checks each exists from mcMMO 2.3.000. */
        val GATED_MEMBERS = listOf(
            "com/gmail/nossr50/datatypes/player/McMMOPlayer.useLevelUpSounds()Z",
            "com/gmail/nossr50/config/experience/ExperienceConfig.getExperienceGainsMultiplier(Lcom/gmail/nossr50/datatypes/skills/PrimarySkillType;)D",
            "com/gmail/nossr50/config/experience/ExperienceConfig.getExperienceGainsGlobalMultiplierSetMillis()J",
        )
    }
}
