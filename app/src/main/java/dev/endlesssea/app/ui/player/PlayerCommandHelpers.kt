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
            if (sec != null) PlayerScriptAction.Seek(sec) else PlayerScriptAction.Unknown(cmd)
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
    skipSegments.forEach { seg ->
        out += Media3ChapterSegment(
            title = seg.type.label,
            startMs = seg.startMs,
            endMs = seg.endMs,
            categoryLabel = seg.type.name,
        )
    }
    if (introStartSec != null && introEndSec != null && out.none { it.categoryLabel == "INTRO" }) {
        out += Media3ChapterSegment("Intro", introStartSec * 1000L, introEndSec * 1000L, "INTRO")
    }
    if (outroStartSec != null && out.none { it.categoryLabel == "CREDITS" || it.categoryLabel == "OUTRO" }) {
        val dur = durationMs.coerceAtLeast(outroStartSec * 1000L + 90_000L)
        out += Media3ChapterSegment("Outro / Crédits", outroStartSec * 1000L, dur, "OUTRO")
    }
    return out.sortedBy { it.startMs }
}
