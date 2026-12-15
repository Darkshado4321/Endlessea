package dev.endlesssea.app.ui.player.themes

import androidx.compose.runtime.compositionLocalOf

object PlayerToolOrder {
    val DEFAULT = listOf(
        "quality", "subtitles", "subtitle_style", "audio",
        "speed", "framing", "sleep_shortcut", "filters", "orientation", "cast",
        "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "skip_editor", "customize",
    )
    val LABELS = mapOf(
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
