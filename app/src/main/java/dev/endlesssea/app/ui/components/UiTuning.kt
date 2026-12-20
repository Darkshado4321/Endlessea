package dev.endlesssea.app.ui.components

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Paramètres visuels globaux en direct (alimentés par [dev.endlesssea.app.di.AppPrefs],
 * lus par les composants « verre », les cartes et la barre sans injection Hilt).
 *
 * IMPORTANT : l'application pousse ici les valeurs persistées au démarrage
 * (voir MainActivity), donc aucun accès disque au composable.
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
)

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
        )
    }

    /** Opacité de la couche « verre » (%) — 0 (invisible) .. 30 (laiteux). Défaut 12. */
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

    /** Cartes d'historique : "regular" | "frosted" | "bootiful". */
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

    fun updateCardSpecJson(json: String) { _cardSpecJson.value = json }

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
        if (raw.isBlank()) return CardStyleSpec.forPreset(style)
        val parsed = CardStyleSpec.fromJson(raw)
        return if (parsed.preset == style) parsed else CardStyleSpec.forPreset(style)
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
        _interfaceStyle.value = if (v in setOf("endless_sea", "epure_m3", "minimal")) v else "endless_sea"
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
