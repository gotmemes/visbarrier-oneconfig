pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://maven.fabricmc.net") { name = "Fabric" } }
            filter { includeGroupAndSubgroups("net.fabricmc") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "visbarrier-26"
