package dev.endlesssea.app.ui.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.motion.motionReveal

private data class SettingsDoorMeta(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

@Composable
fun SettingsScreen(
    onOpenExtensions: () -> Unit = {},
    onOpenTrackers: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val essentialMode by viewModel.settingsEssentialMode.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    var settingsQuery by remember { mutableStateOf("") }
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

    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.setBgImage(it.toString())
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

    val doorTitle = when (openCategoryFull) {
        "look" -> "Thème & couleurs"
        "interface" -> "Interface & disposition"
        "playback" -> "Lecteur, HDR & Image"
        "downloads" -> "Téléchargements & Réseau"
        "library" -> "Bibliothèque & Historique"
        "sources" -> "Extensions & Dépôts"
        "data" -> "Confidentialité & Maintenance"
        "about" -> "À propos & Diagnostic"
        else -> "Paramètres"
    }

    BackHandler(enabled = openCategoryFull != null) { openCategoryFull = null }

    // §surlignage-recherche : tag de la ligne a faire clignoter en arrivant
    // sur la page. On l'eteint au bout de 3 s pour que le fond ne reste pas
    // colore si l'utilisateur reste sur la page.
    var highlightTag by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(highlightTag) {
        if (highlightTag != null) {
            kotlinx.coroutines.delay(3_000)
            highlightTag = null
        }
    }

    fun navigateToTarget(doorId: String, subPart: String, rowTag: String? = null) {
        highlightTag = rowTag
        when (doorId) {
            "trackers" -> onOpenTrackers()
            else -> {
                // Un resultat de recherche vise une partie precise. « layout »
                // vit desormais derriere la porte « interface », pas « look ».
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

    androidx.compose.runtime.CompositionLocalProvider(LocalSettingsHighlight provides highlightTag) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().motionReveal(openCategoryFull),
            contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (openCategoryFull != null) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("settings_back_button")
                            .clickable { openCategoryFull = null }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(t(doorTitle), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .glass(cornerRadius = 20.dp),
                        color = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Endless Sea v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                t("Centre de configuration : apparence liquide, HDR/Vulkan/Anime4K, audio EQ, réseau SMB/Proxy et suivi."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = settingsQuery,
                        onValueChange = { settingsQuery = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (settingsQuery.isNotEmpty()) {
                                IconButton(onClick = { settingsQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = t("Effacer"))
                                }
                            }
                        },
                        placeholder = { Text(t("Rechercher un réglage (Vulkan, Anime4K, SMB, Wi-Fi…)")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .testTag("settings_search_input"),
                    )
                }
                item {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .testTag("settings_mode_toggle"),
                    ) {
                        SegmentedButton(
                            selected = essentialMode,
                            onClick = { viewModel.setSettingsEssentialMode(true) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("settings_mode_essential"),
                        ) {
                            Text(t("Essentiel"), maxLines = 1)
                        }
                        SegmentedButton(
                            selected = !essentialMode,
                            onClick = { viewModel.setSettingsEssentialMode(false) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("settings_mode_advanced"),
                        ) {
                            Text(t("Avancé"), maxLines = 1)
                        }
                    }
                }
                if (settingsQuery.isBlank() && !essentialMode) {
                    item {
                        SettingsSectionTitle(t("Préréglages rapides"))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            androidx.compose.material3.AssistChip(
                                onClick = { viewModel.applyQuickPreset("balanced") },
                                label = { Text(t("Équilibré")) },
                            )
                            androidx.compose.material3.AssistChip(
                                onClick = { viewModel.applyQuickPreset("eco") },
                                label = { Text(t("Économie")) },
                            )
                            androidx.compose.material3.AssistChip(
                                onClick = { viewModel.applyQuickPreset("cinema") },
                                label = { Text(t("Qualité max")) },
                            )
                        }
                    }
                }
                val directHits = SettingsSearchIndex.search(settingsQuery)
                if (settingsQuery.isNotBlank() && directHits.isNotEmpty()) {
                    item {
                        SettingsSectionTitle("Réglages correspondants (${directHits.size})")
                        SettingsGlassCard {
                            directHits.forEachIndexed { idx, hit ->
                                if (idx > 0) SettingsDivider()
                                SettingsActionRow(
                                    title = hit.title,
                                    // §recherche-reglages : on dit d'ou vient
                                    // le reglage, pas seulement son nom.
                                    subtitle = SettingsCatalog.breadcrumb(hit.doorId),
                                    tag = "settings_search_hit_${hit.id}",
                                    onClick = { navigateToTarget(hit.doorId, hit.subPart, hit.rowTag) },
                                )
                            }
                        }
                    }
                }
                item {
                    val advancedDoors = listOf(
                        SettingsDoorMeta(
                            "playback", "Lecteur & Image",
                            "Qualité, sous-titres, audio, saut d'intro, gestes et options HDR/upscaling",
                            "hdr fps hz upscale cas megaskip aniskip vulkan astra anime4k playerflow ambient eq autoeq hud danmaku ass",
                            Icons.Filled.PlayCircle,
                        ),
                        SettingsDoorMeta(
                            "downloads", "Téléchargements & Réseau",
                            "Dossier de stockage, Wi-Fi uniquement, vitesse, batterie et réseau (Proxy/DNS)",
                            "dossier stockage wifi donnees batterie segments debit dns doh proxy smb webdav jellyfin torrserver",
                            Icons.Filled.Download,
                        ),
                        SettingsDoorMeta(
                            "look", "Apparence & Thème",
                            "Palettes de couleurs, mode AMOLED, style des cartes, onglets et langue",
                            "theme palette accent couleur oled amoled verre liquide police logo langue barre",
                            Icons.Filled.Dashboard,
                        ),
                        SettingsDoorMeta(
                            "library", "Bibliothèque & Historique",
                            "Fusion locale/en ligne, genres, historique, statistiques et TMDB",
                            "fusion local bibliotheque historique statistiques genres tmdb notifications fichiers caches",
                            Icons.AutoMirrored.Filled.Label,
                        ),
                        SettingsDoorMeta(
                            "sources", "Extensions & Sources",
                            "Catalogue d'extensions, dépôts, mises à jour auto et réglages par source",
                            "extensions depots sources mise a jour scraper catalogue",
                            Icons.Filled.Extension,
                        ),
                        SettingsDoorMeta(
                            "trackers", "Comptes & suivi",
                            "LocalList, AniList, MAL, Kitsu, Shikimori, Simkl, Trakt, Bangumi, MangaUpdates, TMDB",
                            "locallist anilist mal kitsu shikimori simkl trakt bangumi mangaupdates mangabaka tmdb tracker",
                            Icons.Filled.Person,
                        ),
                        SettingsDoorMeta(
                            "data", "Confidentialité & Maintenance",
                            "Code PIN, captures d'écran, 18+, caches et réinitialisation",
                            "pin verrouillage capture ecran nsfw 18+ cache reset maintenance",
                            Icons.Filled.Save,
                        ),
                        SettingsDoorMeta(
                            "about", "À propos & Diagnostic",
                            "Mises à jour GitHub, journal d'erreurs et informations v${BuildConfig.VERSION_NAME}",
                            "version mise a jour github journal log erreur licence",
                            Icons.Filled.Info,
                        ),
                    )
                    val essentialDoors = listOf(
                        SettingsDoorMeta(
                            "playback", "Lecture & Sous-titres",
                            "Qualité, sous-titres, audio, gestes et saut d'intro",
                            "lecture sous-titres audio qualite",
                            Icons.Filled.PlayCircle,
                        ),
                        SettingsDoorMeta(
                            "downloads", "Téléchargements",
                            "Dossier de stockage, Wi-Fi uniquement, planification et batterie",
                            "telechargements wifi stockage dossier batterie",
                            Icons.Filled.Download,
                        ),
                        SettingsDoorMeta(
                            "look", "Apparence",
                            "Thème clair/sombre/AMOLED, couleur d'accent, carte et langue",
                            "apparence theme couleur langue barre",
                            Icons.Filled.Dashboard,
                        ),
                        SettingsDoorMeta(
                            "sources", "Extensions & Suivi",
                            "Catalogue d'extensions, dépôts et comptes AniList / MAL / Trakt",
                            "extensions sources depots trackers suivi",
                            Icons.Filled.Extension,
                        ),
                        SettingsDoorMeta(
                            "data", "Données & À propos",
                            "Sauvegardes chiffrées, PIN, nettoyage, diagnostic et mises à jour",
                            "donnees sauvegarde pin cache diagnostic a propos",
                            Icons.Filled.Save,
                        ),
                    )
                    val baseDoors = if (essentialMode && settingsQuery.isBlank()) essentialDoors else advancedDoors
                    val shown = baseDoors.filter { matchesSettingsQuery(settingsQuery, it.title, it.subtitle, it.keywords) }
                    // §reglages-groupes : en mode complet, les categories sont
                    // presentees par familles nommees plutot qu'en une seule
                    // colonne de huit portes indifferenciees.
                    if (!essentialMode) {
                        val groups = SettingsCatalog.groupedMatching { cat ->
                            matchesSettingsQuery(settingsQuery, cat.title, cat.description, cat.keywords)
                        }
                        Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (groups.isEmpty() && directHits.isEmpty()) {
                                Text(t("Aucun réglage"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            groups.forEach { (group, cats) ->
                                PrefGroupHeader(t(group))
                                cats.forEach { cat ->
                                    val badge = when (cat.id) {
                                        "sources" -> buildList {
                                            if (state.repos.isNotEmpty()) add("${state.repos.size} dépôts")
                                            if (state.extWithSettings.isNotEmpty()) add("${state.extWithSettings.size} actives")
                                        }.joinToString(" · ").ifEmpty { null }
                                        "library" -> "${state.genres.size} genres"
                                        else -> null
                                    }
                                    SettingsCategoryDoor(
                                        tag = cat.id,
                                        icon = cat.icon,
                                        title = t(cat.title),
                                        subtitle = t(cat.description),
                                        badge = badge,
                                    ) {
                                        // « interface » a maintenant son propre
                                        // ecran : plus de redirection vers « look ».
                                        navigateToTarget(
                                            cat.id,
                                            if (cat.id == "look") "look" else "lecture",
                                        )
                                    }
                                }
                            }
                        }
                        return@item
                    }
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (shown.isEmpty() && directHits.isEmpty()) {
                            Text(t("Aucun réglage"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        shown.forEach { door ->
                            val badge = when (door.id) {
                                "sources" -> buildList {
                                    if (state.repos.isNotEmpty()) add("${state.repos.size} dépôts")
                                    if (state.extWithSettings.isNotEmpty()) add("${state.extWithSettings.size} actives")
                                }.joinToString(" · ").ifEmpty { null }
                                "library" -> "${state.genres.size} genres"
                                "trackers" -> "11 services"
                                else -> null
                            }
                            SettingsCategoryDoor(
                                tag = door.id,
                                icon = door.icon,
                                title = door.title,
                                subtitle = door.subtitle,
                                badge = badge,
                            ) {
                                navigateToTarget(
                                    door.id,
                                    if (door.id == "look") "look" else "lecture",
                                )
                            }
                        }
                    }
                }
            }

            when (openCategoryFull) {
                "look" -> item {
                    AppearanceSettingsContent(viewModel, state, lookPart, { lookPart = it }, {
                        bgImagePicker.launch("image/*")
                    })
                }
                "interface" -> item {
                    AppearanceSettingsContent(
                        viewModel,
                        state,
                        lookPart = "layout",
                        onSelectPart = {},
                        onPickBgImage = { bgImagePicker.launch("image/*") },
                        showTabs = false,
                    )
                }
                "playback" -> item {
                    PlayerSettingsContent(viewModel, state, playPart, { playPart = it }, { showSpeedDialog = true }, { showSkipDialog = true })
                }
                "downloads" -> item {
                    DownloadsSettingsContent(viewModel, state, { storagePicker.launch(null) }, { showNumbersDialog = true })
                }
                "library" -> item {
                    LibrarySettingsContent(viewModel, state, onOpenHistory, onOpenStatistics) { showGenreManager = true }
                }
                "sources" -> item {
                    RepositoriesSettingsContent(viewModel, state, onOpenExtensions, onOpenTrackers)
                }
                "data" -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        DataAndSecuritySettingsContent(viewModel, { lockDraft = ""; editLock = true }, { confirmReset = true }, { confirmCache = true }, { confirmParts = true })
                        if (essentialMode) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            AboutSettingsContent(viewModel, state, onOpenDiagnostics)
                        }
                    }
                }
                "about" -> item { AboutSettingsContent(viewModel, state, onOpenDiagnostics) }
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
