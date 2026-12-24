package dev.endlesssea.app.ui.player

import dev.endlesssea.app.ui.config.UiProfileDocument
import dev.endlesssea.app.ui.config.UiProfileTransfer
import dev.endlesssea.app.ui.player.themes.PlayerButtonPresets
import dev.endlesssea.app.ui.player.themes.PlayerToolOrder
import dev.endlesssea.app.ui.player.themes.PlayerToolRegistry
import dev.endlesssea.app.ui.player.themes.ThemeProvider

/**
 * §es-093 / ES-225 tranche 3 — presets lecteur **complets** et exportables.
 *
 * Avant : 4 presets de visibilité seuls. Un preset complet porte thème +
 * masqués + ordre + positions + seekbar + opacité + compact, et s'exporte
 * via le modèle existant (`.esui.json`, [UiProfileTransfer]) : le thème va
 * dans `params.player.theme_id` (le choix `choices.player` ne connaît que
 * cinema/épuré dans le registre d'interface et retomberait en silence —
 * on y met donc le plus proche, et le vrai thème en paramètre, qui
 * survit à l'import). Aucun secret, aucune URI : que des identifiants et
 * des nombres bornés, revalidés à l'import.
 */
data class PlayerHudPreset(
    val name: String,
    val themeId: String,
    val hiddenButtons: Set<String>,
    val toolOrder: List<String>,
    val seekbarAtTop: Boolean = false,
    val toolsAtTop: Boolean = false,
    val hudOpacity: Float = 0.85f,
    val hudCompact: Boolean = false,
    val progressThickness: Int = 6,
    val progressRounded: Boolean = true,
    /**
     * Tranche 14-N : disposition complète en données partageables.
     * Que des identifiants/nombres bornés : aucun secret, aucune URL,
     * aucune clé ne peut entrer dans un profil exporté.
     */
    val dockCompactTools: Boolean = true,
    val subtitleScaleMultiplier: Float = 1f,
    val subtitleBottomOverride: Float = -1f,
    val seekSensitivity: Float = 1f,
    val volumeSensitivity: Float = 1f,
    val brightnessSensitivity: Float = 1f,
) {
    /** Aperçu texte avant application : ce qui va changer, en clair. */
    fun previewLines(): List<String> {
        val p = sanitized()
        return listOf(
            "Habillage : ${p.themeId}",
            "Outils masqués : ${p.hiddenButtons.size}",
            "Ordre du dock : ${p.toolOrder.size} outils",
            "Barre de progression : ${if (p.seekbarAtTop) "en haut" else "en bas"}",
            "Outils : ${if (p.toolsAtTop) "en haut" else "en bas"}",
            "Dock : ${if (p.dockCompactTools) "compact (5 directs)" else "complet"}",
            "Opacité HUD : ${(p.hudOpacity * 100).toInt()} %",
            "Sous-titres : taille ×${trimFloat(p.subtitleScaleMultiplier)}" +
                if (p.subtitleBottomOverride >= 0f) {
                    ", hauteur ${(p.subtitleBottomOverride * 100).toInt()} %"
                } else {
                    ""
                },
            "Gestes : seek ×${trimFloat(p.seekSensitivity)}, " +
                "volume ×${trimFloat(p.volumeSensitivity)}, " +
                "luminosité ×${trimFloat(p.brightnessSensitivity)}",
        )
    }

    private fun trimFloat(v: Float): String =
        if (v == v.toInt().toFloat()) v.toInt().toString()
        else "%.2f".format(java.util.Locale.FRANCE, v).trimEnd('0').trimEnd(',')

    /** Version bornée/assainie : identifiants connus seulement. */
    fun sanitized(): PlayerHudPreset = copy(
        name = name.trim().take(60).ifBlank { "Preset lecteur" },
        themeId = ThemeProvider.migrate(themeId),
        hiddenButtons = hiddenButtons.filter { PlayerToolRegistry.of(it) != null }.toSet(),
        toolOrder = PlayerToolOrder.parse(toolOrder.joinToString(",")),
        hudOpacity = hudOpacity.finiteOr(0.85f).coerceIn(0.25f, 1.0f),
        progressThickness = progressThickness.coerceIn(2, 14),
        subtitleScaleMultiplier = subtitleScaleMultiplier.finiteOr(1f).coerceIn(0.6f, 2.2f),
        subtitleBottomOverride = subtitleBottomOverride.let {
            if (it.isFinite() && it in 0f..0.5f) it else -1f
        },
        seekSensitivity = seekSensitivity.finiteOr(1f).coerceIn(0.25f, 3f),
        volumeSensitivity = volumeSensitivity.finiteOr(1f).coerceIn(0.25f, 3f),
        brightnessSensitivity = brightnessSensitivity.finiteOr(1f).coerceIn(0.25f, 3f),
    )

    private fun Float.finiteOr(fallback: Float): Float =
        if (isFinite()) this else fallback

    fun toDocument(): UiProfileDocument {
        val p = sanitized()
        return UiProfileDocument(
            id = "user:player-preset",
            name = p.name,
            choices = mapOf(
                "player" to if (p.themeId == "epure") "epure" else "cinema",
            ),
            params = mapOf(
                "player" to mapOf(
                    "theme_id" to p.themeId,
                    "hidden_buttons" to p.hiddenButtons.sorted().joinToString(","),
                    "tool_order" to p.toolOrder.joinToString(","),
                    "seekbar_pos" to if (p.seekbarAtTop) "top" else "bottom",
                    "tools_pos" to if (p.toolsAtTop) "top" else "bottom",
                    "hud_opacity" to "%.2f".format(java.util.Locale.US, p.hudOpacity),
                    "hud_compact" to p.hudCompact.toString(),
                    "progress_thickness" to p.progressThickness.toString(),
                    "progress_rounded" to p.progressRounded.toString(),
                    "dock_compact_tools" to p.dockCompactTools.toString(),
                    "sub_scale_mult" to "%.2f".format(
                        java.util.Locale.US, p.subtitleScaleMultiplier,
                    ),
                    "sub_bottom_override" to "%.2f".format(
                        java.util.Locale.US, p.subtitleBottomOverride,
                    ),
                    "sens_seek" to "%.2f".format(java.util.Locale.US, p.seekSensitivity),
                    "sens_volume" to "%.2f".format(java.util.Locale.US, p.volumeSensitivity),
                    "sens_brightness" to "%.2f".format(
                        java.util.Locale.US, p.brightnessSensitivity,
                    ),
                ),
            ),
        )
    }

    /** Export `.esui.json` via le modèle existant. */
    fun exportJson(): String = UiProfileTransfer.export(toDocument(), name)

    companion object {
        /**
         * Import : passe par la validation transactionnelle existante ;
         * rend le preset ou la liste d'erreurs, sans rien appliquer.
         */
        fun importJson(raw: String): Pair<PlayerHudPreset?, List<String>> {
            val preview = UiProfileTransfer.previewImport(raw)
            val doc = preview.candidate
                ?: return null to preview.report.errors.ifEmpty {
                    listOf("fichier illisible")
                }
            val params = doc.params["player"].orEmpty()
            if (params.isEmpty() && doc.choices["player"] == null) {
                return null to listOf("aucun réglage lecteur dans ce fichier")
            }
            val preset = PlayerHudPreset(
                name = doc.name.ifBlank { "Preset importé" },
                themeId = params["theme_id"] ?: doc.choices["player"] ?: "cinema",
                hiddenButtons = params["hidden_buttons"].orEmpty()
                    .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
                toolOrder = PlayerToolOrder.parse(params["tool_order"]),
                seekbarAtTop = params["seekbar_pos"] == "top",
                toolsAtTop = params["tools_pos"] == "top",
                hudOpacity = params["hud_opacity"]?.toFloatOrNull() ?: 0.85f,
                hudCompact = params["hud_compact"] == "true",
                progressThickness = params["progress_thickness"]?.toIntOrNull() ?: 6,
                progressRounded = params["progress_rounded"] != "false",
                dockCompactTools = params["dock_compact_tools"] != "false",
                subtitleScaleMultiplier = params["sub_scale_mult"]?.toFloatOrNull() ?: 1f,
                subtitleBottomOverride = params["sub_bottom_override"]?.toFloatOrNull() ?: -1f,
                seekSensitivity = params["sens_seek"]?.toFloatOrNull() ?: 1f,
                volumeSensitivity = params["sens_volume"]?.toFloatOrNull() ?: 1f,
                brightnessSensitivity = params["sens_brightness"]?.toFloatOrNull() ?: 1f,
            ).sanitized()
            return preset to emptyList()
        }

        /** Presets complets intégrés (un par thème, personnalisation incluse). */
        val BUILT_INS: List<PlayerHudPreset> = listOf(
            PlayerHudPreset(
                name = "Essentiel", themeId = "cinema",
                hiddenButtons = PlayerButtonPresets.ESSENTIEL_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT,
            ),
            PlayerHudPreset(
                name = "Complet", themeId = "cinema",
                hiddenButtons = PlayerButtonPresets.COMPLET_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT,
            ),
            PlayerHudPreset(
                name = "Minimaliste", themeId = "epure",
                hiddenButtons = PlayerButtonPresets.MINIMALISTE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.7f,
                progressThickness = 3, progressRounded = false,
            ),
            PlayerHudPreset(
                name = "Vue pure", themeId = "epure",
                hiddenButtons = PlayerButtonPresets.EPURE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.6f,
                progressThickness = 3, progressRounded = false,
            ),
            PlayerHudPreset(
                name = "Gestes", themeId = "minimal_gestes",
                hiddenButtons = PlayerButtonPresets.EPURE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.55f,
                progressThickness = 3,
            ),
            PlayerHudPreset(
                name = "Pro", themeId = "pro",
                hiddenButtons = PlayerButtonPresets.COMPLET_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudCompact = true,
                progressThickness = 5,
            ),
            PlayerHudPreset(
                name = "Verre", themeId = "liquide_verre",
                hiddenButtons = PlayerButtonPresets.ESSENTIEL_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.9f,
                progressThickness = 6,
            ),
            PlayerHudPreset(
                name = "TV", themeId = "tv_focus",
                hiddenButtons = PlayerButtonPresets.MINIMALISTE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, progressThickness = 8,
            ),
            // Tranche 14-J : presets des nouveaux habillages.
            PlayerHudPreset(
                name = "Cinématique", themeId = "cinematique",
                hiddenButtons = PlayerButtonPresets.ESSENTIEL_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.9f,
                progressThickness = 6,
            ),
            PlayerHudPreset(
                name = "Minimal", themeId = "minimal",
                hiddenButtons = PlayerButtonPresets.EPURE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.65f,
                progressThickness = 3,
            ),
            PlayerHudPreset(
                name = "Gestes seuls", themeId = "gestes",
                hiddenButtons = PlayerButtonPresets.EPURE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.55f,
                progressThickness = 3,
            ),
            // Tranche 14-N : trois dispositions complètes en données.
            PlayerHudPreset(
                name = "Disposition Lecture", themeId = "cinematique",
                hiddenButtons = PlayerButtonPresets.ESSENTIEL_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.9f,
                progressThickness = 6, dockCompactTools = true,
                subtitleScaleMultiplier = 1.1f, subtitleBottomOverride = 0.08f,
                seekSensitivity = 0.9f,
            ),
            PlayerHudPreset(
                name = "Disposition Contrôle", themeId = "pro",
                hiddenButtons = PlayerButtonPresets.COMPLET_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.95f,
                hudCompact = true, progressThickness = 5,
                dockCompactTools = false,
            ),
            PlayerHudPreset(
                name = "Disposition Salon", themeId = "tv_focus",
                hiddenButtons = PlayerButtonPresets.MINIMALISTE_HIDDEN,
                toolOrder = PlayerToolOrder.DEFAULT, hudOpacity = 0.9f,
                progressThickness = 8, dockCompactTools = false,
                subtitleScaleMultiplier = 1.5f, subtitleBottomOverride = 0.12f,
                seekSensitivity = 0.6f, volumeSensitivity = 0.7f,
                brightnessSensitivity = 0.7f,
            ),
        )
    }
}
