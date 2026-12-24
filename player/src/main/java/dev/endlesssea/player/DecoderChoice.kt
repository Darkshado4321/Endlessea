package dev.endlesssea.player

/**
 * Tranche 14-N — choix de décodeur simple et honnête (Auto / Matériel /
 * Logiciel système), par-dessus le sélecteur Media3 existant.
 *
 * Le vocabulaire historique ([RequestedDecoder] : auto-copy, HW+, …) parle
 * le langage d'un moteur qui ne joue pas tant que le pont avancé n'est pas
 * initialisé. Ici, trois choix qui agissent réellement sur le sélecteur
 * MediaCodec de Media3 :
 *  - [AUTO] : ordre système, repli Media3 activé ;
 *  - [HARDWARE] : décodeurs accélérés d'abord, logiciels en dernier recours
 *    (jamais supprimés : un codec sans décodeur matériel doit jouer) ;
 *  - [SOFTWARE] : décodeurs logiciels système d'abord (aucune extension
 *    native n'est embarquée : ce n'est pas un décodeur logiciel tiers).
 *
 * Aucun nom d'autre application ; logique pure, testée sans appareil.
 */
enum class DecoderMode(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    HARDWARE("hardware", "Matériel"),
    SOFTWARE("software", "Logiciel système");

    companion object {
        fun of(id: String?): DecoderMode =
            entries.firstOrNull { it.id == id } ?: AUTO

        /**
         * Lecture du réglage historique : ne change aucune valeur stockée,
         * traduit seulement pour l'affichage simple. HW+ (zéro-copie du
         * moteur avancé) se lit « Matériel » côté Media3, ce qui est vrai.
         */
        fun fromLegacy(tryHwDec: Boolean, requested: RequestedDecoder): DecoderMode =
            when {
                !tryHwDec || requested == RequestedDecoder.SW -> SOFTWARE
                requested == RequestedDecoder.HW ||
                    requested == RequestedDecoder.HW_PLUS -> HARDWARE
                else -> AUTO
            }
    }

    /** Valeurs historiques à écrire pour ce choix (préserve les clés). */
    val legacyTryHwDec: Boolean get() = this != SOFTWARE
    val legacyRequested: RequestedDecoder
        get() = when (this) {
            AUTO -> RequestedDecoder.AUTO_POLICY
            HARDWARE -> RequestedDecoder.HW
            SOFTWARE -> RequestedDecoder.SW
        }
}

/** Candidat décodeur, forme pure de ce que MediaCodecUtil rapporte. */
data class DecoderCandidate(
    val name: String,
    val hardwareAccelerated: Boolean,
    val softwareOnly: Boolean,
)

enum class DecoderKind(val label: String) {
    HARDWARE("matériel"),
    SOFTWARE("logiciel"),
    UNKNOWN("type inconnu"),
}

/**
 * Classe un nom de décodeur vivant. Les préfixes logiciels système sont
 * connus (`c2.android.*`, `OMX.google.*`) ; les autres `c2.*`/`OMX.*`
 * constructeur sont matériels. Tout le reste est dit inconnu plutôt
 * qu'inventé.
 */
fun classifyDecoderName(name: String?): DecoderKind {
    val n = name?.trim()?.lowercase().orEmpty()
    if (n.isEmpty()) return DecoderKind.UNKNOWN
    return when {
        n.startsWith("c2.android.") || n.startsWith("omx.google.") ||
            n.contains(".sw.") || n.endsWith(".sw") -> DecoderKind.SOFTWARE
        n.startsWith("c2.") || n.startsWith("omx.") -> DecoderKind.HARDWARE
        else -> DecoderKind.UNKNOWN
    }
}

/** Étiquette vivante : « c2.qti.avc.decoder · matériel », ou honnête vide. */
fun liveDecoderLabel(name: String?): String {
    val clean = name?.trim().orEmpty()
    if (clean.isEmpty()) return "décodeur en attente d'initialisation"
    return "$clean · ${classifyDecoderName(clean).label}"
}

/**
 * Mémoire locale des décodeurs en échec (santé décodeur par appareil) :
 * un décodeur qui a échoué pour un type MIME est évité ensuite pour ce
 * type, jamais pour les autres. Bornée, effaçable, aucun envoi réseau.
 */
data class DecoderFailureMemory(
    /** Clés « mime|nom » en minuscules. */
    val failed: Set<String> = emptySet(),
) {
    fun key(mimeType: String, decoderName: String): String =
        mimeType.trim().lowercase() + "|" + decoderName.trim().lowercase()

    fun isFailed(mimeType: String, decoderName: String): Boolean =
        key(mimeType, decoderName) in failed

    fun markFailed(mimeType: String, decoderName: String): DecoderFailureMemory {
        if (mimeType.isBlank() || decoderName.isBlank()) return this
        val next = (failed + key(mimeType, decoderName)).toList()
        // Plafond : les plus anciens sortent, la mémoire reste petite.
        return copy(failed = next.takeLast(MAX_ENTRIES).toSet())
    }

    fun cleared(): DecoderFailureMemory = DecoderFailureMemory()

    /** Sérialisation compacte pour préférences (aucune donnée sensible). */
    fun encode(): String = failed.sorted().joinToString("\n")

    companion object {
        const val MAX_ENTRIES = 64

        fun decode(raw: String?): DecoderFailureMemory {
            if (raw.isNullOrBlank()) return DecoderFailureMemory()
            val entries = raw.lineSequence()
                .map { it.trim().lowercase() }
                .filter { it.contains('|') && it.length <= 200 }
                .toList()
                .takeLast(MAX_ENTRIES)
                .toSet()
            return DecoderFailureMemory(entries)
        }
    }
}

/**
 * Ordre structuré des candidats pour un mode : les décodeurs en échec
 * pour ce MIME passent en dernier (pas supprimés : si ce sont les seuls,
 * Media3 peut encore essayer), puis le tri du mode, stable sinon.
 */
fun orderDecoderCandidates(
    candidates: List<DecoderCandidate>,
    mode: DecoderMode,
    mimeType: String,
    failures: DecoderFailureMemory = DecoderFailureMemory(),
): List<DecoderCandidate> {
    if (candidates.size <= 1) return candidates
    val indexed = candidates.withIndex().toList()
    val sorted = indexed.sortedWith(
        compareBy<IndexedValue<DecoderCandidate>>(
            { if (failures.isFailed(mimeType, it.value.name)) 1 else 0 },
            {
                when (mode) {
                    DecoderMode.AUTO -> 0
                    DecoderMode.HARDWARE -> if (it.value.hardwareAccelerated) 0 else 1
                    DecoderMode.SOFTWARE -> if (it.value.softwareOnly) 0 else 1
                }
            },
            { it.index },
        ),
    )
    return sorted.map { it.value }
}

/**
 * Confirmation avant bascule risquée : passer en logiciel sur une source
 * lourde (4K, HDR, débit élevé) peut saccader et chauffer. On demande,
 * on n'interdit pas.
 */
fun decoderSwitchNeedsConfirmation(
    target: DecoderMode,
    width: Int,
    height: Int,
    hdr: Boolean,
    bitrateBps: Int,
): Boolean {
    if (target != DecoderMode.SOFTWARE) return false
    val pixels = width.toLong() * height.toLong()
    return pixels >= 3840L * 2160L / 2 || hdr || bitrateBps >= 20_000_000
}

fun decoderSwitchWarning(width: Int, height: Int, hdr: Boolean): String {
    val res = if (width > 0 && height > 0) " (${width}×${height}${if (hdr) ", HDR" else ""})" else ""
    return "Décodage logiciel sur cette source$res : risque de saccades, " +
        "de chauffe et de batterie. Le repli automatique reste actif si " +
        "aucun décodeur logiciel ne convient."
}

/** Clé de mémoire par titre, bornée et sans URL. */
fun decoderTitleKey(mediaId: String?, episodeId: String?): String? {
    val raw = mediaId?.trim()?.takeIf { it.isNotBlank() }
        ?: episodeId?.trim()?.takeIf { it.isNotBlank() }
        ?: return null
    if (raw.contains("://")) return null
    return raw.take(160)
}
