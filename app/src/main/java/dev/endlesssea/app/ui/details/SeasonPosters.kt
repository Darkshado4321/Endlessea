package dev.endlesssea.app.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.components.UiTuning

private val GENERIC_SEASON = Regex(
    """(?i)^(saison|season|cour|specials?|spéciaux|ova|ona|movie|film|épisode|episode)(\s*\d+)?$""",
)
private val LANG_TOKEN = Regex(
    """(?i)\b(vf|vfq|vostfr|vosten|vostde|vostes|vostit|vostpt|vosta|vo|multi|dub|sub)\b""",
)

/** Un nom d'arc reste visible. « Saison 2 » ou « Saison 2 VF » non. */
internal fun isGenericSeasonName(name: String): Boolean {
    val stripped = LANG_TOKEN.replace(name, " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    return stripped.isBlank() || GENERIC_SEASON.matches(stripped)
}

/** Nom suivi sur le tracker : le nom de saison, jamais l'arc ni le titre entier. */
internal fun trackingSeasonName(number: Int, name: String?, arcName: String?): String {
    val named = name?.trim()?.takeIf { it.isNotBlank() && !isGenericSeasonName(it) }
    val arc = arcName?.trim().orEmpty()
    if (named != null && !named.equals(arc, ignoreCase = true)) return named
    return when (number) {
        0 -> "Spéciaux"
        else -> "Saison $number"
    }
}

internal fun seasonDisplayTitle(number: Int?, name: String?, arcName: String?): String {
    val arc = arcName?.trim()?.takeIf { it.isNotBlank() && !isGenericSeasonName(it) }
    if (arc != null) return arc
    val named = name?.trim()?.takeIf { it.isNotBlank() && !isGenericSeasonName(it) }
    if (named != null) return named
    return when (number) {
        null -> "Toutes"
        0 -> "Spéciaux"
        else -> "Saison $number"
    }
}

internal fun seasonPoster(explicit: String?, episodeThumb: String?, titlePoster: String?): String? =
    explicit?.takeIf { it.isNotBlank() }
        ?: episodeThumb?.takeIf { it.isNotBlank() }
        ?: titlePoster?.takeIf { it.isNotBlank() }

fun posterShapeOf(kind: String): Shape = when (kind) {
    "circle" -> CircleShape
    "square" -> RoundedCornerShape(6.dp)
    "wide" -> RoundedCornerShape(14.dp)
    else -> RoundedCornerShape(16.dp)
}

fun posterAspectOf(kind: String): Float = when (kind) {
    "circle", "square" -> 1f
    "wide" -> 16f / 9f
    else -> 2f / 3f
}

@Composable
internal fun SeasonPosterRow(
    seasons: List<Int>,
    selected: Int?,
    showAll: Boolean,
    titleOf: (Int) -> String,
    posterOf: (Int?) -> String?,
    onSelect: (Int?) -> Unit,
) {
    val shapeKind by UiTuning.seasonPosterShape.collectAsStateWithLifecycle()
    val shape = posterShapeOf(shapeKind)
    val aspect = posterAspectOf(shapeKind)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(seasons, key = { it }) { season ->
            val wide = shapeKind != "circle" && shapeKind != "square"
            SeasonPosterCard(
                titleOf(season),
                posterOf(season),
                selected == season,
                if (wide) RoundedCornerShape(14.dp) else shape,
                if (wide) 16f / 9f else aspect,
                if (wide) 176.dp else 116.dp,
            ) { onSelect(season) }
        }
        if (showAll) {
            item(key = "all") {
                val wide = shapeKind != "circle" && shapeKind != "square"
                SeasonPosterCard(
                    "Toutes",
                    posterOf(null),
                    selected == null,
                    if (wide) RoundedCornerShape(14.dp) else shape,
                    if (wide) 16f / 9f else aspect,
                    if (wide) 176.dp else 116.dp,
                ) { onSelect(null) }
            }
        }
    }
}

@Composable
private fun SeasonPosterCard(
    title: String,
    poster: String?,
    selected: Boolean,
    shape: Shape,
    aspect: Float,
    cardWidth: androidx.compose.ui.unit.Dp = if (aspect > 1.2f) 196.dp else 128.dp,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.width(cardWidth).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = DetailsGlassPalette.CardBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
    ) {
    Column(Modifier.padding(7.dp)) {
        Box(
            Modifier
                .aspectRatio(aspect)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            dev.endlesssea.app.SafeAsyncImage(
                url = poster,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (selected) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)))
            }
        }
        Text(
            dev.endlesssea.app.i18n.t(title),
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    }
}
