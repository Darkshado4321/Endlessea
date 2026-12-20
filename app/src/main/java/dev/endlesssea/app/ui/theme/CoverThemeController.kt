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
import coil.ImageLoader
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

    /** Couleur effectivement appliquée, après amortissement. */
    var appliedArgb by mutableStateOf<Int?>(null)
        private set

    /** Couleur revendiquée par le sommet de la pile, avant amortissement. */
    private var pendingArgb by mutableStateOf<Int?>(null)

    fun push(ownerId: String, argb: Int?) {
        stack.push(ownerId, argb)
        pendingArgb = stack.currentArgb
    }

    fun pop(ownerId: String) {
        stack.pop(ownerId)
        pendingArgb = stack.currentArgb
    }

    fun reset() {
        stack.clear()
        pendingArgb = null
        appliedArgb = null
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
        LaunchedEffect(target) {
            val wait = stack.delayFor(appliedArgb, target)
            if (wait > 0L) delay(wait)
            appliedArgb = target
        }
    }

    /**
     * Déclare la couverture de l'écran courant et la retire en sortie.
     *
     * Le retrait passe par `DisposableEffect` : sans lui, quitter l'écran
     * laisserait sa couleur régner sur tous les suivants.
     */
    @Composable
    fun FollowCover(ownerId: String, imageUrl: String?, enabled: Boolean) {
        val context = LocalContext.current
        LaunchedEffect(ownerId, imageUrl, enabled) {
            val colour = if (!enabled || imageUrl.isNullOrBlank()) {
                null
            } else {
                extractDominant(context, imageUrl)
            }
            push(ownerId, colour)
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
        withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(SAMPLE_SIZE)
                    .scale(Scale.FILL)
                    .allowHardware(false) // Palette doit lire les pixels.
                    .build()
                val drawable = ImageLoader(context).execute(request).drawable ?: return@runCatching null
                val bitmap = drawableToBitmap(drawable) ?: return@runCatching null
                val palette = Palette.from(bitmap).maximumColorCount(MAX_COLORS).generate()
                val swatches = palette.swatches.map {
                    CoverColorChoice.Swatch(argb = it.rgb, population = it.population)
                }
                CoverColorChoice.pick(swatches)?.let(CoverColorChoice::opaque)
            }.getOrNull()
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
