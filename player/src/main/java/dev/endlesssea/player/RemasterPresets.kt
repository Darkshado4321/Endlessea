package dev.endlesssea.player

/**
 * §image — remastérisation à la lecture (chaîne de shaders, façon Anime4K).
 *
 * Deux shaders étaient déjà présents dans l'application —
 * `assets/shaders/mpv/cinema_upscale_lite.glsl` et
 * `cinema_sharpen_rcas.glsl` — mais **aucun code ne les référençait**. Ils
 * étaient livrés dans l'APK sans jamais être chargés.
 *
 * Ce fichier leur donne un point d'entrée : un préréglage simple, que
 * l'utilisateur choisit par son effet et non par un nom de fichier.
 *
 * La chaîne n'est appliquée que sur le moteur mpv. Or libmpv n'est
 * jamais initialise dans la lecture actuelle (Media3), et aucun ecran
 * ne propose ces presets : ils sont donc **inactifs**, pas un reglage
 * sans effet a cocher. Les deux fichiers cinema_*.glsl sont en
 * `HOOK LUMA`: les brancher tels quels sur la chaine Media3 RGB
 * n'aiguiserait que le canal rouge. Voir [inactiveReason].
 */
enum class RemasterPreset(
    val id: String,
    val label: String,
    val description: String,
    /** Shaders à enchaîner, dans l'ordre. Chemins relatifs aux assets. */
    val shaders: List<String>,
) {
    NONE(
        id = "none",
        label = "Aucune",
        description = "Image d'origine, sans retouche.",
        shaders = emptyList(),
    ),
    UPSCALE(
        id = "upscale",
        label = "Agrandissement",
        description = "Redresse les contours sur une source de faible définition. Coût modéré.",
        shaders = listOf("shaders/mpv/cinema_upscale_lite.glsl"),
    ),
    SHARPEN(
        id = "sharpen",
        label = "Netteté",
        description = "Accentue les détails sans créer de halo. Coût faible.",
        shaders = listOf("shaders/mpv/cinema_sharpen_rcas.glsl"),
    ),
    FULL(
        id = "full",
        label = "Complète",
        description = "Agrandissement puis netteté. Réservée aux appareils récents.",
        shaders = listOf(
            "shaders/mpv/cinema_upscale_lite.glsl",
            "shaders/mpv/cinema_sharpen_rcas.glsl",
        ),
    ),
    ;

    companion object {
        /** Jamais nul : une valeur inconnue retombe sur [NONE]. */
        fun of(raw: String?): RemasterPreset =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: NONE

        /**
         * Valeur de l'option mpv `glsl-shaders`, à partir des chemins des
         * fichiers **déjà installés sur le disque**: libmpv ne sait pas lire
         * dans les assets d'un APK, les fichiers doivent être recopiés.
         *
         * mpv sépare les shaders par `:`. Un chemin contenant ce caractère
         * casserait silencieusement la chaîne entière, donc il est écarté.
         */
        fun glslShadersOption(installedPaths: List<String>): String =
            installedPaths.filter { it.isNotBlank() && !it.contains(':') }.joinToString(":")

        /**
         * Un appareil sans gpu-next ni Vulkan peine sur une chaîne complète.
         * On dégrade plutôt que de laisser l'image saccader.
         */
        /** Pourquoi le preset ne peut pas agir, ou null s'il le peut. */
        fun inactiveReason(mpvInitialized: Boolean, mediacodecEmbed: Boolean): String? = when {
            mediacodecEmbed -> "MediaCodec embed court-circuite le rendu GPU"
            !mpvInitialized -> "moteur libmpv inactif : lecture Media3, preset non applique"
            else -> null
        }

        fun effective(requested: RemasterPreset, gpuNext: Boolean, mediacodecEmbed: Boolean): RemasterPreset = when {
            // mediacodec_embed court-circuite le rendu GPU de mpv : aucun
            // shader utilisateur ne s'y applique, le promettre serait mentir.
            mediacodecEmbed -> NONE
            requested == FULL && !gpuNext -> SHARPEN
            else -> requested
        }
    }
}
