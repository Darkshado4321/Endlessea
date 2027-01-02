package dev.endlesssea.app.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EndlessSeaTopBar

/** Une application du catalogue, dans le style de la grille logicielle miyomi. */
data class AppItemUi(
    val id: String,
    val name: String,
    val kind: String,        // Lecteur / Liseuse / Extension / Outils
    val platform: String,    // Android · Chrome · TV
    val rating: Double,      // 0..5
    val downloads: Long,     // estimés
    val description: String,
    val accent: String,      // clé de palette pour l'icône
)

/** Catalogue statique inspiré de la grille logicielle de miyomi. */
val appsCatalog: List<AppItemUi> = listOf(
    AppItemUi("lecteur", "Lecteur Stream", "Lecteur", "Android", 4.7, 1_250_000,
        "Lecteur vidéo puissant avec synchronisation des marqueurs, HLS/DASH et sous-titres.", "primary"),
    AppItemUi("liseuse", "Liseuse Universelle", "Liseuse", "Android · Chrome", 4.6, 980_000,
        "Lecture de bandes dessinées, mangas et romans avec repérage de lecture.", "secondary"),
    AppItemUi("extensions", "Portail d'extensions", "Extension", "Android", 4.5, 760_000,
        "Catalogue d'extensions de sources pour étendre le contenu disponible.", "tertiary"),
    AppItemUi("agenda", "Calendrier des sorties", "Outils", "Android · TV", 4.3, 540_000,
        "Suivez les sorties et les diffusions à venir de vos séries préférées.", "primaryContainer"),
    AppItemUi("cloud", "Synchronisation Cloud", "Outils", "Chrome", 4.2, 410_000,
        "Synchronisez profils, historique et marqueurs entre vos appareils.", "secondaryContainer"),
    AppItemUi("lecture", "Lecture Continue", "Lecteur", "Android · TV", 4.4, 890_000,
        "Reprenez exactement où vous vous êtes arrêté, sur tous vos appareils.", "tertiaryContainer"),
    AppItemUi("telechargements", "Téléchargement", "Outils", "Android", 4.5, 670_000,
        "Gestion des téléchargements hors ligne avec organisation par séries.", "primary"),
    AppItemUi("stats", "Statistiques", "Outils", "Android", 4.1, 320_000,
        "Analyse de votre activité, de vos sources et de votre espace de stockage.", "secondary"),
)

@Composable
fun AppsScreen(
    onBack: () -> Unit = {},
    onOpenApp: (AppItemUi) -> Unit = {},
) {
    var category by remember { mutableStateOf<String?>(null) }
    var sortBy by remember { mutableStateOf<String>("downloads") }
    var selected by remember { mutableStateOf<AppItemUi?>(null) }

    val categories = remember { appsCatalog.map { it.kind }.distinct() }

    val visible = remember(category, sortBy) {
        val base = if (category == null) appsCatalog else appsCatalog.filter { it.kind == category }
        when (sortBy) {
            "rating" -> base.sortedByDescending { it.rating }
            "name" -> base.sortedBy { it.name }
            else -> base.sortedByDescending { it.downloads }
        }
    }

    Column(Modifier.fillMaxSize()) {
        EndlessSeaTopBar(
            title = t("Applications"),
            subtitle = t("Catalogue d'applications"),
            icon = Icons.Filled.GridView,
            onBack = onBack,
        )

        // §filtres + tri, style miyomi
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistChip(
                onClick = { category = null },
                border = null,
                label = { Text(t("Toutes"), maxLines = 1) },
            )
            categories.forEach { cat ->
                AssistChip(
                    onClick = { category = if (category == cat) null else cat },
                    border = null,
                    selected = category == cat,
                    label = { Text(t(cat), maxLines = 1) },
                )
            }
            Spacer(Modifier.weight(1f))
            AssistChip(
                onClick = {
                    sortBy = when (sortBy) {
                        "rating" -> "name"
                        "name" -> "downloads"
                        else -> "rating"
                    }
                },
                border = null,
                label = { Text(t(when (sortBy) { "rating" -> "Note"; "name" -> "Nom"; else -> "Popularité" }), maxLines = 1) },
            )
        }

        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(t("Aucune application dans cette catégorie."), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(visible, key = { it.id }) { app ->
                    AppCard(app = app, onClick = { selected = app })
                }
            }
        }
    }

    selected?.let { app ->
        AppDetailDialog(
            app = app,
            onDismiss = { selected = null },
            onOpen = {
                selected = null
                onOpenApp(app)
            },
        )
    }
}

@Composable
private fun AppCard(app: AppItemUi, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            // Icône d'application
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor(app.accent).copy(alpha = 0.22f),
                modifier = Modifier.size(46.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.GridView,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = accentColor(app.accent),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                t(app.name),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            // Badges : type + plateforme
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Badge(label = t(app.kind), container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer)
                Badge(label = app.platform, container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(modifier = Modifier.fillMaxWidth(), thickness = 0.5.dp)
            Spacer(Modifier.height(8.dp))
            // Note + téléchargements
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "%.1f".format(app.rating),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(3.dp))
                    Text(formatCount(app.downloads), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Badge(label: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = container,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)),
    ) {
        Text(
            t(label),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AppDetailDialog(app: AppItemUi, onDismiss: () -> Unit, onOpen: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t(app.name), fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Badge(label = t(app.kind), container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer)
                    Badge(label = app.platform, container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Spacer(Modifier.height(10.dp))
                Text(t(app.description), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("%.1f".format(app.rating), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Text(t("Note"), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(formatCount(app.downloads), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text(t("Téléchargements"), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onOpen) { Text(t("Ouvrir")) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("Fermer")) }
        },
    )
}

private fun accentColor(key: String): androidx.compose.ui.graphics.Color = when (key) {
    "primary" -> MaterialTheme.colorScheme.primary
    "secondary" -> MaterialTheme.colorScheme.secondary
    "tertiary" -> MaterialTheme.colorScheme.tertiary
    "primaryContainer" -> MaterialTheme.colorScheme.primaryContainer
    "secondaryContainer" -> MaterialTheme.colorScheme.secondaryContainer
    "tertiaryContainer" -> MaterialTheme.colorScheme.tertiaryContainer
    else -> MaterialTheme.colorScheme.primary
}

private fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> "%.1f M".format(n / 1_000_000.0)
    n >= 1_000 -> "%d K".format(n / 1_000)
    else -> n.toString()
}
