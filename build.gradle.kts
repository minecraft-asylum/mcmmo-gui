import io.papermc.hangarpublishplugin.model.Platforms
import net.minecrell.pluginyml.bukkit.BukkitPluginDescription

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.plugin.yml.bukkit)
    alias(libs.plugins.minotaur)
    alias(libs.plugins.hangar.publish)
    alias(libs.plugins.shadow)
}

group = "de.devsylum.mcmmogui"

/** Tag `v1.2.0` → 1.2.0; 5 commits later `1.2.1-dev.5+3f2a9c1d`, `.dirty` with changes. `-Pversion=…` overrides it. */
fun gitVersion(): String {
    fun git(vararg args: String): String? = providers.exec {
        commandLine("git", *args)
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().ifEmpty { null }
    val described = git("describe", "--tags", "--match", "v[0-9]*", "--long", "--abbrev=8", "--dirty=.dirty")
    val match = described?.let { Regex("""v(\d+)\.(\d+)\.(\d+)(-[0-9A-Za-z.-]+)?-(\d+)-g([0-9a-f]+)(\.dirty)?""").matchEntire(it) }
    if (match == null) {
        val count = git("rev-list", "--count", "HEAD") ?: "0"
        val hash = git("rev-parse", "--short=8", "HEAD") ?: "unknown"
        return "0.1.0-dev.$count+$hash"
    }
    val (major, minor, patch, pre, distance, hash, dirty) = match.destructured
    if (distance == "0" && dirty.isEmpty()) return "$major.$minor.$patch$pre"
    val next = if (pre.isNotEmpty()) "$major.$minor.$patch" else "$major.$minor.${patch.toInt() + 1}"
    return "$next-dev.$distance+$hash$dirty"
}
version = (findProperty("version") as String?)?.takeIf { it != "unspecified" } ?: gitVersion()

val minecraftVersions = providers.gradleProperty("minecraftVersions").get().split(",").map { it.trim() }.filter { it.isNotEmpty() }
val paperMinVersion = providers.gradleProperty("paperMinVersion").get()

repositories {
    // Google's mirror of Maven Central first: Maven Central rate-limits CI runners (HTTP 429). It mirrors
    // releases only; Maven Central stays as the fallback.
    maven("https://maven-central.storage-download.googleapis.com/maven2/") {
        name = "MavenCentralGoogleMirror"
        mavenContent { releasesOnly() }
    }
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") {
        content { includeGroup("io.papermc.paper"); includeGroup("com.mojang"); includeGroup("net.md-5") }
    }
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/") {
        content { includeGroup("org.spigotmc") }
    }
    maven("https://nexus.neetgames.com/repository/maven-releases/") {
        content { includeGroup("com.gmail.nossr50.mcMMO") }
    }
}

// One jar: the core on the API Paper and Spigot share, and a source set per platform
val paper: SourceSet by sourceSets.creating
val spigot: SourceSet by sourceSets.creating
for (platform in listOf(paper, spigot)) {
    platform.compileClasspath += sourceSets.main.get().output
    sourceSets.test.get().compileClasspath += platform.output
    sourceSets.test.get().runtimeClasspath += platform.output
}

// LinkageTest
val linkAdventure423: Configuration by configurations.creating
val linkAdventure52: Configuration by configurations.creating
val linkPaperMin: Configuration by configurations.creating
val linkPaperMax: Configuration by configurations.creating
val linkSpigotMax: Configuration by configurations.creating
// The oldest mcMMO supported, the last 2.2 and the one compiled against; -PmcmmoNewest=<version> adds one (the nightly
// run passes the newest release)
val mcmmoLinked = (listOf("2.2.040", "2.2.054", libs.versions.mcmmo.get()) + listOfNotNull(providers.gradleProperty("mcmmoNewest").orNull)).distinct()
val linkMcmmo = mcmmoLinked.associateWith { configurations.create("linkMcmmo" + it.replace(".", "_")) }
// The releases where what McmmoExtras reaches through version-gated handles starts (McmmoMembers.Member.since)
val gateMcmmo = listOf("2.3.000", "2.3.003").associateWith { configurations.create("linkMcmmoGate" + it.replace(".", "_")) }
val shade: Configuration by configurations.creating { isTransitive = true }

dependencies {
    compileOnly(libs.spigot.api)
    compileOnly(libs.adventure.api)
    compileOnly(libs.adventure.serializer.legacy)
    compileOnly(libs.kraftlin.config)
    // mcMMO shades its dependencies into its jar
    compileOnly(libs.mcmmo) { isTransitive = false }

    compileOnly(libs.bstats.bukkit)
    shade(libs.bstats.bukkit)

    "paperCompileOnly"(libs.paper.api)

    "spigotCompileOnly"(libs.spigot.api)
    "spigotCompileOnly"(libs.adventure.serializer.gson)

    testImplementation(kotlin("test"))
    testImplementation(libs.adventure.serializer.gson)
    // Object components (1.21.9+) in the Spigot conversion; 1.21.6's spigot-api has R0.3
    testImplementation(libs.bungeecord.serializer)

    linkAdventure423("net.kyori:adventure-api:4.23.0")
    linkAdventure423("net.kyori:adventure-text-serializer-legacy:4.23.0")
    linkAdventure52("net.kyori:adventure-api:5.2.0")
    linkAdventure52("net.kyori:adventure-text-serializer-legacy:5.2.0")
    linkPaperMin(libs.paper.api)
    linkPaperMax("io.papermc.paper:paper-api:26.4.1.build.74-alpha")
    linkSpigotMax("org.spigotmc:spigot-api:26.4.1-R0.1-SNAPSHOT")
    for ((version, link) in gateMcmmo) {
        link("com.gmail.nossr50.mcMMO:mcMMO:$version") { isTransitive = false }
        link(libs.spigot.api)
    }
    for ((version, link) in linkMcmmo) {
        link("com.gmail.nossr50.mcMMO:mcMMO:$version") { isTransitive = false }
        // What mcMMO's classes extend and take
        link(libs.spigot.api)
    }
}

configurations {
    testImplementation {
        extendsFrom(compileOnly.get())
    }
    // associateWith puts the core's Spigot API on Paper's classpath too
    named("paperCompileClasspath") {
        resolutionStrategy.capabilitiesResolution.withCapability("org.spigotmc:spigot-api") {
            candidates.firstOrNull { (it.id as? ModuleComponentIdentifier)?.module == "paper-api" }?.let { select(it) }
        }
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
    }
    target.compilations.getByName("paper").associateWith(target.compilations.getByName("main"))
    target.compilations.getByName("spigot").associateWith(target.compilations.getByName("main"))
}

tasks.test {
    useJUnitPlatform()
    // The 26.x server APIs the linkage tests load are Java 25 classes
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    val dirs = mapOf(
        "main" to sourceSets.main.get().output.classesDirs,
        "paper" to paper.output.classesDirs,
        "spigot" to spigot.output.classesDirs,
    )
    dependsOn(paper.classesTaskName, spigot.classesTaskName)
    val linkage = mapOf(
        "adventure423" to linkAdventure423,
        "adventure52" to linkAdventure52,
        "paperMin" to linkPaperMin,
        "paperMax" to linkPaperMax,
        "spigotMax" to linkSpigotMax,
    ) + linkMcmmo.mapKeys { (version, _) -> "mcmmo$version" }
    inputs.files(linkage.values)
    inputs.files(gateMcmmo.values)
    doFirst {
        dirs.forEach { (name, files) -> systemProperty("linkage.classes.$name", files.asPath) }
        linkage.forEach { (name, files) -> systemProperty("linkage.api.$name", files.asPath) }
        systemProperty("linkage.mcmmo.compiled", libs.versions.mcmmo.get())
        // McmmoTextTest: the mcMMO texts the menus use, in each linked mcMMO's own jar
        systemProperty("mcmmo.jars", linkMcmmo.entries.joinToString(";") { (version, files) -> "$version=${files.single { it.name.startsWith("mcMMO-") }}" })
        providers.gradleProperty("mcmmoNewest").orNull?.let { systemProperty("linkage.mcmmo.newest", it) }
        gateMcmmo.forEach { (version, files) -> systemProperty("linkage.gate.mcmmo$version", files.asPath) }
    }
}

tasks.shadowJar {
    from(paper.output, spigot.output)
    configurations = listOf(shade)
    archiveBaseName = "mcMMO-GUI"
    archiveClassifier = ""
    relocate("org.bstats", "de.devsylum.mcmmogui.bstats")
    manifest.attributes(
        "Implementation-Title" to "mcmmo-gui",
        "Implementation-Vendor" to project.group.toString(),
        "Implementation-Version" to project.version.toString(),
    )
}
tasks.jar {
    archiveClassifier = "core"
}
tasks.assemble { dependsOn(tasks.shadowJar) }

bukkit {
    name = "mcMMO-GUI"
    main = "de.devsylum.mcmmogui.McmmoGuiPlugin"
    version = project.version.toString()
    // The plugin checks for dialogs itself (Platform)
    apiVersion = "1.21"
    // Folia loads only plugins that say so; its schedulers are Paper's (PaperTasks)
    foliaSupported = true
    description = "In-game menus for mcMMO: skills, abilities, guides and leaderboards in a proper window instead of chat."
    authors = listOf("minoneer")
    website = "https://modrinth.com/plugin/mcmmo-gui"
    depend = listOf("mcMMO")
    commands {
        // MenuCommand.NAME
        register("skills") {
            description = "Opens mcMMO's menu: your skills, abilities, guides and leaderboards"
            aliases = listOf("mcgui", "skill")
            permission = "mcmmo-gui.command"
            usage = "/<command> [skill|top [skill]|settings|inspect <player>|party]"
        }
    }
    permissions {
        register("mcmmo-gui.command") {
            description = "/skills (/mcgui, /skill) opens the menu. mcMMO's own commands keep mcMMO's permissions."
            default = BukkitPluginDescription.Permission.Default.TRUE
        }
        register("mcmmo-gui.update") {
            description = "Told on join when a new version of mcMMO GUI is out; /skills update stages it for the next restart."
            default = BukkitPluginDescription.Permission.Default.OP
        }
    }
    // For Spigot; Paper's own Adventure wins over these copies
    libraries = listOf(
        "org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}",
        "net.kyori:adventure-api:${libs.versions.adventure.get()}",
        "net.kyori:adventure-text-serializer-gson:${libs.versions.adventure.get()}",
        "net.kyori:adventure-text-serializer-legacy:${libs.versions.adventure.get()}",
        // On Paper too
        "io.github.kraftlin:kraftlin-config-core:${libs.versions.kraftlin.get()}",
    )
}

// The listings take the release's jar and version from CI; locally they build their own

val releaseJar = providers.environmentVariable("RELEASE_JAR").orNull
val releaseVersion = providers.environmentVariable("RELEASE_VERSION").orElse(provider { project.version.toString() })
val releaseChangelog = providers.environmentVariable("RELEASE_CHANGELOG").orElse("See the GitHub release notes.")

modrinth {
    token = providers.environmentVariable("MODRINTH_API_TOKEN")
    projectId = providers.environmentVariable("MODRINTH_PROJECT").orElse("mcmmo-gui")
    versionNumber = releaseVersion
    versionType = releaseVersion.map { if (it.contains('-')) "beta" else "release" }
    uploadFile.set(if (releaseJar != null) layout.projectDirectory.file(releaseJar) else tasks.shadowJar.flatMap { it.archiveFile })
    gameVersions = minecraftVersions
    loaders = listOf("folia", "paper", "purpur", "spigot")
    detectLoaders = false
    changelog = releaseChangelog
}
if (releaseJar != null) tasks.named("modrinth") { setDependsOn(emptyList<Any>()) }

hangarPublish {
    publications.register("plugin") {
        version = releaseVersion
        channel = releaseVersion.map { if (it.contains('-')) "Snapshot" else "Release" }
        changelog = releaseChangelog
        id = providers.environmentVariable("HANGAR_PROJECT").orElse("mcMMO-GUI")
        apiKey = providers.environmentVariable("HANGAR_API_TOKEN")
        // Hangar lists Folia under Paper, with the project's "Supports Folia" tag (its settings, not a version's)
        platforms {
            register(Platforms.PAPER) {
                if (releaseJar != null) jar = layout.projectDirectory.file(releaseJar) else jar = tasks.shadowJar.flatMap { it.archiveFile }
                // Paper's dialog API starts at 1.21.7
                platformVersions = minecraftVersions.dropWhile { it != paperMinVersion }
                dependencies {
                    url("mcMMO", "https://www.spigotmc.org/resources/64348/") { required = true }
                }
            }
        }
    }
}
