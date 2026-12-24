package dev.endlesssea.app.ui.player.themes

import androidx.compose.runtime.compositionLocalOf

object PlayerToolOrder {
    // §es-090 : ordre et libellés dérivés du registre déclaratif
    // [PlayerToolRegistry] (dockOrder / shortLabel). « Paramètres » et
    // « Épisodes » restent entre « Minuterie » et « Cadrage ».
    val DEFAULT: List<String> = PlayerToolRegistry.dockTools.map { it.id }
    val LABELS: Map<String, String> =
        PlayerToolRegistry.dockTools.associate { it.id to it.shortLabel }

    /**
     * Fusionne un ordre enregistré avec [DEFAULT].
     *
     * L'ancienne version concaténait puis dédoublonnait : tout outil AJOUTÉ par une
     * mise à jour atterrissait donc en fin de barre chez les utilisateurs existants,
     * et jamais à la place prévue. On insère désormais chaque outil manquant juste
     * après le voisin qui le précède dans [DEFAULT], ce qui respecte la position
     * voulue tout en préservant l'ordre personnalisé.
     */
    fun parse(raw: String?): List<String> {
        val saved = raw.orEmpty().split(',').map { it.trim() }.filter { it in DEFAULT }.distinct()
        if (saved.isEmpty()) return DEFAULT
        val result = saved.toMutableList()
        DEFAULT.forEachIndexed { index, id ->
            if (id in result) return@forEachIndexed
            val anchor = (index - 1 downTo 0).asSequence()
                .map { DEFAULT[it] }
                .firstOrNull { it in result }
            val at = if (anchor == null) 0 else result.indexOf(anchor) + 1
            result.add(at, id)
        }
        return result
    }

    fun move(raw: String?, id: String, delta: Int): String {
        val cur = parse(raw).toMutableList()
        val from = cur.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in cur.indices) return parse(raw).joinToString(",")
        val item = cur.removeAt(from)
        cur.add(to, item)
        return cur.joinToString(",")
    }
}

val LocalPlayerToolOrder = compositionLocalOf { PlayerToolOrder.DEFAULT }
