package dev.endlesssea.app.ui.player.themes

import androidx.compose.runtime.compositionLocalOf

object PlayerToolOrder {
    val DEFAULT = listOf(
        "playlist", "filters", "quality", "subtitles", "audio",
        "speed", "cast", "orientation", "back", "forward",
        "ab_loop", "bookmark", "screenshot", "mirror_h", "flip_v",
        "danmaku", "skip_editor", "customize",
    )
    val LABELS = mapOf(
        "playlist" to "Liste",
        "filters" to "Filtres",
        "quality" to "Qualité",
        "subtitles" to "Sous-titres",
        "audio" to "Audio",
        "speed" to "Vitesse",
        "cast" to "Diffuser (TV)",
        "orientation" to "Orientation",
        "back" to "Reculer",
        "forward" to "Avancer",
        "ab_loop" to "Boucle A–B",
        "bookmark" to "Signet",
        "screenshot" to "Capture",
        "mirror_h" to "Miroir H",
        "flip_v" to "Miroir V",
        "danmaku" to "Danmaku",
        "skip_editor" to "Sauts perso",
        "customize" to "Personnaliser HUD",
    )

    fun parse(raw: String?): List<String> {
        val known = raw.orEmpty().split(',').map { it.trim() }.filter { it in DEFAULT }
        return (known + DEFAULT).distinct()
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
