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
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.player.ShaderChainLoader
import dev.endlesssea.player.shaders.ShaderLibrary
import dev.endlesssea.player.shaders.UserShaderStore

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
    /** Message d'exécution réel, venant de `ShaderChainEffect.status`. */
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

        UserShadersSection(selected = selected, onChange = onChange)
    }
}

/**
 * §es-101 tranche 3 — shaders `.glsl` importés par l'utilisateur.
 *
 * Le magasin ([UserShaderStore]) et le chargeur de chaîne
 * ([ShaderChainLoader]) existaient sans interface : un shader importé ne
 * pouvait ni être ajouté ni activé. Ici : import borné (1 Mio, rejet
 * expliqué si aucune passe exploitable), liste avec passes et
 * avertissements, activation dans la même chaîne que les shaders livrés
 * (identifiants `user:…`, déjà compris par le chargeur), suppression
 * qui retire aussi de la chaîne.
 */
@Composable
private fun UserShadersSection(
    selected: List<String>,
    onChange: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { ShaderChainLoader.store(context) }
    var imported by remember { mutableStateOf(store.list()) }
    var message by remember { mutableStateOf<String?>(null) }
    var visibleImportedShaders by remember(imported.size) {
        mutableStateOf(minOf(8, imported.size))
    }
    val orderedImportedShaders = imported.sortedByDescending { it.id in selected }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    val name = uri.lastPathSegment?.substringAfterLast('/')
                        ?: "shader.glsl"
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            // Lecture bornée : 1 Mio + 1 octet pour détecter le dépassement.
                            val buffer = ByteArray((UserShaderStore.MAX_BYTES + 1).toInt())
                            var total = 0
                            while (total < buffer.size) {
                                val read = input.read(buffer, total, buffer.size - total)
                                if (read < 0) break
                                total += read
                            }
                            buffer.copyOf(total)
                        }
                    }.getOrNull()
                    when {
                        bytes == null -> UserShaderStore.ImportResult.Rejected(
                            "fichier illisible",
                        )
                        bytes.size > UserShaderStore.MAX_BYTES ->
                            UserShaderStore.ImportResult.Rejected(
                                "le fichier dépasse la limite de " +
                                    "${UserShaderStore.MAX_BYTES / 1024} Ko",
                            )
                        else -> store.import(
                            name,
                            bytes.toString(Charsets.UTF_8),
                        )
                    }
                }
                message = when (result) {
                    is UserShaderStore.ImportResult.Ok -> {
                        imported = store.list()
                        t("Shader importé :") + " " + result.entry.label +
                            " (${result.entry.passes} " + t("passes") + ")"
                    }
                    is UserShaderStore.ImportResult.Rejected ->
                        t("Import refusé :") + " " + result.reason
                }
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    Text(t("Shaders importés (.glsl)"), style = MaterialTheme.typography.titleMedium)
    Text(
        t(
            "Shaders mpv fournis par vous, exécutés sur le GPU dans la chaîne " +
                "ci-dessus. Limite 1 Mio, au moins une passe « hook » requise ; " +
                "tout rejet est expliqué.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(
        onClick = { picker.launch(arrayOf("*/*")) },
        modifier = Modifier.testTag("shader_import_btn"),
    ) { Text(t("Importer un shader .glsl")) }
    message?.let {
        Text(it, style = MaterialTheme.typography.bodySmall)
    }
    if (imported.isEmpty()) {
        Text(
            t("Aucun shader importé."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    for (entry in orderedImportedShaders.take(visibleImportedShaders)) {
        val on = entry.id in selected
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    MaterialTheme.colorScheme.surfaceVariant
                        .copy(alpha = if (on) 0.9f else 0.35f),
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = on,
                enabled = entry.usable,
                onCheckedChange = { want ->
                    onChange(if (want) selected + entry.id else selected - entry.id)
                },
                modifier = Modifier.testTag("shader_user_${entry.fileName}"),
            )
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${entry.fileName} · ${entry.passes} " + t("passes") +
                        " · ${entry.sizeBytes / 1024} Ko",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.warnings.forEach { warning ->
                    Text(
                        warning,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!entry.usable) {
                    Text(
                        t("Aucune passe exploitable : ce shader ne peut pas être activé."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    if (store.delete(entry.id)) {
                        if (on) onChange(selected - entry.id)
                        imported = store.list()
                        message = t("Shader supprimé :") + " " + entry.label
                    }
                },
                modifier = Modifier.testTag("shader_delete_${entry.fileName}"),
            ) { Text(t("Supprimer")) }
        }
    }
    if (visibleImportedShaders < orderedImportedShaders.size) {
        TextButton(
            onClick = {
                visibleImportedShaders = (visibleImportedShaders + 8)
                    .coerceAtMost(orderedImportedShaders.size)
            },
            modifier = Modifier.fillMaxWidth()
                .testTag("shader_imported_show_more"),
        ) {
            Text(t("Afficher la suite") +
                " (${orderedImportedShaders.size - visibleImportedShaders})")
        }
    }
    val activeUser = imported.filter { it.id in selected && it.usable }
    if (activeUser.isNotEmpty()) {
        Text(
            t("Shaders importés actifs :") + " " +
                activeUser.joinToString(", ") { it.label } +
                " (${activeUser.sumOf { it.passes }} " + t("passes") + ")",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Onglet « Shaders » des réglages du lecteur.
 *
 * L'encodage matériel intégré court-circuite toute la chaîne OpenGL — le
 * décodeur écrit alors directement sur la surface. Plutôt que de laisser
 * l'utilisateur cocher des shaders qui ne tourneront pas, on l'explique et
 * on nomme le réglage responsable : un écran grisé sans motif est le
 * défaut que j'ai déjà commis une fois ici.
 */
@Composable
fun PlayerShaderChainPart(viewModel: dev.endlesssea.app.ui.settings.SettingsViewModel) {
    val selected by viewModel.shaderChain.collectAsStateWithLifecycle()
    val embed by viewModel.mediacodecEmbed.collectAsStateWithLifecycle()

    if (embed) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(t("Chaîne de shaders"), style = MaterialTheme.typography.titleMedium)
            Text(
                t(
                    "Indisponible tant que « MediaCodec intégré » est actif : le décodeur écrit " +
                        "directement sur la surface d'affichage, sans passer par OpenGL. Désactivez-le " +
                        "dans « Moteur & Décodeur » pour utiliser les shaders.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    ShaderChainSection(
        selected = selected,
        // Hypothèse d'affichage : agrandissement typique 1080p depuis 720p.
        // Le coût exact dépend de la vidéo lue, qu'on ne connaît pas depuis
        // les réglages ; annoncer un ordre de grandeur vaut mieux que de
        // taire le coût.
        scaleRatio = 1.5f,
        runtimeNotice = shaderRuntimeNotice(),
        onChange = viewModel::setShaderChain,
    )
}

/**
 * Message d'exécution réel, s'il y a lieu.
 *
 * Il ne vient pas d'une supposition mais de ce que la dernière lecture a
 * effectivement produit. C'est la seule façon de répondre à « j'ai coché,
 * je ne vois rien » autrement que par une hypothèse.
 */
private fun shaderRuntimeNotice(): String? {
    val s = dev.endlesssea.player.shaders.ShaderChainEffect.status()
    return when {
        s.error != null ->
            "Lors de la dernière lecture, la chaîne a été désactivée : ${s.error}"
        s.silentlyInactive ->
            "Lors de la dernière lecture, ${s.requestedPasses} passe(s) ont été demandées et " +
                "aucune n'a pu s'exécuter."
        s.warnings.isNotEmpty() -> s.warnings.joinToString(" · ")
        else -> null
    }
}
