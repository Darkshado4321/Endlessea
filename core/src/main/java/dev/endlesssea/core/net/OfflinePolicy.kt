package dev.endlesssea.core.net

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * §chantier-M — fonctionnement sans streaming/réseau.
 *
 * Politique unique, pure et testable, qui décide ce que l'application a le
 * droit de tenter selon l'état réseau, au lieu que chaque écran réinvente
 * son garde-fou (ou l'oublie : tendances AniList, enrichissements de fiche,
 * synchronisation de dépôts et vérification de mise à jour partaient sans
 * condition, y compris en hors-ligne strict).
 *
 * Trois états seulement :
 * - [ONLINE]: réseau présent, hors-ligne strict inactif ;
 * - [NO_NETWORK]: aucun réseau actif (mode avion, pas de couverture…) ;
 * - [STRICT_OFFLINE]: l'utilisateur a activé le hors-ligne strict
 *   (ES-117) — seuls les hôtes locaux/LAN restent joignables, voir
 *   [StrictOffline].
 *
 * Règles :
 * - un appel **automatique** vers un service public (mise à jour,
 *   tendances, enrichissement, santé des sources, alertes, sync de
 *   dépôts) ne part que [ONLINE]: jamais imposé, jamais en échec
 *   bruyant hors ligne ;
 * - un catalogue de source ne part pas sans réseau du tout ([NO_NETWORK]
 *   rend aussi le LAN injoignable) ; en [STRICT_OFFLINE] il peut partir,
 *   l'intercepteur OkHttp refuse vite les hôtes publics et laisse passer
 *   un serveur domestique ;
 * - une action **manuelle** explicite (synchroniser, tester un serveur,
 *   ouvrir un article) reste tentée sauf si l'hôte visé est bloqué par le
 *   hors-ligne strict : l'utilisateur qui tape doit recevoir une réponse,
 *   pas un silence — mais jamais un spinner sans fin ni un message
 *   cryptique ([humanMessage]).
 */
enum class NetworkAvailability {
    ONLINE,
    NO_NETWORK,
    STRICT_OFFLINE,
    ;

    /** Appel automatique vers un hôte public : seulement en ligne. */
    val allowsAutomaticPublicCall: Boolean get() = this == ONLINE

    /** Catalogue d'extension : inutile sans aucun réseau (LAN compris). */
    val allowsCatalogCall: Boolean get() = this != NO_NETWORK

    /** Message court, actionnable, pour les états vides hors ligne. */
    fun emptyStateMessage(): String = when (this) {
        ONLINE -> ""
        NO_NETWORK ->
            "Aucune connexion réseau. Votre bibliothèque, vos téléchargements, " +
                "votre historique et vos fichiers locaux restent disponibles."
        STRICT_OFFLINE ->
            "Mode hors-ligne strict actif : seuls vos contenus locaux et votre " +
                "réseau domestique sont utilisés."
    }
}

object OfflinePolicy {

    fun decide(strictOffline: Boolean, hasNetwork: Boolean): NetworkAvailability = when {
        strictOffline -> NetworkAvailability.STRICT_OFFLINE
        !hasNetwork -> NetworkAvailability.NO_NETWORK
        else -> NetworkAvailability.ONLINE
    }

    /**
     * Vrai si une URL http(s) doit être refusée tout de suite, sans DNS ni
     * connexion : hors-ligne strict et hôte non local, ou URL illisible.
     * Les URL non http(s) (fichier, content://, magnet…) ne sont pas du
     * ressort de cette politique et rendent `false`.
     */
    fun blocksUrl(strictOffline: Boolean, url: String?): Boolean {
        if (!strictOffline || url.isNullOrBlank()) return false
        val clean = url.trim()
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val host = runCatching { java.net.URI(clean).host }.getOrNull()
        return StrictOffline.blocks(strictOffline = true, host = host)
    }

    /**
     * Un lien vidéo/sous-titre est-il lisible dans cet état réseau ?
     * Le flux lu par mpv ne passe pas par OkHttp : sans ce garde-fou, un
     * flux distant partait en hors-ligne strict (limite connue ES-117) ou
     * tournait jusqu'au timeout sans réseau. Fichier local, `content://`
     * et hôte domestique (strict seulement) restent lisibles.
     */
    fun isPlayableUrl(availability: NetworkAvailability, url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return false
        val isHttp = clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
        return when (availability) {
            NetworkAvailability.ONLINE -> true
            NetworkAvailability.STRICT_OFFLINE -> !blocksUrl(strictOffline = true, clean)
            NetworkAvailability.NO_NETWORK -> !isHttp
        }
    }

    /** Message de refus explicite, identique partout (jamais d'URL complète). */
    fun blockedMessage(url: String?): String {
        val host = url?.let { runCatching { java.net.URI(it.trim()).host }.getOrNull() }
        return if (host.isNullOrBlank()) {
            "Mode hors-ligne strict : requête réseau bloquée"
        } else {
            "Mode hors-ligne strict : requête bloquée vers $host"
        }
    }

    /**
     * Traduit un échec réseau en phrase claire et actionnable. Ne renvoie
     * jamais un nom de classe Java ni une URL (les messages d'exception
     * OkHttp contiennent souvent l'adresse complète, jetons compris).
     */
    fun humanMessage(error: Throwable?): String {
        if (error == null) return "Connexion impossible. Réessayez ou continuez hors ligne."
        val raw = error.message.orEmpty()
        return when {
            raw.contains("hors-ligne strict", ignoreCase = true) ->
                "Mode hors-ligne strict actif : cette source n'est pas interrogée. " +
                    "Vos contenus locaux restent disponibles."
            error is UnknownHostException ->
                "Aucune connexion réseau ou adresse introuvable. " +
                    "Vos contenus locaux restent disponibles."
            error is SocketTimeoutException || raw.contains("timeout", ignoreCase = true) ->
                "La source ne répond pas (délai dépassé). Réessayez plus tard " +
                    "ou continuez avec vos contenus locaux."
            error is ConnectException ->
                "Connexion refusée par la source. Réessayez plus tard " +
                    "ou continuez avec vos contenus locaux."
            error is SSLException ->
                "Connexion sécurisée impossible avec cette source."
            error is IOException ->
                "Connexion impossible. Vérifiez le réseau ou continuez hors ligne."
            else -> "Source indisponible pour le moment. Vos contenus locaux restent disponibles."
        }
    }

    /**
     * Variante pour les écrans qui ne conservent que le message : même
     * traduction, sans jamais réafficher un message technique brut
     * (adresse, nom de classe, code interne).
     */
    fun humanMessage(rawMessage: String?): String {
        val raw = rawMessage.orEmpty().trim()
        if (raw.isEmpty()) return humanMessage(null as Throwable?)
        val lower = raw.lowercase()
        return when {
            "hors-ligne strict" in lower -> humanMessage(IOException(raw))
            "unable to resolve host" in lower || "unknownhost" in lower ||
                "no address associated" in lower ->
                humanMessage(UnknownHostException())
            "timeout" in lower || "timed out" in lower ->
                humanMessage(SocketTimeoutException())
            "failed to connect" in lower || "connection refused" in lower ->
                humanMessage(ConnectException())
            "ssl" in lower || "certificate" in lower -> humanMessage(SSLException(raw))
            // Message déjà rédigé pour l'utilisateur (français, sans URL ni
            // nom de classe) : le conserver tel quel.
            !raw.contains("http://") && !raw.contains("https://") &&
                !raw.contains("Exception") && !raw.contains("java.") &&
                raw.any { it.isLetter() } -> raw
            else -> humanMessage(IOException(raw))
        }
    }
}
