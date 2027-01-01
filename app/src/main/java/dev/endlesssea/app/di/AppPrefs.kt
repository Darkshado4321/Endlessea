package dev.endlesssea.app.di

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Préférences UI/téléchargement/lecteur (SharedPreferences léger, aucun DataStore requis).
 * Chaque écriture met à jour un StateFlow → Compose se recompose instantanément.
 */
@Singleton
class AppPrefs @Inject constructor(@ApplicationContext context: Context) {

    val extra: PlayerExtraPrefs
    val net: NetworkDownloadPrefs

    companion object {
        private val PLAYBACK_QUALITY_OPTIONS = setOf("auto", "2160", "1440", "1080", "720", "480", "360")

        val GLASS_VARIANTS get() = AppPrefPalettes.GLASS_VARIANTS
        val GLASS_VARIANT_LABELS get() = AppPrefPalettes.GLASS_VARIANT_LABELS

        // Thème : 0 = système, 1 = clair, 2 = sombre, 3 = AMOLED (noir pur)
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        const val THEME_AMOLED = 3

        // Barre par défaut : Accueil, Explorer, Bibliothèque + Recherche isolée à droite ;
        // onglets supplémentaires activables et réordonnables dans les réglages.
        val ALL_TAB_ROUTES = listOf(
            "home",
            "explore",
            "library",
            "favorites",
            "forYou",
            "agenda",
            "statistics",
            "downloads",
            "settings",
            "search",
        )
        val DEFAULT_TABS = setOf("home", "explore", "library", "search")

        val ACCENTS get() = AppPrefPalettes.ACCENTS
        const val DEFAULT_ACCENT = AppPrefPalettes.DEFAULT_ACCENT

        val PLAYER_THEMES get() = AppPrefPalettes.PLAYER_THEMES
        fun isKnownPlayerTheme(id: String): Boolean = AppPrefPalettes.isKnownPlayerTheme(id)
        fun migratePlayerTheme(old: String?): String = AppPrefPalettes.migratePlayerTheme(old)

        val CARD_STYLES get() = AppPrefPalettes.CARD_STYLES
        fun migrateCardStyle(v: String?): String = AppPrefPalettes.migrateCardStyle(v)
    }

    private val p = context.getSharedPreferences(dev.endlesssea.app.PrefsFiles.FILE, Context.MODE_PRIVATE)

    // Tranche 15 F : coffre KeyStore partagé (clés API chiffrées au repos).
    private val vault = dev.endlesssea.app.security.SecureTokenVault(context)

    init {
        val edit = p.edit()
        if (!p.getBoolean("nav_doors_v42", false)) {
            edit.putStringSet("bar_tabs", DEFAULT_TABS)
            edit.putString("tab_order", ALL_TAB_ROUTES.joinToString(","))
            edit.putBoolean("nav_doors_v41", true)
            edit.putBoolean("nav_doors_v42", true)
            edit.putBoolean("statistics_tab_migrated", true)
        } else {
            val savedOrder = p.getString("tab_order", null)?.split(",")
            if (savedOrder != null) {
                edit.putString("tab_order", normalizeTabOrder(savedOrder, ALL_TAB_ROUTES).joinToString(","))
            }
        }
        if (!p.contains("first_run_done") && p.contains("statistics_tab_migrated")) {
            edit.putBoolean("first_run_done", true)
        }
        val hasVulkan = dev.endlesssea.player.PlayerRenderPolicy.isVulkanSupported(context)
        if (!hasVulkan && p.getBoolean("use_vulkan", false)) {
            edit.putBoolean("use_vulkan", false)
        }
        edit.apply()
        p.getString("ui_language", null)?.takeIf { it.isNotBlank() }?.let {
            dev.endlesssea.app.i18n.AppText.setLanguage(it)
        }
    }

    val isVulkanSupported: Boolean = dev.endlesssea.player.PlayerRenderPolicy.isVulkanSupported(context)

    private val _recordHistory = MutableStateFlow(p.getBoolean("record_history", true))
    val recordHistory: StateFlow<Boolean> = _recordHistory
    fun setRecordHistory(v: Boolean) { p.edit().putBoolean("record_history", v).apply(); _recordHistory.value = v }

    private val _startTab = MutableStateFlow(
        p.getString("start_tab", "home")?.takeIf { it in ALL_TAB_ROUTES } ?: "home",
    )
    val startTab: StateFlow<String> = _startTab
    fun setStartTab(v: String) {
        val c = if (v in ALL_TAB_ROUTES) v else "home"
        p.edit().putString("start_tab", c).apply(); _startTab.value = c
    }

    private val _blockCapture = MutableStateFlow(p.getBoolean("block_capture", false))
    val blockCapture: StateFlow<Boolean> = _blockCapture
    fun setBlockCapture(v: Boolean) {
        p.edit().putBoolean("block_capture", v).apply(); _blockCapture.value = v
    }

    // ---------------------------------------------------------------- thème
    // Thème Système par défaut (Slate lumineux en mode sombre ; AMOLED reste disponible en option).
    private val _themeMode = MutableStateFlow(p.getInt("theme_mode", THEME_SYSTEM))
    val themeMode: StateFlow<Int> = _themeMode

    fun setThemeMode(mode: Int) {
        p.edit().putInt("theme_mode", mode).apply(); _themeMode.value = mode
    }

    // --------------------------------------------------------- barre flottante
    private val _barTabs = MutableStateFlow(
        (p.getStringSet("bar_tabs", DEFAULT_TABS)?.toSet() ?: DEFAULT_TABS)
            .filter { it in ALL_TAB_ROUTES }.toSet().ifEmpty { DEFAULT_TABS },
    )
    val barTabs: StateFlow<Set<String>> = _barTabs
    fun setBarTab(route: String, enabled: Boolean) {
        val next = (_barTabs.value + if (enabled) setOf(route) else emptySet()) -
            if (enabled) emptySet() else setOf(route)
        // jamais moins d'un onglet
        val safe = if (next.isEmpty()) setOf("home") else next
        p.edit().putStringSet("bar_tabs", safe).apply(); _barTabs.value = safe
    }

    // ---------------------------------------------------------------- accent
    private val _accent = MutableStateFlow(normalizeAccent(p.getString("accent", DEFAULT_ACCENT)))
    val accent: StateFlow<String> = _accent
    fun setAccent(name: String) {
        val safe = normalizeAccent(name)
        p.edit().putString("accent", safe).apply(); _accent.value = safe
    }

    /**
     * Un nom d'accent inconnu — valeur héritée d'une ancienne version — retombe
     * sur le défaut. « palette » (accent suivant la palette, tranche 1) est une
     * valeur valide : sans elle, le miroir legacy écrasait le choix en bleu.
     */
    private fun normalizeAccent(name: String?): String =
        if (name == "palette" || (name != null && ACCENTS.containsKey(name))) name else DEFAULT_ACCENT

    private val _palette = MutableStateFlow(p.getString("palette", "mer") ?: "mer")
    val palette: StateFlow<String> = _palette
    fun setPalette(id: String) {
        p.edit().putString("palette", id).apply(); _palette.value = id
    }

    // Ordre des onglets dans la barre flottante (CSV de routes)
    private val _tabOrder = MutableStateFlow(
        (p.getString("tab_order", null)?.split(",")?.filter { it in ALL_TAB_ROUTES }
            ?.takeIf { it.isNotEmpty() } ?: ALL_TAB_ROUTES),
    )
    val tabOrder: StateFlow<List<String>> = _tabOrder
    fun moveTab(route: String, delta: Int) {
        val cur = _tabOrder.value.toMutableList()
        val i = cur.indexOf(route); val j = i + delta
        if (i < 0 || j !in cur.indices) return
        cur.add(j, cur.removeAt(i))
        p.edit().putString("tab_order", cur.joinToString(",")).apply(); _tabOrder.value = cur
    }

    /**
     * §es-020 tranche 2 : setter public de l'ordre complet des onglets,
     * pour le miroir legacy du modele composable. Validation stricte :
     * routes inconnues ignorees, doublons retires, routes manquantes
     * ajoutees en fin dans l'ordre canonique ([normalizeTabOrder]) —
     * l'ordre stocke est donc toujours complet et normalise. Aucune cle
     * ni aucun defaut ne change.
     */
    fun setTabOrder(routes: List<String>) {
        val normalized = normalizeTabOrder(routes, ALL_TAB_ROUTES)
        p.edit().putString("tab_order", normalized.joinToString(",")).apply()
        _tabOrder.value = normalized
    }

    // Marge horizontale de la barre flottante (dp)
    private val _barMargin = MutableStateFlow(p.getInt("bar_margin", 16))
    val barMargin: StateFlow<Int> = _barMargin

    // ---- §theme-extra : teinte de l'affiche sur la fiche + lueur « bloom » + grain + immersif
    private val _usePosterColor = MutableStateFlow(p.getBoolean("use_poster_color", true))
    val usePosterColor: StateFlow<Boolean> = _usePosterColor
    fun setUsePosterColor(v: Boolean) { _usePosterColor.value = v; p.edit().putBoolean("use_poster_color", v).apply() }

    private val _bloom = MutableStateFlow(p.getBoolean("bloom_enabled", true))
    val bloom: StateFlow<Boolean> = _bloom
    fun setBloom(v: Boolean) { _bloom.value = v; p.edit().putBoolean("bloom_enabled", v).apply() }

    private val _grain = MutableStateFlow(p.getBoolean("grain_enabled", false))
    val grain: StateFlow<Boolean> = _grain
    fun setGrain(v: Boolean) { _grain.value = v; p.edit().putBoolean("grain_enabled", v).apply() }

    private val _immersiveMode = MutableStateFlow(p.getBoolean("immersive_mode", false))
    val immersiveMode: StateFlow<Boolean> = _immersiveMode
    fun setImmersiveMode(v: Boolean) { _immersiveMode.value = v; p.edit().putBoolean("immersive_mode", v).apply() }

    // ---- §barre-dynamique : « pill » = onglet sélectionné avec libellé, autres icônes seules
    // §barre-de-reference : la pilule flottante devient le style par defaut.
    private val _navBarStyle = MutableStateFlow(p.getString("nav_bar_style", "reference") ?: "reference")
    val navBarStyle: StateFlow<String> = _navBarStyle
    // §personnalisation : aucune validation ici auparavant — n'importe
    // quelle chaine etait enregistree et la barre retombait sur un rendu
    // par defaut silencieux. Le registre la ramene a une valeur connue.
    fun setNavBarStyle(v: String) {
        val c = dev.endlesssea.app.ui.styles.StyleFamilies.NAVBAR.normalize(v)
        _navBarStyle.value = c; p.edit().putString("nav_bar_style", c).apply()
    }

    fun setBarMargin(dp: Int) {
        val c = dp.coerceIn(0, 64); p.edit().putInt("bar_margin", c).apply(); _barMargin.value = c
    }

    // ---------------------------------------------------------------- stockage
    private val _storageUri = MutableStateFlow(p.getString("storage_uri", null))
    val storageUri: StateFlow<String?> = _storageUri
    fun setStorageUri(uri: String?) {
        p.edit().apply { if (uri == null) remove("storage_uri") else putString("storage_uri", uri) }.apply()
        _storageUri.value = uri
        // §emplacement : on MÉMORISE l'ancien emplacement pour que les
        // téléchargements déjà présents restent trouvables, lisibles et
        // supprimables exactement comme les nouveaux.
        if (uri != null) rememberStorageRoot(uri)
    }

    // ---------------------------------------------------------------- téléchargement
    private val _wifiOnly = MutableStateFlow(p.getBoolean("wifi_only", true))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly
    fun setWifiOnly(v: Boolean) { p.edit().putBoolean("wifi_only", v).apply(); _wifiOnly.value = v }

    private val _partsPerTask = MutableStateFlow(p.getInt("parts", 4))
    val partsPerTask: StateFlow<Int> = _partsPerTask
    fun setPartsPerTask(v: Int) { val c = v.coerceIn(1, dev.endlesssea.downloader.MAX_PARTS_PER_TASK); p.edit().putInt("parts", c).apply(); _partsPerTask.value = c }

    /**
     * §telechargements : taches simultanees sur une MEME source.
     *
     * Independant du plafond global : 64 telechargements repartis entre
     * sources est raisonnable, 64 sur la meme source fait repondre 429.
     */
    private val _tasksPerSource = MutableStateFlow(p.getInt("tasks_per_source", dev.endlesssea.downloader.DEFAULT_TASKS_PER_SOURCE))
    val tasksPerSource: StateFlow<Int> = _tasksPerSource
    fun setTasksPerSource(v: Int) {
        val c = v.coerceIn(1, dev.endlesssea.downloader.MAX_PARALLEL_TASKS)
        p.edit().putInt("tasks_per_source", c).apply(); _tasksPerSource.value = c
    }

    private val _parallelTasks = MutableStateFlow(p.getInt("tasks", 2))
    val parallelTasks: StateFlow<Int> = _parallelTasks
    fun setParallelTasks(v: Int) { val c = v.coerceIn(1, dev.endlesssea.downloader.MAX_PARALLEL_TASKS); p.edit().putInt("tasks", c).apply(); _parallelTasks.value = c }

    // ---------------------------------------------------------------- mises à jour
    private val _updateAutoCheck = MutableStateFlow(p.getBoolean("update_auto_check", true))
    val updateAutoCheck: StateFlow<Boolean> = _updateAutoCheck
    fun setUpdateAutoCheck(v: Boolean) { p.edit().putBoolean("update_auto_check", v).apply(); _updateAutoCheck.value = v }

    // ---------------------------------------------------------------- lecteur
    private val _defaultSpeed = MutableStateFlow(p.getFloat("speed", 1f))
    val defaultSpeed: StateFlow<Float> = _defaultSpeed
    fun setDefaultSpeed(v: Float) { val c = v.coerceIn(0.25f, 3f); p.edit().putFloat("speed", c).apply(); _defaultSpeed.value = c }

    private val _autoResume = MutableStateFlow(p.getBoolean("auto_resume", true))
    val autoResume: StateFlow<Boolean> = _autoResume
    fun setAutoResume(v: Boolean) { p.edit().putBoolean("auto_resume", v).apply(); _autoResume.value = v }

    // ---------------------------------------------------------------- liquid mode
    private val _glassOverlay = MutableStateFlow(p.getInt("glass_overlay", 22))
    val glassOverlay: StateFlow<Int> = _glassOverlay
    fun setGlassOverlay(v: Int) { val c = v.coerceIn(0, 30); p.edit().putInt("glass_overlay", c).apply(); _glassOverlay.value = c }

    private val _glassScrim = MutableStateFlow(p.getInt("glass_scrim", 16))
    val glassScrim: StateFlow<Int> = _glassScrim
    fun setGlassScrim(v: Int) { val c = v.coerceIn(0, 100); p.edit().putInt("glass_scrim", c).apply(); _glassScrim.value = c }

    private val _glassEnabled = MutableStateFlow(p.getBoolean("glass_enabled", true))
    val glassEnabled: StateFlow<Boolean> = _glassEnabled
    fun setGlassEnabled(v: Boolean) { p.edit().putBoolean("glass_enabled", v).apply(); _glassEnabled.value = v }

    private val _cardScale = MutableStateFlow(p.getFloat("card_scale", 1f))
    val cardScale: StateFlow<Float> = _cardScale
    fun setCardScale(v: Float) { val c = v.coerceIn(0.75f, 1.6f); p.edit().putFloat("card_scale", c).apply(); _cardScale.value = c }

    private val _cardGap = MutableStateFlow(p.getInt("card_gap", 14))
    val cardGap: StateFlow<Int> = _cardGap

    private val _posterShape = MutableStateFlow(p.getString("poster_shape", "portrait") ?: "portrait")
    val posterShape: StateFlow<String> = _posterShape
    fun setPosterShape(v: String) {
        val s = if (v in setOf("portrait", "square", "circle", "wide")) v else "portrait"
        p.edit().putString("poster_shape", s).apply()
        _posterShape.value = s
    }

    private val _seasonPosterShape = MutableStateFlow(p.getString("season_poster_shape", "portrait") ?: "portrait")
    val seasonPosterShape: StateFlow<String> = _seasonPosterShape
    fun setSeasonPosterShape(v: String) {
        val s = if (v in setOf("portrait", "square", "circle", "wide")) v else "portrait"
        p.edit().putString("season_poster_shape", s).apply()
        _seasonPosterShape.value = s
    }

    private val _localPosterShape = MutableStateFlow(p.getString("local_poster_shape", "portrait") ?: "portrait")
    val localPosterShape: StateFlow<String> = _localPosterShape
    fun setLocalPosterShape(v: String) {
        val s = if (v in setOf("portrait", "square", "circle", "wide")) v else "portrait"
        p.edit().putString("local_poster_shape", s).apply()
        _localPosterShape.value = s
    }

    private val _privatePlayback = MutableStateFlow(p.getBoolean("private_playback", false))
    val privatePlayback: StateFlow<Boolean> = _privatePlayback
    fun setPrivatePlayback(v: Boolean) {
        p.edit().putBoolean("private_playback", v).apply()
        _privatePlayback.value = v
    }

    private val _playConfirm = MutableStateFlow(p.getBoolean("play_confirm", false))
    val playConfirm: StateFlow<Boolean> = _playConfirm
    fun setPlayConfirm(v: Boolean) {
        p.edit().putBoolean("play_confirm", v).apply()
        _playConfirm.value = v
    }

    private val _showNsfw = MutableStateFlow(p.getBoolean("show_nsfw", false))
    val showNsfw: StateFlow<Boolean> = _showNsfw
    fun setShowNsfw(v: Boolean) { p.edit().putBoolean("show_nsfw", v).apply(); _showNsfw.value = v }

    /**
     * §filtre-catalogue : masquer les sources adultes de l'accueil, d'Explorer
     * et de la recherche.
     *
     * Reglage SEPARE de [showNsfw], qui gouverne la liste des depots. Les
     * confondre avait un effet qu'aucun utilisateur n'aurait devine : comme
     * `show_nsfw` vaut `false` par defaut et n'avait jusqu'ici aucune prise sur
     * le catalogue, en faire un filtre faisait disparaitre d'un coup toutes les
     * extensions adultes deja installees, sans message, pour un interrupteur
     * jamais touche. Le defaut est donc ici « ne rien masquer » : la mise a
     * jour ne change rien tant que l'utilisateur n'a pas choisi.
     */
    /**
     * §captcha-non-intrusif : ouverture automatique de la WebView anti-bot.
     * Defaut true = comportement actuel inchange ; l'utilisateur peut couper
     * les ouvertures surprises au premier plan.
     */
    private val _captchaAutoOpen = MutableStateFlow(p.getBoolean("captcha_auto_open", true))
    val captchaAutoOpen: StateFlow<Boolean> = _captchaAutoOpen
    fun setCaptchaAutoOpen(v: Boolean) {
        p.edit().putBoolean("captcha_auto_open", v).apply(); _captchaAutoOpen.value = v
    }

    /**
     * §captcha : sites dont les verifications anti-robot sont mises en
     * sourdine. `CaptchaPolicy` traitait deja ce cas comme sa regle la plus
     * prioritaire et `CaptchaCoordinator.mutedSources` l'attendait, mais
     * aucune preference ne l'alimentait : la regle etait inatteignable.
     */
    private val _captchaMutedHosts = MutableStateFlow(
        dev.endlesssea.app.captcha.CaptchaMuteList.sorted(
            p.getStringSet("captcha_muted_hosts", emptySet())?.toSet() ?: emptySet(),
        ).toSet(),
    )
    val captchaMutedHosts: StateFlow<Set<String>> = _captchaMutedHosts

    private fun storeCaptchaMutedHosts(v: Set<String>) {
        p.edit().putStringSet("captcha_muted_hosts", v).apply()
        _captchaMutedHosts.value = v
    }

    /** Met un site en sourdine. La saisie peut etre une URL complete. */
    fun muteCaptchaHost(raw: String) =
        storeCaptchaMutedHosts(dev.endlesssea.app.captcha.CaptchaMuteList.add(_captchaMutedHosts.value, raw))

    fun unmuteCaptchaHost(raw: String) =
        storeCaptchaMutedHosts(dev.endlesssea.app.captcha.CaptchaMuteList.remove(_captchaMutedHosts.value, raw))

    private val _hideNsfwCatalog = MutableStateFlow(p.getBoolean("hide_nsfw_catalog", false))
    val hideNsfwCatalog: StateFlow<Boolean> = _hideNsfwCatalog
    fun setHideNsfwCatalog(v: Boolean) {
        p.edit().putBoolean("hide_nsfw_catalog", v).apply(); _hideNsfwCatalog.value = v
    }


    /**
     * §filtre-catalogue : identifiants d'extensions masquees du catalogue.
     * On stocke les MASQUEES et non les visibles : une extension fraichement
     * installee est alors visible par defaut, sans avoir a toucher au reglage.
     */
    private val _hiddenSources = MutableStateFlow(p.getStringSet("hidden_catalog_sources", emptySet())?.toSet() ?: emptySet())
    val hiddenSources: StateFlow<Set<String>> = _hiddenSources
    fun setSourceHidden(id: String, hidden: Boolean) {
        val next = if (hidden) _hiddenSources.value + id else _hiddenSources.value - id
        p.edit().putStringSet("hidden_catalog_sources", next).apply()
        _hiddenSources.value = next
    }
    fun showAllSources() {
        p.edit().putStringSet("hidden_catalog_sources", emptySet()).apply()
        _hiddenSources.value = emptySet()
    }

    private val _autoUpdateExtensions = MutableStateFlow(p.getBoolean("ext_auto_update", true))
    val autoUpdateExtensions: StateFlow<Boolean> = _autoUpdateExtensions
    fun setAutoUpdateExtensions(v: Boolean) { p.edit().putBoolean("ext_auto_update", v).apply(); _autoUpdateExtensions.value = v }

    private val _hideFloatingBar = MutableStateFlow(p.getBoolean("hide_floating_bar", false))
    val hideFloatingBar: StateFlow<Boolean> = _hideFloatingBar
    fun setHideFloatingBar(v: Boolean) { p.edit().putBoolean("hide_floating_bar", v).apply(); _hideFloatingBar.value = v }

    /**
     * §3 : le theme suit les couleurs de l'affiche consultee.
     *
     * Eteint par defaut. C'est un changement de comportement tres visible —
     * toute l'interface change de couleur en ouvrant une fiche — et un
     * defaut different surprendrait les utilisateurs existants.
     */
    private val _followCoverTheme = MutableStateFlow(p.getBoolean("follow_cover_theme", false))
    val followCoverTheme: StateFlow<Boolean> = _followCoverTheme
    fun setFollowCoverTheme(v: Boolean) {
        p.edit().putBoolean("follow_cover_theme", v).apply()
        _followCoverTheme.value = v
    }

    /** Faux = barre ancrée en bas, de la couleur du thème. */
    private val _floatingBar = MutableStateFlow(p.getBoolean("floating_bar", true))
    val floatingBar: StateFlow<Boolean> = _floatingBar
    fun setFloatingBar(v: Boolean) { p.edit().putBoolean("floating_bar", v).apply(); _floatingBar.value = v }

    private val _navLabelMode = MutableStateFlow(p.getString("nav_label_mode", "selected") ?: "selected")
    val navLabelMode: StateFlow<String> = _navLabelMode
    fun setNavLabelMode(v: String) {
        val s = if (v in setOf("none", "selected", "all")) v else "selected"
        p.edit().putString("nav_label_mode", s).apply(); _navLabelMode.value = s
    }

    private val _barScale = MutableStateFlow(p.getFloat("bar_scale", 1f))
    val barScale: StateFlow<Float> = _barScale
    fun setBarScale(v: Float) { val c = v.coerceIn(0.8f, 1.6f); p.edit().putFloat("bar_scale", c).apply(); _barScale.value = c }

    private val _barLift = MutableStateFlow(p.getInt("bar_lift", 12))
    val barLift: StateFlow<Int> = _barLift
    fun setBarLift(v: Int) { val c = v.coerceIn(0, 64); p.edit().putInt("bar_lift", c).apply(); _barLift.value = c }

    /** Où afficher la rangée Pour vous : home, library, both. */
    /**
     * §accueil : « Pour vous » ne s'affiche plus sur l'accueil. Les valeurs
     * historiques « home » et « both » sont donc ramenees a « library » ;
     * seules « library » et « off » subsistent.
     */
    private val _forYouPlace = MutableStateFlow(normalizeForYouPlace(p.getString("for_you_place", "library")))
    val forYouPlace: StateFlow<String> = _forYouPlace
    fun setForYouPlace(v: String) {
        val safe = normalizeForYouPlace(v)
        p.edit().putString("for_you_place", safe).apply(); _forYouPlace.value = safe
    }

    /** Cible d'agrandissement CAS : 0 natif, 720, 1080, 1440 ou 2160 (4K). */
    private val _upscaleTarget = MutableStateFlow(p.getInt("upscale_target", 0))
    val upscaleTarget: StateFlow<Int> = _upscaleTarget
    fun setUpscaleTarget(v: Int) {
        val safe = if (v in setOf(720, 1080, 1440, 2160)) v else 0
        p.edit().putInt("upscale_target", safe).apply(); _upscaleTarget.value = safe
    }

    /** Adapter automatiquement la fréquence d'images (Hz) de l'écran à celle de la vidéo (API 30+). */
    private val _autoFrameRate = MutableStateFlow(p.getBoolean("auto_frame_rate", true))
    val autoFrameRate: StateFlow<Boolean> = _autoFrameRate
    fun setAutoFrameRate(v: Boolean) {
        p.edit().putBoolean("auto_frame_rate", v).apply(); _autoFrameRate.value = v
    }

    fun trackerClientId(service: String): String =
        dev.endlesssea.app.security.VaultedSecretPref.read(p, "tracker_client_" + service, vault)
    fun setTrackerClientId(service: String, value: String) {
        dev.endlesssea.app.security.VaultedSecretPref.write(p, "tracker_client_" + service, value, vault)
    }

    private val _barWide = MutableStateFlow(p.getBoolean("bar_wide", false))
    val barWide: StateFlow<Boolean> = _barWide
    fun setBarWide(v: Boolean) { p.edit().putBoolean("bar_wide", v).apply(); _barWide.value = v }

    private val _subScale = MutableStateFlow(p.getFloat("sub_scale", 1f))
    val subScale: StateFlow<Float> = _subScale
    fun setSubScale(v: Float) { val c = dev.endlesssea.player.clampSubtitleScale(v); p.edit().putFloat("sub_scale", c).apply(); _subScale.value = c }

    private val _subBgAlpha = MutableStateFlow(p.getInt("sub_bg_alpha", 50))
    val subBgAlpha: StateFlow<Int> = _subBgAlpha
    fun setSubBgAlpha(v: Int) { val c = dev.endlesssea.player.clampSubtitleBgAlpha(v); p.edit().putInt("sub_bg_alpha", c).apply(); _subBgAlpha.value = c }

    private val _subBottom = MutableStateFlow(p.getInt("sub_bottom", 10))
    val subBottom: StateFlow<Int> = _subBottom
    fun setSubBottom(v: Int) { val c = dev.endlesssea.player.clampSubtitleBottomPercent(v); p.edit().putInt("sub_bottom", c).apply(); _subBottom.value = c }

    private val _subTextColor = MutableStateFlow(p.getInt("sub_text_color", dev.endlesssea.player.DEFAULT_SUBTITLE_TEXT_COLOR))
    val subTextColor: StateFlow<Int> = _subTextColor
    fun setSubTextColor(argb: Int) { p.edit().putInt("sub_text_color", argb).apply(); _subTextColor.value = argb }

    fun resetSubtitleAppearance() {
        setSubScale(1f)
        setSubBgAlpha(50)
        setSubBottom(10)
        setSubTextColor(dev.endlesssea.player.DEFAULT_SUBTITLE_TEXT_COLOR)
    }

    fun setCardGap(v: Int) { val c = v.coerceIn(4, 28); p.edit().putInt("card_gap", c).apply(); _cardGap.value = c }

    private val _logoScale = MutableStateFlow(p.getFloat("logo_scale", 1.9f))
    val logoScale: StateFlow<Float> = _logoScale
    fun setLogoScale(v: Float) { val c = v.coerceIn(1.2f, 2.4f); p.edit().putFloat("logo_scale", c).apply(); _logoScale.value = c }

    // §chantier-L : intégration des chantiers F–K. Préférences additives,
    // toutes désactivées par défaut (opt-in) : aucun écran ne change pour
    // un utilisateur existant tant qu'il n'active rien. Chaque clé a un
    // consommateur réel branché au chantier L (pas de réglage fantôme).
    private val _compassEnabled = MutableStateFlow(p.getBoolean("inedit_compass_enabled", false))
    val compassEnabled: StateFlow<Boolean> = _compassEnabled
    fun setCompassEnabled(v: Boolean) { p.edit().putBoolean("inedit_compass_enabled", v).apply(); _compassEnabled.value = v }

    private val _memoriesEnabled = MutableStateFlow(p.getBoolean("crossapp_memories_enabled", false))
    val memoriesEnabled: StateFlow<Boolean> = _memoriesEnabled
    fun setMemoriesEnabled(v: Boolean) { p.edit().putBoolean("crossapp_memories_enabled", v).apply(); _memoriesEnabled.value = v }

    /** Objectif hebdomadaire doux (titres/semaine) ; 0 = désactivé. */
    private val _weeklyGoalTarget = MutableStateFlow(p.getInt("refplus_weekly_goal", 0).coerceIn(0, 21))
    val weeklyGoalTarget: StateFlow<Int> = _weeklyGoalTarget
    fun setWeeklyGoalTarget(v: Int) { val c = v.coerceIn(0, 21); p.edit().putInt("refplus_weekly_goal", c).apply(); _weeklyGoalTarget.value = c }

    private val _dynamicCategoriesEnabled = MutableStateFlow(p.getBoolean("transposable_dynamic_categories_enabled", false))
    val dynamicCategoriesEnabled: StateFlow<Boolean> = _dynamicCategoriesEnabled
    fun setDynamicCategoriesEnabled(v: Boolean) { p.edit().putBoolean("transposable_dynamic_categories_enabled", v).apply(); _dynamicCategoriesEnabled.value = v }

    private val _historyInsightsEnabled = MutableStateFlow(p.getBoolean("transposable_history_insights_enabled", false))
    val historyInsightsEnabled: StateFlow<Boolean> = _historyInsightsEnabled
    fun setHistoryInsightsEnabled(v: Boolean) { p.edit().putBoolean("transposable_history_insights_enabled", v).apply(); _historyInsightsEnabled.value = v }

    /** Niveau du bouclier anti-spoiler gradué : OFF/SOFT/STRICT/FORTRESS. */
    private val _spoilerLevel = MutableStateFlow(normalizeSpoilerLevel(p.getString("inedit_spoiler_level", "OFF")))
    val spoilerLevel: StateFlow<String> = _spoilerLevel
    fun setSpoilerLevel(v: String) {
        val safe = normalizeSpoilerLevel(v)
        p.edit().putString("inedit_spoiler_level", safe).apply(); _spoilerLevel.value = safe
    }

    private val _trustExplainedEnabled = MutableStateFlow(p.getBoolean("inedit_trust_enabled", false))
    val trustExplainedEnabled: StateFlow<Boolean> = _trustExplainedEnabled
    fun setTrustExplainedEnabled(v: Boolean) { p.edit().putBoolean("inedit_trust_enabled", v).apply(); _trustExplainedEnabled.value = v }

    private val _wifiPrefetch = MutableStateFlow(p.getBoolean("wifi_prefetch", true))
    val wifiPrefetch: StateFlow<Boolean> = _wifiPrefetch
    fun setWifiPrefetch(v: Boolean) { p.edit().putBoolean("wifi_prefetch", v).apply(); _wifiPrefetch.value = v }

    private val _pipEnabled = MutableStateFlow(p.getBoolean("pip_enabled", true))
    val pipEnabled: StateFlow<Boolean> = _pipEnabled
    fun setPipEnabled(v: Boolean) { p.edit().putBoolean("pip_enabled", v).apply(); _pipEnabled.value = v }

    private val _jimakuKey = MutableStateFlow(dev.endlesssea.app.security.VaultedSecretPref.read(p, "jimaku_key", vault))
    val jimakuKey: StateFlow<String> = _jimakuKey
    fun setJimakuKey(v: String) { dev.endlesssea.app.security.VaultedSecretPref.write(p, "jimaku_key", v, vault); _jimakuKey.value = v.trim() }

    fun rememberedServer(mediaId: String): String? = playbackMemory(mediaId)?.optString("server")?.takeIf { it.isNotBlank() }
    fun rememberedAudio(mediaId: String): String? = playbackMemory(mediaId)?.optString("audio")?.takeIf { it.isNotBlank() }
    fun rememberPlayback(mediaId: String, server: String, audio: String) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        row.put("server", server).put("audio", audio)
        writePlayback(mediaId, row)
    }
    /**
     * §serveur-principal : serveur confirme par l'utilisateur pour ce titre.
     *
     * Tant qu'il n'y en a pas, on propose le choix avant de lancer la lecture.
     * Une fois confirme, on part directement dessus — c'est la case
     * « Toujours utiliser ce serveur » de la fenetre de selection.
     */
    fun confirmedServer(mediaId: String): String? =
        playbackMemory(mediaId)?.optString("mainServer")?.takeIf { it.isNotBlank() }

    fun setConfirmedServer(mediaId: String, server: String?) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        if (server.isNullOrBlank()) row.remove("mainServer") else row.put("mainServer", server)
        writePlayback(mediaId, row)
    }

    /** §serveur-principal : proposer le choix du serveur avant chaque lecture. */
    private val _askServerBeforePlay = MutableStateFlow(p.getBoolean("ask_server_before_play", true))
    val askServerBeforePlay: StateFlow<Boolean> = _askServerBeforePlay
    fun setAskServerBeforePlay(v: Boolean) {
        p.edit().putBoolean("ask_server_before_play", v).apply(); _askServerBeforePlay.value = v
    }

    /**
     * §accueil : afficher le logo de l'extension devant le titre de chaque
     * rangee de l'accueil.
     *
     * Masque PAR DEFAUT : les rangees sont deja nommees, et la vignette
     * repetee a chaque ligne alourdissait la lecture. Le reglage existe
     * pour pouvoir les remettre — une preference imposee sans sortie
     * n'en est pas une.
     */
    private val _showRowSourceIcons = MutableStateFlow(p.getBoolean("show_row_source_icons", false))
    val showRowSourceIcons: StateFlow<Boolean> = _showRowSourceIcons
    fun setShowRowSourceIcons(v: Boolean) {
        p.edit().putBoolean("show_row_source_icons", v).apply(); _showRowSourceIcons.value = v
    }

    /**
     * §traduction : traduire les synopsis des extensions vers la langue de
     * l'application. Desactive par defaut — c'est un appel reseau vers un
     * service tiers, personne ne doit le subir sans l'avoir demande.
     */
    private val _autoTranslate = MutableStateFlow(p.getBoolean("auto_translate_descriptions", false))
    val autoTranslate: StateFlow<Boolean> = _autoTranslate
    fun setAutoTranslate(v: Boolean) {
        p.edit().putBoolean("auto_translate_descriptions", v).apply(); _autoTranslate.value = v
    }

    fun titleQuality(mediaId: String): String? = playbackMemory(mediaId)?.optString("quality")?.takeIf { it.isNotBlank() }
    fun titleAudio(mediaId: String): String? = playbackMemory(mediaId)?.optString("audioPref")?.takeIf { it.isNotBlank() }
    fun titleSkipSeconds(mediaId: String): Int? = playbackMemory(mediaId)?.optInt("skip", 0)?.takeIf { it > 0 }
    fun titleSubtitleDelayMs(mediaId: String): Int? {
        val row = playbackMemory(mediaId) ?: return null
        if (!row.has("subDelay")) return null
        return row.optInt("subDelay")
    }
    fun setTitleSubtitleDelayMs(mediaId: String, ms: Int) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        row.put("subDelay", ms.coerceIn(-120_000, 120_000))
        writePlayback(mediaId, row)
    }
    fun titleAudioDelayMs(mediaId: String): Int? {
        val row = playbackMemory(mediaId) ?: return null
        if (!row.has("audioDelay")) return null
        return row.optInt("audioDelay")
    }
    fun setTitleAudioDelayMs(mediaId: String, ms: Int) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        row.put("audioDelay", ms.coerceIn(-5_000, 5_000))
        writePlayback(mediaId, row)
    }
    fun titlePlaybackSpeed(mediaId: String): Float? {
        val row = playbackMemory(mediaId) ?: return null
        if (!row.has("speed")) return null
        val hundredths = row.optInt("speed")
        if (hundredths !in 25..400) return null
        return hundredths / 100f
    }
    fun setTitlePlaybackSpeed(mediaId: String, speed: Float) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        row.put("speed", (speed * 100f).toInt().coerceIn(25, 400))
        writePlayback(mediaId, row)
    }
    fun titleMegaSkipSeconds(mediaId: String): Int? {
        val row = playbackMemory(mediaId) ?: return null
        if (!row.has("mega")) return null
        return row.optInt("mega").coerceIn(0, 255)
    }
    fun setTitleChoice(mediaId: String, key: String, value: String?) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        if (value.isNullOrBlank()) row.remove(key) else row.put(key, value)
        writePlayback(mediaId, row)
    }
    fun setTitleNumber(mediaId: String, key: String, value: Int?) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        val keepZero = key == "mega" && value == 0
        if (value == null || value < 0 || (value == 0 && !keepZero)) row.remove(key) else row.put(key, value)
        writePlayback(mediaId, row)
    }
    fun seasonTracksJson(mediaId: String): String = playbackMemory(mediaId)?.optString("seasons").orEmpty()
    fun setSeasonTracksJson(mediaId: String, json: String) {
        val row = playbackMemory(mediaId) ?: org.json.JSONObject()
        row.put("seasons", json)
        writePlayback(mediaId, row)
    }
    private fun writePlayback(mediaId: String, row: org.json.JSONObject) {
        val root = playbackRoot()
        root.put(mediaId, row)
        while (root.length() > 200) root.remove(root.keys().asSequence().first())
        p.edit().putString("playback_memory", root.toString()).apply()
    }
    private fun playbackMemory(mediaId: String) = playbackRoot().optJSONObject(mediaId)
    private fun playbackRoot() = runCatching { org.json.JSONObject(p.getString("playback_memory", "{}")) }.getOrDefault(org.json.JSONObject())

    // ---------------------------------------------------------------- cartes
    /**
     * §personnalisation : reglages fins de la carte (CardStyleSpec), en JSON.
     * Vide = le prereglage du style choisi s'applique tel quel.
     */
    /**
     * §recherche : ordre d'affichage des resultats multi-extensions.
     * INTERLEAVED (tourniquet, defaut) ou GROUPED (bloc par source).
     */
    private val _searchResultOrder = MutableStateFlow(p.getString("search_result_order", "INTERLEAVED") ?: "INTERLEAVED")
    val searchResultOrder: StateFlow<String> = _searchResultOrder
    fun setSearchResultOrder(v: String) {
        val c = dev.endlesssea.app.ui.search.SearchOrdering.Mode.of(v).name
        p.edit().putString("search_result_order", c).apply(); _searchResultOrder.value = c
    }

    private val _cardSpecJson = MutableStateFlow(p.getString("card_spec_json", "") ?: "")
    val cardSpecJson: StateFlow<String> = _cardSpecJson
    fun setCardSpecJson(json: String) {
        val c = json.trim()
        p.edit().putString("card_spec_json", c).apply(); _cardSpecJson.value = c
    }

    private val _cardStyle = MutableStateFlow(migrateCardStyle(p.getString("card_style", "portrait")))
    val cardStyle: StateFlow<String> = _cardStyle
    fun setCardStyle(v: String) {
        val c = dev.endlesssea.app.ui.styles.StyleFamilies.CARDS.normalize(v)
        p.edit().putString("card_style", c).apply(); _cardStyle.value = c
    }

    // ---------------------------------------------------------------- lecteur avancé
    private val _skipSeconds = MutableStateFlow(p.getInt("skip_sec", 10))
    val skipSeconds: StateFlow<Int> = _skipSeconds
    fun setSkipSeconds(v: Int) { val c = if (v in setOf(5, 10, 15, 30, 85)) v else 10; p.edit().putInt("skip_sec", c).apply(); _skipSeconds.value = c }

    /** §mégaskip : secondes du grand saut, molette 0..255. Défaut 85. */
    private val _megaSkipSeconds = MutableStateFlow(p.getInt("mega_skip_sec", 85).coerceIn(0, 255))
    val megaSkipSeconds: StateFlow<Int> = _megaSkipSeconds
    fun setMegaSkipSeconds(v: Int) {
        val c = v.coerceIn(0, 255)
        p.edit().putInt("mega_skip_sec", c).apply(); _megaSkipSeconds.value = c
    }

    /** §auto-skip : passer automatiquement les plages intro/outro marquées (fichiers locaux). */
    private val _autoSkipMarkers = MutableStateFlow(p.getBoolean("auto_skip_markers", true))
    val autoSkipMarkers: StateFlow<Boolean> = _autoSkipMarkers
    fun setAutoSkipMarkers(v: Boolean) { p.edit().putBoolean("auto_skip_markers", v).apply(); _autoSkipMarkers.value = v }

    /**
     * §rendu-vidéo : surface de rendu du lecteur.
     *  - "texture" (défaut) : TextureView, nécessaire aux filtres vidéo ;
     *  - "surface": SurfaceView avec effets GPU désactivés ; privilégie le
     *    chemin HDR natif de l'appareil quand source/décodeur/écran le permettent.
     */
    private val _videoRender = MutableStateFlow(p.getString("video_render", "texture") ?: "texture")
    val videoRender: StateFlow<String> = _videoRender
    fun setVideoRender(v: String) {
        val safe = if (v == "surface") "surface" else "texture"
        p.edit().putString("video_render", safe).apply(); _videoRender.value = safe
    }

    /**
     * §ecran-noir : cet appareil a-t-il deja refuse la chaine d'effets GPU ?
     *
     * Le drapeau vivait en memoire dans EsPlayer, mais le lecteur est recree a
     * chaque ouverture : le refus etait oublie et la chaine GL defaillante
     * reessayee, d'ou un nouvel ecran noir (diagnostic du 12/12 : deux
     * VIDEO_EFFECTS_FALLBACK en neuf secondes, suivis de ERROR_CODE_TIMEOUT).
     * Il est donc persiste ici.
     */
    private val _gpuEffectsBlocked = MutableStateFlow(
        // Le verrou n'est valable que pour la version qui l'a pose : chaque
        // mise a jour peut apporter un shader ou un repli qui change la donne.
        // Sans cette peremption, un appareil verrouille une fois ne reverrait
        // plus jamais le moindre effet, meme corrige.
        p.getBoolean("gpu_effects_blocked", false) &&
            p.getInt("gpu_effects_blocked_build", -1) == dev.endlesssea.app.BuildConfig.VERSION_CODE,
    )
    val gpuEffectsBlocked: StateFlow<Boolean> = _gpuEffectsBlocked
    fun setGpuEffectsBlocked(v: Boolean) {
        p.edit()
            .putBoolean("gpu_effects_blocked", v)
            .putInt("gpu_effects_blocked_build", dev.endlesssea.app.BuildConfig.VERSION_CODE)
            .apply()
        _gpuEffectsBlocked.value = v
    }

    /** §orientation-lecteur : "video" (adapte selon la vidéo), "auto" (capteur libre), "landscape" (paysage) ou "portrait". */
    private val _playerOrientation = MutableStateFlow(
        normalizePlayerOrientation(p.getString("player_orientation", "video") ?: "video"),
    )
    val playerOrientation: StateFlow<String> = _playerOrientation
    fun setPlayerOrientation(v: String) {
        val safe = normalizePlayerOrientation(v)
        p.edit().putString("player_orientation", safe).apply()
        _playerOrientation.value = safe
    }

    private fun normalizePlayerOrientation(v: String): String = when (v.lowercase()) {
        "portrait", "landscape", "auto", "video" -> v.lowercase()
        else -> "video"
    }

    // Filtre vidéo appliqué à la lecture (teinte / saturation / luminosité)
    private val _videoBrightness = MutableStateFlow(p.getFloat("vf_bright", 0f))
    val videoBrightness: StateFlow<Float> = _videoBrightness
    private val _videoSaturation = MutableStateFlow(p.getFloat("vf_sat", 0f))
    val videoSaturation: StateFlow<Float> = _videoSaturation
    private val _videoHue = MutableStateFlow(p.getFloat("vf_hue", 0f))
    val videoHue: StateFlow<Float> = _videoHue
    private val _videoPreset = MutableStateFlow(p.getString("vf_preset", "none") ?: "none")
    val videoPreset: StateFlow<String> = _videoPreset

    /** Applique & persiste un triplet de filtre (valeurs -100..100). [preset] = nom affiché. */
    fun setVideoFilter(brightness: Float, saturation: Float, hue: Float, preset: String) {
        val b = brightness.coerceIn(-100f, 100f); val s = saturation.coerceIn(-100f, 100f); val h = hue.coerceIn(-180f, 180f)
        p.edit().putFloat("vf_bright", b).putFloat("vf_sat", s).putFloat("vf_hue", h).putString("vf_preset", preset).apply()
        _videoBrightness.value = b; _videoSaturation.value = s; _videoHue.value = h; _videoPreset.value = preset
    }

    // Préréglages personnalisés sauvegardés : JSON [{name,b,s,h}]
    private val _videoPresetsJson = MutableStateFlow(p.getString("vf_presets", "[]") ?: "[]")
    val videoPresetsJson: StateFlow<String> = _videoPresetsJson
    fun setVideoPresetsJson(json: String) { p.edit().putString("vf_presets", json).apply(); _videoPresetsJson.value = json }

    // ---------------------------------------------------------------- fond d'écran
    /** Image de fond personnalisée (URI de contenu), dessinée derrière toute l'app. */
    private val _bgImageUri = MutableStateFlow(p.getString("bg_image_uri", null))
    val bgImageUri: StateFlow<String?> = _bgImageUri
    fun setBgImage(uri: String?) {
        p.edit().apply { if (uri == null) remove("bg_image_uri") else putString("bg_image_uri", uri) }.apply()
        _bgImageUri.value = uri
    }

    /**
     * §verre-dynamique : a defaut d'image choisie, utiliser la banniere du
     * dernier titre consulte comme fond (comportement de la référence).
     * Desactive par defaut : on ne change pas l'aspect sans que l'utilisateur
     * l'ait demande.
     */
    private val _glassBgFollowBanner = MutableStateFlow(p.getBoolean("glass_bg_follow_banner", false))
    val glassBgFollowBanner: StateFlow<Boolean> = _glassBgFollowBanner
    fun setGlassBgFollowBanner(v: Boolean) {
        p.edit().putBoolean("glass_bg_follow_banner", v).apply()
        _glassBgFollowBanner.value = v
    }

    /** Assombrissement de l'image de fond (%) pour garder le texte lisible. */
    private val _bgDim = MutableStateFlow(p.getInt("bg_dim", 35))
    val bgDim: StateFlow<Int> = _bgDim
    fun setBgDim(v: Int) { val c = v.coerceIn(0, 90); p.edit().putInt("bg_dim", c).apply(); _bgDim.value = c }

    // ---------------------------------------------------------------- langue audio préférée
    /** Préférence globale VF / VOSTFR appliquée au tri des liens et transmise aux sources. */
    private val _preferredAudioLang = MutableStateFlow(p.getString("pref_audio_lang", "auto") ?: "auto")
    val preferredAudioLang: StateFlow<String> = _preferredAudioLang
    fun setPreferredAudioLang(v: String) {
        val s = if (v in dev.endlesssea.app.ui.details.AudioLanguageChoices.keys) v else "auto"
        p.edit().putString("pref_audio_lang", s).apply()
        _preferredAudioLang.value = s
    }

    /** Qualité de lecture visée : « auto » ou une résolution en pixels. */
    private val _preferredPlaybackQuality = MutableStateFlow(
        p.getString("playback_quality", "auto")?.takeIf { it in PLAYBACK_QUALITY_OPTIONS } ?: "auto",
    )
    val preferredPlaybackQuality: StateFlow<String> = _preferredPlaybackQuality
    fun setPreferredPlaybackQuality(v: String) {
        val safe = v.takeIf { it in PLAYBACK_QUALITY_OPTIONS } ?: "auto"
        p.edit().putString("playback_quality", safe).apply()
        _preferredPlaybackQuality.value = safe
    }

    // ---------------------------------------------------------------- apparence avancée
    /** Teinte appliquée sur le logo de démarrage ("original" ou un nom de ACCENTS). */
    private val _appLogo = MutableStateFlow(dev.endlesssea.app.branding.AppLogos.resolve(p.getString("app_logo", null)).id)
    val appLogo: StateFlow<String> = _appLogo
    fun setAppLogo(id: String) {
        val safe = dev.endlesssea.app.branding.AppLogos.resolve(id).id
        p.edit().putString("app_logo", safe).apply()
        _appLogo.value = safe
        dev.endlesssea.app.branding.ActiveAppLogo.currentId.value = safe
    }

    private val _floatingDebugOverlay = MutableStateFlow(p.getBoolean("floating_debug_overlay", false))
    val floatingDebugOverlay: StateFlow<Boolean> = _floatingDebugOverlay
    fun setFloatingDebugOverlay(enabled: Boolean) {
        p.edit().putBoolean("floating_debug_overlay", enabled).apply()
        _floatingDebugOverlay.value = enabled
    }

    private val _logoTint = MutableStateFlow(p.getString("logo_tint", "original") ?: "original")
    val logoTint: StateFlow<String> = _logoTint
    fun setLogoTint(v: String) { p.edit().putString("logo_tint", v).apply(); _logoTint.value = v }

    /** §bibliothèque-locale : liste des arborescences vidéo SAF (JSON list, persistée). */
    private val _localVideoDirs = MutableStateFlow<List<String>>(loadJsonStringList("local_video_dirs"))
    val localVideoDirs: StateFlow<List<String>> = _localVideoDirs
    fun setLocalVideoDirs(dirs: List<String>) {
        val json = "[\"" + dirs.joinToString("\",\"") { it.replace("\"", " ") } + "\"]"
        p.edit().putString("local_video_dirs", json).apply()
        _localVideoDirs.value = dirs
    }

    /**
     * §bibliothèque-locale : métadonnées éditées par fileUri (JSON objet).
     * Tableau de 6 champs : [titre, affiche, débutIntro(s), finIntro(s), débutOutro(s), type].
     * Les anciens objets à 2 ou 5 champs restent lisibles (champs manquants = null).
     */
    data class LocalFileMeta(
        val title: String? = null,
        val coverUri: String? = null,
        val introStartSec: Int? = null,
        val introEndSec: Int? = null,
        val outroStartSec: Int? = null,
        val mediaType: String? = null,
    )

    fun localFileMetadataSnapshot(): Map<String, LocalFileMeta> =
        dev.endlesssea.app.local.LocalMetadataCodec.decodeAll(p.getString("local_file_meta", "{}") ?: "{}")

    fun localFileMeta(uri: String): LocalFileMeta = localFileMetadataSnapshot()[uri] ?: LocalFileMeta()

    fun setLocalFileMeta(uri: String, meta: LocalFileMeta) {
        val values = localFileMetadataSnapshot() + (uri to meta)
        p.edit().putString("local_file_meta", dev.endlesssea.app.local.LocalMetadataCodec.encode(values)).apply()
        _visibleLocalMetaTick.value++
    }

    /** Nouvelle signature (tableaux) — compatibilité binaire non requise (usage interne). */
    fun setLocalFileMeta(uri: String, title: String?, coverUri: String?) =
        setLocalFileMeta(uri, LocalFileMeta(title = title, coverUri = coverUri))

    private val _visibleLocalMetaTick = MutableStateFlow(0)
    val localMetaTick: StateFlow<Int> = _visibleLocalMetaTick

        /** §glisser-serveurs : ordre de priorité des serveurs, persistant (JSON liste). */
    private val _serverOrder = MutableStateFlow<List<String>>(loadJsonStringList("server_order"))
    val serverOrder: StateFlow<List<String>> = _serverOrder
    fun setServerOrder(order: List<String>) {
        val safe = order.map { it.replace("\\", " ").replace("\"", "'") }
        val json = "[\"" + safe.joinToString("\",\"") + "\"]"
        p.edit().putString("server_order", json).apply()
        _serverOrder.value = safe
    }

    private val _serverRanks = MutableStateFlow(dev.endlesssea.app.downloads.ServerRanks.decode(p.getString("server_ranks", null)))
    val serverRanks: StateFlow<Map<String, dev.endlesssea.app.downloads.ServerRank>> = _serverRanks
    fun setServerRanks(ranks: Map<String, dev.endlesssea.app.downloads.ServerRank>) {
        p.edit().putString("server_ranks", dev.endlesssea.app.downloads.ServerRanks.encode(ranks)).apply()
        _serverRanks.value = ranks
    }

    /** One ordered list of sources. First is tried first. Not a per-server language matrix. */
    private val _sourcePriority = MutableStateFlow(loadJsonStringList("source_priority"))
    val sourcePriority: StateFlow<List<String>> = _sourcePriority
    fun setSourcePriority(order: List<String>) {
        val safe = order.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        p.edit().putString("source_priority", org.json.JSONArray(safe).toString()).apply()
        _sourcePriority.value = safe
    }
    fun rememberSources(names: List<String>) {
        val current = _sourcePriority.value
        val extra = names.map { it.trim() }.filter { name ->
            name.isNotBlank() && current.none { it.equals(name, true) }
        }.distinctBy { it.lowercase() }
        if (extra.isNotEmpty()) setSourcePriority(current + extra)
    }

    private val defaultLanguagePriority = listOf("VF", "VOSTFR", "MULTI", "VO", "OTHER")
    private val _languagePriority = MutableStateFlow(
        loadJsonStringList("language_priority").ifEmpty { defaultLanguagePriority },
    )
    val languagePriority: StateFlow<List<String>> = _languagePriority
    fun setLanguagePriority(order: List<String>) {
        val safe = order.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            .ifEmpty { defaultLanguagePriority }
        p.edit().putString("language_priority", org.json.JSONArray(safe).toString()).apply()
        _languagePriority.value = safe
    }

    private val defaultPlaybackPriorityIds =
        dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_PLAYBACK.map { it.id }
    private val _playbackPriorityOrder = MutableStateFlow(
        dev.endlesssea.app.downloads.PriorityCriterion.decode(
            loadJsonStringList("playback_priority_criteria"),
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_PLAYBACK,
        ).map { it.id },
    )
    val playbackPriorityOrder: StateFlow<List<String>> = _playbackPriorityOrder
    fun setPlaybackPriorityOrder(ids: List<String>) {
        val decoded = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            ids,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_PLAYBACK,
        ).map { it.id }
        p.edit().putString("playback_priority_criteria", org.json.JSONArray(decoded).toString()).apply()
        _playbackPriorityOrder.value = decoded
    }

    private val defaultDownloadPriorityIds =
        dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD.map { it.id }
    private val _downloadPriorityOrder = MutableStateFlow(
        dev.endlesssea.app.downloads.PriorityCriterion.decode(
            loadJsonStringList("download_priority_criteria"),
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
        ).map { it.id },
    )
    val downloadPriorityOrder: StateFlow<List<String>> = _downloadPriorityOrder
    fun setDownloadPriorityOrder(ids: List<String>) {
        val decoded = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            ids,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
        ).map { it.id }
        p.edit().putString("download_priority_criteria", org.json.JSONArray(decoded).toString()).apply()
        _downloadPriorityOrder.value = decoded
    }

    private val _preferDirectDownload = MutableStateFlow(p.getBoolean("prefer_direct_download", false))
    val preferDirectDownload: StateFlow<Boolean> = _preferDirectDownload
    fun setPreferDirectDownload(v: Boolean) {
        p.edit().putBoolean("prefer_direct_download", v).apply()
        _preferDirectDownload.value = v
    }

    fun buildPriorityConfig(
        mediaId: String? = null,
        serverPriorityOverride: List<String>? = null,
        excludedServers: Set<String> = emptySet(),
        explicitLanguage: dev.endlesssea.extensions.api.model.AudioLang? = null,
        explicitQuality: dev.endlesssea.extensions.api.model.Quality? = null,
        serverRanksOverride: Map<String, dev.endlesssea.app.downloads.ServerRank>? = null,
    ): dev.endlesssea.app.downloads.PriorityConfig = dev.endlesssea.app.downloads.PriorityConfig(
        playbackCriteria = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            _playbackPriorityOrder.value,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_PLAYBACK,
        ),
        downloadCriteria = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            _downloadPriorityOrder.value,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
        ),
        sourcePriority = _sourcePriority.value,
        serverOrder = serverPriorityOverride ?: _serverOrder.value,
        serverRanks = serverRanksOverride ?: _serverRanks.value,
        languageOrder = _languagePriority.value,
        preferredLanguage = (mediaId?.let(::titleAudio) ?: _preferredAudioLang.value),
        preferredQuality = (mediaId?.let(::titleQuality) ?: _preferredPlaybackQuality.value),
        rememberedServer = mediaId?.let(::rememberedServer),
        rememberedAudio = mediaId?.let(::rememberedAudio),
        explicitLanguage = explicitLanguage,
        explicitQuality = explicitQuality,
        excludedServers = excludedServers,
        preferDirectDownloads = _preferDirectDownload.value,
        includeHealthPenalty = true,
    )

    /** Local gate only. Empty means off. The value is a hash, never a program. */
    private val _appLockHash = MutableStateFlow(p.getString("app_lock_hash", "") ?: "")
    val appLockHash: StateFlow<String> = _appLockHash
    fun setAppLockCode(code: String) {
        val clean = code.trim()
        // Tranche 15 F : PBKDF2 salé versionné (AppLockHash v2), fini le
        // SHA-256 non salé cassable hors-ligne.
        val hash = if (clean.length < 4) "" else
            dev.endlesssea.app.max13g.AppLockHash.create(clean)
        p.edit().putString("app_lock_hash", hash).apply()
        _appLockHash.value = hash
    }
    fun matchesAppLock(code: String): Boolean {
        val stored = _appLockHash.value
        val clean = code.trim()
        val ok = dev.endlesssea.app.max13g.AppLockHash.verify(clean, stored)
        if (ok && dev.endlesssea.app.max13g.AppLockHash.needsUpgrade(stored)) {
            // Migration sans perte : l'ancien format vient d'être prouvé,
            // on réécrit en v2 avec le code saisi.
            val upgraded = dev.endlesssea.app.max13g.AppLockHash.create(clean)
            p.edit().putString("app_lock_hash", upgraded).apply()
            _appLockHash.value = upgraded
        }
        return ok
    }

    /** Remet les réglages d'affichage, de lecture et de téléchargement. Comptes, jetons, bibliothèque et fichiers restent. */
    fun resetKeepingPersonalData() {
        val keep = p.all.keys.filter { key ->
            key in setOf(
                "extension_repos", "extension_repo_seeded", "jimaku_key", "anime_schedule_token",
                "first_run_done", "statistics_tab_migrated", "local_file_meta", "lib_categories",
                "app_lock_hash",
            ) || key.startsWith("lib_cat_items_")
        }
        val saved = keep.associateWith { p.all[it] }
        p.edit().clear().apply()
        val edit = p.edit()
        saved.forEach { (key, value) ->
            when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Long -> edit.putLong(key, value)
                is Float -> edit.putFloat(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        edit.apply()
    }

    /**
     * §catégories-perso : catégories créées par l'utilisateur dans la bibliothèque
     * (onglets en plus de Favoris/Anime/Films/…). Stockées en liste JSON.
     */
    private val _customCategories = MutableStateFlow<List<String>>(loadJsonStringList("lib_categories"))
    val customCategories: StateFlow<List<String>> = _customCategories
    fun addCustomCategory(name: String) {
        val clean = name.trim().replace("\"", "'").take(24)
        if (clean.isBlank() || _customCategories.value.any { it.equals(clean, true) }) return
        val next = _customCategories.value + clean
        p.edit().putString("lib_categories", org.json.JSONArray(next).toString()).apply()
        _customCategories.value = next
    }
    fun removeCustomCategory(name: String) {
        val next = _customCategories.value.filterNot { it == name }
        p.edit().putString("lib_categories", org.json.JSONArray(next).toString()).apply()
        _customCategories.value = next
        p.edit().remove("lib_cat_items_" + name).apply()
        _categoryItemsTick.value++
    }

    /** §catégories-perso : contenu d'une catégorie (URIs de fichiers locaux ou mediaId). */
    private val _categoryItemsTick = MutableStateFlow(0)
    val categoryItemsTick: StateFlow<Int> = _categoryItemsTick
    fun categoryItems(name: String): List<String> = loadJsonStringList("lib_cat_items_" + name)
    fun toggleCategoryItem(name: String, item: String) {
        val cur = categoryItems(name)
        val next = if (item in cur) cur - item else cur + item
        p.edit().putString("lib_cat_items_" + name, org.json.JSONArray(next).toString()).apply()
        _categoryItemsTick.value++
    }

    fun setCategoryItems(name: String, items: List<String>) {
        p.edit().putString("lib_cat_items_" + name, org.json.JSONArray(items.distinct()).toString()).apply()
        _categoryItemsTick.value++
    }

    /** §bordures : force des liserés de l'interface (0 = aucune, 100 = marquées). */
    private val _borderStrength = MutableStateFlow(p.getInt("border_strength", 18))
    val borderStrength: StateFlow<Int> = _borderStrength
    fun setBorderStrength(v: Int) {
        val safe = v.coerceIn(0, 100)
        p.edit().putInt("border_strength", safe).apply(); _borderStrength.value = safe
    }

    /** §recherche-sources : identifiants d'extensions EXCLUES de la recherche. */
    private val _searchExcluded = MutableStateFlow(loadJsonStringList("search_excluded").toSet())
    val searchExcluded: StateFlow<Set<String>> = _searchExcluded
    fun toggleSearchExcluded(id: String) {
        val next = if (id in _searchExcluded.value) _searchExcluded.value - id else _searchExcluded.value + id
        p.edit().putString("search_excluded", "[\"" + next.joinToString("\",\"") + "\"]").apply()
        _searchExcluded.value = next
    }

    /** §recherche-resultats : n'afficher que les résultats (sans en-têtes de source). */
    private val _searchResultsOnly = MutableStateFlow(p.getBoolean("search_results_only", false))
    val searchResultsOnly: StateFlow<Boolean> = _searchResultsOnly
    fun setSearchResultsOnly(v: Boolean) {
        p.edit().putBoolean("search_results_only", v).apply(); _searchResultsOnly.value = v
    }

    /** §bibliotheque-locale-fusion : afficher les fichiers locaux avec le reste. */
    private val _mergeLocalLibrary = MutableStateFlow(p.getBoolean("merge_local_library", true))
    val mergeLocalLibrary: StateFlow<Boolean> = _mergeLocalLibrary
    fun setMergeLocalLibrary(v: Boolean) {
        p.edit().putBoolean("merge_local_library", v).apply(); _mergeLocalLibrary.value = v
    }

    // ---------------------------------------------------------------- LECTEUR
    // Positions seekbar/outils (player_progress_pos / player_tools_pos) :
    // propriétaire unique = PlayerUiPrefs (branchées aux thèmes en
    // tranche 3). Les flux doublons d'ici, sans lecteur, ont été retirés
    // à l'intégration tranches 5-6 (audit F) ; les clés et valeurs sont
    // inchangées, relues par PlayerUiPrefs sur le même fichier.
    private val _playerToolOrder = MutableStateFlow(p.getString("player_tool_order", "") ?: "")
    val playerToolOrder: StateFlow<String> = _playerToolOrder
    fun setPlayerToolOrder(v: String) {
        p.edit().putString("player_tool_order", v).apply(); _playerToolOrder.value = v
    }

    /** §lecteur-placement : côté de la pastille mégaskip ("right" / "left"). */
    private val _megaSkipSide = MutableStateFlow(p.getString("player_mega_side", "right") ?: "right")
    val megaSkipSide: StateFlow<String> = _megaSkipSide
    fun setMegaSkipSide(v: String) {
        val safe = if (v == "left") "left" else "right"
        p.edit().putString("player_mega_side", safe).apply(); _megaSkipSide.value = safe
    }

    /** §barre-progression : épaisseur en dp (2..12) et bouts arrondis. */
    private val _progressThickness = MutableStateFlow(p.getInt("player_progress_thickness", 6).coerceIn(2, 14))
    val progressThickness: StateFlow<Int> = _progressThickness
    fun setProgressThickness(v: Int) {
        val safe = v.coerceIn(2, 14)
        p.edit().putInt("player_progress_thickness", safe).apply(); _progressThickness.value = safe
    }
    private val _progressRounded = MutableStateFlow(p.getBoolean("player_progress_round", true))
    val progressRounded: StateFlow<Boolean> = _progressRounded
    fun setProgressRounded(v: Boolean) {
        p.edit().putBoolean("player_progress_round", v).apply(); _progressRounded.value = v
    }

    /**
     * §theme-lecteur : les anciens identifiants gardent leur équivalent ;
     * les valeurs absentes retombent sur "epure", y compris après restauration.
     */
    private val _playerTheme = MutableStateFlow(run {
        // Make the requested visual rebuild visible once ; keep the old choice recoverable.
        if (!p.getBoolean("player_essential_v1", false)) {
            p.edit().putString("player_theme_before_essential", p.getString("player_theme", "default"))
                .putString("player_theme", "epure").putBoolean("player_essential_v1", true).apply()
            "epure"
        } else migratePlayerTheme(p.getString("player_theme", "epure"))
    })
    val playerTheme: StateFlow<String> = _playerTheme
    fun setPlayerTheme(v: String) {
        val safe = migratePlayerTheme(v)
        p.edit().putString("player_theme", safe).apply(); _playerTheme.value = safe
    }

    /** §cadrage-video : mode mémorisé (0..8, voir VideoFraming). */
    private val _playerFramingMode = MutableStateFlow(p.getInt("player_framing_mode", 0).coerceIn(0, 8))
    val playerFramingMode: StateFlow<Int> = _playerFramingMode
    fun setPlayerFramingMode(v: Int) {
        val safe = v.coerceIn(0, 8)
        p.edit().putInt("player_framing_mode", safe).apply()
        _playerFramingMode.value = safe
    }

    private val _seekThumb = MutableStateFlow(p.getInt("seek_thumb", 12).coerceIn(8, 20))
    val seekThumb: StateFlow<Int> = _seekThumb
    fun setSeekThumb(v: Int) { val safe = v.coerceIn(8, 20); p.edit().putInt("seek_thumb", safe).apply(); _seekThumb.value = safe }
    private val _seekBuffer = MutableStateFlow(p.getInt("seek_buffer", 3).coerceIn(2, 8))
    val seekBuffer: StateFlow<Int> = _seekBuffer
    fun setSeekBuffer(v: Int) { val safe = v.coerceIn(2, 8); p.edit().putInt("seek_buffer", safe).apply(); _seekBuffer.value = safe }
    private val _seekHideThumb = MutableStateFlow(p.getBoolean("seek_hide_thumb", false))
    val seekHideThumb: StateFlow<Boolean> = _seekHideThumb
    fun setSeekHideThumb(v: Boolean) { p.edit().putBoolean("seek_hide_thumb", v).apply(); _seekHideThumb.value = v }

    /**
     * §sous-titres (conversation 1) : décalage appliqué aux pistes externes
     * (négatif = sous-titres en avance, positif = en retard), en millisecondes.
     */
    private val _subtitleDelayMs = MutableStateFlow(p.getInt("player_sub_delay_ms", 0))
    val subtitleDelayMs: StateFlow<Int> = _subtitleDelayMs
    fun setSubtitleDelayMs(v: Int) {
        val ms = v.coerceIn(-30_000, 30_000)
        p.edit().putInt("player_sub_delay_ms", ms).apply(); _subtitleDelayMs.value = ms
    }

    private val _audioDelayMs = MutableStateFlow(p.getInt("player_audio_delay_ms", 0))
    val audioDelayMs: StateFlow<Int> = _audioDelayMs
    fun setAudioDelayMs(v: Int) {
        val ms = v.coerceIn(-5_000, 5_000)
        p.edit().putInt("player_audio_delay_ms", ms).apply(); _audioDelayMs.value = ms
    }

    private val _settingsEssentialMode = MutableStateFlow(p.getBoolean("settings_essential_mode", true))
    val settingsEssentialMode: StateFlow<Boolean> = _settingsEssentialMode
    fun setSettingsEssentialMode(v: Boolean) {
        p.edit().putBoolean("settings_essential_mode", v).apply(); _settingsEssentialMode.value = v
    }

    /** §audio (conversation 1) : boost de 100 % (normal) à 200 % (×2). */
    private val _audioBoostPercent = MutableStateFlow(p.getInt("player_audio_boost", 100))
    val audioBoostPercent: StateFlow<Int> = _audioBoostPercent
    fun setAudioBoostPercent(v: Int) {
        val percent = v.coerceIn(100, 200)
        p.edit().putInt("player_audio_boost", percent).apply(); _audioBoostPercent.value = percent
    }

    /** §amelioration-video : post-traitement léger appliqué à l'image. */
    private val _videoEnhance = MutableStateFlow(p.getString("video_enhance", "none") ?: "none")
    val videoEnhance: StateFlow<String> = _videoEnhance
    fun setVideoEnhance(v: String) {
        p.edit().putString("video_enhance", v).apply(); _videoEnhance.value = v
    }

    /** §filtres-video : contraste (0.5..2), gamma (0.5..2), netteté (0..1), température (-1..1). */
    private val _videoContrast = MutableStateFlow(p.getFloat("vf_contrast", 1f))
    val videoContrast: StateFlow<Float> = _videoContrast
    private val _videoGamma = MutableStateFlow(p.getFloat("vf_gamma", 1f))
    val videoGamma: StateFlow<Float> = _videoGamma
    private val _videoSharp = MutableStateFlow(p.getFloat("vf_sharp", 0f))
    val videoSharp: StateFlow<Float> = _videoSharp
    private val _videoTemp = MutableStateFlow(p.getFloat("vf_temp", 0f))
    val videoTemp: StateFlow<Float> = _videoTemp
    fun setVideoAdvanced(contrast: Float, gamma: Float, sharp: Float, temp: Float) {
        p.edit()
            .putFloat("vf_contrast", contrast).putFloat("vf_gamma", gamma)
            .putFloat("vf_sharp", sharp).putFloat("vf_temp", temp).apply()
        _videoContrast.value = contrast; _videoGamma.value = gamma
        _videoSharp.value = sharp; _videoTemp.value = temp
    }

    /** §historique-local : les vidéos locales apparaissent dans « Reprendre la lecture ». */
    private val _localInHistory = MutableStateFlow(p.getBoolean("local_in_history", true))
    val localInHistory: StateFlow<Boolean> = _localInHistory
    fun setLocalInHistory(v: Boolean) {
        p.edit().putBoolean("local_in_history", v).apply(); _localInHistory.value = v
    }

    /** §fichiers-caches : inclure les fichiers/dossiers commençant par «. ». */
    private val _showHiddenFiles = MutableStateFlow(p.getBoolean("show_hidden_files", false))
    val showHiddenFiles: StateFlow<Boolean> = _showHiddenFiles
    fun setShowHiddenFiles(v: Boolean) {
        p.edit().putBoolean("show_hidden_files", v).apply(); _showHiddenFiles.value = v
    }

    /** §affichage-dossiers : "folders" (par dossier) ou "flat" (tous les fichiers). */
    private val _localFolderView = MutableStateFlow(p.getString("local_folder_view", "folders") ?: "folders")
    val localFolderView: StateFlow<String> = _localFolderView
    fun setLocalFolderView(v: String) {
        val safe = if (v == "flat") "flat" else "folders"
        p.edit().putString("local_folder_view", safe).apply(); _localFolderView.value = safe
    }

    /** §reprise-fiche : proposer de reprendre la lecture en ouvrant une fiche. */
    private val _resumePrompt = MutableStateFlow(p.getBoolean("resume_prompt", true))
    val resumePrompt: StateFlow<Boolean> = _resumePrompt
    fun setResumePrompt(v: Boolean) {
        p.edit().putBoolean("resume_prompt", v).apply(); _resumePrompt.value = v
    }

    /** §fond-flou : flou appliqué à l'image d'arrière-plan (0..25 dp). */
    private val _bgBlur = MutableStateFlow(p.getInt("bg_blur", 0))
    val bgBlur: StateFlow<Int> = _bgBlur
    fun setBgBlur(v: Int) {
        val safe = v.coerceIn(0, 25)
        p.edit().putInt("bg_blur", safe).apply(); _bgBlur.value = safe
    }

    /** §langues-extensions : langues retenues pour les sources (vide = toutes). */
    private val _extLanguages = MutableStateFlow(loadJsonStringList("ext_languages").toSet())
    val extLanguages: StateFlow<Set<String>> = _extLanguages
    fun toggleExtLanguage(code: String) {
        val next = if (code in _extLanguages.value) _extLanguages.value - code else _extLanguages.value + code
        p.edit().putString("ext_languages", "[\"" + next.joinToString("\",\"") + "\"]").apply()
        _extLanguages.value = next
    }

    fun clearExtLanguages() {
        p.edit().putString("ext_languages", "[]").apply()
        _extLanguages.value = emptySet()
    }

    /**
     * §upscale : facteur d'agrandissement de l'image (1 = natif, 1.5, 2…).
     * On parle d'ÉCHELLE, pas de « 720p/1080p » : le résultat dépend de la
     * définition de la source, pas d'une cible fixe.
     */
    private val _videoScale = MutableStateFlow(p.getFloat("video_scale", 1f))
    val videoScale: StateFlow<Float> = _videoScale
    fun setVideoScale(v: Float) {
        val safe = v.coerceIn(1f, 2f)
        p.edit().putFloat("video_scale", safe).apply(); _videoScale.value = safe
    }

    /**
     * §upscale-niveaux (conversation 1) : niveau global d'agrandissement —
     * off / auto / performance / quality. Le niveau pilote l'échelle et les
     * contours ; les curseurs manuels restent disponibles en réglage fin.
     */
    private val _upscaleLevel = MutableStateFlow(p.getString("upscale_level", "off") ?: "off")
    val upscaleLevel: StateFlow<String> = _upscaleLevel
    fun setUpscaleLevel(v: String) {
        p.edit().putString("upscale_level", v).apply(); _upscaleLevel.value = v
    }

    /** §thermique (conversation 1) : réduire l'upscaling si l'appareil chauffe. */
    private val _thermalGuard = MutableStateFlow(p.getBoolean("thermal_guard", true))
    val thermalGuard: StateFlow<Boolean> = _thermalGuard
    fun setThermalGuard(v: Boolean) {
        p.edit().putBoolean("thermal_guard", v).apply(); _thermalGuard.value = v
    }

    /** §upscale : intensité du renforcement de contours (0..2). */
    private val _videoSharpen = MutableStateFlow(p.getFloat("video_sharpen", 0.6f))
    val videoSharpen: StateFlow<Float> = _videoSharpen
    fun setVideoSharpen(v: Float) {
        val safe = v.coerceIn(0f, 2f)
        p.edit().putFloat("video_sharpen", safe).apply(); _videoSharpen.value = safe
    }

    /** §telechargements : tous les emplacements de stockage déjà utilisés. */
    private val _storageHistory = MutableStateFlow(
        (p.getString("storage_history", "") ?: "").split("|").filter { it.isNotBlank() },
    )
    val storageHistory: StateFlow<List<String>> = _storageHistory
    fun rememberStorageRoot(uri: String) {
        if (uri.isBlank()) return
        val next = (_storageHistory.value + uri).distinct().takeLast(8)
        p.edit().putString("storage_history", next.joinToString("|")).apply()
        _storageHistory.value = next
    }

    /** §lisibilite : ombre portée sur les textes (meilleure lecture). */
    private val _textOutline = MutableStateFlow(p.getBoolean("text_outline", true))
    val textOutline: StateFlow<Boolean> = _textOutline
    fun setTextOutline(v: Boolean) {
        p.edit().putBoolean("text_outline", v).apply(); _textOutline.value = v
    }

    /** §luminosite : éclaircissement des surfaces sombres (0..40 %). */
    private val _playerScreenBrightness = MutableStateFlow(p.getInt("player_screen_brightness", 75).coerceIn(10, 100))
    val playerScreenBrightness: StateFlow<Int> = _playerScreenBrightness
    fun setPlayerScreenBrightness(value: Int) {
        val safe = value.coerceIn(10, 100)
        p.edit().putInt("player_screen_brightness", safe).apply()
        _playerScreenBrightness.value = safe
    }

    private val _uiBrightness = MutableStateFlow(p.getInt("ui_brightness", 18))
    val uiBrightness: StateFlow<Int> = _uiBrightness
    fun setUiBrightness(v: Int) {
        val safe = v.coerceIn(0, 40)
        p.edit().putInt("ui_brightness", safe).apply(); _uiBrightness.value = safe
    }

    /**
     * §stockage : dossier choisi par l'utilisateur (SAF).
     * C'est le MÊME réglage que « Emplacement des téléchargements » — un seul
     * dossier pour les téléchargements et la bibliothèque hors ligne.
     */
    val storageRoot: StateFlow<String?> get() = storageUri
    fun setStorageRoot(uri: String?) = setStorageUri(uri)

    /** L'utilisateur a fermé la demande d'emplacement sans en choisir un. */
    private val _storagePromptDismissed = MutableStateFlow(p.getBoolean("storage_prompt_dismissed", false))
    val storagePromptDismissed: StateFlow<Boolean> = _storagePromptDismissed
    fun setStoragePromptDismissed(v: Boolean) {
        p.edit().putBoolean("storage_prompt_dismissed", v).apply()
        _storagePromptDismissed.value = v
    }

    private fun loadJsonStringList(key: String): List<String> = runCatching {
        val values = org.json.JSONArray(p.getString(key, "[]") ?: "[]")
        (0 until values.length()).map { values.getString(it) }
    }.getOrDefault(emptyList())

    /** Variante Glass §24 : teinte dominante du verre ("auto" ou nom de ACCENTS). */
    private val _glassVariant = MutableStateFlow(p.getString("glass_variant", "auto") ?: "auto")
    val glassVariant: StateFlow<String> = _glassVariant
    fun setGlassVariant(v: String) { p.edit().putString("glass_variant", v).apply(); _glassVariant.value = v }

    /** §verre-liquide : intensité du dégradé « liquide » sur les cartes verre (0 = off, 100 = fort). */
    private val _liquidGlass = MutableStateFlow(p.getInt("liquid_glass", 70))
    val liquidGlass: StateFlow<Int> = _liquidGlass
    fun setLiquidGlass(v: Int) {
        val c = v.coerceIn(0, 100)
        p.edit().putInt("liquid_glass", c).apply(); _liquidGlass.value = c
    }

    /** §couleurs : liaisons accent → verre (les deux se fondent ; une couleur pour tout). */
    private val _accentLinkedToGlass = MutableStateFlow(p.getBoolean("accent_glass_link", true))
    val accentLinkedToGlass: StateFlow<Boolean> = _accentLinkedToGlass
    fun setAccentLinkedToGlass(v: Boolean) { p.edit().putBoolean("accent_glass_link", v).apply(); _accentLinkedToGlass.value = v }

    /** Police de l'app : "system" (défaut) | "outfit" | "rubik" | "lora". */
    private val _fontId = MutableStateFlow(p.getString("font_id", "system") ?: "system")
    val fontId: StateFlow<String> = _fontId
    fun setFontId(v: String) { p.edit().putString("font_id", v).apply(); _fontId.value = v }

    // ---------------------------------------------------------------- réseau
    /** Mode DNS §9 : "system" (défaut) | "cloudflare" | "google". Appliqué au prochain démarrage. */
    private val _dnsMode = MutableStateFlow(p.getString("dns_mode", "system") ?: "system")
    val dnsMode: StateFlow<String> = _dnsMode
    fun setDnsMode(v: String) {
        val allowed = setOf("system", "cloudflare", "google", "quad9", "adguard", "mullvad", "custom")
        val m = if (v in allowed) v else "system"
        p.edit().putString("dns_mode", m).apply()
        _dnsMode.value = m
        dev.endlesssea.core.net.EsNet.dnsMode = m
    }

    private val _customDohUrl = MutableStateFlow(p.getString("dns_custom_url", "") ?: "")
    val customDohUrl: StateFlow<String> = _customDohUrl
    fun setCustomDohUrl(v: String) {
        val url = v.trim()
        p.edit().putString("dns_custom_url", url).apply()
        _customDohUrl.value = url
        dev.endlesssea.core.net.EsNet.customDohUrl = url
    }

    // ------------------------------------------------ §styles-ui : styles & mise en page
    // Chaque réglage visuel de la page « Interface » est persisté ici
    // et republié dans UiTuning par MainActivity, pour que les composants « verre »,
    // les cartes et la barre de navigation le lisent sans injection Hilt.

    /** Préréglage global d'interface : "endless_sea" | "epure_m3" | "minimal". */
    private val _interfaceStyle = MutableStateFlow(p.getString("style_interface", "endless_sea") ?: "endless_sea")
    val interfaceStyle: StateFlow<String> = _interfaceStyle
    fun setInterfaceStyle(v: String) {
        val safe = if (v in setOf("endless_sea", "epure_m3", "minimal")) v else "endless_sea"
        p.edit().putString("style_interface", safe).apply()
        _interfaceStyle.value = safe
    }

    /**
     * §presentations-modulaires : presentation choisie pour chaque section.
     *
     * Une seule entree de preferences par section, cle
     * `section_skin_<section>`, normalisee par le registre pour qu'une
     * valeur devenue inconnue (presentation retiree) retombe proprement sur
     * le defaut au lieu d'afficher un ecran vide.
     */
    private val _sectionSkins = MutableStateFlow(
        dev.endlesssea.app.ui.skins.SectionSkins.sections.associate { section ->
            section.id to section.normalize(p.getString(dev.endlesssea.app.ui.skins.SectionSkins.prefKey(section.id), null))
        },
    )
    val sectionSkins: StateFlow<Map<String, String>> = _sectionSkins

    fun setSectionSkin(sectionId: String, skinId: String) {
        val section = dev.endlesssea.app.ui.skins.SectionSkins.section(sectionId) ?: return
        val safe = section.normalize(skinId)
        p.edit().putString(dev.endlesssea.app.ui.skins.SectionSkins.prefKey(sectionId), safe).apply()
        _sectionSkins.value = _sectionSkins.value.toMutableMap().apply { put(sectionId, safe) }
    }

    /**
     * §accueil : preferences par rangee d'accueil (ordre, masquage, renommage).
     *
     * Serialisees en JSON sous une seule cle : le nombre de rangees depend des
     * extensions installees, une cle par champ serait ingerable.
     */
    /**
     * §accueil-par-profil : rangées/collections/recherches sauvegardées de
     * l'accueil cloisonnées par profil. Le profil par défaut garde la clé
     * historique `home_section_prefs` (migration : rien ne bouge pour lui) ;
     * les autres profils ont leur propre clé, créée vide — aucun contenu
     * par défaut, l'accueil d'un nouveau profil part des rangées sources.
     */
    private fun homeSectionPrefsKey(profileId: String): String =
        if (profileId.isBlank() || profileId == "default") {
            "home_section_prefs"
        } else {
            "home_section_prefs_$profileId"
        }

    private fun loadHomeSectionPrefs(): Map<String, dev.endlesssea.app.ui.home.HomeSectionPref> =
        dev.endlesssea.app.ui.home.HomeSectionPrefs.fromJson(
            p.getString(
                homeSectionPrefsKey(p.getString("active_profile_id", "default") ?: "default"),
                null,
            ),
        )

    private val _homeSectionPrefs = MutableStateFlow(loadHomeSectionPrefs())
    val homeSectionPrefs: StateFlow<Map<String, dev.endlesssea.app.ui.home.HomeSectionPref>> = _homeSectionPrefs

    fun setHomeSectionPrefs(value: Map<String, dev.endlesssea.app.ui.home.HomeSectionPref>) {
        val key = homeSectionPrefsKey(p.getString("active_profile_id", "default") ?: "default")
        p.edit().putString(key, dev.endlesssea.app.ui.home.HomeSectionPrefs.toJson(value)).apply()
        _homeSectionPrefs.value = value
    }

    /** §accueil-par-profil : efface l'accueil d'un profil supprimé (cascade). */
    fun clearHomeSectionPrefsForProfile(profileId: String) {
        if (profileId.isBlank() || profileId == "default") return
        p.edit().remove(homeSectionPrefsKey(profileId)).apply()
    }

    /** Masque ou reaffiche une rangee d'accueil. */
    fun setHomeSectionEnabled(key: String, enabled: Boolean) {
        val current = _homeSectionPrefs.value
        val pref = current[key] ?: dev.endlesssea.app.ui.home.HomeSectionPref(key = key)
        setHomeSectionPrefs(current + (key to pref.copy(enabled = enabled)))
    }

    /** Renomme une rangee d'accueil ; une chaine vide retablit le titre d'origine. */
    fun setHomeSectionTitle(key: String, title: String) {
        val current = _homeSectionPrefs.value
        val pref = current[key] ?: dev.endlesssea.app.ui.home.HomeSectionPref(key = key)
        setHomeSectionPrefs(current + (key to pref.copy(customTitle = title.trim())))
    }

    /** Deplace une rangee d'accueil parmi les rangees visibles. */
    fun moveHomeSection(visibleKeys: List<String>, key: String, targetIndex: Int) {
        setHomeSectionPrefs(
            dev.endlesssea.app.ui.home.HomeSectionPrefs.reorder(visibleKeys, _homeSectionPrefs.value, key, targetIndex),
        )
    }

    /** Retablit l'accueil d'origine. */
    fun resetHomeSectionPrefs() = setHomeSectionPrefs(emptyMap())

    /** Style des cartes d'historique : variante du registre `history` (défaut "bootiful"). */
    private val _historyCardStyle = MutableStateFlow(p.getString("history_card_style", "bootiful") ?: "bootiful")
    val historyCardStyle: StateFlow<String> = _historyCardStyle
    fun setHistoryCardStyle(v: String) {
        val c = dev.endlesssea.app.ui.styles.StyleFamilies.HISTORY.normalize(v)
        p.edit().putString("history_card_style", c).apply(); _historyCardStyle.value = c
    }

    /** Carrousel d'accueil : "classic" (bannière pleine largeur) | "portrait" (affiches verticales). */
    private val _carouselStyle = MutableStateFlow(p.getString("carousel_style", "classic") ?: "classic")
    val carouselStyle: StateFlow<String> = _carouselStyle
    fun setCarouselStyle(v: String) {
        val c = dev.endlesssea.app.ui.styles.StyleFamilies.CAROUSEL.normalize(v)
        p.edit().putString("carousel_style", c).apply(); _carouselStyle.value = c
    }

    // §nettoyage : « navBarLayout » (legacy / modern) a ete supprime. Aucun
    // ecran ne l'affichait, aucun rendu ne le lisait, et la disposition de
    // la barre est pilotee depuis par « navBarStyle » (classic / dynamic /
    // reference). Garder les deux invitait a brancher le mauvais.

    private fun mult(key: String, def: Float) = MutableStateFlow(p.getFloat(key, def).coerceIn(0f, 5f))
    private fun saveMult(key: String, flow: MutableStateFlow<Float>, v: Float) {
        val c = (Math.round(v * 10f) / 10f).coerceIn(0f, 5f)
        p.edit().putFloat(key, c).apply(); flow.value = c
    }

    /** Intensité du halo lumineux des éléments (0..5, défaut 1). */
    private val _glowMultiplier = mult("glow_mult", 1f)
    val glowMultiplier: StateFlow<Float> = _glowMultiplier
    fun setGlowMultiplier(v: Float) = saveMult("glow_mult", _glowMultiplier, v)

    /** Rayon des coins des éléments d'interface (0..5, défaut 1). */
    private val _radiusMultiplier = mult("radius_mult", 1f)
    val radiusMultiplier: StateFlow<Float> = _radiusMultiplier
    fun setRadiusMultiplier(v: Float) = saveMult("radius_mult", _radiusMultiplier, v)

    /** Intensité du flou des halos (0..5, défaut 1). */
    private val _blurMultiplier = mult("blur_mult", 1f)
    val blurMultiplier: StateFlow<Float> = _blurMultiplier
    fun setBlurMultiplier(v: Float) = saveMult("blur_mult", _blurMultiplier, v)

    /** Arrondi de toutes les cartes média (0..5, défaut 1). */
    private val _cardRoundness = mult("card_roundness", 1f)
    val cardRoundness: StateFlow<Float> = _cardRoundness
    fun setCardRoundness(v: Float) = saveMult("card_roundness", _cardRoundness, v)

    /** Animation d'appui sur les cartes média. */
    private val _cardAnimation = MutableStateFlow(p.getBoolean("card_animation", true))
    val cardAnimation: StateFlow<Boolean> = _cardAnimation
    fun setCardAnimation(v: Boolean) { p.edit().putBoolean("card_animation", v).apply(); _cardAnimation.value = v }

    /** Animations des carrousels (défilement auto et transitions). */
    private val _enableAnimation = MutableStateFlow(p.getBoolean("enable_animation", true))
    val enableAnimation: StateFlow<Boolean> = _enableAnimation
    fun setEnableAnimation(v: Boolean) { p.edit().putBoolean("enable_animation", v).apply(); _enableAnimation.value = v }

    /** Barre de navigation translucide (sinon opaque, meilleure lisibilité). */
    private val _translucentNav = MutableStateFlow(p.getBoolean("translucent_nav", true))
    val translucentNav: StateFlow<Boolean> = _translucentNav
    fun setTranslucentNav(v: Boolean) { p.edit().putBoolean("translucent_nav", v).apply(); _translucentNav.value = v }

    // ---------------------------------------------------------------- megaskip (segments en ligne)
    /** §megaskip : saut automatique par type de segment (intro, récap, générique, aperçu). */
    private val _skipAutoIntro = MutableStateFlow(p.getBoolean("skip_auto_intro", true))
    val skipAutoIntro: StateFlow<Boolean> = _skipAutoIntro
    fun setSkipAutoIntro(v: Boolean) { p.edit().putBoolean("skip_auto_intro", v).apply(); _skipAutoIntro.value = v }

    private val _skipAutoRecap = MutableStateFlow(p.getBoolean("skip_auto_recap", false))
    val skipAutoRecap: StateFlow<Boolean> = _skipAutoRecap
    fun setSkipAutoRecap(v: Boolean) { p.edit().putBoolean("skip_auto_recap", v).apply(); _skipAutoRecap.value = v }

    private val _skipAutoCredits = MutableStateFlow(p.getBoolean("skip_auto_credits", true))
    val skipAutoCredits: StateFlow<Boolean> = _skipAutoCredits
    fun setSkipAutoCredits(v: Boolean) { p.edit().putBoolean("skip_auto_credits", v).apply(); _skipAutoCredits.value = v }

    private val _skipAutoPreview = MutableStateFlow(p.getBoolean("skip_auto_preview", false))
    val skipAutoPreview: StateFlow<Boolean> = _skipAutoPreview
    fun setSkipAutoPreview(v: Boolean) { p.edit().putBoolean("skip_auto_preview", v).apply(); _skipAutoPreview.value = v }

    /** §megaskip : délai (s) avant le saut automatique · 0 = immédiat. */
    private val _skipCountdown = MutableStateFlow(p.getInt("skip_countdown", 3))
    val skipCountdown: StateFlow<Int> = _skipCountdown
    fun setSkipCountdown(v: Int) { val c = v.coerceIn(0, 10); p.edit().putInt("skip_countdown", c).apply(); _skipCountdown.value = c }

    /** §megaskip : afficher la pastille « Passer » même quand le saut auto est actif. */
    private val _skipShowButton = MutableStateFlow(p.getBoolean("skip_show_button", true))
    val skipShowButton: StateFlow<Boolean> = _skipShowButton
    fun setSkipShowButton(v: Boolean) { p.edit().putBoolean("skip_show_button", v).apply(); _skipShowButton.value = v }

    /** §megaskip : fournisseurs activés (TheIntroDB, IntroDB, AniSkip). */
    private val _skipProviderTheIntroDb = MutableStateFlow(p.getBoolean("skip_provider_theintrodb", true))
    val skipProviderTheIntroDb: StateFlow<Boolean> = _skipProviderTheIntroDb
    fun setSkipProviderTheIntroDb(v: Boolean) { p.edit().putBoolean("skip_provider_theintrodb", v).apply(); _skipProviderTheIntroDb.value = v }

    private val _skipProviderIntroDb = MutableStateFlow(p.getBoolean("skip_provider_introdb", true))
    val skipProviderIntroDb: StateFlow<Boolean> = _skipProviderIntroDb
    fun setSkipProviderIntroDb(v: Boolean) { p.edit().putBoolean("skip_provider_introdb", v).apply(); _skipProviderIntroDb.value = v }

    private val _skipProviderAniSkip = MutableStateFlow(p.getBoolean("skip_provider_aniskip", true))
    val skipProviderAniSkip: StateFlow<Boolean> = _skipProviderAniSkip
    fun setSkipProviderAniSkip(v: Boolean) { p.edit().putBoolean("skip_provider_aniskip", v).apply(); _skipProviderAniSkip.value = v }

    // ---------------------------------------------------------------- gestes du lecteur
    /** §gestes-lecteur : pincer pour zoomer (1×–3×) + déplacement à deux doigts. */
    private val _pinchZoom = MutableStateFlow(p.getBoolean("gesture_pinch_zoom", true))
    val pinchZoom: StateFlow<Boolean> = _pinchZoom
    fun setPinchZoom(v: Boolean) { p.edit().putBoolean("gesture_pinch_zoom", v).apply(); _pinchZoom.value = v }

    /** §gestes-lecteur : inverser les glissers verticaux (volume à gauche, luminosité à droite). */
    private val _swapVolumeBrightness = MutableStateFlow(p.getBoolean("gesture_swap_vb", false))
    val swapVolumeBrightness: StateFlow<Boolean> = _swapVolumeBrightness
    fun setSwapVolumeBrightness(v: Boolean) { p.edit().putBoolean("gesture_swap_vb", v).apply(); _swapVolumeBrightness.value = v }

    /**
     * §gestes-lecteur : action de chaque zone de double appui et de l'appui long.
     * Valeurs = identifiants de `TapAction` / `HoldAction` (module player) ; les
     * défauts reproduisent le comportement historique.
     */
    private val _doubleTapLeft = MutableStateFlow(p.getString("gesture_dt_left", "seek") ?: "seek")
    val doubleTapLeft: StateFlow<String> = _doubleTapLeft
    fun setDoubleTapLeft(v: String) { p.edit().putString("gesture_dt_left", v).apply(); _doubleTapLeft.value = v }

    private val _doubleTapCenter = MutableStateFlow(p.getString("gesture_dt_center", "playpause") ?: "playpause")
    val doubleTapCenter: StateFlow<String> = _doubleTapCenter
    fun setDoubleTapCenter(v: String) { p.edit().putString("gesture_dt_center", v).apply(); _doubleTapCenter.value = v }

    private val _doubleTapRight = MutableStateFlow(p.getString("gesture_dt_right", "seek") ?: "seek")
    val doubleTapRight: StateFlow<String> = _doubleTapRight
    fun setDoubleTapRight(v: String) { p.edit().putString("gesture_dt_right", v).apply(); _doubleTapRight.value = v }

    private val _longPressAction = MutableStateFlow(p.getString("gesture_longpress", "speed") ?: "speed")
    val longPressAction: StateFlow<String> = _longPressAction
    fun setLongPressAction(v: String) { p.edit().putString("gesture_longpress", v).apply(); _longPressAction.value = v }

    /**
     * §profils : identifiant du profil actif. Clé **globale à l'appareil** — elle
     * doit rester hors de toute préférence cloisonnée, sinon on ne saurait plus
     * quel profil ouvrir au démarrage.
     */
    private val _activeProfileId = MutableStateFlow(p.getString("active_profile_id", "default") ?: "default")
    val activeProfileId: StateFlow<String> = _activeProfileId
    fun setActiveProfileId(v: String) {
        val safe = v.ifBlank { "default" }
        p.edit().putString("active_profile_id", safe).apply()
        _activeProfileId.value = safe
        // §accueil-par-profil : l'accueil suit le profil immédiatement.
        _homeSectionPrefs.value = loadHomeSectionPrefs()
    }

    /** §suivi : marquer automatiquement l'épisode suivant comme vu sur les services. */
    private val _autoMarkWatched = MutableStateFlow(p.getBoolean("tracker_auto_mark", true))
    val autoMarkWatched: StateFlow<Boolean> = _autoMarkWatched
    fun setAutoMarkWatched(v: Boolean) {
        p.edit().putBoolean("tracker_auto_mark", v).apply(); _autoMarkWatched.value = v
    }

    /** §suivi : utiliser TMDB pour compléter affiches et bandes-annonces manquantes. */
    private val _enrichWithTmdb = MutableStateFlow(p.getBoolean("tracker_enrich_tmdb", true))
    val enrichWithTmdb: StateFlow<Boolean> = _enrichWithTmdb
    fun setEnrichWithTmdb(v: Boolean) {
        p.edit().putBoolean("tracker_enrich_tmdb", v).apply(); _enrichWithTmdb.value = v
    }

    /** Langue TMDB des titres, synopsis et genres (n'affecte pas les services de suivi). */
    private val _metadataLanguage = MutableStateFlow(p.getString("metadata_language", "fr-FR") ?: "fr-FR")
    val metadataLanguage: StateFlow<String> = _metadataLanguage
    fun setMetadataLanguage(v: String) {
        val safe = v.takeIf { it in METADATA_LANGS } ?: "fr-FR"
        p.edit().putString("metadata_language", safe).apply()
        _metadataLanguage.value = safe
    }

    private val METADATA_LANGS = listOf("fr-FR", "en-US", "es-ES", "pt-BR", "de-DE", "it-IT", "ja-JP", "ar-SA")

    /** Langue des boutons. Vide tant que le premier lancement n'a pas choisi. */
    private val _uiLanguage = MutableStateFlow(p.getString("ui_language", "") ?: "")
    val uiLanguage: StateFlow<String> = _uiLanguage
    fun setUiLanguage(code: String) {
        val safe = code.takeIf { it in dev.endlesssea.app.i18n.AppLanguage.codes } ?: "fr"
        p.edit().putString("ui_language", safe).apply()
        _uiLanguage.value = safe
        dev.endlesssea.app.i18n.AppText.setLanguage(safe)
        setMetadataLanguage(dev.endlesssea.app.i18n.AppLanguage.metadataTag(safe))
    }

    private val _firstRunDone = MutableStateFlow(p.getBoolean("first_run_done", false))
    val firstRunDone: StateFlow<Boolean> = _firstRunDone
    fun setFirstRunDone(done: Boolean = true) {
        p.edit().putBoolean("first_run_done", done).apply()
        _firstRunDone.value = done
        if (_uiLanguage.value.isBlank()) setUiLanguage(dev.endlesssea.app.i18n.AppLanguage.suggested())
    }

    // ---------------------------------------------------------------- téléchargement avancé
    /** §debit (conversation 10) : plafond de bande passante en Ko/s (0 = illimité). */
    private val _downloadSpeedLimitKb = MutableStateFlow(p.getInt("dl_speed_limit_kb", 0))
    val downloadSpeedLimitKb: StateFlow<Int> = _downloadSpeedLimitKb
    fun setDownloadSpeedLimitKb(v: Int) {
        val c = v.coerceIn(0, 50_000)
        p.edit().putInt("dl_speed_limit_kb", c).apply(); _downloadSpeedLimitKb.value = c
    }

    /** One task and one connection. Low available memory applies the same cap even when this is off. */
    private val _dataSaver = MutableStateFlow(p.getBoolean("dl_data_saver", false))
    val dataSaver: StateFlow<Boolean> = _dataSaver
    fun setDataSaver(v: Boolean) {
        p.edit().putBoolean("dl_data_saver", v).apply(); _dataSaver.value = v
    }

    /** Skip startup sync and idle wake locks. Active downloads still run. */
    private val _batteryOptimization = MutableStateFlow(p.getBoolean("battery_optimization", true))
    val batteryOptimization: StateFlow<Boolean> = _batteryOptimization
    fun setBatteryOptimization(v: Boolean) {
        p.edit().putBoolean("battery_optimization", v).apply(); _batteryOptimization.value = v
    }

    /** Statistiques : autoriser téléchargements, torrents et mises à jour d'extensions sur un réseau facturé (désactivé par défaut = Wi-Fi strict). */
    private val _allowMobileData = MutableStateFlow(p.getBoolean("allow_mobile_data", false))
    val allowMobileData: StateFlow<Boolean> = _allowMobileData
    fun setAllowMobileData(v: Boolean) {
        p.edit().putBoolean("allow_mobile_data", v).apply(); _allowMobileData.value = v
        if (v) setWifiOnly(false)
    }

    private val _extensionRepos = MutableStateFlow(loadJsonStringList("extension_repos"))
    val extensionRepos: StateFlow<List<String>> = _extensionRepos
    private val _extensionRepoSeeded = MutableStateFlow(p.getBoolean("extension_repo_seeded", false))
    val extensionRepoSeeded: StateFlow<Boolean> = _extensionRepoSeeded
    fun setExtensionRepos(urls: List<String>) {
        val next = urls.map { it.trim() }.filter { it.startsWith("http") }.distinct()
        p.edit().putString("extension_repos", org.json.JSONArray(next).toString()).apply()
        _extensionRepos.value = next
    }
    fun rememberExtensionRepo(url: String) = setExtensionRepos(_extensionRepos.value + url)
    fun forgetExtensionRepo(url: String) {
        setExtensionRepos(_extensionRepos.value.filterNot { it == url })
        setExtensionRepoSeeded(true)
    }
    fun setExtensionRepoSeeded(v: Boolean) {
        p.edit().putBoolean("extension_repo_seeded", v).apply()
        _extensionRepoSeeded.value = v
    }

    /** §nettoyage (conversation 10) : supprime les téléchargements terminés après N jours (0 = jamais). */
    private val _downloadAutoCleanDays = MutableStateFlow(p.getInt("dl_auto_clean_days", 0))
    val downloadAutoCleanDays: StateFlow<Int> = _downloadAutoCleanDays
    fun setDownloadAutoCleanDays(v: Int) {
        val c = if (v in setOf(0, 3, 7, 30, 90)) v else 0
        p.edit().putInt("dl_auto_clean_days", c).apply(); _downloadAutoCleanDays.value = c
    }

    /** §stats : surimpression technique (résolution, débit, codec, images perdues). */
    private val _playerStats = MutableStateFlow(p.getBoolean("player_stats", false))
    val playerStats: StateFlow<Boolean> = _playerStats
    fun setPlayerStats(v: Boolean) { p.edit().putBoolean("player_stats", v).apply(); _playerStats.value = v }

    /** Jeton d'application AnimeSchedule (sub, dub, retards). Vide = calendrier inchangé. */
    private val _animeScheduleToken = MutableStateFlow(dev.endlesssea.app.security.VaultedSecretPref.read(p, "anime_schedule_token", vault))
    val animeScheduleToken: StateFlow<String> = _animeScheduleToken
    fun setAnimeScheduleToken(v: String) {
        val clean = v.trim().removePrefix("Bearer ").trim()
        dev.endlesssea.app.security.VaultedSecretPref.write(p, "anime_schedule_token", clean, vault)
        _animeScheduleToken.value = clean
    }

    /** Notification locale quand un épisode de la liste sort. Android 8+ (canal de notification). */
    private val _airingNotifications = MutableStateFlow(p.getBoolean("airing_notifications", true))
    val airingNotifications: StateFlow<Boolean> = _airingNotifications
    fun setAiringNotifications(v: Boolean) {
        p.edit().putBoolean("airing_notifications", v).apply()
        _airingNotifications.value = v
    }

    // ---------------------------------------------------------------- tracker par défaut
    /** §tracker-choose : service de tracking par défaut pour le tracking automatique. */
    private val _defaultTrackerService = MutableStateFlow(p.getString("default_tracker_service", null))
    val defaultTrackerService: StateFlow<String?> = _defaultTrackerService
    fun setDefaultTrackerService(v: String?) {
        p.edit().putString("default_tracker_service", v).apply(); _defaultTrackerService.value = v
    }
    fun getDefaultTrackerService(): String? = _defaultTrackerService.value

    // ---------------------------------------------------------------- §1 Décodeur avancé
    private val _playerProfile = MutableStateFlow(dev.endlesssea.player.PlayerProfile.of(p.getString("player_profile", "fast")).id)
    val playerProfile: StateFlow<String> = _playerProfile
    fun setPlayerProfile(v: String) {
        val safe = dev.endlesssea.player.PlayerProfile.of(v).id
        p.edit().putString("player_profile", safe).apply(); _playerProfile.value = safe
    }

    private val _tryHwDec = MutableStateFlow(p.getBoolean("try_hw_dec", true))
    val tryHwDec: StateFlow<Boolean> = _tryHwDec
    fun setTryHwDec(v: Boolean) {
        if (!v && _mediacodecEmbed.value) return
        p.edit().putBoolean("try_hw_dec", v).apply(); _tryHwDec.value = v
    }

    private val _requestedDecoder = MutableStateFlow(dev.endlesssea.player.RequestedDecoder.of(p.getString("requested_decoder", "")).id)
    val requestedDecoder: StateFlow<String> = _requestedDecoder
    fun setRequestedDecoder(v: String) {
        val safe = dev.endlesssea.player.RequestedDecoder.of(v).id
        p.edit().putString("requested_decoder", safe).apply(); _requestedDecoder.value = safe
        if (safe == "mediacodec" && _debanding.value == "cpu") {
            setDebanding("gpu")
        }
    }

    // ------------------------------------------------- chaine de shaders
    /**
     * §shaders : identifiants des shaders multi-passes actifs, separes par
     * des virgules, dans l'ordre choisi.
     *
     * Une chaine de caracteres plutot qu'un `Set`: l'ORDRE compte. Deband
     * puis restauration puis agrandissement ne donne pas le meme resultat
     * que l'inverse, et un ensemble non ordonne perdrait precisement
     * l'information qui fait la difference.
     */
    private val _shaderChain = MutableStateFlow(
        p.getString("shader_chain", "").orEmpty()
            .split(',').map(String::trim).filter(String::isNotEmpty),
    )
    val shaderChain: StateFlow<List<String>> = _shaderChain
    fun setShaderChain(ids: List<String>) {
        // Les doublons sont retires en conservant la premiere occurrence :
        // executer deux fois le meme shader double son cout sans rien
        // apporter, le second passage travaillant sur sa propre sortie.
        val clean = ids.map(String::trim).filter(String::isNotEmpty).distinct()
        p.edit().putString("shader_chain", clean.joinToString(",")).apply()
        _shaderChain.value = clean
    }

    private val _mediacodecEmbed = MutableStateFlow(p.getBoolean("mediacodec_embed", false))
    val mediacodecEmbed: StateFlow<Boolean> = _mediacodecEmbed
    fun setMediacodecEmbed(v: Boolean) {
        p.edit().putBoolean("mediacodec_embed", v).apply(); _mediacodecEmbed.value = v
        if (v) {
            p.edit()
                .putBoolean("try_hw_dec", true)
                .putBoolean("dolby_vision_direct", true)
                .putBoolean("gpu_next", false)
                .putBoolean("use_vulkan", false)
                .putString("debanding", "none")
                .putBoolean("use_yuv420p", false)
                .putInt("upscale_target", 0)
                .putString("upscale_level", "off")
                .apply()
            _tryHwDec.value = true
            _dolbyVisionDirect.value = true
            _gpuNext.value = false
            _useVulkan.value = false
            _debanding.value = "none"
            _useYuv420p.value = false
            _upscaleTarget.value = 0
            _upscaleLevel.value = "off"
        }
    }

    private val _gpuNext = MutableStateFlow(p.getBoolean("gpu_next", false) && !_mediacodecEmbed.value)
    val gpuNext: StateFlow<Boolean> = _gpuNext
    fun setGpuNext(v: Boolean) {
        val safe = v && !_mediacodecEmbed.value
        p.edit().putBoolean("gpu_next", safe).apply(); _gpuNext.value = safe
    }

    private val _useVulkan = MutableStateFlow(p.getBoolean("use_vulkan", false) && isVulkanSupported && !_mediacodecEmbed.value)
    val useVulkan: StateFlow<Boolean> = _useVulkan
    fun setUseVulkan(v: Boolean) {
        val safe = v && isVulkanSupported && !_mediacodecEmbed.value
        p.edit().putBoolean("use_vulkan", safe).apply(); _useVulkan.value = safe
    }

    private val _vulkanFrameImport = MutableStateFlow(dev.endlesssea.player.VulkanFrameImport.of(p.getString("vulkan_frame_import", "auto")).id)
    val vulkanFrameImport: StateFlow<String> = _vulkanFrameImport
    fun setVulkanFrameImport(v: String) {
        val safe = dev.endlesssea.player.VulkanFrameImport.of(v).id
        p.edit().putString("vulkan_frame_import", safe).apply(); _vulkanFrameImport.value = safe
    }

    private val _dolbyVisionDirect = MutableStateFlow(p.getBoolean("dolby_vision_direct", false))
    val dolbyVisionDirect: StateFlow<Boolean> = _dolbyVisionDirect
    fun setDolbyVisionDirect(v: Boolean) {
        val safe = v || _mediacodecEmbed.value
        p.edit().putBoolean("dolby_vision_direct", safe).apply(); _dolbyVisionDirect.value = safe
    }

    private val _doviProfile7 = MutableStateFlow(dev.endlesssea.player.DoviProfile7Mode.of(p.getString("dovi_profile7", "automatic")).id)
    val doviProfile7: StateFlow<String> = _doviProfile7
    fun setDoviProfile7(v: String) {
        val safe = dev.endlesssea.player.DoviProfile7Mode.of(v).id
        p.edit().putString("dovi_profile7", safe).apply(); _doviProfile7.value = safe
    }

    private val _keepVideoFrameBetweenFiles = MutableStateFlow(p.getBoolean("keep_video_frame_between_files", true))
    val keepVideoFrameBetweenFiles: StateFlow<Boolean> = _keepVideoFrameBetweenFiles
    fun setKeepVideoFrameBetweenFiles(v: Boolean) {
        p.edit().putBoolean("keep_video_frame_between_files", v).apply(); _keepVideoFrameBetweenFiles.value = v
    }

    private val _useYuv420p = MutableStateFlow(p.getBoolean("use_yuv420p", false) && !_mediacodecEmbed.value)
    val useYuv420p: StateFlow<Boolean> = _useYuv420p
    fun setUseYuv420p(v: Boolean) {
        val safe = v && !_mediacodecEmbed.value
        p.edit().putBoolean("use_yuv420p", safe).apply(); _useYuv420p.value = safe
    }

    private val _playbackEngine = MutableStateFlow(dev.endlesssea.player.PlaybackEngineChoice.of(p.getString("playback_engine", "auto")).id)
    val playbackEngine: StateFlow<String> = _playbackEngine
    fun setPlaybackEngine(v: String) {
        val safe = dev.endlesssea.player.PlaybackEngineChoice.of(v).id
        p.edit().putString("playback_engine", safe).apply(); _playbackEngine.value = safe
    }

    // ---------------------------------------------------------------- §1.1 Deband
    private val _debanding = MutableStateFlow(dev.endlesssea.player.DebandMode.of(p.getString("debanding", "none")).id)
    val debanding: StateFlow<String> = _debanding
    fun setDebanding(v: String) {
        var safe = dev.endlesssea.player.DebandMode.of(v).id
        if (_mediacodecEmbed.value) safe = "none"
        if (safe == "cpu" && _requestedDecoder.value == "mediacodec") safe = "gpu"
        p.edit().putString("debanding", safe).apply(); _debanding.value = safe
    }

    private val _debandIterations = MutableStateFlow(p.getInt("deband_iterations", 1).coerceIn(0, 16))
    val debandIterations: StateFlow<Int> = _debandIterations
    fun setDebandIterations(v: Int) { val c = v.coerceIn(0, 16); p.edit().putInt("deband_iterations", c).apply(); _debandIterations.value = c }

    private val _debandThreshold = MutableStateFlow(p.getInt("deband_threshold", 48).coerceIn(0, 200))
    val debandThreshold: StateFlow<Int> = _debandThreshold
    fun setDebandThreshold(v: Int) { val c = v.coerceIn(0, 200); p.edit().putInt("deband_threshold", c).apply(); _debandThreshold.value = c }

    private val _debandRange = MutableStateFlow(p.getInt("deband_range", 16).coerceIn(1, 64))
    val debandRange: StateFlow<Int> = _debandRange
    fun setDebandRange(v: Int) { val c = v.coerceIn(1, 64); p.edit().putInt("deband_range", c).apply(); _debandRange.value = c }

    // §grain : le lissage de degrades ajoute volontairement un bruit pour
    // casser les aplats. A 32 il se voyait a l'oeil nu et donnait une image
    // granuleuse, surtout sur les fonds sombres et l'animation. On redescend
    // a une valeur discrete ; le reglage reste ouvert jusqu'a 200.
    private val _debandGrain = MutableStateFlow(p.getInt("deband_grain", 8).coerceIn(0, 200))
    val debandGrain: StateFlow<Int> = _debandGrain
    fun setDebandGrain(v: Int) { val c = v.coerceIn(0, 200); p.edit().putInt("deband_grain", c).apply(); _debandGrain.value = c }

    // ---------------------------------------------------------------- §2–2.3 HDR & hdr-toys
    private val _hdrScreenOutput = MutableStateFlow(p.getBoolean("hdr_screen_output", false))
    val hdrScreenOutput: StateFlow<Boolean> = _hdrScreenOutput
    fun setHdrScreenOutput(v: Boolean) {
        p.edit().putBoolean("hdr_screen_output", v).apply(); _hdrScreenOutput.value = v
        if (!v) setHdrScreenMode("off")
        else if (_hdrScreenMode.value == "off") setHdrScreenMode(_hdrLastSelectedMode.value)
    }

    private val _hdrScreenMode = MutableStateFlow(dev.endlesssea.player.HdrScreenMode.of(p.getString("hdr_screen_mode", "off")).id)
    val hdrScreenMode: StateFlow<String> = _hdrScreenMode
    fun setHdrScreenMode(v: String) {
        val safe = dev.endlesssea.player.HdrScreenMode.of(v).id
        p.edit().putString("hdr_screen_mode", safe).apply(); _hdrScreenMode.value = safe
        if (safe != "off") setHdrLastSelectedMode(safe)
    }

    private val _hdrLastSelectedMode = MutableStateFlow(dev.endlesssea.player.HdrScreenMode.of(p.getString("hdr_last_selected_mode", "pq")).id.takeIf { it != "off" } ?: "pq")
    val hdrLastSelectedMode: StateFlow<String> = _hdrLastSelectedMode
    fun setHdrLastSelectedMode(v: String) {
        val safe = dev.endlesssea.player.HdrScreenMode.of(v).id.takeIf { it != "off" } ?: "pq"
        p.edit().putString("hdr_last_selected_mode", safe).apply(); _hdrLastSelectedMode.value = safe
    }

    private val _boostSdrToHdr = MutableStateFlow(p.getBoolean("boost_sdr_to_hdr", true))
    val boostSdrToHdr: StateFlow<Boolean> = _boostSdrToHdr
    fun setBoostSdrToHdr(v: Boolean) { p.edit().putBoolean("boost_sdr_to_hdr", v).apply(); _boostSdrToHdr.value = v }

    private val _liquidGlassInHdr = MutableStateFlow(p.getBoolean("liquid_glass_in_hdr", false))
    val liquidGlassInHdr: StateFlow<Boolean> = _liquidGlassInHdr
    fun setLiquidGlassInHdr(v: Boolean) { p.edit().putBoolean("liquid_glass_in_hdr", v).apply(); _liquidGlassInHdr.value = v }

    private val _enableHdrToys = MutableStateFlow(p.getBoolean("enable_hdr_toys", false))
    val enableHdrToys: StateFlow<Boolean> = _enableHdrToys
    fun setEnableHdrToys(v: Boolean) { p.edit().putBoolean("enable_hdr_toys", v).apply(); _enableHdrToys.value = v }

    private val _hdrToysToneMapping = MutableStateFlow(dev.endlesssea.player.HdrToysToneMapper.of(p.getString("hdr_toys_tone_mapping", "astra")).id)
    val hdrToysToneMapping: StateFlow<String> = _hdrToysToneMapping
    fun setHdrToysToneMapping(v: String) {
        val safe = dev.endlesssea.player.HdrToysToneMapper.of(v).id
        p.edit().putString("hdr_toys_tone_mapping", safe).apply(); _hdrToysToneMapping.value = safe
    }

    private val _astraRefWhite = MutableStateFlow(p.getFloat("astra_ref_white", 203f).coerceIn(1f, 1000f))
    val astraRefWhite: StateFlow<Float> = _astraRefWhite
    fun setAstraRefWhite(v: Float) { val c = v.coerceIn(1f, 1000f); p.edit().putFloat("astra_ref_white", c).apply(); _astraRefWhite.value = c }

    private val _astraContrastRatio = MutableStateFlow(p.getFloat("astra_contrast_ratio", 1000f).coerceIn(0f, 1e8f))
    val astraContrastRatio: StateFlow<Float> = _astraContrastRatio
    fun setAstraContrastRatio(v: Float) { val c = v.coerceIn(0f, 1e8f); p.edit().putFloat("astra_contrast_ratio", c).apply(); _astraContrastRatio.value = c }

    private val _astraAutoExpAnchor = MutableStateFlow(p.getFloat("astra_auto_exp_anchor", 0.6f).coerceIn(0f, 1f))
    val astraAutoExpAnchor: StateFlow<Float> = _astraAutoExpAnchor
    fun setAstraAutoExpAnchor(v: Float) { val c = v.coerceIn(0f, 1f); p.edit().putFloat("astra_auto_exp_anchor", c).apply(); _astraAutoExpAnchor.value = c }

    private val _astraAutoExpLimitNeg = MutableStateFlow(p.getFloat("astra_auto_exp_limit_neg", 2.3f).coerceIn(0f, 5f))
    val astraAutoExpLimitNeg: StateFlow<Float> = _astraAutoExpLimitNeg
    fun setAstraAutoExpLimitNeg(v: Float) { val c = v.coerceIn(0f, 5f); p.edit().putFloat("astra_auto_exp_limit_neg", c).apply(); _astraAutoExpLimitNeg.value = c }

    private val _astraAutoExpLimitPos = MutableStateFlow(p.getFloat("astra_auto_exp_limit_pos", 0f).coerceIn(0f, 5f))
    val astraAutoExpLimitPos: StateFlow<Float> = _astraAutoExpLimitPos
    fun setAstraAutoExpLimitPos(v: Float) { val c = v.coerceIn(0f, 5f); p.edit().putFloat("astra_auto_exp_limit_pos", c).apply(); _astraAutoExpLimitPos.value = c }

    private val _astraAutoExpLimitInput = MutableStateFlow(p.getBoolean("astra_auto_exp_limit_input", true))
    val astraAutoExpLimitInput: StateFlow<Boolean> = _astraAutoExpLimitInput
    fun setAstraAutoExpLimitInput(v: Boolean) { p.edit().putBoolean("astra_auto_exp_limit_input", v).apply(); _astraAutoExpLimitInput.value = v }

    private val _astraExposureValue = MutableStateFlow(p.getFloat("astra_exposure_value", 0f).coerceIn(-64f, 64f))
    val astraExposureValue: StateFlow<Float> = _astraExposureValue
    fun setAstraExposureValue(v: Float) { val c = v.coerceIn(-64f, 64f); p.edit().putFloat("astra_exposure_value", c).apply(); _astraExposureValue.value = c }

    private val _astraShadowWeight = MutableStateFlow(p.getFloat("astra_shadow_weight", 0.4f).coerceIn(0f, 1f))
    val astraShadowWeight: StateFlow<Float> = _astraShadowWeight
    fun setAstraShadowWeight(v: Float) { val c = v.coerceIn(0f, 1f); p.edit().putFloat("astra_shadow_weight", c).apply(); _astraShadowWeight.value = c }

    private val _hdrToysGamutMapping = MutableStateFlow(dev.endlesssea.player.HdrToysGamutMapper.of(p.getString("hdr_toys_gamut_mapping", "bottosson")).id)
    val hdrToysGamutMapping: StateFlow<String> = _hdrToysGamutMapping
    fun setHdrToysGamutMapping(v: String) {
        val safe = dev.endlesssea.player.HdrToysGamutMapper.of(v).id
        p.edit().putString("hdr_toys_gamut_mapping", safe).apply(); _hdrToysGamutMapping.value = safe
    }

    private val _nativeToneMapping = MutableStateFlow(dev.endlesssea.player.NativeToneMapper.of(p.getString("tone_mapping", "auto")).id)
    val nativeToneMapping: StateFlow<String> = _nativeToneMapping
    fun setNativeToneMapping(v: String) {
        val safe = dev.endlesssea.player.NativeToneMapper.of(v).id
        p.edit().putString("tone_mapping", safe).apply(); _nativeToneMapping.value = safe
    }

    private val _targetPeak = MutableStateFlow(p.getInt("target_peak", 0).coerceIn(0, 4000))
    val targetPeak: StateFlow<Int> = _targetPeak
    fun setTargetPeak(v: Int) { val c = v.coerceIn(0, 4000); p.edit().putInt("target_peak", c).apply(); _targetPeak.value = c }

    private val _hdrComputePeak = MutableStateFlow(p.getBoolean("hdr_compute_peak", true))
    val hdrComputePeak: StateFlow<Boolean> = _hdrComputePeak
    fun setHdrComputePeak(v: Boolean) { p.edit().putBoolean("hdr_compute_peak", v).apply(); _hdrComputePeak.value = v }

    private val _gamutMappingMode = MutableStateFlow(dev.endlesssea.player.GamutMappingMode.of(p.getString("gamut_mapping_mode", "auto")).id)
    val gamutMappingMode: StateFlow<String> = _gamutMappingMode
    fun setGamutMappingMode(v: String) {
        val safe = dev.endlesssea.player.GamutMappingMode.of(v).id
        p.edit().putString("gamut_mapping_mode", safe).apply(); _gamutMappingMode.value = safe
    }

    private val _inverseToneMapping = MutableStateFlow(p.getBoolean("inverse_tone_mapping", false))
    val inverseToneMapping: StateFlow<Boolean> = _inverseToneMapping
    fun setInverseToneMapping(v: Boolean) { p.edit().putBoolean("inverse_tone_mapping", v).apply(); _inverseToneMapping.value = v }

    private val _mpvSharpen = MutableStateFlow(p.getFloat("mpv_sharpen", 0f).coerceIn(0f, 2f))
    val mpvSharpen: StateFlow<Float> = _mpvSharpen
    fun setMpvSharpen(v: Float) { val c = v.coerceIn(0f, 2f); p.edit().putFloat("mpv_sharpen", c).apply(); _mpvSharpen.value = c }

    private val _autoLocalBackup = MutableStateFlow(p.getBoolean("auto_local_backup", true))
    val autoLocalBackup: StateFlow<Boolean> = _autoLocalBackup
    fun setAutoLocalBackup(v: Boolean) {
        p.edit().putBoolean("auto_local_backup", v).apply()
        _autoLocalBackup.value = v
    }

    private val _backupTreeUri = MutableStateFlow(p.getString("backup_tree_uri", null)?.takeIf { it.isNotBlank() })
    val backupTreeUri: StateFlow<String?> = _backupTreeUri
    fun setBackupTreeUri(uri: String?) {
        val clean = uri?.trim()?.takeIf { it.isNotBlank() }
        p.edit().putString("backup_tree_uri", clean).apply()
        _backupTreeUri.value = clean
    }

    /**
     * §backup-secrets (ES-012) : deux familles exclues, pour des raisons
     * différentes.
     * - [deviceLocalBackupKeys]: URI/dossiers propres à cet appareil,
     *   jamais portables, même chiffrés (comportement 2.0.29 conservé).
     * - secrets (voir BackupSecretPolicy : clés API, jetons,
     *   tracker_client_*, empreinte de verrouillage) : exportés et
     *   importés **uniquement** dans une sauvegarde chiffrée par mot de
     *   passe. Avant, tracker_client_* et les clés API des sous-titres
     *   partaient en clair dans l'auto-backup miroité dans Documents.
     */
    private val deviceLocalBackupKeys = setOf(
        "storage_uri",
        "storage_history",
        "local_video_dirs",
        "bg_image_uri",
        "backup_tree_uri",
    )

    fun exportPortablePrefs(includeSecrets: Boolean = false): Map<String, Any?> =
        p.all.filterKeys { key ->
            key !in deviceLocalBackupKeys &&
                (includeSecrets || !dev.endlesssea.data.backup.BackupSecretPolicy.isSecretPrefKey(key))
        }.mapValues { (key, value) ->
            // Tranche 15 F : les secrets coffrés sont déchiffrés pour
            // l'export chiffré par mot de passe (portable sur un autre
            // appareil) ; ils ne partent jamais dans un export en clair
            // (filtrés ci-dessus quand includeSecrets = false).
            if (includeSecrets && value is String && vault.isEncrypted(value)) {
                vault.decrypt(value) ?: ""
            } else {
                value
            }
        }

    fun importPortablePrefs(values: Map<String, Any?>, merge: Boolean, allowSecrets: Boolean = false) {
        // En remplacement, on préserve ce que la sauvegarde ne peut pas
        // contenir : clés propres à l'appareil, et secrets absents de la
        // sauvegarde (cas d'un auto-backup en clair restauré sur le même
        // appareil : ses clés API ne doivent pas disparaître).
        val preserved = if (!merge) {
            p.all.filterKeys { key ->
                key in deviceLocalBackupKeys ||
                    (dev.endlesssea.data.backup.BackupSecretPolicy.isSecretPrefKey(key) &&
                        !(allowSecrets && values.containsKey(key)))
            }
        } else {
            emptyMap()
        }
        val edit = p.edit()
        if (!merge) {
            edit.clear()
            preserved.forEach { (key, value) -> writeAnyPref(edit, key, value) }
        }
        values.forEach { (key, value) ->
            val secret = dev.endlesssea.data.backup.BackupSecretPolicy.isSecretPrefKey(key)
            if (key !in deviceLocalBackupKeys && (allowSecrets || !secret)) {
                writeAnyPref(edit, key, value)
            }
        }
        edit.apply()
        reloadKeyStateFlows()
    }

    private fun writeAnyPref(edit: android.content.SharedPreferences.Editor, key: String, value: Any?) {
        when (value) {
            is String -> edit.putString(key, value)
            is Boolean -> edit.putBoolean(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            is Float -> edit.putFloat(key, value)
            is Double -> edit.putFloat(key, value.toFloat())
            is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }

    /**
     * §backup-restauration (ES-011) : recharge **tous** les StateFlow de
     * cette classe depuis SharedPreferences, dans l'ordre de déclaration
     * (les flux dérivés gpuNext/useVulkan/useYuv420p lisent
     * _mediacodecEmbed déjà rechargé). Chaque ligne reprend exactement
     * l'expression d'initialisation du flux : mêmes clés, mêmes défauts,
     * mêmes normalisations. Avant, seuls ~44 flux étaient rechargés et
     * le reste de l'interface gardait les anciennes valeurs jusqu'au
     * redémarrage.
     *
     * Limite connue (hors périmètre de cette tranche) : les flux de
     * [extra] (PlayerExtraPrefs) et [net] (NetworkDownloadPrefs), qui
     * partagent le même fichier de préférences, n'ont pas de méthode de
     * rechargement ; leurs valeurs restaurées ne seront visibles qu'au
     * prochain démarrage tant qu'un reload n'existe pas dans ces
     * classes. Les clés restaurées, elles, sont bien écrites.
     */
    private fun reloadKeyStateFlows() {
        _recordHistory.value = p.getBoolean("record_history", true)
        _startTab.value = p.getString("start_tab", "home")?.takeIf { it in ALL_TAB_ROUTES } ?: "home"
        _blockCapture.value = p.getBoolean("block_capture", false)
        _themeMode.value = p.getInt("theme_mode", THEME_SYSTEM)
        _barTabs.value = (p.getStringSet("bar_tabs", DEFAULT_TABS)?.toSet() ?: DEFAULT_TABS)
            .filter { it in ALL_TAB_ROUTES }.toSet().ifEmpty { DEFAULT_TABS }
        _accent.value = normalizeAccent(p.getString("accent", DEFAULT_ACCENT))
        _palette.value = p.getString("palette", "mer") ?: "mer"
        _tabOrder.value = (p.getString("tab_order", null)?.split(",")?.filter { it in ALL_TAB_ROUTES }
            ?.takeIf { it.isNotEmpty() } ?: ALL_TAB_ROUTES)
        _barMargin.value = p.getInt("bar_margin", 16)
        _usePosterColor.value = p.getBoolean("use_poster_color", true)
        _bloom.value = p.getBoolean("bloom_enabled", true)
        _grain.value = p.getBoolean("grain_enabled", false)
        _immersiveMode.value = p.getBoolean("immersive_mode", false)
        _navBarStyle.value = p.getString("nav_bar_style", "reference") ?: "reference"
        _storageUri.value = p.getString("storage_uri", null)
        _wifiOnly.value = p.getBoolean("wifi_only", true)
        _partsPerTask.value = p.getInt("parts", 4)
        _tasksPerSource.value = p.getInt("tasks_per_source", dev.endlesssea.downloader.DEFAULT_TASKS_PER_SOURCE)
        _parallelTasks.value = p.getInt("tasks", 2)
        _updateAutoCheck.value = p.getBoolean("update_auto_check", true)
        _defaultSpeed.value = p.getFloat("speed", 1f)
        _autoResume.value = p.getBoolean("auto_resume", true)
        _glassOverlay.value = p.getInt("glass_overlay", 22)
        _glassScrim.value = p.getInt("glass_scrim", 16)
        _glassEnabled.value = p.getBoolean("glass_enabled", true)
        _cardScale.value = p.getFloat("card_scale", 1f)
        _cardGap.value = p.getInt("card_gap", 14)
        _posterShape.value = p.getString("poster_shape", "portrait") ?: "portrait"
        _seasonPosterShape.value = p.getString("season_poster_shape", "portrait") ?: "portrait"
        _localPosterShape.value = p.getString("local_poster_shape", "portrait") ?: "portrait"
        _privatePlayback.value = p.getBoolean("private_playback", false)
        _playConfirm.value = p.getBoolean("play_confirm", false)
        _showNsfw.value = p.getBoolean("show_nsfw", false)
        _captchaAutoOpen.value = p.getBoolean("captcha_auto_open", true)
        _captchaMutedHosts.value = dev.endlesssea.app.captcha.CaptchaMuteList.sorted(
            p.getStringSet("captcha_muted_hosts", emptySet())?.toSet() ?: emptySet(),
            ).toSet()
        _hideNsfwCatalog.value = p.getBoolean("hide_nsfw_catalog", false)
        _hiddenSources.value = p.getStringSet("hidden_catalog_sources", emptySet())?.toSet() ?: emptySet()
        _autoUpdateExtensions.value = p.getBoolean("ext_auto_update", true)
        _hideFloatingBar.value = p.getBoolean("hide_floating_bar", false)
        _followCoverTheme.value = p.getBoolean("follow_cover_theme", false)
        _floatingBar.value = p.getBoolean("floating_bar", true)
        _navLabelMode.value = p.getString("nav_label_mode", "selected") ?: "selected"
        _barScale.value = p.getFloat("bar_scale", 1f)
        _barLift.value = p.getInt("bar_lift", 12)
        _forYouPlace.value = normalizeForYouPlace(p.getString("for_you_place", "library"))
        _upscaleTarget.value = p.getInt("upscale_target", 0)
        _autoFrameRate.value = p.getBoolean("auto_frame_rate", true)
        _barWide.value = p.getBoolean("bar_wide", false)
        _subScale.value = p.getFloat("sub_scale", 1f)
        _subBgAlpha.value = p.getInt("sub_bg_alpha", 50)
        _subBottom.value = p.getInt("sub_bottom", 10)
        _subTextColor.value = p.getInt("sub_text_color", dev.endlesssea.player.DEFAULT_SUBTITLE_TEXT_COLOR)
        _logoScale.value = p.getFloat("logo_scale", 1.9f)
        _compassEnabled.value = p.getBoolean("inedit_compass_enabled", false)
        _memoriesEnabled.value = p.getBoolean("crossapp_memories_enabled", false)
        _weeklyGoalTarget.value = p.getInt("refplus_weekly_goal", 0).coerceIn(0, 21)
        _dynamicCategoriesEnabled.value = p.getBoolean("transposable_dynamic_categories_enabled", false)
        _historyInsightsEnabled.value = p.getBoolean("transposable_history_insights_enabled", false)
        _spoilerLevel.value = normalizeSpoilerLevel(p.getString("inedit_spoiler_level", "OFF"))
        _trustExplainedEnabled.value = p.getBoolean("inedit_trust_enabled", false)
        _wifiPrefetch.value = p.getBoolean("wifi_prefetch", true)
        _pipEnabled.value = p.getBoolean("pip_enabled", true)
        _jimakuKey.value = dev.endlesssea.app.security.VaultedSecretPref.read(p, "jimaku_key", vault)
        _askServerBeforePlay.value = p.getBoolean("ask_server_before_play", true)
        _showRowSourceIcons.value = p.getBoolean("show_row_source_icons", false)
        _autoTranslate.value = p.getBoolean("auto_translate_descriptions", false)
        _searchResultOrder.value = p.getString("search_result_order", "INTERLEAVED") ?: "INTERLEAVED"
        _cardSpecJson.value = p.getString("card_spec_json", "") ?: ""
        _cardStyle.value = migrateCardStyle(p.getString("card_style", "portrait"))
        _skipSeconds.value = p.getInt("skip_sec", 10)
        _megaSkipSeconds.value = p.getInt("mega_skip_sec", 85).coerceIn(0, 255)
        _autoSkipMarkers.value = p.getBoolean("auto_skip_markers", true)
        _videoRender.value = p.getString("video_render", "texture") ?: "texture"
        // Même péremption par version qu'à l'initialisation.
        _gpuEffectsBlocked.value = p.getBoolean("gpu_effects_blocked", false) &&
            p.getInt("gpu_effects_blocked_build", -1) == dev.endlesssea.app.BuildConfig.VERSION_CODE
        _playerOrientation.value = normalizePlayerOrientation(p.getString("player_orientation", "video") ?: "video")
        _videoBrightness.value = p.getFloat("vf_bright", 0f)
        _videoSaturation.value = p.getFloat("vf_sat", 0f)
        _videoHue.value = p.getFloat("vf_hue", 0f)
        _videoPreset.value = p.getString("vf_preset", "none") ?: "none"
        _videoPresetsJson.value = p.getString("vf_presets", "[]") ?: "[]"
        _bgImageUri.value = p.getString("bg_image_uri", null)
        _glassBgFollowBanner.value = p.getBoolean("glass_bg_follow_banner", false)
        _bgDim.value = p.getInt("bg_dim", 35)
        _preferredAudioLang.value = p.getString("pref_audio_lang", "auto") ?: "auto"
        _preferredPlaybackQuality.value = p.getString("playback_quality", "auto")?.takeIf { it in PLAYBACK_QUALITY_OPTIONS } ?: "auto"
        _appLogo.value = dev.endlesssea.app.branding.AppLogos.resolve(p.getString("app_logo", null)).id
        _floatingDebugOverlay.value = p.getBoolean("floating_debug_overlay", false)
        _logoTint.value = p.getString("logo_tint", "original") ?: "original"
        _localVideoDirs.value = loadJsonStringList("local_video_dirs")
        _visibleLocalMetaTick.value++ // compteur de rafraîchissement, pas une préférence
        _serverOrder.value = loadJsonStringList("server_order")
        _serverRanks.value = dev.endlesssea.app.downloads.ServerRanks.decode(p.getString("server_ranks", null))
        _sourcePriority.value = loadJsonStringList("source_priority")
        _languagePriority.value = loadJsonStringList("language_priority").ifEmpty { defaultLanguagePriority }
        _playbackPriorityOrder.value = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            loadJsonStringList("playback_priority_criteria"),
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_PLAYBACK,
            ).map { it.id }
        _downloadPriorityOrder.value = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            loadJsonStringList("download_priority_criteria"),
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
            ).map { it.id }
        _preferDirectDownload.value = p.getBoolean("prefer_direct_download", false)
        _appLockHash.value = p.getString("app_lock_hash", "") ?: ""
        _customCategories.value = loadJsonStringList("lib_categories")
        _categoryItemsTick.value++ // compteur de rafraîchissement, pas une préférence
        _borderStrength.value = p.getInt("border_strength", 18)
        _searchExcluded.value = loadJsonStringList("search_excluded").toSet()
        _searchResultsOnly.value = p.getBoolean("search_results_only", false)
        _mergeLocalLibrary.value = p.getBoolean("merge_local_library", true)
        _playerToolOrder.value = p.getString("player_tool_order", "") ?: ""
        _megaSkipSide.value = p.getString("player_mega_side", "right") ?: "right"
        _progressThickness.value = p.getInt("player_progress_thickness", 6).coerceIn(2, 14)
        _progressRounded.value = p.getBoolean("player_progress_round", true)
        _playerTheme.value = migratePlayerTheme(p.getString("player_theme", "epure"))
        _playerFramingMode.value = p.getInt("player_framing_mode", 0).coerceIn(0, 8)
        _seekThumb.value = p.getInt("seek_thumb", 12).coerceIn(8, 20)
        _seekBuffer.value = p.getInt("seek_buffer", 3).coerceIn(2, 8)
        _seekHideThumb.value = p.getBoolean("seek_hide_thumb", false)
        _subtitleDelayMs.value = p.getInt("player_sub_delay_ms", 0)
        _audioDelayMs.value = p.getInt("player_audio_delay_ms", 0)
        _settingsEssentialMode.value = p.getBoolean("settings_essential_mode", true)
        _audioBoostPercent.value = p.getInt("player_audio_boost", 100)
        _videoEnhance.value = p.getString("video_enhance", "none") ?: "none"
        _videoContrast.value = p.getFloat("vf_contrast", 1f)
        _videoGamma.value = p.getFloat("vf_gamma", 1f)
        _videoSharp.value = p.getFloat("vf_sharp", 0f)
        _videoTemp.value = p.getFloat("vf_temp", 0f)
        _localInHistory.value = p.getBoolean("local_in_history", true)
        _showHiddenFiles.value = p.getBoolean("show_hidden_files", false)
        _localFolderView.value = p.getString("local_folder_view", "folders") ?: "folders"
        _resumePrompt.value = p.getBoolean("resume_prompt", true)
        _bgBlur.value = p.getInt("bg_blur", 0)
        _extLanguages.value = loadJsonStringList("ext_languages").toSet()
        _videoScale.value = p.getFloat("video_scale", 1f)
        _upscaleLevel.value = p.getString("upscale_level", "off") ?: "off"
        _thermalGuard.value = p.getBoolean("thermal_guard", true)
        _videoSharpen.value = p.getFloat("video_sharpen", 0.6f)
        _storageHistory.value = (p.getString("storage_history", "") ?: "").split("|").filter { it.isNotBlank() }
        _textOutline.value = p.getBoolean("text_outline", true)
        _playerScreenBrightness.value = p.getInt("player_screen_brightness", 75).coerceIn(10, 100)
        _uiBrightness.value = p.getInt("ui_brightness", 18)
        _storagePromptDismissed.value = p.getBoolean("storage_prompt_dismissed", false)
        _glassVariant.value = p.getString("glass_variant", "auto") ?: "auto"
        _liquidGlass.value = p.getInt("liquid_glass", 70)
        _accentLinkedToGlass.value = p.getBoolean("accent_glass_link", true)
        _fontId.value = p.getString("font_id", "system") ?: "system"
        _dnsMode.value = p.getString("dns_mode", "system") ?: "system"
        _customDohUrl.value = p.getString("dns_custom_url", "") ?: ""
        _interfaceStyle.value = p.getString("style_interface", "endless_sea") ?: "endless_sea"
        _sectionSkins.value = dev.endlesssea.app.ui.skins.SectionSkins.sections.associate { section ->
            section.id to section.normalize(p.getString(dev.endlesssea.app.ui.skins.SectionSkins.prefKey(section.id), null))
            }
        _homeSectionPrefs.value = loadHomeSectionPrefs()
        _historyCardStyle.value = p.getString("history_card_style", "bootiful") ?: "bootiful"
        _carouselStyle.value = p.getString("carousel_style", "classic") ?: "classic"
        _glowMultiplier.value = p.getFloat("glow_mult", 1f).coerceIn(0f, 5f)
        _radiusMultiplier.value = p.getFloat("radius_mult", 1f).coerceIn(0f, 5f)
        _blurMultiplier.value = p.getFloat("blur_mult", 1f).coerceIn(0f, 5f)
        _cardRoundness.value = p.getFloat("card_roundness", 1f).coerceIn(0f, 5f)
        _cardAnimation.value = p.getBoolean("card_animation", true)
        _enableAnimation.value = p.getBoolean("enable_animation", true)
        _translucentNav.value = p.getBoolean("translucent_nav", true)
        _skipAutoIntro.value = p.getBoolean("skip_auto_intro", true)
        _skipAutoRecap.value = p.getBoolean("skip_auto_recap", false)
        _skipAutoCredits.value = p.getBoolean("skip_auto_credits", true)
        _skipAutoPreview.value = p.getBoolean("skip_auto_preview", false)
        _skipCountdown.value = p.getInt("skip_countdown", 3)
        _skipShowButton.value = p.getBoolean("skip_show_button", true)
        _skipProviderTheIntroDb.value = p.getBoolean("skip_provider_theintrodb", true)
        _skipProviderIntroDb.value = p.getBoolean("skip_provider_introdb", true)
        _skipProviderAniSkip.value = p.getBoolean("skip_provider_aniskip", true)
        _pinchZoom.value = p.getBoolean("gesture_pinch_zoom", true)
        _swapVolumeBrightness.value = p.getBoolean("gesture_swap_vb", false)
        _doubleTapLeft.value = p.getString("gesture_dt_left", "seek") ?: "seek"
        _doubleTapCenter.value = p.getString("gesture_dt_center", "playpause") ?: "playpause"
        _doubleTapRight.value = p.getString("gesture_dt_right", "seek") ?: "seek"
        _longPressAction.value = p.getString("gesture_longpress", "speed") ?: "speed"
        _activeProfileId.value = p.getString("active_profile_id", "default") ?: "default"
        _autoMarkWatched.value = p.getBoolean("tracker_auto_mark", true)
        _enrichWithTmdb.value = p.getBoolean("tracker_enrich_tmdb", true)
        _metadataLanguage.value = p.getString("metadata_language", "fr-FR") ?: "fr-FR"
        _uiLanguage.value = p.getString("ui_language", "") ?: ""
        _firstRunDone.value = p.getBoolean("first_run_done", false)
        _downloadSpeedLimitKb.value = p.getInt("dl_speed_limit_kb", 0)
        _dataSaver.value = p.getBoolean("dl_data_saver", false)
        _batteryOptimization.value = p.getBoolean("battery_optimization", true)
        _allowMobileData.value = p.getBoolean("allow_mobile_data", false)
        _extensionRepos.value = loadJsonStringList("extension_repos")
        _extensionRepoSeeded.value = p.getBoolean("extension_repo_seeded", false)
        _downloadAutoCleanDays.value = p.getInt("dl_auto_clean_days", 0)
        _playerStats.value = p.getBoolean("player_stats", false)
        _animeScheduleToken.value = dev.endlesssea.app.security.VaultedSecretPref.read(p, "anime_schedule_token", vault)
        _airingNotifications.value = p.getBoolean("airing_notifications", true)
        _defaultTrackerService.value = p.getString("default_tracker_service", null)
        _playerProfile.value = dev.endlesssea.player.PlayerProfile.of(p.getString("player_profile", "fast")).id
        _tryHwDec.value = p.getBoolean("try_hw_dec", true)
        _requestedDecoder.value = dev.endlesssea.player.RequestedDecoder.of(p.getString("requested_decoder", "")).id
        _shaderChain.value = p.getString("shader_chain", "").orEmpty()
            .split(',').map(String::trim).filter(String::isNotEmpty)
        _mediacodecEmbed.value = p.getBoolean("mediacodec_embed", false)
        _gpuNext.value = p.getBoolean("gpu_next", false) && !_mediacodecEmbed.value
        _useVulkan.value = p.getBoolean("use_vulkan", false) && isVulkanSupported && !_mediacodecEmbed.value
        _vulkanFrameImport.value = dev.endlesssea.player.VulkanFrameImport.of(p.getString("vulkan_frame_import", "auto")).id
        _dolbyVisionDirect.value = p.getBoolean("dolby_vision_direct", false)
        _doviProfile7.value = dev.endlesssea.player.DoviProfile7Mode.of(p.getString("dovi_profile7", "automatic")).id
        _keepVideoFrameBetweenFiles.value = p.getBoolean("keep_video_frame_between_files", true)
        _useYuv420p.value = p.getBoolean("use_yuv420p", false) && !_mediacodecEmbed.value
        _playbackEngine.value = dev.endlesssea.player.PlaybackEngineChoice.of(p.getString("playback_engine", "auto")).id
        _debanding.value = dev.endlesssea.player.DebandMode.of(p.getString("debanding", "none")).id
        _debandIterations.value = p.getInt("deband_iterations", 1).coerceIn(0, 16)
        _debandThreshold.value = p.getInt("deband_threshold", 48).coerceIn(0, 200)
        _debandRange.value = p.getInt("deband_range", 16).coerceIn(1, 64)
        _debandGrain.value = p.getInt("deband_grain", 8).coerceIn(0, 200)
        _hdrScreenOutput.value = p.getBoolean("hdr_screen_output", false)
        _hdrScreenMode.value = dev.endlesssea.player.HdrScreenMode.of(p.getString("hdr_screen_mode", "off")).id
        _hdrLastSelectedMode.value = dev.endlesssea.player.HdrScreenMode.of(p.getString("hdr_last_selected_mode", "pq")).id.takeIf { it != "off" } ?: "pq"
        _boostSdrToHdr.value = p.getBoolean("boost_sdr_to_hdr", true)
        _liquidGlassInHdr.value = p.getBoolean("liquid_glass_in_hdr", false)
        _enableHdrToys.value = p.getBoolean("enable_hdr_toys", false)
        _hdrToysToneMapping.value = dev.endlesssea.player.HdrToysToneMapper.of(p.getString("hdr_toys_tone_mapping", "astra")).id
        _astraRefWhite.value = p.getFloat("astra_ref_white", 203f).coerceIn(1f, 1000f)
        _astraContrastRatio.value = p.getFloat("astra_contrast_ratio", 1000f).coerceIn(0f, 1e8f)
        _astraAutoExpAnchor.value = p.getFloat("astra_auto_exp_anchor", 0.6f).coerceIn(0f, 1f)
        _astraAutoExpLimitNeg.value = p.getFloat("astra_auto_exp_limit_neg", 2.3f).coerceIn(0f, 5f)
        _astraAutoExpLimitPos.value = p.getFloat("astra_auto_exp_limit_pos", 0f).coerceIn(0f, 5f)
        _astraAutoExpLimitInput.value = p.getBoolean("astra_auto_exp_limit_input", true)
        _astraExposureValue.value = p.getFloat("astra_exposure_value", 0f).coerceIn(-64f, 64f)
        _astraShadowWeight.value = p.getFloat("astra_shadow_weight", 0.4f).coerceIn(0f, 1f)
        _hdrToysGamutMapping.value = dev.endlesssea.player.HdrToysGamutMapper.of(p.getString("hdr_toys_gamut_mapping", "bottosson")).id
        _nativeToneMapping.value = dev.endlesssea.player.NativeToneMapper.of(p.getString("tone_mapping", "auto")).id
        _targetPeak.value = p.getInt("target_peak", 0).coerceIn(0, 4000)
        _hdrComputePeak.value = p.getBoolean("hdr_compute_peak", true)
        _gamutMappingMode.value = dev.endlesssea.player.GamutMappingMode.of(p.getString("gamut_mapping_mode", "auto")).id
        _inverseToneMapping.value = p.getBoolean("inverse_tone_mapping", false)
        _mpvSharpen.value = p.getFloat("mpv_sharpen", 0f).coerceIn(0f, 2f)
        _autoLocalBackup.value = p.getBoolean("auto_local_backup", true)
        _backupTreeUri.value = p.getString("backup_tree_uri", null)?.takeIf { it.isNotBlank() }
        // Effets de bord globaux alignés sur l'initialisation.
        dev.endlesssea.app.branding.ActiveAppLogo.currentId.value = _appLogo.value
        if (_uiLanguage.value.isNotBlank()) {
            dev.endlesssea.app.i18n.AppText.setLanguage(_uiLanguage.value)
        }
        dev.endlesssea.core.net.EsNet.dnsMode = _dnsMode.value
        dev.endlesssea.core.net.EsNet.customDohUrl = _customDohUrl.value
        // §backup (tranche 1) : les deux magasins partageant le même fichier
        // de préférences relisent aussi leurs flux, sinon l'UI lecteur/réseau
        // garderait les anciennes valeurs jusqu'au redémarrage.
        extra.reload()
        net.reload()
    }

    fun buildPlayerRenderConfig(): dev.endlesssea.player.PlayerRenderConfig = dev.endlesssea.player.PlayerRenderConfig(
        profile = dev.endlesssea.player.PlayerProfile.of(_playerProfile.value),
        tryHwDec = _tryHwDec.value,
        requestedDecoder = dev.endlesssea.player.RequestedDecoder.of(_requestedDecoder.value),
        mediacodecEmbed = _mediacodecEmbed.value,
        gpuNext = _gpuNext.value,
        useVulkan = _useVulkan.value,
        vulkanFrameImport = dev.endlesssea.player.VulkanFrameImport.of(_vulkanFrameImport.value),
        dolbyVisionDirect = _dolbyVisionDirect.value,
        doviProfile7 = dev.endlesssea.player.DoviProfile7Mode.of(_doviProfile7.value),
        keepVideoFrameBetweenFiles = _keepVideoFrameBetweenFiles.value,
        useYuv420p = _useYuv420p.value,
        playbackEngine = dev.endlesssea.player.PlaybackEngineChoice.of(_playbackEngine.value),
        debandMode = dev.endlesssea.player.DebandMode.of(_debanding.value),
        debandIterations = _debandIterations.value,
        debandThreshold = _debandThreshold.value,
        debandRange = _debandRange.value,
        debandGrain = _debandGrain.value,
        hdrScreenOutput = _hdrScreenOutput.value,
        hdrScreenMode = dev.endlesssea.player.HdrScreenMode.of(_hdrScreenMode.value),
        boostSdrToHdr = _boostSdrToHdr.value,
        liquidGlassInHdr = _liquidGlassInHdr.value,
        enableHdrToys = _enableHdrToys.value,
        hdrToysToneMapping = dev.endlesssea.player.HdrToysToneMapper.of(_hdrToysToneMapping.value),
        hdrToysGamutMapping = dev.endlesssea.player.HdrToysGamutMapper.of(_hdrToysGamutMapping.value),
        astra = dev.endlesssea.player.AstraParams(
            refWhite = _astraRefWhite.value,
            contrastRatio = _astraContrastRatio.value,
            autoExpAnchor = _astraAutoExpAnchor.value,
            autoExpLimitNeg = _astraAutoExpLimitNeg.value,
            autoExpLimitPos = _astraAutoExpLimitPos.value,
            autoExpLimitInput = _astraAutoExpLimitInput.value,
            exposureValue = _astraExposureValue.value,
            shadowWeight = _astraShadowWeight.value,
        ),
        nativeToneMapping = dev.endlesssea.player.NativeToneMapper.of(_nativeToneMapping.value),
        targetPeak = _targetPeak.value,
        hdrComputePeak = _hdrComputePeak.value,
        gamutMappingMode = dev.endlesssea.player.GamutMappingMode.of(_gamutMappingMode.value),
        inverseToneMapping = _inverseToneMapping.value,
        mpvSharpen = _mpvSharpen.value,
    )

    init {
        extra = PlayerExtraPrefs(p, vault)
        // §chantier-C : coffre transmis pour le mot de passe proxy.
        net = NetworkDownloadPrefs(p, vault)
        dev.endlesssea.app.branding.ActiveAppLogo.currentId.value = _appLogo.value
        // Synchronise le résolveur réseau global dès la création des préférences.
        dev.endlesssea.core.net.EsNet.dnsMode = _dnsMode.value
        dev.endlesssea.core.net.EsNet.customDohUrl = _customDohUrl.value
        net.syncNetGlobals()
    }
}

/**
 * §accueil : emplacement de la rangee « Pour vous ».
 *
 * Fonction de niveau fichier (et non methode) pour pouvoir etre appelee depuis
 * un initialiseur de propriete sans dependre de l'etat de l'instance.
 *
 * Les anciennes valeurs « home » et « both » datent de l'epoque ou la rangee
 * figurait sur l'accueil ; elles sont ramenees a « library ».
 */
internal fun normalizeForYouPlace(value: String?): String = when (value) {
    "off" -> "off"
    else -> "library"
}

/** §chantier-L : niveau anti-spoiler gradué, inconnu = OFF (comportement historique). */
internal fun normalizeSpoilerLevel(value: String?): String =
    value?.uppercase()?.takeIf { it in setOf("OFF", "SOFT", "STRICT", "FORTRESS") } ?: "OFF"
