package dev.endlesssea.app.ui.config

import dev.endlesssea.app.ui.styles.StyleFamilies
import dev.endlesssea.app.ui.styles.StyleRegistry

/**
 * §chantier H — diff d'axes d'interface, logique pure.
 *
 * Sert aux aperçus « avant application » de l'atelier et de la galerie
 * de presets : pour chaque axe, on sait dire si le candidat **change**
 * par rapport à la valeur actuelle, et s'il s'écarte du **défaut** de la
 * famille (défaut effectif du résolveur, pas seulement celui du
 * registre). Le résumé d'un preset liste les axes qui vont changer
 * (`actuel → preset`), ceux déjà conformes et ceux que le preset ne
 * touche pas (conservés) — avant tout clic sur « Tout appliquer ».
 *
 * Aucun import Android/Compose : testable en JVM simple.
 */

/** État d'un candidat d'axe par rapport à l'actuel et au défaut. */
enum class UiAxisBadge {
    /** Candidat = valeur actuelle (et différente du défaut). */
    CURRENT,

    /** Candidat = valeur actuelle = défaut de la famille. */
    CURRENT_DEFAULT,

    /** Candidat différent de l'actuel, égal au défaut (retour au défaut). */
    CHANGED_TO_DEFAULT,

    /** Candidat différent de l'actuel et du défaut : vrai changement. */
    MODIFIED,
}

/** Diff d'un axe : actuel, candidat, défaut — tous normalisés. */
data class UiAxisChange(
    val familyId: String,
    val currentVariant: String,
    val candidateVariant: String,
    val defaultVariant: String,
) {
    val changesCurrent: Boolean get() = candidateVariant != currentVariant
    val differsFromDefault: Boolean get() = candidateVariant != defaultVariant
    val currentDiffersFromDefault: Boolean get() = currentVariant != defaultVariant

    val badge: UiAxisBadge
        get() = when {
            !changesCurrent && !differsFromDefault -> UiAxisBadge.CURRENT_DEFAULT
            !changesCurrent -> UiAxisBadge.CURRENT
            !differsFromDefault -> UiAxisBadge.CHANGED_TO_DEFAULT
            else -> UiAxisBadge.MODIFIED
        }
}

/**
 * Diff d'un axe candidat. Les trois valeurs sont normalisées par le
 * résolveur (alias résolus, inconnu = défaut effectif) : un candidat
 * inconnu ne produit jamais un faux « modifié ».
 */
fun uiAxisChange(
    family: StyleRegistry,
    currentVariant: String?,
    candidateVariant: String?,
): UiAxisChange = UiAxisChange(
    familyId = family.familyId,
    currentVariant = UiConfigResolver.normalize(family, currentVariant),
    candidateVariant = UiConfigResolver.normalize(family, candidateVariant),
    defaultVariant = UiConfigResolver.effectiveDefault(family),
)

/** Résumé d'application d'un preset, calculé avant application. */
data class UiPresetChangeSummary(
    /** Axes spécifiés par le preset qui vont changer, ordre du registre. */
    val changed: List<UiAxisChange>,
    /** Axes spécifiés déjà conformes à la valeur actuelle. */
    val alreadyConforming: List<UiAxisChange>,
    /** Familles connues que le preset ne spécifie pas : conservées telles quelles. */
    val keptFamilyIds: List<String>,
    /** Familles du preset inconnues du registre : ignorées à l'application. */
    val unknownFamilyIds: List<String>,
) {
    val hasChanges: Boolean get() = changed.isNotEmpty()
    val specifiedCount: Int get() = changed.size + alreadyConforming.size
}

/**
 * Diff complet d'un preset contre la config actuelle résolue.
 * [currentChoices] = `ResolvedUiConfig.choices` (complet) ; une famille
 * absente est traitée comme son défaut effectif.
 */
fun uiPresetChangeSummary(
    currentChoices: Map<String, String>,
    preset: UiPreset,
    families: List<StyleRegistry> = StyleFamilies.all,
): UiPresetChangeSummary {
    val changed = mutableListOf<UiAxisChange>()
    val conforming = mutableListOf<UiAxisChange>()
    val kept = mutableListOf<String>()
    for (family in families) {
        val candidate = preset.choices[family.familyId]
        if (candidate == null) {
            kept += family.familyId
            continue
        }
        val change = uiAxisChange(family, currentChoices[family.familyId], candidate)
        if (change.changesCurrent) changed += change else conforming += change
    }
    val knownIds = families.mapTo(mutableSetOf()) { it.familyId }
    val unknown = preset.choices.keys.filter { it !in knownIds }.sorted()
    return UiPresetChangeSummary(
        changed = changed,
        alreadyConforming = conforming,
        keptFamilyIds = kept,
        unknownFamilyIds = unknown,
    )
}
