package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/BrowserTabs.kt` — onglets façon Chrome :
 * épinglés d'abord, fermés récemment restaurables, seul l'onglet de devant
 * est chargé, les autres dorment, session restaurée à la réouverture) —
 * **onglets du navigateur intégré**.
 *
 * EndlessSea a un navigateur/renifleur WebView (`downloads/
 * HeadlessStreamSniffer`, captcha) mais pas de modèle d'onglets persistant.
 * Ce module pur gère l'état des onglets (ordre, épinglage, historique de
 * retour par onglet, pile des fermés, sérialisation de session) ; l'UI et
 * les WebView restent à brancher par l'appelant. Les onglets d'un espace
 * privé ne doivent jamais être sérialisés : [encoderSession] prend un
 * drapeau explicite et rend une chaîne vide dans ce cas.
 */
object OngletsNavigateur {

    /** Un onglet : page, titre, historique de retour (dernier en tête). */
    data class Onglet(
        val id: Long,
        val url: String = "",
        val titre: String = "",
        val retour: List<String> = emptyList(),
        val epingle: Boolean = false,
    ) {
        val vierge: Boolean get() = url.isEmpty()
    }

    /** État complet : onglets dans l'ordre, onglet de devant, fermés récents. */
    data class Etat(
        val onglets: List<Onglet> = emptyList(),
        val devantId: Long = 0,
        val fermes: List<Onglet> = emptyList(),
    ) {
        val devant: Onglet? get() = onglets.firstOrNull { it.id == devantId } ?: onglets.lastOrNull()
    }

    const val MAX_FERMES = 10
    const val MAX_RETOUR = 30

    /** Ouvre un onglet (devant), après les épinglés si non épinglé. */
    fun ouvrir(etat: Etat, onglet: Onglet): Etat {
        if (etat.onglets.any { it.id == onglet.id }) return etat.copy(devantId = onglet.id)
        val onglets = if (onglet.epingle) {
            val (epingles, autres) = etat.onglets.partition { it.epingle }
            epingles + onglet + autres
        } else etat.onglets + onglet
        return etat.copy(onglets = onglets, devantId = onglet.id)
    }

    /** Ferme un onglet : il rejoint la pile des fermés, le voisin prend le devant. */
    fun fermer(etat: Etat, id: Long): Etat {
        val index = etat.onglets.indexOfFirst { it.id == id }
        if (index < 0) return etat
        val ferme = etat.onglets[index]
        val restants = etat.onglets.filterNot { it.id == id }
        val devant = if (etat.devantId == id) {
            restants.getOrNull(index.coerceAtMost(restants.lastIndex))?.id ?: 0
        } else etat.devantId
        return etat.copy(
            onglets = restants,
            devantId = devant,
            fermes = (etat.fermes + ferme).takeLast(MAX_FERMES),
        )
    }

    /** Rouvre le dernier onglet fermé (et le retire de la pile). */
    fun rouvrirDernierFerme(etat: Etat): Etat {
        val dernier = etat.fermes.lastOrNull() ?: return etat
        return ouvrir(etat.copy(fermes = etat.fermes.dropLast(1)), dernier)
    }

    /** Épingle/désépingle : les épinglés vivent en tête, dans leur ordre. */
    fun basculerEpingle(etat: Etat, id: Long): Etat {
        val onglet = etat.onglets.firstOrNull { it.id == id } ?: return etat
        val modifie = onglet.copy(epingle = !onglet.epingle)
        val sans = etat.onglets.filterNot { it.id == id }
        val (epingles, autres) = sans.partition { it.epingle }
        val onglets = if (modifie.epingle) epingles + modifie + autres
        else epingles + modifie + autres
        return etat.copy(onglets = onglets)
    }

    /** Navigation dans un onglet : l'URL précédente entre dans l'historique. */
    fun naviguer(etat: Etat, id: Long, url: String, titre: String = ""): Etat {
        return etat.copy(onglets = etat.onglets.map { onglet ->
            if (onglet.id != id) onglet else onglet.copy(
                url = url,
                titre = titre.ifEmpty { onglet.titre },
                retour = if (onglet.url.isNotEmpty() && onglet.url != url) {
                    (listOf(onglet.url) + onglet.retour).take(MAX_RETOUR)
                } else onglet.retour,
            )
        })
    }

    /** Retour arrière dans un onglet ; `null` si aucun historique. */
    fun retourArriere(etat: Etat, id: Long): Etat? {
        val onglet = etat.onglets.firstOrNull { it.id == id } ?: return null
        val precedente = onglet.retour.firstOrNull() ?: return null
        return etat.copy(onglets = etat.onglets.map {
            if (it.id != id) it else it.copy(url = precedente, retour = it.retour.drop(1))
        })
    }

    /**
     * Quels onglets charger à la restauration : seul celui de devant ;
     * les autres dorment jusqu'à sélection (mémoire, réseau, captcha).
     */
    fun aChargerALaRestauration(etat: Etat): Set<Long> =
        setOfNotNull(etat.devant?.id)

    // --- Session -----------------------------------------------------------
    // Une ligne par onglet : id|epingle|url|titre ; première ligne : devant.
    // '|' et retours à la ligne échappés. Jamais pour un espace privé.

    private fun echapper(s: String): String =
        s.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A")

    private fun desechapper(s: String): String =
        s.replace("%0A", "\n").replace("%7C", "|").replace("%25", "%")

    fun encoderSession(etat: Etat, espacePrive: Boolean = false): String {
        if (espacePrive) return ""
        val lignes = mutableListOf(etat.devantId.toString())
        etat.onglets.forEach { o ->
            lignes += listOf(
                o.id.toString(), if (o.epingle) "1" else "0",
                echapper(o.url), echapper(o.titre),
            ).joinToString("|")
        }
        return lignes.joinToString("\n")
    }

    /** Restaure une session ; lignes illisibles ignorées, jamais de plantage. */
    fun decoderSession(brut: String?): Etat {
        val lignes = brut.orEmpty().lines().filter { it.isNotBlank() }
        if (lignes.isEmpty()) return Etat()
        val devantId = lignes.first().toLongOrNull() ?: 0
        val onglets = lignes.drop(1).mapNotNull { ligne ->
            val champs = ligne.split("|")
            if (champs.size != 4) return@mapNotNull null
            val id = champs[0].toLongOrNull() ?: return@mapNotNull null
            Onglet(
                id = id,
                epingle = champs[1] == "1",
                url = desechapper(champs[2]),
                titre = desechapper(champs[3]),
            )
        }.distinctBy { it.id }
        val (epingles, autres) = onglets.partition { it.epingle }
        return Etat(onglets = epingles + autres, devantId = devantId)
    }
}
