package dev.endlesssea.core.catalogues

/**
 * §chantier-I — collections locales : tier-lists, playlists, dossiers de
 * favoris et suivi de mises à jour. Logique pure NON branchée.
 *
 * Idées vérifiées dans le code :
 *  - la référence (MPL-2.0, `useTierLists.ts` / `usePlaylist.ts`) : tier-lists
 *    (rang + position) et playlists ordonnées partageables — mais chez lui
 *    tout passe par un compte Supabase (likes, vues, collaboration).
 *    Ici : 100 % local, export/import en texte versionné que l'utilisateur
 *    partage comme il veut, zéro compte, zéro télémétrie.
 *  - la référence (GPL-3.0, manga — étude autorisée, aucun manga dans l'app,
 *    `favorites.dart` / `follow_updates.dart`) : dossiers de favoris
 *    ordonnés et « dossier suivi » dont on vérifie les mises à jour avec
 *    un délai minimal entre vérifications et des réessais bornés.
 *    Transposé aux épisodes : ne pas re-vérifier un titre suivi plus
 *    d'une fois par fenêtre, et rendre la progression de la vérification.
 *
 * Les collections ne contiennent que des identifiants de titres déjà dans
 * l'app : aucun contenu, aucune source, aucune URL n'est embarquée.
 */
object LocalCollections {

    // ── Tier-list ────────────────────────────────────────────────────────

    enum class Tier(val label: String) { S("S"), A("A"), B("B"), C("C"), D("D"), UNRANKED("À classer") }

    data class TierEntry(val mediaId: String, val tier: Tier, val position: Int)

    data class TierBoard(val name: String, val entries: List<TierEntry> = emptyList()) {

        /** Invariant : un titre n'apparaît qu'une fois, positions denses par rang. */
        fun normalized(): TierBoard {
            val seen = HashSet<String>()
            val kept = entries.filter { it.mediaId.isNotBlank() && seen.add(it.mediaId) }
            val out = ArrayList<TierEntry>(kept.size)
            for (tier in Tier.entries) {
                kept.filter { it.tier == tier }
                    .sortedBy { it.position }
                    .forEachIndexed { index, entry -> out += entry.copy(position = index) }
            }
            return copy(entries = out)
        }

        fun byTier(tier: Tier): List<TierEntry> =
            normalized().entries.filter { it.tier == tier }.sortedBy { it.position }

        /** Déplace (ou ajoute) un titre dans un rang, à la position demandée. */
        fun move(mediaId: String, tier: Tier, position: Int = Int.MAX_VALUE): TierBoard {
            if (mediaId.isBlank()) return normalized()
            val without = entries.filter { it.mediaId != mediaId }
            val target = without.filter { it.tier == tier }.sortedBy { it.position }.toMutableList()
            val at = position.coerceIn(0, target.size)
            target.add(at, TierEntry(mediaId, tier, at))
            val others = without.filter { it.tier != tier }
            return copy(entries = others + target).normalized()
        }

        fun remove(mediaId: String): TierBoard =
            copy(entries = entries.filter { it.mediaId != mediaId }).normalized()
    }

    // ── Playlist locale ──────────────────────────────────────────────────

    data class Playlist(
        val name: String,
        val mediaIds: List<String> = emptyList(),
        val description: String = "",
    ) {
        fun normalized(): Playlist =
            copy(mediaIds = mediaIds.filter { it.isNotBlank() }.distinct())

        fun add(mediaId: String): Playlist =
            if (mediaId.isBlank() || mediaId in mediaIds) normalized()
            else copy(mediaIds = mediaIds + mediaId)

        fun remove(mediaId: String): Playlist =
            copy(mediaIds = mediaIds.filter { it != mediaId })

        /** Réordonne sans perdre ni dupliquer : indices bornés, no-op si invalide. */
        fun move(fromIndex: Int, toIndex: Int): Playlist {
            val ids = normalized().mediaIds.toMutableList()
            if (fromIndex !in ids.indices) return copy(mediaIds = ids)
            val item = ids.removeAt(fromIndex)
            ids.add(toIndex.coerceIn(0, ids.size), item)
            return copy(mediaIds = ids)
        }
    }

    // ── Export / import texte versionné (partage sans serveur) ──────────

    /**
     * Format v1, une ligne par entrée, champs échappés par `\t`/`\n`:
     * ```
     * ENDLESSSEA-COLLECTION 1
     * kind=tier|playlist
     * name=<nom>
     * S\t<mediaId>
     * ```
     * L'import est tolérant : lignes inconnues ignorées, jamais d'exception,
     * plafond d'entrées pour ne pas avaler un fichier hostile.
     */
    const val EXPORT_HEADER = "ENDLESSSEA-COLLECTION 1"
    const val MAX_IMPORT_ENTRIES = 2000

    private fun escape(raw: String): String =
        raw.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")

    private fun unescape(raw: String): String {
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    't' -> { out.append('\t'); i += 2 }
                    'n' -> { out.append('\n'); i += 2 }
                    '\\' -> { out.append('\\'); i += 2 }
                    else -> { out.append(ch); i++ }
                }
            } else {
                out.append(ch); i++
            }
        }
        return out.toString()
    }

    fun exportTierBoard(board: TierBoard): String = buildString {
        appendLine(EXPORT_HEADER)
        appendLine("kind=tier")
        appendLine("name=${escape(board.name)}")
        for (entry in board.normalized().entries) {
            appendLine("${entry.tier.name}\t${escape(entry.mediaId)}")
        }
    }.trimEnd()

    fun exportPlaylist(playlist: Playlist): String = buildString {
        appendLine(EXPORT_HEADER)
        appendLine("kind=playlist")
        appendLine("name=${escape(playlist.name)}")
        if (playlist.description.isNotBlank()) {
            appendLine("description=${escape(playlist.description)}")
        }
        for (id in playlist.normalized().mediaIds) appendLine("item\t${escape(id)}")
    }.trimEnd()

    sealed interface ImportResult {
        data class TierImported(val board: TierBoard) : ImportResult
        data class PlaylistImported(val playlist: Playlist) : ImportResult
        data class Rejected(val reason: String) : ImportResult
    }

    fun importCollection(text: String): ImportResult {
        val lines = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotEmpty() }.toList()
        if (lines.firstOrNull() != EXPORT_HEADER) {
            return ImportResult.Rejected("En-tête absent ou version inconnue")
        }
        var kind: String? = null
        var name = ""
        var description = ""
        val tierEntries = ArrayList<TierEntry>()
        val playlistIds = ArrayList<String>()
        for (line in lines.drop(1)) {
            when {
                line.startsWith("kind=") -> kind = line.removePrefix("kind=").trim()
                line.startsWith("name=") -> name = unescape(line.removePrefix("name="))
                line.startsWith("description=") ->
                    description = unescape(line.removePrefix("description="))
                '\t' in line -> {
                    val (tag, rawId) = line.split('\t', limit = 2)
                    val id = unescape(rawId).trim()
                    if (id.isEmpty()) continue
                    if (tierEntries.size + playlistIds.size >= MAX_IMPORT_ENTRIES) break
                    val tier = Tier.entries.firstOrNull { it.name == tag }
                    when {
                        tier != null -> tierEntries += TierEntry(id, tier, tierEntries.size)
                        tag == "item" -> playlistIds += id
                        else -> Unit // ligne inconnue : ignorée, pas fatale
                    }
                }
                else -> Unit
            }
        }
        return when (kind) {
            "tier" -> ImportResult.TierImported(
                TierBoard(name.ifBlank { "Tier-list importée" }, tierEntries).normalized(),
            )
            "playlist" -> ImportResult.PlaylistImported(
                Playlist(name.ifBlank { "Playlist importée" }, playlistIds, description).normalized(),
            )
            else -> ImportResult.Rejected("Type de collection inconnu")
        }
    }

    // ── Dossiers de favoris + suivi de mises à jour  ───────

    data class FavoriteFolder(
        val name: String,
        val mediaIds: List<String> = emptyList(),
        /** Dossier « suivi » : ses titres sont vérifiés pour les nouveaux épisodes. */
        val followUpdates: Boolean = false,
        val order: Int = 0,
    )

    /** Dossiers triés par ordre explicite puis nom, ids dédupliqués par dossier. */
    fun normalizeFolders(folders: List<FavoriteFolder>): List<FavoriteFolder> =
        folders.filter { it.name.isNotBlank() }
            .map { it.copy(mediaIds = it.mediaIds.filter { id -> id.isNotBlank() }.distinct()) }
            .sortedWith(compareBy({ it.order }, { it.name.lowercase() }))

    data class FollowCheck(
        val mediaId: String,
        val lastCheckedAtMs: Long = 0L,
        val lastKnownEpisodeCount: Int = 0,
    )

    data class FollowPlan(
        val toCheck: List<FollowCheck>,
        val skippedFresh: Int,
        val totalFollowed: Int,
    )

    /**
     * Plan de vérification des titres suivis : on ne re-vérifie pas un titre
     * vérifié il y a moins que [minIntervalMs] (la référence : 1 jour), sauf
     * [force]. Le plan rend aussi le nombre d'ignorés pour afficher une
     * progression honnête (« 12 vérifiés, 30 déjà à jour »).
     */
    fun planFollowChecks(
        followedIds: List<String>,
        checks: Map<String, FollowCheck>,
        nowMs: Long,
        minIntervalMs: Long = 24L * 60 * 60 * 1000,
        force: Boolean = false,
    ): FollowPlan {
        val ids = followedIds.filter { it.isNotBlank() }.distinct()
        val toCheck = ArrayList<FollowCheck>()
        var skipped = 0
        for (id in ids) {
            val check = checks[id] ?: FollowCheck(id)
            val fresh = check.lastCheckedAtMs > 0 &&
                nowMs - check.lastCheckedAtMs in 0 until minIntervalMs
            if (fresh && !force) skipped++ else toCheck += check
        }
        return FollowPlan(toCheck, skipped, ids.size)
    }

    /** Nouveaux épisodes depuis la dernière vérification (jamais négatif). */
    fun newEpisodesSince(check: FollowCheck, currentEpisodeCount: Int): Int =
        (currentEpisodeCount - check.lastKnownEpisodeCount).coerceAtLeast(0)
}
