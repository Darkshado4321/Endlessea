package dev.endlesssea.app.navigation

import android.content.res.Configuration
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** ES-160 / ES-162 : classification TV, WindowSizeClass, rail, plafonds. */
class EsFormFactorTest {

    @Test
    fun `mode ui television est une tv`() {
        assertThat(
            EsFormFactor.isTelevision(
                Configuration.UI_MODE_TYPE_TELEVISION,
                hasLeanback = false,
                hasTouchscreen = true,
            ),
        ).isTrue()
    }

    @Test
    fun `leanback sans tactile est une tv, avec tactile non`() {
        assertThat(
            EsFormFactor.isTelevision(
                Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = true,
                hasTouchscreen = false,
            ),
        ).isTrue()
        assertThat(
            EsFormFactor.isTelevision(
                Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = true,
                hasTouchscreen = true,
            ),
        ).isFalse()
        assertThat(
            EsFormFactor.isTelevision(
                Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = false,
            ),
        ).isFalse()
    }

    @Test
    fun `bornes window size class officielles`() {
        assertThat(EsFormFactor.widthClassOf(599)).isEqualTo(WindowWidthSizeClass.Compact)
        assertThat(EsFormFactor.widthClassOf(600)).isEqualTo(WindowWidthSizeClass.Medium)
        assertThat(EsFormFactor.widthClassOf(839)).isEqualTo(WindowWidthSizeClass.Medium)
        assertThat(EsFormFactor.widthClassOf(840)).isEqualTo(WindowWidthSizeClass.Expanded)
        assertThat(EsFormFactor.heightClassOf(479)).isEqualTo(WindowHeightSizeClass.Compact)
        assertThat(EsFormFactor.heightClassOf(480)).isEqualTo(WindowHeightSizeClass.Medium)
        assertThat(EsFormFactor.heightClassOf(899)).isEqualTo(WindowHeightSizeClass.Medium)
        assertThat(EsFormFactor.heightClassOf(900)).isEqualTo(WindowHeightSizeClass.Expanded)
    }

    private fun resolve(width: Int, height: Int, tv: Boolean = false) = EsFormFactor.resolve(
        uiModeType = if (tv) {
            Configuration.UI_MODE_TYPE_TELEVISION
        } else {
            Configuration.UI_MODE_TYPE_NORMAL
        },
        hasLeanback = tv,
        hasTouchscreen = !tv,
        hasDirectionalInput = tv,
        widthDp = width,
        heightDp = height,
    )

    @Test
    fun `tv force le rail, tablette respecte le choix`() {
        val tv = resolve(1920, 1080, tv = true)
        NavPlacement.entries.forEach { chosen ->
            assertThat(EsFormFactor.effectivePlacement(tv, chosen))
                .isEqualTo(NavPlacement.RAIL)
        }
        val tablet = resolve(1280, 800)
        NavPlacement.entries.forEach { chosen ->
            assertThat(EsFormFactor.effectivePlacement(tablet, chosen)).isEqualTo(chosen)
        }
    }

    @Test
    fun `deux panneaux et plafonds selon la taille`() {
        val phone = resolve(400, 800)
        assertThat(phone.twoPane).isFalse()
        assertThat(phone.readingColumnMaxDp).isNull()
        assertThat(phone.tvOverscanDp).isEqualTo(0)

        val foldable = resolve(720, 840)
        assertThat(foldable.isMediumWidth).isTrue()
        assertThat(foldable.twoPane).isFalse()
        assertThat(foldable.readingColumnMaxDp).isEqualTo(680)

        val tablet = resolve(1280, 800)
        assertThat(tablet.twoPane).isTrue()
        assertThat(tablet.readingColumnMaxDp).isEqualTo(760)

        val tv = resolve(1920, 1080, tv = true)
        assertThat(tv.twoPane).isTrue()
        assertThat(tv.readingColumnMaxDp).isEqualTo(880)
        assertThat(tv.tvOverscanDp).isEqualTo(24)
    }

    @Test
    fun `zoom de focus coupe en mouvement reduit`() {
        val tv = resolve(1920, 1080, tv = true)
        assertThat(tv.focusScale(motionEnabled = true)).isEqualTo(1.06f)
        assertThat(tv.focusScale(motionEnabled = false)).isEqualTo(1f)
        val phone = resolve(400, 800)
        assertThat(phone.focusScale(motionEnabled = true)).isEqualTo(1.03f)
        assertThat(phone.focusScale(motionEnabled = false)).isEqualTo(1f)
    }

    @Test
    fun `dimensions invalides bornees`() {
        val f = resolve(0, -5)
        assertThat(f.widthDp).isEqualTo(1)
        assertThat(f.heightDp).isEqualTo(1)
    }
}
