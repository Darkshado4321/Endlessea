package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Plafond de hauteur des boîtes de dialogue.
 *
 * Le défaut corrigé : une vingtaine d'écrans plafonnaient leur contenu
 * avec une valeur écrite en dur, choisie sur un téléphone tenu
 * verticalement. En paysage, un plafond de 680 dp sur un écran de 360 dp
 * de haut n'en est plus un : la boîte déborde et **ses boutons sortent de
 * l'écran**. Le dialogue devient alors impossible à valider comme à
 * annuler.
 */
class DialogMetricsTest {

    @Test
    fun `en paysage le plafond descend sous la valeur souhaitee`() {
        // Téléphone courant en paysage : ~360 dp de haut.
        val max = DialogMetrics.contentMaxHeightDp(screenHeightDp = 360, preferredDp = 680)
        assertThat(max).isLessThan(680)
        assertThat(max).isAtMost(360 - DialogMetrics.RESERVED_DP)
    }

    @Test
    fun `la place du titre et des boutons est toujours reservee`() {
        val hauteurEcran = 700
        val max = DialogMetrics.contentMaxHeightDp(hauteurEcran, preferredDp = 10_000)
        assertThat(max).isEqualTo(hauteurEcran - DialogMetrics.RESERVED_DP)
        // Ce qui reste doit suffire au titre et aux boutons.
        assertThat(hauteurEcran - max).isAtLeast(DialogMetrics.RESERVED_DP)
    }

    @Test
    fun `sur un grand ecran la valeur souhaitee est respectee`() {
        // Une tablette ne doit rien perdre : le réglage reste un plafond,
        // pas une imposition.
        assertThat(DialogMetrics.contentMaxHeightDp(1280, 680)).isEqualTo(680)
        assertThat(DialogMetrics.contentMaxHeightDp(1280, 420)).isEqualTo(420)
    }

    @Test
    fun `un ecran minuscule garde un contenu non nul`() {
        // Sans plancher, la soustraction donnerait zéro ou un négatif et le
        // contenu disparaîtrait entièrement — pire que de déborder.
        val max = DialogMetrics.contentMaxHeightDp(screenHeightDp = 200, preferredDp = 420)
        assertThat(max).isEqualTo(DialogMetrics.MIN_CONTENT_DP)
        assertThat(DialogMetrics.contentMaxHeightDp(0, 420)).isEqualTo(DialogMetrics.MIN_CONTENT_DP)
    }

    @Test
    fun `le resultat ne depasse jamais la valeur souhaitee sur petit ecran`() {
        for (ecran in listOf(240, 320, 360, 480, 640, 800, 1024)) {
            val max = DialogMetrics.contentMaxHeightDp(ecran, 420)
            assertThat(max).isAtMost(420)
            assertThat(max).isAtLeast(DialogMetrics.MIN_CONTENT_DP)
        }
    }
}
