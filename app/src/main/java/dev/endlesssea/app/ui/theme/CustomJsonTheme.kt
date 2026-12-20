package dev.endlesssea.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * §personnalisation — thème importé depuis un fichier JSON.
 *
 * Transposition du `CustomJsonTheme` de Dartotsu, qui laisse l'utilisateur
 * déposer un `theme.json` décrivant un `ColorScheme`. Deux partis pris y
 * sont repris tels quels, parce qu'ils font toute la différence entre un
 * import utilisable et un import qui casse l'application :
 *
 *  1. **Repli clé par clé.** Un thème partiel est parfaitement valable : les
 *     clés absentes gardent la valeur du thème courant. On ne demande pas à
 *     l'utilisateur de fournir les trente-cinq couleurs d'un `ColorScheme`
 *     pour en changer trois.
 *  2. **Une clé illisible est ignorée, elle n'annule pas l'import.** Un
 *     fichier écrit à la main contient des fautes ; le reste doit s'appliquer
 *     quand même. Les clés rejetées sont rendues dans [ThemeImportResult]
 *     pour être affichées, plutôt que tues.
 *
 * Point d'insertion volontaire : le résultat se substitue au `baseScheme` de
 * [resolveEndlessSeaColorScheme], **en amont** de l'accent, de l'éclaircissement
 * et de `enforceAccessibilityContrast`. Un thème importé reste donc soumis au
 * contrôle de contraste d'accessibilité : un fichier mal fichu ne peut pas
 * produire du texte illisible.
 */

/** Résultat d'un import : le thème obtenu, et ce qui a été écarté. */
data class ThemeImportResult(
    /** Schéma obtenu, déjà fusionné avec le thème de départ. */
    val scheme: ColorScheme,
    /** Noms des couleurs effectivement reprises du fichier. */
    val applied: List<String> = emptyList(),
    /** Clés présentes mais illisibles, avec la raison. */
    val rejected: Map<String, String> = emptyMap(),
    /** Nom du thème, si le fichier en déclare un. */
    val name: String? = null,
) {
    val appliedCount: Int get() = applied.size
    val isEmpty: Boolean get() = applied.isEmpty()
}

/** Échec d'import : le fichier n'est pas exploitable du tout. */
class ThemeImportException(message: String) : Exception(message)

object CustomJsonTheme {

    /**
     * Longueur maximale acceptée, pour ne pas tenter de lire un fichier de
     * plusieurs mégaoctets choisi par erreur.
     */
    const val MAX_INPUT_LENGTH = 64 * 1024

    /**
     * Couleurs reconnues. Les noms correspondent à ceux de `ColorScheme`,
     * donc à ceux qu'emploient les générateurs de thème Material courants.
     */
    private val SETTERS: Map<String, (ColorScheme, Color) -> ColorScheme> = mapOf(
        "primary" to { s, c -> s.copy(primary = c) },
        "onPrimary" to { s, c -> s.copy(onPrimary = c) },
        "primaryContainer" to { s, c -> s.copy(primaryContainer = c) },
        "onPrimaryContainer" to { s, c -> s.copy(onPrimaryContainer = c) },
        "inversePrimary" to { s, c -> s.copy(inversePrimary = c) },
        "secondary" to { s, c -> s.copy(secondary = c) },
        "onSecondary" to { s, c -> s.copy(onSecondary = c) },
        "secondaryContainer" to { s, c -> s.copy(secondaryContainer = c) },
        "onSecondaryContainer" to { s, c -> s.copy(onSecondaryContainer = c) },
        "tertiary" to { s, c -> s.copy(tertiary = c) },
        "onTertiary" to { s, c -> s.copy(onTertiary = c) },
        "tertiaryContainer" to { s, c -> s.copy(tertiaryContainer = c) },
        "onTertiaryContainer" to { s, c -> s.copy(onTertiaryContainer = c) },
        "background" to { s, c -> s.copy(background = c) },
        "onBackground" to { s, c -> s.copy(onBackground = c) },
        "surface" to { s, c -> s.copy(surface = c) },
        "onSurface" to { s, c -> s.copy(onSurface = c) },
        "surfaceVariant" to { s, c -> s.copy(surfaceVariant = c) },
        "onSurfaceVariant" to { s, c -> s.copy(onSurfaceVariant = c) },
        "surfaceTint" to { s, c -> s.copy(surfaceTint = c) },
        "inverseSurface" to { s, c -> s.copy(inverseSurface = c) },
        "inverseOnSurface" to { s, c -> s.copy(inverseOnSurface = c) },
        "error" to { s, c -> s.copy(error = c) },
        "onError" to { s, c -> s.copy(onError = c) },
        "errorContainer" to { s, c -> s.copy(errorContainer = c) },
        "onErrorContainer" to { s, c -> s.copy(onErrorContainer = c) },
        "outline" to { s, c -> s.copy(outline = c) },
        "outlineVariant" to { s, c -> s.copy(outlineVariant = c) },
        "scrim" to { s, c -> s.copy(scrim = c) },
        "surfaceBright" to { s, c -> s.copy(surfaceBright = c) },
        "surfaceDim" to { s, c -> s.copy(surfaceDim = c) },
        "surfaceContainer" to { s, c -> s.copy(surfaceContainer = c) },
        "surfaceContainerHigh" to { s, c -> s.copy(surfaceContainerHigh = c) },
        "surfaceContainerHighest" to { s, c -> s.copy(surfaceContainerHighest = c) },
        "surfaceContainerLow" to { s, c -> s.copy(surfaceContainerLow = c) },
        "surfaceContainerLowest" to { s, c -> s.copy(surfaceContainerLowest = c) },
    )

    /** Noms de couleurs reconnus, pour la documentation et les tests. */
    val supportedKeys: Set<String> get() = SETTERS.keys

    /**
     * Normalise un nom de couleur : `on_primary`, `on-primary`, `OnPrimary`
     * et `onPrimary` désignent la même chose. Les fichiers trouvés en ligne
     * emploient les trois conventions.
     */
    internal fun canonicalKey(raw: String): String? {
        val compact = raw.trim().replace("_", "").replace("-", "").replace(" ", "").lowercase()
        return SETTERS.keys.firstOrNull { it.lowercase() == compact }
    }

    /**
     * Lit une couleur écrite `#RRGGBB`, `#AARRGGBB`, `RRGGBB`, `0xAARRGGBB`
     * ou `#RGB`. Sans canal alpha, la couleur est rendue **opaque** — c'est
     * le `FF…` ajouté par Dartotsu, sans quoi `#RRGGBB` donnerait une
     * couleur totalement transparente, donc un écran noir.
     */
    internal fun parseColor(raw: String): Color? {
        var hex = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X").trim()
        if (hex.isEmpty() || !hex.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) return null
        // #RGB -> #RRGGBB
        if (hex.length == 3) hex = hex.map { "$it$it" }.joinToString("")
        hex = when (hex.length) {
            6 -> "FF$hex"
            8 -> hex
            else -> return null
        }
        val value = hex.toLongOrNull(16) ?: return null
        // Color(Long) attend un 0xAARRGGBB.
        return Color(value)
    }

    /**
     * Applique un document JSON sur [base].
     *
     * Accepte soit un objet plat de couleurs, soit un objet contenant
     * `colors` / `colorScheme` / `scheme` — les trois formes rencontrées
     * dans les thèmes publiés. Un champ `name` facultatif est repris.
     *
     * @throws ThemeImportException si le document n'est pas un objet JSON
     *   lisible, ou s'il est vide de toute couleur reconnue.
     */
    fun apply(json: String, base: ColorScheme): ThemeImportResult {
        if (json.isBlank()) throw ThemeImportException("Le fichier est vide.")
        if (json.length > MAX_INPUT_LENGTH) {
            throw ThemeImportException("Le fichier est trop volumineux pour un thème.")
        }
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw ThemeImportException("Ce fichier n'est pas du JSON valide.")
        }

        val holder = listOf("colors", "colorScheme", "scheme", "palette")
            .firstOrNull { root.optJSONObject(it) != null }
            ?.let { root.getJSONObject(it) }
            ?: root

        var scheme = base
        val applied = mutableListOf<String>()
        val rejected = linkedMapOf<String, String>()

        for (rawKey in holder.keys()) {
            if (rawKey == "name" || rawKey == "dark" || rawKey == "isDark") continue
            val key = canonicalKey(rawKey)
            if (key == null) {
                rejected[rawKey] = "couleur inconnue"
                continue
            }
            val rawValue = holder.opt(rawKey)
            val text = when (rawValue) {
                is String -> rawValue
                is Number -> "#" + java.lang.Long.toHexString(rawValue.toLong())
                else -> null
            }
            if (text == null) {
                rejected[rawKey] = "valeur non textuelle"
                continue
            }
            val color = parseColor(text)
            if (color == null) {
                rejected[rawKey] = "couleur illisible : $text"
                continue
            }
            scheme = SETTERS.getValue(key)(scheme, color)
            applied += key
        }

        if (applied.isEmpty()) {
            throw ThemeImportException(
                "Aucune couleur reconnue dans ce fichier. " +
                    "Attendu par exemple : { \"primary\": \"#4F8DF7\" }",
            )
        }

        val name = root.optString("name").takeIf { it.isNotBlank() }
        return ThemeImportResult(scheme = scheme, applied = applied, rejected = rejected, name = name)
    }

    /**
     * Sérialise un schéma, pour que l'utilisateur puisse **exporter** son
     * thème courant, le retoucher, et le réimporter. Sans cet aller-retour
     * l'import reste réservé à qui sait écrire un thème de zéro.
     */
    fun export(scheme: ColorScheme, name: String? = null): String {
        val o = JSONObject()
        if (!name.isNullOrBlank()) o.put("name", name)
        val colors = JSONObject()
        for (key in SETTERS.keys) {
            colors.put(key, toHex(colorOf(scheme, key)))
        }
        o.put("colors", colors)
        return o.toString(2)
    }

    /** `#AARRGGBB` en majuscules. */
    internal fun toHex(color: Color): String {
        // Passer par les composantes plutot que par le champ `value` empaquete :
        // celui-ci encode aussi l'espace colorimetrique, un decalage de bits y
        // serait juste par hasard.
        fun c(f: Float) = (f.coerceIn(0f, 1f) * 255f).roundToInt()
        return "#%02X%02X%02X%02X".format(c(color.alpha), c(color.red), c(color.green), c(color.blue))
    }

    private fun colorOf(s: ColorScheme, key: String): Color = when (key) {
        "primary" -> s.primary
        "onPrimary" -> s.onPrimary
        "primaryContainer" -> s.primaryContainer
        "onPrimaryContainer" -> s.onPrimaryContainer
        "inversePrimary" -> s.inversePrimary
        "secondary" -> s.secondary
        "onSecondary" -> s.onSecondary
        "secondaryContainer" -> s.secondaryContainer
        "onSecondaryContainer" -> s.onSecondaryContainer
        "tertiary" -> s.tertiary
        "onTertiary" -> s.onTertiary
        "tertiaryContainer" -> s.tertiaryContainer
        "onTertiaryContainer" -> s.onTertiaryContainer
        "background" -> s.background
        "onBackground" -> s.onBackground
        "surface" -> s.surface
        "onSurface" -> s.onSurface
        "surfaceVariant" -> s.surfaceVariant
        "onSurfaceVariant" -> s.onSurfaceVariant
        "surfaceTint" -> s.surfaceTint
        "inverseSurface" -> s.inverseSurface
        "inverseOnSurface" -> s.inverseOnSurface
        "error" -> s.error
        "onError" -> s.onError
        "errorContainer" -> s.errorContainer
        "onErrorContainer" -> s.onErrorContainer
        "outline" -> s.outline
        "outlineVariant" -> s.outlineVariant
        "scrim" -> s.scrim
        "surfaceBright" -> s.surfaceBright
        "surfaceDim" -> s.surfaceDim
        "surfaceContainer" -> s.surfaceContainer
        "surfaceContainerHigh" -> s.surfaceContainerHigh
        "surfaceContainerHighest" -> s.surfaceContainerHighest
        "surfaceContainerLow" -> s.surfaceContainerLow
        "surfaceContainerLowest" -> s.surfaceContainerLowest
        else -> s.primary
    }
}
