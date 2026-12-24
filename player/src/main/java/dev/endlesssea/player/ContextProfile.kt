package dev.endlesssea.player

/**
 * Tranche 14-N — profil lecteur par contexte, fonction inédite.
 *
 * Un contexte (anime sous-titré, film, série, TV, enfant, nuit,
 * données, apprentissage) applique d'un geste un paquet cohérent de
 * réglages déjà existants : vitesse, silences, sensibilités gestuelles,
 * taille/position des sous-titres, plafond de boost, PiP automatique,
 * dock compact. Aperçu avant application côté interface ; aucun
 * réglage n'est appliqué sans que l'utilisatrice le choisisse, et
 * chaque valeur reste modifiable ensuite individuellement.
 */
enum class PlayerContext(val id: String, val label: String, val description: String) {
    ANIME_SUBTITLED(
        "anime_subtitled", "Anime sous-titré",
        "Sous-titres grands et bas, silences entre répliques, gestes précis.",
    ),
    FILM(
        "film", "Film",
        "Vitesse normale, dock compact, PiP automatique, aucun raccourcissement.",
    ),
    SERIES(
        "series", "Série",
        "Enchaînement confortable, silences entre répliques, PiP automatique.",
    ),
    TV(
        "tv", "TV / canapé",
        "Sous-titres très grands, gestes doux, pas de PiP automatique.",
    ),
    CHILD(
        "child", "Enfant",
        "Boost plafonné bas, vitesse normale, gestes doux, dock compact.",
    ),
    NIGHT(
        "night", "Nuit",
        "Boost plafonné, sous-titres doux, silences raccourcis, gestes doux.",
    ),
    DATA_SAVER(
        "data_saver", "Données limitées",
        "Plafond de débit, pas d'effets superflus demandés, PiP coupé.",
    ),
    LEARNING(
        "learning", "Apprentissage",
        "Vitesse réduite, sous-titres grands, aucun silence raccourci.",
    );

    companion object {
        fun of(id: String?): PlayerContext? =
            entries.firstOrNull { it.id == id }
    }
}

/** Paquet de réglages d'un contexte ; null = ne pas toucher. */
data class ContextProfileSettings(
    val speed: Float? = null,
    val skipSilenceMode: SkipSilenceMode? = null,
    val sensitivities: GestureSensitivities? = null,
    val subtitleScaleMultiplier: Float? = null,
    val subtitleBottomFraction: Float? = null,
    val boostCapPercent: Int? = null,
    val pipAutoHome: Boolean? = null,
    val dockCompact: Boolean? = null,
    val dataSaverCapBps: Int? = null,
    val preciseDoubleTapSeek: Boolean? = null,
) {
    /** Aperçu lisible, une ligne par réglage touché. */
    fun previewLines(): List<String> = buildList {
        speed?.let { add("Vitesse ×${LongPressSpeedController.trimSpeed(it)}") }
        skipSilenceMode?.let { add("Silences : ${it.label.lowercase()}") }
        sensitivities?.let {
            add(
                "Gestes : seek ×${trim(it.seek)}, volume ×${trim(it.volume)}, " +
                    "luminosité ×${trim(it.brightness)}",
            )
        }
        subtitleScaleMultiplier?.let { add("Sous-titres : taille ×${trim(it)}") }
        subtitleBottomFraction?.let {
            add("Sous-titres : hauteur ${(it * 100).toInt()} % depuis le bas")
        }
        boostCapPercent?.let { add("Boost volume plafonné à $it %") }
        pipAutoHome?.let {
            add(if (it) "PiP automatique au retour accueil" else "PiP automatique coupé")
        }
        dockCompact?.let { add(if (it) "Dock compact" else "Dock complet") }
        dataSaverCapBps?.let {
            add(
                if (it > 0) {
                    "Débit plafonné à ${"%.1f".format(java.util.Locale.FRANCE, it / 1_000_000.0)} Mb/s"
                } else {
                    "Aucun plafond de débit"
                },
            )
        }
        preciseDoubleTapSeek?.let {
            add(if (it) "Double-appui précis (2 s)" else "Double-appui normal")
        }
    }

    private fun trim(value: Float): String =
        LongPressSpeedController.trimSpeed(value)
}

fun contextProfileSettings(context: PlayerContext): ContextProfileSettings =
    when (context) {
        PlayerContext.ANIME_SUBTITLED -> ContextProfileSettings(
            speed = 1f,
            skipSilenceMode = SkipSilenceMode.CUE_GAPS,
            sensitivities = GestureSensitivities(seek = 0.8f, volume = 1f, brightness = 1f),
            subtitleScaleMultiplier = 1.15f,
            subtitleBottomFraction = 0.08f,
            pipAutoHome = true,
            dockCompact = true,
            preciseDoubleTapSeek = true,
        )
        PlayerContext.FILM -> ContextProfileSettings(
            speed = 1f,
            skipSilenceMode = SkipSilenceMode.OFF,
            sensitivities = GestureSensitivities(),
            subtitleScaleMultiplier = 1f,
            subtitleBottomFraction = 0.10f,
            pipAutoHome = true,
            dockCompact = true,
            preciseDoubleTapSeek = false,
        )
        PlayerContext.SERIES -> ContextProfileSettings(
            speed = 1f,
            skipSilenceMode = SkipSilenceMode.CUE_GAPS,
            subtitleScaleMultiplier = 1.05f,
            pipAutoHome = true,
            dockCompact = true,
        )
        PlayerContext.TV -> ContextProfileSettings(
            speed = 1f,
            skipSilenceMode = SkipSilenceMode.OFF,
            sensitivities = GestureSensitivities(seek = 0.6f, volume = 0.7f, brightness = 0.7f),
            subtitleScaleMultiplier = 1.5f,
            subtitleBottomFraction = 0.12f,
            pipAutoHome = false,
            dockCompact = false,
        )
        PlayerContext.CHILD -> ContextProfileSettings(
            speed = 1f,
            skipSilenceMode = SkipSilenceMode.OFF,
            sensitivities = GestureSensitivities(seek = 0.6f, volume = 0.6f, brightness = 0.8f),
            subtitleScaleMultiplier = 1.2f,
            boostCapPercent = 110,
            pipAutoHome = false,
            dockCompact = true,
        )
        PlayerContext.NIGHT -> ContextProfileSettings(
            speed = 1f,
            skipSilenceMode = SkipSilenceMode.CUE_GAPS,
            sensitivities = GestureSensitivities(seek = 0.8f, volume = 0.7f, brightness = 0.7f),
            subtitleScaleMultiplier = 1.05f,
            boostCapPercent = 130,
            pipAutoHome = false,
            dockCompact = true,
        )
        PlayerContext.DATA_SAVER -> ContextProfileSettings(
            skipSilenceMode = SkipSilenceMode.OFF,
            pipAutoHome = false,
            dockCompact = true,
            dataSaverCapBps = 1_500_000,
        )
        PlayerContext.LEARNING -> ContextProfileSettings(
            speed = 0.85f,
            skipSilenceMode = SkipSilenceMode.OFF,
            sensitivities = GestureSensitivities(seek = 0.7f, volume = 1f, brightness = 1f),
            subtitleScaleMultiplier = 1.3f,
            subtitleBottomFraction = 0.14f,
            preciseDoubleTapSeek = true,
        )
    }
