/*
 * Endless Sea — settings.gradle.kts
 *
 * Multi-module Gradle project. Every functional area is an isolated module so the
 * player, the download engine or the extension system can be replaced without
 * rewriting the application (spec §25).
 */

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    // Le marqueur du portail Gradle est parfois indisponible alors que le
    // plugin KSP correspondant est bien publié sur Maven Central. Résoudre
    // directement le module rend les builds CI et les clones neufs fiables.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.google.devtools.ksp") {
                useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:${requested.version}")
            }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "endless-sea"

include(":app")
include(":core")
include(":extensions-api")
include(":extensions-loader")
include(":downloader")
include(":player")
include(":data")
// ES-168 : génération du Baseline Profile + macrobenchmarks (module de test
// uniquement, jamais embarqué dans l'APK ; voir baselineprofile/).
include(":baselineprofile")

// Demo / officially maintained extensions (legal sources only, spec §21)
include(":demo-extensions:archive-org")

project(":demo-extensions:archive-org").projectDir =
    File(rootDir, "demo-extensions/archive-org")
