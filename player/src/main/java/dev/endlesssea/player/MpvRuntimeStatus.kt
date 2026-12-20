package dev.endlesssea.player

/**
 * §image — état réel du moteur mpv, source unique.
 *
 * L'audit de la chaîne image (`docs/AUDIT-IMAGE.md`) a montré que les
 * réglages HDR, tone mapping, deband, netteté et shaders n'ont aucun effet
 * tant que libmpv n'est pas initialisé — ce qui est le cas aujourd'hui,
 * `initializeIfNeeded` n'ayant aucun appelant. Les laisser réglables
 * donnait à l'utilisateur une impression d'action sans aucune conséquence.
 *
 * Cet objet dit **ce qui est vrai à l'instant T**, et l'écran de réglages
 * s'y conforme. Quand le chemin libmpv sera branché, le pont posera
 * [markInitialized] et les réglages s'activeront d'eux-mêmes, sans qu'il
 * faille retoucher l'interface.
 */
object MpvRuntimeStatus {

    /** Raison pour laquelle les réglages sont indisponibles. */
    enum class Reason {
        /** Le moteur tourne : les réglages agissent. */
        ACTIVE,

        /** Les bibliothèques natives ne sont pas installées. */
        NATIVES_MISSING,

        /** Natifs présents, mais le moteur n'est pas initialisé. */
        NOT_INITIALIZED,
    }

    @Volatile
    private var nativesPresent: Boolean = false

    @Volatile
    private var initialized: Boolean = false

    /** Posé par l'installateur de natifs mpv. */
    fun markNativesPresent(present: Boolean) {
        nativesPresent = present
        if (!present) initialized = false
    }

    /** Posé par le pont une fois `MPVLib.init` réussi. */
    fun markInitialized(value: Boolean) {
        initialized = value
    }

    /** Vrai seulement si les réglages d'image ont réellement un effet. */
    val isActive: Boolean get() = nativesPresent && initialized

    val reason: Reason
        get() = when {
            isActive -> Reason.ACTIVE
            !nativesPresent -> Reason.NATIVES_MISSING
            else -> Reason.NOT_INITIALIZED
        }

    /** Phrase affichée sous les réglages désactivés. */
    fun explanation(reason: Reason = this.reason): String = when (reason) {
        Reason.ACTIVE -> ""
        Reason.NATIVES_MISSING ->
            "Ces réglages exigent le moteur mpv, dont les bibliothèques ne sont pas installées. " +
                "Ils resteront sans effet tant qu'il n'est pas actif."
        Reason.NOT_INITIALIZED ->
            "Ces réglages exigent le moteur mpv, qui n'est pas actif sur cette lecture. " +
                "Ils resteront sans effet jusqu'à son activation."
    }

    /** Remet l'état à zéro — réservé aux tests. */
    internal fun resetForTests() {
        nativesPresent = false
        initialized = false
    }
}
