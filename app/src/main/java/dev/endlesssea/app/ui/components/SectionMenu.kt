package dev.endlesssea.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

data class SectionMenuActions(val settings: () -> Unit = {}, val extensions: () -> Unit = {},
    val trackers: () -> Unit = {}, val calendar: () -> Unit = {},
    val history: () -> Unit = {}, val statistics: () -> Unit = {}, val suggestions: () -> Unit = {},
    val logo: Int = dev.endlesssea.app.R.drawable.logo_es_pellicule,
    /** Teinte du logo — voir [dev.endlesssea.app.branding.LogoTint]. */
    val logoTint: String = dev.endlesssea.app.branding.LogoTint.ORIGINAL,
    val glassOn: Boolean = true, val toggleGlass: () -> Unit = {})
val LocalSectionMenu = staticCompositionLocalOf { SectionMenuActions() }

@Composable
fun SectionMenuButton(icon: ImageVector? = null, home: Boolean = false) {
    val actions = LocalSectionMenu.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .testTag("section_menu_button")
                .clickable { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            if (home) {
                // §logo-teinte : jusqu'ici le logo etait toujours dessine
                // avec ses couleurs d'origine, quelle que soit la
                // preference — qui annoncait pourtant « Logo teinte X ».
                val teinte = dev.endlesssea.app.branding.LogoTint.normalize(actions.logoTint)
                val filtre = when (teinte) {
                    dev.endlesssea.app.branding.LogoTint.ACCENT ->
                        androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.primary)
                    dev.endlesssea.app.branding.LogoTint.MONOCHROME ->
                        androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer)
                    else -> null
                }
                Image(
                    painterResource(actions.logo),
                    "Menu : calendrier, paramètres, extensions et comptes",
                    Modifier.size(40.dp),
                    colorFilter = filtre,
                )
            }
            else Icon(icon ?: Icons.Default.MoreVert, "Menu : calendrier, paramètres, extensions et comptes", tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Pour vous"), maxLines = 1, softWrap = false) }, leadingIcon = { Icon(Icons.Default.AutoAwesome, null) }, onClick = { expanded = false; actions.suggestions() })
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Historique"), maxLines = 1, softWrap = false) }, leadingIcon = { Icon(Icons.Default.History, null) }, onClick = { expanded = false; actions.history() })
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Statistiques"), maxLines = 1, softWrap = false) }, leadingIcon = { Icon(Icons.Default.BarChart, null) }, onClick = { expanded = false; actions.statistics() })
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Calendrier"), maxLines = 1, softWrap = false) }, leadingIcon = { Icon(Icons.Default.DateRange, null) }, onClick = { expanded = false; actions.calendar() })
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Paramètres")) }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { expanded = false; actions.settings() })
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Extensions")) }, leadingIcon = { Icon(Icons.Default.Extension, null) }, onClick = { expanded = false; actions.extensions() })
            DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Comptes & suivi")) }, leadingIcon = { Icon(Icons.Default.AccountCircle, null) }, onClick = { expanded = false; actions.trackers() })
        }
    }
}
