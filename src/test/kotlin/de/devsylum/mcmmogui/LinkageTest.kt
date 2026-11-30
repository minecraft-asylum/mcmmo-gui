package de.devsylum.mcmmogui

import de.devsylum.mcmmogui.menu.SkillNames
import java.io.DataInputStream
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private fun refs(file: File): List<Ref> = DataInputStream(file.inputStream().buffered()).use { input ->
        input.readInt(); input.readUnsignedShort(); input.readUnsignedShort()
        val count = input.readUnsignedShort()
        val utf = arrayOfNulls<String>(count)
        val classOf = IntArray(count)
        val nameType = HashMap<Int, Pair<Int, Int>>()
        val members = ArrayList<Triple<Char, Int, Int>>()
        val classes = ArrayList<Int>()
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
                else -> error("unknown constant in $file")
            }
            i++
        }
        members.map { (kind, owner, nt) ->
            val (name, type) = nameType.getValue(nt)
            Ref(utf[classOf[owner]]!!, utf[name]!!, utf[type]!!, kind)
        } + classes.map { Ref(utf[classOf[it]]!!.trimStart('[').removePrefix("L").removeSuffix(";"), "", "", 'C') }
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

    @Test
    fun `the Paper platform links against Paper 26_3`() =
        assertEquals(emptyList(), missing("paper", "paperMax", listOf("io/papermc/", "org/bukkit/", "net/kyori/")))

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
                val name = "com.gmail.nossr50.commands.skills." + SkillNames.capitalized(skill) + "Command"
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
}
