package dev.endlesssea.app.ui.player

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.endlesssea.player.CinemaPicturePreset
import org.junit.Test

/** §image — les sept prereglages doivent etre atteignables ET distincts. */
class CinemaPresetApplierTest {

    @Test
    fun `chaque prereglage reste dans les bornes des preferences`() {
        CinemaPicturePreset.entries.forEach { preset ->
            val v = CinemaPresetApplier.valuesFor(preset)
            assertWithMessage("luminosite de %s", preset.id).that(v.brightness).isAtLeast(-1f)
            assertWithMessage("luminosite de %s", preset.id).that(v.brightness).isAtMost(1f)
            assertWithMessage("contraste de %s", preset.id).that(v.contrast).isAtLeast(0f)
            assertWithMessage("contraste de %s", preset.id).that(v.contrast).isAtMost(2f)
            assertWithMessage("saturation de %s", preset.id).that(v.saturation).isAtLeast(-1f)
            assertWithMessage("saturation de %s", preset.id).that(v.saturation).isAtMost(1f)
            assertWithMessage("gamma de %s", preset.id).that(v.gamma).isAtLeast(0.1f)
            assertWithMessage("gamma de %s", preset.id).that(v.gamma).isAtMost(4f)
            assertWithMessage("temperature de %s", preset.id).that(v.temperature).isAtLeast(-1f)
            assertWithMessage("temperature de %s", preset.id).that(v.temperature).isAtMost(1f)
            assertWithMessage("nettete de %s", preset.id).that(v.sharpness).isAtLeast(0f)
            assertWithMessage("nettete de %s", preset.id).that(v.sharpness).isAtMost(2f)
            assertWithMessage("vignette de %s", preset.id).that(v.vignette).isAtLeast(0f)
            assertWithMessage("vignette de %s", preset.id).that(v.vignette).isAtMost(1f)
        }
    }

    @Test
    fun `les prereglages ont des identifiants et libelles uniques`() {
        val ids = CinemaPicturePreset.entries.map { it.id }
        val labels = CinemaPicturePreset.entries.map { it.label }
        assertThat(ids).containsNoDuplicates()
        assertThat(labels).containsNoDuplicates()
    }

    @Test
    fun `deux prereglages ne produisent pas le meme reglage`() {
        // Un catalogue ou deux puces donnent la meme image serait un menu
        // qui ment : l'utilisateur croirait changer quelque chose.
        val vus = mutableMapOf<CinemaPresetApplier.PrefValues, String>()
        CinemaPicturePreset.entries.forEach { preset ->
            val v = CinemaPresetApplier.valuesFor(preset)
            val deja = vus.put(v, preset.id)
            assertWithMessage("%s et %s donnent la meme image", deja, preset.id).that(deja).isNull()
        }
    }

    @Test
    fun `appliquer un prereglage le rend actif`() {
        CinemaPicturePreset.entries.forEach { preset ->
            val applique = CinemaPresetApplier.valuesFor(preset)
            assertWithMessage("puce allumee apres %s", preset.id)
                .that(CinemaPresetApplier.activePreset(applique))
                .isEqualTo(preset)
        }
    }

    @Test
    fun `un ecart minuscule garde la puce allumee`() {
        // Les valeurs transitent par des curseurs et un stockage Float :
        // exiger l'egalite stricte eteindrait la puce sans raison visible.
        val cinema = CinemaPresetApplier.valuesFor(CinemaPicturePreset.CINEMA)
        val presque = cinema.copy(contrast = cinema.contrast + 0.002f)
        assertThat(CinemaPresetApplier.activePreset(presque)).isEqualTo(CinemaPicturePreset.CINEMA)
    }

    @Test
    fun `un reglage manuel eteint toutes les puces`() {
        val cinema = CinemaPresetApplier.valuesFor(CinemaPicturePreset.CINEMA)
        val bricole = cinema.copy(saturation = 0.73f, vignette = 0.41f)
        assertThat(CinemaPresetApplier.activePreset(bricole)).isNull()
    }

    @Test
    fun `le prereglage Original remet des valeurs neutres`() {
        val v = CinemaPresetApplier.valuesFor(CinemaPicturePreset.ORIGINAL)
        assertThat(v.brightness).isEqualTo(0f)
        assertThat(v.saturation).isEqualTo(0f)
        assertThat(v.vignette).isEqualTo(0f)
        assertThat(v.sharpness).isEqualTo(0f)
    }
}
