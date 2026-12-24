package dev.endlesssea.app.max13h

/**
 * §chantier H — Idées d'apps fermées/propriétaires, au niveau des idées
 * d'interface/fonctionnalités connues publiquement uniquement.
 *
 * Aucun code, aucun asset, aucun design protégé n'est repris ; aucun
 * contournement. Chaque logique ci-dessous est une réinterprétation
 * originale pour EndlessSea, locale et opt-in, qui corrige au passage le
 * défaut public associé (voir rapport 13-parts/H). Ces logiques pures ne
 * sont exposées dans l'interface que branchées par un écran propriétaire ;
 * à défaut, elles restent documentées sans contrôle fantôme.
 */

// ---------------------------------------------------------------------------
// 1. Hygiène « Reprendre » (idée : retirer de la rangée sans effacer
//    l'historique — références). Défaut corrigé : chez les
//    fermées, retirer ≠ oublier est souvent confus ou irréversible.
//    Ici trois états distincts et réversibles, l'historique intact.
// ---------------------------------------------------------------------------

enum class ResumeShelfState(val labelFr: String) {
    VISIBLE("Dans Reprendre"),
    HIDDEN_FROM_SHELF("Retiré de la rangée (historique conservé)"),
    PINNED("Épinglé en tête de Reprendre"),
}

data class ResumeShelfItem(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val state: ResumeShelfState = ResumeShelfState.VISIBLE,
)

object ResumeShelfHygiene {

    /** Rangée affichée : épinglés d'abord, puis récence ; masqués exclus. */
    fun shelf(items: List<ResumeShelfItem>): List<ResumeShelfItem> = items
        .filter { it.state != ResumeShelfState.HIDDEN_FROM_SHELF }
        .sortedWith(
            compareBy<ResumeShelfItem> { if (it.state == ResumeShelfState.PINNED) 0 else 1 }
                .thenByDescending { it.updatedAtMs }
                .thenBy { it.title.lowercase() },
        )

    /** Bascule réversible : masquer ne touche ni historique ni progression. */
    fun toggleHidden(item: ResumeShelfItem): ResumeShelfItem = item.copy(
        state = if (item.state == ResumeShelfState.HIDDEN_FROM_SHELF) {
            ResumeShelfState.VISIBLE
        } else {
            ResumeShelfState.HIDDEN_FROM_SHELF
        },
    )

    fun togglePinned(item: ResumeShelfItem): ResumeShelfItem = item.copy(
        state = if (item.state == ResumeShelfState.PINNED) {
            ResumeShelfState.VISIBLE
        } else {
            ResumeShelfState.PINNED
        },
    )
}

// ---------------------------------------------------------------------------
// 2. Expiration douce des téléchargements (idée : téléchargements qui
//    expirent — références). Défaut corrigé : suppression
//    silencieuse. Ici : jamais de suppression automatique, seulement un
//    avertissement daté et un choix explicite ; « garder » repousse.
// ---------------------------------------------------------------------------

enum class DownloadExpiryAction(val labelFr: String) {
    KEEP_QUIET("Rien à signaler"),
    WARN_SOON("Prévenir : expiration proche"),
    ASK_DECISION("Demander : garder ou libérer ?"),
}

data class DownloadExpiryPlan(
    val action: DownloadExpiryAction,
    val daysLeft: Long?,
    val messageFr: String,
)

object DownloadExpiryPlanner {

    /**
     * [downloadedAtMs] date du téléchargement, [retentionDays] durée
     * choisie par l'utilisateur (≤ 0 = jamais d'expiration, défaut sain).
     * Même expiré, on demande — on ne supprime pas.
     */
    fun plan(downloadedAtMs: Long, nowMs: Long, retentionDays: Int): DownloadExpiryPlan {
        if (retentionDays <= 0) {
            return DownloadExpiryPlan(
                DownloadExpiryAction.KEEP_QUIET, null,
                "Aucune expiration : ce téléchargement reste jusqu'à votre décision.",
            )
        }
        val ageDays = ((nowMs - downloadedAtMs).coerceAtLeast(0L)) / 86_400_000L
        val left = retentionDays - ageDays
        return when {
            left > 7 -> DownloadExpiryPlan(
                DownloadExpiryAction.KEEP_QUIET, left,
                "Encore $left jour(s) avant l'échéance choisie.",
            )
            left >= 0 -> DownloadExpiryPlan(
                DownloadExpiryAction.WARN_SOON, left,
                "Échéance dans $left jour(s) : « garder » la repoussera, rien ne sera supprimé seul.",
            )
            else -> DownloadExpiryPlan(
                DownloadExpiryAction.ASK_DECISION, left,
                "Échéance dépassée de ${-left} jour(s) : garder ou libérer l'espace ? À vous de choisir.",
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Suivant expliqué (idée : autoplay/file intelligente — la référence/
//    la référence). Défauts corrigés : enchaînement opaque et sans fin.
//    Ici : une seule proposition, raison affichée, refus mémorisé
//    localement qui fait reculer la catégorie refusée.
// ---------------------------------------------------------------------------

data class NextUpCandidate(
    val id: String,
    val title: String,
    /** Raison lisible obligatoire : pas de proposition opaque. */
    val reasonFr: String,
    val category: String,
)

data class NextUpProposal(
    val candidate: NextUpCandidate?,
    val explanationFr: String,
)

object NextUpExplained {

    /**
     * [refusedCategories]: catégories refusées récemment par
     * l'utilisateur (mémoire locale de l'appelant). Un candidat d'une
     * catégorie refusée n'est proposé qu'en dernier recours, et c'est dit.
     */
    fun propose(
        candidates: List<NextUpCandidate>,
        refusedCategories: Set<String> = emptySet(),
    ): NextUpProposal {
        val valid = candidates.filter { it.reasonFr.isNotBlank() }
        if (valid.isEmpty()) {
            return NextUpProposal(
                null,
                "Aucune proposition : sans raison affichable, on n'enchaîne pas.",
            )
        }
        val fresh = valid.firstOrNull { it.category !in refusedCategories }
        return if (fresh != null) {
            NextUpProposal(fresh, "Suivant proposé : ${fresh.reasonFr}. Refusable, rien ne démarre seul.")
        } else {
            val fallback = valid.first()
            NextUpProposal(
                fallback,
                "Seules des catégories déjà refusées restent ; proposition affichée " +
                    "sans enchaînement automatique : ${fallback.reasonFr}.",
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Confort de sous-titres par contexte (idée : styles de sous-titres
//    système — références). Défaut corrigé : un seul réglage
//    pour téléphone proche et TV lointaine. Ici : taille relative selon
//    la distance déclarée, bornée, prévisualisable avant application.
// ---------------------------------------------------------------------------

enum class ViewingDistance(val labelFr: String, val scale: Double) {
    CLOSE("Près (téléphone)", 1.0),
    COUCH("Canapé (tablette / petit écran)", 1.25),
    FAR_TV("Loin (TV)", 1.6),
}

data class SubtitleComfort(
    val scale: Double,
    /** Aperçu textuel de ce qui change, avant tout réglage réel. */
    val previewFr: String,
)

object SubtitleComfortResolver {

    fun resolve(baseScale: Double, distance: ViewingDistance): SubtitleComfort {
        val scale = (baseScale.coerceIn(0.6, 2.0) * distance.scale).coerceIn(0.6, 2.4)
        val percent = (scale * 100).toInt()
        return SubtitleComfort(
            scale = scale,
            previewFr = "Aperçu ${distance.labelFr} : sous-titres à $percent % " +
                "de la taille de base, fond et contour inchangés.",
        )
    }
}

// ---------------------------------------------------------------------------
// 5. Filtre d'âge par profil (idée : profils enfants / contrôle parental
//    — références Home). Défaut corrigé : classification
//    opaque. Ici : règle lisible, titre sans classification = traité
//    avec prudence et c'est dit, jamais de blocage silencieux.
// ---------------------------------------------------------------------------

enum class AgeGateDecision(val labelFr: String) {
    ALLOWED("Autorisé pour ce profil"),
    BLOCKED_KNOWN_RATING("Bloqué : classification au-dessus de la limite du profil"),
    BLOCKED_UNKNOWN_RATING("Masqué par prudence : classification inconnue"),
}

object AgeGateFilter {

    /**
     * [ratingAge] âge minimal connu du titre (null = inconnu),
     * [profileMaxAge] limite du profil (null = profil sans limite).
     */
    fun decide(ratingAge: Int?, profileMaxAge: Int?): AgeGateDecision = when {
        profileMaxAge == null -> AgeGateDecision.ALLOWED
        ratingAge == null -> AgeGateDecision.BLOCKED_UNKNOWN_RATING
        ratingAge <= profileMaxAge -> AgeGateDecision.ALLOWED
        else -> AgeGateDecision.BLOCKED_KNOWN_RATING
    }
}
