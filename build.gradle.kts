// Endless Sea — root build.gradle.kts
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.baselineprofile) apply false
    // Déclaré à la racine (apply false) comme les autres plugins : sans
    // cela, :baselineprofile résout com.android.test seul dans son
    // classpath, avec un risque de conflit de version AGP.
    alias(libs.plugins.android.test) apply false
}

subprojects {
    tasks.withType<Test>().configureEach {
        maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
        // Robolectric utilise sinon repo1.maven.org directement au runtime,
        // endpoint régulièrement limité (HTTP 429) sur les runners GitHub.
        systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    }
}
