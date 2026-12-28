// Endless Sea — :app (Compose UI · MVVM · Hilt)
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
}

// ES-168 — Baseline Profile : aucun profil n'est inventé à la main.
// Le profil de l'app sera généré sur appareil (voir baselineprofile/ et
// le rapport 10-parts/E-startup.md) ; en attendant, ProfileInstaller
// installe déjà les profils embarqués par les bibliothèques AndroidX.
// automaticGenerationDuringBuild reste à false : un build ordinaire
// (CI, zone compile) n'exige donc aucun appareil connecté.
baselineProfile {
    automaticGenerationDuringBuild = false
}

android {
    namespace = "dev.endlesssea.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.endlesssea.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 129
        versionName = "2.0.29"
        vectorDrawables { useSupportLibrary = true }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Signature debug FIXE (keystore public dédié au debug — aucun secret de production)
    // → les mises à jour GitHub s'installent SANS désinstaller l'ancienne version.
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            // Les trois schemas sont actives : certains installateurs
            // d'appareils refusent un paquet signe uniquement avec le schema
            // moderne, meme lorsque la version d'Android l'accepte.
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    buildTypes {
        debug {
            // La CI distribue cette variante : elle est donc optimisée comme
            // une release, signée avec la clé de mise à jour hors magasin.
            signingConfig = signingConfigs.getByName("debugConfig")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        release {
            // Meme clef que le deboguage : distribution hors magasin, la clef
            // n'est pas un secret et garantit des mises a jour par dessus.
            signingConfig = signingConfigs.getByName("debugConfig")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = false
        renderScript = false
        resValues = false
        shaders = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true   // java.time on API 26+ (doc 11)
    }
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }

    packaging {
        resources { excludes += "META-INF/{AL2.0,LGPL2.1}" }
        // §mpv-a-la-demande : libmpv et FFmpeg pesent 88,9 Mo a eux seuls
        // (20,7 Mo x 4 architectures) et faisaient passer l'APK de 11,7 a
        // 105 Mo. Ils sortent du paquet et sont telecharges au besoin, pour
        // la seule architecture de l'appareil, par MpvNativeInstaller.
        //
        // Sans eux l'application reste complete : LibMpvPlayerBridge charge
        // libmpv par reflexion et retombe sur Media3 quand il est absent.
        // libc++_shared reste embarque : QuickJS en depend aussi.
        jniLibs {
            excludes += listOf(
                "**/libmpv.so",
                "**/libavcodec.so",
                "**/libavdevice.so",
                "**/libavfilter.so",
                "**/libavformat.so",
                "**/libavutil.so",
                "**/libpostproc.so",
                "**/libswresample.so",
                "**/libswscale.so",
            )
        }
    }
}

ksp {
    arg("dagger.fastInit", "enabled")
    arg("dagger.hilt.android.internal.disableAndroidSuperclassValidation", "true")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(project(":extensions-api"))
    implementation(project(":extensions-loader"))
    implementation(project(":downloader"))
    implementation(project(":player"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.androidx.compose.ui.text.google.fonts)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    // icons-extended : icônes riches (Explore, Extension, PlayListPlay…).
    // Le volume de classes n'est un problème que pour D8 local en mémoire restreinte ;
    // la CI (16 Go) le digère sans peine — et R8 élaguera au release.
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.workmanager.ktx)
    implementation(libs.androidx.documentfile)

    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    // Dépendances directes explicites (chantier A) : le code de :app
    // importe massivement kotlinx.coroutines et okhttp3 ; ils n'arrivaient
    // que par transitivité (Coil/Media3/DataStore), ce qui casserait à la
    // première montée de version qui les rendrait `implementation`.
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.squareup.okhttp)

    implementation(libs.dagger.hilt.android)
    ksp(libs.dagger.hilt.compiler)

    implementation(libs.io.coil)
    // §3 : extraction de la couleur dominante d'une affiche.
    implementation(libs.androidx.palette)
    implementation(libs.io.coil.video)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // HLS/DASH + Media3 session for background local playback
    implementation(libs.bundles.media3)

    testImplementation("org.json:json:20240303")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testImplementation(libs.squareup.mockwebserver)
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(libs.test.junit)
    testImplementation(libs.test.truth)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
