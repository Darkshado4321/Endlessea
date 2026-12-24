package dev.endlesssea.player

const val PIP_ACTION_INTENT = "dev.endlesssea.app.player.PIP_ACTION"
const val EXTRA_PIP_ACTION = "pip_action"

enum class PipRemoteActionType(val wireValue: String) {
    SKIP_BACK("skip_back"),
    PLAY_PAUSE("play_pause"),
    SKIP_FORWARD("skip_forward"),
    // Tranche 14-N : actions PiP fines, optionnelles côté préférences.
    CYCLE_SPEED("cycle_speed"),
    NEXT_EPISODE("next_episode");

    companion object {
        fun fromWire(value: String?): PipRemoteActionType? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * Clamps the video dimensions into Android's mandatory PiP Rational bounds (100:239.. 239:100)
 * so PictureInPictureParams never throws IllegalArgumentException on ultrawide or portrait streams.
 */
fun computePipAspectRatio(width: Int, height: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 16 to 9
    // Comparaisons entières exactes contre les bornes Android
    // (100/239.. 239/100) : en flottant, un ratio limite comme
    // 2390x1000 pouvait basculer d'un côté ou de l'autre selon
    // l'arrondi, et PictureInPictureParams rejette hors bornes.
    // width/height < 100/239  <=>  width*239 < height*100 (Long : pas
    // de débordement, les dimensions viennent du décodeur).
    val w = width.toLong()
    val h = height.toLong()
    return when {
        w * 239L < h * 100L -> 100 to 239
        w * 100L > h * 239L -> 239 to 100
        else -> {
            // Fraction réduite : Rational(7680, 4320) est valide mais
            // inutilement gros à parceler à chaque sync d'état.
            val g = gcd(width, height)
            (width / g) to (height / g)
        }
    }
}

private fun gcd(a: Int, b: Int): Int {
    var x = a
    var y = b
    while (y != 0) {
        val t = x % y
        x = y
        y = t
    }
    return x.coerceAtLeast(1)
}

fun shouldAutoEnterPip(
    pipEnabled: Boolean,
    isPlaying: Boolean,
    hasError: Boolean,
    // L'appareil peut ne pas déclarer la fonctionnalité PiP (TV, OEM) :
    // tenter l'entrée échoue alors en silence et la lecture se met en
    // pause en arrière-plan sans fenêtre. L'appelant doit passer
    // PackageManager.hasSystemFeature(FEATURE_PICTURE_IN_PICTURE).
    pipSupported: Boolean = true,
    isFinishing: Boolean = false,
): Boolean = pipEnabled && isPlaying && !hasError && pipSupported && !isFinishing

/** Tranche 14-N : déclencheurs PiP automatique distingués. */
enum class PipAutoTrigger { HOME, BACK_NAVIGATION }

/**
 * PiP automatique fin : retour accueil et navigation arrière ont chacun
 * leur interrupteur, par-dessus l'activation globale existante.
 * [pipEnabled] reste le maître : coupé, rien ne part en PiP tout seul.
 */
fun shouldAutoEnterPipFor(
    trigger: PipAutoTrigger,
    pipEnabled: Boolean,
    autoOnHome: Boolean,
    autoOnBack: Boolean,
    isPlaying: Boolean,
    hasError: Boolean,
    pipSupported: Boolean = true,
    isFinishing: Boolean = false,
): Boolean {
    val triggerEnabled = when (trigger) {
        PipAutoTrigger.HOME -> autoOnHome
        PipAutoTrigger.BACK_NAVIGATION -> autoOnBack
    }
    return triggerEnabled && shouldAutoEnterPip(
        pipEnabled = pipEnabled,
        isPlaying = isPlaying,
        hasError = hasError,
        pipSupported = pipSupported,
        isFinishing = isFinishing,
    )
}

/** Vitesse suivante du cycle PiP : 1 → 1,25 → 1,5 → 2 → 1. */
fun nextPipSpeed(current: Float): Float {
    val steps = listOf(1f, 1.25f, 1.5f, 2f)
    if (!current.isFinite()) return 1f
    return steps.firstOrNull { it > current + 0.01f } ?: 1f
}

fun shouldPausePlaybackOnStop(
    isInPipMode: Boolean,
    isChangingConfigurations: Boolean,
): Boolean = !isInPipMode && !isChangingConfigurations

/**
 * §mini-lecteur-navigation : le moteur vit dans PlayerActivity ; le seul
 * mini-lecteur qui survit à la navigation sans service fragile est le PiP
 * système (fenêtre flottante au-dessus de l'application, actions
 * lecture/pause et ±skip déjà branchées). Depuis le mini-lecteur interne,
 * « Naviguer » ou le retour système entrent en PiP au lieu de fermer le
 * lecteur — sauf erreur de lecture (rien à montrer) ou PiP déjà actif.
 * Fermer reste explicite (bouton Fermer du mini-lecteur / HUD).
 */
fun shouldEnterPipForNavigation(
    miniMode: Boolean,
    isInPipMode: Boolean,
    sdkInt: Int,
    hasError: Boolean,
    // Sans PiP sur l'appareil, le BackHandler qui consomme le retour
    // système pour entrer en PiP piégerait l'utilisateur dans le
    // mini-lecteur : le retour doit alors fermer normalement.
    pipSupported: Boolean = true,
): Boolean = miniMode && !isInPipMode && sdkInt >= 26 && !hasError && pipSupported
