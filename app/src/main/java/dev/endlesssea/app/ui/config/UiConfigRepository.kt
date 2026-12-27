package dev.endlesssea.app.ui.config

import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.home.HomeSectionPrefs
import dev.endlesssea.app.ui.theme.ThemeDataStore
import dev.endlesssea.app.ui.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §es-020/021/022 — point d'entree unique du modele composable.
 *
 * Responsabilites, et rien d'autre :
 *  - au premier lancement, migrer le document depuis les cles legacy
 *    2.0.29 (lecture des flows publics d'[AppPrefs], aucune ecriture
 *    legacy pendant la migration) ;
 *  - exposer un seul [StateFlow] de [ResolvedUiConfig] (fourni par
 *    MainActivity via [LocalUiConfig]) et le document courant ;
 *  - appliquer preset / axe / choix, persister dans [UiConfigStore] et
 *    ecrire le **miroir legacy** pour le rollback ;
 *  - [refreshFromLegacy]: les anciens ecrans de reglage restent la
 *    source visible en tranche 1, leurs changements sont refletes dans
 *    le document (preset de base conserve, ecart a jour).
 *
 * Mode invisible : tant qu'aucun rendu ne lit [LocalUiConfig], ce
 * repository ne change rien a l'ecran. Seule la galerie de presets
 * (reglages Apparence) declenche des ecritures, a la demande explicite
 * de l'utilisateur, et elles passent par les setters legacy existants.
 *
 * Tranche 2 : document par profil ([setActiveProfile], `null`/`"default"`
 * = document global historique, comportement actuel), import/export
 * `.esui.json` ([exportJson], [previewImport], [applyImported]) et
 * miroir `tab_order` via `AppPrefs.setTabOrder`.
 *
 * Point de cablage restant (coordinateur, hors de ce fichier) : appeler
 * `setActiveProfile(prefs.activeProfileId.value)` au demarrage et a
 * chaque changement de profil actif (MainActivity / ProfileRepository),
 * par exemple `LaunchedEffect(activeProfileId) { repository.setActiveProfile(activeProfileId) }`.
 * Sans cet appel, le repository reste sur le document global.
 */
@Singleton
class UiConfigRepository @Inject constructor(
    private val prefs: AppPrefs,
    private val themeDataStore: ThemeDataStore,
    private val store: UiConfigStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val snapshotProvider = AppPrefsLegacySnapshot(prefs)
    private val mirror = AppPrefsLegacyMirror(prefs, themeDataStore)

    // Etat initial synchrone : migration immediate depuis le legacy, donc
    // la premiere config resolue reproduit exactement l'interface 2.0.29
    // avant meme la lecture du DataStore.
    private val _document = MutableStateFlow(
        UiConfigResolver.migrateLegacy(snapshotProvider.snapshot()),
    )
    val document: StateFlow<UiProfileDocument> = _document

    private val _resolved = MutableStateFlow(UiConfigResolver.resolve(_document.value))
    val resolved: StateFlow<ResolvedUiConfig> = _resolved

    /**
     * Profil dont le document est actif ; `null` = document global /
     * profil par defaut (comportement tranche 1). Voir [setActiveProfile].
     */
    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId
    private var profileGeneration = 0

    init {
        val generation = profileGeneration
        scope.launch {
            val stored = runCatching { store.load(_activeProfileId.value) }.getOrNull()
            // Une bascule de profil a eu lieu entre-temps : elle gagne.
            if (generation != profileGeneration) return@launch
            if (stored == null) {
                // Premier lancement du modele : persister la migration,
                // sans toucher aux cles legacy.
                runCatching { store.save(_document.value, _activeProfileId.value) }
            } else {
                // Le document stocke porte l'identite et le preset de
                // base ; les choix, eux, suivent le legacy courant (des
                // reglages ont pu changer par les anciens ecrans, ou un
                // rollback/retour a eu lieu entre-temps).
                val merged = UiConfigResolver.mergeLegacy(stored, snapshotProvider.snapshot())
                publish(merged)
                if (merged != stored) runCatching { store.save(merged, _activeProfileId.value) }
            }
        }
    }

    /** Reflete l'etat legacy courant dans le document, sans miroir. */
    fun refreshFromLegacy() {
        val merged = UiConfigResolver.mergeLegacy(_document.value, snapshotProvider.snapshot())
        if (merged == _document.value) return
        publish(merged)
        scope.launch { runCatching { store.save(merged, _activeProfileId.value) } }
    }

    /** Applique tout un preset (axes specifies), miroir legacy inclus. */
    fun applyPreset(presetId: String) {
        val preset = UiPresets.byId(presetId) ?: return
        update(UiConfigResolver.applyPreset(_document.value, preset))
    }

    /**
     * Restores a clean built-in interface rather than layering the default
     * preset over stale preset parameters or per-section backgrounds.
     */
    fun restoreDefaultInterface() {
        val preset = UiPresets.byId(UiPresets.DEFAULT_ID) ?: return
        update(
            UiProfileDocument(
                basePresetId = preset.id,
                choices = preset.choices,
                params = preset.params,
            ),
        )
    }

    /** Applique un seul axe d'un preset, miroir legacy inclus. */
    fun applyAxis(presetId: String, familyId: String) {
        val preset = UiPresets.byId(presetId) ?: return
        update(UiConfigResolver.applyAxis(_document.value, preset, familyId))
    }

    /** Choix libre d'une variante sur un axe (devient « personnalise »). */
    fun setChoice(familyId: String, variantId: String) {
        update(_document.value.withChoice(familyId, variantId))
    }

    /** Parametre fin d'une famille (ex. surface.ui_scale, ES-206). */
    fun setParam(familyId: String, key: String, value: String) {
        update(_document.value.withParam(familyId, key, value))
    }

    // ------------------------------------------------------------------
    // Presets par profil (tranche 2)
    // ------------------------------------------------------------------

    /**
     * Bascule le document actif vers [profileId] (`null` ou `"default"` =
     * document global historique). Le document courant est d'abord
     * persiste sous son profil, puis celui du profil cible est charge
     * (absent : migration depuis le legacy courant, point de depart egal
     * a l'interface visible), publie et miroir legacy. Asynchrone et
     * protege contre les bascules rapides (generation). Meme profil =
     * aucun effet. Aucun faux reglage UI : le cablage au profil actif
     * reel est documente en tete de classe.
     */
    fun setActiveProfile(profileId: String?) {
        val target = UiProfileKeys.normalizeProfileId(profileId)
        if (target == _activeProfileId.value) return
        val previous = _activeProfileId.value
        val previousDocument = _document.value
        val generation = ++profileGeneration
        _activeProfileId.value = target
        scope.launch {
            runCatching { store.save(previousDocument, previous) }
            val stored = runCatching { store.load(target) }.getOrNull()
            if (generation != profileGeneration) return@launch
            val next = if (stored == null) {
                UiConfigResolver.migrateLegacy(snapshotProvider.snapshot())
            } else {
                UiConfigResolver.mergeLegacy(stored, snapshotProvider.snapshot())
            }
            if (generation != profileGeneration) return@launch
            update(next)
        }
    }

    // ------------------------------------------------------------------
    // Import/export.esui.json (tranche 2, ES-024)
    // ------------------------------------------------------------------

    /** Export du document du profil actif, assaini (aucun secret/URI). */
    fun exportJson(name: String? = null): String =
        UiProfileTransfer.export(_document.value, name)

    /** Apercu d'import sans aucune ecriture (candidat + rapport). */
    fun previewImport(raw: String?): UiImportPreview =
        UiProfileTransfer.previewImport(raw)

    /**
     * Applique un apercu valide (persistance profil actif + miroir
     * legacy). Apercu invalide : aucun changement, rend `false`.
     */
    fun applyImported(preview: UiImportPreview): Boolean {
        val candidate = preview.candidate ?: return false
        if (!preview.isApplicable) return false
        update(candidate)
        return true
    }

    /**
     * Application atomique d'un document candidat deja valide par
     * [previewImport] (nom, preset de base, parametres et charges
     * preservees inclus) : une seule publication, un seul miroir.
     * C'est le point de branchement de l'UI d'import.
     */
    fun applyImportedDocument(candidate: UiProfileDocument) {
        update(candidate)
    }

    /** Import direct : valide puis applique si et seulement si valide. */
    fun importAndApply(raw: String?): UiImportPreview {
        val preview = previewImport(raw)
        applyImported(preview)
        return preview
    }

    private fun update(document: UiProfileDocument) {
        val resolved = publish(document)
        // Miroir synchrone : les flows legacy (donc l'ecran) refletent le
        // choix immediatement, et un rollback retrouve le meme etat.
        mirror.write(UiConfigResolver.legacyMirrorValues(resolved))
        scope.launch { runCatching { store.save(document, _activeProfileId.value) } }
    }

    private fun publish(document: UiProfileDocument): ResolvedUiConfig {
        val resolved = UiConfigResolver.resolve(document)
        _document.value = document
        if (resolved != _resolved.value) _resolved.value = resolved
        return resolved
    }
}

/**
 * Point d'entree Hilt pour les composables qui n'ont pas de ViewModel
 * dedie (galerie de presets). Aucun autre acces de ce type n'existait
 * dans le code ; il evite de modifier SettingsViewModel pour la tranche.
 */
@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface UiConfigEntryPoint {
    fun uiConfigRepository(): UiConfigRepository

    // Tranche 14-M : l'atelier règle la couleur d'affiche sur le
    // réglage global réel (thème + préférence), pas sur un param
    // document qui ne serait lu par aucun rendu.
    fun themeManager(): ThemeManager
    fun appPrefs(): AppPrefs
}

/** Instantane legacy lu depuis les flows publics d'[AppPrefs]. */
internal class AppPrefsLegacySnapshot(
    private val prefs: AppPrefs,
) : LegacyUiSnapshotProvider {
    override fun snapshot(): Map<String, Any?> {
        val skins = prefs.sectionSkins.value
        return linkedMapOf(
            "style_interface" to prefs.interfaceStyle.value,
            "nav_bar_style" to prefs.navBarStyle.value,
            "carousel_style" to prefs.carouselStyle.value,
            "card_style" to prefs.cardStyle.value,
            "history_card_style" to prefs.historyCardStyle.value,
            "section_skin_details" to skins["details"],
            "section_skin_library" to skins["library"],
            "player_theme" to prefs.playerTheme.value,
            "enable_animation" to prefs.enableAnimation.value,
            "font_id" to prefs.fontId.value,
            "bg_image_uri" to prefs.bgImageUri.value,
            "glass_bg_follow_banner" to prefs.glassBgFollowBanner.value,
            "liquid_glass" to prefs.liquidGlass.value,
            "glass_enabled" to prefs.glassEnabled.value,
            "glass_overlay" to prefs.glassOverlay.value,
            "glass_scrim" to prefs.glassScrim.value,
            "glass_variant" to prefs.glassVariant.value,
            "accent_glass_link" to prefs.accentLinkedToGlass.value,
            "bloom_enabled" to prefs.bloom.value,
            "grain_enabled" to prefs.grain.value,
            "glow_mult" to prefs.glowMultiplier.value,
            "radius_mult" to prefs.radiusMultiplier.value,
            "blur_mult" to prefs.blurMultiplier.value,
            "border_strength" to prefs.borderStrength.value,
            "bg_dim" to prefs.bgDim.value,
            "bg_blur" to prefs.bgBlur.value,
            "bar_tabs" to prefs.barTabs.value,
            "tab_order" to prefs.tabOrder.value,
            "start_tab" to prefs.startTab.value,
            "bar_margin" to prefs.barMargin.value,
            "bar_scale" to prefs.barScale.value,
            "bar_lift" to prefs.barLift.value,
            "bar_wide" to prefs.barWide.value,
            "floating_bar" to prefs.floatingBar.value,
            "hide_floating_bar" to prefs.hideFloatingBar.value,
            "nav_label_mode" to prefs.navLabelMode.value,
            "translucent_nav" to prefs.translucentNav.value,
            "card_scale" to prefs.cardScale.value,
            "card_gap" to prefs.cardGap.value,
            "poster_shape" to prefs.posterShape.value,
            "season_poster_shape" to prefs.seasonPosterShape.value,
            "local_poster_shape" to prefs.localPosterShape.value,
            "card_roundness" to prefs.cardRoundness.value,
            "card_animation" to prefs.cardAnimation.value,
            "hidden_player_buttons" to prefs.extra.hiddenPlayerButtons.value,
            "player_tool_order" to prefs.playerToolOrder.value,
            "player_progress_thickness" to prefs.progressThickness.value,
            "player_progress_round" to prefs.progressRounded.value,
            "seek_thumb" to prefs.seekThumb.value,
            "seek_buffer" to prefs.seekBuffer.value,
            "seek_hide_thumb" to prefs.seekHideThumb.value,
            "player_hud_opacity" to prefs.extra.hudOpacity.value,
            "player_hud_compact" to prefs.extra.hudCompactMode.value,
            "player_persistent_hud" to prefs.extra.persistentHud.value,
            // Reference theme seulement (jamais miroir, voir resolver).
            "palette" to prefs.palette.value,
            "accent" to prefs.accent.value,
            "theme_mode" to prefs.themeMode.value,
            "card_spec_json" to prefs.cardSpecJson.value,
            "home_section_prefs" to HomeSectionPrefs.toJson(prefs.homeSectionPrefs.value),
        )
    }
}

/**
 * Miroir legacy via les setters publics existants uniquement. Une cle
 * inconnue ou une valeur d'un type inattendu est ignoree plutot que de
 * faire echouer toute l'application du preset.
 */
internal class AppPrefsLegacyMirror(
    private val prefs: AppPrefs,
    private val themeDataStore: ThemeDataStore,
) : LegacyUiMirror {
    override fun write(values: Map<String, Any?>) {
        for ((key, value) in values) {
            runCatching { writeOne(key, value) }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun writeOne(key: String, value: Any?) {
        val s = value as? String
        val i = (value as? Number)?.toInt()
        val f = (value as? Number)?.toFloat()
        val b = value as? Boolean
        when (key) {
            "style_interface" -> s?.let { prefs.setInterfaceStyle(it) }
            "nav_bar_style" -> s?.let { prefs.setNavBarStyle(it) }
            "carousel_style" -> s?.let { prefs.setCarouselStyle(it) }
            "card_style" -> s?.let { prefs.setCardStyle(it) }
            "history_card_style" -> s?.let { prefs.setHistoryCardStyle(it) }
            "section_skin_details" -> s?.let { prefs.setSectionSkin("details", it) }
            "section_skin_library" -> s?.let { prefs.setSectionSkin("library", it) }
            "player_theme" -> s?.let { prefs.setPlayerTheme(it) }
            "enable_animation" -> b?.let { prefs.setEnableAnimation(it) }
            "font_id" -> s?.let {
                // Meme double ecriture que SettingsViewModel.setFontId :
                // AppPrefs (legacy) + DataStore theme (rendu).
                prefs.setFontId(it)
                themeDataStore.setFontId(it)
            }
            "glass_enabled" -> b?.let { prefs.setGlassEnabled(it) }
            "glass_overlay" -> i?.let { prefs.setGlassOverlay(it) }
            "glass_scrim" -> i?.let { prefs.setGlassScrim(it) }
            "glass_variant" -> s?.let { prefs.setGlassVariant(it) }
            "liquid_glass" -> i?.let { prefs.setLiquidGlass(it) }
            "accent_glass_link" -> b?.let { prefs.setAccentLinkedToGlass(it) }
            "bloom_enabled" -> b?.let { prefs.setBloom(it) }
            "grain_enabled" -> b?.let { prefs.setGrain(it) }
            "glow_mult" -> f?.let { prefs.setGlowMultiplier(it) }
            "radius_mult" -> f?.let { prefs.setRadiusMultiplier(it) }
            "blur_mult" -> f?.let { prefs.setBlurMultiplier(it) }
            "border_strength" -> i?.let { prefs.setBorderStrength(it) }
            "bg_dim" -> i?.let { prefs.setBgDim(it) }
            "bg_blur" -> i?.let { prefs.setBgBlur(it) }
            "glass_bg_follow_banner" -> b?.let { prefs.setGlassBgFollowBanner(it) }
            "bar_tabs" -> (value as? Set<String>)?.let { wanted ->
                AppPrefs.ALL_TAB_ROUTES.forEach { route ->
                    if ((route in wanted) != (route in prefs.barTabs.value)) {
                        prefs.setBarTab(route, route in wanted)
                    }
                }
            }
            "tab_order" -> (value as? List<*>)?.let { routes ->
                prefs.setTabOrder(routes.filterIsInstance<String>())
            }
            "start_tab" -> s?.let { prefs.setStartTab(it) }
            "bar_margin" -> i?.let { prefs.setBarMargin(it) }
            "bar_scale" -> f?.let { prefs.setBarScale(it) }
            "bar_lift" -> i?.let { prefs.setBarLift(it) }
            "bar_wide" -> b?.let { prefs.setBarWide(it) }
            "floating_bar" -> b?.let { prefs.setFloatingBar(it) }
            "hide_floating_bar" -> b?.let { prefs.setHideFloatingBar(it) }
            "nav_label_mode" -> s?.let { prefs.setNavLabelMode(it) }
            "translucent_nav" -> b?.let { prefs.setTranslucentNav(it) }
            "card_scale" -> f?.let { prefs.setCardScale(it) }
            "card_gap" -> i?.let { prefs.setCardGap(it) }
            "poster_shape" -> s?.let { prefs.setPosterShape(it) }
            "season_poster_shape" -> s?.let { prefs.setSeasonPosterShape(it) }
            "local_poster_shape" -> s?.let { prefs.setLocalPosterShape(it) }
            "card_roundness" -> f?.let { prefs.setCardRoundness(it) }
            "card_animation" -> b?.let { prefs.setCardAnimation(it) }
            "hidden_player_buttons" -> (value as? Set<String>)?.let {
                prefs.extra.setHiddenPlayerButtons(it)
            }
            "player_tool_order" -> s?.let { prefs.setPlayerToolOrder(it) }
            "player_progress_thickness" -> i?.let { prefs.setProgressThickness(it) }
            "player_progress_round" -> b?.let { prefs.setProgressRounded(it) }
            "seek_thumb" -> i?.let { prefs.setSeekThumb(it) }
            "seek_buffer" -> i?.let { prefs.setSeekBuffer(it) }
            "seek_hide_thumb" -> b?.let { prefs.setSeekHideThumb(it) }
            "player_hud_opacity" -> f?.let { prefs.extra.setHudOpacity(it) }
            "player_hud_compact" -> b?.let { prefs.extra.setHudCompactMode(it) }
            "player_persistent_hud" -> b?.let { prefs.extra.setPersistentHud(it) }
            "card_spec_json" -> s?.let { prefs.setCardSpecJson(it) }
            "home_section_prefs" -> s?.let {
                prefs.setHomeSectionPrefs(HomeSectionPrefs.fromJson(it))
            }
            // palette, accent, theme_mode, bg_image_uri : jamais miroirs
            // (voir UiConfigResolver.legacyMirrorValues). tab_order est
            // miroir depuis la tranche 2 via AppPrefs.setTabOrder.
            else -> Unit
        }
    }
}
