package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Réglages groupés avec un aperçu, pour voir l'effet avant de quitter la page. */
@Composable
fun ExperienceSettings(viewModel: SettingsViewModel, part: String = "layout") {
    val hideBar by viewModel.hideFloatingBar.collectAsState()
    val labels by viewModel.navLabelMode.collectAsState()
    val barScale by viewModel.barScale.collectAsState()
    val barLift by viewModel.barLift.collectAsState()
    val barWide by viewModel.barWide.collectAsState()
    val hideFab by viewModel.hideFab.collectAsState()
    val fabScale by viewModel.fabScale.collectAsState()
    val fabLift by viewModel.fabLift.collectAsState()
    val fabWide by viewModel.fabWide.collectAsState()
    val subScale by viewModel.subScale.collectAsState()
    val subBg by viewModel.subBgAlpha.collectAsState()
    val subBottom by viewModel.subBottom.collectAsState()
    val nsfw by viewModel.showNsfw.collectAsState()
    // Le résolveur DNS se règle une seule fois, dans Téléchargement.

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (part == "layout") {
        Text(dev.endlesssea.app.i18n.t("Aperçu de la barre"), style = MaterialTheme.typography.titleMedium)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(bottom = barLift.dp, top = 12.dp, start = 8.dp, end = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (hideBar) Text(dev.endlesssea.app.i18n.t("Barre masquée"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Row(
                Modifier.graphicsLayer { scaleX = barScale; scaleY = barScale }
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dev.endlesssea.app.i18n.t("⌂"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                if (labels != "none") Text(dev.endlesssea.app.i18n.t(" Accueil"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary)
            }
        }
        val floating by viewModel.floatingBar.collectAsState()
        val glassOn by viewModel.glassEnabled.collectAsState()
        SwitchRow("Barre flottante", floating, viewModel::setFloatingBar)
        SwitchRow("Verre", glassOn, viewModel::setGlassEnabled)
        SwitchRow("Masquer la barre flottante", hideBar, viewModel::setHideFloatingBar)
        SwitchRow("Barre plus large", barWide, viewModel::setBarWide)
        Text(dev.endlesssea.app.i18n.t("Lettres de la barre"), style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("none" to "Sans lettres", "selected" to "Onglet actif", "all" to "Tous les mots").forEach { (key, label) ->
                FilterChip(selected = labels == key, onClick = { viewModel.setNavLabelMode(key) }, label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) })
            }
        }
        Text(dev.endlesssea.app.i18n.t("Taille de la barre"), style = MaterialTheme.typography.bodySmall)
        Slider(barScale, viewModel::setBarScale, valueRange = 0.8f..1.6f)
        Text(dev.endlesssea.app.i18n.t("Hauteur de la barre"), style = MaterialTheme.typography.bodySmall)
        Slider(barLift.toFloat(), { viewModel.setBarLift(it.toInt()) }, valueRange = 0f..64f)

        Text(dev.endlesssea.app.i18n.t("Bouton flottant"), style = MaterialTheme.typography.titleMedium)
        Box(Modifier.fillMaxWidth().height(72.dp).padding(bottom = fabLift.dp), contentAlignment = Alignment.BottomEnd) {
            if (!hideFab) Box(
                Modifier.graphicsLayer { scaleX = fabScale; scaleY = fabScale }
                    .clip(if (fabWide) RoundedCornerShape(18.dp) else CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = if (fabWide) 22.dp else 14.dp, vertical = 14.dp),
            ) { Text(dev.endlesssea.app.i18n.t("Menu"), color = MaterialTheme.colorScheme.onPrimary, maxLines = 1, softWrap = false) }
        }
        SwitchRow("Masquer le bouton flottant", hideFab, viewModel::setHideFab)
        SwitchRow("Bouton plus large", fabWide, viewModel::setFabWide)
        Text(dev.endlesssea.app.i18n.t("Taille du bouton"), style = MaterialTheme.typography.bodySmall)
        Slider(fabScale, viewModel::setFabScale, valueRange = 0.8f..1.8f)
        Text(dev.endlesssea.app.i18n.t("Monter le bouton"), style = MaterialTheme.typography.bodySmall)
        Slider(fabLift.toFloat(), { viewModel.setFabLift(it.toInt()) }, valueRange = 0f..96f)

        }
        if (part == "playback") {
        Text(dev.endlesssea.app.i18n.t("Aperçu des sous-titres"), style = MaterialTheme.typography.titleMedium)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(bottom = (subBottom * 1.2f).dp, top = 28.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                dev.endlesssea.app.i18n.t("Les sous-titres restent lisibles"),
                color = androidx.compose.ui.graphics.Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .graphicsLayer { scaleX = subScale; scaleY = subScale }
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = subBg / 100f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                maxLines = 1,
                softWrap = false,
            )
        }
        Text(dev.endlesssea.app.i18n.t("Taille"), style = MaterialTheme.typography.bodySmall)
        Slider(subScale, viewModel::setSubScale, valueRange = 0.7f..2.2f)
        Text(dev.endlesssea.app.i18n.t("Fond"), style = MaterialTheme.typography.bodySmall)
        Slider(subBg.toFloat(), { viewModel.setSubBgAlpha(it.toInt()) }, valueRange = 0f..100f)
        Text(dev.endlesssea.app.i18n.t("Position"), style = MaterialTheme.typography.bodySmall)
        Slider(subBottom.toFloat(), { viewModel.setSubBottom(it.toInt()) }, valueRange = 2f..40f)

        }
        if (part == "advanced") {
        Text(dev.endlesssea.app.i18n.t("Contenu adulte"), style = MaterialTheme.typography.titleMedium)
        SwitchRow("Afficher les sources et résultats 18+", nsfw, viewModel::setShowNsfw)
        Text(
            dev.endlesssea.app.i18n.t("Désactivé, les extensions marquées 18+ et les résultats adultes sont cachés. Chaque personne reste responsable de ce qu'elle ouvre."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(dev.endlesssea.app.i18n.t(title), modifier = Modifier.weight(1f), maxLines = 2)
        Switch(checked, onChange)
    }
}

