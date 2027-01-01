package dev.endlesssea.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.inedit.InterfaceDna
import dev.endlesssea.app.mediaserver.PersonalServerLogic
import dev.endlesssea.app.refplus.CodeApparence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * §chantier-L — point d'entrée unique des fonctions branchées depuis les
 * chantiers F–K. Tout est opt-in (défaut désactivé), local, sans contenu
 * par défaut ; chaque contrôle exposé ici a un consommateur réel.
 * Aperçus : boussole, bouclier anti-spoiler et code d'apparence montrent
 * leur effet avant activation.
 */

@Composable
internal fun IntegrationOptInsCard(viewModel: SettingsViewModel) {
    val compass by viewModel.compassEnabled.collectAsStateWithLifecycle()
    val memories by viewModel.memoriesEnabled.collectAsStateWithLifecycle()
    val weeklyGoal by viewModel.weeklyGoalTarget.collectAsStateWithLifecycle()
    val dynamicCats by viewModel.dynamicCategoriesEnabled.collectAsStateWithLifecycle()
    val historyInsights by viewModel.historyInsightsEnabled.collectAsStateWithLifecycle()
    val trust by viewModel.trustExplainedEnabled.collectAsStateWithLifecycle()
    val spoilerLevel by viewModel.spoilerLevel.collectAsStateWithLifecycle()
    val forYouPlace by viewModel.forYouPlace.collectAsStateWithLifecycle()

    SettingsSectionTitle("Découvertes locales (optionnel)")
    SettingsGlassCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                t("Désactivé par défaut. Tout reste sur cet appareil."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsSwitchRow(
            title = "Boussole de reprise",
            subtitle = "Sur l'accueil : par quoi reprendre, avec budget temps (20–90 min)",
            checked = compass,
            tag = "integration_compass_switch",
            onCheckedChange = viewModel::setCompassEnabled,
        )
        if (compass) {
            // Aperçu de la variante (consigne Lea : preview avant effet).
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(t("Aperçu"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("« Exemple » · " + t("Presque terminé") + " · 12 min", style = MaterialTheme.typography.bodyMedium)
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Souvenirs de visionnage",
            subtitle = "Sur l'accueil : il y a un an, anniversaires, séries oubliées",
            checked = memories,
            tag = "integration_memories_switch",
            onCheckedChange = viewModel::setMemoriesEnabled,
        )
        SettingsDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("Objectif hebdomadaire"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Titres par semaine, suivi local sur l'accueil. 0 = désactivé."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 2, 3, 5, 7, 10).forEach { target ->
                    FilterChip(
                        selected = weeklyGoal == target,
                        onClick = { viewModel.setWeeklyGoalTarget(target) },
                        label = { Text(if (target == 0) t("Désactivé") else "$target", maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("integration_weekly_goal_$target"),
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Catégories dynamiques",
            subtitle = "Puces en bibliothèque : à rattraper, téléchargés, en pause…",
            checked = dynamicCats,
            tag = "integration_dynamic_categories_switch",
            onCheckedChange = viewModel::setDynamicCategoriesEnabled,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Série de visionnage",
            subtitle = "Dans l'historique : jours consécutifs et activité des 7 derniers jours",
            checked = historyInsights,
            tag = "integration_history_insights_switch",
            onCheckedChange = viewModel::setHistoryInsightsEnabled,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Confiance expliquée des sources",
            subtitle = "Dans Extensions : raisons locales derrière la santé de chaque source",
            checked = trust,
            tag = "integration_trust_switch",
            onCheckedChange = viewModel::setTrustExplainedEnabled,
        )
        SettingsDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("Rangée « Pour vous » en bibliothèque"), style = MaterialTheme.typography.bodyLarge)
            Text(
                t("Suggestions locales expliquées, depuis vos genres regardés."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = forYouPlace == "library",
                    onClick = { viewModel.setForYouPlace("library") },
                    label = { Text(t("Bibliothèque"), maxLines = 1, softWrap = false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("integration_for_you_library"),
                )
                FilterChip(
                    selected = forYouPlace == "off",
                    onClick = { viewModel.setForYouPlace("off") },
                    label = { Text(t("Masquer"), maxLines = 1, softWrap = false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("integration_for_you_off"),
                )
            }
        }
        SettingsDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("Bouclier anti-spoiler"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "OFF" to "Désactivé",
                    "SOFT" to "Doux",
                    "STRICT" to "Strict",
                    "FORTRESS" to "Forteresse",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = spoilerLevel == id,
                        onClick = { viewModel.setSpoilerLevel(id) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("integration_spoiler_$id"),
                    )
                }
            }
            // Aperçu du niveau choisi sur une carte marquée spoiler.
            val preview = when (spoilerLevel) {
                "SOFT" -> t("Affiche visible, synopsis voilé pour les épisodes non vus.")
                "STRICT", "FORTRESS" -> t("Affiche et titre voilés sur les cartes marquées spoiler.")
                else -> t("Aucun voile supplémentaire.")
            }
            Text(t("Aperçu") + " : " + preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
/**
 * Serveur personnel : connexion réelle et lecture branchée
 * (§tranche15-E). Champs historiques `jellyfin_*` conservés ; le mot de
 * passe n'est jamais stocké, le jeton de session vit au coffre.
 */
@Composable
internal fun PersonalServerCard(
    viewModel: SettingsViewModel,
    onOpenPersonalServer: () -> Unit = {},
) {
    val context = LocalContext.current
    val url by viewModel.net.jellyfinUrl.collectAsStateWithLifecycle()
    val apiKey by viewModel.net.jellyfinApiKey.collectAsStateWithLifecycle()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var connecting by remember { mutableStateOf(false) }
    val client = remember { dev.endlesssea.app.mediaserver.PersonalServerClient(context.applicationContext) }
    var session by remember { mutableStateOf(client.session()) }
    val scope = rememberCoroutineScope()
    val normalized = remember(url) { PersonalServerLogic.normalizeServerUrl(url) }
    val warning = normalized?.let { PersonalServerLogic.serverUrlWarning(it) }

    SettingsSectionTitle("Serveur personnel (Jellyfin)")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t(
                    "Votre propre serveur, ajouté par vous. Aucun serveur par défaut ; " +
                        "rien n'est envoyé tant que vous ne touchez pas « Se connecter ». " +
                        "Une fois connecté, vos bibliothèques se lisent dans le lecteur, " +
                        "avec reprise et progression synchronisées avec ce serveur.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            session?.let { current ->
                Text(
                    t("Connecté") + " : ${current.serverName} · ${current.userName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Button(
                    onClick = onOpenPersonalServer,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("personal_server_open"),
                ) { Text(t("Ouvrir la bibliothèque du serveur")) }
                OutlinedButton(
                    onClick = {
                        client.disconnect()
                        session = null
                        result = t("Déconnecté. L'adresse et la clé restent enregistrées.")
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("personal_server_disconnect"),
                ) { Text(t("Se déconnecter")) }
            }
            OutlinedTextField(
                value = url,
                onValueChange = { viewModel.net.setJellyfinUrl(it); result = null },
                label = { Text(t("Adresse du serveur"), maxLines = 1, softWrap = false) },
                placeholder = { Text("192.168.1.10:8096") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("personal_server_url"),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it; result = null },
                label = { Text(t("Identifiant du serveur"), maxLines = 1, softWrap = false) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("personal_server_user"),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; result = null },
                label = { Text(t("Mot de passe (jamais enregistré)"), maxLines = 1, softWrap = false) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().testTag("personal_server_password"),
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { viewModel.net.setJellyfinApiKey(it); result = null },
                label = { Text(t("Clé API (alternative à l'identifiant)"), maxLines = 1, softWrap = false) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().testTag("personal_server_key"),
            )
            when (warning) {
                PersonalServerLogic.UrlWarning.HTTP_ON_PUBLIC_NETWORK -> Text(
                    t("Attention : adresse publique en HTTP clair — identifiant et clé voyageraient sans chiffrement."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                PersonalServerLogic.UrlWarning.HTTP_ON_PRIVATE_NETWORK -> Text(
                    t("HTTP sur réseau local : acceptable chez vous, pas depuis l'extérieur."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> Unit
            }
            if (url.isNotBlank() && normalized == null) {
                Text(
                    t("Adresse illisible : vérifiez l'hôte et le port."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Button(
                enabled = normalized != null && !connecting &&
                    (username.isNotBlank() || apiKey.isNotBlank()),
                onClick = {
                    connecting = true
                    result = null
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching { client.connect(username, password) }
                        }
                        connecting = false
                        password = ""
                        outcome.onSuccess { connected ->
                            session = connected
                            result = t("Connecté") +
                                " : ${connected.serverName} · ${connected.userName}"
                        }.onFailure { error ->
                            result = t("Échec") + " : " + (
                                (error as? dev.endlesssea.app.mediaserver
                                    .PersonalServerClient.ServerException)?.message
                                    ?: dev.endlesssea.core.net.OfflinePolicy
                                        .humanMessage(error)
                                )
                        }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("personal_server_connect"),
            ) {
                Text(if (connecting) t("Connexion en cours…") else t("Se connecter"))
            }
            result?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}


/** Code d'apparence transportable + ADN d'interface (aperçu barres). */
@Composable
internal fun AppearanceCodeCard(viewModel: SettingsViewModel, state: SettingsUiState) {
    val context = LocalContext.current
    val navStyle by viewModel.navBarStyle.collectAsStateWithLifecycle()
    val glass by viewModel.glassEnabled.collectAsStateWithLifecycle()
    val animations by viewModel.enableAnimation.collectAsStateWithLifecycle()
    val accents = remember { dev.endlesssea.app.di.AppPrefPalettes.ACCENTS.keys.toList() }
    val cardStyles = remember { listOf("portrait", "exotic", "minimal_exotic", "modern", "detail") }
    val navStyles = remember { listOf("reference", "dynamic", "classic") }

    val apparence = CodeApparence.Apparence(
        theme = state.themeMode.coerceIn(0, 3),
        accent = accents.indexOf(state.accent).coerceAtLeast(0),
        navigation = navStyles.indexOf(navStyle).coerceAtLeast(0),
        cartes = cardStyles.indexOf(state.cardStyle).coerceAtLeast(0),
        verre = glass,
        animations = animations,
    )
    val code = remember(apparence) { CodeApparence.encoder(apparence) }
    val dna = remember(state.themeMode, state.palette, state.accent, state.cardStyle, navStyle) {
        InterfaceDna.card(
            mapOf(
                "theme" to state.themeMode.toString(),
                "palette" to state.palette,
                "accent" to state.accent,
                "cards" to state.cardStyle,
                "navbar" to navStyle,
            ),
        )
    }
    var importText by remember { mutableStateOf("") }
    var importResult by remember { mutableStateOf<String?>(null) }

    SettingsSectionTitle("Code d'apparence")
    SettingsGlassCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t("Partagez votre style par un code court (thème, accent, navigation, cartes, verre, animations). Aucune donnée personnelle."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Aperçu ADN : barres déterministes du style courant.
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    dna.bars.forEach { h ->
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(2.dp),
                            modifier = Modifier.width(6.dp).height((10 + h * 26).dp),
                        ) { Box(Modifier.height(1.dp)) }
                    }
                }
                Column {
                    Text(code, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(dna.code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("endlesssea-apparence", code))
                        importResult = t("Code copié")
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("appearance_code_copy"),
                ) { Text(t("Copier le code")) }
            }
            OutlinedTextField(
                value = importText,
                onValueChange = { importText = it; importResult = null },
                label = { Text(t("Coller un code reçu"), maxLines = 1, softWrap = false) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("appearance_code_import"),
            )
            Button(
                enabled = importText.isNotBlank(),
                onClick = {
                    val decoded = CodeApparence.decoder(importText)
                    if (decoded == null) {
                        importResult = t("Code invalide : rien n'a été appliqué.")
                    } else {
                        viewModel.setThemeMode(decoded.theme.coerceIn(0, 3))
                        accents.getOrNull(decoded.accent)?.let { viewModel.setAccent(it) }
                        navStyles.getOrNull(decoded.navigation)?.let { viewModel.setNavBarStyle(it) }
                        cardStyles.getOrNull(decoded.cartes)?.let { viewModel.setCardStyle(it) }
                        viewModel.setGlassEnabled(decoded.verre)
                        viewModel.setEnableAnimation(decoded.animations)
                        importResult = t("Style appliqué.")
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("appearance_code_apply"),
            ) { Text(t("Appliquer ce style")) }
            importResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
