package dev.endlesssea.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.SectionMenuButton
import dev.endlesssea.app.ui.focus.esFocusRing
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/**
 * Barre supérieure éditoriale de l'accueil :
 * - Menu de section avec logo (allégé, voir SectionMenu)
 * - Pilule sélecteur de source active
 *
 * La recherche générale reste une action directe de navigation : elle ne
 * passe ni par les réglages ni par un filtre local à l'écran.
 */
@Composable
fun HomeTopBar(
    activeExtensionName: String?,
    extensionCount: Int = 0,
    onOpenSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    /** Densité compacte (variantes d'accueil compact/minimal). */
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    overlay: Boolean = false,
) {
    if (overlay) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionMenuButton(home = true)
            Surface(
                onClick = onOpenMenu,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.34f),
                contentColor = androidx.compose.ui.graphics.Color.White,
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(activeExtensionName ?: t("Toutes mes sources"), Modifier.weight(1f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(20.dp))
                }
            }
            Surface(shape = RoundedCornerShape(18.dp), color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.34f)) {
                IconButton(onClick = onOpenSearch, modifier = Modifier.size(48.dp).testTag("home_overlay_search")) {
                    Icon(Icons.Filled.Search, t("Rechercher"), tint = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        return
    }
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 8.dp),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionMenuButton(home = true)

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .esFocusRing(cornerDp = 16f)
                    .clip(RoundedCornerShape(16.dp))
                    .minimumInteractiveComponentSize()
                    .semantics {
                        role = Role.Button
                        contentDescription = t("Changer de source")
                    }
                    .testTag("home_source_switcher_pill")
                    .clickable(onClick = onOpenMenu),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        if (!compact) Text(
                            text = t("Accueil"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = activeExtensionName ?: t("Toutes mes sources"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (extensionCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Text(
                                text = "$extensionCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
            ) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.size(48.dp).testTag("home_search_button"),
                ) {
                    Icon(Icons.Filled.Search, t("Rechercher"))
                }
            }
        }
    }
}
