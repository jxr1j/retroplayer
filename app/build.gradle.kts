import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/** Laufende Nummer aus GitHub Actions. Sie muss mit jeder Version steigen, sonst lehnt Android das Update ab. */
val buildNumber = providers.environmentVariable("BUILD_NUMBER").orNull?.toInt() ?: 1
val keystorePath = providers.environmentVariable("KEYSTORE_FILE").orNull
val signingPassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull?.filterNot { it == '\r' || it == '\n' }

android {
    namespace = "io.github.jxr1j.retroplayer"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // Nie ändern: Eine andere ID wäre für Android eine andere App, Updates gingen nicht mehr.
        applicationId = "io.github.jxr1j.retroplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = signingPassword
                keyAlias = "blechklang"
                keyPassword = signingPassword
            }
        }
    }

    buildTypes {
        release {
            // Bewusst ohne R8: Was getestet wurde, wird auch ausgeliefert.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            ndk { abiFilters += "arm64-v8a" }
        }
        debug {
            // Eigene ID, damit eine Testversion neben der richtigen App Platz hat.
            applicationIdSuffix = ".debug"
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // Die YouTube-Bibliothek nutzt Java-Funktionen, die erst Android 13 kennt.
        isCoreLibraryDesugaringEnabled = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        // Media3 ist auf eine feste Version gesetzt, seine «instabilen» Schnittstellen können sich also nicht unbemerkt ändern.
        disable += listOf("GradleDependency", "UnsafeOptInUsageError")
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.inspector)
    implementation(libs.media3.muxer)
    implementation(libs.media3.session)
    implementation(libs.nextlib.media3ext)
    implementation(libs.newpipe.extractor)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.coroutines.guava)
    implementation(libs.serialization.json)
    implementation(libs.reorderable)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.media3.test.utils)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
