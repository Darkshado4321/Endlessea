package dev.endlesssea.player

/**
 * §gestes-lecteur : actions assignables à un appui.
 *
 * Transposé de `SingleActionGesture` / `LongPressAction` d'la référence, mais limité
 * aux actions que notre lecteur sait réellement exécuter : aucune entrée ici
 * n'est décorative. L'identifiant texte est la valeur stockée en préférence.
 */
enum class TapAction(val id: String, val label: String) {
    NONE("none", "Rien"),
    SEEK("seek", "Sauter"),
    PLAY_PAUSE("playpause", "Lecture / pause"),
    EPISODE("episode", "Épisode précédent / suivant"),
    SCREENSHOT("screenshot", "Capture d'écran"),
    ;

    companion object {
        fun of(id: String?, fallback: TapAction): TapAction =
            entries.firstOrNull { it.id == id } ?: fallback
    }
}

/** Action déclenchée par un appui long maintenu. */
enum class HoldAction(val id: String, val label: String) {
    NONE("none", "Rien"),
    SPEED("speed", "Accélérer tant que j'appuie"),
    SCREENSHOT("screenshot", "Capture d'écran"),
    ;

    companion object {
        fun of(id: String?, fallback: HoldAction): HoldAction =
            entries.firstOrNull { it.id == id } ?: fallback
    }
}
