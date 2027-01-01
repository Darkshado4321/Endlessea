package dev.endlesssea.player

import kotlin.math.abs

/**
 * §es-105 / ES-237 tranche 3 — AutoSync local des sous-titres, sans IA
 * cloud, sans réseau : alignement d'une piste cible sur une piste de
 * référence (ou sur une série d'énergie de parole) par corrélation.
 *
 * Principe (idée vérifiée dans le code d'la référence : énergie de parole,
 * recherche bornée, double validation) :
 *  1. on échantillonne l'activité « quelqu'un parle » des deux pistes en
 *     cases de [BIN_MS] (l'énergie de la référence peut aussi venir d'une
 *     série de niveaux audio fournie par l'appelant) ;
 *  2. corrélation croisée bornée à ±[MAX_SHIFT_MS] — jamais au-delà, un
 *     écart plus grand est un autre épisode, pas un décalage ;
 *  3. double validation : ancres textuelles (répliques normalisées
 *     identiques des deux côtés) quand il y en a ; si les deux méthodes
 *     se contredisent franchement, on refuse plutôt que d'appliquer faux ;
 *  4. le résultat porte l'écart ET une confiance ; l'interface affiche
 *     l'écart, l'utilisateur confirme ou annule. Rien n'est appliqué ici.
 *
 * Convention de signe : `shiftMs > 0` = la cible est en retard sur la
 * référence, il faut l'avancer de `shiftMs` (donc délai à appliquer :
 * `-shiftMs` dans la convention « délai » du lecteur, voir
 * [Result.delayToApplyMs]).
 */
object SubtitleAutoSync {

    const val BIN_MS = 100L

    /** Borne de recherche : ±2 min (le délai du lecteur reste ±30 s). */
    const val MAX_SHIFT_MS = 120_000L

    /** En dessous, la corrélation ne vaut pas une application. */
    const val MIN_CONFIDENCE = 0.35f

    /** Désaccord maximal toléré entre corrélation et ancres textuelles. */
    const val ANCHOR_TOLERANCE_MS = 2_500L

    data class Result(
        /** Écart mesuré : cible en retard de `shiftMs` sur la référence. */
        val shiftMs: Long,
        /** 0..1, qualité du pic de corrélation (et accord des ancres). */
        val confidence: Float,
        /** Nombre d'ancres textuelles concordantes (0 si aucune). */
        val textAnchors: Int,
        /** Méthode ayant produit l'écart : "correlation" ou "texte+correlation". */
        val method: String,
    ) {
        /** Délai à poser dans le lecteur (convention délai : + = plus tard). */
        val delayToApplyMs: Long get() = -shiftMs

        /** L'écart tient-il dans le délai réglable du lecteur (±30 s) ? */
        val withinPlayerDelayRange: Boolean get() = abs(delayToApplyMs) <= 30_000L
    }

    sealed interface Outcome {
        data class Aligned(val result: Result) : Outcome
        data class Refused(val reason: String) : Outcome
    }

    /**
     * Aligne [target] sur [reference]. Les deux listes viennent du même
     * parseur que le lecteur ([SubtitleCueParser]).
     */
    fun alignCues(reference: List<SubtitleCue>, target: List<SubtitleCue>): Outcome {
        if (reference.size < 8 || target.size < 8) {
            return Outcome.Refused(
                "Trop peu de répliques pour aligner de façon fiable " +
                    "(${reference.size} / ${target.size}, minimum 8 de chaque côté).",
            )
        }
        val refBins = activityBins(reference)
        val targetBins = activityBins(target)
        val corr = bestCorrelation(refBins, targetBins)
            ?: return Outcome.Refused("Aucun alignement net trouvé dans la fenêtre ±2 min.")
        val anchors = textAnchorShift(reference, target)
        if (anchors != null) {
            val (anchorShift, anchorCount) = anchors
            if (abs(anchorShift - corr.shiftMs) > ANCHOR_TOLERANCE_MS) {
                return Outcome.Refused(
                    "Les répliques identiques indiquent ${anchorShift / 1000} s " +
                        "mais la corrélation ${corr.shiftMs / 1000} s : alignement refusé, " +
                        "les pistes ne correspondent probablement pas.",
                )
            }
            // Moyenne pondérée : les ancres sont exactes, la corrélation
            // est quantifiée à BIN_MS.
            val shift = (anchorShift * 2 + corr.shiftMs) / 3
            return Outcome.Aligned(
                Result(
                    shiftMs = shift,
                    confidence = (corr.confidence + 0.25f).coerceAtMost(1f),
                    textAnchors = anchorCount,
                    method = "texte+correlation",
                ),
            )
        }
        if (corr.confidence < MIN_CONFIDENCE) {
            return Outcome.Refused(
                "Alignement trop incertain (confiance ${(corr.confidence * 100).toInt()} %) : " +
                    "rien n'a été appliqué.",
            )
        }
        return Outcome.Aligned(
            Result(corr.shiftMs, corr.confidence, textAnchors = 0, method = "correlation"),
        )
    }

    /**
     * Variante énergie : [energy] = niveaux audio (0..1) échantillonnés
     * toutes les [energyBinMs] ms, [target] = piste à aligner sur la voix.
     * Même corrélation bornée, mêmes refus. Aucune extraction audio n'est
     * faite ici : l'appelant fournit la série (locale uniquement).
     */
    fun alignToEnergy(energy: FloatArray, energyBinMs: Long, target: List<SubtitleCue>): Outcome {
        if (energy.size < 100 || target.size < 8) {
            return Outcome.Refused("Pas assez de signal pour aligner de façon fiable.")
        }
        val refBins = resampleEnergy(energy, energyBinMs)
        val corr = bestCorrelation(refBins, activityBins(target))
            ?: return Outcome.Refused("Aucun alignement net trouvé dans la fenêtre ±2 min.")
        if (corr.confidence < MIN_CONFIDENCE) {
            return Outcome.Refused(
                "Alignement trop incertain (confiance ${(corr.confidence * 100).toInt()} %) : " +
                    "rien n'a été appliqué.",
            )
        }
        return Outcome.Aligned(
            Result(corr.shiftMs, corr.confidence, textAnchors = 0, method = "energie"),
        )
    }

    // -- interne -----------------------------------------------------------

    private data class Correlation(val shiftMs: Long, val confidence: Float)

    /**
     * Activité binaire par case de [BIN_MS], du premier au dernier cue.
     * Les répliques invalides (durée négative, horodatage invraisemblable
     * d'un fichier corrompu) sont ignorées : avant, elles étaient écrasées
     * sur la dernière case et créaient une fausse activité commune qui
     * pouvait attirer le pic de corrélation.
     */
    internal fun activityBins(cues: List<SubtitleCue>): BooleanArray {
        val valid = cues.filter {
            it.startMs >= 0L && it.endMs > it.startMs && it.endMs <= SubtitleCueParser.MAX_CUE_MS
        }
        if (valid.isEmpty()) return BooleanArray(0)
        val endMs = valid.maxOf { it.endMs }
        val size = (endMs / BIN_MS).toInt().coerceIn(1, 432_000)
        val bins = BooleanArray(size)
        for (cue in valid) {
            val from = (cue.startMs / BIN_MS).toInt().coerceIn(0, size - 1)
            val to = (cue.endMs / BIN_MS).toInt().coerceIn(from, size - 1)
            for (i in from..to) bins[i] = true
        }
        return bins
    }

    private fun resampleEnergy(energy: FloatArray, energyBinMs: Long): BooleanArray {
        if (energyBinMs <= 0L) return BooleanArray(0)
        val totalMs = energy.size * energyBinMs
        val size = (totalMs / BIN_MS).toInt().coerceIn(1, 432_000)
        // Seuil adaptatif sur la dynamique du signal. La médiane seule
        // classait tout comme parole quand le bruit de fond occupait plus
        // de la moitié des échantillons (par ex. 0,05 au repos / 0,9 en
        // parole), ce qui créait des pics périodiques complètement faux.
        val finite = energy.filter { it.isFinite() && it >= 0f }
        val minLevel = finite.minOrNull()
        val maxLevel = finite.maxOrNull()
        val threshold = if (minLevel == null || maxLevel == null) {
            0.5f
        } else if (maxLevel - minLevel < 0.01f) {
            maxLevel.coerceIn(0.05f, 0.9f)
        } else {
            (minLevel + (maxLevel - minLevel) * 0.35f).coerceIn(0.05f, 0.9f)
        }
        val bins = BooleanArray(size)
        for (i in bins.indices) {
            val src = ((i * BIN_MS) / energyBinMs).toInt().coerceIn(0, energy.lastIndex)
            bins[i] = energy[src] >= threshold
        }
        return bins
    }

    /**
     * Corrélation croisée bornée. Score = F1 des cases actives qui se
     * recouvrent au décalage essayé ; le pic doit dominer le second pic
     * hors voisinage, sinon la confiance s'effondre (refus en amont).
     */
    private fun bestCorrelation(reference: BooleanArray, target: BooleanArray): Correlation? {
        if (reference.isEmpty() || target.isEmpty()) return null
        val maxShiftBins = (MAX_SHIFT_MS / BIN_MS).toInt()
        val refActive = reference.count { it }
        val targetActive = target.count { it }
        if (refActive == 0 || targetActive == 0) return null

        // Recouvrement par mots de 64 cases : l'ancienne double boucle
        // coûtait 2 401 décalages × la durée du film (un long métrage
        // dépassait les 150 M d'itérations sur le fil d'arrière-plan,
        // annulation comprise). Même score, ~64× moins d'opérations.
        fun words(bins: BooleanArray): LongArray {
            val out = LongArray((bins.size + 63) / 64)
            for (i in bins.indices) if (bins[i]) out[i / 64] = out[i / 64] or (1L shl (i % 64))
            return out
        }
        val refWords = words(reference)
        val targetWords = words(target)
        fun overlap(shift: Int): Int {
            val wordShift = Math.floorDiv(shift, 64)
            val bitShift = Math.floorMod(shift, 64)
            var total = 0
            for (w in refWords.indices) {
                val tw = w + wordShift
                var segment = 0L
                if (tw in targetWords.indices) segment = targetWords[tw] ushr bitShift
                if (bitShift != 0 && tw + 1 in targetWords.indices) {
                    segment = segment or (targetWords[tw + 1] shl (64 - bitShift))
                }
                total += java.lang.Long.bitCount(refWords[w] and segment)
            }
            return total
        }

        var bestShift = 0
        var bestScore = -1f
        var secondScore = -1f
        // shift > 0 : la cible commence plus tard, on la recule de shift
        // pour la comparer à la référence (target[i + shift] ~ reference[i]).
        for (shift in -maxShiftBins..maxShiftBins) {
            val from = maxOf(0, -shift)
            val to = minOf(reference.size, target.size - shift)
            if (to - from < 50) continue
            val overlapCount = overlap(shift)
            val precision = overlapCount.toFloat() / targetActive
            val recall = overlapCount.toFloat() / refActive
            val score = if (precision + recall == 0f) 0f
            else 2f * precision * recall / (precision + recall)
            if (score > bestScore) {
                if (abs(shift - bestShift) > 20) secondScore = maxOf(secondScore, bestScore)
                bestScore = score
                bestShift = shift
            } else if (abs(shift - bestShift) > 20 && score > secondScore) {
                secondScore = score
            }
        }
        if (bestScore <= 0f) return null
        val dominance = if (secondScore <= 0f) 1f
        else (1f - secondScore / bestScore).coerceIn(0f, 1f)
        val confidence = (bestScore * 0.7f + dominance * 0.3f).coerceIn(0f, 1f)
        return Correlation(shiftMs = bestShift * BIN_MS, confidence = confidence)
    }

    /**
     * Ancres textuelles : répliques normalisées identiques présentes des
     * deux côtés (noms propres, chiffres, répliques courtes). Rend
     * l'écart médian et le nombre d'ancres, ou null si < 3 ancres.
     */
    internal fun textAnchorShift(
        reference: List<SubtitleCue>,
        target: List<SubtitleCue>,
    ): Pair<Long, Int>? {
        fun normalize(text: String): String = text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val refByText = HashMap<String, MutableList<Long>>()
        for (cue in reference) {
            val key = normalize(cue.text)
            if (key.length >= 4) refByText.getOrPut(key) { mutableListOf() } += cue.startMs
        }
        // Unicité exigée des DEUX côtés : une réplique répétée dans la
        // cible (« Oui. », un nom crié) produisait plusieurs écarts
        // contradictoires pour une seule ancre de référence.
        val targetCounts = HashMap<String, Int>()
        for (cue in target) {
            val key = normalize(cue.text)
            if (key.length >= 4) targetCounts[key] = (targetCounts[key] ?: 0) + 1
        }
        val shifts = mutableListOf<Long>()
        for (cue in target) {
            val key = normalize(cue.text)
            val starts = refByText[key] ?: continue
            if (starts.size == 1 && targetCounts[key] == 1) {
                shifts += cue.startMs - starts[0]
            }
        }
        if (shifts.size < 3) return null
        val sorted = shifts.sorted()
        val median = sorted[sorted.size / 2]
        // Ne garder que les ancres cohérentes avec la médiane.
        val coherent = shifts.filter { abs(it - median) <= 1_500L }
        if (coherent.size < 3) return null
        return coherent.sorted()[coherent.size / 2] to coherent.size
    }
}
