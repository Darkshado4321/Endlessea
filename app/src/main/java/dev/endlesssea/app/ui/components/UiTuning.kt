package dev.endlesssea.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.endlesssea.app.ui.config.LocalUiConfig
import dev.endlesssea.app.ui.config.ResolvedUiConfig
import dev.endlesssea.app.ui.styles.StyleFamilies
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Paramètres visuels globaux en direct (alimentés par [dev.endlesssea.app.di.AppPrefs],
 * lus par les composants « verre », les cartes et la barre sans injection Hilt).
 *
 * IMPORTANT : l'application pousse ici les valeurs persistées au démarrage
 * (voir MainActivity), donc aucun accès disque au composable.
 *
 * Tranche 2 : alimentation depuis le modèle composable —
 * [UiTuning.applyResolvedConfig] pousse une [ResolvedUiConfig] dans les
 * mêmes flows, [UiTuning.cardSpecFor] (surcharge config) et
 * [rememberCardSpec] donnent le spec carte depuis `LocalUiConfig`, avec
 * repli legacy exact quand la config est celle des défauts sans
 * migration (voir [UiTuning.cardSpecFor]). Les appels existants sont
 * inchangés.
 */
data class GlassSnapshot(
    val glassOverlay: Int = 12,
    val glassScrim: Int = 25,
    val glassTint: Long? = null,
    val liquid: Int = 40,
    val radius: Float = 1f,
    val borders: Int = 18,
    val glassEnabled: Boolean = true,
    val interfaceStyle: String = "endless_sea",
    /** Multiplicateur de flou des halos (réglage « Multiplicateur de flou »). */
    val blur: Float = 1f,
)

/**
 * §chantier-C — diffusion des halos selon le multiplicateur de flou.
 *
 * Le curseur « Multiplicateur de flou » (Paramètres, Lumière) écrivait
 * [UiTuning.blur] sans qu'aucun rendu ne le lise : réglage fantôme.
 * Il agit désormais sur les halos du fond liquide et du verre : plus
 * de flou = halo plus large et plus dilué, moins de flou = halo
 * resserré et plus présent. Multiplicateur 1 (défaut) = rendu exact
 * d'avant, échelles bornées pour rester lisible aux extrêmes.
 * Logique pure, testée sans Android.
 */
object HaloBlurLogic {
    /** Échelle de rayon du halo ; 1 au défaut, bornée aux extrêmes. */
    fun radiusScale(multiplier: Float): Float {
        val m = multiplier.coerceIn(0f, 5f)
        return (0.35f + 0.65f * m).coerceIn(0.35f, 3.6f)
    }

    /** Échelle d'opacité du halo : la diffusion dilue la lumière. */
    fun alphaScale(multiplier: Float): Float {
        val m = multiplier.coerceIn(0f, 5f)
        return (1f / (0.55f + 0.45f * m)).coerceIn(0.3f, 1.6f)
    }
}

object UiTuning {
    private val _glassOverlay = MutableStateFlow(12)
    private val _glassScrim = MutableStateFlow(25)
    private val _cardStyle = MutableStateFlow("portrait")
    private val _glassTint = MutableStateFlow<Long?>(null)
    private val _liquid = MutableStateFlow(40)
    private val _bloom = MutableStateFlow(false)

    // §interface — multiplicateurs de la page « Interface »
    private val _glow = MutableStateFlow(1f)
    private val _radius = MutableStateFlow(1f)
    private val _blur = MutableStateFlow(1f)
    private val _roundness = MutableStateFlow(1f)
    private val _cardAnimation = MutableStateFlow(true)
    private val _carouselStyle = MutableStateFlow("classic")
    private val _historyCardStyle = MutableStateFlow("bootiful")
    private val _animations = MutableStateFlow(true)
    private val _borders = MutableStateFlow(18)
    private val _glassEnabled = MutableStateFlow(true)
    private val _cardScale = MutableStateFlow(1f)
    private val _cardGap = MutableStateFlow(14)
    private val _logoScale = MutableStateFlow(1.9f)
    private val _posterShape = MutableStateFlow("portrait")
    private val _seasonPosterShape = MutableStateFlow("portrait")
    private val _localPosterShape = MutableStateFlow("portrait")
    private val _interfaceStyle = MutableStateFlow("endless_sea")
    private val _showRowSourceIcons = MutableStateFlow(false)
    private val _spoilerLevel = MutableStateFlow("OFF")
    private val _autoTranslate = MutableStateFlow(false)
    private val _glassSnapshot = MutableStateFlow(GlassSnapshot())
    val glassSnapshot: StateFlow<GlassSnapshot> = _glassSnapshot

    private fun syncGlassSnapshot() {
        _glassSnapshot.value = GlassSnapshot(
            glassOverlay = _glassOverlay.value,
            glassScrim = _glassScrim.value,
            glassTint = _glassTint.value,
            liquid = _liquid.value,
            radius = _radius.value,
            borders = _borders.value,
            glassEnabled = _glassEnabled.value,
            interfaceStyle = _interfaceStyle.value,
            blur = _blur.value,
        )
    }

    /** Opacité de la couche « verre » (%) — 0 (invisible).. 30 (laiteux). Défaut 12. */
    val glassOverlay: StateFlow<Int> = _glassOverlay

    /** Intensité du flou simulé = assombrissement du fond derrière la carte (%) — 0..100. Défaut 25. */
    val glassScrim: StateFlow<Int> = _glassScrim

    /** Style des cartes : "portrait" | "exotic" | "minimal_exotic" | "modern". */
    val cardStyle: StateFlow<String> = _cardStyle

    /** Variante Glass §24 : ARGB de teinte dominante du verre (null = neutre auto). */
    val glassTint: StateFlow<Long?> = _glassTint

    /** §verre-liquide : intensité du reflet « liquide » (0..100, défaut 40). */
    val liquid: StateFlow<Int> = _liquid

    /** §theme : halos amplifiés du fond liquide. */
    val bloom: StateFlow<Boolean> = _bloom

    /** Multiplicateur de halo lumineux des éléments (0..5). */
    val glow: StateFlow<Float> = _glow

    /** Multiplicateur du rayon des coins de l'interface (0..5). */
    val radius: StateFlow<Float> = _radius

    /** Multiplicateur de flou des halos (0..5). */
    val blur: StateFlow<Float> = _blur

    /** Multiplicateur d'arrondi des cartes média (0..5). */
    val roundness: StateFlow<Float> = _roundness

    /** Animation d'appui sur les cartes média. */
    val cardAnimation: StateFlow<Boolean> = _cardAnimation

    /** Carrousel d'accueil : "classic" | "portrait". */
    val carouselStyle: StateFlow<String> = _carouselStyle

    /** Cartes d'historique : variante du registre `history` (défaut "bootiful"). */
    val historyCardStyle: StateFlow<String> = _historyCardStyle

    /** Animations globales (défilement auto des carrousels, transitions). */
    val animations: StateFlow<Boolean> = _animations

    /** §bordures : force des liserés (0 = aucun liseré nulle part, 100 = marqués). */
    val borders: StateFlow<Int> = _borders
    val glassEnabled: StateFlow<Boolean> = _glassEnabled
    /** 0.75 = fiches plus petites, 1.6 = plus grandes. */
    val cardScale: StateFlow<Float> = _cardScale

    /**
     * §personnalisation : reglages fins de la carte, au format JSON
     * (voir [CardStyleSpec]). Vide = on suit le prereglage du style.
     */
    private val _cardSpecJson = MutableStateFlow("")
    val cardSpecJson: StateFlow<String> = _cardSpecJson

    /**
     * Cache du spec parsé : `cardSpecFor` est appelé par chaque carte à
     * chaque recomposition ; sans cache, le JSON était re-parsé par item
     * (ES-165). Une seule entrée suffit : le réglage est global, et un
     * changement de JSON invalide naturellement par comparaison de chaîne.
     * Les préréglages, immuables, sont eux aussi mémoïsés par style.
     */
    private val cardSpecLock = Any()
    @Volatile private var cachedSpecJson: String? = null
    @Volatile private var cachedParsedSpec: CardStyleSpec? = null
    private val presetSpecCache = HashMap<String, CardStyleSpec>()

    fun updateCardSpecJson(json: String) { _cardSpecJson.value = json }

    private fun presetSpec(style: String): CardStyleSpec = synchronized(cardSpecLock) {
        presetSpecCache.getOrPut(style) { specForStyle(style) }
    }

    /**
     * Spec de préréglage par style. Styles historiques : valeurs exactes
     * de [CardStyleSpec.forPreset] (non-régression). Variantes tranche 2 :
     * dérivées ici d'un préréglage proche, `preset` = nouvel identifiant,
     * pour que le réglage fin et le rendu les distinguent.
     */
    private fun specForStyle(style: String): CardStyleSpec = when (style) {
        "landscape_rich" -> CardStyleSpec.forPreset("modern").copy(
            preset = "landscape_rich", width = 220f, posterHeight = 124f,
            captionHeight = 56f, titleLines = 1,
        )
        "dense_library" -> CardStyleSpec.forPreset("portrait").copy(
            preset = "dense_library", width = 104f, posterHeight = 156f,
            captionHeight = 44f, titleLines = 1, compact = true,
        )
        "m3_expressive" -> CardStyleSpec.forPreset("portrait").copy(
            preset = "m3_expressive", width = 132f, posterHeight = 198f,
            captionHeight = 60f, roundness = 1.6f,
        )
        "glass" -> CardStyleSpec.forPreset("minimal_exotic").copy(
            preset = "glass", roundness = 1.3f,
        )
        "poster_meta" -> CardStyleSpec.forPreset("portrait").copy(
            preset = "poster_meta", width = 120f, posterHeight = 180f,
            captionHeight = 72f, showSubtitle = true,
        )
        else -> CardStyleSpec.forPreset(style)
    }

    private fun parsedSpec(raw: String): CardStyleSpec {
        cachedParsedSpec?.let { if (cachedSpecJson == raw) return it }
        return synchronized(cardSpecLock) {
            val hit = cachedParsedSpec
            if (hit != null && cachedSpecJson == raw) {
                hit
            } else {
                CardStyleSpec.fromJson(raw).also {
                    cachedSpecJson = raw
                    cachedParsedSpec = it
                }
            }
        }
    }

    /**
     * Carte effective pour un style donne.
     *
     * Le reglage fin n'est retenu que s'il porte sur le style actuellement
     * choisi : sans cette garde, regler finement la carte « Liste » puis
     * repasser en « Portrait net » appliquerait au portrait une largeur de
     * 560 dp, et la grille n'afficherait plus qu'une colonne.
     */
    fun cardSpecFor(style: String): CardStyleSpec {
        val raw = _cardSpecJson.value
        if (raw.isBlank()) return presetSpec(style)
        val parsed = parsedSpec(raw)
        return if (parsed.preset == style) parsed else presetSpec(style)
    }
    // ------------------------------------------------------------------
    // Tranche 2 : alimentation depuis ResolvedUiConfig (LocalUiConfig)
    // ------------------------------------------------------------------

    @Volatile private var cachedConfigSpecKey: String? = null
    @Volatile private var cachedConfigSpec: CardStyleSpec? = null

    /**
     * Vrai si [config] est la résolution d'un document vide (défauts
     * effectifs, aucun paramètre, aucune charge préservée, aucun preset) :
     * rien n'a été migré ni choisi, le legacy reste la source exacte.
     */
    fun isDefaultConfig(config: ResolvedUiConfig): Boolean =
        config.basePresetId == null && config.params.isEmpty() &&
            config.preserved.isEmpty() &&
            StyleFamilies.all.all { family ->
                val expected =
                    if (family.familyId == "navbar") "reference" else family.defaultId
                config.choices[family.familyId] == expected
            }

    /**
     * Spec carte effectif pour une config résolue. Le réglage fin vient
     * de `preserved["card_spec_json"]` s'il est présent (migration), sinon
     * du flow legacy [cardSpecJson]; il n'est retenu que s'il porte sur
     * le style résolu (même garde que [cardSpecFor] par style). Config =
     * défauts sans migration : repli legacy exact
     * (`cardSpecFor(cardStyle.value)`). Résultat mis en cache par
     * (style, JSON) : aucun re-parse par item.
     */
    fun cardSpecFor(config: ResolvedUiConfig): CardStyleSpec {
        if (isDefaultConfig(config)) return cardSpecFor(_cardStyle.value)
        val style = config.card
        val raw = config.preserved["card_spec_json"] ?: _cardSpecJson.value
        val key = style + "\u0000" + raw
        cachedConfigSpec?.let { if (cachedConfigSpecKey == key) return it }
        val spec = if (raw.isBlank()) {
            presetSpec(style)
        } else {
            val parsed = parsedSpec(raw)
            if (parsed.preset == style) parsed else presetSpec(style)
        }
        synchronized(cardSpecLock) {
            cachedConfigSpecKey = key
            cachedConfigSpec = spec
        }
        return spec
    }

    /** Paramètres résolus d'une famille (vide si aucun), sans parsing. */
    fun paramsFor(config: ResolvedUiConfig, familyId: String): Map<String, String> =
        config.params[familyId].orEmpty()

    /**
     * Pousse une config résolue (celle du repository, migrée) dans les
     * flows existants : choix carte/carrousel/historique/surface/
     * animations + paramètres présents. Un paramètre absent laisse le
     * flow legacy intact. Ne pas appeler avec une config par défaut
     * fabriquée à la main par-dessus un legacy personnalisé : c'est la
     * config du repository (migration = état legacy exact) qui fait foi.
     */
    fun applyResolvedConfig(config: ResolvedUiConfig) {
        _cardStyle.value = config.card
        _carouselStyle.value = config.carousel
        _historyCardStyle.value = config.history
        updateInterfaceStyle(config.surface)
        _animations.value = config.motion != "disabled"
        config.preserved["card_spec_json"]?.let { _cardSpecJson.value = it }
        fun intParam(family: String, key: String): Int? =
            config.param(family, key)?.toIntOrNull()
        fun floatParam(family: String, key: String): Float? =
            config.param(family, key)?.toFloatOrNull()
        fun boolParam(family: String, key: String): Boolean? =
            config.param(family, key)?.toBooleanStrictOrNull()
        intParam("surface", "glass_overlay")?.let { _glassOverlay.value = it.coerceIn(0, 30) }
        intParam("surface", "glass_scrim")?.let { _glassScrim.value = it.coerceIn(0, 100) }
        intParam("surface", "liquid_glass")?.let { _liquid.value = it.coerceIn(0, 100) }
        intParam("surface", "border_strength")?.let { _borders.value = it.coerceIn(0, 100) }
        floatParam("surface", "glow_mult")?.let { _glow.value = it.coerceIn(0f, 5f) }
        floatParam("surface", "radius_mult")?.let { _radius.value = it.coerceIn(0f, 5f) }
        floatParam("surface", "blur_mult")?.let { _blur.value = it.coerceIn(0f, 5f) }
        boolParam("surface", "glass_enabled")?.let { _glassEnabled.value = it }
        boolParam("surface", "bloom_enabled")?.let { _bloom.value = it }
        floatParam("card", "card_scale")?.let { _cardScale.value = it.coerceIn(0.75f, 1.6f) }
        intParam("card", "card_gap")?.let { _cardGap.value = it.coerceIn(4, 28) }
        floatParam("card", "card_roundness")?.let { _roundness.value = it.coerceIn(0f, 5f) }
        boolParam("card", "card_animation")?.let { _cardAnimation.value = it }
        val poster = config.param("card", "poster_shape")
        if (poster != null) {
            updatePosterShape(
                poster,
                config.param("card", "season_poster_shape") ?: poster,
                config.param("card", "local_poster_shape") ?: poster,
            )
        }
        syncGlassSnapshot()
    }

    /**
     * §restes-t2 — branchement **sûr** de la config résolue dans les flows
     * existants, appelé par le graphe de navigation à chaque config.
     *
     * Pourquoi pas [applyResolvedConfig] tel quel depuis l'UI : MainActivity
     * pousse déjà les réglages legacy (verre, échelles, formes…) dans ces
     * mêmes flows, et les params du document sont miroités vers les
     * préférences legacy par le repository — les repousser ici créerait
     * deux écrivains. L'overlay ne pousse donc que ce que le legacy ne
     * peut pas représenter ou ne pousse pas :
     *  - les choix résolus carte/carrousel/historique/surface (la
     *    résolution vaut le legacy pour les variantes legacy — mergeLegacy
     *    — et la nouvelle variante sinon ; revenir à une variante legacy
     *    restaure donc bien le flow, même si la préférence n'a pas changé) ;
     *  - `motion=disabled` force les animations à faux, mais ne les
     *    rallume jamais par-dessus le réglage legacy éteint.
     * Config = défauts sans migration : aucun push (legacy exact).
     */
    fun applyResolvedConfigOverlay(config: ResolvedUiConfig) {
        if (isDefaultConfig(config)) return
        _cardStyle.value = config.card
        _carouselStyle.value = config.carousel
        _historyCardStyle.value = config.history
        updateInterfaceStyle(config.surface)
        if (config.motion == "disabled") _animations.value = false
    }

    /** Écart entre les fiches, en dp. */
    val cardGap: StateFlow<Int> = _cardGap
    /** Rapproche le dessin du logo, qui a beaucoup de marge dans son image. */
    val logoScale: StateFlow<Float> = _logoScale
    /** portrait | square | circle | wide */
    val posterShape: StateFlow<String> = _posterShape
    val seasonPosterShape: StateFlow<String> = _seasonPosterShape
    val localPosterShape: StateFlow<String> = _localPosterShape
    val interfaceStyle: StateFlow<String> = _interfaceStyle

    fun updateInterfaceStyle(v: String) {
        // Registre tranche 2 : les nouvelles surfaces (glass,
        // m3_expressive, amoled, compact) sont acceptées ; inconnu ->
        // défaut historique, comme avant.
        _interfaceStyle.value = StyleFamilies.SURFACE.normalize(v)
        syncGlassSnapshot()
    }

    fun updateBorders(v: Int) { _borders.value = v.coerceIn(0, 100); syncGlassSnapshot() }

    fun updateBloom(v: Boolean) { _bloom.value = v }

    fun updateAnimations(v: Boolean) { _animations.value = v }

    /**
     * §accueil : logo de l'extension devant le titre des rangees.
     * Masque par defaut — voir AppPrefs.showRowSourceIcons.
     */
    val showRowSourceIcons: StateFlow<Boolean> = _showRowSourceIcons
    fun updateShowRowSourceIcons(v: Boolean) { _showRowSourceIcons.value = v }

    /** §chantier-L/J : niveau du bouclier anti-spoiler gradué. */
    val spoilerLevel: StateFlow<String> = _spoilerLevel
    fun updateSpoilerLevel(v: String) {
        _spoilerLevel.value = v.uppercase()
            .takeIf { it in setOf("OFF", "SOFT", "STRICT", "FORTRESS") } ?: "OFF"
    }

    /** §traduction : voir AppPrefs.autoTranslate. Desactive par defaut. */
    val autoTranslate: StateFlow<Boolean> = _autoTranslate
    fun updateAutoTranslate(v: Boolean) { _autoTranslate.value = v }

    fun update(overlay: Int, scrim: Int, style: String, tintArgb: Long? = null, liquid: Int = 40) {
        _glassOverlay.value = overlay.coerceIn(0, 30)
        _glassScrim.value = scrim.coerceIn(0, 100)
        _cardStyle.value = style
        _glassTint.value = tintArgb
        _liquid.value = liquid.coerceIn(0, 100)
        syncGlassSnapshot()
    }

    /** §interface : pousse les réglages « Interface » (multiplicateurs + styles). */
    fun updateStyles(
        glow: Float,
        radius: Float,
        blur: Float,
        roundness: Float,
        cardAnimation: Boolean,
        carouselStyle: String,
        historyCardStyle: String,
    ) {
        _glow.value = glow.coerceIn(0f, 5f)
        _radius.value = radius.coerceIn(0f, 5f)
        _blur.value = blur.coerceIn(0f, 5f)
        _roundness.value = roundness.coerceIn(0f, 5f)
        _cardAnimation.value = cardAnimation
        _carouselStyle.value = carouselStyle
        _historyCardStyle.value = historyCardStyle
        syncGlassSnapshot()
    }

    fun updateLayout(glassEnabled: Boolean, cardScale: Float, cardGap: Int, logoScale: Float) {
        _glassEnabled.value = glassEnabled
        _cardScale.value = cardScale.coerceIn(0.75f, 1.6f)
        _cardGap.value = cardGap.coerceIn(4, 28)
        _logoScale.value = logoScale.coerceIn(1.2f, 2.4f)
        syncGlassSnapshot()
    }

    fun updatePosterShape(shape: String, season: String = shape, local: String = shape) {
        _posterShape.value = normalizeShape(shape)
        _seasonPosterShape.value = normalizeShape(season)
        _localPosterShape.value = normalizeShape(local)
    }

    private fun normalizeShape(shape: String) =
        if (shape in setOf("portrait", "square", "circle", "wide")) shape else "portrait"
}

/**
 * Spec carte de la config courante (`LocalUiConfig`), mémoïsé par config :
 * à appeler une fois par grille/rangée et à passer aux cartes, jamais
 * de parsing par item. Repli legacy exact si la config est celle des
 * défauts sans migration (voir [UiTuning.cardSpecFor]).
 */
@Composable
fun rememberCardSpec(): CardStyleSpec {
    val config = LocalUiConfig.current
    return remember(config) { UiTuning.cardSpecFor(config) }
}

/** Paramètres résolus d'une famille depuis `LocalUiConfig`, mémoïsés. */
@Composable
fun rememberUiParams(familyId: String): Map<String, String> {
    val config = LocalUiConfig.current
    return remember(config, familyId) { UiTuning.paramsFor(config, familyId) }
}
