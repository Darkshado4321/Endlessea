package dev.endlesssea.app.ui.downloads

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.downloads.DownloadMethodPreference
import dev.endlesssea.app.downloads.ExternalDownload
import dev.endlesssea.app.downloads.ExternalDownloadMethod
import dev.endlesssea.app.downloads.ExternalDownloadSpec
import dev.endlesssea.app.downloads.ExternalDownloadStore
import dev.endlesssea.app.downloads.ExternalStreamKind
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsFeedbackKind
import dev.endlesssea.app.ui.components.EsSheetHeader
import dev.endlesssea.app.ui.components.LocalEsFeedback
import dev.endlesssea.app.ui.focus.esFocusRing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dev.endlesssea.core.util.DateFormats

/**
 * §tranche14-H — feuille de choix « Télécharger » (rapport F §9.2).
 *
 * Un seul composant, réutilisé depuis la feuille épisode et la carte
 * téléchargement (toutes variantes) : trois grandes lignes tactiles,
 * destination réelle en sous-titre, méthodes inéligibles désactivées
 * **avec la raison**, avertissements en-têtes/cookies/proxy/carte SD
 * avant l'envoi, anti-doublon croisé avec l'état interne, anti-double-tap
 * et états envoi/envoyé/erreur portés par la ligne cliquée.
 *
 * Aucun nom d'autre application : « gestionnaire Android » et « autre
 * application » seulement, le sélecteur système fait le reste.
 */
data class ExternalDownloadRequest(
    val title: String,
    val description: String = "",
    val url: String,
    val streamType: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val fileName: String,
    val subtitleCount: Int = 0,
    val mediaId: String? = null,
    val episodeId: String? = null,
    val quality: String? = null,
    val language: String? = null,
    /** Statut interne connu (carte), null si inconnu (feuille épisode). */
    val internalStatus: String? = null,
    val hasCustomFolder: Boolean = false,
    val wifiOnly: Boolean = false,
    val requireCharging: Boolean = false,
    /** Destination interne réelle quand elle est connue de l'appelant. */
    val internalDestinationLabel: String? = null,
    /** Mise en file interne ; null quand le téléchargement existe déjà. */
    val onInternal: (() -> Unit)? = null,
    /** Pause du téléchargement interne proposée en cas de doublon. */
    val onPauseInternal: (() -> Unit)? = null,
    /**
     * §tranche14-O : raison honnête quand l'interne n'est pas proposé
     * depuis cet écran (lecteur), au lieu du faux « déjà là ».
     */
    val internalUnavailableReason: String? = null,
)

fun ExternalDownloadRequest.dedupeKey(method: ExternalDownloadMethod): String =
    ExternalDownloadSpec.dedupeKey(
        mediaId = mediaId,
        episodeId = episodeId,
        quality = quality,
        language = language,
        method = method,
        url = url,
        fallbackTitle = if (mediaId.isNullOrBlank() && episodeId.isNullOrBlank()) {
            fileName
        } else {
            ""
        },
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExternalDownloadChoiceSheet(
    request: ExternalDownloadRequest,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val feedback = LocalEsFeedback.current
    val spec = remember(request.url, request.streamType, request.headers, request.fileName) {
        ExternalDownloadSpec.spec(
            url = request.url,
            streamType = request.streamType,
            headers = request.headers,
            fileName = request.fileName,
            subtitleCount = request.subtitleCount,
            hasCustomFolder = request.hasCustomFolder,
        )
    }
    val preference = remember(request.url) {
        ExternalDownloadStore.methodPreference(context)
    }
    var rememberChoice by remember(request.url) {
        mutableStateOf(preference != DownloadMethodPreference.ASK)
    }
    var sendingMethod by remember(request.url) {
        mutableStateOf<ExternalDownloadMethod?>(null)
    }
    var sentMethod by remember(request.url) {
        mutableStateOf<ExternalDownloadMethod?>(null)
    }
    var errorMessage by remember(request.url) { mutableStateOf<String?>(null) }
    var pendingMethod by remember(request.url) {
        mutableStateOf<ExternalDownloadMethod?>(null)
    }
    var pauseInternal by remember(request.url) { mutableStateOf(true) }

    fun announce(message: String, success: Boolean) {
        if (feedback != null) {
            feedback.show(
                message,
                if (success) EsFeedbackKind.Success else EsFeedbackKind.Error,
            )
        } else {
            // Hors hôte de retour unifié (fiche) : le succès n'est jamais
            // jeté en silence, même sans snackbar d'écran.
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun applyPreference(method: ExternalDownloadMethod) {
        when {
            rememberChoice -> ExternalDownloadStore.setMethodPreference(
                context,
                DownloadMethodPreference.of(method),
            )
            preference.methodOrNull == method ->
                ExternalDownloadStore.setMethodPreference(
                    context,
                    DownloadMethodPreference.ASK,
                )
        }
    }

    fun send(method: ExternalDownloadMethod) {
        if (sendingMethod != null || sentMethod != null) return
        errorMessage = null
        when (method) {
            ExternalDownloadMethod.INTERNAL -> {
                val onInternal = request.onInternal ?: return
                sendingMethod = method
                applyPreference(method)
                onInternal()
                sentMethod = method
                sendingMethod = null
                announce(t("Téléchargement ajouté dans EndlessSea"), success = true)
                onDismiss()
            }
            ExternalDownloadMethod.SYSTEM,
            ExternalDownloadMethod.OTHER_APP -> {
                sendingMethod = method
                val result = if (method == ExternalDownloadMethod.SYSTEM) {
                    ExternalDownload.system(
                        context = context,
                        url = request.url,
                        spec = spec,
                        title = request.title,
                        description = request.description,
                        wifiOnly = request.wifiOnly,
                        requireCharging = request.requireCharging,
                    )
                } else {
                    ExternalDownload.otherApp(
                        context = context,
                        url = request.url,
                        spec = spec,
                        title = request.title,
                    )
                }
                sendingMethod = null
                if (result.success) {
                    ExternalDownloadStore.recordSent(
                        context = context,
                        dedupeKey = request.dedupeKey(method),
                        systemId = result.systemId,
                    )
                    applyPreference(method)
                    sentMethod = method
                    announce(result.message, success = true)
                    onDismiss()
                } else {
                    // Échec : la feuille reste ouverte, raison visible,
                    // repli interne/système toujours à portée.
                    errorMessage = result.message
                    announce(result.message, success = false)
                }
            }
        }
    }

    fun choose(method: ExternalDownloadMethod) {
        if (sendingMethod != null || sentMethod != null) return
        if (method == ExternalDownloadMethod.INTERNAL) {
            send(method)
            return
        }
        val key = request.dedupeKey(method)
        val decision = ExternalDownloadSpec.duplicateDecision(
            internalStatus = request.internalStatus,
            alreadySentAtMs = ExternalDownloadStore.lastSentAtMs(context, key),
        )
        if (decision == ExternalDownloadSpec.DuplicateDecision.NONE) {
            send(method)
        } else {
            pendingMethod = method
        }
    }

    // Confirmation anti-doublon : jamais un second envoi silencieux.
    pendingMethod?.let { method ->
        val key = request.dedupeKey(method)
        val sentAt = ExternalDownloadStore.lastSentAtMs(context, key)
        val decision = ExternalDownloadSpec.duplicateDecision(
            internalStatus = request.internalStatus,
            alreadySentAtMs = sentAt,
        )
        val message = when (decision) {
            ExternalDownloadSpec.DuplicateDecision.ALREADY_SENT ->
                t("Déjà envoyé hors d'EndlessSea") +
                    (sentAt?.let { " · ${formatSentDate(it)}" } ?: "") +
                    ". " + t("Envoyer à nouveau créera un second fichier.")
            ExternalDownloadSpec.DuplicateDecision.INTERNAL_ACTIVE ->
                t("Ce téléchargement est déjà en cours dans EndlessSea. " +
                    "L'envoyer aussi dehors téléchargera les mêmes données deux fois.")
            ExternalDownloadSpec.DuplicateDecision.INTERNAL_DONE ->
                t("Ce fichier est déjà téléchargé dans EndlessSea.")
            ExternalDownloadSpec.DuplicateDecision.NONE -> ""
        }
        AlertDialog(
            onDismissRequest = { pendingMethod = null },
            title = { Text(t("Doublon possible")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    if (decision ==
                        ExternalDownloadSpec.DuplicateDecision.INTERNAL_ACTIVE &&
                        request.onPauseInternal != null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { pauseInternal = !pauseInternal },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = pauseInternal,
                                onCheckedChange = { pauseInternal = it },
                            )
                            Text(
                                t("Mettre en pause le téléchargement EndlessSea " +
                                    "pour éviter le doublon"),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    EsButton(
                        label = t("Voir le téléchargement existant"),
                        onClick = {
                            pendingMethod = null
                            onDismiss()
                        },
                        role = EsButtonRole.Ghost,
                    )
                }
            },
            confirmButton = {
                EsButton(
                    label = t("Envoyer quand même"),
                    onClick = {
                        pendingMethod = null
                        if (pauseInternal &&
                            decision ==
                            ExternalDownloadSpec.DuplicateDecision.INTERNAL_ACTIVE
                        ) {
                            request.onPauseInternal?.invoke()
                        }
                        send(method)
                    },
                    role = EsButtonRole.Primary,
                    modifier = Modifier.testTag("external_duplicate_confirm"),
                )
            },
            dismissButton = {
                EsButton(
                    label = t("Annuler"),
                    onClick = { pendingMethod = null },
                    role = EsButtonRole.Ghost,
                )
            },
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("external_download_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EsSheetHeader(
                title = t("Télécharger"),
                subtitle = request.title,
                onClose = onDismiss,
            )

            errorMessage?.let { message ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("external_download_error"),
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            // 1) Dans EndlessSea (recommandé, ou déjà là depuis la carte).
            val internalEligibility =
                spec.eligibility(ExternalDownloadMethod.INTERNAL)
            val internalAlreadyThere = request.onInternal == null
            MethodRow(
                icon = Icons.Filled.Download,
                title = t("Dans EndlessSea"),
                subtitle = when {
                    request.internalUnavailableReason != null ->
                        t(request.internalUnavailableReason)
                    internalAlreadyThere ->
                        t("Déjà dans EndlessSea") +
                            (request.internalStatus?.let { " · ${internalStatusLabel(it)}" } ?: "")
                    !internalEligibility.eligible ->
                        internalEligibility.reason.orEmpty()
                    else -> request.internalDestinationLabel
                        ?: t("Reprise, sous-titres et flux segmentés gérés")
                },
                badge = when {
                    preference.methodOrNull == ExternalDownloadMethod.INTERNAL ->
                        t("Par défaut")
                    internalEligibility.eligible && !internalAlreadyThere ->
                        t("Recommandé")
                    else -> null
                },
                enabled = internalEligibility.eligible && !internalAlreadyThere &&
                    sendingMethod == null && sentMethod == null,
                sending = sendingMethod == ExternalDownloadMethod.INTERNAL,
                sent = sentMethod == ExternalDownloadMethod.INTERNAL,
                testTag = "external_method_internal",
                onClick = { choose(ExternalDownloadMethod.INTERNAL) },
            )

            // 2) Gestionnaire Android (fichiers directs seulement).
            val systemEligibility = spec.eligibility(ExternalDownloadMethod.SYSTEM)
            val systemKey = request.dedupeKey(ExternalDownloadMethod.SYSTEM)
            val systemSentAt = remember(request.url, sentMethod) {
                ExternalDownloadStore.lastSentAtMs(context, systemKey)
            }
            val systemStatusLabel = remember(request.url, sentMethod) {
                ExternalDownloadStore.systemId(context, systemKey)
                    ?.let { ExternalDownload.systemStatus(context, it)?.label }
            }
            MethodRow(
                icon = Icons.Filled.PhoneAndroid,
                title = t("Gestionnaire Android"),
                subtitle = when {
                    !systemEligibility.eligible -> systemEligibility.reason.orEmpty()
                    systemStatusLabel != null -> systemStatusLabel
                    systemSentAt != null ->
                        t("Déjà envoyé") + " · ${formatSentDate(systemSentAt)}"
                    else -> buildString {
                        append(ExternalDownloadSpec.SYSTEM_DESTINATION_LABEL)
                        append(" · ")
                        append(t("notification Android"))
                        if (request.wifiOnly) {
                            append(" · ")
                            append(t("Wi-Fi uniquement respecté"))
                        }
                        if (request.requireCharging) {
                            append(" · ")
                            append(t("en charge seulement"))
                        }
                    }
                },
                badge = if (preference.methodOrNull ==
                    ExternalDownloadMethod.SYSTEM
                ) {
                    t("Par défaut")
                } else {
                    null
                },
                enabled = systemEligibility.eligible &&
                    sendingMethod == null && sentMethod == null,
                sending = sendingMethod == ExternalDownloadMethod.SYSTEM,
                sent = sentMethod == ExternalDownloadMethod.SYSTEM,
                testTag = "external_method_system",
                onClick = { choose(ExternalDownloadMethod.SYSTEM) },
            )

            // 3) Autre application via sélecteur Android.
            val otherEligibility =
                spec.eligibility(ExternalDownloadMethod.OTHER_APP)
            val otherTitle = when (spec.kind) {
                ExternalStreamKind.EMBED ->
                    t("Ouvrir la page dans une autre application…")
                ExternalStreamKind.MAGNET, ExternalStreamKind.TORRENT_FILE,
                ExternalStreamKind.LOCAL ->
                    t("Ouvrir avec une autre application…")
                else -> t("Autre application…")
            }
            MethodRow(
                icon = Icons.Filled.OpenInNew,
                title = otherTitle,
                subtitle = when {
                    !otherEligibility.eligible -> otherEligibility.reason.orEmpty()
                    else -> otherEligibility.warning
                        ?: t("Choisir parmi vos applications de téléchargement")
                },
                badge = if (preference.methodOrNull ==
                    ExternalDownloadMethod.OTHER_APP
                ) {
                    t("Par défaut")
                } else {
                    null
                },
                enabled = otherEligibility.eligible &&
                    sendingMethod == null && sentMethod == null,
                sending = sendingMethod == ExternalDownloadMethod.OTHER_APP,
                sent = sentMethod == ExternalDownloadMethod.OTHER_APP,
                testTag = "external_method_other",
                onClick = { choose(ExternalDownloadMethod.OTHER_APP) },
            )

            if (spec.warnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                        .copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                        .testTag("external_download_warnings"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            spec.warnings.forEach { warning ->
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { rememberChoice = !rememberChoice }
                    .testTag("external_remember_choice"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = rememberChoice,
                    onCheckedChange = { rememberChoice = it },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        t("Toujours utiliser ce choix"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        t("Le bouton ⋯ rouvre ce choix à tout moment."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MethodRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String?,
    enabled: Boolean,
    sending: Boolean,
    sent: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .esFocusRing(cornerDp = 18f)
            .semantics {
                role = Role.Button
                contentDescription = title
                stateDescription = when {
                    sending -> "Envoi en cours"
                    sent -> "Envoyé"
                    !enabled -> subtitle
                    else -> ""
                }
                if (!enabled) disabled()
            }
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = shape,
        color = when {
            sent -> colors.primaryContainer.copy(alpha = 0.8f)
            enabled -> colors.surfaceContainerHigh.copy(alpha = 0.82f)
            else -> colors.surfaceContainerHigh.copy(alpha = 0.45f)
        },
        contentColor = colors.onSurface,
        border = BorderStroke(
            1.dp,
            if (enabled || sent) {
                colors.outlineVariant.copy(alpha = 0.6f)
            } else {
                colors.outlineVariant.copy(alpha = 0.3f)
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (enabled || sent) {
                        colors.primary.copy(alpha = 0.16f)
                    } else {
                        colors.surfaceVariant.copy(alpha = 0.6f)
                    },
                    contentColor = if (enabled || sent) {
                        colors.primary
                    } else {
                        colors.onSurfaceVariant
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled || sent) {
                            colors.onSurface
                        } else {
                            colors.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(
                                    horizontal = 7.dp,
                                    vertical = 2.dp,
                                ),
                            )
                        }
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when {
                sending -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
                sent -> Icon(
                    Icons.Filled.Check,
                    contentDescription = t("Envoyé"),
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
                enabled -> Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private fun internalStatusLabel(status: String): String = when (status) {
    "QUEUED" -> "en file"
    "PROBING" -> "analyse du lien"
    "DOWNLOADING" -> "en cours"
    "PAUSED" -> "en pause"
    "FAILED" -> "échec"
    "COMPLETED" -> "terminé"
    "VERIFYING" -> "vérification"
    "MERGING" -> "assemblage"
    "CANCELLED" -> "annulé"
    else -> status.lowercase(Locale.ROOT)
}

private fun formatSentDate(epochMs: Long): String =
    runCatching {
        DateFormats.format(epochMs, "d MMM, HH'h'mm", Locale.FRANCE)
    }.getOrDefault("")
