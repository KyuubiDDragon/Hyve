rootProject.name = "kyuubisoft-hytale-ui"

pluginManagement {
    repositories {
        maven("https://cache-redirector.jetbrains.com/intellij-dependencies")
        gradlePluginPortal()
        mavenCentral()
    }
}

include("mcp-server")
// kyuubisoft-hytale-reload is an independent sub-project (its own
// settings.gradle.kts) just like hyve-hotreload — both target Hytale's
// JDK 25 + HytaleServer.jar runtime, separate from this project's
// IntelliJ-plugin classpath.
