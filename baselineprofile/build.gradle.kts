// Endless Sea — :baselineprofile (ES-168)
//
// Module de test uniquement : génération du Baseline Profile et
// macrobenchmarks de démarrage. Jamais embarqué dans l'APK, aucun contenu,
// aucune source, aucune télémétrie — il lance l'application, rien de plus.
//
// Génération (appareil ou émulateur API 33+ requis, zone compile) :
//   ./gradlew :app:generateReleaseBaselineProfile
// Le profil généré atterrit dans app/src/release/generated/baselineProfiles/
// et est ensuite embarqué automatiquement dans les builds release.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "dev.endlesssea.baselineprofile"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        // Macrobenchmark/Baseline Profile : génération sur API 33+, le
        // module lui-même suit le plancher recommandé par AndroidX.
        minSdk = 28
        targetSdk = libs.versions.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
}

dependencies {
    implementation(libs.androidx.test.junit)
    implementation(libs.androidx.test.espresso.core)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
