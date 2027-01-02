package dev.endlesssea.app.ui.player

import android.content.Context
import android.content.SharedPreferences
import dev.endlesssea.player.DecoderFailureMemory
import dev.endlesssea.player.DecoderMode
import dev.endlesssea.player.GestureSensitivities
import dev.endlesssea.player.GestureZones
import dev.endlesssea.player.PlayerWatchedThreshold
import dev.endlesssea.player.SkipSilenceConfig
import dev.endlesssea.player.SkipSilenceMode
import dev.endlesssea.player.StillWatching
import dev.endlesssea.player.SubtitleEncodingChoice
import dev.endlesssea.player.sanitizeBoostCapPercent
import dev.endlesssea.player.sanitizeSubtitleSpeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * §tranche 3 (P4) — préférences lecteur dédiées.
 *
 * Pourquoi un magasin dédié plutôt qu'`AppPrefs`: le chantier lecteur a
 * un périmètre disjoint et ne doit pas toucher `AppPrefs`/`AppPhrasesExtra`.
 * Ce magasin lit/écrit **le même fichier** `endless_sea_prefs`:
 *  - les clés historiques fantômes sont enfin branchées à leur vraie clé
 *    (`player_progress_pos`, `player_tools_pos`, `player_conf_extra`,
 *    `input_conf_extra`) — au redémarrage, `AppPrefs`/`PlayerExtraPrefs`
 *    relisent les mêmes valeurs, rien n'est perdu ni dupliqué ;
 *  - les nouveautés vivent sous des clés `player3_*`;
 *  - le thème : `AppPrefs.setPlayerTheme` migrerait tout nouvel
 *    identifiant vers « cinema » (sa table ne connaît que cinema/épuré),
 *    donc les nouveaux thèmes vivent en surcharge ici
 *    (`player3_theme_override`) et le lecteur résout
 *    `surcharge ?: player_theme`. Choisir cinema/épuré efface la
 *    surcharge et passe par le chemin historique. Point d'intégration
 *    pour le parent : ajouter les identifiants à `PLAYER_THEMES`
 *    (AppPrefPalettes) et à la famille `player` du StyleRegistry, puis
 *    cette surcharge pourra disparaître.
 *
 * Singleton paresseux : [init] est idempotent, appelé par le lecteur et
 * les réglages ; [reload] relit le fichier après une restauration.
 * Aucune télémétrie, aucun contenu par défaut.
 */
object PlayerUiPrefs {

    private const val FILE = dev.endlesssea.app.PrefsFiles.FILE

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _themeOverride = MutableStateFlow<String?>(null)
    val themeOverride: StateFlow<String?> = _themeOverride

    private val _seekbarAtTop = MutableStateFlow(false)
    val seekbarAtTop: StateFlow<Boolean> = _seekbarAtTop

    private val _toolsAtTop = MutableStateFlow(false)
    val toolsAtTop: StateFlow<Boolean> = _toolsAtTop

    private val _watchedThresholdPercent =
        MutableStateFlow(PlayerWatchedThreshold.DEFAULT_PERCENT)
    val watchedThresholdPercent: StateFlow<Int> = _watchedThresholdPercent

    private val _gesturePreset = MutableStateFlow("tiers")
    val gesturePreset: StateFlow<String> = _gesturePreset

    private val _stillWatchingEpisodes = MutableStateFlow(StillWatching.DEFAULT_EPISODES)
    val stillWatchingEpisodes: StateFlow<Int> = _stillWatchingEpisodes

    /** Position du second sous-titre : "top" (historique) ou "bottom". */
    private val _secondarySubAtBottom = MutableStateFlow(false)
    val secondarySubAtBottom: StateFlow<Boolean> = _secondarySubAtBottom

    private val _secondarySubDelayMs = MutableStateFlow(0L)
    val secondarySubDelayMs: StateFlow<Long> = _secondarySubDelayMs

    /**
     * Ordre du dock, miroir vivant de la clé historique
     * `player_tool_order`: les réglages (hors périmètre AppPrefs) écrivent
     * ici + dans la clé, le lecteur lit ce flux en priorité.
     */
    private val _toolOrderRaw = MutableStateFlow<String?>(null)
    val toolOrderRaw: StateFlow<String?> = _toolOrderRaw

    /**
     * Tranche 14-J : couleur dynamique par affiche dans le lecteur.
     * [posterColorEnabled] ne fait que restreindre l'option globale
     * « suivre la couverture » (défaut activé = comportement hérité) ;
     * [posterColorIntensity] 0..1 pilote accent/fond/verre/chips du
     * lecteur et du thème pendant la lecture. Clés `player14_*`.
     */
    private val _posterColorEnabled = MutableStateFlow(true)
    val posterColorEnabled: StateFlow<Boolean> = _posterColorEnabled

    private val _posterColorIntensity = MutableStateFlow(0.65f)
    val posterColorIntensity: StateFlow<Float> = _posterColorIntensity

    /**
     * Tranche 14-J (doublon dock/hub) : dock compact = 5 outils directs
     * maximum (Qualité, Sous-titres, Audio, Vitesse, ⋯), le reste vit
     * dans le hub unique. Défaut activé ; désactivable dans le hub
     * (onglet HUD) pour retrouver le dock complet ordonnable. Aucun
     * outil, ordre ni masquage n'est perdu dans les deux modes.
     */
    private val _dockCompact = MutableStateFlow(true)
    val dockCompact: StateFlow<Boolean> = _dockCompact


    /**
     * Tranche 14-N — écarts lecteur. Clés `player14n_*`, défauts =
     * comportement historique (skip-silence OFF, quatre doigts OFF,
     * sensibilités 1, vitesse sous-titres 1, encodage auto).
     */
    private val _seekSensitivity = MutableStateFlow(1f)
    val seekSensitivity: StateFlow<Float> = _seekSensitivity
    private val _volumeSensitivity = MutableStateFlow(1f)
    val volumeSensitivity: StateFlow<Float> = _volumeSensitivity
    private val _brightnessSensitivity = MutableStateFlow(1f)
    val brightnessSensitivity: StateFlow<Float> = _brightnessSensitivity
    private val _cancelSeekOnRelease = MutableStateFlow(true)
    val cancelSeekOnRelease: StateFlow<Boolean> = _cancelSeekOnRelease
    private val _preciseDoubleTapSeek = MutableStateFlow(false)
    val preciseDoubleTapSeek: StateFlow<Boolean> = _preciseDoubleTapSeek
    private val _doubleTapChapter = MutableStateFlow(false)
    val doubleTapChapter: StateFlow<Boolean> = _doubleTapChapter
    private val _fourFingerMore = MutableStateFlow(false)
    val fourFingerMore: StateFlow<Boolean> = _fourFingerMore
    private val _longPressSlideSpeed = MutableStateFlow(true)
    val longPressSlideSpeed: StateFlow<Boolean> = _longPressSlideSpeed

    private val _skipSilenceMode = MutableStateFlow(SkipSilenceMode.OFF.id)
    val skipSilenceMode: StateFlow<String> = _skipSilenceMode
    private val _skipSilenceMinGapSec = MutableStateFlow(3)
    val skipSilenceMinGapSec: StateFlow<Int> = _skipSilenceMinGapSec
    private val _skipSilenceIgnoreSdh = MutableStateFlow(true)
    val skipSilenceIgnoreSdh: StateFlow<Boolean> = _skipSilenceIgnoreSdh

    private val _subtitleSpeed = MutableStateFlow(1f)
    val subtitleSpeed: StateFlow<Float> = _subtitleSpeed
    private val _subtitleEncoding = MutableStateFlow(SubtitleEncodingChoice.AUTO.id)
    val subtitleEncoding: StateFlow<String> = _subtitleEncoding
    private val _subtitleDragEnabled = MutableStateFlow(true)
    val subtitleDragEnabled: StateFlow<Boolean> = _subtitleDragEnabled
    /** Position verticale au doigt ; -1 = position réglée globale. */
    private val _subtitleBottomOverride = MutableStateFlow(-1f)
    val subtitleBottomOverride: StateFlow<Float> = _subtitleBottomOverride
    private val _subtitleScaleMultiplier = MutableStateFlow(1f)
    val subtitleScaleMultiplier: StateFlow<Float> = _subtitleScaleMultiplier

    private val _boostCapPercent = MutableStateFlow(200)
    val boostCapPercent: StateFlow<Int> = _boostCapPercent

    private val _pipAutoHome = MutableStateFlow(true)
    val pipAutoHome: StateFlow<Boolean> = _pipAutoHome
    private val _pipAutoBack = MutableStateFlow(true)
    val pipAutoBack: StateFlow<Boolean> = _pipAutoBack
    private val _pipSpeedAction = MutableStateFlow(true)
    val pipSpeedAction: StateFlow<Boolean> = _pipSpeedAction
    private val _pipNextAction = MutableStateFlow(false)
    val pipNextAction: StateFlow<Boolean> = _pipNextAction

    private val _captureWithSubtitles = MutableStateFlow(false)
    val captureWithSubtitles: StateFlow<Boolean> = _captureWithSubtitles
    private val _captureTemplate = MutableStateFlow(
        dev.endlesssea.player.DEFAULT_CAPTURE_TEMPLATE,
    )
    val captureTemplate: StateFlow<String> = _captureTemplate

    private val _matchRefreshRate = MutableStateFlow(false)
    val matchRefreshRate: StateFlow<Boolean> = _matchRefreshRate
    private val _decoderBadge = MutableStateFlow(false)
    val decoderBadge: StateFlow<Boolean> = _decoderBadge
    private val _activeContext = MutableStateFlow("")
    val activeContext: StateFlow<String> = _activeContext

    // Tranche 15-D : file aléatoire / boucle, audio seul. Défauts =
    // comportement historique (aucun mélange, pas de boucle, vidéo).
    private val _queueShuffle = MutableStateFlow(false)
    val queueShuffle: StateFlow<Boolean> = _queueShuffle
    private val _queueRepeatAll = MutableStateFlow(false)
    val queueRepeatAll: StateFlow<Boolean> = _queueRepeatAll
    private val _queueShuffleSeed = MutableStateFlow(0L)
    val queueShuffleSeed: StateFlow<Long> = _queueShuffleSeed
    private val _audioOnly = MutableStateFlow(false)
    val audioOnly: StateFlow<Boolean> = _audioOnly

    fun gestureSensitivities(): GestureSensitivities = GestureSensitivities(
        seek = _seekSensitivity.value,
        volume = _volumeSensitivity.value,
        brightness = _brightnessSensitivity.value,
    ).sanitized

    fun skipSilenceConfig(): SkipSilenceConfig = SkipSilenceConfig(
        mode = SkipSilenceMode.of(_skipSilenceMode.value),
        minGapMs = _skipSilenceMinGapSec.value.coerceIn(1, 30) * 1_000L,
        ignoreHearingImpaired = _skipSilenceIgnoreSdh.value,
    ).sanitized

    /** Mode décodeur mémorisé par titre (null = réglage global). */
    fun decoderModeForTitle(titleKey: String?): DecoderMode? {
        if (titleKey.isNullOrBlank()) return null
        val raw = prefs?.getString("player14n_decoder_by_title", "") ?: return null
        return raw.lineSequence().firstNotNullOfOrNull { line ->
            val parts = line.split("\t")
            if (parts.size == 2 && parts[0] == titleKey) DecoderMode.of(parts[1]) else null
        }
    }

    fun setDecoderModeForTitle(titleKey: String?, mode: DecoderMode?) {
        if (titleKey.isNullOrBlank()) return
        val current = (prefs?.getString("player14n_decoder_by_title", "") ?: "")
            .lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("$titleKey\t") }
            .toList()
        val next = if (mode == null) {
            current
        } else {
            (current + "$titleKey\t${mode.id}").takeLast(200)
        }
        edit { putString("player14n_decoder_by_title", next.joinToString("\n")) }
    }

    fun decoderFailures(): DecoderFailureMemory =
        DecoderFailureMemory.decode(prefs?.getString("player14n_decoder_failures", null))

    fun setDecoderFailures(memory: DecoderFailureMemory) {
        edit { putString("player14n_decoder_failures", memory.encode()) }
    }

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext
                .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            prefs = p
            load(p)
        }
    }

    /**
     * Relit tous les flux depuis le fichier (intégration tranches 5-6,
     * audit F) : après une restauration de sauvegarde, les valeurs
     * restaurées (positions, thème, seuil, gestes, conf mpv…) doivent
     * s'appliquer sans redémarrage, comme les trois autres magasins.
     * Appelé par `AppBackupCoordinator.restore` (donc aussi par la
     * sync, qui passe par lui). Sans [init] préalable, initialise.
     */
    fun reload(context: Context) {
        val p = prefs
        if (p == null) {
            init(context)
            return
        }
        synchronized(this) { load(p) }
    }

    private fun load(p: SharedPreferences) {
        _themeOverride.value = p.getString("player3_theme_override", null)
            ?.takeIf { it.isNotBlank() }
        _seekbarAtTop.value = p.getString("player_progress_pos", "bottom") == "top"
        // Défaut historique de la clé : "top" — mais les outils ont
        // toujours vécu en bas à l'écran (réglage fantôme). On ne
        // change pas le rendu des utilisateurs existants : seul un
        // choix explicite dans les nouveaux réglages pose "top" avec
        // le marqueur player3_tools_pos_set.
        _toolsAtTop.value = p.getBoolean("player3_tools_pos_set", false) &&
            p.getString("player_tools_pos", "bottom") == "top"
        _watchedThresholdPercent.value = PlayerWatchedThreshold.sanitize(
            p.getInt("player3_watched_threshold", PlayerWatchedThreshold.DEFAULT_PERCENT),
        )
        _gesturePreset.value = p.getString("player3_gesture_preset", "tiers") ?: "tiers"
        _stillWatchingEpisodes.value = StillWatching.sanitizeEpisodes(
            p.getInt("player3_still_watching", StillWatching.DEFAULT_EPISODES),
        )
        _secondarySubAtBottom.value = p.getBoolean("player3_secondary_sub_bottom", false)
        _secondarySubDelayMs.value =
            p.getLong("player3_secondary_sub_delay_ms", 0L).coerceIn(-30_000L, 30_000L)
        _toolOrderRaw.value = p.getString("player_tool_order", "") ?: ""
        _posterColorEnabled.value = p.getBoolean("player14_poster_color", true)
        _posterColorIntensity.value =
            p.getFloat("player14_poster_intensity", 0.65f).let {
                if (it.isFinite()) it.coerceIn(0f, 1f) else 0.65f
            }
        _dockCompact.value = p.getBoolean("player14_dock_compact", true)

        _seekSensitivity.value = sens(p.getFloat("player14n_sens_seek", 1f))
        _volumeSensitivity.value = sens(p.getFloat("player14n_sens_volume", 1f))
        _brightnessSensitivity.value = sens(p.getFloat("player14n_sens_brightness", 1f))
        _cancelSeekOnRelease.value = p.getBoolean("player14n_cancel_seek", true)
        _preciseDoubleTapSeek.value = p.getBoolean("player14n_precise_seek", false)
        _doubleTapChapter.value = p.getBoolean("player14n_double_tap_chapter", false)
        _fourFingerMore.value = p.getBoolean("player14n_four_finger", false)
        _longPressSlideSpeed.value = p.getBoolean("player14n_hold_slide_speed", true)
        _skipSilenceMode.value = SkipSilenceMode.of(
            p.getString("player14n_skip_silence_mode", SkipSilenceMode.OFF.id),
        ).id
        _skipSilenceMinGapSec.value =
            p.getInt("player14n_skip_silence_gap_sec", 3).coerceIn(1, 30)
        _skipSilenceIgnoreSdh.value = p.getBoolean("player14n_skip_silence_ignore_sdh", true)
        _subtitleSpeed.value = sanitizeSubtitleSpeed(p.getFloat("player14n_sub_speed", 1f))
        _subtitleEncoding.value = SubtitleEncodingChoice.of(
            p.getString("player14n_sub_encoding", SubtitleEncodingChoice.AUTO.id),
        ).id
        _subtitleDragEnabled.value = p.getBoolean("player14n_sub_drag", true)
        _subtitleBottomOverride.value =
            p.getFloat("player14n_sub_bottom_override", -1f).let {
                if (it.isFinite() && it in 0f..0.5f) it else -1f
            }
        _subtitleScaleMultiplier.value =
            p.getFloat("player14n_sub_scale_mult", 1f).let {
                if (it.isFinite()) it.coerceIn(0.6f, 2.2f) else 1f
            }
        _boostCapPercent.value =
            sanitizeBoostCapPercent(p.getInt("player14n_boost_cap", 200))
        _pipAutoHome.value = p.getBoolean("player14n_pip_auto_home", true)
        _pipAutoBack.value = p.getBoolean("player14n_pip_auto_back", true)
        _pipSpeedAction.value = p.getBoolean("player14n_pip_speed_action", true)
        _pipNextAction.value = p.getBoolean("player14n_pip_next_action", false)
        _captureWithSubtitles.value = p.getBoolean("player14n_capture_subs", false)
        _captureTemplate.value = p.getString(
            "player14n_capture_template",
            dev.endlesssea.player.DEFAULT_CAPTURE_TEMPLATE,
        )?.take(80)?.ifBlank { dev.endlesssea.player.DEFAULT_CAPTURE_TEMPLATE }
            ?: dev.endlesssea.player.DEFAULT_CAPTURE_TEMPLATE
        _matchRefreshRate.value = p.getBoolean("player14n_match_refresh", false)
        _decoderBadge.value = p.getBoolean("player14n_decoder_badge", false)
        _activeContext.value = p.getString("player14n_active_context", "") ?: ""
        _queueShuffle.value = p.getBoolean("player15_queue_shuffle", false)
        _queueRepeatAll.value = p.getBoolean("player15_queue_repeat_all", false)
        _queueShuffleSeed.value = p.getLong("player15_queue_shuffle_seed", 0L)
        _audioOnly.value = p.getBoolean("player15_audio_only", false)
    }

    private fun sens(v: Float): Float =
        if (v.isFinite()) v.coerceIn(0.25f, 3f) else 1f

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit()?.apply(block)?.apply()
    }

    fun setThemeOverride(id: String?) {
        val safe = id?.takeIf { it.isNotBlank() }
        edit {
            if (safe == null) remove("player3_theme_override")
            else putString("player3_theme_override", safe)
        }
        _themeOverride.value = safe
    }

    fun setSeekbarAtTop(top: Boolean) {
        edit { putString("player_progress_pos", if (top) "top" else "bottom") }
        _seekbarAtTop.value = top
    }

    fun setToolsAtTop(top: Boolean) {
        edit {
            putString("player_tools_pos", if (top) "top" else "bottom")
            putBoolean("player3_tools_pos_set", true)
        }
        _toolsAtTop.value = top
    }

    fun setWatchedThresholdPercent(v: Int) {
        val safe = PlayerWatchedThreshold.sanitize(v)
        edit { putInt("player3_watched_threshold", safe) }
        _watchedThresholdPercent.value = safe
    }

    fun setGesturePreset(id: String) {
        val safe = GestureZones.PRESETS.firstOrNull { it.first == id }?.first ?: "tiers"
        edit { putString("player3_gesture_preset", safe) }
        _gesturePreset.value = safe
    }

    fun gestureZones(): GestureZones = GestureZones.preset(_gesturePreset.value)

    fun setStillWatchingEpisodes(v: Int) {
        val safe = StillWatching.sanitizeEpisodes(v)
        edit { putInt("player3_still_watching", safe) }
        _stillWatchingEpisodes.value = safe
    }

    fun setSecondarySubAtBottom(bottom: Boolean) {
        edit { putBoolean("player3_secondary_sub_bottom", bottom) }
        _secondarySubAtBottom.value = bottom
    }

    fun setSecondarySubDelayMs(v: Long) {
        val safe = v.coerceIn(-30_000L, 30_000L)
        edit { putLong("player3_secondary_sub_delay_ms", safe) }
        _secondarySubDelayMs.value = safe
    }

    fun setPosterColorEnabled(v: Boolean) {
        edit { putBoolean("player14_poster_color", v) }
        _posterColorEnabled.value = v
    }

    fun setPosterColorIntensity(v: Float) {
        val safe = if (v.isFinite()) v.coerceIn(0f, 1f) else 0.65f
        edit { putFloat("player14_poster_intensity", safe) }
        _posterColorIntensity.value = safe
    }

    fun setDockCompact(v: Boolean) {
        edit { putBoolean("player14_dock_compact", v) }
        _dockCompact.value = v
    }


    // --- Tranche 14-N : setters (chaque réglage exposé agit) ---
    fun setSeekSensitivity(v: Float) {
        val safe = sens(v)
        edit { putFloat("player14n_sens_seek", safe) }
        _seekSensitivity.value = safe
    }

    fun setVolumeSensitivity(v: Float) {
        val safe = sens(v)
        edit { putFloat("player14n_sens_volume", safe) }
        _volumeSensitivity.value = safe
    }

    fun setBrightnessSensitivity(v: Float) {
        val safe = sens(v)
        edit { putFloat("player14n_sens_brightness", safe) }
        _brightnessSensitivity.value = safe
    }

    fun setSensitivities(sensitivities: GestureSensitivities) {
        val s = sensitivities.sanitized
        setSeekSensitivity(s.seek)
        setVolumeSensitivity(s.volume)
        setBrightnessSensitivity(s.brightness)
    }

    fun setCancelSeekOnRelease(v: Boolean) {
        edit { putBoolean("player14n_cancel_seek", v) }
        _cancelSeekOnRelease.value = v
    }

    fun setPreciseDoubleTapSeek(v: Boolean) {
        edit { putBoolean("player14n_precise_seek", v) }
        _preciseDoubleTapSeek.value = v
    }

    fun setDoubleTapChapter(v: Boolean) {
        edit { putBoolean("player14n_double_tap_chapter", v) }
        _doubleTapChapter.value = v
    }

    fun setFourFingerMore(v: Boolean) {
        edit { putBoolean("player14n_four_finger", v) }
        _fourFingerMore.value = v
    }

    fun setLongPressSlideSpeed(v: Boolean) {
        edit { putBoolean("player14n_hold_slide_speed", v) }
        _longPressSlideSpeed.value = v
    }

    fun setSkipSilenceMode(id: String) {
        val safe = SkipSilenceMode.of(id).id
        edit { putString("player14n_skip_silence_mode", safe) }
        _skipSilenceMode.value = safe
    }

    fun setSkipSilenceMinGapSec(v: Int) {
        val safe = v.coerceIn(1, 30)
        edit { putInt("player14n_skip_silence_gap_sec", safe) }
        _skipSilenceMinGapSec.value = safe
    }

    fun setSkipSilenceIgnoreSdh(v: Boolean) {
        edit { putBoolean("player14n_skip_silence_ignore_sdh", v) }
        _skipSilenceIgnoreSdh.value = v
    }

    fun setSubtitleSpeed(v: Float) {
        val safe = sanitizeSubtitleSpeed(v)
        edit { putFloat("player14n_sub_speed", safe) }
        _subtitleSpeed.value = safe
    }

    fun setSubtitleEncoding(id: String) {
        val safe = SubtitleEncodingChoice.of(id).id
        edit { putString("player14n_sub_encoding", safe) }
        _subtitleEncoding.value = safe
    }

    fun setSubtitleDragEnabled(v: Boolean) {
        edit { putBoolean("player14n_sub_drag", v) }
        _subtitleDragEnabled.value = v
    }

    fun setSubtitleBottomOverride(v: Float) {
        val safe = if (v.isFinite() && v in 0f..0.5f) v else -1f
        edit { putFloat("player14n_sub_bottom_override", safe) }
        _subtitleBottomOverride.value = safe
    }

    fun setSubtitleScaleMultiplier(v: Float) {
        val safe = if (v.isFinite()) v.coerceIn(0.6f, 2.2f) else 1f
        edit { putFloat("player14n_sub_scale_mult", safe) }
        _subtitleScaleMultiplier.value = safe
    }

    fun resetSubtitlePlacement() {
        setSubtitleBottomOverride(-1f)
        setSubtitleScaleMultiplier(1f)
    }

    fun setBoostCapPercent(v: Int) {
        val safe = sanitizeBoostCapPercent(v)
        edit { putInt("player14n_boost_cap", safe) }
        _boostCapPercent.value = safe
    }

    fun setPipAutoHome(v: Boolean) {
        edit { putBoolean("player14n_pip_auto_home", v) }
        _pipAutoHome.value = v
    }

    fun setPipAutoBack(v: Boolean) {
        edit { putBoolean("player14n_pip_auto_back", v) }
        _pipAutoBack.value = v
    }

    fun setPipSpeedAction(v: Boolean) {
        edit { putBoolean("player14n_pip_speed_action", v) }
        _pipSpeedAction.value = v
    }

    fun setPipNextAction(v: Boolean) {
        edit { putBoolean("player14n_pip_next_action", v) }
        _pipNextAction.value = v
    }

    fun setCaptureWithSubtitles(v: Boolean) {
        edit { putBoolean("player14n_capture_subs", v) }
        _captureWithSubtitles.value = v
    }

    fun setCaptureTemplate(v: String) {
        val safe = v.trim().take(80)
            .ifBlank { dev.endlesssea.player.DEFAULT_CAPTURE_TEMPLATE }
        edit { putString("player14n_capture_template", safe) }
        _captureTemplate.value = safe
    }

    fun setMatchRefreshRate(v: Boolean) {
        edit { putBoolean("player14n_match_refresh", v) }
        _matchRefreshRate.value = v
    }

    fun setDecoderBadge(v: Boolean) {
        edit { putBoolean("player14n_decoder_badge", v) }
        _decoderBadge.value = v
    }

    fun setActiveContext(id: String) {
        val safe = id.trim().take(40)
        edit { putString("player14n_active_context", safe) }
        _activeContext.value = safe
    }

    fun setQueueShuffle(v: Boolean, seed: Long = System.currentTimeMillis()) {
        edit {
            putBoolean("player15_queue_shuffle", v)
            if (v) putLong("player15_queue_shuffle_seed", seed)
        }
        if (v) _queueShuffleSeed.value = seed
        _queueShuffle.value = v
    }

    fun setQueueRepeatAll(v: Boolean) {
        edit { putBoolean("player15_queue_repeat_all", v) }
        _queueRepeatAll.value = v
    }

    fun setAudioOnly(v: Boolean) {
        edit { putBoolean("player15_audio_only", v) }
        _audioOnly.value = v
    }

    fun setToolOrderRaw(v: String) {
        edit { putString("player_tool_order", v) }
        _toolOrderRaw.value = v
    }

    // Tranche 15-D : accesseurs mpv.conf/input.conf retirés (aucun
    // consommateur, moteur avancé non branché) ; les valeurs stockées
    // player_conf_extra / input_conf_extra restent intactes en base.
}
