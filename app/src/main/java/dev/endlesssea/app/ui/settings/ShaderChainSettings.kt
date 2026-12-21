package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.player.shaders.ShaderLibrary

/**
 * Réglage de la chaîne de shaders.
 *
 * Trois choses que cet écran doit faire, et que l'ancien panneau d'effets
 * ne faisait pas :
 *
 *  - **montrer l'ordre**, parce que l'ordre change le résultat ;
 *  - **dire le coût**, parce qu'empiler six passes se paie en autonomie et
 *    en chaleur, pas en qualité ;
 *  - **signaler ce qui ne s'exécute pas**. Un shader coché qui ne tourne
 *    pas est le défaut exact qu'on vient de corriger ; le reproduire dans
 *    l'interface n'aurait aucun sens.
 */

/** Ce que l'écran doit afficher, calculé hors de Compose pour être testable. */
data class ShaderChainSummary(
    val chosen: List<ShaderLibrary.Entry>,
    val conflicts: List<Pair<ShaderLibrary.Entry, ShaderLibrary.Entry>>,
    val totalPasses: Int,
    val fullscreenCost: Float,
) {
    /** Phrase principale : ce qui s'appliquera réellement. */
    val appliedLine: String
        get() = if (chosen.isEmpty()) {
            "Aucun shader actif — l'image passe sans traitement supplémentaire."
        } else {
            "Appliqué : ${chosen.size} shader(s), $totalPasses passes, " +
                "soit environ ${"%.1f".format(fullscreenCost)} rendu(s) plein écran par image."
        }

    /**
     * Avertissement de charge.
     *
     * Le seuil n'est pas arbitraire : au-delà de quatre rendus plein écran
     * par image, un appareil milieu de gamme ne tient plus les 24 images
     * par seconde en 1080p, et la chute se manifeste par des saccades que
     * l'utilisateur attribuera à sa connexion, pas à ce réglage.
     */
    val loadWarning: String?
        get() = when {
            fullscreenCost > 6f -> "Charge très élevée. Attendez-vous à des saccades et à une " +
                "batterie qui chauffe. Retirez un agrandisseur en priorité."
            fullscreenCost > 4f -> "Charge élevée. Sur un appareil milieu de gamme, la lecture " +
                "en 1080p peut saccader."
            else -> null
        }
}

/**
 * Calcule le résumé. Fonction pure : c'est ce qui permet de vérifier par
 * la CI que l'écran dit la vérité, sans lancer l'interface.
 */
fun summarizeShaderChain(ids: List<String>, scaleRatio: Float): ShaderChainSummary {
    val chosen = ShaderLibrary.inExecutionOrder(ids)
    return ShaderChainSummary(
        chosen = chosen,
        conflicts = ShaderLibrary.conflicts(ids),
        totalPasses = chosen.sumOf { it.passes },
        fullscreenCost = ShaderLibrary.totalFullscreenPasses(ids, scaleRatio),
    )
}

@Composable
fun ShaderChainSection(
    selected: List<String>,
    scaleRatio: Float,
    /** Message d'exécution réel, venant de `ShaderChainEffect.status()`. */
    runtimeNotice: String?,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = summarizeShaderChain(selected, scaleRatio)

    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(t("Chaîne de shaders"), style = MaterialTheme.typography.titleMedium)
        Text(
            t(
                "Ces traitements s'exécutent en plusieurs passes sur le GPU, comme dans mpv. " +
                    "L'ordre ci-dessous est l'ordre d'exécution réel.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Ce qui s'applique, avant la liste des cases à cocher : on lit la
        // conséquence puis les causes, pas l'inverse.
        Text(
            t(summary.appliedLine),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        summary.loadWarning?.let {
            Text(t(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        for ((a, b) in summary.conflicts) {
            Text(
                t(
                    "« ${a.label} » et « ${b.label} » font le même travail. Les enchaîner fait " +
                        "retravailler au second les pixels inventés par le premier.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        runtimeNotice?.let {
            Text(t(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(2.dp))

        for (entry in ShaderLibrary.BUILT_IN) {
            val on = entry.id in selected
            val position = summary.chosen.indexOfFirst { it.id == entry.id }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (on) 0.9f else 0.35f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = on,
                    onCheckedChange = { want ->
                        onChange(if (want) selected + entry.id else selected - entry.id)
                    },
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (position >= 0) {
                            // Le rang affiché est le rang d'EXÉCUTION, pas
                            // celui de la case dans la liste : c'est le
                            // seul qui décrive ce qui se passe.
                            Text(
                                "${position + 1}. ",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(t(entry.label), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        t(entry.description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        t("${entry.passes} passes · coût ${entry.cost.label}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
