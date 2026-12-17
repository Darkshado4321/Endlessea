package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Jetons visuels de l'interface Cinema v3 pour Endless Sea.
 * Esthétique épurée, contrastes doux, surfaces vitrées sombres et lisibilité maximale
 * même sur des scènes de film très lumineuses.
 */
object CinemaHudTokens {
    val ScrimTop = Color(0xCC06080D)
    val ScrimBottom = Color(0xE606080D)
    val GlassSurface = Color(0x9E10141E)
    val GlassSurfaceElevated = Color(0xCC161C2A)
    val GlassBorder = Color(0x33FFFFFF)
    val GlassHighlight = Color(0x1AFFFFFF)

    val TextPrimary = Color(0xFFF5F7FA)
    val TextSecondary = Color(0xB8C7D1E0)
    val TextMuted = Color(0x7A9AA7BD)

    val AccentCinema = Color(0xFF4CA8FF)
    val AccentWarm = Color(0xFFFFB454)
    val AccentSuccess = Color(0xFF3FD39A)
    val AccentDanger = Color(0xFFFF5C72)

    val TrackBackground = Color(0x47FFFFFF)
    val TrackBuffered = Color(0x7AFFFFFF)

    val PillShape = RoundedCornerShape(999.dp)
    val CardShape = RoundedCornerShape(20.dp)
    val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val ControlButtonSize = 44.dp
    val CenterPlaySize = 72.dp
}
