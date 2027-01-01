package dev.endlesssea.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Génère le Baseline Profile du parcours de démarrage (ES-168).
 *
 * Volontairement limité au lancement jusqu'à la première image stable :
 * l'application ne fournit aucun contenu par défaut, donc aucun parcours
 * scroll/fiche ne peut être scripté sans données de l'utilisateur.
 * Étendre ce parcours supposera un jeu de données de test local explicite.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generateStartupProfile() {
        rule.collectBaselineProfile(
            packageName = TARGET_PACKAGE,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
        }
    }

    companion object {
        /** Paquet de la variante non minifiée release (sans suffixe.debug). */
        const val TARGET_PACKAGE = "dev.endlesssea.app"
    }
}
