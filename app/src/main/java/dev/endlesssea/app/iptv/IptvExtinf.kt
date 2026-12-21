package dev.endlesssea.app.iptv

/**
 * Lecture du nom de chaîne dans une ligne `#EXTINF`.
 *
 * Le format est : `#EXTINF:<durée> <attributs>,<nom>`. Le nom est tout ce
 * qui suit la **première** virgule située en dehors des guillemets.
 *
 * L'ancien code prenait `substringAfterLast(',')`, c'est-à-dire ce qui suit
 * la **dernière** virgule. Les noms de chaînes en contiennent très souvent :
 *
 * ```
 * #EXTINF:-1 tvg-id="fr24",France 24, HD      -> donnait « HD »
 * #EXTINF:-1 group-title="Sport",RMC Sport 1, FR  -> donnait « FR »
 * ```
 *
 * Le défaut est silencieux : la chaîne apparaît bien dans la liste, sous un
 * nom tronqué. L'utilisateur conclut que sa source est mal faite.
 */
fun extinfName(line: String): String {
    var inQuotes = false
    var cut = -1
    for ((i, c) in line.withIndex()) {
        when {
            c == '"' -> inQuotes = !inQuotes
            // Une virgule entre guillemets appartient à une valeur
            // d'attribut, par exemple group-title="Films, VF". La prendre
            // pour le séparateur couperait au milieu des attributs.
            c == ',' && !inQuotes -> { cut = i; }
        }
        if (cut >= 0) break
    }
    if (cut < 0) return "Chaîne"
    return line.substring(cut + 1).trim().ifBlank { "Chaîne" }
}
