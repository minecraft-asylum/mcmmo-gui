package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.McmmoExtras
import java.io.DataInputStream
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Every class file's references to the server APIs and mcMMO are looked up in the other supported versions. */
class LinkageTest {

    private data class Ref(val owner: String, val name: String, val descriptor: String, val kind: Char) {
        override fun toString() = "$owner.$name$descriptor"
    }

    private fun classes(set: String): List<File> = System.getProperty("linkage.classes.$set").split(File.pathSeparator)
        .map(::File).filter { it.isDirectory }.flatMap { dir -> dir.walk().filter { it.extension == "class" }.toList() }

    private fun api(name: String): URLClassLoader = loader(System.getProperty("linkage.api.$name"))

    companion object {
        fun loader(path: String): URLClassLoader = URLClassLoader(
            path.split(File.pathSeparator).map { File(it).toURI().toURL() }.toTypedArray(),
            ClassLoader.getPlatformClassLoader(),
        )

        /** The mcMMO releases build.gradle.kts links against, by version: their jar with the oldest Spigot API. */
        fun mcmmo(): Map<String, String> = System.getProperties().stringPropertyNames()
            .filter { it.startsWith("linkage.api.mcmmo") }.associate { it.removePrefix("linkage.api.mcmmo") to System.getProperty(it) }
    }

    /** A class file's constant pool, as far as these checks read it. */
    private class Pool(input: DataInputStream, what: Any) {
        val utf: Array<String?>
        val classOf: IntArray
        val nameType = HashMap<Int, Pair<Int, Int>>()
        val members = ArrayList<Triple<Char, Int, Int>>()
        val classes = ArrayList<Int>()

        init {
            input.readInt(); input.readUnsignedShort(); input.readUnsignedShort()
            val count = input.readUnsignedShort()
            utf = arrayOfNulls(count)
            classOf = IntArray(count)
            var i = 1
            while (i < count) {
                when (input.readUnsignedByte()) {
                    1 -> utf[i] = input.readUTF()
                    3, 4 -> input.readInt()
                    5, 6 -> { input.readLong(); i++ }
                    7 -> { classOf[i] = input.readUnsignedShort(); classes += i }
                    8, 16, 19, 20 -> input.readUnsignedShort()
                    9 -> members += Triple('F', input.readUnsignedShort(), input.readUnsignedShort())
                    10, 11 -> members += Triple('M', input.readUnsignedShort(), input.readUnsignedShort())
                    12 -> nameType[i] = input.readUnsignedShort() to input.readUnsignedShort()
                    15 -> { input.readUnsignedByte(); input.readUnsignedShort() }
                    17, 18 -> input.readInt()
                    else -> error("unknown constant in $what")
                }
                i++
            }
        }

        fun className(index: Int): String = utf[classOf[index]]!!
    }

    private fun refs(file: File): List<Ref> = DataInputStream(file.inputStream().buffered()).use { input ->
        val pool = Pool(input, file)
        pool.members.map { (kind, owner, nt) ->
            val (name, type) = pool.nameType.getValue(nt)
            Ref(pool.className(owner), pool.utf[name]!!, pool.utf[type]!!, kind)
        } + pool.classes.map { Ref(pool.className(it).trimStart('[').removePrefix("L").removeSuffix(";"), "", "", 'C') }
    }

    /** A class file's own fields and methods (name + descriptor), and what it extends and implements; null if [loader] has none. */
    private fun declared(loader: ClassLoader, name: String): Pair<Set<String>, List<String>>? =
        loader.getResourceAsStream("$name.class")?.let { stream ->
            DataInputStream(stream.buffered()).use { input ->
                val pool = Pool(input, name)
                input.readUnsignedShort(); input.readUnsignedShort()
                val superclass = input.readUnsignedShort()
                val supers = (listOf(superclass).filter { it != 0 } + List(input.readUnsignedShort()) { input.readUnsignedShort() }).map(pool::className)
                val members = HashSet<String>()
                repeat(2) { // fields, then methods
                    repeat(input.readUnsignedShort()) {
                        input.readUnsignedShort()
                        members += pool.utf[input.readUnsignedShort()]!! + pool.utf[input.readUnsignedShort()]!!
                        repeat(input.readUnsignedShort()) { input.readUnsignedShort(); input.skipNBytes(input.readInt().toLong()) }
                    }
                }
                members to supers
            }
        }

    /** [ref] in its owner's class files and those it extends, read without loading any class. */
    private fun declaredInFiles(loader: ClassLoader, ref: Ref): Boolean {
        val seen = HashSet<String>()
        val queue = ArrayDeque(listOf(ref.owner))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (!seen.add(next)) continue
            val (members, supers) = declared(loader, next) ?: continue
            if (ref.name + ref.descriptor in members) return true
            // A constructor is the owner's own
            if (ref.name == "<init>") return false
            queue.addAll(supers)
        }
        return false
    }

    private fun descriptor(type: Class<*>): String = when {
        type.isArray -> "[" + descriptor(type.componentType)
        type.isPrimitive -> when (type) {
            Int::class.javaPrimitiveType -> "I"; Long::class.javaPrimitiveType -> "J"; Boolean::class.javaPrimitiveType -> "Z"
            Byte::class.javaPrimitiveType -> "B"; Char::class.javaPrimitiveType -> "C"; Short::class.javaPrimitiveType -> "S"
            Float::class.javaPrimitiveType -> "F"; Double::class.javaPrimitiveType -> "D"; else -> "V"
        }
        else -> "L" + type.name.replace('.', '/') + ";"
    }

    private fun descriptor(e: Executable): String = e.parameterTypes.joinToString("", "(", ")") { descriptor(it) } +
        if (e is Method) descriptor(e.returnType) else "V"

    private fun hierarchy(type: Class<*>): Sequence<Class<*>> = sequence {
        val seen = HashSet<Class<*>>()
        val queue = ArrayDeque(listOf(type))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (!seen.add(next)) continue
            yield(next)
            next.superclass?.let(queue::add)
            queue.addAll(next.interfaces)
        }
    }

    private fun resolves(loader: ClassLoader, ref: Ref): Boolean {
        val owner = try {
            Class.forName(ref.owner.replace('/', '.').let { if (it.startsWith("[")) return true else it }, false, loader)
        } catch (_: Throwable) {
            return false
        }
        return try {
            when {
                ref.kind == 'C' -> true
                ref.kind == 'F' -> hierarchy(owner).any { c -> c.declaredFields.any { it.name == ref.name && descriptor(it.type) == ref.descriptor } }
                ref.name == "<init>" -> owner.declaredConstructors.any { descriptor(it as Constructor<*>) == ref.descriptor }
                else -> hierarchy(owner).any { c -> c.declaredMethods.any { it.name == ref.name && descriptor(it) == ref.descriptor } } ||
                    // Methods every interface gets from Object
                    Any::class.java.declaredMethods.any { it.name == ref.name && descriptor(it) == ref.descriptor }
            }
        } catch (_: LinkageError) {
            // Reflection loads every type a class's members name, so one that takes a type of a plugin this classpath
            // lacks (mcMMO's WorldGuard hooks) throws for all of them: the class files still say what it declares
            declaredInFiles(loader, ref) ||
                (ref.kind == 'M' && Any::class.java.declaredMethods.any { it.name == ref.name && descriptor(it) == ref.descriptor })
        } catch (_: Throwable) {
            false
        }
    }

    /** [classes]: classes named alone (casts, `is`, `::class`) too, not only those whose members are used. */
    private fun missing(
        set: String, api: String, packages: List<String>, allowed: (Ref) -> Boolean = { false }, classes: Boolean = false,
    ): List<String> = missing(set, api(api), packages, allowed, classes)

    private fun missing(
        set: String, loader: ClassLoader, packages: List<String>, allowed: (Ref) -> Boolean = { false }, classes: Boolean = false,
    ): List<String> {
        val refs = classes(set).flatMap(::refs).distinct()
            .filter { ref -> (classes || ref.kind != 'C') && packages.any { ref.owner.startsWith(it) } }
        assertTrue(refs.isNotEmpty(), "no references from $set into $packages")
        return refs.filterNot { resolves(loader, it) || allowed(it) }.map(Ref::toString).sorted()
    }

    private val adventure = listOf("net/kyori/")
    private val bukkit = listOf("org/bukkit/")

    // Sprites and heads in text: Adventure 4.25+, kept off before by Features
    private val objects: (Ref) -> Boolean = { "text/object/" in it.owner || "text/object/" in it.descriptor || "ObjectComponent" in it.owner || it.name == "object" }

    @Test
    fun `the core links against Paper 1_21_7's Adventure 4_23, objects aside`() =
        assertEquals(emptyList(), missing("main", "adventure423", adventure, allowed = objects))

    @Test
    fun `the core links against Paper 26_3's Adventure 5_2`() = assertEquals(emptyList(), missing("main", "adventure52", adventure))

    @Test
    fun `the core's Bukkit links against Paper 1_21_7, Paper 26_3 and Spigot 26_3`() {
        assertEquals(emptyList(), missing("main", "paperMin", bukkit))
        assertEquals(emptyList(), missing("main", "paperMax", bukkit))
        assertEquals(emptyList(), missing("main", "spigotMax", bukkit))
    }

    private val paperApis = listOf("io/papermc/", "org/bukkit/", "net/kyori/")

    // Audience.closeDialog: Adventure 4.24+, kept off before by PaperPlatform.CAN_CLOSE_DIALOG
    private val closeDialog: (Ref) -> Boolean = { it.name == "closeDialog" && it.descriptor == "()V" }

    @Test
    fun `the Paper platform links against Paper 1_21_7 and its Adventure 4_23, closeDialog aside`() {
        assertEquals(emptyList(), missing("paper", "paperMin", paperApis, closeDialog))
        val audience = "net.kyori.adventure.audience.Audience"
        assertTrue(Class.forName(audience, false, api("paperMin")).methods.none { it.name == "closeDialog" })
        assertTrue(Class.forName(audience, false, api("paperMax")).methods.any { it.name == "closeDialog" })
        // Allowed only where the guard is
        assertEquals(listOf("PaperPlatform.class"), classes("paper").filter { file -> refs(file).any(closeDialog) }.map { it.name })
    }

    /** The calls PaperPlatform.closeDialog makes on a Player, with the Paper platform loaded against [api]. */
    private fun closeDialogCalls(api: String): List<String> {
        val own = listOf("paper", "main").flatMap { System.getProperty("linkage.classes.$it").split(File.pathSeparator) }
            .map { File(it).toURI().toURL() }
        val kotlin = Unit::class.java.protectionDomain.codeSource.location
        val loader = URLClassLoader((own + kotlin + api(api).urLs).toTypedArray(), ClassLoader.getPlatformClassLoader())
        val playerType = Class.forName("org.bukkit.entity.Player", false, loader)
        val calls = ArrayList<String>()
        val player = Proxy.newProxyInstance(loader, arrayOf(playerType)) { _, method, _ -> calls += method.name; null }
        val platform = Class.forName("de.devsylum.mcmmogui.platform.PaperPlatform", true, loader)
        try {
            platform.getMethod("closeDialog", playerType).invoke(platform.getConstructor().newInstance(), player)
        } catch (e: InvocationTargetException) {
            throw AssertionError("closeDialog against $api", e.targetException)
        }
        return calls
    }

    @Test
    fun `closing a dialog leaves Audience_closeDialog alone on Paper 1_21_7 and calls it on 26_3`() {
        assertEquals(emptyList(), closeDialogCalls("paperMin"))
        assertEquals(listOf("closeDialog"), closeDialogCalls("paperMax"))
    }

    @Test
    fun `the Paper platform links against Paper 26_3`() = assertEquals(emptyList(), missing("paper", "paperMax", paperApis))

    /**
     * Kotlin's `entries` and `when` read an enum's constants at run time, so skills a release lacks (Spears before
     * 2.2.046) are no reference. The release compiled against links by construction; its mcMMO class also has a field
     * of a PlaceholderAPI type, which this classpath lacks.
     */
    @Test
    fun `the core links against mcMMO 2_2_040 and 2_2_054`() {
        val releases = mcmmo() - System.getProperty("linkage.mcmmo.compiled")
        assertEquals(setOf("2.2.040", "2.2.054"), releases.keys)
        for ((version, path) in releases) {
            assertEquals(emptyList(), missing("main", loader(path), listOf("com/gmail/nossr50/"), classes = true), "mcMMO $version")
        }
    }

    /**
     * mcMMO's WorldGuard hooks take WorldGuard's types, which this classpath lacks, so reflection can't list their
     * members: they are looked up in the class files, and one a release lacks is still missing.
     */
    @Test
    fun `members are found where reflection can't load a class's other types`() {
        val owner = "com/gmail/nossr50/worldguard/WorldGuardManager"
        for ((version, path) in mcmmo()) {
            val loader = loader(path)
            assertFailsWith<LinkageError>(version) { Class.forName(owner.replace('/', '.'), false, loader).declaredMethods }
            assertTrue(resolves(loader, Ref(owner, "hasMainFlag", "(Lorg/bukkit/entity/Player;)Z", 'M')), version)
            assertTrue(resolves(loader, Ref(owner, "getInstance", "()L$owner;", 'M')), version)
            assertTrue(resolves(loader, Ref(owner, "hashCode", "()I", 'M')), version)
            assertFalse(resolves(loader, Ref(owner, "hasMainFlag", "()Z", 'M')), version)
            assertFalse(resolves(loader, Ref(owner, "<init>", "(I)V", 'M')), version)
        }
    }

    /**
     * McmmoSource.hasCommand: a skill mcMMO runs has a SkillCommand as its command's executor. The executor is set at
     * run time, so this checks the class each release would set for each of its skills.
     */
    @Test
    fun `each release's skill commands are SkillCommands`() {
        for ((version, path) in mcmmo()) {
            val loader = loader(path)
            val command = Class.forName("com.gmail.nossr50.commands.skills.SkillCommand", false, loader)
            val skills = Class.forName("com.gmail.nossr50.datatypes.skills.PrimarySkillType", false, loader)
                .fields.filter { it.isEnumConstant }.map { it.name }
            for (skill in skills) {
                val name = "com.gmail.nossr50.commands.skills." + skill.lowercase().replaceFirstChar(Char::uppercaseChar) + "Command"
                assertTrue(command.isAssignableFrom(Class.forName(name, false, loader)), "mcMMO $version: $name")
            }
        }
    }

    /**
     * McmmoSource.Reflection: a skill's stat lines, read from its command's protected members. Written out by hand, so
     * a member Reflection starts reading belongs here too.
     */
    @Test
    fun `the stat lines' members of mcMMO's SkillCommand are in every release linked against`() {
        for ((version, path) in mcmmo()) {
            val loader = loader(path)
            fun type(name: String): Class<*> = Class.forName(name, false, loader)
            val command = type("com.gmail.nossr50.commands.skills.SkillCommand")
            val player = type("org.bukkit.entity.Player")
            val float = Float::class.javaPrimitiveType
            val boolean = Boolean::class.javaPrimitiveType
            fun found(what: String, read: () -> Class<*>): Class<*> = try {
                read()
            } catch (e: ReflectiveOperationException) {
                throw AssertionError("mcMMO $version: SkillCommand has no $what", e)
            }
            assertEquals(type("com.gmail.nossr50.datatypes.player.McMMOPlayer"), found("mmoPlayer") { command.getDeclaredField("mmoPlayer").type }, version)
            found("permissionsCheck") { command.getDeclaredMethod("permissionsCheck", player).returnType }
            found("dataCalculations") { command.getDeclaredMethod("dataCalculations", player, float).returnType }
            assertEquals(List::class.java, found("statsDisplay") { command.getDeclaredMethod("statsDisplay", player, float, boolean, boolean).returnType }, version)
        }
    }

    @Test
    fun `the Spigot platform links against Spigot 26_3`() =
        assertEquals(emptyList(), missing("spigot", "spigotMax", listOf("org/bukkit/", "net/md_5/")))

    /**
     * McmmoExtras.Reflection: non-public fields mcMMO has no getter for, looked up the way the plugin looks them up.
     * All are only read; a release without them hides the XP-bar switch, falls back to the rate captured at startup,
     * or names Hylian Luck's rows by a block. Types by name: the YAML class is the linked Spigot API's own.
     */
    @Test
    fun `the private fields McmmoExtras reads are in every release linked against`() {
        val types = mapOf(
            McmmoExtras.DISABLED_BARS to "java.util.HashSet",
            McmmoExtras.ORIGINAL_XP_RATE to "double",
            McmmoExtras.LOADED_YAML to "org.bukkit.configuration.file.YamlConfiguration",
        )
        assertEquals(McmmoExtras.FIELDS.toSet(), types.keys)
        for ((version, path) in mcmmo() + gate()) {
            val loader = loader(path)
            for (member in McmmoExtras.FIELDS) {
                val field = McmmoExtras.field(member, loader) ?: throw AssertionError("mcMMO $version: no $member")
                assertEquals(types[member], field.type.name, "mcMMO $version: $member")
            }
        }
    }

    private fun gate(): Map<String, String> = System.getProperties().stringPropertyNames()
        .filter { it.startsWith("linkage.gate.mcmmo") }.associate { it.removePrefix("linkage.gate.mcmmo") to System.getProperty(it) }

    /**
     * McmmoExtras.GatedMembers: what it looks up by name, behind `from23`. Each is in the release the gate assumes
     * (2.3.000) and in the one compiled against, and in neither 2.2 release, which is why it is gated and no plain
     * call: the strict check above would fail on it.
     */
    @Test
    fun `each version-gated member is there from mcMMO 2_3_000 and missing on 2_2`() {
        val gate = gate()
        assertEquals(setOf("2.3.000"), gate.keys)
        assertEquals(4, McmmoExtras.GATED_MEMBERS.size)
        for ((version, path) in mcmmo() + gate) {
            val loader = loader(path)
            for (member in McmmoExtras.GATED_MEMBERS) {
                assertEquals(version >= "2.3.000", resolves(loader, Ref(member.owner, member.name, member.descriptor, 'M')), "mcMMO $version: $member")
                // The plugin's own lookup, from the same entry: a typo in either would show here
                assertEquals(version >= "2.3.000", McmmoExtras.lookup(member, loader) != null, "mcMMO $version: handle for $member")
            }
        }
    }

    /**
     * PerksUtils.getXpPerkMultiplier is on mcMMO's master after 2.3.002, in no release linked against: the plugin asks
     * for it whatever the version and falls back to handleXpPerks. Once a release has it, add it to build.gradle.kts and
     * expect it there.
     */
    @Test
    fun `the XP perk getter is missing from every release linked against, and found where it is declared`() {
        for ((version, path) in mcmmo() + gate()) {
            val loader = loader(path)
            val member = McmmoExtras.XP_PERK
            assertFalse(resolves(loader, Ref(member.owner, member.name, member.descriptor, 'M')), "mcMMO $version: $member")
            assertEquals(null, McmmoExtras.lookup(member, loader), "mcMMO $version")
        }
        // The lookup itself works for a static method of the same shape
        val handleXpPerks = McmmoExtras.Member(
            "com/gmail/nossr50/util/skills/PerksUtils", "handleXpPerks",
            "(Lorg/bukkit/entity/Player;FLcom/gmail/nossr50/datatypes/skills/PrimarySkillType;)F", static = true,
        )
        for ((version, path) in mcmmo()) assertTrue(McmmoExtras.lookup(handleXpPerks, loader(path)) != null, "mcMMO $version")
    }
}
