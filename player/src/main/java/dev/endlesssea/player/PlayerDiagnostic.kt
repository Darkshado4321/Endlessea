package dev.endlesssea.player

/**
 * Tranche 14-N — diagnostic lecteur en langage simple, fonction inédite.
 *
 * « Pourquoi ça rame ? Pourquoi c'est flou ? » : lit l'état vivant du
 * lecteur (décodeur, tampon, débit, HDR source/sortie, effets GPU,
 * cadence écran, images perdues) et rend des constats classés, chacun
 * avec une action corrective en un appui quand elle existe. Aucune
 * référence étudiée ne le fait en langage clair ; aucune donnée ne
 * sort de l'appareil.
 */
enum class DiagnosticAction {
    NONE,
    /** Plafonner le débit adaptatif. */
    CAP_BITRATE,
    /** Réactiver le débit adaptatif. */
    ENABLE_ABR,
    /** Passer en décodeur matériel. */
    USE_HARDWARE_DECODER,
    /** Passer en décodeur logiciel système. */
    USE_SOFTWARE_DECODER,
    /** Couper les effets GPU (shaders/agrandissement). */
    DISABLE_GPU_EFFECTS,
    /** Accorder la cadence d'affichage à la vidéo. */
    MATCH_REFRESH_RATE,
    /** Changer de source/qualité (dialogue qualité). */
    OPEN_QUALITY,
}

enum class DiagnosticSeverity { INFO, WARNING, PROBLEM }

data class DiagnosticFinding(
    val severity: DiagnosticSeverity,
    val title: String,
    val explanation: String,
    val action: DiagnosticAction = DiagnosticAction.NONE,
    val actionLabel: String = "",
)

data class DiagnosticInput(
    val width: Int = 0,
    val height: Int = 0,
    val bitrateBps: Int = 0,
    val bandwidthEstimateBps: Long = 0L,
    val bufferedAheadMs: Long = 0L,
    val droppedFrames: Int = 0,
    val playbackStateBuffering: Boolean = false,
    val decoderName: String = "",
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val hdrSource: String = "SDR",
    val gpuEffectsActive: Boolean = false,
    val upscaleHeight: Int = 0,
    val frameRate: Float = 0f,
    val displayRefreshHz: Float = 0f,
    val adaptiveBitrateEnabled: Boolean = true,
    val dataSaverCapBps: Int = 0,
    val speed: Float = 1f,
    val thermalThrottling: Boolean = false,
    val engineFallbackNotice: String = "",
    val displayWidthPx: Int = 0,
)

/**
 * Constats triés : problèmes d'abord. Une lecture saine rend un seul
 * constat rassurant plutôt qu'une liste vide muette.
 */
fun diagnosePlayback(input: DiagnosticInput): List<DiagnosticFinding> {
    val findings = mutableListOf<DiagnosticFinding>()
    val kind = classifyDecoderName(input.decoderName)
    val pixels = input.width.toLong() * input.height.toLong()
    val is4k = pixels >= 3840L * 2160L / 2
    val hdr = input.hdrSource != "SDR" && input.hdrSource.isNotBlank()

    // --- Pourquoi ça rame -------------------------------------------------
    if (input.playbackStateBuffering && input.bufferedAheadMs < 2_000L) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.PROBLEM,
            "Le tampon est presque vide",
            "La vidéo attend le réseau : seulement " +
                "${input.bufferedAheadMs / 1000} s d'avance. " +
                if (input.bandwidthEstimateBps > 0 && input.bitrateBps > 0 &&
                    input.bandwidthEstimateBps < input.bitrateBps
                ) {
                    "Le débit estimé (${mbps(input.bandwidthEstimateBps)}) est " +
                        "sous le débit de la vidéo (${mbps(input.bitrateBps.toLong())})."
                } else {
                    "La source ou la connexion est lente en ce moment."
                },
            DiagnosticAction.CAP_BITRATE,
            "Plafonner le débit",
        )
    } else if (input.bufferedAheadMs in 1..4_999L && input.bitrateBps > 0) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "Tampon court",
            "Moins de 5 s d'avance : la moindre baisse de réseau se verra. " +
                "Plafonner le débit stabilise souvent la lecture.",
            DiagnosticAction.CAP_BITRATE,
            "Plafonner le débit",
        )
    }
    if (!input.adaptiveBitrateEnabled && input.bufferedAheadMs < 5_000L) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "Débit adaptatif coupé",
            "La qualité ne baisse pas toute seule quand le réseau faiblit : " +
                "c'est une cause classique d'arrêts répétés.",
            DiagnosticAction.ENABLE_ABR,
            "Réactiver l'adaptatif",
        )
    }
    if (input.droppedFrames >= 120) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.PROBLEM,
            "Beaucoup d'images perdues (${input.droppedFrames})",
            when {
                kind == DecoderKind.SOFTWARE ->
                    "Le décodeur logiciel (${input.decoderName}) peine sur " +
                        "cette source. Le matériel est fait pour cela."
                input.gpuEffectsActive ->
                    "Les effets GPU (agrandissement/shaders) coûtent plus " +
                        "que ce que l'appareil peut fournir à cette résolution."
                else ->
                    "L'appareil n'arrive pas à décoder et afficher au rythme " +
                        "de la vidéo."
            },
            when {
                kind == DecoderKind.SOFTWARE -> DiagnosticAction.USE_HARDWARE_DECODER
                input.gpuEffectsActive -> DiagnosticAction.DISABLE_GPU_EFFECTS
                else -> DiagnosticAction.OPEN_QUALITY
            },
            when {
                kind == DecoderKind.SOFTWARE -> "Passer en matériel"
                input.gpuEffectsActive -> "Couper les effets GPU"
                else -> "Baisser la qualité"
            },
        )
    } else if (input.droppedFrames in 30..119) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "Quelques images perdues (${input.droppedFrames})",
            "Micro-saccades possibles, surtout dans les panoramiques.",
        )
    }
    if (kind == DecoderKind.SOFTWARE && (is4k || hdr)) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "Décodage logiciel sur source lourde",
            "4K/HDR en logiciel : chauffe et saccades probables. " +
                "Le décodeur matériel est recommandé ici.",
            DiagnosticAction.USE_HARDWARE_DECODER,
            "Passer en matériel",
        )
    }
    if (input.thermalThrottling) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "L'appareil chauffe",
            "Le système réduit la puissance pour protéger l'appareil : " +
                "baisser la qualité ou couper les effets GPU aide plus " +
                "que changer de source.",
            if (input.gpuEffectsActive) {
                DiagnosticAction.DISABLE_GPU_EFFECTS
            } else {
                DiagnosticAction.OPEN_QUALITY
            },
            if (input.gpuEffectsActive) "Couper les effets GPU" else "Baisser la qualité",
        )
    }
    if (input.speed > 1.5f && input.droppedFrames >= 30) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Vitesse élevée",
            "À ×${input.speed}, le décodeur doit fournir plus d'images " +
                "par seconde : des pertes sont normales sur les sources lourdes.",
        )
    }

    // --- Pourquoi c'est flou ----------------------------------------------
    if (input.height in 1..479) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "Source basse définition (${input.width}×${input.height})",
            "L'image d'origine est petite : aucun réglage ne créera le " +
                "détail absent. Une autre qualité ou source peut être plus nette.",
            DiagnosticAction.OPEN_QUALITY,
            "Voir les qualités",
        )
    } else if (input.displayWidthPx > 0 && input.width in 1 until input.displayWidthPx / 2) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Source plus petite que l'écran",
            "${input.width}×${input.height} étiré sur un écran de " +
                "${input.displayWidthPx} px de large : un léger flou est normal.",
        )
    }
    if (input.bitrateBps in 1..1_500_000 && input.height >= 720) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.WARNING,
            "Débit faible pour cette résolution",
            "${mbps(input.bitrateBps.toLong())} en ${input.height}p : la " +
                "compression écrase les détails (blocs, contours mous).",
            DiagnosticAction.OPEN_QUALITY,
            "Voir les qualités",
        )
    }
    if (input.dataSaverCapBps > 0) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Plafond économie de données actif",
            "Le débit est plafonné à ${mbps(input.dataSaverCapBps.toLong())} : " +
                "c'est voulu pour les données, au prix de la netteté.",
        )
    }
    if (hdr && input.gpuEffectsActive) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Source ${input.hdrSource} avec effets GPU",
            "Les effets GPU Media3 traitent l'image en SDR : les couleurs " +
                "peuvent paraître plus ternes que la sortie HDR native. " +
                "Couper les effets rend le HDR de l'appareil.",
            DiagnosticAction.DISABLE_GPU_EFFECTS,
            "Couper les effets GPU",
        )
    }
    if (input.upscaleHeight > 0 && input.height > 0 &&
        input.upscaleHeight <= input.height && input.gpuEffectsActive
    ) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Agrandissement sans gain",
            "La cible d'agrandissement (${input.upscaleHeight}p) ne dépasse " +
                "pas la source (${input.height}p) : l'effet coûte du GPU " +
                "sans ajouter de netteté.",
            DiagnosticAction.DISABLE_GPU_EFFECTS,
            "Couper les effets GPU",
        )
    }

    // --- Cadence ------------------------------------------------------------
    if (input.frameRate > 0f && input.displayRefreshHz > 0f &&
        !refreshMatchesContent(input.frameRate, input.displayRefreshHz)
    ) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Cadence écran non accordée",
            "Vidéo à ${formatHz(input.frameRate)} i/s, écran à " +
                "${formatHz(input.displayRefreshHz)} : les panoramiques " +
                "peuvent saccader légèrement (images répétées inégalement).",
            DiagnosticAction.MATCH_REFRESH_RATE,
            "Accorder la cadence",
        )
    }

    if (input.engineFallbackNotice.isNotBlank()) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Moteur réel",
            input.engineFallbackNotice,
        )
    }

    if (findings.isEmpty()) {
        findings += DiagnosticFinding(
            DiagnosticSeverity.INFO,
            "Lecture saine",
            "Tampon confortable, décodeur ${kind.label}" +
                (if (input.decoderName.isNotBlank()) " (${input.decoderName})" else "") +
                ", pas de perte d'images significative. Rien à corriger.",
        )
    }
    return findings.sortedWith(compareBy { severityRank(it.severity) })
}

private fun severityRank(severity: DiagnosticSeverity): Int = when (severity) {
    DiagnosticSeverity.PROBLEM -> 0
    DiagnosticSeverity.WARNING -> 1
    DiagnosticSeverity.INFO -> 2
}

private fun mbps(bps: Long): String =
    "%.1f Mb/s".format(java.util.Locale.FRANCE, bps / 1_000_000.0)
