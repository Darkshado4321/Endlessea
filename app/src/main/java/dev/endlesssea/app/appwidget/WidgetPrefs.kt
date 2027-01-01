package dev.endlesssea.app.appwidget

import android.content.Context
import android.graphics.Color

/**
 * §tranche15-E — préférences des widgets, réglées dans les Paramètres
 * et appliquées par les fournisseurs RemoteViews. Avant : fond sombre
 * figé, 4 lignes fixes quelle que soit la taille, un seul clic pour
 * tout le widget, aucune indication de fraîcheur.
 */
object WidgetPrefs {

    enum class Theme { DARK, LIGHT, TRANSPARENT }

    data class Settings(
        val theme: Theme = Theme.DARK,
        val maxRows: Int = 4,
        val showUpdatedAt: Boolean = true,
    ) {
        fun sanitize(): Settings = copy(maxRows = maxRows.coerceIn(2, 6))
    }

    private const val FILE = "sys15_widgets"

    fun read(context: Context): Settings {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return Settings(
            theme = runCatching {
                Theme.valueOf(p.getString("theme", Theme.DARK.name) ?: Theme.DARK.name)
            }.getOrDefault(Theme.DARK),
            maxRows = p.getInt("max_rows", 4),
            showUpdatedAt = p.getBoolean("show_updated_at", true),
        ).sanitize()
    }

    fun write(context: Context, settings: Settings) {
        val s = settings.sanitize()
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("theme", s.theme.name)
            .putInt("max_rows", s.maxRows)
            .putBoolean("show_updated_at", s.showUpdatedAt)
            .apply()
    }

    /** Couleurs du thème choisi (fond, titre, texte secondaire). */
    fun colors(theme: Theme): Triple<Int, Int, Int> = when (theme) {
        Theme.DARK -> Triple(
            Color.argb(0xE6, 0x12, 0x1A, 0x24), Color.WHITE,
            Color.rgb(0xB8, 0xC4, 0xD4),
        )
        Theme.LIGHT -> Triple(
            Color.argb(0xF2, 0xF4, 0xF7, 0xFA), Color.rgb(0x12, 0x1A, 0x24),
            Color.rgb(0x4A, 0x5A, 0x6A),
        )
        Theme.TRANSPARENT -> Triple(
            Color.argb(0x66, 0x12, 0x1A, 0x24), Color.WHITE,
            Color.rgb(0xD4, 0xDE, 0xEA),
        )
    }

    /**
     * Lignes tenant dans la hauteur réelle du widget, bornées par le
     * réglage : un petit widget ne tronque plus, un grand ne reste
     * plus à moitié vide.
     */
    fun rowsForHeight(heightDp: Int, maxRows: Int): Int {
        val byHeight = when {
            heightDp <= 0 -> 4
            heightDp < 110 -> 2
            heightDp < 150 -> 3
            heightDp < 200 -> 4
            heightDp < 260 -> 5
            else -> 6
        }
        return minOf(byHeight, maxRows.coerceIn(2, 6))
    }

    /** Libellé de fraîcheur, vide si l'instantané est récent (< 1 h). */
    fun staleLabel(updatedAtMs: Long, nowMs: Long): String {
        if (updatedAtMs <= 0L) return ""
        val ageMin = (nowMs - updatedAtMs) / 60_000L
        return when {
            ageMin < 60 -> ""
            ageMin < 24 * 60 -> "Mis à jour il y a ${ageMin / 60} h"
            else -> "Mis à jour il y a ${ageMin / (24 * 60)} j"
        }
    }
}
