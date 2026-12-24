package dev.endlesssea.player.shaders

/**
 * Catalogue des shaders livrés avec l'application, et des shaders importés
 * par l'utilisateur.
 *
 * ## Ce que remplace ce catalogue
 *
 * Les deux fichiers `assets/shaders/mpv/` — `cinema_sharpen_rcas.glsl` et
 * `cinema_upscale_lite.glsl` — étaient écrits pour libmpv. Comme libmpv
 * n'a jamais été initialisé, ils n'ont jamais été exécutés : deux fichiers
 * corrects, dans un format correct, chargés par personne.
 *
 * Quant aux effets intégrés au gros `live_video_es2.glsl`, ils
 * fonctionnaient mais en une seule passe, ce qui les condamnait à
 * approximer. Anime4K a besoin d'une carte de traits complète avant de
 * restaurer ; FSR sépare agrandissement et netteté parce que RCAS doit
 * opérer à la résolution de sortie ; le debanding doit mesurer la planéité
 * avant de décider où lisser. Dans les trois cas la séparation en passes
 * n'est pas un choix d'organisation, c'est l'algorithme lui-même.
 *
 * Les shaders de ce catalogue sont donc écrits en multi-passes et exécutés
 * par [MpvShaderRuntime].
 */
object ShaderLibrary {

    /**
     * Coût indicatif, pour que l'interface puisse prévenir avant que la
     * batterie ne le fasse.
     *
     * Le coût ne se lit pas au nombre de passes seul : une passe rendue à
     * la résolution de sortie coûte bien plus qu'une passe rendue à la
     * résolution d'entrée. [Entry.outputScale] porte cette information.
     */
    enum class Cost(val label: String) {
        LIGHT("léger"),
        MEDIUM("modéré"),
        HEAVY("lourd"),
    }

    /** Ce à quoi un shader sert, pour grouper les réglages. */
    enum class Purpose(val id: String, val label: String) {
        UPSCALE("upscale", "Agrandissement"),
        RESTORE("restore", "Restauration"),
        SHARPEN("sharpen", "Netteté"),
        COLOR("color", "Couleur et dégradés"),
        CUSTOM("custom", "Importé"),
    }

    data class Entry(
        val id: String,
        val label: String,
        val purpose: Purpose,
        /** Chemin dans les assets, ou null pour un fichier importé. */
        val assetPath: String?,
        val passes: Int,
        /** Facteur de résolution de la passe la plus coûteuse. */
        val outputScale: Float,
        val cost: Cost,
        val description: String,
        /**
         * Shaders qu'il est inutile d'activer en même temps. Deux
         * agrandisseurs enchaînés ne donnent pas une image deux fois
         * meilleure : le second retravaille les inventions du premier.
         */
        val conflictsWith: List<String> = emptyList(),
    )

    const val ANIME4K_RESTORE = "anime4k_restore"
    const val ANIME4K_UPSCALE = "anime4k_upscale_x2"
    const val FSR = "fsr_easu_rcas"
    const val DEBAND = "deband_multi"

    val BUILT_IN: List<Entry> = listOf(
        Entry(
            id = ANIME4K_RESTORE,
            label = "Anime4K — Restauration des traits",
            purpose = Purpose.RESTORE,
            assetPath = "shaders/library/anime4k_restore.glsl",
            passes = 2,
            outputScale = 1f,
            cost = Cost.LIGHT,
            description = "Repère les traits par un gradient, puis les resserre sans créer " +
                "de halo. À utiliser avant un agrandissement : restaurer après revient à " +
                "accentuer des pixels inventés.",
        ),
        Entry(
            id = ANIME4K_UPSCALE,
            label = "Anime4K — Agrandissement ×2",
            purpose = Purpose.UPSCALE,
            assetPath = "shaders/library/anime4k_upscale_x2.glsl",
            passes = 2,
            outputScale = 2f,
            cost = Cost.MEDIUM,
            description = "Double la résolution en moyennant le long des traits plutôt que " +
                "selon la grille de pixels, puis affine. Conçu pour le dessin animé ; sur " +
                "de la prise de vue réelle, FSR donne un meilleur résultat.",
            conflictsWith = listOf(FSR),
        ),
        Entry(
            id = FSR,
            label = "FSR — Agrandissement et netteté",
            purpose = Purpose.UPSCALE,
            assetPath = "shaders/library/fsr_easu_rcas.glsl",
            passes = 2,
            outputScale = 1f, // rend directement à la taille de l'écran
            cost = Cost.MEDIUM,
            description = "EASU reconstruit à la résolution de l'écran avec un noyau orienté " +
                "selon les bords, RCAS raffûte ensuite. Convient à tous les contenus.",
            conflictsWith = listOf(ANIME4K_UPSCALE),
        ),
        Entry(
            id = DEBAND,
            label = "Debanding en deux passes",
            purpose = Purpose.COLOR,
            assetPath = "shaders/library/deband_multi.glsl",
            passes = 2,
            outputScale = 1f,
            cost = Cost.LIGHT,
            description = "Mesure d'abord la planéité sur trois rayons pour distinguer une " +
                "bande d'une texture fine, puis lisse et trame. Le debanding en une passe " +
                "ne peut pas faire cette distinction.",
        ),
    )

    fun byId(id: String): Entry? = BUILT_IN.firstOrNull { it.id == id }

    /**
     * Ordonne une sélection dans l'ordre où les passes doivent s'exécuter.
     *
     * L'ordre n'est pas une préférence : restaurer après avoir agrandi
     * revient à travailler sur des pixels inventés, et débander après avoir
     * agrandi oblige à lisser quatre fois plus de pixels pour un résultat
     * moindre, la bande ayant déjà été étirée.
     */
    fun inExecutionOrder(ids: Collection<String>): List<Entry> {
        val rank = mapOf(
            Purpose.COLOR to 0,
            Purpose.RESTORE to 1,
            Purpose.UPSCALE to 2,
            Purpose.SHARPEN to 3,
            Purpose.CUSTOM to 4,
        )
        // distinct : un id en double dans les préférences exécutait le
        // même shader deux fois dans la chaîne.
        return ids.distinct().mapNotNull(::byId).sortedBy { rank[it.purpose] ?: 99 }
    }

    /**
     * Conflits dans une sélection, pour les signaler au lieu de les
     * résoudre en douce. Désactiver automatiquement un shader que
     * l'utilisateur vient de cocher est la pire des réponses : il ne
     * comprend pas pourquoi son choix ne tient pas.
     */
    fun conflicts(ids: Collection<String>): List<Pair<Entry, Entry>> {
        val chosen = ids.distinct().mapNotNull(::byId)
        val out = mutableListOf<Pair<Entry, Entry>>()
        for (i in chosen.indices) {
            for (j in i + 1 until chosen.size) {
                val a = chosen[i]
                val b = chosen[j]
                if (b.id in a.conflictsWith || a.id in b.conflictsWith) out += a to b
            }
        }
        return out
    }

    /**
     * Coût cumulé d'une sélection, exprimé en « rendus plein écran par
     * image ». Au-delà de six, on parle de surchauffe et d'autonomie, pas
     * de qualité.
     */
    fun totalFullscreenPasses(ids: Collection<String>, scaleRatio: Float): Float {
        // Un ratio NaN/négatif (surface pas encore mesurée) donnait un
        // coût NaN affiché tel quel dans les réglages.
        val safeRatio = if (scaleRatio.isFinite()) scaleRatio.coerceIn(0.25f, 8f) else 1f
        var total = 0f
        for (e in inExecutionOrder(ids)) {
            // Une passe rendue à la résolution d'entrée coûte, relativement
            // à l'écran, l'inverse du facteur d'agrandissement.
            val perPass = if (e.outputScale >= 2f) 1f else (1f / maxOf(1f, safeRatio * safeRatio))
            total += e.passes * maxOf(perPass, 0.25f)
        }
        return total
    }
}
