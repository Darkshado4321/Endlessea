package dev.endlesssea.app.refplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §chantier F — tests de logique pure des modules `refplus`
 * (Shiru / StreamLah / Mangayomi Forked transposés). Écrits, non lancés
 * dans ce chantier (consigne : sans compilation).
 */
class RefPlusTest {

    // --- SubDubSuivi (Shiru) ----------------------------------------------

    @Test
    fun prefererDubMasqueEnAttenteDuDub() {
        val etat = SubDubSuivi.EtatSerie(episodesSub = 10, episodesDub = 8, enCours = true)
        // Progression au niveau du dub : masqué en mode dub, visible sinon.
        assertFalse(SubDubSuivi.visibleDansContinuer(etat, 8, prefererDub = true, maintenantMs = 0))
        assertTrue(SubDubSuivi.visibleDansContinuer(etat, 8, prefererDub = false, maintenantMs = 0))
        // Il reste du dub à voir : visible.
        assertTrue(SubDubSuivi.visibleDansContinuer(etat, 7, prefererDub = true, maintenantMs = 0))
    }

    @Test
    fun prefererDubRepliSubSansDub() {
        val etat = SubDubSuivi.EtatSerie(episodesSub = 5, episodesDub = 0, enCours = true)
        assertTrue(SubDubSuivi.visibleDansContinuer(etat, 3, prefererDub = true, maintenantMs = 0))
        assertEquals("Pas de dub connu", SubDubSuivi.libelleRetard(etat))
    }

    @Test
    fun notificationsSubDub() {
        val avant = SubDubSuivi.EtatSerie(episodesSub = 10, episodesDub = 8)
        val nouveauSub = avant.copy(episodesSub = 11)
        val nouveauDub = avant.copy(episodesDub = 9)
        assertEquals(
            SubDubSuivi.Notification.AUCUNE,
            SubDubSuivi.notificationPour(avant, nouveauSub, prefererDub = true),
        )
        assertEquals(
            SubDubSuivi.Notification.DUB,
            SubDubSuivi.notificationPour(avant, nouveauDub, prefererDub = true),
        )
        assertEquals(
            SubDubSuivi.Notification.SUB,
            SubDubSuivi.notificationPour(avant, nouveauSub, prefererDub = false),
        )
        assertEquals(SubDubSuivi.EtiquetteAudio.DUAL, SubDubSuivi.etiquette(avant))
        assertEquals(2, avant.retardDub)
    }

    // --- SectionsPersonnalisees (Shiru) ------------------------------------

    @Test
    fun sectionGenresTagsExclusions() {
        val section = SectionsPersonnalisees.Section(
            titre = "Isekai Comedy",
            genres = listOf("Comedy"),
            tags = listOf("Isekai"),
            genresExclus = listOf("Horror"),
        )
        val ok = SectionsPersonnalisees.Candidat("1", "Titre", genres = listOf("comedy", "fantasy"), tags = listOf("isekai"))
        val sansTag = ok.copy(id = "2", tags = emptyList())
        val exclu = ok.copy(id = "3", genres = listOf("comedy", "horror"))
        assertTrue(SectionsPersonnalisees.correspond(section, ok))
        assertFalse(SectionsPersonnalisees.correspond(section, sansTag))
        assertFalse(SectionsPersonnalisees.correspond(section, exclu))
        assertTrue(SectionsPersonnalisees.problemes(section).isEmpty())
        assertTrue(
            SectionsPersonnalisees.problemes(
                section.copy(genresExclus = listOf("Comedy")),
            ).isNotEmpty(),
        )
    }

    @Test
    fun sectionCodecAllerRetour() {
        val section = SectionsPersonnalisees.Section(
            titre = "Romance | douce, vraiment",
            genres = listOf("Romance"),
            tags = listOf("École"),
            requete = "love",
            tri = SectionsPersonnalisees.Tri.NOTE,
            active = false,
        )
        val decodee = SectionsPersonnalisees.decoder(SectionsPersonnalisees.encoder(section))
        assertEquals(SectionsPersonnalisees.normaliser(section), decodee)
        assertNull(SectionsPersonnalisees.decoder("ligne|invalide"))
        val toutes = SectionsPersonnalisees.decoderToutes(
            SectionsPersonnalisees.encoderToutes(listOf(section)) + "\npoubelle",
        )
        assertEquals(1, toutes.size)
    }

    // --- SuitesManquees (Shiru) --------------------------------------------

    @Test
    fun suitesEtHistoiresManquees() {
        val titres = listOf(
            SuitesManquees.Titre(
                "a", "Saison 1", SuitesManquees.Statut.TERMINE,
                relations = listOf(
                    SuitesManquees.Relation.SUITE to "b",
                    SuitesManquees.Relation.SPIN_OFF to "c",
                    SuitesManquees.Relation.PERSONNAGE to "d",
                ),
                popularite = 100,
            ),
            SuitesManquees.Titre("b", "Saison 2"),
            SuitesManquees.Titre("c", "Spin-off", SuitesManquees.Statut.PREVU),
            SuitesManquees.Titre("d", "Cross-over"),
        )
        val suites = SuitesManquees.propositions(titres, suites = true)
        assertEquals(listOf("b"), suites.map { it.id })
        assertTrue(suites.first().explication.contains("Saison 1"))
        // Spin-off déjà prévu, personnage ignoré : aucune histoire manquée.
        assertTrue(SuitesManquees.propositions(titres, suites = false).isEmpty())
    }

    // --- SuggestionsExpliquees (StreamLah) ---------------------------------

    @Test
    fun suggestionsParGraines() {
        val graines = listOf(
            SuggestionsExpliquees.Graine("g1", "Alpha", poids = 2.2, recommande = listOf("x", "y"), termine = true),
            SuggestionsExpliquees.Graine("g2", "Beta", poids = 2.0, recommande = listOf("x")),
        )
        val candidats = listOf(
            SuggestionsExpliquees.Candidat("x", "Xénia", votes = 100),
            SuggestionsExpliquees.Candidat("y", "Yuki"),
            SuggestionsExpliquees.Candidat("g1", "Alpha"),
        )
        val suggestions = SuggestionsExpliquees.classer(graines, candidats)
        assertEquals("x", suggestions.first().candidat.id)
        assertEquals(2, suggestions.first().raisons.size)
        assertTrue(suggestions.first().explication.startsWith("Parce que vous avez terminé"))
        // Refusé explicitement : jamais proposé.
        val sansX = SuggestionsExpliquees.classer(graines, candidats, pasInteresse = setOf("x"))
        assertTrue(sansX.none { it.candidat.id == "x" })
    }

    // --- ListesPersonnelles (StreamLah) ------------------------------------

    @Test
    fun listeOrdreEtObjectif() {
        var liste = ListesPersonnelles.ListePerso("l", "Famille", titres = listOf("a", "b", "c"))
        liste = ListesPersonnelles.deplacerDansOrdre(liste, "c", -2)
        assertEquals(listOf("c", "a", "b"), ListesPersonnelles.ordreASuivre(liste))
        liste = ListesPersonnelles.retirer(liste, "a")
        assertEquals(listOf("c", "b"), ListesPersonnelles.ordreASuivre(liste))

        // 2026-12-21 est un lundi (epoch-day vérifié par lundiDe lui-même).
        val lundi = ListesPersonnelles.lundiDe(20_800)
        assertEquals(lundi, ListesPersonnelles.lundiDe(lundi + 6))
        var objectif = ListesPersonnelles.ObjectifHebdo(parSemaine = 7)
        objectif = ListesPersonnelles.enregistrerVisionnage(objectif, "a", lundi)
        assertEquals(0, ListesPersonnelles.retard(objectif, lundi))
        assertEquals(2, ListesPersonnelles.retard(objectif, lundi + 2))
        // Semaine suivante : compteur reparti.
        objectif = ListesPersonnelles.enregistrerVisionnage(objectif, "b", lundi + 7)
        assertEquals(listOf("b"), objectif.vusCetteSemaine)
    }

    // --- CodeApparence (StreamLah) -----------------------------------------

    @Test
    fun codeApparenceAllerRetourEtControle() {
        val apparence = CodeApparence.Apparence(
            theme = 3, palette = 17, accent = 9, cartes = 12,
            lecteur = 5, verre = true, animations = false,
        )
        val code = CodeApparence.encoder(apparence)
        assertEquals(apparence, CodeApparence.decoder(code))
        assertEquals(apparence, CodeApparence.decoder(code.lowercase().replace("-", " ")))
        // Un caractère changé casse le contrôle (ou la version) : refusé.
        val casse = code.dropLast(1) + if (code.last() == '2') '3' else '2'
        assertNull(CodeApparence.decoder(casse))
        assertNull(CodeApparence.decoder("ES-XXXX-XXXX-X"))
        assertEquals(CodeApparence.Apparence(), CodeApparence.decoder(CodeApparence.encoder(CodeApparence.Apparence())))
    }

    // --- FusionTroisVoies (StreamLah) --------------------------------------

    @Test
    fun fusionListeTroisVoies() {
        val base = listOf("a" to 1, "b" to 2, "c" to 3)
        val mienne = listOf("a" to 1, "b" to 20, "d" to 4) // b modifié, c supprimé, d ajouté
        val leur = listOf("a" to 10, "b" to 2, "c" to 30, "e" to 5) // a et c modifiés, e ajouté
        val fusion = FusionTroisVoies.fusionnerListe(base, mienne, leur, cle = { it.first })
        val parCle = fusion.toMap()
        assertEquals(10, parCle["a"]) // leur modification gardée
        assertEquals(20, parCle["b"]) // ma modification gardée
        assertEquals(30, parCle["c"]) // supprimé chez moi mais modifié chez eux : gardé
        assertEquals(4, parCle["d"])
        assertEquals(5, parCle["e"])
        assertTrue(FusionTroisVoies.fusionnerAvecConflit(1, 2, 3).conflit)
        assertFalse(FusionTroisVoies.fusionnerAvecConflit(1, 1, 3).conflit)
    }

    // --- TelechargementAvance (Mangayomi Forked) ---------------------------

    @Test
    fun downloadAheadEtSuppression() {
        val episodes = listOf(
            TelechargementAvance.Episode("e1", vu = true, telecharge = true),
            TelechargementAvance.Episode("e2", telecharge = true),
            TelechargementAvance.Episode("e3"),
            TelechargementAvance.Episode("e4", enFile = true),
            TelechargementAvance.Episode("e5"),
        )
        assertEquals(
            listOf("e3", "e5"),
            TelechargementAvance.aTelechargerDavance(episodes, "e2", 2).map { it.id },
        )
        // Courant en streaming : rien d'avance.
        assertTrue(TelechargementAvance.aTelechargerDavance(episodes, "e3", 2).isEmpty())
        // Marge 1 : supprimer e1 après e2 ; marqué = protégé.
        assertEquals("e1", TelechargementAvance.aSupprimerApresVisionnage(episodes, "e2", 1)?.id)
        val marques = episodes.map { if (it.id == "e1") it.copy(marque = true) else it }
        assertNull(TelechargementAvance.aSupprimerApresVisionnage(marques, "e2", 1))
    }

    @Test
    fun retryAfterEtBackoff() {
        assertEquals(30_000L, TelechargementAvance.analyserRetryAfter("30", 0))
        // Wed, 21 Oct 2015 07:28:00 GMT = 1445412480000
        assertEquals(
            60_000L,
            TelechargementAvance.analyserRetryAfter(
                "Wed, 21 Oct 2015 07:28:00 GMT", 1445412480000 - 60_000,
            ),
        )
        assertNull(TelechargementAvance.limitationDebit(404, "30", 0))
        val limitation = TelechargementAvance.limitationDebit(429, "10", 0)
        assertEquals(10_000L, TelechargementAvance.delaiReessaiMs(1, limitation))
        assertNull(TelechargementAvance.delaiReessaiMs(7, limitation))
        assertNull(TelechargementAvance.delaiReessaiMs(4, null))
    }

    // --- TrackerLocal (Mangayomi Forked) -----------------------------------

    @Test
    fun trackerLocalTransitions() {
        var entree = TrackerLocal.Entree("t", totalEpisodes = 12)
        entree = TrackerLocal.episodeVu(entree, maintenantMs = 100)
        assertEquals(TrackerLocal.Statut.EN_COURS, entree.statut)
        assertEquals(100L, entree.debutMs)
        entree = TrackerLocal.mettreAJour(entree, progression = 12, note = 11.0, maintenantMs = 200)
        assertEquals(TrackerLocal.Statut.TERMINE, entree.statut)
        assertEquals(200L, entree.finMs)
        assertEquals(10.0, entree.note, 0.0)
        assertEquals("12 / 12", TrackerLocal.libelleProgression(entree))
        // Rouvrir retire la date de fin.
        entree = TrackerLocal.mettreAJour(
            entree, statut = TrackerLocal.Statut.REVISIONNAGE, progression = 3, maintenantMs = 300,
        )
        assertNull(entree.finMs)
    }

    // --- RecuperationFlux / FiltresFlux (StreamLah) ------------------------

    @Test
    fun porteeEtDecisionFlux() {
        assertEquals(
            RecuperationFlux.Portee.PAGE_WEB,
            RecuperationFlux.classer(200, "text/html; charset=utf-8"),
        )
        assertEquals(RecuperationFlux.Portee.JOIGNABLE, RecuperationFlux.classer(206, "video/mp4"))
        assertEquals(RecuperationFlux.Portee.DISPARU, RecuperationFlux.classer(404, null))
        assertEquals(
            RecuperationFlux.Decision.ATTENDRE,
            RecuperationFlux.decisionDemarrage(false, autrePret = true, 100, 100),
        )
        assertEquals(
            RecuperationFlux.Decision.DEMARRER_AUTRE,
            RecuperationFlux.decisionDemarrage(false, autrePret = true, 3_000, 3_000),
        )
        assertEquals(
            RecuperationFlux.Decision.DEMARRER_PREFERE,
            RecuperationFlux.decisionDemarrage(true, autrePret = true, 0, 0),
        )
    }

    @Test
    fun filtresEtChoixFlux() {
        val flux = listOf(
            FiltresFlux.Flux("1", "A", hauteur = 2160, tailleOctets = 8_000_000_000, immediat = false),
            FiltresFlux.Flux("2", "A", hauteur = 1080, tailleOctets = 1_500_000_000, reussitesHote = 9, echecsHote = 1),
            FiltresFlux.Flux("3", "B", hauteur = 720, tailleOctets = 700_000_000),
        )
        assertEquals(listOf("A" to 2, "B" to 1), FiltresFlux.compteursParFournisseur(flux))
        assertEquals(1080, FiltresFlux.plafondQualite(0, appareilFaible = false))
        assertEquals(720, FiltresFlux.plafondQualite(0, appareilFaible = true))
        // Automatique : sous plafond 1080, immédiat, hôte fiable.
        assertEquals("2", FiltresFlux.choixAutomatique(flux)?.id)
        val filtres = FiltresFlux.appliquer(flux, FiltresFlux.Filtres(fournisseurs = setOf("B")))
        assertEquals(listOf("3"), filtres.map { it.id })
    }

    // --- OngletsNavigateur (StreamLah) -------------------------------------

    @Test
    fun ongletsEpinglesFermesSession() {
        var etat = OngletsNavigateur.Etat()
        etat = OngletsNavigateur.ouvrir(etat, OngletsNavigateur.Onglet(1, "https://a.example"))
        etat = OngletsNavigateur.ouvrir(etat, OngletsNavigateur.Onglet(2, "https://b.example"))
        etat = OngletsNavigateur.basculerEpingle(etat, 2)
        assertEquals(listOf(2L, 1L), etat.onglets.map { it.id })
        etat = OngletsNavigateur.naviguer(etat, 1, "https://a.example/page")
        etat = OngletsNavigateur.retourArriere(etat, 1)!!
        assertEquals("https://a.example", etat.onglets.first { it.id == 1L }.url)
        etat = OngletsNavigateur.fermer(etat, 1)
        etat = OngletsNavigateur.rouvrirDernierFerme(etat)
        assertEquals(1L, etat.devant?.id)
        val session = OngletsNavigateur.encoderSession(etat)
        assertEquals(etat.onglets.map { it.id }, OngletsNavigateur.decoderSession(session).onglets.map { it.id })
        assertEquals("", OngletsNavigateur.encoderSession(etat, espacePrive = true))
        assertEquals(setOf(1L), OngletsNavigateur.aChargerALaRestauration(etat))
    }

    // --- SousTitresDoubles / ArtworkUrl / PartySync ------------------------

    @Test
    fun doubleSousTitrageEtAlignement() {
        val pistes = listOf(
            SousTitresDoubles.Piste("fr", "fr"),
            SousTitresDoubles.Piste("ja-embarque", "ja", externe = false),
            SousTitresDoubles.Piste("ja", "ja"),
            SousTitresDoubles.Piste("en-force", "en", force = true),
        )
        val paire = SousTitresDoubles.choisirPaire(pistes, listOf("fr", "ja"), secondaireActive = true)
        assertEquals("fr", paire.principal?.id)
        assertEquals("ja", paire.secondaire?.id) // externe, pas l'embarquée
        val disposition = SousTitresDoubles.disposition(secondairePresent = true)
        assertTrue(disposition.principalBasFraction > (disposition.secondaireBasFraction ?: 0f))

        val alignement = SousTitresDoubles.aligner(listOf(0L to 1_000L, 600_000L to 601_600L))
        assertEquals(1_000L, alignement.corriger(0))
        assertEquals(601_600L, alignement.corriger(600_000))
    }

    @Test
    fun artworkUrls() {
        assertEquals(
            "https://img.example/a.jpg@w=1080",
            ArtworkUrl.reduireTropGrande("https://img.example/a.jpg@w=3840"),
        )
        assertNull(ArtworkUrl.reduireTropGrande("https://img.example/a.jpg@w=720"))
        assertEquals(
            "https://img.example/cover.jpg",
            ArtworkUrl.remonterMiniature("https://img.example/cover-175x238.jpg"),
        )
        assertNull(ArtworkUrl.remonterMiniature("https://img.example/cover-800x1000.jpg"))
        assertEquals(2, ArtworkUrl.urlsAEssayer("https://img.example/cover-175x238.jpg").size)
        assertEquals(1, ArtworkUrl.urlsAEssayer("https://img.example/cover.jpg").size)
    }

    @Test
    fun partyCodeEtDerive() {
        assertEquals("K7QF2A", PartySync.extraireCode("https://exemple/party/k7q-f2a"))
        assertEquals("K7QF2A", PartySync.extraireCode(" K7Q F2A "))
        assertNull(PartySync.extraireCode("K7QF2")) // trop court
        assertNull(PartySync.extraireCode("K7QF2O")) // O ambigu refusé
        assertEquals("K7Q F2A", PartySync.codeLisible("K7QF2A"))

        val hote = PartySync.EtatHote(positionMs = 60_000, enLecture = true, emisMs = 1_000)
        // Invité 200 ms derrière : toléré. 1,5 s derrière : vitesse. 10 s : saut.
        assertEquals(
            PartySync.Correction.Aucune,
            PartySync.correction(hote, 60_800, inviteEnLecture = true, maintenantMs = 2_000),
        )
        assertTrue(
            PartySync.correction(hote, 59_500, inviteEnLecture = true, maintenantMs = 2_000)
                is PartySync.Correction.Vitesse,
        )
        assertTrue(
            PartySync.correction(hote, 51_000, inviteEnLecture = true, maintenantMs = 2_000)
                is PartySync.Correction.Saut,
        )
        val pause = hote.copy(enLecture = false)
        assertTrue(
            PartySync.correction(pause, 60_000, inviteEnLecture = true, maintenantMs = 2_000)
                is PartySync.Correction.Lecture,
        )
    }
}
