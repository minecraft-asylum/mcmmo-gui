package de.devsylum.mcmmogui.menu

import de.devsylum.mcmmogui.McmmoVersion
import java.lang.invoke.MethodHandle
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.lang.reflect.Field

/**
 * Every member of mcMMO the plugin reaches by name instead of linking against it: non-public ones mcMMO has no
 * accessor for, and public ones only some releases have. Each is looked up here, by its class file name and
 * descriptor, and only here; LinkageTest runs these same lookups against every mcMMO release it links against, for
 * every entry of [ALL], and fails where one is missing from a release that uses it.
 */
internal object McmmoMembers {

    /**
     * A method or field as the class file names it. [declared]: not public, so looked up among the class's own members
     * and made accessible (fields always are). [since]: the first release the plugin uses it in, which has it, and
     * which releases before don't; null while no release has it.
     */
    data class Member(
        val owner: String,
        val name: String,
        val descriptor: String,
        val static: Boolean = false,
        val declared: Boolean = false,
        val since: String? = McmmoVersion.MINIMUM,
    ) {
        val isField: Boolean get() = !descriptor.startsWith("(")

        /** Whether mcMMO [version] should have it. */
        fun expectedIn(version: String): Boolean = since != null && McmmoVersion.atLeast(version, since)

        override fun toString() = "$owner.$name$descriptor"
    }

    private const val GATE = "2.3.000"
    private const val PLAYER = "Lorg/bukkit/entity/Player;"
    private const val SKILL = "Lcom/gmail/nossr50/datatypes/skills/PrimarySkillType;"
    private const val MMO_PLAYER = "com/gmail/nossr50/datatypes/player/McMMOPlayer"
    private const val SKILL_COMMAND = "com/gmail/nossr50/commands/skills/SkillCommand"
    private const val EXPERIENCE = "com/gmail/nossr50/config/experience/ExperienceConfig"
    private const val BAR_MANAGER = "com/gmail/nossr50/util/experience/ExperienceBarManager"
    private const val BAR_TARGET = "L$BAR_MANAGER\$XPBarSettingTarget;"
    private const val LOCALE_LOADER = "com/gmail/nossr50/locale/LocaleLoader"

    // McmmoSource.stats: a skill's stat lines exist only inside its command, in SkillCommand's protected members
    val COMMAND_PLAYER = Member(SKILL_COMMAND, "mmoPlayer", "L$MMO_PLAYER;")
    val PERMISSIONS_CHECK = Member(SKILL_COMMAND, "permissionsCheck", "($PLAYER)V", declared = true)
    val DATA_CALCULATIONS = Member(SKILL_COMMAND, "dataCalculations", "(${PLAYER}F)V", declared = true)
    val STATS_DISPLAY = Member(SKILL_COMMAND, "statsDisplay", "(${PLAYER}FZZ)Ljava/util/List;", declared = true)

    val STAT_LINES = listOf(COMMAND_PLAYER, PERMISSIONS_CHECK, DATA_CALCULATIONS, STATS_DISPLAY)

    // McmmoExtras: public members from 2.3.000, each asked only where its `since` says the release has it
    val LEVEL_UP_SOUNDS = Member(MMO_PLAYER, "useLevelUpSounds", "()Z", since = GATE)
    val TOGGLE_LEVEL_UP_SOUNDS = Member(MMO_PLAYER, "toggleLevelUpSounds", "()V", since = GATE)
    val SKILL_RATE = Member(EXPERIENCE, "getExperienceGainsMultiplier", "($SKILL)D", since = GATE)
    val GLOBAL_RATE_SET = Member(EXPERIENCE, "getExperienceGainsGlobalMultiplierSetMillis", "()J", since = GATE)
    val SKILL_RATE_SET = Member(EXPERIENCE, "getExperienceGainsSkillMultiplierSetMillis", "($SKILL)J", since = GATE)

    /**
     * What `/mmoxpbar` runs underneath, without its chat line: KeptSettings restores the XP-bar switch with it at
     * join. Private, there from 2.3.000 (2.2's disableAllBars posts a line per skill instead).
     */
    val APPLY_BAR_SETTING = Member(BAR_MANAGER, "applyBarSetting", "(${BAR_TARGET}$SKILL)V", declared = true, since = GATE)

    /**
     * LocaleLoader.getLocaleGeneration, which mcMMO bumps when it reads its locale files again: when LocaleKeys reads
     * the admin's override file again. Public, from 2.3.000.
     */
    val LOCALE_GENERATION = Member(LOCALE_LOADER, "getLocaleGeneration", "()I", static = true, since = GATE)

    /** PerksUtils.getXpPerkMultiplier: public, from 2.3.003 (the multiplier handleXpPerks applies, without its debug lines). */
    val XP_PERK = Member("com/gmail/nossr50/util/skills/PerksUtils", "getXpPerkMultiplier", "($PLAYER$SKILL)D", static = true, since = "2.3.003")

    // McmmoExtras: private fields mcMMO has no getter for, only read
    val DISABLED_BARS = Member(BAR_MANAGER, "disabledBars", "Ljava/util/HashSet;")
    val ORIGINAL_XP_RATE = Member("com/gmail/nossr50/commands/XprateCommand", "ORIGINAL_XP_RATE", "D")
    /** BukkitConfig's YamlConfiguration as loaded: the treasures' Drops_From words before mcMMO expands them. */
    val LOADED_YAML = Member("com/gmail/nossr50/config/BukkitConfig", "config", "Lorg/bukkit/configuration/file/YamlConfiguration;")

    val ALL: List<Member> = listOf(
        COMMAND_PLAYER, PERMISSIONS_CHECK, DATA_CALCULATIONS, STATS_DISPLAY,
        LEVEL_UP_SOUNDS, TOGGLE_LEVEL_UP_SOUNDS, SKILL_RATE, GLOBAL_RATE_SET, SKILL_RATE_SET, APPLY_BAR_SETTING,
        LOCALE_GENERATION, XP_PERK, DISABLED_BARS, ORIGINAL_XP_RATE, LOADED_YAML,
    )

    private val ownLoader: ClassLoader get() = McmmoMembers::class.java.classLoader

    private fun owner(member: Member, loader: ClassLoader): Class<*> = Class.forName(member.owner.replace('/', '.'), false, loader)

    /** The handle for method [member] as [loader] has it, null where it is missing or its descriptor differs. */
    fun method(member: Member, loader: ClassLoader = ownLoader): MethodHandle? = attempt {
        require(!member.isField) { "$member is a field" }
        val owner = owner(member, loader)
        val type = MethodType.fromMethodDescriptorString(member.descriptor, loader)
        when {
            member.declared -> {
                val method = owner.getDeclaredMethod(member.name, *type.parameterArray())
                if (method.returnType != type.returnType() || java.lang.reflect.Modifier.isStatic(method.modifiers) != member.static) return@attempt null
                method.isAccessible = true
                MethodHandles.lookup().unreflect(method)
            }
            member.static -> MethodHandles.publicLookup().findStatic(owner, member.name, type)
            else -> MethodHandles.publicLookup().findVirtual(owner, member.name, type)
        }
    }

    /** Field [member], made accessible; null where it is missing or of another type. */
    fun field(member: Member, loader: ClassLoader = ownLoader): Field? = attempt {
        require(member.isField) { "$member is a method" }
        val field = owner(member, loader).getDeclaredField(member.name)
        if (descriptor(field.type) != member.descriptor || java.lang.reflect.Modifier.isStatic(field.modifiers) != member.static) return@attempt null
        field.apply { isAccessible = true }
    }

    /** [member] by the lookup its kind takes. */
    fun resolve(member: Member, loader: ClassLoader = ownLoader): Any? = if (member.isField) field(member, loader) else method(member, loader)

    /**
     * What mcMMO [version] should have and [loader] lacks: each member, and the XP-bar targets [barSetting] takes from
     * [APPLY_BAR_SETTING]. For SelfCheck on a live server; LinkageTest asks it of every release.
     */
    fun missing(version: String, loader: ClassLoader = ownLoader): List<String> =
        ALL.filter { it.expectedIn(version) && resolve(it, loader) == null }.map { it.toString() } +
            listOfNotNull("$APPLY_BAR_SETTING with $HIDE and $RESET".takeIf { APPLY_BAR_SETTING.expectedIn(version) && barSetting(loader) == null })

    /**
     * [APPLY_BAR_SETTING] with the two targets KeptSettings passes, taken from the method's own parameter types:
     * [hide] hides one skill's bar for good, [reset] puts every bar back as at login. Null where any part is missing.
     */
    class BarSetting internal constructor(private val apply: MethodHandle, private val hide: Any, private val reset: Any, private val skills: List<Any>) {
        /** What `/mmoxpbar disable` does, for every skill as mcMMO's disableAllBars, without its chat line. */
        fun hideAll(manager: Any) {
            for (skill in skills) apply.invokeWithArguments(manager, hide, skill)
        }

        /** What `/mmoxpbar reset` does, without its chat line; RESET ignores the skill. */
        fun reset(manager: Any) {
            apply.invokeWithArguments(manager, reset, skills.first())
        }
    }

    fun barSetting(loader: ClassLoader = ownLoader): BarSetting? = attempt {
        val apply = method(APPLY_BAR_SETTING, loader) ?: return@attempt null
        // The handle's type: (ExperienceBarManager, XPBarSettingTarget, PrimarySkillType)V
        val targets = apply.type().parameterType(1).enumConstants ?: return@attempt null
        val skills = apply.type().parameterType(2).enumConstants?.toList()?.takeIf { it.isNotEmpty() } ?: return@attempt null
        fun target(name: String): Any? = targets.firstOrNull { (it as Enum<*>).name == name }
        BarSetting(apply, target(HIDE) ?: return@attempt null, target(RESET) ?: return@attempt null, skills)
    }

    const val HIDE = "HIDE"
    const val RESET = "RESET"

    /** A field type as a class file writes it: `Ljava/util/HashSet;`, `D`. */
    private fun descriptor(type: Class<*>): String = MethodType.methodType(type).toMethodDescriptorString().removePrefix("()")

    private inline fun <T> attempt(read: () -> T?): T? = try {
        read()
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: LinkageError) {
        null
    } catch (_: RuntimeException) {
        null
    }
}
