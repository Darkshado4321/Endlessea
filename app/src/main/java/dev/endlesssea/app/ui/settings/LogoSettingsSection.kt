package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.branding.AppLogos

@Composable
internal fun LogoSettingsSection(
    selected: String,
    onSelect: (String) -> Unit,
    tint: String = dev.endlesssea.app.branding.LogoTint.ORIGINAL,
    onSelectTint: (String) -> Unit = {},
    scale: Float = 1.9f,
    onSelectScale: (Float) -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(dev.endlesssea.app.i18n.t("Logos de l'application"), style = MaterialTheme.typography.titleMedium)
        Text(dev.endlesssea.app.i18n.t("Choisis le logo de l'application : il s'affiche dans l'interface et comme icône du téléphone. Le lanceur peut mettre quelques secondes à actualiser l'icône."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AppLogos.all.chunked(2).forEach { choices ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { logo ->
                    OutlinedCard(onClick = { onSelect(logo.id) }, modifier = Modifier.weight(1f),
                        colors = CardDefaults.outlinedCardColors(containerColor = if (selected == logo.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                painter = painterResource(logo.drawable),
                                contentDescription = logo.label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(128.dp),
                            )
                            Text(dev.endlesssea.app.i18n.t(logo.label), style = MaterialTheme.typography.labelLarge)
                            Text(if (selected == logo.id) "Sélectionné" else "Choisir", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        LogoTintRow(tint = tint, onSelect = onSelectTint)
        // §chantier-L : logo_scale exposé avec aperçu (défaut 1,9 inchangé).
        Text(dev.endlesssea.app.i18n.t("Taille du logo dans l'interface"), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(AppLogos.resolve(selected).drawable),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size((64f * scale / 1.9f).dp)
                    .testTag("logo_scale_preview"),
            )
            Slider(
                value = scale,
                onValueChange = onSelectScale,
                valueRange = 1.2f..2.4f,
                modifier = Modifier.weight(1f).testTag("logo_scale_slider"),
            )
            Text("%.1f".format(scale), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * §logo-teinte — choix de la teinte du logo.
 *
 * Cette rangee existe parce que la preference `logo_tint` etait ecrite par
 * `setLogoTint`, qui affichait meme un message « Logo teinte X », alors
 * qu'aucun ecran ne permettait de la choisir et qu'aucun rendu ne la
 * lisait. L'application confirmait un changement qui n'avait jamais lieu.
 */
@Composable
private fun LogoTintRow(tint: String, onSelect: (String) -> Unit) {
    val courant = dev.endlesssea.app.branding.LogoTint.normalize(tint)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(dev.endlesssea.app.i18n.t("Teinte du logo"), style = MaterialTheme.typography.titleSmall)
        Text(
            dev.endlesssea.app.i18n.t(dev.endlesssea.app.branding.LogoTint.description(courant)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dev.endlesssea.app.branding.LogoTint.ALL.forEach { id ->
                FilterChip(
                    selected = courant == id,
                    onClick = { onSelect(id) },
                    modifier = Modifier.testTag("logo_tint_$id"),
                    label = {
                        Text(
                            dev.endlesssea.app.i18n.t(dev.endlesssea.app.branding.LogoTint.label(id)),
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
        }
    }
}
