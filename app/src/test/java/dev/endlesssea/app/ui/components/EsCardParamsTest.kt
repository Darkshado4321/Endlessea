package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-051/052 : variantes, badges par coin, aspect borné. */
class EsCardParamsTest {

    @Test
    fun `new variant from config wins, legacy otherwise exact`() {
        assertThat(EsCardVariants.resolve("glass", "portrait")).isEqualTo("glass")
        assertThat(EsCardVariants.resolve("poster_meta", "exotic")).isEqualTo("poster_meta")
        // Document migration/défauts : le legacy fait foi.
        assertThat(EsCardVariants.resolve("portrait", "exotic")).isEqualTo("exotic")
        assertThat(EsCardVariants.resolve(null, "modern")).isEqualTo("modern")
        assertThat(EsCardVariants.resolve("inconnu", "licorne")).isEqualTo("portrait")
        assertThat(EsCardVariants.resolve(null, null)).isEqualTo("portrait")
    }

    @Test
    fun `each new variant has a distinct default spec`() {
        val specs = EsCardVariants.NEW.map { EsCardVariants.defaultSpecFor(it)!! }
        assertThat(specs.map { it.preset }).containsExactlyElementsIn(EsCardVariants.NEW)
        // Paysage plus large que haut, dense plus étroit que portrait.
        val landscape = EsCardVariants.defaultSpecFor("landscape_rich")!!
        assertThat(landscape.posterAspect).isGreaterThan(1.5f)
        val dense = EsCardVariants.defaultSpecFor("dense_library")!!
        assertThat(dense.width).isLessThan(CardStyleSpec.forPreset("portrait").width)
        assertThat(dense.compact).isTrue()
        assertThat(EsCardVariants.defaultSpecFor("portrait")).isNull()
    }

    @Test
    fun `aspect is bounded and invalid falls back`() {
        assertThat(EsCardParams.boundedAspect(10f, 0.66f)).isEqualTo(EsCardParams.MAX_ASPECT)
        assertThat(EsCardParams.boundedAspect(0.1f, 0.66f)).isEqualTo(EsCardParams.MIN_ASPECT)
        assertThat(EsCardParams.boundedAspect(null, 0.66f)).isWithin(0.001f).of(0.66f)
        assertThat(EsCardParams.boundedAspect(Float.NaN, 0.66f)).isWithin(0.001f).of(0.66f)
        assertThat(EsCardParams.boundedAspect(1.2f, 0.66f)).isWithin(0.001f).of(1.2f)
    }

    @Test
    fun `legacy defaults reproduce current badges and corners`() {
        val spec = CardStyleSpec.forPreset("portrait")
        val params = EsCardParams.fromParams(emptyMap(), "portrait", spec)
        assertThat(params.aspectOverride).isNull()
        assertThat(params.antiSpoiler).isFalse()
        val badges = params.planBadges(
            EsBadgeInput(rating = 8.25, languageLabel = "VF", offline = true),
            spec,
        )
        assertThat(badges.map { it.kind }).containsExactly(
            EsBadgeKind.SCORE, EsBadgeKind.LANGUAGE, EsBadgeKind.OFFLINE,
        ).inOrder()
        assertThat(badges.first { it.kind == EsBadgeKind.SCORE }.corner)
            .isEqualTo(EsCorner.BOTTOM_END)
        assertThat(badges.first { it.kind == EsBadgeKind.LANGUAGE }.corner)
            .isEqualTo(EsCorner.TOP_START)
        // Séparateur décimal dépendant de la locale : on ne fige que le chiffre.
        assertThat(badges.first { it.kind == EsBadgeKind.SCORE }.text).startsWith("8")
    }

    @Test
    fun `badge corners and visibility come from params`() {
        val spec = CardStyleSpec.forPreset("portrait")
        val params = EsCardParams.fromParams(
            mapOf(
                "badge_language_corner" to "bottom_start",
                "show_badge_status" to "true",
                "badge_status_corner" to "top_end",
                "show_badge_offline" to "false",
                "aspect" to "1.5",
                "anti_spoiler" to "true",
            ),
            "portrait",
            spec,
        )
        assertThat(params.aspectOverride).isWithin(0.001f).of(1.5f)
        assertThat(params.antiSpoiler).isTrue()
        val badges = params.planBadges(
            EsBadgeInput(
                rating = 7.0, statusLabel = "En cours",
                languageLabel = "VOSTFR", offline = true,
            ),
            spec,
        )
        assertThat(badges.map { it.kind }).containsExactly(
            EsBadgeKind.SCORE, EsBadgeKind.STATUS, EsBadgeKind.LANGUAGE,
        ).inOrder()
        assertThat(badges.first { it.kind == EsBadgeKind.STATUS }.corner)
            .isEqualTo(EsCorner.TOP_END)
        assertThat(badges.first { it.kind == EsBadgeKind.LANGUAGE }.corner)
            .isEqualTo(EsCorner.BOTTOM_START)
    }

    @Test
    fun `badges csv overrides visibility and missing data hides badge`() {
        val spec = CardStyleSpec.forPreset("dense_library")
        val params = EsCardParams.fromParams(
            mapOf("badges" to "unseen,remaining"),
            "dense_library",
            spec,
        )
        val badges = params.planBadges(
            EsBadgeInput(rating = 9.0, unseenCount = 3, remainingCount = null),
            spec,
        )
        assertThat(badges).hasSize(1)
        assertThat(badges[0].kind).isEqualTo(EsBadgeKind.UNSEEN)
        assertThat(badges[0].text).isEqualTo("3 non vus")
    }

    @Test
    fun `spec master switches still hide score and badges`() {
        val spec = CardStyleSpec.forPreset("cover")
        val params = EsCardParams.fromParams(
            mapOf("badges" to "score,language,offline,unseen"),
            "cover",
            spec,
        )
        val badges = params.planBadges(
            EsBadgeInput(rating = 8.0, languageLabel = "VF", offline = true, unseenCount = 2),
            spec,
        )
        assertThat(badges).isEmpty()
    }

    @Test
    fun `new variants show their defining badges by default`() {
        val spec = EsCardVariants.defaultSpecFor("dense_library")!!
        val params = EsCardParams.fromParams(emptyMap(), "dense_library", spec)
        val badges = params.planBadges(
            EsBadgeInput(rating = 8.0, unseenCount = 1, offline = false),
            spec,
        )
        assertThat(badges.map { it.kind })
            .containsExactly(EsBadgeKind.SCORE, EsBadgeKind.UNSEEN).inOrder()
        assertThat(badges.last().text).isEqualTo("1 non vu")
        assertThat(badges.last().corner).isEqualTo(EsCorner.TOP_END)
    }

    @Test
    fun `availability badge shows by default and hides without label`() {
        val spec = CardStyleSpec.forPreset("portrait")
        val params = EsCardParams.fromParams(emptyMap(), "portrait", spec)
        val badges = params.planBadges(
            EsBadgeInput(availabilityLabel = "En cours"),
            spec,
        )
        assertThat(badges.map { it.kind })
            .containsExactly(EsBadgeKind.AVAILABILITY)
        assertThat(badges.first().corner).isEqualTo(EsCorner.TOP_END)
        assertThat(
            params.planBadges(EsBadgeInput(), spec),
        ).isEmpty()
    }
}
