package dev.endlesssea.app.ui.player.themes

import androidx.compose.runtime.compositionLocalOf

object PlayerToolOrder {
    // §barre-du-lecteur — « Paramètres » et « Liste des épisodes » vivaient hors de
    // la barre d'outils (respectivement en haut à droite et collés à gauche du
    // dock). Ils sont désormais de vrais outils, intercalés entre « Minuterie » et
    // « Cadrage », donc déplaçables et masquables comme les autres.
    val DEFAULT = listOf(
        "quality", "subtitles", "subtitle_style", "audio",
        "speed", "sleep_shortcut", "more_settings", "playlist", "framing",
        "filters", "orientation", "cast",
        "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "skip_editor", "customize",
    )
    val LABELS = mapOf(
        "more_settings" to "Paramètres du lecteur",
        "playlist" to "Épisodes",
        "quality" to "Qualité",
        "subtitles" to "Sous-titres",
        "subtitle_style" to "Style sous-titres",
        "audio" to "Audio & EQ",
        "speed" to "Vitesse",
        "framing" to "Cadrage / Format",
        "sleep_shortcut" to "Minuterie",
        "filters" to "Image & Upscale",
        "orientation" to "Rotation écran",
        "cast" to "Diffuser (TV)",
        "ab_loop" to "Boucle A–B",
        "bookmark" to "Signet",
        "screenshot" to "Capture",
        "mirror_h" to "Miroir H",
        "flip_v" to "Miroir V",
        "danmaku" to "Danmaku",
        "skip_editor" to "Raccourcis de saut",
        "customize" to "Personnaliser HUD",
    )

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
