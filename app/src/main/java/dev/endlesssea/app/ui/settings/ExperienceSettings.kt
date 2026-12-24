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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val hideBar by viewModel.hideFloatingBar.collectAsStateWithLifecycle()
    val labels by viewModel.navLabelMode.collectAsStateWithLifecycle()
    val barScale by viewModel.barScale.collectAsStateWithLifecycle()
    val barLift by viewModel.barLift.collectAsStateWithLifecycle()
    val barWide by viewModel.barWide.collectAsStateWithLifecycle()
    val subScale by viewModel.subScale.collectAsStateWithLifecycle()
    val subBg by viewModel.subBgAlpha.collectAsStateWithLifecycle()
    val subBottom by viewModel.subBottom.collectAsStateWithLifecycle()
    val subTextColor by viewModel.subTextColor.collectAsStateWithLifecycle()
    val nsfw by viewModel.showNsfw.collectAsStateWithLifecycle()
    // Le résolveur DNS se règle une seule fois, dans Téléchargement.

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (part == "layout") {
        val floating by viewModel.floatingBar.collectAsStateWithLifecycle()
        val navStyle by viewModel.navBarStyle.collectAsStateWithLifecycle()
        Text(dev.endlesssea.app.i18n.t("Aperçu de la barre"), style = MaterialTheme.typography.titleMedium)
        // L'apercu montre desormais QUATRE onglets et suit le style choisi.
        // Avec un seul onglet, « pilule dynamique » et « pilule flottante »
        // etaient strictement indiscernables : leur difference porte
        // justement sur le traitement de l'onglet actif par rapport aux
        // autres.
        NavBarPreview(
            style = navStyle,
            labelMode = labels,
            scale = barScale,
            lift = barLift,
            wide = barWide,
            floating = floating,
            hidden = hideBar,
        )
        Text(
            dev.endlesssea.app.i18n.t(navBarStyleExplanation(navStyle)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val glassOn by viewModel.glassEnabled.collectAsStateWithLifecycle()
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

        }
        if (part == "playback") {
        Text(dev.endlesssea.app.i18n.t("Aperçu des sous-titres"), style = MaterialTheme.typography.titleMedium)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(bottom = (subBottom * 1.2f).dp, top = 28.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                dev.endlesssea.app.i18n.t("Les sous-titres restent lisibles"),
                color = androidx.compose.ui.graphics.Color(subTextColor),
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

