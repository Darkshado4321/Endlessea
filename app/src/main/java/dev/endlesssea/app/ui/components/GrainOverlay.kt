package dev.endlesssea.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode

/**
 * §theme : « Grain Texture » — très légère texture de film posée sur
 * toute l'interface (comme la page Interface). Statique, déterministe (graine fixe),
 * petits points blancs/noirs quasi transparents — aucun coût GPU visible.
 */
@Composable
fun GrainOverlay(modifier: Modifier = Modifier, density: Int = 1400) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    // Chantier F : densité plafonnée par budget (0 en palier minimal)
    // et points normalisés mémoïsés — avant, liste + filtres + maps
    // étaient régénérés à CHAQUE dessin plein écran.
    val budget = dev.endlesssea.app.max13f.rememberMaterialBudget()
    val capped = density.coerceIn(0, budget.grainDensityCap)
    if (capped <= 0) return
    val pts = remember(capped) {
        val rnd = kotlin.random.Random(7_331)
        List(capped) { Offset(rnd.nextFloat(), rnd.nextFloat()) }
    }
    val (whitePts, blackPts) = remember(pts) {
        pts.filterIndexed { i, _ -> i % 2 == 0 } to pts.filterIndexed { i, _ -> i % 2 != 0 }
    }
    Canvas(modifier.fillMaxSize()) {
        val white = Color.White.copy(alpha = 0.035f)
        val black = Color.Black.copy(alpha = 0.045f)
        val wPts = whitePts.map { Offset(it.x * size.width, it.y * size.height) }
        val bPts = blackPts.map { Offset(it.x * size.width, it.y * size.height) }
        drawPoints(wPts, PointMode.Points, white, strokeWidth = 2f)
        drawPoints(bPts, PointMode.Points, black, strokeWidth = 2f)
        onSurface.hashCode() // ref thème si le schéma change (composition)
    }
}
