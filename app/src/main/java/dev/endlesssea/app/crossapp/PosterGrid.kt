package dev.endlesssea.app.crossapp

/**
 * §chantier K — grille photos → grille d'affiches.
 * Vérifié dans la référence mobile (`presentation/widgets/timeline/`:
 * segments par période, `scrubber.widget.dart` avec libellés d'année,
 * `timeline_pinch_zoom.dart` pincement → nombre de colonnes,
 * `timeline_drag_selection.dart` sélection par glisser) et la référence
 * (`model/selection.dart`, regroupements de `collection_lens.dart`).
 *
 * Transposé : bibliothèque/historique en grille justifiée (affiches
 * portrait et fonds paysage mélangés sans recadrage sauvage), densité
 * au pincement, barre de défilement rapide par année/mois/saison avec
 * bulle de repère, sélection par glisser après appui long.
 * Mathématiques pures, non branchées ; l'appelant dessine.
 */

data class PosterTile(
    val id: String,
    /** Largeur/hauteur de l'image (affiche ≈ 0.67, fond ≈ 1.78). */
    val aspectRatio: Float,
    val groupKey: String? = null,
)

data class PlacedTile(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rowIndex: Int,
)

data class JustifiedLayout(
    val tiles: List<PlacedTile>,
    val totalHeight: Float,
    val rowCount: Int,
)

object JustifiedGrid {
    /**
     * Lignes justifiées : on accumule des tuiles jusqu'à approcher la
     * hauteur cible, puis on étire la ligne pour remplir exactement la
     * largeur. La dernière ligne incomplète garde la hauteur cible
     * (pas d'étirement grotesque), sauf si elle est presque pleine.
     */
    fun layout(
        tiles: List<PosterTile>,
        containerWidth: Float,
        targetRowHeight: Float,
        spacing: Float = 4f,
        maxRowHeightFactor: Float = 1.6f,
    ): JustifiedLayout {
        if (tiles.isEmpty() || containerWidth <= 0f || targetRowHeight <= 0f) {
            return JustifiedLayout(emptyList(), 0f, 0)
        }
        val placed = mutableListOf<PlacedTile>()
        var y = 0f
        var rowIndex = 0
        var row = mutableListOf<PosterTile>()
        var rowAspectSum = 0f

        fun flushRow(isLast: Boolean) {
            if (row.isEmpty()) return
            val gaps = spacing * (row.size - 1)
            val naturalHeight = (containerWidth - gaps) / rowAspectSum
            val height = when {
                !isLast -> naturalHeight.coerceAtMost(targetRowHeight * maxRowHeightFactor)
                naturalHeight <= targetRowHeight * 1.25f -> naturalHeight
                else -> targetRowHeight
            }
            var x = 0f
            for (tile in row) {
                val w = height * tile.aspectRatio.coerceIn(0.3f, 3.5f)
                placed += PlacedTile(tile.id, x, y, w, height, rowIndex)
                x += w + spacing
            }
            y += height + spacing
            rowIndex++
            row = mutableListOf()
            rowAspectSum = 0f
        }

        for (tile in tiles) {
            val aspect = tile.aspectRatio.coerceIn(0.3f, 3.5f)
            row += tile
            rowAspectSum += aspect
            val gaps = spacing * (row.size - 1)
            val heightIfClosed = (containerWidth - gaps) / rowAspectSum
            if (heightIfClosed <= targetRowHeight) flushRow(isLast = false)
        }
        flushRow(isLast = true)
        return JustifiedLayout(placed, (y - spacing).coerceAtLeast(0f), rowIndex)
    }

    /** Hauteur cible selon densité choisie (colonnes d'affiches portrait). */
    fun targetHeightForColumns(containerWidth: Float, columns: Int, spacing: Float = 4f): Float {
        val cols = columns.coerceIn(2, 10)
        val tileWidth = (containerWidth - spacing * (cols - 1)) / cols
        return tileWidth / 0.67f
    }
}

/**
 * Pincement → densité (idée de référence `timeline_pinch_zoom`) : échelle
 * continue convertie en nombre de colonnes discret, avec hystérésis
 * pour ne pas osciller entre deux densités, et mémoire du réglage.
 */
class PinchDensity(
    initialColumns: Int = 4,
    val minColumns: Int = 2,
    val maxColumns: Int = 8,
) {
    var columns: Int = initialColumns.coerceIn(minColumns, maxColumns)
        private set
    private var accumulatedScale: Float = 1f

    /** Retourne le nouveau nombre de colonnes si changement, sinon null. */
    fun onPinch(scaleDelta: Float): Int? {
        if (scaleDelta <= 0f) return null
        accumulatedScale *= scaleDelta
        val target = when {
            accumulatedScale >= 1.35f -> columns - 1 // écarter = plus grand = moins de colonnes
            accumulatedScale <= 0.74f -> columns + 1
            else -> columns
        }.coerceIn(minColumns, maxColumns)
        if (target == columns) return null
        columns = target
        accumulatedScale = 1f
        return columns
    }

    fun onPinchEnd() {
        accumulatedScale = 1f
    }

    fun setColumns(value: Int) {
        columns = value.coerceIn(minColumns, maxColumns)
    }
}

/** Segment de la barre de défilement rapide (année, mois, lettre…). */
data class ScrubSegment(
    val label: String,
    val firstItemIndex: Int,
    val itemCount: Int,
    /** Position 0..1 du début du segment dans la liste totale. */
    val startFraction: Float,
)

object TimelineScrubber {
    /**
     * Construit les segments à partir des clés de groupe dans l'ordre
     * affiché. Les libellés trop rapprochés sont masqués (on garde le
     * premier de chaque année par exemple) mais restent atteignables.
     */
    fun segments(groupKeysInOrder: List<String>): List<ScrubSegment> {
        if (groupKeysInOrder.isEmpty()) return emptyList()
        val out = mutableListOf<ScrubSegment>()
        var start = 0
        for (i in 1..groupKeysInOrder.size) {
            if (i == groupKeysInOrder.size || groupKeysInOrder[i] != groupKeysInOrder[start]) {
                out += ScrubSegment(
                    label = groupKeysInOrder[start],
                    firstItemIndex = start,
                    itemCount = i - start,
                    startFraction = start.toFloat() / groupKeysInOrder.size,
                )
                start = i
            }
        }
        return out
    }

    /** Segment visé par un doigt à [fraction] de la barre (0..1). */
    fun segmentAt(segments: List<ScrubSegment>, fraction: Float): ScrubSegment? {
        if (segments.isEmpty()) return null
        val f = fraction.coerceIn(0f, 1f)
        return segments.lastOrNull { it.startFraction <= f } ?: segments.first()
    }

    /** Libellés à afficher le long de la barre sans se chevaucher. */
    fun visibleLabels(segments: List<ScrubSegment>, minGapFraction: Float = 0.06f): List<ScrubSegment> {
        val out = mutableListOf<ScrubSegment>()
        var lastShown = -1f
        for (segment in segments) {
            if (segment.startFraction - lastShown >= minGapFraction) {
                out += segment
                lastShown = segment.startFraction
            }
        }
        return out
    }
}

/**
 * Sélection par glisser (idée de référence `timeline_drag_selection`) :
 * appui long puis glisser coche/décoche la plage traversée, dans le
 * sens du premier élément touché ; revenir en arrière défait.
 */
class DragSelection(private val orderedIds: List<String>) {
    private var anchorIndex: Int = -1
    private var selecting: Boolean = true
    private val baseSelection = mutableSetOf<String>()

    fun start(id: String, currentSelection: Set<String>): Set<String> {
        anchorIndex = orderedIds.indexOf(id)
        if (anchorIndex < 0) return currentSelection
        selecting = id !in currentSelection
        baseSelection.clear()
        baseSelection += currentSelection
        return applyTo(id)
    }

    fun dragTo(id: String): Set<String> {
        if (anchorIndex < 0) return baseSelection.toSet()
        return applyTo(id)
    }

    private fun applyTo(id: String): Set<String> {
        val target = orderedIds.indexOf(id)
        if (target < 0) return baseSelection.toSet()
        val range = orderedIds.subList(
            minOf(anchorIndex, target), maxOf(anchorIndex, target) + 1,
        ).toSet()
        return if (selecting) baseSelection + range else baseSelection - range
    }

    fun end() {
        anchorIndex = -1
        baseSelection.clear()
    }
}
