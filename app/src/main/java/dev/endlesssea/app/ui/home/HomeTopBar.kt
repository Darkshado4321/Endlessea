package dev.endlesssea.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun HomeTopBar(
    activeExtensionName: String?,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenProgramme: () -> Unit = {},
    onOpenNews: () -> Unit = {},
    onOpenForYou: () -> Unit = {},
) {
    dev.endlesssea.app.ui.components.GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            dev.endlesssea.app.ui.components.SectionMenuButton(home = true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    dev.endlesssea.app.i18n.t("Accueil"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    activeExtensionName ?: dev.endlesssea.app.i18n.t("Toutes"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Default.Search, contentDescription = dev.endlesssea.app.i18n.t("Rechercher"), tint = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = onOpenMenu) {
                Icon(Icons.Default.MoreVert, contentDescription = dev.endlesssea.app.i18n.t("Changer de source"), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
