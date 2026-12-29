pluginManagement {
    repositories {
        google()
        // Googles Spiegel von Maven Central. Central selbst weist GitHub zeitweise ab (Fehler 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        // Googles Spiegel von Maven Central. Central selbst weist GitHub zeitweise ab (Fehler 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        // Nur für die YouTube-Bibliothek von NewPipe, die es sonst nirgends fertig gebaut gibt.
        maven("https://jitpack.io") { content { includeGroupAndSubgroups("com.github.TeamNewPipe") } }
    }
}
rootProject.name = "retroplayer"
include(":app", ":desktop")
