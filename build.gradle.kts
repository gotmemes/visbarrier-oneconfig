// Minecraft 26.x ships unobfuscated with Mojang names. The `net.fabricmc.fabric-loom` plugin
// (not `fabric-loom` / `fabric-loom-remap`) does no remapping: there is no `mappings` line,
// dependencies are plain `implementation`, and the shipped artifact is `jar`, not `remapJar`.
plugins {
    id("net.fabricmc.fabric-loom") version "1.17.21"
}

val modName: String = providers.gradleProperty("mod_name").get()
val minecraftVersion: String = providers.gradleProperty("minecraft_version").get()
val loaderVersion: String = providers.gradleProperty("fabric_loader_version").get()
val fabricApiVersion: String = providers.gradleProperty("fabric_api_version").get()
val oneConfigVersion: String = providers.gradleProperty("oneconfig_version").get()
val javaVersion: Int = providers.gradleProperty("java_version").get().toInt()

version = providers.gradleProperty("mod_version").get()
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = modName
}

repositories {
    mavenCentral()
    google() // androidx artifacts pulled in by OneConfig's Compose UI
    maven("https://repo.polyfrost.org/releases") { name = "Polyfrost" }
    // OneConfig's transitive runtime deps:
    maven("https://maven.terraformersmc.com/releases/") { name = "TerraformersMC" } // modmenu
    maven("https://repo.hypixel.net/repository/Hypixel/") { name = "Hypixel" } // net.hypixel:mod-api
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
    maven("https://maven.bawnorton.com/releases") { name = "Bawnorton" } // mixinsquared
    maven("https://jitpack.io") { name = "JitPack" }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")

    // OneConfig is a standalone mod that players install themselves; never `include` it.
    // Its Gradle module metadata brings Fabric Language Kotlin, Compose and its API modules.
    implementation("org.polyfrost.oneconfig:$minecraftVersion-fabric:$oneConfigVersion")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft_version" to minecraftVersion,
        "loader_version" to loaderVersion,
        "oneconfig_version" to oneConfigVersion,
        "java_version" to javaVersion,
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

// Client game test: builds barrier structures, toggles visibility and checks that only the barrier
// sections are re-meshed (no allChanged, no holes), that the CTM model picks the right tiles, and
// that the key and commands work. Screenshots land in build/run/clientGameTest/screenshots/.
//   ./gradlew runClientGameTest                    (OpenGL)
//   ./gradlew runClientGameTest -Pbackend=vulkan   (Vulkan)
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "visbarrier-gametest"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
        clearRunDirectory = false
    }
}

val gameTestBackend: String = providers.gradleProperty("backend").getOrElse("opengl")
tasks.named("runClientGameTest") {
    doFirst {
        layout.projectDirectory.dir("build/run/clientGameTest/screenshots").asFile.deleteRecursively()
    }
}

loom {
    runs {
        // `--graphicsBackend` forces the backend; Minecraft resets an options.txt preference of
        // "vulkan" back to default at startup, so the options file is not enough.
        matching { it.name == "clientGameTest" }.configureEach {
            programArgs("--graphicsBackend", gameTestBackend)
        }
    }
}
