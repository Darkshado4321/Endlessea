package dev.endlesssea.app.ui.player

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Test

/**
 * §plantage-egaliseur — « $boostPercent % (+%.1f dB)" » faisait planter l'app dès
 * l'ouverture du panneau Audio/Égaliseur : le « % » littéral n'était pas doublé,
 * Java lisait « (+ » comme des drapeaux de format et levait
 * IllegalFormatFlagsException. Ce test fige la chaîne corrigée.
 */
class BoostLabelFormatTest {

    private fun label(boostPercent: Int, gainDb: Double) =
        String.format(Locale.US, "%d %% (%+.1f dB)", boostPercent, gainDb)

    @Test
    fun `le pourcentage litteral ne fait plus planter le formateur`() {
        assertThat(label(150, 3.5)).isEqualTo("150 % (+3.5 dB)")
    }

    @Test
    fun `un gain nul reste signe`() {
        assertThat(label(100, 0.0)).isEqualTo("100 % (+0.0 dB)")
    }

    @Test
    fun `toutes les valeurs du curseur se formatent sans exception`() {
        for (pct in 100..200) {
            val db = 20.0 * kotlin.math.log10(pct / 100.0)
            assertThat(label(pct, db)).contains("dB")
        }
    }
}
