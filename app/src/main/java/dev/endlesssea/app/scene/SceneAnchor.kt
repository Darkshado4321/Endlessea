package dev.endlesssea.app.scene

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A scene found from an imported image, offered again when that episode is played. */
object SceneAnchor {
    data class Offer(val label: String, val positionMs: Long, val title: String, val episode: Int?)

    private val _offer = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = _offer

    fun hold(hit: SceneHit) {
        _offer.value = Offer(
            label = "${hit.title} · ${sceneClock(hit.fromSec)}",
            positionMs = (hit.fromSec * 1000).toLong(),
            title = hit.title,
            episode = hit.episode,
        )
    }

    fun consider(title: String, episodeNumber: Float?) {
        val pending = _offer.value ?: return
        val episode = episodeNumber?.toInt()
        val sameEpisode = pending.episode == null || episode == null || pending.episode == episode
        if (sameEpisode && titlesClose(pending.title, title)) return
        _offer.value = null
    }

    fun clear() { _offer.value = null }
}

fun titlesClose(left: String, right: String): Boolean {
    val a = normalizeTitle(left)
    val b = normalizeTitle(right)
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    val shorter = minOf(a.length, b.length)
    val longer = maxOf(a.length, b.length)
    return shorter >= 4 && longer > 0 && (a.contains(b) || b.contains(a)) && shorter.toFloat() / longer >= 0.62f
}

// §optimisation-vitesse : Regex pré-compilés une fois (normalisation de
// titre d'ancre de scène).
private val reSceneNonAlphaNum = Regex("""[^a-z0-9]+""")

fun normalizeTitle(raw: String): String = raw.lowercase()
    .replace(reSceneNonAlphaNum, " ")
    .trim()
