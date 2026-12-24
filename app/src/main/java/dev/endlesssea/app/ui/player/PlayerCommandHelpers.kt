package dev.endlesssea.app.ui.player

import dev.endlesssea.app.skip.SkipSegment
import dev.endlesssea.player.Media3ChapterSegment

internal sealed interface PlayerScriptAction {
    data class Seek(val deltaSeconds: Int) : PlayerScriptAction
    data class Speed(val factor: Float) : PlayerScriptAction
    data object ToggleAbLoop : PlayerScriptAction
    data object StepForward : PlayerScriptAction
    data object StepBackward : PlayerScriptAction
    data object TogglePause : PlayerScriptAction
    data object ToggleStats : PlayerScriptAction
    data class Unknown(val raw: String) : PlayerScriptAction
}

internal fun parsePlayerScriptCommand(cmd: String): PlayerScriptAction {
    val normalized = cmd.trim().lowercase()
    return when {
        normalized.startsWith("seek ") -> {
            val sec = normalized.removePrefix("seek ").trim().toIntOrNull()
            // Borné : un seek absurde ne doit pas déborder en millisecondes.
            if (sec != null) PlayerScriptAction.Seek(sec.coerceIn(-86_400, 86_400))
            else PlayerScriptAction.Unknown(cmd)
        }
        normalized.startsWith("speed ") -> {
            val spd = normalized.removePrefix("speed ").trim().toFloatOrNull()
            if (spd != null) PlayerScriptAction.Speed(spd) else PlayerScriptAction.Unknown(cmd)
        }
        normalized == "ab-loop" -> PlayerScriptAction.ToggleAbLoop
        normalized == "frame-step" -> PlayerScriptAction.StepForward
        normalized == "frame-back-step" -> PlayerScriptAction.StepBackward
        normalized == "cycle-pause" -> PlayerScriptAction.TogglePause
        normalized == "stats" -> PlayerScriptAction.ToggleStats
        else -> PlayerScriptAction.Unknown(cmd)
    }
}

internal fun buildMedia3Chapters(
    skipSegments: List<SkipSegment>,
    introStartSec: Int?,
    introEndSec: Int?,
    outroStartSec: Int?,
    durationMs: Long,
): List<Media3ChapterSegment> {
    val out = mutableListOf<Media3ChapterSegment>()
    // Segments assainis : fin après début, bornés à la durée connue —
    // un chapitre au-delà de la fin faussait la barre de progression.
    fun addChapter(title: String, startMs: Long, endMs: Long, category: String) {
        val start = startMs.coerceAtLeast(0L)
        var end = endMs.coerceAtLeast(start)
        if (durationMs > 0L) {
            if (start >= durationMs) return
            end = end.coerceAtMost(durationMs)
        }
        if (end <= start) return
        out += Media3ChapterSegment(title, start, end, category)
    }
    skipSegments.forEach { seg ->
        addChapter(seg.type.label, seg.startMs, seg.endMs, seg.type.name)
    }
    if (introStartSec != null && introEndSec != null && out.none { it.categoryLabel == "INTRO" }) {
        addChapter("Intro", introStartSec * 1000L, introEndSec * 1000L, "INTRO")
    }
    if (outroStartSec != null && out.none { it.categoryLabel == "CREDITS" || it.categoryLabel == "OUTRO" }) {
        val end = if (durationMs > 0L) durationMs else outroStartSec * 1000L + 90_000L
        addChapter("Outro / Crédits", outroStartSec * 1000L, end, "OUTRO")
    }
    return out.sortedBy { it.startMs }
}
