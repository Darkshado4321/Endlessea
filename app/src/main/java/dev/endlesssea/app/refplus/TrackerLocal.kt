package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence Forked, code lu :
 * `packages/la référence-core/lib/services/trackers/local_tracker.dart` —
 * tracker gardé sur l'appareil, statut/progression/note/dates, aucun compte,
 * rien envoyé ; désactivation qui conserve les données) — **tracker local**.
 *
 * EndlessSea a de nombreux trackers en ligne (`tracking/`) ; il manque le
 * tracker « sans compte » qui siège à côté d'eux dans la fiche de suivi,
 * pour les titres qu'on ne veut pas publier ou sans service. Ici la logique
 * pure : transitions de statut, horodatage début/fin, note bornée, total
 * d'épisodes inconnu géré proprement.
 */
object TrackerLocal {

    enum class Statut { PREVU, EN_COURS, EN_PAUSE, TERMINE, ABANDONNE, REVISIONNAGE }

    /**
     * Une entrée de suivi local. [totalEpisodes] 0 = inconnu (série en cours
     * de diffusion ou métadonnées incomplètes).
     */
    data class Entree(
        val titreId: String,
        val statut: Statut = Statut.PREVU,
        val progression: Int = 0,
        val totalEpisodes: Int = 0,
        /** Note sur 10, 0 = non noté. */
        val note: Double = 0.0,
        val debutMs: Long? = null,
        val finMs: Long? = null,
        val majMs: Long = 0,
    )

    /**
     * Applique une mise à jour et horodate : début posé au premier passage en
     * cours/révisionnage, fin posée au passage en terminé (et retirée si on
     * rouvre), progression bornée au total connu, note bornée 0..10.
     * Atteindre le total connu en cours bascule en terminé — sauf
     * révisionnage, où l'on peut refaire le tour.
     */
    fun mettreAJour(
        entree: Entree,
        statut: Statut = entree.statut,
        progression: Int = entree.progression,
        totalEpisodes: Int = entree.totalEpisodes,
        note: Double = entree.note,
        maintenantMs: Long,
    ): Entree {
        val total = totalEpisodes.coerceAtLeast(0)
        var prog = progression.coerceAtLeast(0)
        if (total > 0) prog = prog.coerceAtMost(total)
        var st = statut
        if (st == Statut.EN_COURS && total > 0 && prog >= total) st = Statut.TERMINE
        if (st == Statut.TERMINE && total > 0) prog = total
        val debut = entree.debutMs ?: if (st == Statut.EN_COURS || st == Statut.REVISIONNAGE || st == Statut.TERMINE) maintenantMs else null
        val fin = when {
            st == Statut.TERMINE -> entree.finMs ?: maintenantMs
            else -> null
        }
        return entree.copy(
            statut = st,
            progression = prog,
            totalEpisodes = total,
            note = note.coerceIn(0.0, 10.0),
            debutMs = debut,
            finMs = fin,
            majMs = maintenantMs,
        )
    }

    /** Marque un épisode de plus vu (démarre le suivi si besoin). */
    fun episodeVu(entree: Entree, maintenantMs: Long): Entree {
        val statut = when (entree.statut) {
            Statut.PREVU, Statut.EN_PAUSE, Statut.ABANDONNE -> Statut.EN_COURS
            else -> entree.statut
        }
        return mettreAJour(
            entree,
            statut = statut,
            progression = entree.progression + 1,
            maintenantMs = maintenantMs,
        )
    }

    /** Fraction terminée 0..1, `null` si le total est inconnu. */
    fun fraction(entree: Entree): Double? =
        if (entree.totalEpisodes <= 0) null
        else (entree.progression.toDouble() / entree.totalEpisodes).coerceIn(0.0, 1.0)

    /** Libellé de progression : « 7 / 12 », « 7 ép. » si total inconnu. */
    fun libelleProgression(entree: Entree): String =
        if (entree.totalEpisodes > 0) "${entree.progression} / ${entree.totalEpisodes}"
        else "${entree.progression} ép."

    /**
     * Résumé pour statistiques locales : comptes par statut, note moyenne des
     * titres notés, épisodes vus au total. Aucune donnée ne quitte l'appareil.
     */
    data class Resume(
        val parStatut: Map<Statut, Int>,
        val noteMoyenne: Double?,
        val episodesVus: Int,
        val titresNotes: Int,
    )

    fun resume(entrees: List<Entree>): Resume {
        val notees = entrees.filter { it.note > 0.0 }
        return Resume(
            parStatut = Statut.entries.associateWith { s -> entrees.count { it.statut == s } },
            noteMoyenne = if (notees.isEmpty()) null else notees.sumOf { it.note } / notees.size,
            episodesVus = entrees.sumOf { it.progression },
            titresNotes = notees.size,
        )
    }
}
