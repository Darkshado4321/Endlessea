package dev.endlesssea.app.ui.theme

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * §3 — pilotage du thème qui suit l'affiche consultée.
 *
 * La décision (quelle couleur règne, faut-il amortir) vit dans
 * [CoverThemeStack], en Kotlin pur. Ce fichier ne fait que la relier au
 * monde Android : charger l'image, en extraire des échantillons, et publier
 * la couleur retenue.
 */
object CoverThemeController {

    private val stack = CoverThemeStack()

    /**
     * Cache borné des échantillons par URL (tranche 14-J) : revisiter une
     * fiche ou relancer le même titre ne redécode pas l'affiche.
     */
    private val swatchCache = PosterPaletteCache()

    /** Couleur effectivement appliquée, après amortissement. */
    var appliedArgb by mutableStateOf<Int?>(null)
        private set

    /** Échantillons d'affiche effectivement appliqués (palette complète). */
    var appliedSwatches by mutableStateOf<List<CoverColorChoice.Swatch>>(emptyList())
        private set

    /** Couleur revendiquée par le sommet de la pile, avant amortissement. */
    private var pendingArgb by mutableStateOf<Int?>(null)

    /** Échantillons revendiqués par le sommet, avant amortissement. */
    private var pendingSwatches by mutableStateOf<List<CoverColorChoice.Swatch>>(emptyList())

    fun push(
        ownerId: String,
        argb: Int?,
        swatches: List<CoverColorChoice.Swatch> = emptyList(),
    ) {
        stack.push(ownerId, argb, swatches)
        pendingArgb = stack.currentArgb
        pendingSwatches = stack.currentSwatches
    }

    fun pop(ownerId: String) {
        stack.pop(ownerId)
        pendingArgb = stack.currentArgb
        pendingSwatches = stack.currentSwatches
    }

    fun reset() {
        stack.clear()
        pendingArgb = null
        pendingSwatches = emptyList()
        appliedArgb = null
        appliedSwatches = emptyList()
    }

    /**
     * Applique la couleur en attente, après le délai d'amortissement. Si une
     * nouvelle couleur arrive pendant l'attente, l'effet est relancé et
     * l'attente repart : parcourir une liste de fiches ne fait donc clignoter
     * personne.
     */
    @Composable
    fun Settle() {
        val target = pendingArgb
        val targetSwatches = pendingSwatches
        LaunchedEffect(target, targetSwatches) {
            val wait = stack.delayFor(appliedArgb, target)
            if (wait > 0L) delay(wait)
            appliedArgb = target
            appliedSwatches = targetSwatches
        }
    }

    /**
     * Déclare la couverture de l'écran courant et la retire en sortie.
     *
     * Le retrait passe par `DisposableEffect`: sans lui, quitter l'écran
     * laisserait sa couleur régner sur tous les suivants.
     */
    @Composable
    fun FollowCover(ownerId: String, imageUrl: String?, enabled: Boolean) {
        val context = LocalContext.current
        LaunchedEffect(ownerId, imageUrl, enabled) {
            val swatches = if (!enabled || imageUrl.isNullOrBlank()) {
                emptyList()
            } else {
                extractSwatches(context, imageUrl)
            }
            push(
                ownerId,
                CoverColorChoice.pick(swatches)?.let(CoverColorChoice::opaque),
                swatches,
            )
        }
        DisposableEffect(ownerId) {
            onDispose { pop(ownerId) }
        }
    }

    /**
     * Charge l'affiche en taille réduite et en retient une couleur.
     *
     * L'image est demandée en 96 px : la palette n'a pas besoin de plus, et
     * décoder une affiche pleine résolution pour en tirer une seule couleur
     * coûterait de la mémoire sans rien apporter.
     *
     * Toute défaillance — réseau coupé, image illisible, format exotique —
     * rend `null`. Le thème de l'utilisateur reste alors en place : cette
     * fonctionnalité est un agrément, elle ne doit jamais casser l'affichage.
     */
    suspend fun extractDominant(context: Context, imageUrl: String): Int? =
        CoverColorChoice.pick(extractSwatches(context, imageUrl))
            ?.let(CoverColorChoice::opaque)

    /**
     * Échantillons de couleur d'une affiche, hors fil UI, échantillonnage
     * borné ([PosterPalette.sampleAndQuantize]: au plus
     * [PosterPalette.MAX_SAMPLES] pixels lus sur une image demandée en
     * [SAMPLE_SIZE] px) et cache LRU par URL. Toute défaillance rend une
     * liste vide : le thème de l'utilisateur reste en place.
     */
    suspend fun extractSwatches(
        context: Context,
        imageUrl: String,
    ): List<CoverColorChoice.Swatch> {
        swatchCache.get(imageUrl)?.let { return it }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(SAMPLE_SIZE)
                    .scale(Scale.FILL)
                    .allowHardware(false) // Il faut lire les pixels.
                    .build()
                // Loader partagé unique (ES-166) : pas d'ImageLoader neuf par extraction.
                val drawable = dev.endlesssea.app.EsImages.imageLoader(context)
                    .execute(request).drawable ?: return@runCatching emptyList()
                val bitmap = drawableToBitmap(drawable) ?: return@runCatching emptyList()
                val bounded = boundBitmap(bitmap)
                val pixels = IntArray(bounded.width * bounded.height)
                bounded.getPixels(pixels, 0, bounded.width, 0, 0, bounded.width, bounded.height)
                val sampled = PosterPalette.sampleAndQuantize(
                    pixels, bounded.width, bounded.height,
                    maxColors = MAX_COLORS,
                )
                if (sampled.isNotEmpty()) {
                    sampled
                } else {
                    // Repli : extraction par la bibliothèque palette.
                    Palette.from(bounded).maximumColorCount(MAX_COLORS).generate()
                        .swatches.map {
                            CoverColorChoice.Swatch(argb = it.rgb, population = it.population)
                        }
                }
            }.getOrDefault(emptyList())
        }
        if (extracted.isNotEmpty()) swatchCache.put(imageUrl, extracted)
        return extracted
    }

    /** Réduit un bitmap à [SAMPLE_SIZE] px de côté au maximum. */
    private fun boundBitmap(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= SAMPLE_SIZE) return bitmap
        val scale = SAMPLE_SIZE.toFloat() / longest.toFloat()
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private fun drawableToBitmap(drawable: android.graphics.drawable.Drawable): Bitmap? {
        (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let { return it }
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bmp
    }

    private const val SAMPLE_SIZE = 96
    private const val MAX_COLORS = 16
}
