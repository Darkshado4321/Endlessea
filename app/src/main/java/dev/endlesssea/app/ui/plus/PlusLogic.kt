package dev.endlesssea.app.ui.plus

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Tranche 14-O — logique pure des idées nouvelles (code original).
 *
 * Aucun nom d'autre application, aucune source ni contenu par défaut :
 * tout ici ne fait que classer, filtrer ou calculer à partir de données
 * déjà présentes sur l'appareil (bibliothèque, historique, catalogues
 * des extensions installées par l'utilisatrice).
 */

// ---------------------------------------------------------------- épisodes

/** Statut personnel d'un épisode, choisi par l'utilisatrice sur la fiche. */
enum class EpisodePersonalStatus(val id: String, val label: String) {
    NONE("none", "Sans statut"),
    TO_WATCH("to_watch", "À voir"),
    WATCHING("watching", "En cours"),
    WATCHED("watched", "Vu"),
    SKIPPED("skipped", "Passé"),
    ;

    companion object {
        fun of(id: String?): EpisodePersonalStatus =
            entries.firstOrNull { it.id == id } ?: NONE

        /** Cycle au tap répété sur le même bouton : jamais de statut coincé. */
        fun next(current: EpisodePersonalStatus): EpisodePersonalStatus =
            entries[(current.ordinal + 1) % entries.size]
    }
}

/** Clé stable d'un statut d'épisode : fiche + épisode, jamais l'URL. */
fun episodeStatusKey(mediaId: String?, episodeId: String): String {
    val media = mediaId?.trim().orEmpty()
    val episode = episodeId.trim()
    return if (media.isBlank()) "ep:$episode" else "$media::$episode"
}

/** Page (0-based) contenant l'épisode [index] dans une grille paginée. */
fun episodePageOf(index: Int, pageSize: Int): Int {
    val size = pageSize.coerceAtLeast(1)
    return index.coerceAtLeast(0) / size
}

/** Nombre de pages d'une grille paginée ; 0 épisode = 0 page (pas 1 fantôme). */
fun episodePageCount(total: Int, pageSize: Int): Int {
    val size = pageSize.coerceAtLeast(1)
    return if (total <= 0) 0 else (total + size - 1) / size
}

// ------------------------------------------------------------ disponibilité

/**
 * État de disponibilité affiché sur une carte / une fiche.
 * Honnête : on ne promet que ce que l'appareil sait déjà.
 */
enum class AvailabilityState(val label: String) {
    OFFLINE("Hors-ligne"),
    IN_LIBRARY("Dans ma bibliothèque"),
    IN_PROGRESS("En cours"),
    UNSEEN("Épisodes à voir"),
    SOURCE_OK("Source joignable"),
    SOURCE_DOWN("Source injoignable"),
    UNKNOWN("Disponibilité inconnue"),
}

fun availabilityOf(
    offline: Boolean,
    inLibrary: Boolean,
    progress: Float?,
    unseenCount: Int?,
    sourceHealthy: Boolean?,
): AvailabilityState = when {
    offline -> AvailabilityState.OFFLINE
    progress != null && progress > 0.02f && progress < 0.95f -> AvailabilityState.IN_PROGRESS
    unseenCount != null && unseenCount > 0 -> AvailabilityState.UNSEEN
    inLibrary -> AvailabilityState.IN_LIBRARY
    sourceHealthy == true -> AvailabilityState.SOURCE_OK
    sourceHealthy == false -> AvailabilityState.SOURCE_DOWN
    else -> AvailabilityState.UNKNOWN
}

// ----------------------------------------------------------------- rangées

/** Options d'affichage propres à une rangée d'accueil. */
data class RowDisplayOptions(
    val pinned: Boolean = false,
    /** 0 = sans limite propre (le réglage global s'applique). */
    val maxItems: Int = 0,
    val showCount: Boolean = true,
    val compact: Boolean = false,
) {
    fun sanitized(): RowDisplayOptions = copy(maxItems = maxItems.coerceIn(0, 60))

    fun encode(): String =
        listOf(if (pinned) "1" else "0", sanitized().maxItems.toString(),
            if (showCount) "1" else "0", if (compact) "1" else "0").joinToString("|")

    companion object {
        fun decode(raw: String?): RowDisplayOptions {
            val parts = raw?.split('|') ?: return RowDisplayOptions()
            if (parts.size < 4) return RowDisplayOptions()
            return RowDisplayOptions(
                pinned = parts[0] == "1",
                maxItems = parts[1].toIntOrNull() ?: 0,
                showCount = parts[2] != "0",
                compact = parts[3] == "1",
            ).sanitized()
        }
    }
}

/**
 * Applique épinglage + plafond propre à une liste de rangées déjà
 * ordonnée par les préférences existantes : les épinglées remontent
 * en gardant leur ordre relatif, les autres ne bougent pas.
 */
fun <T> applyRowOptions(
    rows: List<T>,
    optionsOf: (T) -> RowDisplayOptions,
): List<T> {
    val pinned = rows.filter { optionsOf(it).pinned }
    if (pinned.isEmpty()) return rows
    return pinned + rows.filterNot { optionsOf(it).pinned }
}

/** Plafond effectif d'une rangée : le plus petit plafond non nul gagne. */
fun effectiveRowLimit(rowMax: Int, globalMax: Int): Int = when {
    rowMax <= 0 -> globalMax
    globalMax <= 0 -> rowMax
    else -> min(rowMax, globalMax)
}

// ------------------------------------------------------- sliders découverte

/** Un curseur de découverte configurable (explorer). */
data class DiscoverySlider(
    val id: String,
    val title: String,
    /** Valeur choisie : genre, langue, type, année… vide = tout. */
    val value: String = "",
    val enabled: Boolean = true,
) {
    companion object {
        /**
         * Sliders proposés par défaut, tous activables/réordonnables.
         * Deux rangées seulement sont actives au premier lancement : afficher
         * les cinq en plus de « À découvrir » transformait Explorer en six
         * carrousels successifs avant même les sources.
         */
        val DEFAULTS: List<DiscoverySlider> = listOf(
            DiscoverySlider("genre", "Par genre", enabled = true),
            DiscoverySlider("type", "Par type", enabled = false),
            DiscoverySlider("year", "Par année", enabled = false),
            DiscoverySlider("rating", "Mieux notés", enabled = true),
            DiscoverySlider("recent", "Récents", enabled = false),
        )

        fun decode(raw: String?): List<DiscoverySlider> {
            if (raw.isNullOrBlank()) return DEFAULTS
            val known = DEFAULTS.associateBy { it.id }
            val parsed = raw.split(';').mapNotNull { chunk ->
                val parts = chunk.split('|')
                val base = known[parts.getOrNull(0)] ?: return@mapNotNull null
                base.copy(
                    value = parts.getOrNull(1).orEmpty().take(60),
                    enabled = parts.getOrNull(2) != "0",
                )
            }
            // Un slider absent du stockage (ajouté plus tard) réapparaît
            // en fin de liste au lieu de disparaître pour toujours.
            val missing = DEFAULTS.filter { d -> parsed.none { it.id == d.id } }
            return parsed + missing
        }

        fun encode(sliders: List<DiscoverySlider>): String =
            sliders.joinToString(";") {
                "${it.id}|${it.value.replace('|', ' ').replace(';', ' ')}|${if (it.enabled) 1 else 0}"
            }
    }
}

/** Filtre local d'un slider sur des champs déjà connus de la carte. */
fun discoveryMatches(
    slider: DiscoverySlider,
    genres: List<String>,
    typeLabel: String?,
    year: Int?,
    rating: Double?,
): Boolean {
    if (!slider.enabled || slider.value.isBlank()) return true
    val wanted = slider.value.trim()
    return when (slider.id) {
        "genre" -> genres.any { it.equals(wanted, ignoreCase = true) }
        "type" -> typeLabel?.equals(wanted, ignoreCase = true) == true
        "year" -> year != null && wanted.toIntOrNull()?.let { year >= it } == true
        "rating" -> rating != null && wanted.toDoubleOrNull()?.let { rating >= it } == true
        else -> true
    }
}

// ------------------------------------------------------ recherche globale

/** Types de résultats de la recherche globale instantanée (local). */
enum class GlobalHitKind(val label: String) {
    TITLE("Titres"),
    EPISODE("Épisodes"),
    SETTING("Réglages"),
    EXTENSION("Extensions"),
    ACTION("Actions"),
}

data class GlobalHit(
    val kind: GlobalHitKind,
    val title: String,
    val subtitle: String = "",
    /** Identifiant d'action locale : jamais une URL. */
    val actionId: String,
    val score: Int = 0,
)

/** Score simple et stable : préfixe > mot entier > sous-chaîne. */
fun globalSearchScore(query: String, candidate: String): Int {
    val q = normalizeForSearch(query)
    val c = normalizeForSearch(candidate)
    if (q.isBlank() || c.isBlank()) return 0
    return when {
        c == q -> 100
        c.startsWith(q) -> 80
        c.split(' ').any { it.startsWith(q) } -> 60
        c.contains(q) -> 40
        q.split(' ').all { it.isNotBlank() && c.contains(it) } -> 25
        else -> 0
    }
}

fun normalizeForSearch(raw: String): String {
    val lowered = raw.lowercase().trim()
    val out = StringBuilder(lowered.length)
    for (ch in lowered) {
        out.append(
            when (ch) {
                'à', 'á', 'â', 'ä' -> 'a'
                'è', 'é', 'ê', 'ë' -> 'e'
                'ì', 'í', 'î', 'ï' -> 'i'
                'ò', 'ó', 'ô', 'ö' -> 'o'
                'ù', 'ú', 'û', 'ü' -> 'u'
                'ç' -> 'c'
                'ÿ' -> 'y'
                'ñ' -> 'n'
                else -> ch
            },
        )
    }
    return out.toString().replace(Regex("\\s+"), " ")
}

/** Trie et borne les résultats globaux, groupes dans un ordre stable. */
fun rankGlobalHits(query: String, hits: List<GlobalHit>, limit: Int = 24): List<GlobalHit> {
    if (query.isBlank()) return emptyList()
    return hits
        .map { it.copy(score = max(it.score, globalSearchScore(query, it.title + " " + it.subtitle))) }
        .filter { it.score > 0 }
        .sortedWith(
            compareBy<GlobalHit> { it.kind.ordinal }
                .thenByDescending { it.score }
                .thenBy { it.title.lowercase() },
        )
        .take(limit.coerceAtLeast(1))
}

// ------------------------------------------------- collections intelligentes

/** Étagère intelligente de bibliothèque, calculée localement. */
data class SmartShelf(val id: String, val title: String, val itemIds: List<String>)

data class ShelfCandidate(
    val id: String,
    val title: String,
    val genres: List<String> = emptyList(),
    val progress: Float? = null,
    val unseenCount: Int? = null,
    val rating: Double? = null,
    val year: Int? = null,
    val offline: Boolean = false,
    val addedAtMs: Long? = null,
)

/**
 * Étagères déduites de la bibliothèque locale. Une étagère vide n'est
 * jamais montrée ; aucun titre n'est inventé ni téléchargé.
 */
fun smartShelves(items: List<ShelfCandidate>, perShelf: Int = 18): List<SmartShelf> {
    if (items.isEmpty()) return emptyList()
    val cap = perShelf.coerceIn(1, 60)
    val shelves = mutableListOf<SmartShelf>()
    fun add(id: String, title: String, picked: List<ShelfCandidate>) {
        val ids = picked.map { it.id }.distinct().take(cap)
        if (ids.isNotEmpty()) shelves += SmartShelf(id, title, ids)
    }
    add("continue", "À reprendre",
        items.filter { (it.progress ?: 0f) in 0.02f..0.95f }
            .sortedByDescending { it.addedAtMs ?: 0L })
    add("unseen", "Épisodes à voir",
        items.filter { (it.unseenCount ?: 0) > 0 }
            .sortedByDescending { it.unseenCount ?: 0 })
    add("offline", "Disponible hors-ligne", items.filter { it.offline })
    add("top_rated", "Vos mieux notés",
        items.filter { (it.rating ?: 0.0) >= 7.5 }.sortedByDescending { it.rating ?: 0.0 })
    add("recent_added", "Ajoutés récemment",
        items.filter { it.addedAtMs != null }.sortedByDescending { it.addedAtMs ?: 0L })
    // Genres dominants de SA bibliothèque (au moins 3 titres, max 4 étagères).
    val genreCounts = items.flatMap { it.genres.map { g -> g.trim() } }
        .filter { it.isNotBlank() }
        .groupingBy { it.lowercase() }.eachCount()
    genreCounts.entries.filter { it.value >= 3 }
        .sortedByDescending { it.value }.take(4)
        .forEach { (genre, _) ->
            val label = items.firstNotNullOfOrNull { item ->
                item.genres.firstOrNull { it.equals(genre, ignoreCase = true) }
            } ?: genre
            add("genre:$genre", label,
                items.filter { item -> item.genres.any { it.equals(genre, ignoreCase = true) } })
        }
    return shelves
}

// ----------------------------------------------------------------- balayage

enum class SwipeDirection { LEFT, RIGHT, NONE }

/** Seuil de balayage : fraction de la largeur, bornée pour les grandes cartes. */
fun swipeDirection(offsetPx: Float, widthPx: Float): SwipeDirection {
    if (widthPx <= 0f) return SwipeDirection.NONE
    val threshold = (widthPx * 0.28f).coerceIn(56f, 180f)
    return when {
        offsetPx <= -threshold -> SwipeDirection.LEFT
        offsetPx >= threshold -> SwipeDirection.RIGHT
        else -> SwipeDirection.NONE
    }
}

// ------------------------------------------------------------- thème éditeur

/**
 * Éditeur de thème fin : teinte / chroma / contraste.
 * Le chroma est l'intensité colorée (0 = gris), distincte de la
 * saturation HSL ; le contraste éclaircit/assombrit vers le fond choisi
 * en gardant un ratio lisible vérifiable.
 */
data class ThemeEditorSpec(
    val hueDeg: Float = 210f,
    val chroma: Float = 0.65f,
    /** -1 = plus sombre, +1 = plus clair, 0 = neutre. */
    val contrast: Float = 0f,
) {
    fun sanitized(): ThemeEditorSpec = copy(
        hueDeg = ((hueDeg % 360f) + 360f) % 360f,
        chroma = chroma.coerceIn(0f, 1f),
        contrast = contrast.coerceIn(-1f, 1f),
    )

    /** Couleur d'accent ARGB résultante (calcul pur, sans Android). */
    fun accentArgb(dark: Boolean): Long {
        val s = sanitized()
        val lightness = (if (dark) 0.68f else 0.42f) + s.contrast * 0.12f
        return hslToArgb(s.hueDeg, s.chroma, lightness.coerceIn(0.18f, 0.86f))
    }

    /** Fond teinté assorti, toujours très désaturé pour rester lisible. */
    fun surfaceArgb(dark: Boolean): Long {
        val s = sanitized()
        val lightness = if (dark) 0.10f + max(0f, s.contrast) * 0.04f
            else 0.96f - max(0f, -s.contrast) * 0.05f
        return hslToArgb(s.hueDeg, s.chroma * 0.28f, lightness)
    }

    /** Ratio de contraste accent/fond (WCAG), pour l'aperçu honnête. */
    fun contrastRatio(dark: Boolean): Double =
        wcagRatio(accentArgb(dark), surfaceArgb(dark))

    fun encode(): String {
        val s = sanitized()
        return "${s.hueDeg.roundToInt()}|${(s.chroma * 100).roundToInt()}|${(s.contrast * 100).roundToInt()}"
    }

    companion object {
        fun decode(raw: String?): ThemeEditorSpec {
            val parts = raw?.split('|') ?: return ThemeEditorSpec()
            if (parts.size < 3) return ThemeEditorSpec()
            return ThemeEditorSpec(
                hueDeg = parts[0].toFloatOrNull() ?: 210f,
                chroma = (parts[1].toFloatOrNull() ?: 65f) / 100f,
                contrast = (parts[2].toFloatOrNull() ?: 0f) / 100f,
            ).sanitized()
        }

        fun fromArgb(argb: Long): ThemeEditorSpec {
            val r = ((argb shr 16) and 0xFF).toInt() / 255f
            val g = ((argb shr 8) and 0xFF).toInt() / 255f
            val b = (argb and 0xFF).toInt() / 255f
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val delta = maxC - minC
            val hue = when {
                delta == 0f -> 210f
                maxC == r -> 60f * (((g - b) / delta) % 6f)
                maxC == g -> 60f * ((b - r) / delta + 2f)
                else -> 60f * ((r - g) / delta + 4f)
            }
            val lightness = (maxC + minC) / 2f
            val chroma = if (delta == 0f) 0f
                else (delta / (1f - abs(2f * lightness - 1f))).coerceIn(0f, 1f)
            return ThemeEditorSpec(hue, chroma, 0f).sanitized()
        }
    }
}

fun hslToArgb(hueDeg: Float, saturation: Float, lightness: Float): Long {
    val h = (((hueDeg % 360f) + 360f) % 360f) / 60f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs(h % 2f - 1f))
    val (r1, g1, b1) = when {
        h < 1f -> Triple(c, x, 0f)
        h < 2f -> Triple(x, c, 0f)
        h < 3f -> Triple(0f, c, x)
        h < 4f -> Triple(0f, x, c)
        h < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    fun channel(v: Float): Long = ((v + m) * 255f).roundToInt().coerceIn(0, 255).toLong()
    return 0xFF000000L or (channel(r1) shl 16) or (channel(g1) shl 8) or channel(b1)
}

fun wcagRatio(argbA: Long, argbB: Long): Double {
    fun luminance(argb: Long): Double {
        fun lin(channel: Long): Double {
            val v = channel / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin((argb shr 16) and 0xFF) +
            0.7152 * lin((argb shr 8) and 0xFF) +
            0.0722 * lin(argb and 0xFF)
    }
    val la = luminance(argbA)
    val lb = luminance(argbB)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

// ------------------------------------------- fond rotatif / écransaver

/**
 * Choix déterministe de l'affiche de fond rotatif : change à chaque
 * intervalle, jamais deux fois la même de suite si le choix le permet,
 * et strictement parmi les affiches fournies (favoris locaux).
 */
fun rotatingPosterIndex(count: Int, epochMs: Long, intervalMs: Long): Int {
    if (count <= 0) return -1
    if (count == 1) return 0
    val interval = intervalMs.coerceAtLeast(5_000L)
    val slot = epochMs / interval
    // Pas premier avec le nombre d'affiches quand c'est possible :
    // la rotation visite tout avant de répéter.
    var step = 1L
    while (gcd(step, count.toLong()) != 1L && step < count) step++
    return ((slot * step) % count).toInt().let { if (it < 0) it + count else it }
}

private fun gcd(a: Long, b: Long): Long {
    var x = abs(a)
    var y = abs(b)
    while (y != 0L) {
        val t = x % y
        x = y
        y = t
    }
    return x
}

/** L'écransaver ne s'arme que sur TV, opt-in, et après l'inactivité choisie. */
fun screensaverDue(
    enabled: Boolean,
    isTelevision: Boolean,
    idleMs: Long,
    thresholdMs: Long,
    hasPosters: Boolean,
): Boolean = enabled && isTelevision && hasPosters &&
    thresholdMs > 0L && idleMs >= thresholdMs

// ------------------------------------------------------- profils sous-titres

/**
 * Profil de sous-titres par série : langue préférée, décalage,
 * vitesse et taille relative. Appliqué seulement à cette série.
 */
data class SubtitleSeriesProfile(
    val language: String = "",
    val delayMs: Int = 0,
    /** 100 = vitesse normale. */
    val speedPercent: Int = 100,
    /** 100 = taille globale. */
    val sizePercent: Int = 100,
) {
    fun sanitized(): SubtitleSeriesProfile = copy(
        language = language.trim().take(24),
        delayMs = delayMs.coerceIn(-120_000, 120_000),
        speedPercent = speedPercent.coerceIn(80, 125),
        sizePercent = sizePercent.coerceIn(70, 160),
    )

    val isDefault: Boolean get() = sanitized() == SubtitleSeriesProfile()

    fun encode(): String {
        val s = sanitized()
        return listOf(s.language.replace('|', ' '), s.delayMs.toString(),
            s.speedPercent.toString(), s.sizePercent.toString()).joinToString("|")
    }

    companion object {
        fun decode(raw: String?): SubtitleSeriesProfile {
            val parts = raw?.split('|') ?: return SubtitleSeriesProfile()
            if (parts.size < 4) return SubtitleSeriesProfile()
            return SubtitleSeriesProfile(
                language = parts[0],
                delayMs = parts[1].toIntOrNull() ?: 0,
                speedPercent = parts[2].toIntOrNull() ?: 100,
                sizePercent = parts[3].toIntOrNull() ?: 100,
            ).sanitized()
        }
    }
}

/**
 * Recalage local honnête entre deux listes de débuts de répliques :
 * corrélation des instants d'apparition, bornée à ±30 s. Rend null
 * quand les données ne permettent pas de conclure — jamais un décalage
 * inventé. (Le recalage audio existant reste le chemin principal ;
 * ceci sert quand on compare deux pistes texte connues.)
 */
data class SubtitleResyncEstimate(val offsetMs: Long, val matchedCues: Int, val confidence: Float)

fun estimateSubtitleOffset(
    referenceOnsetsMs: List<Long>,
    targetOnsetsMs: List<Long>,
    maxOffsetMs: Long = 30_000L,
    toleranceMs: Long = 250L,
): SubtitleResyncEstimate? {
    val ref = referenceOnsetsMs.sorted().take(2_000)
    val target = targetOnsetsMs.sorted().take(2_000)
    if (ref.size < 8 || target.size < 8) return null
    // Différences candidates issues des premières répliques appariables.
    val candidates = LinkedHashSet<Long>()
    for (r in ref.take(24)) {
        for (t in target.take(24)) {
            val diff = r - t
            if (abs(diff) <= maxOffsetMs) candidates += diff
        }
    }
    var best: SubtitleResyncEstimate? = null
    val targetSet = target.toHashSet()
    for (offset in candidates) {
        var matched = 0
        for (r in ref) {
            val wanted = r - offset
            // Recherche tolérante sans balayer toute la liste à chaque fois.
            var found = false
            var probe = wanted - toleranceMs
            while (probe <= wanted + toleranceMs && !found) {
                if (probe in targetSet) found = true
                probe += 50L
            }
            if (found) matched++
        }
        val confidence = matched.toFloat() / max(ref.size, target.size).toFloat()
        if (best == null || matched > best!!.matchedCues) {
            best = SubtitleResyncEstimate(offset, matched, confidence)
        }
    }
    val result = best ?: return null
    // En dessous de ce seuil, on dit « pas concluant » plutôt que d'appliquer.
    return result.takeIf { it.matchedCues >= 8 && it.confidence >= 0.35f }
}

// ------------------------------------------------------------ store extensions

/** Explication lisible d'une permission déclarée par une extension. */
fun extensionPermissionLabel(permission: String): String = when (permission.uppercase()) {
    "INTERNET" -> "Accès réseau (catalogues et flux de cette source)"
    "DOWNLOAD" -> "Téléchargement de fichiers"
    "FILES" -> "Accès aux fichiers choisis sur l'appareil"
    "WEBVIEW" -> "Page web intégrée (extraction de liens)"
    else -> "Permission déclarée : ${permission.take(40)}"
}

/** État d'une extension dans le store, sans promesse non vérifiée. */
fun extensionStoreStateLabel(
    installed: Boolean,
    updateAvailable: Boolean,
    enabled: Boolean,
): String = when {
    updateAvailable -> "Mise à jour disponible"
    installed && enabled -> "Installée et active"
    installed -> "Installée, désactivée"
    else -> "Non installée"
}

// ------------------------------------------------------------- calendrier

data class CalendarEntry(
    val mediaId: String,
    val title: String,
    val kind: String,
    val atEpochSec: Long,
    val episode: Int = 0,
    val fromLibrary: Boolean = false,
)

/**
 * Calendrier de diffusion unifié : déduplique anime/séries/films venus
 * de plusieurs sources déjà interrogées, trie, et garde la marque
 * « dans ma bibliothèque » si une des copies la porte.
 */
fun unifyCalendar(entries: List<CalendarEntry>): List<CalendarEntry> {
    val byKey = LinkedHashMap<String, CalendarEntry>()
    for (entry in entries) {
        if (entry.title.isBlank() || entry.atEpochSec <= 0L) continue
        val key = normalizeForSearch(entry.title) + "|" + entry.kind.lowercase() +
            "|" + entry.episode + "|" + (entry.atEpochSec / 3600L)
        val previous = byKey[key]
        byKey[key] = when {
            previous == null -> entry
            entry.fromLibrary && !previous.fromLibrary -> entry
            else -> previous
        }
    }
    return byKey.values.sortedBy { it.atEpochSec }
}
