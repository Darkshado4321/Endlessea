package dev.endlesssea.player

import dev.endlesssea.core.util.Formats

import kotlin.math.abs

/**
 * Tranche 14-N — gestes fins du lecteur, logique pure.
 *
 * Reconstruit proprement des patrons de lecteurs de référence : annuler
 * un seek gestuel au relâcher, ajuster la vitesse en glissant pendant
 * l'appui long puis la verrouiller, double-appui vers le chapitre
 * voisin, geste à quatre doigts optionnel. Aucun nom d'autre application.
 */

/** Sensibilités séparées, bornées ; 1 = comportement historique. */
data class GestureSensitivities(
    val seek: Float = 1f,
    val volume: Float = 1f,
    val brightness: Float = 1f,
) {
    val sanitized: GestureSensitivities
        get() = GestureSensitivities(
            seek = seek.finiteOr(1f).coerceIn(0.25f, 3f),
            volume = volume.finiteOr(1f).coerceIn(0.25f, 3f),
            brightness = brightness.finiteOr(1f).coerceIn(0.25f, 3f),
        )

    private fun Float.finiteOr(fallback: Float): Float =
        if (isFinite()) this else fallback
}

/**
 * Annulation de seek au relâcher : pendant un seek gestuel, glisser
 * franchement vers le haut (zone d'annulation) puis relâcher annule ;
 * revenir vers le centre réarme le seek. Le seuil est une fraction de
 * la hauteur, pour rester identique sur téléphone et TV.
 */
object SeekCancelLogic {
    const val CANCEL_FRACTION = 0.22f

    fun isInCancelZone(accumY: Float, surfaceHeight: Float): Boolean {
        if (!accumY.isFinite() || !surfaceHeight.isFinite() || surfaceHeight <= 0f) {
            return false
        }
        return accumY < -surfaceHeight * CANCEL_FRACTION
    }

    fun overlaySuffix(cancelArmed: Boolean): String =
        if (cancelArmed) " · relâcher pour annuler" else ""
}

/**
 * Appui long vitesse : glisser verticalement ajuste la vitesse par pas,
 * glisser jusqu'au bord haut verrouille (la vitesse reste après
 * relâcher, jusqu'au prochain appui long ou au dialogue vitesse).
 */
class LongPressSpeedController(
    private val baseSpeed: Float,
    private val initialSpeed: Float,
) {
    var speed: Float = initialSpeed.coerceIn(MIN, MAX)
        private set
    var locked: Boolean = false
        private set
    private var accumY: Float = 0f

    /**
     * [deltaY] positif = doigt descend. Monter accélère, descendre
     * ralentit, par pas de 0,25× tous les [STEP_PX] pixels.
     * [yFraction] = position du doigt (0 haut, 1 bas) pour le verrou.
     * Renvoie la vitesse à appliquer, ou null si rien ne change.
     */
    fun onSlide(deltaY: Float, yFraction: Float): Float? {
        if (!deltaY.isFinite()) return null
        if (yFraction.isFinite() && yFraction <= LOCK_ZONE_FRACTION && speed > baseSpeed) {
            if (!locked) {
                locked = true
                return speed
            }
        }
        accumY += deltaY
        var changed = false
        while (accumY <= -STEP_PX) {
            accumY += STEP_PX
            val next = (speed + STEP).coerceIn(MIN, MAX)
            if (next != speed) {
                speed = next
                changed = true
            }
        }
        while (accumY >= STEP_PX) {
            accumY -= STEP_PX
            val next = (speed - STEP).coerceIn(MIN, MAX)
            if (next != speed) {
                speed = next
                changed = true
            }
        }
        return if (changed) speed else null
    }

    /** Vitesse à restaurer au relâcher : verrouillée = elle-même. */
    fun releaseSpeed(): Float = if (locked) speed else baseSpeed

    fun label(): String {
        val base = "Vitesse ×" + trimSpeed(speed)
        return when {
            locked -> "$base · verrouillée"
            speed > baseSpeed -> "$base · glisser ↑ bord pour verrouiller"
            else -> base
        }
    }

    companion object {
        const val MIN = 0.25f
        const val MAX = 4f
        const val STEP = 0.25f
        const val STEP_PX = 56f
        const val LOCK_ZONE_FRACTION = 0.08f

        fun trimSpeed(speed: Float): String {
            val rounded = (speed * 100f).toInt() / 100f
            return if (rounded == rounded.toInt().toFloat()) {
                rounded.toInt().toString()
            } else {
                Formats.decimal(rounded.toDouble(), 2, "").trimEnd('0').trimEnd('.')
            }
        }
    }
}

/**
 * Double-appui chapitre : cible du chapitre suivant/précédent.
 * Précédent : si on est à plus de [RESTART_WINDOW_MS] dans le chapitre,
 * on revient à son début (convention lecteurs), sinon chapitre d'avant.
 * Null = aucun chapitre dans ce sens (le geste retombe sur le saut).
 */
fun chapterDoubleTapTarget(
    chapterStartsMs: List<Long>,
    positionMs: Long,
    direction: Int,
): Long? {
    val starts = chapterStartsMs.filter { it >= 0L }.distinct().sorted()
    if (starts.isEmpty() || direction == 0) return null
    return if (direction > 0) {
        starts.firstOrNull { it > positionMs + CHAPTER_EPSILON_MS }
    } else {
        val current = starts.lastOrNull { it <= positionMs + CHAPTER_EPSILON_MS }
            ?: return null
        if (positionMs - current > RESTART_WINDOW_MS) {
            current
        } else {
            starts.lastOrNull { it < current - CHAPTER_EPSILON_MS }
        }
    }
}

private const val CHAPTER_EPSILON_MS = 500L
private const val RESTART_WINDOW_MS = 3_000L

/**
 * Geste quatre doigts : se déclenche une fois par geste quand quatre
 * pointeurs sont posés ensemble, se réarme quand tout est relâché.
 * Optionnel et désactivé par défaut côté préférences.
 */
class FourFingerTracker {
    private var firedThisGesture = false

    /** Renvoie true au moment où le geste doit ouvrir la feuille « plus ». */
    fun onPointerCount(count: Int): Boolean {
        if (count <= 0) {
            firedThisGesture = false
            return false
        }
        if (count >= 4 && !firedThisGesture) {
            firedThisGesture = true
            return true
        }
        return false
    }

    fun reset() {
        firedThisGesture = false
    }
}

/** Seek précis vs rapide : pas du double-appui en mode précis. */
fun preciseSeekSeconds(normalSkipSeconds: Int, precise: Boolean): Int =
    if (precise) 2 else normalSkipSeconds.coerceIn(1, 300)

/** Distance gestuelle utile, bornée (évite les accumulateurs absurdes). */
fun boundedGestureDistance(distancePx: Float): Float =
    if (distancePx.isFinite()) abs(distancePx).coerceAtMost(100_000f) else 0f
