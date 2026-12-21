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
    }
}
rootProject.name = "retroplayer"
include(":app")
