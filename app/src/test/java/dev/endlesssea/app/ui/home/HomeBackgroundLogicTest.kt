package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.components.EsBackgroundLogic
import org.junit.Test

/**
 * §tranche2 (ES-039/040) : logique pure des arrière-plans. Le fichier vit
 * dans les tests accueil (périmètre de la tranche), la logique dans
 * `ui/components/EsBackground.kt`.
 */
class HomeBackgroundLogicTest {

    @Test
    fun `legacy derived matches historical rendering`() {
        assertThat(EsBackgroundLogic.legacyDerived(true, true, true, true)).isEqualTo("image")
        assertThat(EsBackgroundLogic.legacyDerived(false, true, true, true)).isEqualTo("banner")
        // Bannière suivie mais absente : le liquide historique reste visible.
        assertThat(EsBackgroundLogic.legacyDerived(false, true, false, true)).isEqualTo("liquid")
        assertThat(EsBackgroundLogic.legacyDerived(false, false, false, false)).isEqualTo("plain")
    }

    @Test
    fun `effective background config wins only for new variants`() {
        assertThat(EsBackgroundLogic.effective("liquid", "image")).isEqualTo("image")
        assertThat(EsBackgroundLogic.effective(null, "banner")).isEqualTo("banner")
        for (id in listOf("mesh", "cover_halo", "profile_gradient", "amoled", "aurora")) {
            assertThat(EsBackgroundLogic.effective(id, "liquid")).isEqualTo(id)
        }
        assertThat(EsBackgroundLogic.effective("inconnu", "plain")).isEqualTo("plain")
    }

    @Test
    fun `lost local asset falls back cleanly`() {
        assertThat(EsBackgroundLogic.assetState(null) { true })
            .isEqualTo(EsBackgroundLogic.AssetState.MISSING)
        assertThat(EsBackgroundLogic.assetState("  ") { true })
            .isEqualTo(EsBackgroundLogic.AssetState.MISSING)
        assertThat(EsBackgroundLogic.assetState("file:///data/bg.jpg") { it == "/data/bg.jpg" })
            .isEqualTo(EsBackgroundLogic.AssetState.OK)
        assertThat(EsBackgroundLogic.assetState("file:///data/perdu.jpg") { false })
            .isEqualTo(EsBackgroundLogic.AssetState.MISSING)
        assertThat(EsBackgroundLogic.assetState("/data/bg.jpg") { true })
            .isEqualTo(EsBackgroundLogic.AssetState.OK)
        // content/http : tranché au chargement, pas ici.
        assertThat(EsBackgroundLogic.assetState("content://media/1") { false })
            .isEqualTo(EsBackgroundLogic.AssetState.REMOTE_OR_CONTENT)
        assertThat(EsBackgroundLogic.assetState("https://x/bg.jpg") { false })
            .isEqualTo(EsBackgroundLogic.AssetState.REMOTE_OR_CONTENT)
        assertThat(EsBackgroundLogic.lostAssetFallback(showLiquid = true)).isEqualTo("liquid")
        assertThat(EsBackgroundLogic.lostAssetFallback(showLiquid = false)).isEqualTo("plain")
    }

    @Test
    fun `saturation position dim blur params are bounded`() {
        assertThat(EsBackgroundLogic.saturation(emptyMap())).isEqualTo(1f)
        assertThat(EsBackgroundLogic.saturation(mapOf("saturation" to "0.5"))).isEqualTo(0.5f)
        assertThat(EsBackgroundLogic.saturation(mapOf("bg_saturation" to "150"))).isEqualTo(1.5f)
        assertThat(EsBackgroundLogic.saturation(mapOf("saturation" to "99"))).isEqualTo(0.99f)
        assertThat(EsBackgroundLogic.positionBias(emptyMap())).isEqualTo(0f to 0f)
        assertThat(EsBackgroundLogic.positionBias(mapOf("position" to "top"))).isEqualTo(0f to -1f)
        assertThat(EsBackgroundLogic.positionBias(mapOf("bg_position" to "0.5,-2")))
            .isEqualTo(0.5f to -1f)
        assertThat(EsBackgroundLogic.positionBias(mapOf("position" to "nimporte")))
            .isEqualTo(0f to 0f)
        assertThat(EsBackgroundLogic.effectiveDimPercent(35, "image")).isEqualTo(35)
        assertThat(EsBackgroundLogic.effectiveDimPercent(35, "cover_halo")).isEqualTo(60)
        assertThat(EsBackgroundLogic.effectiveDimPercent(200, "image")).isEqualTo(90)
        // Jamais de blur ajouté aux variantes dégradé.
        assertThat(EsBackgroundLogic.effectiveBlurDp(20, "mesh")).isEqualTo(0)
        assertThat(EsBackgroundLogic.effectiveBlurDp(20, "aurora")).isEqualTo(0)
        assertThat(EsBackgroundLogic.effectiveBlurDp(99, "image")).isEqualTo(32)
    }
}
