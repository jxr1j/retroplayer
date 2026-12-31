import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Yuamp für Windows. Oberfläche, Bibliothek und Downloads kommen aus der Android-App nebenan (siehe «shared»),
// hier liegt nur, was am Computer anders ist: Wiedergabe über FFmpeg, Ordner, Fenster.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
}

val appVersion = "0.1.${providers.environmentVariable("BUILD_NUMBER").orNull ?: "1"}"

/** Diese Dateien der Android-App gelten unverändert auch hier. */
val shared = listOf(
    "download/{Downloads,Http,YouTube,YouTubeLink,YouTubeSearch}.kt",
    "library/{AsfTags,AudioFormats,Library,LibraryIndex,Models,NaturalOrder,Playlists,TrackCollector}.kt",
    "playback/{Design,Equalizer,QueueEntry,QueueShuffleOrder,QueueStore,Settings,SpectrumAnalyzer,SpectrumTap}.kt",
    "ui/{Browser,Controls,Decor,Dialogs,Display,Lists,Look,MainScreen,Panels,PlayerUi,Skin,Symbol,YouTubeTab}.kt",
).flatMap { group ->
    val (folder, names) = Regex("(.*/)\\{(.*)}\\.kt").matchEntire(group)!!.destructured
    names.split(',').map { "$folder$it.kt" }
}

val copyShared by tasks.registering(Sync::class) {
    from("../app/src/main/java/io/github/jxr1j/retroplayer") { include(shared) }
    into(layout.buildDirectory.dir("shared/io/github/jxr1j/retroplayer"))
}

kotlin {
    jvmToolchain(21)
    sourceSets.main { kotlin.srcDir(files(layout.buildDirectory.dir("shared")).builtBy(copyShared)) }
}

sourceSets.test { resources.srcDir("../app/src/androidTest/assets") }

tasks.processResources {
    from("../app/src/main/res/font") { include("inter.ttf"); into("font") }
}

/** Fertig gebaute Teile gibt es pro System. Windows ist das Ziel, Linux dient nur zum Testen. */
val windows = System.getProperty("os.name").startsWith("Windows")
val bytedeco = if (windows) "windows-x86_64" else "linux-x86_64"
val lwjglNatives = if (windows) "natives-windows" else "natives-linux"

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.lifecycle.runtime.compose.desktop)
    implementation(libs.coroutines.swing)
    implementation(libs.serialization.json)
    implementation(libs.reorderable)
    implementation(libs.newpipe.extractor)
    implementation(libs.ffmpeg)
    implementation(libs.javacpp)
    implementation(libs.jna.platform)
    implementation(libs.lwjgl)
    implementation(libs.lwjgl.nfd)
    runtimeOnly(variantOf(libs.ffmpeg) { classifier(bytedeco) })
    runtimeOnly(variantOf(libs.javacpp) { classifier(bytedeco) })
    runtimeOnly(variantOf(libs.lwjgl) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.lwjgl.nfd) { classifier(lwjglNatives) })

    testImplementation(libs.compose.desktop.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}

compose.desktop.application {
    mainClass = "io.github.jxr1j.retroplayer.MainKt"
    jvmArgs("-Dyuamp.version=$appVersion", "-Xmx512m", "--enable-native-access=ALL-UNNAMED")
    nativeDistributions {
        targetFormats(TargetFormat.Exe)
        modules("java.instrument", "java.logging", "java.management", "java.naming", "java.sql", "jdk.crypto.ec", "jdk.unsupported")
        packageName = "Yuamp"
        packageVersion = appVersion
        description = "Yuamp"
        vendor = "jxr1j"
        licenseFile = rootProject.file("LICENSE")
        windows {
            iconFile = file("yuamp.ico")
            // Nie ändern: Daran erkennt Windows, dass ein neues Installationsprogramm die alte Version ersetzt.
            upgradeUuid = "5b1f0a6e-6c1e-4c0e-9f0e-7a3d1c52b8a4"
            // Ohne Administratorrechte, nur für das eigene Benutzerkonto.
            perUserInstall = true
            menu = true
            shortcut = true
            menuGroup = "Yuamp"
            // «Öffnen mit» im Explorer.
            for ((extension, type) in mapOf(
                "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "aac" to "audio/aac", "flac" to "audio/flac", "ogg" to "audio/ogg", "opus" to "audio/opus",
                "wav" to "audio/wav", "aiff" to "audio/aiff", "aif" to "audio/aiff", "wma" to "audio/x-ms-wma", "ape" to "audio/x-ape", "wv" to "audio/x-wavpack", "ac3" to "audio/ac3",
            )) fileAssociation(type, extension, "Musik")
        }
    }
}
