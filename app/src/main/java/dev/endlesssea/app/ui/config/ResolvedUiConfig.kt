package dev.endlesssea.app.ui.config

/**
 * §es-020 — config d'interface **resolue**: complete (chaque famille
 * connue a une variante valide), immuable, jamais persistee.
 *
 * Produite uniquement par [UiConfigResolver.resolve] a partir d'un
 * [UiProfileDocument]. Diffusee par [LocalUiConfig]; les composants
 * lisent cette config plutot que des flows epars. En tranche 1 elle est
 * fournie en mode invisible : aucun rendu ne la consomme encore, les
 * reglages legacy restent la source visible, et le miroir legacy garantit
 * le rollback. Les phases suivantes brancheront les rendus famille par
 * famille sur ces valeurs.
 *
 * Tranche 2 : familles home/explore/search/downloads ajoutees ; un
 * document anterieur sans ces familles resout sur leurs defauts
 * (standard/grid/grouped/cards, rendus actuels verifies).
 */
data class ResolvedUiConfig(
    /** famille -> variante valide (normalisee, repli par famille). */
    val choices: Map<String, String>,
    /** famille -> parametres fusionnes (preset puis surcharges). */
    val params: Map<String, Map<String, String>> = emptyMap(),
    /** charges legacy opaques, transportees pour le miroir. */
    val preserved: Map<String, String> = emptyMap(),
    val basePresetId: String? = null,
    /** ecarts au preset de base, vide si conforme ou sans preset. */
    val deviations: List<UiDeviation> = emptyList(),
) {
    operator fun get(familyId: String): String? = choices[familyId]

    fun param(familyId: String, key: String): String? = params[familyId]?.get(key)

    fun paramInt(familyId: String, key: String, default: Int): Int =
        param(familyId, key)?.toIntOrNull() ?: default

    fun paramFloat(familyId: String, key: String, default: Float): Float =
        param(familyId, key)?.toFloatOrNull() ?: default

    fun paramBoolean(familyId: String, key: String, default: Boolean): Boolean =
        param(familyId, key)?.toBooleanStrictOrNull() ?: default

    /** Vrai si un preset de base est connu et qu'au moins un axe en devie. */
    val isCustomized: Boolean get() = basePresetId != null && deviations.isNotEmpty()

    // Acces nommes aux familles connues (variantes deja rendues en 2.0.29).
    val surface: String get() = choices.getValue("surface")
    val background: String get() = choices.getValue("background")
    val navbar: String get() = choices.getValue("navbar")
    val carousel: String get() = choices.getValue("carousel")
    val card: String get() = choices.getValue("card")
    val history: String get() = choices.getValue("history")
    val details: String get() = choices.getValue("details")
    val library: String get() = choices.getValue("library")
    val player: String get() = choices.getValue("player")
    val motion: String get() = choices.getValue("motion")
    val typography: String get() = choices.getValue("typography")
    // Familles tranche 2 (P2) : toujours presentes apres resolution,
    // un ancien document sans ces familles resout sur leurs defauts.
    val home: String get() = choices.getValue("home")
    val explore: String get() = choices.getValue("explore")
    val search: String get() = choices.getValue("search")
    val downloads: String get() = choices.getValue("downloads")
}

/** Un axe dont la variante resolue differe de celle du preset compare. */
data class UiDeviation(
    val familyId: String,
    val presetVariant: String,
    val currentVariant: String,
)
