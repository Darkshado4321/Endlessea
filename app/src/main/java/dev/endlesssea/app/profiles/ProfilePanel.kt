package dev.endlesssea.app.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13g.ChildLimits
import dev.endlesssea.app.max13g.ChildPolicy
import dev.endlesssea.app.max13g.PinGuard
import dev.endlesssea.app.max13g.PrivacyPanel
import dev.endlesssea.app.max13g.ProfilePrivacyStore
import dev.endlesssea.app.max13g.WeakPin
import dev.endlesssea.data.db.ProfileEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * §p6-profils (ES-140/141) — panneau des profils, atteignable depuis la
 * bibliothèque (aucun écran de réglages touché) : bascule avec PIN,
 * création (plafond affiché), enfant restreint, accent consommé par la
 * bibliothèque, NSFW, visibilité des téléchargements partagés, suppression
 * en cascade avec aperçu des données qui partiront.
 */
@HiltViewModel
class ProfilePanelViewModel @Inject constructor(
    val repository: ProfileRepository,
) : ViewModel() {
    val profiles = repository.observeProfiles()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )
    val activeProfile = repository.observeActiveProfile()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            null,
        )
}

private val ACCENT_CHOICES = listOf(
    null to "Thème",
    0xFF4FC3F7L to "Bleu",
    0xFF81C784L to "Vert",
    0xFFFFB74DL to "Orange",
    0xFFF06292L to "Rose",
    0xFFBA68C8L to "Violet",
    0xFFFFD54FL to "Jaune",
)

@Composable
fun ProfilePanel(
    viewModel: ProfilePanelViewModel =
        androidx.hilt.navigation.compose.hiltViewModel(),
    scrollable: Boolean = true,
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val active by viewModel.activeProfile.collectAsStateWithLifecycle()
    val repository = viewModel.repository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var newChild by remember { mutableStateOf(false) }
    var pinFor by remember { mutableStateOf<ProfileEntity?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var deleteFor by remember { mutableStateOf<ProfileEntity?>(null) }
    var deletePreview by remember { mutableStateOf<ProfileDeletionReport?>(null) }
    var editFor by remember { mutableStateOf<ProfileEntity?>(null) }
    var managementOpen by remember { mutableStateOf(false) }
    var privacyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        scope.launch { repository.ensureSeeded() }
    }

    fun switchTo(profile: ProfileEntity) {
        // §max13g : quitter un profil enfant vers un profil sans code est
        // refusé si l'adulte a activé la sortie protégée (défaut) — sinon
        // toutes les limites enfant se contournent en un toucher.
        val activeProfile = active
        if (activeProfile != null && profile.id != activeProfile.id &&
            repository.extras(activeProfile.id).child &&
            !repository.extras(profile.id).child
        ) {
            val limits = ProfilePrivacyStore(context).privacy(activeProfile.id)
                .childLimits ?: ChildLimits()
            val allowed = ChildPolicy.exitDecision(
                limits,
                targetHasPin = profile.pinHash?.isNotEmpty() == true,
                adultCodeVerified = false,
            )
            if (!allowed) {
                message = t(
                    "Sortie du profil enfant protégée : le profil de " +
                        "destination doit avoir un code PIN.",
                )
                return
            }
        }
        if (profile.pinHash?.isNotEmpty() == true && profile.id != active?.id) {
            pinFor = profile
            pinInput = ""
        } else {
            repository.setActive(profile.id)
            if (profile.pinHash?.isNotEmpty() == true ||
                repository.extras(profile.id).child
            ) {
                dev.endlesssea.app.appwidget.WidgetSnapshot.publishProtected(
                    context, profile.id, profile.name,
                )
            }
            message = "Profil actif : ${profile.name}"
        }
    }

    val panelModifier = if (scrollable) {
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
    } else {
        Modifier.fillMaxWidth()
    }
    Column(
        panelModifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(t("Profils"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            t(
                "Chaque profil a son interface, sa bibliothèque, sa progression, " +
                    "son historique et ses tris. Les téléchargements et les comptes " +
                    "de suivi sont partagés entre profils (signalés comme tels).",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        profiles.forEach { profile ->
            val extras = repository.extras(profile.id)
            val isActive = profile.id == active?.id
            Row(
                Modifier.fillMaxWidth().clickable { switchTo(profile) }
                    .padding(vertical = 6.dp)
                    .testTag("profile_row_${profile.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(
                        profile.accentColor?.let { Color(it) }
                            ?: MaterialTheme.colorScheme.primary,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        profile.name.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        profile.name + if (isActive) " · actif" else "",
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        buildList {
                            if (extras.child) add("Enfant")
                            if (profile.pinHash?.isNotEmpty() == true) add("Code PIN")
                            add("Téléchargements : " + DownloadsVisibility.label(extras.downloadsVisibility))
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (managementOpen) {
                    TextButton(onClick = { editFor = profile }) { Text(t("Modifier")) }
                    if (profile.id != ProfileEntity.DEFAULT_ID) {
                        TextButton(
                            onClick = {
                                deleteFor = profile
                                scope.launch {
                                    deletePreview = repository.deletionPreview(profile.id)
                                }
                            },
                        ) {
                            Text(t("Supprimer"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Le choix de profil reste immédiat. Les réglages de confidentialité,
        // la création et les actions destructives sont progressifs : ils ne
        // composent plus plusieurs panneaux lourds dès l'ouverture.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { privacyOpen = !privacyOpen },
                modifier = Modifier.weight(1f).testTag("profile_privacy_toggle"),
            ) {
                Text(t(if (privacyOpen) "Masquer la confidentialité" else "Confidentialité du profil"))
            }
            OutlinedButton(
                onClick = { managementOpen = !managementOpen },
                modifier = Modifier.weight(1f).testTag("profile_management_toggle"),
            ) {
                Text(t(if (managementOpen) "Terminer" else "Gérer"))
            }
        }

        if (privacyOpen) {
            active?.let { activeProfile ->
                PrivacyPanel(
                    profileId = activeProfile.id,
                    isChildProfile = repository.extras(activeProfile.id).child,
                )
            }
        }

        if (managementOpen) {
            Spacer(Modifier.height(4.dp))
            Text(
                t("Nouveau profil") + " (${profiles.size}/${ProfilePolicy.MAX_PROFILES})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (profiles.size >= ProfilePolicy.MAX_PROFILES) {
                Text(
                    t("Plafond de profils atteint : supprimez un profil pour en créer un autre."),
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(t("Nom du profil")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_new_name"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Profil enfant"))
                        Text(
                            t("Sans contenu adulte, téléchargements masqués."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = newChild, onCheckedChange = { newChild = it })
                }
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val created = repository.createOrNull(
                                newName.trim(),
                                child = newChild,
                            )
                            message = if (created == null) {
                                "Plafond de ${ProfilePolicy.MAX_PROFILES} profils atteint"
                            } else {
                                newName = ""
                                newChild = false
                                "Profil « ${created.name} » créé"
                            }
                        }
                    },
                    modifier = Modifier.testTag("profile_create"),
                ) { Text(t("Créer")) }
            }
        }
    }

    pinFor?.let { profile ->
        AlertDialog(
            onDismissRequest = { pinFor = null },
            title = { Text(t("Code du profil") + " « ${profile.name} »") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text(t("Code PIN")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.testTag("profile_pin_input"),
                    )
                    Text(
                        t("Le code protège l'entrée dans le profil, il ne chiffre pas les données."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            // §max13g : délai exponentiel persisté après échecs.
                            val store = ProfilePrivacyStore(context)
                            val scopeKey = "profile:" + profile.id
                            val guard = store.pinGuard(scopeKey)
                            val waitMs = PinGuard.remainingLockMs(
                                guard, System.currentTimeMillis(),
                            )
                            if (waitMs > 0) {
                                message = "Trop d'essais : réessayez dans " +
                                    ((waitMs / 1000).toInt() + 1) + " s"
                                return@launch
                            }
                            if (repository.checkPin(profile.id, pinInput)) {
                                store.setPinGuard(scopeKey, PinGuard.onSuccess())
                                repository.setActive(profile.id)
                                message = "Profil actif : ${profile.name}"
                                pinFor = null
                            } else {
                                store.setPinGuard(
                                    scopeKey,
                                    PinGuard.onFailure(
                                        guard, System.currentTimeMillis(),
                                    ),
                                )
                                message = "Code incorrect"
                            }
                            pinInput = ""
                        }
                    },
                ) { Text(t("Entrer")) }
            },
            dismissButton = {
                TextButton(onClick = { pinFor = null }) { Text(t("Annuler")) }
            },
        )
    }

    deleteFor?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteFor = null; deletePreview = null },
            title = { Text(t("Supprimer le profil") + " « ${profile.name} » ?") },
            text = {
                val preview = deletePreview
                Text(
                    if (preview == null) {
                        t("Calcul des données du profil…")
                    } else {
                        "Seront supprimés : ${preview.libraryCount} titre(s) de " +
                            "bibliothèque, ${preview.historyCount} progression(s), " +
                            "${preview.searchCount} recherche(s), " +
                            "${preview.skipButtonCount} bouton(s) de saut, ainsi que " +
                            "ses tris et réglages d'espace. Les fichiers téléchargés " +
                            "(partagés) ne sont pas touchés."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = deletePreview != null,
                    onClick = {
                        scope.launch {
                            val report = repository.delete(profile.id)
                            message = if (report == null) {
                                "Suppression impossible"
                            } else {
                                "Profil supprimé (${report.total} donnée(s) cloisonnée(s))"
                            }
                            deleteFor = null
                            deletePreview = null
                        }
                    },
                ) { Text(t("Supprimer"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteFor = null; deletePreview = null }) {
                    Text(t("Annuler"))
                }
            },
        )
    }

    editFor?.let { profile ->
        ProfileEditDialog(
            profile = profile,
            repository = repository,
            onDismiss = { editFor = null },
            onMessage = { message = it },
        )
    }
}

@Composable
private fun ProfileEditDialog(
    profile: ProfileEntity,
    repository: ProfileRepository,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var extras by remember(profile.id) { mutableStateOf(repository.extras(profile.id)) }
    var nsfw by remember(profile.id) { mutableStateOf(profile.nsfwAllowed) }
    var accent by remember(profile.id) { mutableStateOf(profile.accentColor) }
    var pinDraft by remember(profile.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Modifier le profil")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(t("Nom")) },
                    singleLine = true,
                )
                Text(t("Accent du profil"), fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ACCENT_CHOICES.forEach { (color, label) ->
                        FilterChip(
                            selected = accent == color,
                            onClick = { accent = color },
                            label = { Text(t(label)) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Profil enfant"), Modifier.weight(1f))
                    Switch(
                        checked = extras.child,
                        onCheckedChange = { child ->
                            extras = ProfilePolicy.sanitizeForChild(
                                extras.copy(child = child),
                            )
                            if (child) nsfw = false
                        },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Contenu adulte autorisé"))
                        if (extras.child) {
                            Text(
                                t("Verrouillé pour un profil enfant."),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Switch(
                        checked = nsfw && !extras.child,
                        enabled = !extras.child,
                        onCheckedChange = { nsfw = it },
                    )
                }
                Text(t("Téléchargements (partagés entre profils)"), fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        DownloadsVisibility.SHARED,
                        DownloadsVisibility.SIGNALED,
                        DownloadsVisibility.HIDDEN,
                    ).forEach { visibility ->
                        FilterChip(
                            selected = extras.downloadsVisibility == visibility,
                            enabled = !extras.child ||
                                visibility == DownloadsVisibility.HIDDEN,
                            onClick = {
                                extras = extras.copy(downloadsVisibility = visibility)
                            },
                            label = { Text(t(DownloadsVisibility.label(visibility))) },
                        )
                    }
                }
                Text(t("Onglet d'ouverture de la bibliothèque"), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to "Tout", "FAV" to "Favoris", "LOCAL" to "Hors ligne")
                        .forEach { (id, label) ->
                            FilterChip(
                                selected = extras.startTab == id,
                                onClick = { extras = extras.copy(startTab = id) },
                                label = { Text(t(label)) },
                            )
                        }
                }
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { pinDraft = it.filter { c -> c.isDigit() }.take(12) },
                    label = {
                        Text(
                            t(
                                if (profile.pinHash?.isNotEmpty() == true) {
                                    "Nouveau code PIN (vide = inchangé)"
                                } else {
                                    "Code PIN (4 chiffres minimum, optionnel)"
                                },
                            ),
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val copy = repository.duplicate(profile.id)
                            onMessage(
                                if (copy != null) {
                                    "Profil « ${copy.name} » créé (sans code PIN ni historique)"
                                } else {
                                    "Plafond de profils atteint : duplication impossible"
                                },
                            )
                            onDismiss()
                        }
                    },
                ) { Text(t("Dupliquer ce profil")) }
                if (profile.pinHash?.isNotEmpty() == true) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                repository.clearPin(profile.id)
                                onMessage("Code PIN retiré")
                                onDismiss()
                            }
                        },
                    ) { Text(t("Retirer le code PIN")) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        repository.rename(profile.id, name)
                        repository.setAccentColor(profile.id, accent)
                        repository.setExtras(profile.id, extras)
                        repository.setNsfwAllowed(profile.id, nsfw && !extras.child)
                        if (pinDraft.isNotEmpty()) {
                            if (!repository.setPin(profile.id, pinDraft)) {
                                onMessage(
                                    "Code PIN refusé : " +
                                        (WeakPin.rejectionReasonFr(pinDraft)
                                            ?: "code invalide"),
                                )
                                return@launch
                            }
                        }
                        onMessage("Profil « ${name.trim()} » enregistré")
                        onDismiss()
                    }
                },
            ) { Text(t("Enregistrer")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("Annuler")) }
        },
    )
}
