package de.devsylum.mcmmogui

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
import kotlin.test.assertTrue

/** Every class file's references to the server APIs are looked up in the other supported versions. */
class LinkageTest {

    private data class Ref(val owner: String, val name: String, val descriptor: String, val kind: Char) {
        override fun toString() = "$owner.$name$descriptor"
    }

    private fun classes(set: String): List<File> = System.getProperty("linkage.classes.$set").split(File.pathSeparator)
        .map(::File).filter { it.isDirectory }.flatMap { dir -> dir.walk().filter { it.extension == "class" }.toList() }

    private fun api(name: String): URLClassLoader = URLClassLoader(
        System.getProperty("linkage.api.$name").split(File.pathSeparator).map { File(it).toURI().toURL() }.toTypedArray(),
        ClassLoader.getPlatformClassLoader(),
    )

    private fun refs(file: File): List<Ref> = DataInputStream(file.inputStream().buffered()).use { input ->
        input.readInt(); input.readUnsignedShort(); input.readUnsignedShort()
        val count = input.readUnsignedShort()
        val utf = arrayOfNulls<String>(count)
        val classOf = IntArray(count)
        val nameType = HashMap<Int, Pair<Int, Int>>()
        val members = ArrayList<Triple<Char, Int, Int>>()
        var i = 1
        while (i < count) {
            when (input.readUnsignedByte()) {
                1 -> utf[i] = input.readUTF()
                3, 4 -> input.readInt()
                5, 6 -> { input.readLong(); i++ }
                7 -> classOf[i] = input.readUnsignedShort()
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
        }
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

    private fun missing(set: String, api: String, packages: List<String>, allowed: (Ref) -> Boolean = { false }): List<String> {
        val loader = api(api)
        val refs = classes(set).flatMap(::refs).distinct().filter { ref -> packages.any { ref.owner.startsWith(it) } }
        assertTrue(refs.isNotEmpty(), "no references from $set into $packages")
        return refs.filterNot { resolves(loader, it) || allowed(it) }.map(Ref::toString).sorted()
    }

    private val adventure = listOf("net/kyori/")
    private val bukkit = listOf("org/bukkit/")

    // Sprites and heads in text: Adventure 4.25+, kept off before by Features
    private val objects: (Ref) -> Boolean = { "text/object/" in it.owner || "text/object/" in it.descriptor || "ObjectComponent" in it.owner || it.name == "object" }

    @Test
    fun `the core links against Paper 1_21_7's Adventure 4_23, objects aside`() =
        assertEquals(emptyList(), missing("main", "adventure423", adventure, objects))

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

    @Test
    fun `the Spigot platform links against Spigot 26_3`() =
        assertEquals(emptyList(), missing("spigot", "spigotMax", listOf("org/bukkit/", "net/md_5/")))
}
