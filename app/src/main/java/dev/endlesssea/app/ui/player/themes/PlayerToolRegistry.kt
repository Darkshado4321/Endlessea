package dev.endlesssea.app.ui.player.themes

/**
 * §es-090 tranche 3 — registre déclaratif unique des outils du lecteur.
 *
 * Avant : ajouter un outil demandait cinq endroits (liste masquable,
 * ordre du dock, libellés, presets, `when` de chaque thème) et un oubli
 * donnait un bouton impossible à masquer ou un outil invisible.
 *
 * Maintenant : **une déclaration ici** suffit.
 *  - [ALL_PLAYER_BUTTONS] (personnalisateur) en est dérivée ;
 *  - [PlayerToolOrder.DEFAULT] / `LABELS` en sont dérivés ;
 *  - [PlayerButtonPresets] en est dérivé (champ [PlayerToolDef.hiddenIn]) ;
 *  - le rendu générique ([toolBinding] + `GenericToolButton`) couvre tout
 *    outil du dock dans tous les thèmes : cinema/épuré gardent leur dessin
 *    propre pour les outils historiques et retombent sur le générique pour
 *    les nouveaux, les autres thèmes rendent tout en générique.
 *
 * Il ne reste qu'à brancher l'action dans `PlayerControlsActions` si
 * l'outil fait quelque chose de nouveau — c'est le contrat, pas du rendu.
 * Le test `PlayerToolRegistryTest` vérifie la cohérence registre ↔ thèmes
 * ↔ presets ↔ ordre.
 */

enum class PlayerToolZone {
    /** Barre du haut (retour, titre, verrou, PiP…). */
    TOP,

    /** Rangée centrale (précédent, lecture, suivant, sauts). */
    CENTER,

    /** Dock d'outils ordonnable (bas par défaut, haut si réglé). */
    DOCK,

    /** Éléments de la barre de progression (temps restant, mégaskip). */
    SEEK,
}

/** Identifiants des presets de visibilité historiques. */
object PlayerPresetIds {
    const val ESSENTIEL = "essentiel"
    const val COMPLET = "complet"
    const val MINIMALISTE = "minimaliste"
    const val EPURE = "epure"
    val ALL = listOf(ESSENTIEL, COMPLET, MINIMALISTE, EPURE)
}

data class PlayerToolDef(
    val id: String,
    /** Libellé du personnalisateur. */
    val label: String,
    val zone: PlayerToolZone,
    /** Libellé court (dock / ordre), défaut = [label]. */
    val shortLabel: String = label,
    /** Rang dans le dock par défaut ; -1 = pas dans le dock ordonnable. */
    val dockOrder: Int = -1,
    /** Presets de visibilité où l'outil est masqué par défaut. */
    val hiddenIn: Set<String> = emptySet(),
) {
    val orderable: Boolean get() = dockOrder >= 0
}

object PlayerToolRegistry {

    private val E = PlayerPresetIds.ESSENTIEL
    private val M = PlayerPresetIds.MINIMALISTE
    private val P = PlayerPresetIds.EPURE

    /**
     * Toutes les déclarations, dans l'ordre historique du personnalisateur
     * (les deux outils de la tranche 3, `mini_player` et `autosync`, sont
     * ajoutés en fin de liste : preuve qu'une déclaration suffit).
     */
    val ALL: List<PlayerToolDef> = listOf(
        PlayerToolDef("back", "Bouton Retour", PlayerToolZone.TOP),
        PlayerToolDef("title_meta", "Titre et source", PlayerToolZone.TOP),
        PlayerToolDef("decoder_pill", "Indicateur décodeur", PlayerToolZone.TOP, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("chapters", "Chapitres & Segments", PlayerToolZone.TOP, hiddenIn = setOf(M, P)),
        PlayerToolDef("stats", "Statistiques techniques", PlayerToolZone.TOP, hiddenIn = setOf(M, P)),
        PlayerToolDef("lock", "Verrouiller écran", PlayerToolZone.TOP),
        PlayerToolDef("pip", "Mode PiP", PlayerToolZone.TOP, hiddenIn = setOf(M, P)),
        // §es-091 : rendus par cinema et epure, déclarés masquables.
        PlayerToolDef("sync_bar", "Synchro audio / sous-titres", PlayerToolZone.TOP, hiddenIn = setOf(M, P)),
        PlayerToolDef("quick_fit", "Cadrage rapide (recadrer / ajuster)", PlayerToolZone.TOP, hiddenIn = setOf(M, P)),
        PlayerToolDef("more_settings", "Menu complet (4 onglets)", PlayerToolZone.DOCK, "Paramètres du lecteur", dockOrder = 6),
        PlayerToolDef("prev_ep", "Épisode / Chapitre précédent", PlayerToolZone.CENTER, hiddenIn = setOf(P)),
        PlayerToolDef("play_pause", "Lecture / Pause central", PlayerToolZone.CENTER),
        PlayerToolDef("next_ep", "Épisode / Chapitre suivant", PlayerToolZone.CENTER, hiddenIn = setOf(P)),
        PlayerToolDef("megaskip", "Pastille Méga-Saut", PlayerToolZone.SEEK),
        PlayerToolDef("skip_back", "Recul rapide (−s)", PlayerToolZone.CENTER, hiddenIn = setOf(P)),
        PlayerToolDef("skip_fwd", "Avance rapide (+s)", PlayerToolZone.CENTER, hiddenIn = setOf(P)),
        PlayerToolDef("playlist", "Épisodes", PlayerToolZone.DOCK, dockOrder = 7, hiddenIn = setOf(M, P)),
        PlayerToolDef("quality", "Qualité / Serveurs", PlayerToolZone.DOCK, "Qualité", dockOrder = 0, hiddenIn = setOf(M)),
        PlayerToolDef("subtitles", "Sous-titres", PlayerToolZone.DOCK, dockOrder = 1),
        PlayerToolDef("subtitle_style", "Style des sous-titres", PlayerToolZone.DOCK, "Style sous-titres", dockOrder = 2, hiddenIn = setOf(M, P)),
        PlayerToolDef("audio", "Audio & Égaliseur", PlayerToolZone.DOCK, "Audio & EQ", dockOrder = 3, hiddenIn = setOf(M, P)),
        PlayerToolDef("speed", "Vitesse de lecture", PlayerToolZone.DOCK, "Vitesse", dockOrder = 4, hiddenIn = setOf(M, P)),
        PlayerToolDef("framing", "Cadrage / Format", PlayerToolZone.DOCK, dockOrder = 8, hiddenIn = setOf(M, P)),
        PlayerToolDef("sleep_shortcut", "Minuterie", PlayerToolZone.DOCK, dockOrder = 5, hiddenIn = setOf(M, P)),
        PlayerToolDef("filters", "Image & Upscale", PlayerToolZone.DOCK, dockOrder = 9, hiddenIn = setOf(M, P)),
        PlayerToolDef("cast", "Diffuser sur TV (Cast)", PlayerToolZone.DOCK, "Diffuser (TV)", dockOrder = 11, hiddenIn = setOf(M, P)),
        PlayerToolDef("orientation", "Rotation de l'écran", PlayerToolZone.DOCK, "Rotation écran", dockOrder = 10, hiddenIn = setOf(M, P)),
        PlayerToolDef("step_back", "Image par image (−1f)", PlayerToolZone.CENTER, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("step_fwd", "Image par image (+1f)", PlayerToolZone.CENTER, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("ab_loop", "Boucle A–B", PlayerToolZone.DOCK, dockOrder = 12, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("bookmark", "Ajouter un signet", PlayerToolZone.DOCK, "Signet", dockOrder = 13, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("screenshot", "Capture d'écran", PlayerToolZone.DOCK, "Capture", dockOrder = 14, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("mirror_h", "Miroir horizontal", PlayerToolZone.DOCK, "Miroir H", dockOrder = 15, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("flip_v", "Retournement vertical", PlayerToolZone.DOCK, "Miroir V", dockOrder = 16, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("danmaku", "Danmaku temps réel", PlayerToolZone.DOCK, "Danmaku", dockOrder = 17, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("ambient_badge", "Indicateur Ambient", PlayerToolZone.TOP, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("flow_badge", "Indicateur PlayerFlow", PlayerToolZone.TOP, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("skip_editor", "Raccourcis de saut", PlayerToolZone.DOCK, dockOrder = 18, hiddenIn = setOf(E, M, P)),
        PlayerToolDef("time_remaining", "Temps restant / total", PlayerToolZone.SEEK),
        PlayerToolDef("battery_saver", "Mode Économie d'énergie", PlayerToolZone.TOP, hiddenIn = setOf(P)),
        PlayerToolDef("customize", "Personnaliser le HUD", PlayerToolZone.DOCK, "Personnaliser HUD", dockOrder = 19, hiddenIn = setOf(E, M, P)),
        // §tranche 3 : nouveaux outils, une déclaration chacun.
        PlayerToolDef(
            "mini_player", "Mini-lecteur déplaçable", PlayerToolZone.DOCK, "Mini-lecteur",
            dockOrder = 20, hiddenIn = setOf(E, M, P),
        ),
        PlayerToolDef(
            "autosync", "Synchroniser les sous-titres (AutoSync local)", PlayerToolZone.DOCK,
            "AutoSync sous-titres", dockOrder = 21, hiddenIn = setOf(E, M, P),
        ),
    )

    val byId: Map<String, PlayerToolDef> = ALL.associateBy { it.id }

    fun of(id: String): PlayerToolDef? = byId[id]

    /** Outils du dock dans l'ordre par défaut. */
    val dockTools: List<PlayerToolDef> =
        ALL.filter { it.orderable }.sortedBy { it.dockOrder }

    /** Masqués d'un preset de visibilité, dérivés des déclarations. */
    fun hiddenForPreset(presetId: String): Set<String> =
        ALL.filter { presetId in it.hiddenIn }.map { it.id }.toSet()
}
