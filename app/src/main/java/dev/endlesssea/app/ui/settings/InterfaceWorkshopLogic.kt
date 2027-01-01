package dev.endlesssea.app.ui.settings

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Logique pure de l'atelier d'interface (ES-023/024/040) : aucun import
 * Android ni Compose, pour rester testable en JVM simple.
 *
 * Tout ce qui dépend du registre de styles est lu dynamiquement par l'UI
 * (`StyleFamilies.all`) ; ce fichier ne contient que des libellés de
 * familles (avec repli sur l'identifiant pour une famille future) et des
 * calculs bornés (contraste, redimensionnement, nommage, rapport).
 */

/** Libellé français d'une famille de styles ; repli = identifiant brut. */
internal fun workshopFamilyLabel(familyId: String): String = when (familyId) {
    "surface" -> "Surface"
    "background" -> "Fond"
    "navbar" -> "Barre de navigation"
    "carousel" -> "Carrousel"
    "home" -> "Accueil"
    "explore" -> "Explorer"
    "search" -> "Recherche"
    "downloads" -> "Téléchargements"
    "card" -> "Cartes"
    "history" -> "Historique"
    "details" -> "Fiche"
    "library" -> "Bibliothèque"
    "player" -> "Lecteur"
    "motion" -> "Animations"
    "typography" -> "Police"
    else -> familyId
}


/**
 * Type d'aperçu mini-rendu d'une famille (chantier H) : chaque famille
 * du registre a le sien, seule une famille future inconnue retombe sur
 * « surface ». Sert de garde-fou testé : ajouter une famille sans
 * aperçu dédié fait échouer le test de couverture.
 */
internal fun workshopPreviewKind(familyId: String): String = when (familyId) {
    "surface", "background", "navbar", "carousel", "home", "card",
    "history", "details", "library", "explore", "search", "downloads",
    "player", "motion", "typography" -> familyId
    else -> "surface"
}

/** Cadre d'aperçu : largeur cible en dp, bornée à l'écran par l'UI. */
internal data class WorkshopPreviewFrame(val id: String, val label: String, val widthDp: Int)

internal val WORKSHOP_PREVIEW_FRAMES: List<WorkshopPreviewFrame> = listOf(
    WorkshopPreviewFrame("phone", "Téléphone", 360),
    WorkshopPreviewFrame("tablet", "Tablette", 600),
    WorkshopPreviewFrame("tv", "TV", 960),
)

/** Largeur d'aperçu effective : jamais plus large que la place disponible. */
internal fun workshopPreviewWidthDp(frame: WorkshopPreviewFrame, availableDp: Int): Int =
    min(frame.widthDp, availableDp.coerceAtLeast(0))

/**
 * Contraste WCAG basique entre deux couleurs ARGB (alpha ignoré).
 * Sert d'avertissement dans l'atelier, pas de certification.
 */
internal object WorkshopContrast {
    /** Seuil AA pour le texte normal. */
    const val AA_NORMAL_TEXT = 4.5

    fun relativeLuminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun ratio(foregroundArgb: Int, backgroundArgb: Int): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun isLow(foregroundArgb: Int, backgroundArgb: Int): Boolean =
        ratio(foregroundArgb, backgroundArgb) < AA_NORMAL_TEXT

    /** « 4,5:1 » — une décimale, virgule française. */
    fun formatRatio(ratio: Double): String {
        val rounded = (ratio * 10).roundToInt() / 10.0
        return rounded.toString().replace('.', ',') + ":1"
    }

    /**
     * §restes-t2 — couleur moyenne d'un échantillon borné de pixels ARGB
     * (fond réel décodé en miniature par l'UI, jamais pleine résolution).
     * Échantillon vide = null. Alpha ignoré, résultat opaque.
     */
    fun averageArgb(pixels: IntArray): Int? {
        if (pixels.isEmpty()) return null
        var r = 0L
        var g = 0L
        var b = 0L
        for (pixel in pixels) {
            r += (pixel shr 16) and 0xFF
            g += (pixel shr 8) and 0xFF
            b += pixel and 0xFF
        }
        val n = pixels.size.toLong()
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or
            ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    /**
     * Couleur de fond effective après assombrissement `bg_dim` (voile noir
     * d'opacité dim % × 0,92, comme le rendu) : le contraste atelier se
     * calcule sur ce que l'utilisateur voit, pas sur l'image brute.
     */
    fun dimmedArgb(argb: Int, dimPercent: Int): Int {
        val factor = 1.0 - (dimPercent.coerceIn(0, 90) / 100.0) * 0.92
        fun channel(shift: Int): Int =
            (((argb shr shift) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(16) shl 16) or
            (channel(8) shl 8) or channel(0)
    }
}

/**
 * Encodages purs des éditeurs de params de l'atelier (§restes-t2) :
 * chaque fonction produit exactement la valeur que le rendu relit.
 */
internal object WorkshopParamsLogic {

    /** CSV des badges visibles après bascule d'un genre (ordre stable). */
    fun toggledBadgesCsv(
        shownParamNames: List<String>,
        allParamNames: List<String>,
        toggled: String,
        enabled: Boolean,
    ): String {
        val shown = shownParamNames.toMutableSet()
        if (enabled) shown += toggled else shown -= toggled
        return allParamNames.filter { it in shown }.joinToString(",")
    }

    /** Coin suivant dans le cycle des coins (bouton de l'éditeur cartes). */
    fun nextCorner(current: String): String {
        val cycle = listOf(
            "top_start", "top_end", "bottom_start", "bottom_end", "none",
        )
        val index = cycle.indexOf(current.trim().lowercase())
        return cycle[(index + 1).mod(cycle.size)]
    }

    fun cornerLabel(corner: String): String = when (corner) {
        "top_start" -> "haut gauche"
        "top_end" -> "haut droite"
        "bottom_start" -> "bas gauche"
        "bottom_end" -> "bas droite"
        "none" -> "masqué"
        else -> corner
    }

    /**
     * `view_by_category` bibliothèque (`cle=variante;…`) après pose d'une
     * vue pour une catégorie ; `global` retire l'entrée (retour au global).
     * Entrées illisibles écartées, ordre stable.
     */
    fun viewByCategoryWith(raw: String?, categoryKey: String, variant: String): String {
        val entries = LinkedHashMap<String, String>()
        raw?.split(';')?.forEach { entry ->
            val parts = entry.split('=', limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                entries[parts[0].trim()] = parts[1].trim().lowercase()
            }
        }
        val key = categoryKey.trim()
        val value = variant.trim().lowercase()
        if (key.isEmpty() || value.isEmpty() || value == "global") {
            entries.remove(key)
        } else {
            entries[key] = value
        }
        return entries.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    /** Vue posée pour une catégorie, ou `global` si absente. */
    fun viewForCategory(raw: String?, categoryKey: String): String {
        raw?.split(';')?.forEach { entry ->
            val parts = entry.split('=', limit = 2)
            if (parts.size == 2 && parts[0].trim() == categoryKey.trim()) {
                return parts[1].trim().lowercase().ifBlank { "global" }
            }
        }
        return "global"
    }

    /**
     * Ordre de blocs fiche après déplacement d'un cran, encodé CSV complet
     * (tous les blocs du groupe, pour un ordre déterministe relu tel quel).
     */
    fun movedBlockOrderCsv(
        currentOrder: List<String>,
        block: String,
        delta: Int,
    ): String {
        val list = currentOrder.toMutableList()
        val from = list.indexOf(block)
        if (from < 0) return currentOrder.joinToString(",")
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to != from) list.add(to, list.removeAt(from))
        return list.joinToString(",")
    }

    /** CSV des blocs masqués après bascule d'un bloc. */
    fun toggledHiddenCsv(hidden: List<String>, block: String, hide: Boolean): String {
        val set = hidden.toMutableSet()
        if (hide) set += block else set -= block
        return set.joinToString(",")
    }
}

/**
 * Rapport d'import d'un profil d'interface `.esui.json` (ES-024).
 * Listes de lignes déjà lisibles (« famille : variante »), produites par
 * le port de transfert ; l'UI ne fait que les afficher.
 */
internal data class UiProfileImportReport(
    /** Axes appliqués tels quels. */
    val applied: List<String> = emptyList(),
    /** Variantes inconnues retombées sur le défaut de leur famille. */
    val fallbacks: List<String> = emptyList(),
    /** Éléments ignorés (famille inconnue, section non transportée…). */
    val ignored: List<String> = emptyList(),
    /** Erreurs ayant empêché tout ou partie de l'import. */
    val errors: List<String> = emptyList(),
) {
    val isEmpty: Boolean
        get() = applied.isEmpty() && fallbacks.isEmpty() &&
            ignored.isEmpty() && errors.isEmpty()
}

/** Lignes d'affichage du rapport, sections vides omises. */
internal fun formatUiProfileImportReport(report: UiProfileImportReport): List<String> {
    if (report.isEmpty) return listOf("Aucun axe à appliquer.")
    val lines = mutableListOf<String>()
    fun section(title: String, items: List<String>) {
        if (items.isEmpty()) return
        lines += "$title (${items.size}) :"
        items.forEach { lines += "• $it" }
    }
    section("Appliqués", report.applied)
    section("Inconnus, repli sur le défaut", report.fallbacks)
    section("Ignorés", report.ignored)
    section("Erreurs", report.errors)
    return lines
}

/**
 * Logique pure du fond personnalisé copié localement (ES-040) :
 * bornes de redimensionnement et nommage stable par profil.
 */
internal object CustomBackgroundLogic {
    /** Plus grand côté conservé, en pixels. */
    const val MAX_DIMENSION_PX = 1920

    /** Dossier interne (filesDir) des copies locales. */
    const val DIRECTORY_NAME = "custom_backgrounds"

    /**
     * Dimensions après bornage : jamais d'agrandissement, ratio conservé,
     * au moins 1 px par côté. Entrées invalides (≤ 0) rendues telles quelles
     * bornées à 1 pour que l'appelant échoue proprement en amont.
     */
    fun boundedDimensions(
        width: Int,
        height: Int,
        maxDimension: Int = MAX_DIMENSION_PX,
    ): Pair<Int, Int> {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val longest = max(w, h)
        if (longest <= maxDimension) return w to h
        val scale = maxDimension.toDouble() / longest
        return max(1, (w * scale).roundToInt()) to max(1, (h * scale).roundToInt())
    }

    /**
     * Facteur d'échantillonnage BitmapFactory (puissance de 2) pour décoder
     * sans charger une image pleine résolution en mémoire : le résultat
     * reste ≥ la cible bornée quand c'est possible, puis l'appelant
     * redimensionne finement vers [boundedDimensions].
     */
    fun sampleSizeFor(width: Int, height: Int, maxDimension: Int = MAX_DIMENSION_PX): Int {
        var sample = 1
        var w = width.coerceAtLeast(1)
        var h = height.coerceAtLeast(1)
        while (w / 2 >= maxDimension || h / 2 >= maxDimension) {
            // Ne diviser que si le côté dominant reste au-dessus de la cible :
            // sinon on dégraderait une image déjà proche de la borne.
            if (max(w, h) / 2 < maxDimension) break
            w /= 2
            h /= 2
            sample *= 2
            if (sample >= 64) break
        }
        return sample
    }

    /** Identifiant de profil sûr pour un nom de fichier (jamais vide). */
    fun sanitizeProfileId(profileId: String?): String {
        val clean = profileId.orEmpty()
            .lowercase()
            .map { c -> if (c.isLetterOrDigit() || c == '-' || c == '_') c else '_' }
            .joinToString("")
            .trim('_', '-')
            .take(48)
        return clean.ifBlank { "global" }
    }

    /**
     * Nom stable de la copie locale : un fichier par profil, écrasé au
     * nouveau choix. JPEG sauf transparence (PNG), le réencodage retirant
     * au passage les métadonnées EXIF.
     */
    fun fileNameFor(profileId: String?, hasAlpha: Boolean): String =
        "bg_" + sanitizeProfileId(profileId) + if (hasAlpha) ".png" else ".jpg"

    /** Vrai si l'URI désigne une copie locale gérée par l'atelier. */
    fun isLocalCopyUri(uri: String?): Boolean {
        if (uri.isNullOrBlank()) return false
        return uri.startsWith("file:") && uri.contains("/$DIRECTORY_NAME/")
    }
}
