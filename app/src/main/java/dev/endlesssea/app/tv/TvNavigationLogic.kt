package dev.endlesssea.app.tv

/**
 * Chantier H — logique pure de navigation TV / D-pad, inspirée de
 * l'app TV de la référence (rangées, seeker focalisable) et de la référence
 * Player (interface pensée télécommande), sans copier leur code.
 * Complète EsFocus (anneau de focus) qui ne gère pas la géométrie.
 *
 * Idées : déplacement dans une grille avec mémoire de colonne par
 * rangée (revenir sur une rangée retrouve l'élément quitté), bornes
 * sans bouclage surprise, PageUp/PageDown par écran, marges d'overscan
 * proportionnelles, et seek TV à accélération progressive quand on
 * maintient gauche/droite (10 s -> 30 s -> 60 s -> 5 min).
 *
 * Hook : les écrans TV (accueil, bibliothèque, recherche) conservent
 * l'index focalisé et appellent [moveInGrid] sur KEYCODE_DPAD_*;
 * le lecteur TV utilise [TvSeekAccelerator] sur maintien de touche.
 */
object TvNavigationLogic {

    enum class Direction { UP, DOWN, LEFT, RIGHT }

    /**
     * Déplace le focus dans une grille de [columns] colonnes et
     * [itemCount] éléments. Pas de bouclage : au bord, on reste.
     * La dernière rangée peut être incomplète : descendre vers une
     * case inexistante retombe sur le dernier élément.
     */
    fun moveInGrid(
        index: Int, direction: Direction, columns: Int, itemCount: Int,
        wrapHorizontal: Boolean = false,
    ): Int {
        if (itemCount <= 0 || columns <= 0) return 0
        val current = index.coerceIn(0, itemCount - 1)
        val row = current / columns
        val col = current % columns
        val lastRow = (itemCount - 1) / columns
        return when (direction) {
            Direction.LEFT -> when {
                col > 0 -> current - 1
                wrapHorizontal -> minOf(row * columns + columns - 1, itemCount - 1)
                else -> current
            }
            Direction.RIGHT -> when {
                col < columns - 1 && current + 1 < itemCount -> current + 1
                wrapHorizontal -> row * columns
                else -> current
            }
            Direction.UP -> if (row > 0) current - columns else current
            Direction.DOWN -> when {
                row >= lastRow -> current
                current + columns < itemCount -> current + columns
                // Rangée incomplète : colonne la plus proche, pas le
                // dernier élément (saut latéral surprenant au D-pad).
                else -> minOf(lastRow * columns + col, itemCount - 1)
            }
        }
    }

    /** Saut de rangée Channel +/- (voir TvRemoteLogic.rowJump). */
    fun rowJump(rowSizes: List<Int>, currentFlatIndex: Int, deltaRows: Int): Int =
        dev.endlesssea.app.max13f.TvRemoteLogic.rowJump(rowSizes, currentFlatIndex, deltaRows)

    /** Saut d'une page (PageUp/PageDown télécommande/clavier). */
    fun pageMove(index: Int, down: Boolean, columns: Int, rowsPerPage: Int, itemCount: Int): Int {
        if (itemCount <= 0 || columns <= 0 || rowsPerPage <= 0) return 0
        val delta = columns * rowsPerPage * if (down) 1 else -1
        return (index + delta).coerceIn(0, itemCount - 1)
    }

    /**
     * Mémoire de colonne par rangée horizontale (carrousels TV) :
     * quitter une rangée puis y revenir restaure l'élément focalisé,
     * borné si la rangée a rétréci entre temps.
     */
    class RowFocusMemory {
        private val remembered = HashMap<String, Int>()

        fun remember(rowKey: String, index: Int) {
            remembered[rowKey] = index.coerceAtLeast(0)
        }

        fun restore(rowKey: String, itemCount: Int): Int {
            if (itemCount <= 0) return 0
            return (remembered[rowKey] ?: 0).coerceIn(0, itemCount - 1)
        }

        fun clear() = remembered.clear()
    }

    /**
     * Marges de sécurité overscan : proportion de l'écran à garder
     * libre sur TV (les téléviseurs rognent les bords). 0 sur mobile.
     */
    data class OverscanMargins(val horizontalPx: Int, val verticalPx: Int)

    fun overscanMargins(
        screenWidthPx: Int,
        screenHeightPx: Int,
        isTelevision: Boolean,
        fraction: Float = 0.035f,
    ): OverscanMargins {
        if (!isTelevision || screenWidthPx <= 0 || screenHeightPx <= 0) {
            return OverscanMargins(0, 0)
        }
        val f = fraction.coerceIn(0f, 0.1f)
        return OverscanMargins(
            horizontalPx = (screenWidthPx * f).toInt(),
            verticalPx = (screenHeightPx * f).toInt(),
        )
    }

    /**
     * Seek TV par maintien de touche : pas croissant selon la durée de
     * maintien, remis à zéro au relâchement. Évite 40 appuis pour
     * avancer de 10 minutes, sans perdre la précision au début.
     */
    class TvSeekAccelerator {
        private var holdStartedAtMs: Long = -1L
        private var direction: Int = 0

        /** Pas (ms, signé) pour un appui/maintien à [nowMs]. */
        fun stepMs(nowMs: Long, dir: Int): Long {
            val sign = if (dir < 0) -1 else 1
            if (holdStartedAtMs < 0L || direction != sign) {
                holdStartedAtMs = nowMs
                direction = sign
            }
            val heldMs = (nowMs - holdStartedAtMs).coerceAtLeast(0L)
            val step = when {
                heldMs < 800L -> 10_000L
                heldMs < 2_000L -> 30_000L
                heldMs < 4_000L -> 60_000L
                else -> 300_000L
            }
            return sign * step
        }

        fun release() {
            holdStartedAtMs = -1L
            direction = 0
        }
    }

    /** Cible de seek bornée à [0, durée] (durée inconnue = pas de borne haute). */
    fun seekTargetMs(positionMs: Long, stepMs: Long, durationMs: Long): Long {
        val target = positionMs + stepMs
        val lowerBounded = target.coerceAtLeast(0L)
        return if (durationMs > 0L) lowerBounded.coerceAtMost(durationMs) else lowerBounded
    }
}
