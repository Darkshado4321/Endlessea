package dev.endlesssea.app.max13c

import android.content.Context
import android.content.SharedPreferences
import dev.endlesssea.player.SubtitleCue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Chantier C (13) — réglages lecteur opt-in, même fichier que les autres
 * magasins (`endless_sea_prefs`), clés `max13c_*` nouvelles : aucun réglage
 * existant n'est renommé ni écrasé. Défauts = comportement historique
 * (matériau liquide verre à intensité moyenne seulement quand le thème
 * verre est choisi ; tout le confort est désactivé par défaut).
 */
object Max13cPrefs {

    private const val FILE = dev.endlesssea.app.PrefsFiles.FILE

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _materialKind = MutableStateFlow(PlayerMaterialKind.LIQUID_GLASS)
    val materialKind: StateFlow<PlayerMaterialKind> = _materialKind

    private val _materialIntensity = MutableStateFlow(PlayerMaterials.DEFAULT_INTENSITY)
    val materialIntensity: StateFlow<Int> = _materialIntensity

    /** Appliquer le matériau aussi aux menus/feuilles du lecteur. */
    private val _materialOnMenus = MutableStateFlow(true)
    val materialOnMenus: StateFlow<Boolean> = _materialOnMenus

    private val _resumeRewind = MutableStateFlow(false)
    val resumeRewind: StateFlow<Boolean> = _resumeRewind

    private val _repeatOne = MutableStateFlow(false)
    val repeatOne: StateFlow<Boolean> = _repeatOne

    private val _sleepFade = MutableStateFlow(false)
    val sleepFade: StateFlow<Boolean> = _sleepFade

    private val _dialoguePause = MutableStateFlow(false)
    val dialoguePause: StateFlow<Boolean> = _dialoguePause

    private val _dataSaverCapBps = MutableStateFlow(0)
    val dataSaverCapBps: StateFlow<Int> = _dataSaverCapBps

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

    fun reload(context: Context) {
        val p = prefs ?: run { init(context); return }
        synchronized(this) { load(p) }
    }

    private fun load(p: SharedPreferences) {
        _materialKind.value = PlayerMaterialKind.of(p.getString("max13c_material", null))
        _materialIntensity.value =
            p.getInt("max13c_material_intensity", PlayerMaterials.DEFAULT_INTENSITY)
                .coerceIn(0, 100)
        _materialOnMenus.value = p.getBoolean("max13c_material_menus", true)
        _resumeRewind.value = p.getBoolean("max13c_resume_rewind", false)
        _repeatOne.value = p.getBoolean("max13c_repeat_one", false)
        _sleepFade.value = p.getBoolean("max13c_sleep_fade", false)
        _dialoguePause.value = p.getBoolean("max13c_dialogue_pause", false)
        _dataSaverCapBps.value =
            ComfortPolicy.sanitizeDataSaverCapBps(p.getInt("max13c_data_saver_bps", 0))
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit()?.apply(block)?.apply()
    }

    fun setMaterialKind(kind: PlayerMaterialKind) {
        edit { putString("max13c_material", kind.id) }
        _materialKind.value = kind
    }

    fun setMaterialIntensity(v: Int) {
        val safe = v.coerceIn(0, 100)
        edit { putInt("max13c_material_intensity", safe) }
        _materialIntensity.value = safe
    }

    fun setMaterialOnMenus(v: Boolean) {
        edit { putBoolean("max13c_material_menus", v) }
        _materialOnMenus.value = v
    }

    fun setResumeRewind(v: Boolean) {
        edit { putBoolean("max13c_resume_rewind", v) }
        _resumeRewind.value = v
    }

    fun setRepeatOne(v: Boolean) {
        edit { putBoolean("max13c_repeat_one", v) }
        _repeatOne.value = v
    }

    fun setSleepFade(v: Boolean) {
        edit { putBoolean("max13c_sleep_fade", v) }
        _sleepFade.value = v
    }

    fun setDialoguePause(v: Boolean) {
        edit { putBoolean("max13c_dialogue_pause", v) }
        _dialoguePause.value = v
    }

    fun setDataSaverCapBps(v: Int) {
        val safe = ComfortPolicy.sanitizeDataSaverCapBps(v)
        edit { putInt("max13c_data_saver_bps", safe) }
        _dataSaverCapBps.value = safe
    }
}

/**
 * Répliques chargées pour les outils (navigation/boucle/pause-dialogue),
 * liées à la piste exacte : si la piste active change, [trackKey] ne
 * correspond plus et les outils se désactivent au lieu d'agir sur les
 * répliques d'une autre piste. État de session, rien de persisté.
 */
object Max13cCueSession {
    data class Loaded(val trackKey: String, val cues: List<SubtitleCue>)

    private val _loaded = MutableStateFlow<Loaded?>(null)
    val loaded: StateFlow<Loaded?> = _loaded

    private val _loopRange = MutableStateFlow<LongRange?>(null)
    val loopRange: StateFlow<LongRange?> = _loopRange

    fun set(trackKey: String, cues: List<SubtitleCue>) {
        _loaded.value = Loaded(trackKey, cues)
        _loopRange.value = null
    }

    fun clear() {
        _loaded.value = null
        _loopRange.value = null
    }

    fun setLoopRange(range: LongRange?) {
        _loopRange.value = range
    }

    /** Clé stable d'une piste (URL + libellé), comme le panneau sous-titres. */
    fun trackKey(url: String, label: String): String = "$url\n$label"
}
