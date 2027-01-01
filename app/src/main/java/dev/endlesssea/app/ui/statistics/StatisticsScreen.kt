package dev.endlesssea.app.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13h.GenreConstellationEngine
import dev.endlesssea.app.max13h.GentleGoal
import dev.endlesssea.app.max13h.LibraryBalanceEngine
import dev.endlesssea.app.max13h.SeasonalRhythmEngine
import dev.endlesssea.app.max13h.SpacedResume
import dev.endlesssea.app.max13h.ui.GenreConstellationBlock
import dev.endlesssea.app.max13h.ui.GentleGoalBlock
import dev.endlesssea.app.max13h.ui.LibraryBalanceBlock
import dev.endlesssea.app.max13h.ui.Max13hSection
import dev.endlesssea.app.max13h.ui.SeasonalAndConstancyBlock
import dev.endlesssea.app.max13h.ui.SpacedResumeBlock
import dev.endlesssea.app.ui.components.GlassCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    onBack: () -> Unit,
    onOpenLocalAnalytics: () -> Unit = {},
    viewModel: StatisticsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var statsPart by remember { mutableStateOf("summary") }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("stats_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Text(
                    t("Statistiques"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = viewModel::refresh, modifier = Modifier.testTag("stats_refresh_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = t("Actualiser"))
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.size(28.dp))
                }
            }
            state.error?.let { error ->
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Column {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::refresh, modifier = Modifier.testTag("stats_retry_button")) { Text(t("Réessayer")) }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "summary" to "Résumé",
                    "trends" to "Tendances",
                    "details" to "Détails",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = statsPart == id,
                        onClick = { statsPart = id },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("statistics_part_$id"),
                    )
                }
            }

            if (statsPart == "summary") {
            // §stats-header : résumé global
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Column {
                    Text(
                        t("Résumé global"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        StatCard(
                            label = "Épisodes vus",
                            value = state.totalEpisodesWatched.toString(),
                            icon = Icons.Default.PlayArrow,
                        )
                        StatCard(
                            label = "Séries suivies",
                            value = state.totalSeriesTracked.toString(),
                            icon = Icons.AutoMirrored.Filled.List,
                        )
                        StatCard(
                            label = "Position cumulée",
                            value = formatDuration(state.totalWatchTimeMs),
                            icon = Icons.Default.Timer,
                        )
                    }
                }
            }

            if (state.startedCount > 0 || state.topTitles.isNotEmpty()) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("Cette semaine"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${formatDuration(state.weekWatchTimeMs)} enregistrées · ${state.completionPercent} % des lectures terminées")
                        Text("${state.startedCount} lecture(s) commencée(s)", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (state.topTitles.isNotEmpty()) {
                            Text(t("Titres les plus repris"), fontWeight = FontWeight.SemiBold)
                            state.topTitles.forEach { Text("· $it", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
            }

            if (statsPart == "trends") {
            YearReviewCard(state, viewModel)
            // §chantier H : regards inédits transverses, opt-in (défaut off),
            // calculés des données locales réelles du profil actif ; aperçu
            // étiqueté avec données d'exemple.
            Max13hSection { preview ->
                if (preview) {
                    GentleGoalBlock(finishedLastWeek = 8, finishedThisWeek = 3)
                    SeasonalAndConstancyBlock(
                        rhythm = SeasonalRhythmEngine.analyse(
                            listOf(2, 2, 4, 4, 3, 1, 1, 1, 5, 6, 5, 3),
                        ),
                        constancyScore = GentleGoal.constancyScore(listOf(2, 3, 3, 4, 2, 3)),
                    )
                    LibraryBalanceBlock(LibraryBalanceEngine.analyse(40, 26))
                    GenreConstellationBlock(
                        GenreConstellationEngine.analyse(
                            listOf(
                                listOf("Action", "Drame"),
                                listOf("Action", "Drame"),
                                listOf("Action", "Comédie"),
                                listOf("Drame", "Romance"),
                            ),
                        ),
                    )
                    SpacedResumeBlock(
                        SpacedResume.suggestAll(
                            listOf(
                                Triple(
                                    "Exemple — série en pause",
                                    18L * 60_000L,
                                    System.currentTimeMillis() - 45L * 86_400_000L,
                                ),
                            ),
                            nowMs = System.currentTimeMillis(),
                        ),
                    )
                } else {
                    GentleGoalBlock(state.finishedLastWeek, state.finishedThisWeek)
                    state.yearReview?.let { review ->
                        SeasonalAndConstancyBlock(
                            rhythm = SeasonalRhythmEngine.analyse(review.finishedByMonth),
                            constancyScore = GentleGoal.constancyScore(review.activeDaysByWeek),
                        )
                    }
                    LibraryBalanceBlock(
                        LibraryBalanceEngine.analyse(state.startedCount, state.totalEpisodesWatched),
                    )
                    GenreConstellationBlock(
                        GenreConstellationEngine.analyse(state.genresByTitle),
                    )
                    SpacedResumeBlock(
                        SpacedResume.suggestAll(
                            state.spacedResumeCandidates,
                            nowMs = System.currentTimeMillis(),
                        ),
                    )
                }
            }
            }

            if (statsPart == "details") {
            DataUsageCard(viewModel)
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Default.PieChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            t("Analytics stockage & téléchargements"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            t("Graphiques locaux : espace disque, tendances sur 7–30 jours et sources."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = onOpenLocalAnalytics,
                        modifier = Modifier.testTag("stats_open_local_analytics"),
                    ) {
                        Text(t("Ouvrir"))
                    }
                }
            }
            Text(
                t("Estimation basée sur les positions enregistrées, pas sur le temps réellement regardé."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            // §stats-by-service : par service de tracking
            if (state.statsByService.isNotEmpty()) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column {
                        Text(
                            t("Par service"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(12.dp))
                        state.statsByService.forEach { (service, stats) ->
                            ServiceStatsRow(service = service, stats = stats)
                        }
                    }
                }
            }

            // §stats-recent : activité récente
            if (state.recentActivity.isNotEmpty()) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column {
                        Text(
                            t("Activité récente"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(12.dp))
                        state.recentActivity.forEach { activity ->
                            RecentActivityItem(activity = activity)
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            icon,
            contentDescription = label,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            dev.endlesssea.app.i18n.t(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ServiceStatsRow(service: String, stats: ServiceStats) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            service,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "${stats.episodesWatched} épisodes",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun RecentActivityItem(activity: RecentActivity) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.History,
            contentDescription = "Activité",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                dev.endlesssea.app.i18n.t(activity.title),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Épisode ${activity.episodeNumber} - ${formatDate(activity.timestamp)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

// §stats-utils : fonctions utilitaires
private fun formatDuration(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun formatDate(timestamp: Long): String {
    val date = java.util.Date(timestamp)
    return java.text.DateFormat.getDateInstance().format(date)
}

// §stats-model : modèles de données
data class StatisticsState(
    val totalEpisodesWatched: Int = 0,
    val totalSeriesTracked: Int = 0,
    val totalWatchTimeMs: Long = 0L,
    val startedCount: Int = 0,
    val weekWatchTimeMs: Long = 0L,
    val completionPercent: Int = 0,
    val topTitles: List<String> = emptyList(),
    val statsByService: Map<String, ServiceStats> = emptyMap(),
    val recentActivity: List<RecentActivity> = emptyList(),
    /** §p6-stats : bilan annuel local exportable. */
    val yearReview: YearReview.Review? = null,
    val availableYears: List<Int> = emptyList(),
    /** §chantier H : épisodes terminés semaine passée / en cours (local). */
    val finishedLastWeek: Int = 0,
    val finishedThisWeek: Int = 0,
    /** §chantier H : genres par titre regardé, pour la constellation. */
    val genresByTitle: List<List<String>> = emptyList(),
    /** §chantier H : reprises inachevées (titre, position ms, dernière activité). */
    val spacedResumeCandidates: List<Triple<String, Long, Long>> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

data class ServiceStats(
    val episodesWatched: Int = 0,
    val seriesTracked: Int = 0,
)

data class RecentActivity(
    val title: String,
    val episodeNumber: Int,
    val timestamp: Long,
)


@Composable
private fun DataUsageCard(viewModel: StatisticsViewModel) {
    val allow by viewModel.allowMobileData.collectAsStateWithLifecycle()
    val uid = android.os.Process.myUid()
    val received = android.net.TrafficStats.getUidRxBytes(uid)
    val sent = android.net.TrafficStats.getUidTxBytes(uid)
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Données & réseau"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                if (received < 0 || sent < 0) {
                    t("Ce téléphone ne fournit pas le compteur de l'application.")
                } else {
                    "Reçu ${formatBytes(received)} · envoyé ${formatBytes(sent)} depuis le dernier démarrage du téléphone."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(t("Autoriser les données mobiles"), modifier = Modifier.weight(1f))
                Switch(
                    checked = allow,
                    onCheckedChange = viewModel::setAllowMobileData,
                    modifier = Modifier.testTag("stats_mobile_data_switch"),
                )
            }
            Text(
                t("Désactivé, les téléchargements, les torrents et les mises à jour d'extensions attendent un réseau non facturé."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatBytes(value: Long): String {
    val units = listOf("o", "Ko", "Mo", "Go")
    var amount = value.toDouble()
    var unit = 0
    while (amount >= 1024 && unit < units.lastIndex) {
        amount /= 1024
        unit++
    }
    return if (unit == 0) "${value} o" else "%.1f %s".format(amount, units[unit])
}

/**
 * §p6-stats (ES-135) — bilan annuel : heatmap mensuelle, affinité genres,
 * export JSON/texte par SAF, effacement des statistiques du profil.
 * Calcul 100 % local, aucune télémétrie.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YearReviewCard(state: StatisticsState, viewModel: StatisticsViewModel) {
    val review = state.yearReview ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var visibleReviewYears by remember(state.availableYears, review.year) {
        val selectedIndex = state.availableYears.indexOf(review.year)
        mutableStateOf(minOf(state.availableYears.size, maxOf(8, selectedIndex + 1)))
    }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
            "application/json",
        ),
    ) { uri ->
        if (uri != null) {
            exportMessage = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(review.toJson().toByteArray(Charsets.UTF_8))
                } ?: error("Écriture impossible")
                "Bilan ${review.year} exporté (JSON)"
            }.getOrElse { "Export impossible : ${it.message}" }
        }
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t("Bilan annuel") + " ${review.year}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (state.availableYears.size > 1) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    state.availableYears.take(visibleReviewYears).forEach { year ->
                        FilterChip(
                            selected = year == review.year,
                            onClick = { viewModel.setReviewYear(year) },
                            label = { Text(year.toString()) },
                        )
                    }
                    if (visibleReviewYears < state.availableYears.size) {
                        TextButton(
                            onClick = {
                                visibleReviewYears = (visibleReviewYears + 8)
                                    .coerceAtMost(state.availableYears.size)
                            },
                        ) {
                            Text(t("Afficher la suite") +
                                " (${state.availableYears.size - visibleReviewYears})")
                        }
                    }
                }
            }
            if (review.isEmpty) {
                Text(
                    t("Aucune lecture enregistrée cette année pour ce profil."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "${review.episodesFinished} épisode(s) terminé(s) · " +
                        "${review.titlesCount} titre(s) · ${review.activeDays} jour(s) actif(s) " +
                        "(série max ${review.longestStreakDays} j)",
                )
                Text(
                    "Position cumulée : ${formatDuration(review.cumulativePositionMs)} " +
                        "(positions enregistrées, pas le temps réel)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Heatmap mensuelle : hauteur proportionnelle aux épisodes terminés.
                val maxMonth = review.finishedByMonth.maxOrNull()?.coerceAtLeast(1) ?: 1
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    review.finishedByMonth.forEachIndexed { index, count ->
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .height((8 + 44 * count / maxMonth).dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(
                                            alpha = if (count == 0) 0.15f else 0.85f,
                                        ),
                                        androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
                                    ),
                            )
                            Text(
                                listOf(
                                    "J", "F", "M", "A", "M", "J",
                                    "J", "A", "S", "O", "N", "D",
                                )[index],
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                if (review.topTitles.isNotEmpty()) {
                    Text(t("Titres de l'année"), fontWeight = FontWeight.SemiBold)
                    review.topTitles.forEach { (title, count) ->
                        Text("· $title ($count)", maxLines = 1)
                    }
                }
                if (review.topGenres.isNotEmpty()) {
                    Text(
                        t("Genres dominants") + " : " +
                            review.topGenres.joinToString { it.first },
                    )
                }
                if (review.byType.isNotEmpty()) {
                    Text(
                        review.byType.joinToString(" · ") { (type, count) ->
                            "$type $count"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            exportMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        exportLauncher.launch("endlesssea_bilan_${review.year}.json")
                    },
                    modifier = Modifier.testTag("stats_export_year_review"),
                ) { Text(t("Exporter le bilan")) }
                TextButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.testTag("stats_clear"),
                ) {
                    Text(
                        t("Effacer les statistiques"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(t("Effacer les statistiques ?")) },
            text = {
                Text(
                    t(
                        "L'historique du profil actif sera supprimé (progression " +
                            "incluse). Les autres profils ne sont pas touchés.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearStatistics()
                    confirmClear = false
                }) {
                    Text(t("Effacer"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(t("Annuler")) }
            },
        )
    }
}
