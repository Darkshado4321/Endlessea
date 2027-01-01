package dev.endlesssea.app.max13h

import kotlin.math.max
import kotlin.math.sqrt

/**
 * §chantier H (inédit transverse) — Prévision de stockage honnête et
 * santé des téléchargements expliquée.
 *
 * Les apps fermées affichent un compteur d'espace sans contexte, ou
 * suppriment des téléchargements sans prévenir. Ici : à partir du rythme
 * local réel (octets téléchargés par jour, fournis par l'appelant) et de
 * l'espace libre, on estime un horizon **avec son incertitude** (variance
 * du rythme) et on ne crie jamais au loup quand les données sont maigres.
 * Aucune suppression n'est déclenchée par cette logique.
 */
enum class ForecastConfidence(val labelFr: String) {
    INSUFFICIENT("Données insuffisantes"),
    LOW("Estimation fragile (rythme irrégulier)"),
    MEDIUM("Estimation indicative"),
    HIGH("Estimation stable"),
}

data class StorageForecast(
    /** Jours avant saturation au rythme actuel, null si non calculable. */
    val daysUntilFull: Long?,
    val bytesPerDay: Long,
    val confidence: ForecastConfidence,
    val explanationFr: String,
)

object StorageForecastEngine {

    /**
     * [dailyBytes]: octets téléchargés par jour sur la fenêtre observée
     * (zéros inclus). [freeBytes]: espace libre actuel.
     */
    fun forecast(dailyBytes: List<Long>, freeBytes: Long): StorageForecast {
        val days = dailyBytes.map { max(0L, it) }
        if (days.size < 3 || freeBytes <= 0L) {
            return StorageForecast(
                daysUntilFull = null,
                bytesPerDay = 0L,
                confidence = ForecastConfidence.INSUFFICIENT,
                explanationFr = "Pas assez de jours observés pour prévoir le stockage.",
            )
        }
        val mean = days.average()
        if (mean <= 0.0) {
            return StorageForecast(
                daysUntilFull = null,
                bytesPerDay = 0L,
                confidence = ForecastConfidence.MEDIUM,
                explanationFr = "Aucun téléchargement sur la fenêtre : le stockage ne bouge pas.",
            )
        }
        val variance = days.sumOf { (it - mean) * (it - mean) } / days.size
        val coefficientOfVariation = sqrt(variance) / mean
        val confidence = when {
            days.size >= 14 && coefficientOfVariation < 0.8 -> ForecastConfidence.HIGH
            coefficientOfVariation < 1.5 -> ForecastConfidence.MEDIUM
            else -> ForecastConfidence.LOW
        }
        val horizon = (freeBytes / mean).toLong()
        val explanation = when {
            horizon > 365 ->
                "Au rythme actuel, plus d'un an d'espace libre : rien à gérer."
            horizon > 60 ->
                "Au rythme actuel, environ $horizon jours d'espace libre."
            horizon > 14 ->
                "Au rythme actuel, environ $horizon jours : pensez à trier les " +
                    "téléchargements terminés quand vous aurez un moment."
            else ->
                "Au rythme actuel, environ $horizon jour(s) : libérer de l'espace " +
                    "évitera un téléchargement interrompu."
        }
        return StorageForecast(
            daysUntilFull = horizon,
            bytesPerDay = mean.toLong(),
            confidence = confidence,
            explanationFr = explanation,
        )
    }

    /**
     * Efficacité de stockage : épisodes terminés par gigaoctet occupé.
     * Null si l'occupation est inconnue/nulle (on n'invente pas de ratio).
     */
    fun episodesPerGigabyte(completedEpisodes: Int, occupiedBytes: Long): Double? {
        if (completedEpisodes <= 0 || occupiedBytes <= 0L) return null
        return completedEpisodes / (occupiedBytes / 1_000_000_000.0)
    }
}

data class DownloadHealth(
    val successRatePct: Int,
    /** Part du serveur le plus utilisé (%), null si inconnue. */
    val topServerSharePct: Int?,
    val factorsFr: List<String>,
    val summaryFr: String,
)

object DownloadHealthEngine {

    /**
     * Santé expliquée : taux de réussite + concentration sur un serveur.
     * Une forte concentration n'est pas une faute, c'est un risque à
     * connaître (si ce serveur tombe, tout tombe).
     */
    fun analyse(
        successRatePct: Int,
        serverCounts: List<Int>,
    ): DownloadHealth {
        val rate = successRatePct.coerceIn(0, 100)
        val total = serverCounts.sumOf { max(0, it) }
        val topShare = if (total > 0) {
            (serverCounts.maxOrNull()?.coerceAtLeast(0) ?: 0) * 100 / total
        } else {
            null
        }
        val factors = buildList {
            add(
                when {
                    rate >= 95 -> "Réussite excellente ($rate %)"
                    rate >= 80 -> "Réussite correcte ($rate %)"
                    rate >= 50 -> "Réussite moyenne ($rate %) : vérifier les sources qui échouent"
                    else -> "Réussite faible ($rate %) : les échecs dominent, diagnostic conseillé"
                },
            )
            if (topShare != null) {
                add(
                    when {
                        topShare >= 80 ->
                            "Forte dépendance à un serveur ($topShare % des téléchargements)"
                        topShare >= 50 ->
                            "Un serveur domine ($topShare % des téléchargements)"
                        else -> "Téléchargements répartis entre serveurs"
                    },
                )
            }
        }
        val summary = when {
            rate >= 80 && (topShare ?: 0) < 80 -> "Téléchargements en bonne santé."
            rate >= 80 -> "Ça marche, mais tout repose sur un serveur."
            else -> "Des échecs à regarder de près, sans urgence."
        }
        return DownloadHealth(rate, topShare, factors, summary)
    }
}
