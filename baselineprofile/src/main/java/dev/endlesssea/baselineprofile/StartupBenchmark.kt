package dev.endlesssea.baselineprofile

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmark de démarrage à froid (ES-168) : budget suivi en interne,
 * comparaison sans/avec Baseline Profile une fois celui-ci généré.
 *
 * Lancement (appareil API 29+ recommandé) :
 *./gradlew:baselineprofile:connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun startupColdNoCompilation() = startup(CompilationMode.None())

    @Test
    fun startupColdBaselineProfile() = startup(CompilationMode.Partial())

    private fun startup(compilationMode: CompilationMode) {
        rule.measureRepeated(
            packageName = BaselineProfileGenerator.TARGET_PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = compilationMode,
            iterations = 5,
            startupMode = StartupMode.COLD,
            setupBlock = { pressHome() },
        ) {
            startActivityAndWait()
        }
    }
}
