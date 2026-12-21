package dev.endlesssea.app.captcha

/**
 * §captcha — liste des sites mis en sourdine pour les vérifications anti-robot.
 *
 * `CaptchaPolicy` traite déjà `sourceMuted` comme la règle qui l'emporte sur
 * toutes les autres, et `CaptchaCoordinator` expose un champ `mutedSources`
 * qu'il consulte à chaque défi. Mais **rien ne l'alimentait jamais** : le
 * champ restait vide pour toute la durée de vie du processus. La règle la
 * plus prioritaire de la politique était donc inatteignable, et un
 * utilisateur excédé par un site qui réclame sans cesse une vérification
 * n'avait aucun moyen de le faire taire.
 *
 * Ce fichier ne contient que la logique de comparaison, sans Android, pour
 * qu'elle soit vérifiable par des tests ordinaires.
 */
object CaptchaMuteList {

    /**
     * Ramène une saisie quelconque à un hôte comparable, ou null.
     *
     * L'utilisateur tape ce qu'il a sous les yeux : parfois un hôte nu,
     * souvent l'URL complète copiée depuis la barre d'adresse, parfois avec
     * le `www.`. Stocker ces formes telles quelles donnerait une liste où
     * « site.com » et « https://www.site.com/page » seraient deux entrées
     * distinctes, dont une seule fonctionnerait.
     */
    fun normalizeHost(raw: String?): String? {
        var s = raw?.trim()?.lowercase().orEmpty()
        if (s.isEmpty()) return null
        // Partie après le schéma, s'il y en a un.
        if (s.contains("://")) s = s.substringAfter("://")
        // Les identifiants « user:mot@hote » ne font pas partie de l'hôte.
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfterLast('@').substringBefore(':')
        s = s.trim().trim('.')
        if (s.isEmpty()) return null
        // Un hôte sans point n'en est pas un : c'est une phrase tapée par
        // erreur. L'accepter remplirait la liste d'entrées mortes que
        // l'utilisateur croirait actives.
        if (!s.contains('.')) return null
        if (s.any { it.isWhitespace() }) return null
        return s.removePrefix("www.").takeIf { it.isNotEmpty() && it.contains('.') }
    }

    /**
     * Vrai si [host] est couvert par la liste [muted].
     *
     * La comparaison accepte les sous-domaines, mais **sur une frontière de
     * point**. Mettre « site.com » en sourdine doit couvrir
     * « cdn.site.com », parce que c'est le même site du point de vue de
     * l'utilisateur et que les défis viennent souvent d'un sous-domaine
     * technique qu'il n'a jamais vu. En revanche une comparaison par simple
     * suffixe couvrirait « monsite.com » — un autre site — et ferait taire
     * silencieusement une source que l'utilisateur voulait garder.
     */
    fun isMuted(host: String?, muted: Set<String>): Boolean {
        if (muted.isEmpty()) return false
        val h = normalizeHost(host) ?: return false
        return muted.any { entry ->
            val e = normalizeHost(entry) ?: return@any false
            h == e || h.endsWith(".$e")
        }
    }

    /** Ajoute une saisie à la liste ; rend la liste inchangée si elle est illisible. */
    fun add(muted: Set<String>, raw: String?): Set<String> {
        val host = normalizeHost(raw) ?: return muted
        return (muted + host).toSortedSet().toSet()
    }

    /** Retire une entrée, quelle que soit la forme sous laquelle elle est donnée. */
    fun remove(muted: Set<String>, raw: String?): Set<String> {
        val host = normalizeHost(raw) ?: return muted
        return muted.filter { normalizeHost(it) != host }.toSortedSet().toSet()
    }

    /** Liste rangée, pour un affichage stable d'un passage à l'autre. */
    fun sorted(muted: Set<String>): List<String> =
        muted.mapNotNull { normalizeHost(it) }.distinct().sorted()
}
