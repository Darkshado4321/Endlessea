package dev.endlesssea.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

        /** Natifs présents sur le disque mais refusés au chargement
         *  (architecture, dépendance manquante) : les annoncer « absents »
         *  envoyait l'utilisateur re-télécharger pour rien. */
        NATIVES_UNLOADABLE,

        /** Natifs présents, mais le moteur n'est pas initialisé. */
        NOT_INITIALIZED,

        /** L'initialisation a échoué : repli Media3, pas de nouvel essai aveugle. */
        INIT_FAILED,
    }

    @Volatile
    private var nativesPresent: Boolean = false

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var initFailed: Boolean = false

    @Volatile
    private var nativesUnloadable: Boolean = false

    /**
     * État observable (chantier G) : sans lui, les écrans lisaient un
     * instantané figé à la composition et continuaient d'annoncer l'ancien
     * état après téléchargement des natifs ou échec d'initialisation.
     */
    private val _state = MutableStateFlow(Reason.NATIVES_MISSING)
    val state: StateFlow<Reason> = _state.asStateFlow()

    private fun publish() {
        _state.value = reason
    }

    /** Posé par l'installateur de natifs mpv. */
    fun markNativesPresent(present: Boolean) {
        nativesPresent = present
        if (present) nativesUnloadable = false
        if (!present) {
            initialized = false
            initFailed = false
        }
        publish()
    }

    /** Posé par le pont quand les.so installés refusent de se charger. */
    fun markNativesUnloadable() {
        nativesPresent = false
        nativesUnloadable = true
        initialized = false
        publish()
    }

    /** Posé par le pont une fois `MPVLib.init` réussi. */
    fun markInitialized(value: Boolean) {
        initialized = value
        if (value) initFailed = false
        publish()
    }

    /** Posé par le pont quand `create`/`init` échoue : repli Media3 visible. */
    fun markInitFailed() {
        initialized = false
        initFailed = true
        publish()
    }

    val hasInitFailed: Boolean get() = initFailed

    /** Vrai seulement si les réglages d'image ont réellement un effet. */
    val isActive: Boolean get() = nativesPresent && initialized

    val reason: Reason
        get() = when {
            isActive -> Reason.ACTIVE
            initFailed -> Reason.INIT_FAILED
            nativesUnloadable -> Reason.NATIVES_UNLOADABLE
            !nativesPresent -> Reason.NATIVES_MISSING
            else -> Reason.NOT_INITIALIZED
        }

    /** Phrase affichée sous les réglages désactivés. */
    fun explanation(reason: Reason = this.reason): String = when (reason) {
        Reason.ACTIVE -> ""
        Reason.NATIVES_MISSING ->
            "Ces réglages exigent le moteur mpv, dont les bibliothèques ne sont pas installées. " +
                "La lecture est assurée par Media3 ; ils resteront sans effet tant que mpv n'est pas actif."
        Reason.NOT_INITIALIZED ->
            "Ces réglages exigent le moteur mpv, qui n'est pas actif sur cette lecture. " +
                "La lecture est assurée par Media3 ; ils resteront sans effet jusqu'à son activation."
        Reason.INIT_FAILED ->
            "Le moteur mpv n'a pas pu démarrer sur cet appareil. " +
                "La lecture continue avec Media3 ; ces réglages resteront sans effet."
        Reason.NATIVES_UNLOADABLE ->
            "Les bibliothèques mpv sont installées mais refusent de se charger sur cet appareil. " +
                "La lecture est assurée par Media3 ; ces réglages resteront sans effet."
    }

    /** Phrase positive quand mpv joue réellement (explanation reste vide
     *  dans ce cas, pour les écrans qui ne montrent que les blocages). */
    fun activeExplanation(): String =
        if (isActive) "Moteur réel : libmpv actif, ses réglages s'appliquent."
        else explanation()

    /**
     * Phrase de repli à afficher quand mpv était attendu mais que Media3
     * assure la lecture. Vide quand mpv est actif : rien à annoncer.
     */
    fun fallbackNotice(reason: Reason = this.reason): String =
        if (reason == Reason.ACTIVE) "" else explanation(reason)

    /** Remet l'état à zéro — réservé aux tests. */
    internal fun resetForTests() {
        nativesPresent = false
        initialized = false
        initFailed = false
        nativesUnloadable = false
        publish()
    }
}
