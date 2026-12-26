package dev.endlesssea.app.ui.settings

import android.content.Intent
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsScreenHeader
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13e.GuidedTasks
import dev.endlesssea.app.max13e.RecentSettings
import dev.endlesssea.app.max13e.SettingsFuzzy
import dev.endlesssea.app.navigation.LocalEsFormFactor
import dev.endlesssea.app.ui.focus.esFocusRestorer
import dev.endlesssea.app.ui.motion.motionReveal
import kotlinx.coroutines.launch

/**
 * Écran Paramètres refait (chantier I, demande de Lea : « change
 * complètement la paramètre… C'est difficile »).
 *
 * Hiérarchie, du plus simple au plus fin :
 * 1. une recherche globale toujours visible, résultats directs classés,
 *    avec le chemin « famille · catégorie » et les mentions Secret/Aperçu ;
 * 2. des raccourcis fréquents (atelier avec aperçus, extensions, sauvegarde,
 *    sous-titres) ;
 * 3. UNE seule liste de catégories groupées en familles nommées
 *    ([SettingsCatalog]) — l'ancien écran alignait deux hiérarchies
 *    concurrentes (portes « essentiel » fusionnées + portes « avancé »)
 *    dont les libellés ne correspondaient pas toujours à la destination.
 *
 * Le mode Simple/Complet (clé historique `settings_essential_mode`,
 * inchangée) filtre cette même liste ; il ne renomme ni ne fusionne rien,
 * et la recherche voit toujours toutes les catégories. Aucun réglage n'a
 * changé de catégorie ni de clé de stockage : les contenus de catégorie
 * existants sont réutilisés tels quels, seule l'entrée est refaite.
 */
@Composable
fun SettingsScreen(
    onOpenExtensions: () -> Unit = {},
    onOpenTrackers: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenPersonalServer: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val essentialMode by viewModel.settingsEssentialMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    var settingsQuery by remember { mutableStateOf("") }
    var showSettingsHelpers by remember { mutableStateOf(false) }
    var openCategoryFull by remember { mutableStateOf<String?>(null) }
    var lookPart by remember { mutableStateOf("look") }
    var playPart by remember { mutableStateOf("lecture") }

    var showNumbersDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showGenreManager by remember { mutableStateOf(false) }
    var showSkipDialog by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmCache by remember { mutableStateOf(false) }
    var confirmParts by remember { mutableStateOf(false) }
    var editLock by remember { mutableStateOf(false) }
    var lockDraft by remember { mutableStateOf("") }

    // L'image choisie est copiée en stockage interne (bornée, EXIF retiré,
    // nom stable par profil) et bg_image_uri pointe la copie. Échec de copie
    // = ancien fond conservé + message, jamais de bascule silencieuse vers
    // l'URI SAF fragile.
    val bgScope = rememberCoroutineScope()
    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { picked ->
            bgScope.launch {
                val copied = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    CustomBackgroundStore.copyFromUri(
                        context,
                        picked,
                        viewModel.activeProfileId.value,
                    )
                }
                copied.fold(
                    onSuccess = { local -> viewModel.setBgImage(local.toString()) },
                    onFailure = {
                        viewModel.toastState(
                            "Copie locale de l'image impossible : " +
                                (it.message ?: "image illisible") +
                                ". Fond inchangé.",
                        )
                    },
                )
            }
        }
    }
    val storagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.onStorageChosen(it.toString())
        } ?: viewModel.onStorageChosen(null)
    }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.clearMessage() }
    }

    val openCategory = openCategoryFull?.let { SettingsCatalog.category(it) }

    BackHandler(enabled = openCategoryFull != null) { openCategoryFull = null }

    // Tag de la ligne à faire clignoter en arrivant sur la page (recherche).
    // Éteint au bout de 3 s pour ne pas laisser le fond coloré.
    var highlightTag by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(highlightTag) {
        if (highlightTag != null) {
            kotlinx.coroutines.delay(3_000)
            highlightTag = null
        }
    }

    // §13-E : catégories récentes, locales à l'appareil (aucun envoi).
    val recentPrefs = remember(context) {
        context.getSharedPreferences("max13e_settings", android.content.Context.MODE_PRIVATE)
    }
    var recentIds by remember {
        mutableStateOf(RecentSettings.decode(recentPrefs.getString("recent_categories", null)))
    }

    fun navigateToTarget(doorId: String, subPart: String, rowTag: String? = null) {
        highlightTag = rowTag
        if (doorId != "trackers") {
            val updated = RecentSettings.push(recentPrefs.getString("recent_categories", null), doorId)
            recentPrefs.edit().putString("recent_categories", updated).apply()
            recentIds = RecentSettings.decode(updated)
        }
        when (doorId) {
            "trackers" -> onOpenTrackers()
            else -> {
                // « layout » vit derrière la porte « interface », pas « look ».
                if (doorId == "look" && subPart == "layout") {
                    openCategoryFull = "interface"
                    return
                }
                if (doorId == "look") lookPart = subPart
                if (doorId == "playback") playPart = subPart
                openCategoryFull = doorId
            }
        }
    }

    fun badgeFor(cat: SettingsCategoryMeta): String? = when (cat.id) {
        "sources" -> buildList {
            if (state.repos.isNotEmpty()) add("${state.repos.size} dépôts")
            if (state.extWithSettings.isNotEmpty()) add("${state.extWithSettings.size} actives")
        }.joinToString(" · ").ifEmpty { null }
        "library" -> "${state.genres.size} genres"
        // §chantier-C : dérivé du registre, jamais codé en dur.
        "trackers" -> "${dev.endlesssea.app.tracking.TrackerRegistry.LABELS.size} services"
        "interface" -> t("Aperçu")
        else -> null
    }

    // Deux panneaux en Expanded/TV (catégories | contenu), colonne de lecture
    // plafonnée en Medium, inchangé en Compact.
    val formFactor = LocalEsFormFactor.current
    val twoPaneSettings = formFactor.twoPane
    val normalizedSettingsQuery = settingsQuery.trim()
    val settingsSearchHits = remember(normalizedSettingsQuery) {
        SettingsSearchIndex.search(normalizedSettingsQuery)
    }
    var visibleSettingsHits by remember(normalizedSettingsQuery, settingsSearchHits.size) {
        mutableStateOf(minOf(10, settingsSearchHits.size))
    }

    fun LazyListScope.settingsHome() {
        item(key = "settings_header") {
            // §14-I : en-tête unique (seul changement de cet écran ici),
            // mode effectif via params document famille settings.
            val settingsParams = dev.endlesssea.app.ui.config.LocalUiConfig.current
                .params["settings"].orEmpty()
            EsScreenHeader(
                title = "Paramètres",
                subtitle = t("Cherchez un réglage, ou choisissez une catégorie.") +
                    " · Endless Sea v${BuildConfig.VERSION_NAME}",
                mode = EsBeautyLogic.headerMode(
                    settingsParams, EsHeaderMode.COLLAPSING,
                ),
            )
        }
        item(key = "settings_search") {
            OutlinedTextField(
                value = settingsQuery,
                onValueChange = { settingsQuery = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (settingsQuery.isNotEmpty()) {
                        IconButton(onClick = { settingsQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = t("Effacer la recherche"))
                        }
                    }
                },
                label = { Text(t("Rechercher un réglage")) },
                placeholder = { Text(t("Wi-Fi, sous-titres, thème, sauvegarde…")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("settings_search_input"),
            )
        }

        val query = normalizedSettingsQuery
        if (query.isNotEmpty()) {
            val hits = settingsSearchHits
            if (hits.isEmpty()) {
                item(key = "settings_search_empty") {
                    Column(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            t("Aucun réglage ne correspond à « $query »."),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            t("Essayez un mot plus simple (wifi, thème, pin…), ou parcourez les catégories ci-dessous."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // §13-E : suggestion orthographique plutôt qu'une impasse.
                        val suggestion = SettingsFuzzy.suggest(
                            query,
                            SettingsSearchIndex.entries.flatMap { entry ->
                                (entry.title + " " + entry.keywords).split(" ")
                            },
                        )
                        if (suggestion != null) {
                            TextButton(
                                onClick = { settingsQuery = suggestion },
                                modifier = Modifier.testTag("settings_search_suggestion"),
                            ) {
                                Text(t("Vouliez-vous dire « $suggestion » ?"))
                            }
                        }
                        TextButton(onClick = { settingsQuery = "" }) {
                            Text(t("Effacer la recherche"))
                        }
                    }
                }
            } else {
                item(key = "settings_search_results") {
                    SettingsSectionTitle(t("Réglages correspondants") + " (${hits.size})")
                    SettingsGlassCard {
                        hits.take(visibleSettingsHits).forEachIndexed { idx, hit ->
                            if (idx > 0) SettingsDivider()
                            val notes = buildList {
                                add(SettingsCatalog.breadcrumb(hit.doorId))
                                if (hit.hasPreview) add(t("avec aperçu"))
                                if (hit.sensitive) add(t("secret — ne pas partager"))
                            }.joinToString(" · ")
                            SettingsActionRow(
                                title = hit.title,
                                subtitle = notes,
                                tag = "settings_search_hit_${hit.id}",
                                onClick = { navigateToTarget(hit.doorId, hit.subPart, hit.rowTag) },
                            )
                        }
                        if (visibleSettingsHits < hits.size) {
                            SettingsDivider()
                            SettingsActionRow(
                                title = t("Afficher la suite") +
                                    " (${hits.size - visibleSettingsHits})",
                                subtitle = t("Charger les réglages correspondants suivants"),
                                tag = "settings_search_show_more",
                                onClick = {
                                    visibleSettingsHits =
                                        (visibleSettingsHits + 10).coerceAtMost(hits.size)
                                },
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "settings_helpers_toggle") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = { showSettingsHelpers = !showSettingsHelpers },
                        modifier = Modifier.testTag("settings_helpers_toggle"),
                    ) {
                        Text(
                            t(
                                if (showSettingsHelpers) {
                                    "Masquer les raccourcis"
                                } else {
                                    "Raccourcis et préréglages"
                                },
                            ),
                        )
                    }
                }
            }
            if (showSettingsHelpers) {
            item(key = "settings_shortcuts") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsSectionTitle(t("Fréquent"))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip(
                            onClick = { navigateToTarget("interface", "layout", "workshop_card") },
                            leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                            label = { Text(t("Atelier & aperçus")) },
                            modifier = Modifier.testTag("settings_shortcut_workshop"),
                        )
                        AssistChip(
                            onClick = onOpenExtensions,
                            leadingIcon = { Icon(Icons.Filled.Extension, contentDescription = null) },
                            label = { Text(t("Extensions")) },
                            modifier = Modifier.testTag("settings_shortcut_extensions"),
                        )
                        AssistChip(
                            onClick = { navigateToTarget("playback", "langues") },
                            leadingIcon = { Icon(Icons.Filled.PlayCircle, contentDescription = null) },
                            label = { Text(t("Audio & sous-titres")) },
                            modifier = Modifier.testTag("settings_shortcut_subtitles"),
                        )
                        AssistChip(
                            onClick = { navigateToTarget("data", "data", "settings_export_backup_row") },
                            leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                            label = { Text(t("Sauvegarde")) },
                            modifier = Modifier.testTag("settings_shortcut_backup"),
                        )
                    }
                }
            }
            // §13-E : buts en mots simples + reprise où l'on était.
            item(key = "settings_guided") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsSectionTitle(t("Je veux…"))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GuidedTasks.all.forEach { task ->
                            AssistChip(
                                onClick = { navigateToTarget(task.doorId, task.subPart, task.rowTag) },
                                label = { Text(t(task.label), maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("settings_guided_" + task.id),
                            )
                        }
                    }
                    val recentCats = recentIds.mapNotNull { SettingsCatalog.category(it) }
                    if (recentCats.isNotEmpty()) {
                        SettingsSectionTitle(t("Récemment ouvert"))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            recentCats.forEach { cat ->
                                AssistChip(
                                    onClick = { navigateToTarget(cat.id, cat.defaultSubPart) },
                                    label = { Text(t(cat.title), maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("settings_recent_" + cat.id),
                                )
                            }
                        }
                    }
                }
            }
            }
            item(key = "settings_mode") {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth().testTag("settings_mode_toggle"),
                    ) {
                        SegmentedButton(
                            selected = essentialMode,
                            onClick = { viewModel.setSettingsEssentialMode(true) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("settings_mode_essential"),
                        ) { Text(t("Simple"), maxLines = 1) }
                        SegmentedButton(
                            selected = !essentialMode,
                            onClick = { viewModel.setSettingsEssentialMode(false) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("settings_mode_advanced"),
                        ) { Text(t("Complet"), maxLines = 1) }
                    }
                    Text(
                        if (essentialMode) {
                            t("Simple : seulement les catégories du quotidien. La recherche trouve quand même tout.")
                        } else {
                            t("Complet : toutes les catégories, y compris les réglages avancés du lecteur.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!essentialMode && showSettingsHelpers) {
                item(key = "settings_quick_presets") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SettingsSectionTitle(t("Préréglages rapides du lecteur"))
                        Text(
                            t("Modifie plusieurs réglages du lecteur d'un coup. Réversible en changeant chaque réglage ensuite."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = { viewModel.applyQuickPreset("balanced") },
                                label = { Text(t("Équilibré")) },
                            )
                            AssistChip(
                                onClick = { viewModel.applyQuickPreset("eco") },
                                label = { Text(t("Économie")) },
                            )
                            AssistChip(
                                onClick = { viewModel.applyQuickPreset("cinema") },
                                label = { Text(t("Qualité max")) },
                            )
                        }
                    }
                }
            }
        }

        // Catégories : toujours la même liste (SettingsCatalog). En recherche,
        // seules les catégories correspondantes restent, sous les résultats.
        val groups = SettingsCatalog.groupedVisible(
            essentialOnly = essentialMode,
            query = query,
        )
        if (query.isEmpty()) {
            item(key = "settings_classified_entries") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        t("Entrées classées"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        t("Choisissez une entrée ; chaque écran garde ensuite ses propres sous-sections."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        groups.forEach { (group, cats) ->
            item(key = "settings_group_$group") {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrefGroupHeader(t(group))
                    cats.forEach { cat ->
                        SettingsCategoryDoor(
                            tag = cat.id,
                            icon = cat.icon,
                            title = t(cat.title),
                            subtitle = t(cat.description),
                            badge = badgeFor(cat),
                            selected = twoPaneSettings && openCategoryFull == cat.id,
                        ) {
                            navigateToTarget(cat.id, cat.defaultSubPart)
                        }
                    }
                }
            }
        }
        if (query.isEmpty() && essentialMode) {
            val hidden = SettingsCatalog.categories.count { !it.essential }
            item(key = "settings_show_all") {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        t("$hidden catégories sont masquées en mode Simple (bibliothèque, interface, comptes, à propos)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { viewModel.setSettingsEssentialMode(false) },
                        modifier = Modifier.testTag("settings_show_all_categories"),
                    ) { Text(t("Tout afficher")) }
                }
            }
        }
        if (query.isEmpty()) {
            item(key = "settings_secrets_note") {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        t("Clés API, code de verrouillage et mots de passe restent sur cet appareil : ne les partagez jamais, même en capture d'écran."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    fun LazyListScope.settingsCategoryContent(showBack: Boolean) {
        val cat = openCategory ?: return
        item(key = "settings_category_header") {
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (showBack) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("settings_back_button")
                            .semantics {
                                role = Role.Button
                                contentDescription = t("Retour aux catégories")
                            }
                            .clickable { openCategoryFull = null }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            t("Toutes les catégories"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    t(cat.group),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    t(cat.title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    t(cat.description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        when (cat.id) {
            "look" -> item(key = "settings_cat_look") {
                AppearanceSettingsContent(viewModel, state, lookPart, { lookPart = it }, {
                    bgImagePicker.launch("image/*")
                })
            }
            "interface" -> item(key = "settings_cat_interface") {
                AppearanceSettingsContent(
                    viewModel,
                    state,
                    lookPart = "layout",
                    onSelectPart = {},
                    onPickBgImage = { bgImagePicker.launch("image/*") },
                    showTabs = false,
                )
            }
            "playback" -> item(key = "settings_cat_playback") {
                PlayerSettingsContent(
                    viewModel, state, playPart, { playPart = it },
                    { showSpeedDialog = true }, { showSkipDialog = true },
                )
            }
            "downloads" -> item(key = "settings_cat_downloads") {
                DownloadsSettingsContent(
                    viewModel, state,
                    { storagePicker.launch(null) }, { showNumbersDialog = true },
                    onOpenPersonalServer,
                )
            }
            "library" -> item(key = "settings_cat_library") {
                LibrarySettingsContent(viewModel, state, onOpenHistory, onOpenStatistics) {
                    showGenreManager = true
                }
            }
            "sources" -> item(key = "settings_cat_sources") {
                RepositoriesSettingsContent(viewModel, state, onOpenExtensions, onOpenTrackers)
            }
            "data" -> item(key = "settings_cat_data") {
                DataAndSecuritySettingsContent(
                    viewModel,
                    { lockDraft = ""; editLock = true },
                    { confirmReset = true },
                    { confirmCache = true },
                    { confirmParts = true },
                )
            }
            "about" -> item(key = "settings_cat_about") {
                AboutSettingsContent(viewModel, state, onOpenDiagnostics)
            }
        }
    }

    CompositionLocalProvider(LocalSettingsHighlight provides highlightTag) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            if (twoPaneSettings) {
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.weight(0.38f).fillMaxHeight().esFocusRestorer(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { settingsHome() }
                    LazyColumn(
                        modifier = Modifier.weight(0.62f).fillMaxHeight()
                            .motionReveal(openCategoryFull).esFocusRestorer(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (openCategoryFull == null) {
                            item(key = "settings_two_pane_hint") {
                                Text(
                                    t("Choisissez une catégorie à gauche, ou cherchez un réglage."),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                                )
                            }
                        } else {
                            settingsCategoryContent(showBack = false)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxHeight()
                        .then(
                            formFactor.readingColumnMaxDp?.let { Modifier.widthIn(max = it.dp) }
                                ?: Modifier,
                        )
                        .fillMaxWidth().motionReveal(openCategoryFull).esFocusRestorer(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (openCategoryFull == null) {
                        settingsHome()
                    } else {
                        settingsCategoryContent(showBack = true)
                    }
                }
            }
            SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    SettingsDialogsOverlay(
        viewModel = viewModel,
        state = state,
        showNumbersDialog = showNumbersDialog,
        onDismissNumbers = { showNumbersDialog = false },
        showSpeedDialog = showSpeedDialog,
        onDismissSpeed = { showSpeedDialog = false },
        showGenreManager = showGenreManager,
        onDismissGenres = { showGenreManager = false },
        showSkipDialog = showSkipDialog,
        onDismissSkip = { showSkipDialog = false },
        confirmReset = confirmReset,
        onDismissReset = { confirmReset = false },
        confirmCache = confirmCache,
        onDismissCache = { confirmCache = false },
        confirmParts = confirmParts,
        onDismissParts = { confirmParts = false },
        editLock = editLock,
        lockDraft = lockDraft,
        onLockDraftChange = { lockDraft = it },
        onDismissLock = { editLock = false },
    )
}
