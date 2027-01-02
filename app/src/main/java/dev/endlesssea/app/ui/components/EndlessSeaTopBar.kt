package dev.endlesssea.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Barre supérieure en verre liquide réutilisable des écrans principaux :
 * contraste garanti via GlassCard, cibles tactiles 48.dp, icône section et actions.
 */
@Composable
fun EndlessSeaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onSearch: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    /** Fleche de retour en tete de barre. Remplace l'icone de section. */
    onBack: (() -> Unit)? = null,
    /** Acces aux reglages, a droite de la barre. */
    onSettings: (() -> Unit)? = null,
    searchDescription: String = "Rechercher",
    menuDescription: String = "Menu",
    backDescription: String = "Retour",
    settingsDescription: String = "Parametres",
    iconTint: Color? = null,
) {
    // §preset : la barre du haut suit le preset via l'interfaceStyle :
    // glass (endless_sea), surface pleine bordée (epure_m3), surface plate (minimal).
    val interfaceStyle by dev.endlesssea.app.ui.components.UiTuning.interfaceStyle.collectAsState()
    val topRadius = when (interfaceStyle) {
        "epure_m3" -> 18.dp
        "minimal" -> 14.dp
        else -> 24.dp
    }
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("top_bar"),
        cornerRadius = topRadius,
        contentPadding = PaddingValues(horizontal = if (interfaceStyle == "minimal") 8.dp else 10.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                BarIcon(Icons.AutoMirrored.Filled.ArrowBack, backDescription, "top_bar_back", onBack)
            } else {
                SectionMenuButton(icon)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    dev.endlesssea.app.i18n.t(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        dev.endlesssea.app.i18n.t(subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onSearch != null) {
                    BarIcon(Icons.Filled.Search, searchDescription, "top_bar_search", onSearch)
                }
                if (onSettings != null) {
                    BarIcon(Icons.Filled.Settings, settingsDescription, "top_bar_settings", onSettings)
                }
                if (onMenu != null) {
                    // Trois points plutot que trois barres : le menu ouvre une
                    // liste d'actions, pas un tiroir de navigation. C'est la
                    // convention Android (overflow) et c'est ce qui a ete demande.
                    BarIcon(Icons.Filled.MoreVert, menuDescription, "top_bar_menu", onMenu)
                }
            }
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, description: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
            .testTag(tag)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}
