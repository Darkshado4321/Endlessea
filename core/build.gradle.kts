// Endless Sea — :core (shared app-side models, network plumbing, utils)
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.endlesssea.core"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    buildFeatures {
        buildConfig = false
        aidl = false
        renderScript = false
        resValues = false
        shaders = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
}

dependencies {
    api(project(":extensions-api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    // `api` : EsAbyss.ouvrir expose OkHttpClient dans sa signature (les autres
    // modules ne doivent pas avoir à déclarer okhttp pour l'appeler).
    api(libs.squareup.okhttp)
    implementation(libs.squareup.okhttp.logging)
    implementation(libs.squareup.okhttp.urlconnection) // JavaNetCookieJar (CAPTCHA/cookies WebView)
    implementation(libs.squareup.okhttp.dnsoverhttps) // §9 : DNS sur HTTPS avec repli système
    implementation(libs.androidx.workmanager.ktx)

    testImplementation(libs.test.junit)
    testImplementation(libs.test.truth)
    testImplementation(libs.test.kotlinx.coroutines)
    testImplementation(libs.squareup.mockwebserver)
}
