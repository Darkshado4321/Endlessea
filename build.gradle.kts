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
        // Maven Central limite parfois les gros android-all de Robolectric
        // (HTTP 429 sur les runners GitHub). Ce miroir public évite ce point
        // unique sans modifier les artefacts ni leurs coordonnées.
        systemProperty("robolectric.dependency.repo.url", "https://repo.huaweicloud.com/repository/maven")
    }
}
