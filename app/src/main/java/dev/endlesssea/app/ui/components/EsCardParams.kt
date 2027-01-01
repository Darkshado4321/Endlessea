package dev.endlesssea.app.ui.components

/**
 * §es-051/052 (tranche 2) — variantes de carte supplémentaires et badges
 * par coin, en logique **pure** (aucun Compose, aucun flow) pour être
 * testable sans appareil.
 *
 * Rétrocompatibilité : [CardStyleSpec] n'est pas modifié (fichier d'un
 * autre périmètre cette tranche). Les champs qui lui manquent — mode,
 * aspect libre, coins des badges autres que la note, anti-spoiler —
 * vivent dans les `params` de la famille `card` du document UI
 * ([dev.endlesssea.app.ui.config.ResolvedUiConfig.params]) :
 *
 *  - `aspect`: proportion libre largeur/hauteur de l'affiche, bornée
 *    par [boundedAspect]; absent = proportion du spec (comportement
 *    actuel exact).
 *  - `anti_spoiler`: `true` masque affiche et titre des items marqués
 *    spoiler ; défaut `false`.
 *  - `badge_<genre>_corner`: `top_start|top_end|bottom_start|
 *    bottom_end|none` pour score/status/remaining/source/language/
 *    offline/unseen. Défauts = placement actuel (langue et hors-ligne
 *    en haut à gauche, note au coin du spec).
 *  - `show_badge_<genre>`: visibilité par genre. Défauts = actuels
 *    pour les variantes legacy (langue + hors-ligne + note) ; les
 *    nouvelles variantes montrent en plus les genres qui les définissent.
 *  - `badges`: liste CSV des genres visibles, prioritaire sur les
 *    `show_badge_*` quand elle est présente.
 *
 * Aucune donnée nouvelle n'est cherchée : un badge n'apparaît que si
 * l'item porte déjà l'information (voir [EsBadgeInput]).
 */
object EsCardVariants {
    /** Variantes déjà rendues avant la tranche 2 (réglage legacy). */
    val LEGACY: Set<String> = setOf(
        "portrait", "exotic", "minimal_exotic", "modern", "list", "cover",
    )

    /** Nouvelles variantes tranche 2 (ES-052), rendues par EsCardVariants.kt. */
    val NEW: Set<String> = setOf(
        "landscape_rich", "dense_library", "m3_expressive", "glass", "poster_meta",
    )

    val ALL: Set<String> = LEGACY + NEW

    /**
     * Variante effective d'une carte.
     *
     * Une nouvelle variante ne peut venir que du document UI (le réglage
     * legacy ne connaît pas ces identifiants) : si le document en choisit
     * une, elle gagne. Sinon le réglage legacy fait foi **exactement**
     * comme avant — un document issu de la migration ou des défauts ne
     * change donc rien à l'écran, même si le miroir legacy du document
     * n'a pas encore été rafraîchi.
     */
    fun resolve(configChoice: String?, legacyStyle: String?): String = when {
        configChoice in NEW -> configChoice!!
        legacyStyle in ALL -> legacyStyle!!
        configChoice in ALL -> configChoice!!
        else -> "portrait"
    }

    /**
     * Spec par défaut d'une nouvelle variante, ou null pour une variante
     * legacy (dont le spec vient de [CardStyleSpec.forPreset] / du
     * réglage fin). Utilisé seulement quand aucun réglage fin ne porte
     * déjà sur cette variante.
     */
    fun defaultSpecFor(variant: String): CardStyleSpec? = when (variant) {
        // Paysage riche : bannière 16:9, bandeau titre + méta dessous.
        "landscape_rich" -> CardStyleSpec(
            preset = variant, width = 260f, posterHeight = 260f * 9f / 16f,
            captionHeight = 56f, titleLines = 1,
        )
        // Dense bibliothèque : petite affiche, titre une ligne, compact.
        "dense_library" -> CardStyleSpec(
            preset = variant, width = 96f, posterHeight = 144f,
            captionHeight = 34f, titleLines = 1, compact = true,
        )
        // M3 expressive : grands arrondis, conteneur tonal sous l'affiche.
        "m3_expressive" -> CardStyleSpec(
            preset = variant, width = 140f, posterHeight = 190f,
            captionHeight = 64f, titleLines = 2, roundness = 1.6f,
        )
        // Verre : affiche pleine, panneau translucide en surimpression.
        "glass" -> CardStyleSpec(
            preset = variant, width = 132f, posterHeight = 198f,
            captionHeight = 0f, titleLines = 2,
        )
        // Poster + méta : affiche à gauche, colonne d'informations.
        "poster_meta" -> CardStyleSpec(
            preset = variant, width = 320f, posterHeight = 150f,
            captionHeight = 0f, titleLines = 2,
        )
        else -> null
    }

    /** Largeur de colonne conseillée pour une variante (grilles). */
    fun columnWidthDp(variant: String, spec: CardStyleSpec, cardScale: Float): Float =
        (defaultSpecFor(variant)?.width ?: spec.width) * cardScale.coerceIn(0.75f, 1.6f)
}

/** Coin d'affiche où poser un badge. NONE = masqué. */
enum class EsCorner {
    TOP_START, TOP_END, BOTTOM_START, BOTTOM_END, NONE;

    companion object {
        fun parse(raw: String?, fallback: EsCorner): EsCorner = when (raw?.trim()?.lowercase()) {
            "top_start", "topstart", "tl" -> TOP_START
            "top_end", "topend", "tr" -> TOP_END
            "bottom_start", "bottomstart", "bl" -> BOTTOM_START
            "bottom_end", "bottomend", "br" -> BOTTOM_END
            "none", "hidden", "off" -> NONE
            else -> fallback
        }

        fun fromSpec(corner: CardStyleSpec.Corner): EsCorner = when (corner) {
            CardStyleSpec.Corner.TOP_START -> TOP_START
            CardStyleSpec.Corner.TOP_END -> TOP_END
            CardStyleSpec.Corner.BOTTOM_START -> BOTTOM_START
            CardStyleSpec.Corner.BOTTOM_END -> BOTTOM_END
            CardStyleSpec.Corner.NONE -> NONE
        }
    }
}

/** Genres de badges posables sur une affiche (ES-051). */
enum class EsBadgeKind(val paramName: String) {
    SCORE("score"),
    STATUS("status"),
    REMAINING("remaining"),
    SOURCE("source"),
    LANGUAGE("language"),
    OFFLINE("offline"),
    UNSEEN("unseen"),
    /** §tranche14-O : disponibilité locale (en cours / à voir / bibliothèque). */
    AVAILABILITY("availability"),
}

/**
 * Données déjà présentes sur un item, candidates aux badges. Tout champ
 * absent (null / vide / ≤ 0) supprime simplement son badge : aucun
 * fetch, aucune valeur inventée.
 */
data class EsBadgeInput(
    val rating: Double? = null,
    val statusLabel: String? = null,
    /** Épisodes restants annoncés par la source, si connus. */
    val remainingCount: Int? = null,
    val sourceName: String? = null,
    /** « VF » / « VOSTFR » déjà déduit des langues audio. */
    val languageLabel: String? = null,
    val offline: Boolean = false,
    /** Épisodes non vus calculés localement (bibliothèque). */
    val unseenCount: Int? = null,
    /** Libellé de disponibilité déjà calculé, null = aucun badge. */
    val availabilityLabel: String? = null,
)

/** Un badge prêt à poser : genre, texte, coin. */
data class EsBadge(val kind: EsBadgeKind, val text: String, val corner: EsCorner)

/** Paramètres de carte résolus depuis les params du document UI. */
data class EsCardParams(
    /** Aspect libre borné, ou null = proportion du spec. */
    val aspectOverride: Float? = null,
    val antiSpoiler: Boolean = false,
    val badgeCorners: Map<EsBadgeKind, EsCorner> = emptyMap(),
    val shownBadges: Set<EsBadgeKind> = emptySet(),
) {
    fun cornerOf(kind: EsBadgeKind): EsCorner = badgeCorners[kind] ?: EsCorner.NONE

    /**
     * Plan de badges pour un item. L'ordre de la liste est stable
     * (ordre des genres) ; le rendu regroupe par coin en conservant
     * cet ordre dans chaque pile.
     *
     * [spec] reste maître de la note (`showScore` + coin) et du master
     * `showBadge` pour les autres genres, comme avant : un réglage fin
     * existant qui masque les badges continue de les masquer.
     */
    fun planBadges(input: EsBadgeInput, spec: CardStyleSpec): List<EsBadge> {
        val out = mutableListOf<EsBadge>()
        for (kind in EsBadgeKind.entries) {
            if (kind !in shownBadges) continue
            val corner = cornerOf(kind)
            if (corner == EsCorner.NONE) continue
            if (kind == EsBadgeKind.SCORE) {
                if (!spec.showScore) continue
                // Note 0.0 affichée comme avant ; seul NaN/infini est écarté.
                val note = input.rating?.takeIf { it.isFinite() } ?: continue
                out += EsBadge(kind, "%.1f".format(note), corner)
                continue
            }
            if (!spec.showBadge) continue
            val text = when (kind) {
                EsBadgeKind.STATUS -> input.statusLabel?.takeIf { it.isNotBlank() }
                EsBadgeKind.REMAINING -> input.remainingCount?.takeIf { it > 0 }
                    ?.let { if (it == 1) "1 restant" else "$it restants" }
                EsBadgeKind.SOURCE -> input.sourceName?.takeIf { it.isNotBlank() }
                EsBadgeKind.LANGUAGE -> input.languageLabel?.takeIf { it.isNotBlank() }
                EsBadgeKind.OFFLINE -> if (input.offline) "Hors ligne" else null
                EsBadgeKind.UNSEEN -> input.unseenCount?.takeIf { it > 0 }
                    ?.let { if (it == 1) "1 non vu" else "$it non vus" }
                EsBadgeKind.AVAILABILITY -> input.availabilityLabel?.takeIf { it.isNotBlank() }
                EsBadgeKind.SCORE -> null // traité ci-dessus
            } ?: continue
            out += EsBadge(kind, text, corner)
        }
        return out
    }

    companion object {
        /** Bornes de l'aspect libre : ni bandeau illisible ni tour. */
        const val MIN_ASPECT = 0.45f
        const val MAX_ASPECT = 2.4f

        /** Aspect borné ; valeur absente/invalide = repli borné aussi. */
        fun boundedAspect(raw: Float?, fallback: Float): Float {
            val safeFallback = fallback.takeIf { it.isFinite() && it > 0f } ?: (2f / 3f)
            val value = raw?.takeIf { it.isFinite() && it > 0f } ?: return safeFallback
                .coerceIn(MIN_ASPECT, MAX_ASPECT)
            return value.coerceIn(MIN_ASPECT, MAX_ASPECT)
        }

        /** Genres visibles par défaut selon la variante. */
        fun defaultShownBadges(variant: String): Set<EsBadgeKind> = when (variant) {
            "landscape_rich" -> setOf(
                EsBadgeKind.SCORE, EsBadgeKind.STATUS, EsBadgeKind.SOURCE,
                EsBadgeKind.LANGUAGE, EsBadgeKind.OFFLINE, EsBadgeKind.AVAILABILITY,
            )
            "dense_library" -> setOf(
                EsBadgeKind.SCORE, EsBadgeKind.UNSEEN,
                EsBadgeKind.LANGUAGE, EsBadgeKind.OFFLINE, EsBadgeKind.AVAILABILITY,
            )
            "m3_expressive", "glass" -> setOf(
                EsBadgeKind.SCORE, EsBadgeKind.STATUS,
                EsBadgeKind.LANGUAGE, EsBadgeKind.OFFLINE, EsBadgeKind.AVAILABILITY,
            )
            "poster_meta" -> setOf(
                EsBadgeKind.SCORE, EsBadgeKind.LANGUAGE,
                EsBadgeKind.OFFLINE, EsBadgeKind.AVAILABILITY, EsBadgeKind.UNSEEN,
            )
            // Legacy : exactement l'existant (note + langue + hors-ligne).
            else -> setOf(EsBadgeKind.SCORE, EsBadgeKind.LANGUAGE, EsBadgeKind.OFFLINE, EsBadgeKind.AVAILABILITY)
        }

        /** Coin par défaut de chaque genre (legacy = placement actuel). */
        fun defaultCorner(kind: EsBadgeKind, spec: CardStyleSpec): EsCorner = when (kind) {
            EsBadgeKind.SCORE -> EsCorner.fromSpec(spec.scoreCorner)
            EsBadgeKind.LANGUAGE, EsBadgeKind.OFFLINE, EsBadgeKind.STATUS -> EsCorner.TOP_START
            EsBadgeKind.SOURCE, EsBadgeKind.UNSEEN, EsBadgeKind.AVAILABILITY -> EsCorner.TOP_END
            EsBadgeKind.REMAINING -> EsCorner.BOTTOM_START
        }

        /**
         * Résout les params du document pour une variante. Map vide =
         * comportement actuel exact pour les variantes legacy.
         */
        fun fromParams(
            params: Map<String, String>,
            variant: String,
            spec: CardStyleSpec,
        ): EsCardParams {
            val aspect = params["aspect"]?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { boundedAspect(it, spec.posterAspect) }
            val antiSpoiler = params["anti_spoiler"]?.toBooleanStrictOrNull() ?: false

            val corners = EsBadgeKind.entries.associateWith { kind ->
                EsCorner.parse(
                    params["badge_${kind.paramName}_corner"],
                    defaultCorner(kind, spec),
                )
            }

            val csv = params["badges"]?.split(',')
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotEmpty() }
            val shown = if (csv != null) {
                EsBadgeKind.entries.filter { it.paramName in csv }.toSet()
            } else {
                val base = defaultShownBadges(variant).toMutableSet()
                for (kind in EsBadgeKind.entries) {
                    when (params["show_badge_${kind.paramName}"]?.toBooleanStrictOrNull()) {
                        true -> base += kind
                        false -> base -= kind
                        null -> Unit
                    }
                }
                base
            }
            return EsCardParams(
                aspectOverride = aspect,
                antiSpoiler = antiSpoiler,
                badgeCorners = corners,
                shownBadges = shown,
            )
        }
    }
}
