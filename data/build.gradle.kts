// Endless Sea — :data (Room database: library, history, downloads, genres, repos…)
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "dev.endlesssea.data"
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

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Schémas Room exportés disponibles pour MigrationTestHelper (tests
// instrumentés de migration). Le schéma 16 sera généré à la première
// compilation (exportSchema = true) et devra être commité tel quel ;
// les schémas 11 à 15 n'ont jamais été exportés, les migrations
// correspondantes ne sont donc pas testables rétroactivement par cet outil.
android {
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

dependencies {
    api(project(":core"))
    api(libs.bundles.room)   // RoomDatabase/DAO types leak into :app by design
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.test.junit)
    testImplementation(libs.test.truth)
    testImplementation(libs.test.kotlinx.coroutines)
    testImplementation("androidx.room:room-testing:${libs.versions.room.get()}")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.json:json:20240303")
}
