package dev.endlesssea.app.refplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §chantier F — tests de logique pure, second lot
 * (Kototoro / SkyStream / Sumizuri transposés). Écrits, non lancés
 * dans ce chantier (consigne : sans compilation).
 */
class RefPlus2Test {

    // --- EspacesMedia (Kototoro) -------------------------------------------

    @Test
    fun espacesFiltrentTypesLanguesSources() {
        val espace = EspacesMedia.Espace(
            id = "vf", titre = "Anime VF",
            types = setOf(EspacesMedia.TypeContenu.ANIME),
            langues = setOf("fr"),
            sansAdulte = true,
        )
        val ok = EspacesMedia.Element("1", EspacesMedia.TypeContenu.ANIME, langue = "FR", sourceId = "s1")
        val film = ok.copy(id = "2", type = EspacesMedia.TypeContenu.FILM)
        val vo = ok.copy(id = "3", langue = "ja")
        val adulte = ok.copy(id = "4", adulte = true)
        assertTrue(EspacesMedia.accepte(espace, ok))
        assertFalse(EspacesMedia.accepte(espace, film))
        assertFalse(EspacesMedia.accepte(espace, vo))
        assertFalse(EspacesMedia.accepte(espace, adulte))
        // Espace « Tout » : aucun filtre, sourcesVisibles = null (tout).
        val tout = EspacesMedia.INTEGRES.first()
        assertNull(EspacesMedia.sourcesVisibles(tout, listOf(ok, film)))
        assertEquals(setOf("s1"), EspacesMedia.sourcesVisibles(espace, listOf(ok, film)))
        assertTrue(EspacesMedia.problemes(espace, EspacesMedia.INTEGRES).isEmpty())
        assertTrue(
            EspacesMedia.problemes(
                EspacesMedia.Espace("x", "Vide"), EspacesMedia.INTEGRES,
            ).isNotEmpty(),
        )
        val sessions = mapOf("vf" to "accueil", "integre:tout" to "bibliotheque")
        assertEquals(sessions, EspacesMedia.decoderSessions(EspacesMedia.encoderSessions(sessions)))
    }

    // --- RechercheUniverselle (SkyStream) ----------------------------------

    @Test
    fun pliageEtPertinence() {
        assertEquals("grey's anatomy", RechercheUniverselle.plier("Grey’s  Anatomy"))
        assertEquals("pokemon", RechercheUniverselle.plier("Pokémon"))
        assertEquals("strasse", RechercheUniverselle.plier("Straße"))
        assertEquals("wall e", RechercheUniverselle.plier("WALL·E"))
        assertTrue(
            RechercheUniverselle.pertinence("Pokémon Horizons", "pokemon") >
                RechercheUniverselle.pertinence("Mon pokémon à moi", "pokemon"),
        )
        assertEquals(0, RechercheUniverselle.pertinence("Autre titre", "pokemon"))
    }

    @Test
    fun ordreLancementEtSections() {
        val sources = listOf(
            RechercheUniverselle.SourceRecherche("iptv", "IPTV", direct = true),
            RechercheUniverselle.SourceRecherche("a", "Alpha", echecsRecents = 2),
            RechercheUniverselle.SourceRecherche("b", "Beta"),
            RechercheUniverselle.SourceRecherche("c", "Gamma", controleBotEnAttente = true),
        )
        assertEquals(
            listOf("b", "a", "c", "iptv"),
            RechercheUniverselle.ordreLancement(sources).map { it.id },
        )
        assertEquals(8, RechercheUniverselle.concurrence(16, mobile = true))
        assertEquals(4, RechercheUniverselle.concurrence(2, mobile = true))
        assertEquals(32, RechercheUniverselle.concurrence(4, mobile = false))

        val resultats = listOf(
            RechercheUniverselle.Resultat("1", "Pokémon Horizons", "b", 2023),
            RechercheUniverselle.Resultat("2", "Pokemon Horizons", "a", 2023),
            RechercheUniverselle.Resultat("3", "Sans rapport", "b", 2020),
        )
        val sections = RechercheUniverselle.sectionner(resultats, listOf("b", "a"), "pokémon")
        assertEquals(listOf("b", "a"), sections.map { it.sourceId })
        assertEquals(1, RechercheUniverselle.groupesDoublons(resultats).size)
        assertEquals(
            listOf("a"),
            RechercheUniverselle.aRelancerApresControle(mapOf("a" to "Site.Example", "b" to "autre.example"), "site.example"),
        )
    }

    // --- ControleBotPartage (SkyStream) ------------------------------------

    @Test
    fun triageEtPartageControleBot() {
        assertEquals(
            ControleBotPartage.Controle.TURNSTILE,
            ControleBotPartage.typeCaptcha("0x4AAAAAAA"),
        )
        assertEquals(
            ControleBotPartage.Controle.HCAPTCHA,
            ControleBotPartage.typeCaptcha("123e4567-e89b-12d3-a456-426614174000"),
        )
        assertEquals(
            ControleBotPartage.Controle.RECAPTCHA,
            ControleBotPartage.typeCaptcha("6L" + "a".repeat(38)),
        )
        assertNull(ControleBotPartage.typeCaptcha("nimporte"))
        assertEquals(
            ControleBotPartage.Controle.CLOUDFLARE,
            ControleBotPartage.trierDepuisPage("<title>Just a moment...</title>"),
        )
        assertEquals(
            ControleBotPartage.Strategie.ATTENDRE,
            ControleBotPartage.strategie(ControleBotPartage.Controle.ANUBIS, utilisateurAttend = false),
        )
        assertEquals(
            ControleBotPartage.Strategie.ECHOUER_DISCRET,
            ControleBotPartage.strategie(ControleBotPartage.Controle.HCAPTCHA, utilisateurAttend = false),
        )

        assertEquals("site.example", ControleBotPartage.hoteDe("https://www.Site.Example:8443/page?x=1"))
        var registre = ControleBotPartage.Registre()
        registre = registre.enregistrer("https://site.example/a", maintenantMs = 0, agentUtilisateur = "UA1")
        // Partagée entre sources du même hôte, liée à l'UA, expirée ensuite.
        assertTrue(registre.pour("https://site.example/b", 1_000, "UA1") != null)
        assertNull(registre.pour("https://site.example/b", 1_000, "UA2"))
        assertNull(registre.pour("https://site.example/b", ControleBotPartage.DUREE_DEFAUT_MS + 1, "UA1"))
        assertTrue(registre.purger(ControleBotPartage.DUREE_DEFAUT_MS + 1).resolutions.isEmpty())
    }

    // --- GardeSync (Sumizuri) ----------------------------------------------

    @Test
    fun gardeGrosChangement() {
        val locale = (1..100).map { "t$it" }.toSet()
        // Retrait de 30/100 : bloqué, noms montrés.
        val gros = GardeSync.grosChangement(locale, locale.take(70).toSet(), noms = mapOf("t71" to "Titre 71"))
        assertTrue(gros != null)
        assertEquals(30, gros!!.titresRetires)
        assertEquals(8, gros.noms.size)
        // Retrait de 2 : passe.
        assertNull(GardeSync.grosChangement(locale, locale.take(98).toSet()))
        // Petite bibliothèque : jamais bloqué.
        assertNull(GardeSync.grosChangement(setOf("a", "b"), emptySet()))
        // Épisodes dé-vus en masse : bloqué.
        val devus = GardeSync.grosChangement(
            locale, locale,
            vusLocaux = mapOf("t1" to 600),
            vusFusionnes = mapOf("t1" to 0),
        )
        assertTrue(devus != null && devus.episodesDevus == 600)
    }

    @Test
    fun reglagesAppareilJamaisSync() {
        assertTrue(GardeSync.estReglageAppareil("theme.palette"))
        assertTrue(GardeSync.estReglageAppareil("sync.server"))
        assertTrue(GardeSync.estReglageAppareil("security.lock"))
        assertFalse(GardeSync.estReglageAppareil("library.sort"))
        val filtres = GardeSync.filtrerPourSync(mapOf("theme.x" to 1, "library.sort" to 2))
        assertEquals(mapOf("library.sort" to 2), filtres)
    }

    // --- SauvegardeConteneur (Sumizuri) ------------------------------------

    @Test
    fun conteneurSauvegarde() {
        // Ni mot de passe ni compression : pas d'en-tête, JSON lisible actuel.
        assertEquals(
            0,
            SauvegardeConteneur.entete(
                SauvegardeConteneur.Emballage(SauvegardeConteneur.Compression.AUCUNE),
            ).size,
        )
        val sel = ByteArray(SauvegardeConteneur.TAILLE_SEL) { it.toByte() }
        val nonce = ByteArray(SauvegardeConteneur.TAILLE_NONCE) { (it * 3).toByte() }
        val entete = SauvegardeConteneur.entete(
            SauvegardeConteneur.Emballage(SauvegardeConteneur.Compression.PETITE, motDePasse = true),
            sel, nonce,
        )
        assertTrue(SauvegardeConteneur.estEmballee(entete))
        assertEquals(true, SauvegardeConteneur.demandeMotDePasse(entete))
        assertEquals(
            SauvegardeConteneur.Emballage(SauvegardeConteneur.Compression.PETITE, motDePasse = true),
            SauvegardeConteneur.lireEmballage(entete),
        )
        // Ancien format / autre fichier : null, on ne demande rien.
        assertNull(SauvegardeConteneur.demandeMotDePasse("{\"json\":true}".encodeToByteArray()))
        assertFalse(SauvegardeConteneur.estEmballee(ByteArray(0)))

        // Nonces de morceaux tous distincts.
        val nonces = (0L..5L).map { SauvegardeConteneur.nonceMorceau(nonce, it).toList() }
        assertEquals(6, nonces.distinct().size)
        assertEquals(3L, SauvegardeConteneur.nombreMorceaux(2L * SauvegardeConteneur.TAILLE_MORCEAU + 1))
        assertEquals(
            "endlesssea_backup_2026-12-23_213005.esbackup",
            SauvegardeConteneur.nomFichier(2026, 12, 23, 21, 30, 5),
        )
        assertEquals(
            listOf("a", "b"),
            SauvegardeConteneur.copiesASupprimer(listOf("a", "b", "c", "d", "e"), garder = 3),
        )
    }

    // --- ZonesTactiles (Sumizuri) ------------------------------------------

    @Test
    fun zonesEtGrandEcran() {
        assertEquals(ZonesTactiles.Zone(1, 0), ZonesTactiles.zonePour(0.1f, 0.5f))
        assertEquals(ZonesTactiles.Zone(0, 2), ZonesTactiles.zonePour(0.9f, 0.1f))
        assertEquals(ZonesTactiles.Zone(1, 1), ZonesTactiles.zonePour(0.5f, 0.5f))
        val grille = ZonesTactiles.grille(ZonesTactiles.Prereglage.STANDARD)
        assertEquals(ZonesTactiles.Action.RECULER, ZonesTactiles.actionPour(0.1f, 0.5f, grille))
        assertEquals(ZonesTactiles.Action.AVANCER, ZonesTactiles.actionPour(0.9f, 0.5f, grille))
        assertEquals(
            ZonesTactiles.Action.AUCUNE,
            ZonesTactiles.actionPour(0.1f, 0.1f, ZonesTactiles.grille(ZonesTactiles.Prereglage.MINIMAL)),
        )
        // Géométrie bornée.
        assertEquals(0.45f, ZonesTactiles.Geometrie(bandeX = 0.9f).bornee().bandeX)
        assertTrue(ZonesTactiles.uneRangee(900, paysage = false))
        assertTrue(ZonesTactiles.uneRangee(740, paysage = true))
        assertFalse(ZonesTactiles.uneRangee(400, paysage = false))
        assertEquals("avancer", ZonesTactiles.voisinFocus("lecture_pause", 1))
        assertEquals("episode_precedent", ZonesTactiles.voisinFocus("episode_precedent", -1))
    }
}
