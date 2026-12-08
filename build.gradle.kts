import com.diffplug.spotless.LineEnding

// Minecraft 26.x ships unobfuscated with Mojang names. The `net.fabricmc.fabric-loom` plugin
// (not `fabric-loom` / `fabric-loom-remap`) does no remapping: there is no `mappings` line,
// dependencies are plain `implementation`, and the shipped artifact is `jar`, not `remapJar`.
plugins {
    alias(libs.plugins.loom)
    alias(libs.plugins.spotless)
}

val modId = property("mod_id") as String
val modName = property("mod_name") as String
val javaVersion = (property("java_version") as String).toInt()
val minecraftVersion = libs.versions.minecraft.get()

base { archivesName = modName }

repositories {
    mavenCentral()
    google() // androidx artifacts pulled in by OneConfig's Compose UI
    maven("https://repo.polyfrost.org/releases") { name = "Polyfrost" }
    // OneConfig's transitive runtime deps
    maven("https://maven.terraformersmc.com/releases") {
        content { includeGroup("com.terraformersmc") }
    }
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
}

dependencies {
    "minecraft"("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:${libs.versions.fabric.loader.get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${libs.versions.fabric.api.get()}")

    // OneConfig is a standalone mod that players install themselves; never `include` it.
    // Its Gradle module metadata brings Fabric Language Kotlin, Compose and its API modules.
    implementation(
        "org.polyfrost.oneconfig:$minecraftVersion-fabric:${libs.versions.oneconfig.get()}"
    ) {
        exclude(group = "maven.modrinth", module = "hypixel-mod-api")
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:deprecation")
}

tasks.named<Jar>("sourcesJar") { destinationDirectory = layout.buildDirectory.dir("libs/sources") }

tasks.processResources {
    val props =
        mapOf(
            "version" to project.version,
            "minecraft_version" to minecraftVersion,
            "loader_version" to libs.versions.fabric.loader.get(),
            "oneconfig_version" to libs.versions.oneconfig.get(),
            "java_version" to javaVersion,
        )
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

tasks.jar {
    val projectName = project.name
    inputs.property("projectName", projectName)
    from("LICENSE") { rename { "${it}_$projectName" } }
}

// Client game test: builds barrier structures, toggles visibility and checks that only the barrier
// sections are re-meshed (no allChanged, no holes), and that the key, commands and settings work.
// Screenshots land in build/run/clientGameTest/screenshots/.
//   ./gradlew runClientGameTest                    (OpenGL)
//   ./gradlew runClientGameTest -Pbackend=vulkan   (Vulkan)
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "$modId-gametest"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
        clearRunDirectory = false
    }
}

// --graphicsBackend forces the backend; Minecraft resets an options.txt preference of "vulkan"
// back to default at startup, so the options file is not enough. fabric.noGui makes a failed test
// exit with a report instead of opening Fabric's error window, which has to be closed by hand.
val gameTestBackend = providers.gradleProperty("backend").getOrElse("opengl")

loom.runs
    .matching { it.name == "clientGameTest" }
    .configureEach {
        systemProperties.put("fabric.noGui", "true")
        programArguments.addAll("--graphicsBackend", gameTestBackend)
    }

tasks.named("runClientGameTest") {
    val screenshots = layout.buildDirectory.dir("run/clientGameTest/screenshots")
    doFirst { screenshots.get().asFile.deleteRecursively() }
}

// With the configuration cache on, a formatter running while clean deletes files intermittently
// loses its own classes (NoClassDefFoundError inside ktfmt).
tasks.matching { it.name.startsWith("spotless") }.configureEach { mustRunAfter("clean") }

spotless {
    lineEndings = LineEnding.UNIX
    kotlinGradle {
        target("*.gradle.kts")
        ktfmt(libs.versions.ktfmt.get()).kotlinlangStyle().configure { it.setMaxWidth(100) }
    }
    java {
        target("src/**/*.java")
        googleJavaFormat(libs.versions.google.java.format.get())
    }
}
