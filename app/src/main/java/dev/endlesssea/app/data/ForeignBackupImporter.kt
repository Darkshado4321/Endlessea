package dev.endlesssea.app.data

import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.backup.ForeignBackupImport
import dev.endlesssea.data.backup.ForeignImportMerger
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §p6-backup (ES-143) — exécution de l'import tiers dans le profil actif,
 * après aperçu ([ForeignBackupImport.parse]) et confirmation explicite.
 *
 * Fusion sans perte, jamais d'écrasement silencieux :
 *  - titre déjà présent (même clé normalisée) : l'entrée de bibliothèque
 *    existante est conservée, favori = OU, statut = le plus riche,
 *    progression = max (via le lien de suivi local) ;
 *  - titre absent : fiche créée sous l'extension fictive `import` (aucune
 *    source ajoutée : la fiche attend que l'utilisateur la rattache à une
 *    de ses sources, par exemple via « Changer de source »), entrée de
 *    bibliothèque dans le profil actif ;
 *  - la progression importée est portée par un lien LocalList
 *    (`service = LOCAL`) : visible, modifiable, jamais poussée vers un
 *    service distant. Un lien existant vers un autre service n'est jamais
 *    remplacé ; sa progression n'est relevée que si elle est inférieure.
 */
@Singleton
class ForeignBackupImporter @Inject constructor(
    private val db: EsDatabase,
    private val prefs: AppPrefs,
) {

    data class Report(
        val created: Int,
        val merged: Int,
        val mangaIgnored: Int,
        val unreadable: Int,
        val internalDuplicates: Int,
        val formatLabel: String,
    )

    /** Aperçu sans écriture, doublons contre la bibliothèque du profil actif inclus. */
    suspend fun preview(raw: String): Pair<ForeignBackupImport.Preview, ForeignImportMerger.Plan> =
        withContext(Dispatchers.IO) {
            val preview = ForeignBackupImport.parse(raw)
            val profileId = prefs.activeProfileId.value
            val libraryIds = db.libraryDao().all(profileId).map { it.mediaId }.toSet()
            val existingKeys = db.mediaDao().all()
                .filter { it.id in libraryIds }
                .map { ForeignBackupImport.titleKey(it.customTitle ?: it.title) }
                .toSet()
            preview to ForeignImportMerger.plan(preview.entries, existingKeys)
        }

    suspend fun import(raw: String): Report = withContext(Dispatchers.IO) {
        val (preview, _) = preview(raw)
        val profileId = prefs.activeProfileId.value
        val allMedia = db.mediaDao().all()
        val byTitleKey = allMedia.groupBy {
            ForeignBackupImport.titleKey(it.customTitle ?: it.title)
        }
        val libraryByMedia = db.libraryDao().all(profileId).associateBy { it.mediaId }
        var created = 0
        var merged = 0

        preview.entries.forEach { entry ->
            val key = ForeignBackupImport.titleKey(entry.title)
            // Préférer une fiche déjà en bibliothèque, sinon n'importe quelle
            // fiche locale du même titre, sinon en créer une « import ».
            val candidates = byTitleKey[key].orEmpty()
            val existingMedia = candidates.firstOrNull { it.id in libraryByMedia }
                ?: candidates.firstOrNull()
            val media = existingMedia ?: MediaEntity(
                id = "import:" + FileNames.normalizedKey(entry.title)
                    .replace(' ', '-').take(120).ifBlank { key.hashCode().toString() },
                extensionId = "import",
                type = entry.type,
                title = entry.title,
                titleKey = FileNames.normalizedKey(entry.title),
                posterUrl = entry.posterUrl,
                year = entry.year,
                rating = entry.score?.takeIf { it in 0.0..10.0 },
                episodeCount = entry.totalEpisodes,
            ).also {
                db.mediaDao().upsertAll(listOf(it))
                created++
            }
            if (existingMedia != null) merged++

            val existingLibrary = libraryByMedia[media.id]
            db.libraryDao().upsert(
                LibraryEntity(
                    mediaId = media.id,
                    category = existingLibrary?.category ?: entry.type,
                    favorite = (existingLibrary?.favorite ?: false) || entry.favorite,
                    addedAt = existingLibrary?.addedAt ?: System.currentTimeMillis(),
                    customGenresJson = existingLibrary?.customGenresJson,
                    sortOverride = existingLibrary?.sortOverride,
                    status = ForeignBackupImport.richerStatus(
                        existingLibrary?.status ?: "NONE",
                        entry.status,
                    ).let { if (it == "NONE") entry.status else it },
                    profileId = profileId,
                ),
            )

            if (entry.progress > 0 || entry.status != "PLANNING") {
                val existingLink = db.trackerDao().link(media.id)
                when {
                    existingLink == null -> db.trackerDao().upsertLink(
                        TrackerLinkEntity(
                            mediaId = media.id,
                            service = "LOCAL",
                            remoteId = media.id,
                            title = entry.title,
                            totalEpisodes = entry.totalEpisodes ?: 0,
                            progress = entry.progress,
                            status = entry.status,
                            pendingSync = false,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    entry.progress > existingLink.progress -> db.trackerDao().upsertLink(
                        existingLink.copy(
                            progress = entry.progress,
                            status = ForeignBackupImport.richerStatus(
                                existingLink.status,
                                entry.status,
                            ),
                            totalEpisodes = maxOf(
                                existingLink.totalEpisodes,
                                entry.totalEpisodes ?: 0,
                            ),
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    else -> Unit // progression locale supérieure : conservée
                }
            }
        }

        Report(
            created = created,
            merged = merged,
            mangaIgnored = preview.mangaIgnored,
            unreadable = preview.unreadable,
            internalDuplicates = preview.internalDuplicates,
            formatLabel = preview.format.label,
        )
    }
}
