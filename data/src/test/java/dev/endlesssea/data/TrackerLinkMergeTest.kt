package dev.endlesssea.data

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.backup.CrossSourceBackupMerger
import dev.endlesssea.data.db.TrackerLinkEntity
import org.junit.Test

/**
 * Fusion des liens de suivi lors d'une restauration de sauvegarde.
 *
 * Le défaut corrigé : quand le lien existant pointait vers un service et
 * l'entrant vers un autre, la fusion gardait le service et l'identifiant
 * distant de l'existant tout en y collant la progression de l'autre. Le
 * résultat ne décrivait aucun des deux comptes, et la synchronisation
 * suivante poussait vers AniList un nombre d'épisodes venu de MAL.
 */
class TrackerLinkMergeTest {

    private fun link(
        mediaId: String,
        service: String,
        remoteId: String,
        progress: Int,
        total: Int = 0,
        updatedAt: Long = 0L,
        status: String = "WATCHING",
    ) = TrackerLinkEntity(
        mediaId = mediaId,
        service = service,
        remoteId = remoteId,
        totalEpisodes = total,
        progress = progress,
        status = status,
        updatedAt = updatedAt,
    )

    private fun merge(
        existing: List<TrackerLinkEntity>,
        incoming: List<TrackerLinkEntity>,
    ) = CrossSourceBackupMerger.plan(
        existingMedia = emptyList(),
        existingLibrary = emptyList(),
        existingHistory = emptyList(),
        existingLinks = existing,
        incomingMedia = emptyList(),
        incomingEpisodes = emptyList(),
        incomingLibrary = emptyList(),
        incomingHistory = emptyList(),
        incomingLinks = incoming,
    ).mergedTrackerLinks

    @Test
    fun `deux services differents ne sont plus melanges`() {
        val existant = link("ext:frieren", "anilist", "A-1", progress = 3, updatedAt = 100)
        val entrant = link("ext:frieren", "mal", "M-9", progress = 20, updatedAt = 50)

        val out = merge(listOf(existant), listOf(entrant))

        assertThat(out).hasSize(1)
        val r = out.single()
        // L'ancien code rendait service=anilist, remoteId=A-1, progress=20 :
        // un lien qui ne correspondait a aucun des deux comptes.
        assertThat(r.service).isEqualTo("anilist")
        assertThat(r.remoteId).isEqualTo("A-1")
        assertThat(r.progress).isEqualTo(3)
    }

    @Test
    fun `entre services differents le plus recent gagne en bloc`() {
        val existant = link("ext:frieren", "anilist", "A-1", progress = 3, updatedAt = 100)
        val entrant = link("ext:frieren", "mal", "M-9", progress = 20, updatedAt = 900)

        val r = merge(listOf(existant), listOf(entrant)).single()

        // En bloc : service, identifiant distant et progression viennent
        // tous du meme cote. C'est la coherence qui compte, pas le maximum.
        assertThat(r.service).isEqualTo("mal")
        assertThat(r.remoteId).isEqualTo("M-9")
        assertThat(r.progress).isEqualTo(20)
    }

    @Test
    fun `un meme service fusionne bien la progression la plus avancee`() {
        val existant = link("ext:frieren", "anilist", "A-1", progress = 3, updatedAt = 100)
        val entrant = link("ext:frieren", "anilist", "A-1", progress = 11, updatedAt = 50)

        val r = merge(listOf(existant), listOf(entrant)).single()

        assertThat(r.service).isEqualTo("anilist")
        assertThat(r.progress).isEqualTo(11)
        assertThat(r.updatedAt).isEqualTo(100)
    }

    @Test
    fun `le nom du service est compare sans tenir compte de la casse`() {
        // Les sauvegardes anciennes ecrivaient « AniList », les recentes
        // « anilist ». Les traiter comme deux services ferait perdre la
        // fusion de progression a chaque restauration.
        val existant = link("ext:x", "AniList", "A-1", progress = 3, updatedAt = 100)
        val entrant = link("ext:x", "anilist", "A-1", progress = 9, updatedAt = 50)

        assertThat(merge(listOf(existant), listOf(entrant)).single().progress).isEqualTo(9)
    }

    @Test
    fun `le total d episodes manquant cote existant est desormais repris`() {
        // Defaut secondaire de l'ancien code : il testait
        // `cur.totalEpisodes > 0` tout en comparant au maximum des deux.
        // Un existant sans total ne passait donc jamais a COMPLETED, meme
        // quand l'entrant apportait le total ET la progression complete.
        val existant = link("ext:x", "mal", "M-1", progress = 0, total = 0, updatedAt = 10)
        val entrant = link("ext:x", "mal", "M-1", progress = 12, total = 12, updatedAt = 20)

        val r = merge(listOf(existant), listOf(entrant)).single()

        assertThat(r.totalEpisodes).isEqualTo(12)
        assertThat(r.progress).isEqualTo(12)
        assertThat(r.status).isEqualTo("COMPLETED")
    }

    @Test
    fun `un lien entrant sans equivalent est conserve tel quel`() {
        val entrant = link("ext:neuf", "kitsu", "K-5", progress = 2, updatedAt = 7)
        val r = merge(emptyList(), listOf(entrant)).single()
        assertThat(r.service).isEqualTo("kitsu")
        assertThat(r.remoteId).isEqualTo("K-5")
        assertThat(r.progress).isEqualTo(2)
    }
}
