package dev.endlesssea.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import dev.endlesssea.core.diag.EsLog
import org.json.JSONObject
import java.net.URLEncoder

enum class AudioVisualizerStyle(val id: String, val label: String) {
    OFF("off", "Désactivé"),
    BLOB("blob", "Blob organique"),
    GALAXY("galaxy", "Galaxie"),
    CUBOID("cuboid", "Barres 3D"),
    PARTICLE("particle", "Particules");

    companion object {
        fun of(id: String?): AudioVisualizerStyle = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/** 7 bands : 31Hz, 62Hz, 125Hz, 250Hz, 500Hz, 1kHz, 4kHz (in dB, range -15..+15). */
enum class EqPreset(val id: String, val label: String, val bandsDb: List<Float>) {
    FLAT("flat", "Plat (Neutre)", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    ANIME("anime", "Anime / OST", listOf(2.5f, 2f, 0.5f, 1.5f, 3f, 3.5f, 2.5f)),
    BASS_BOOST("bass_boost", "Basses renforcées", listOf(6.5f, 5f, 3f, 0.5f, 0f, 0f, 0.5f)),
    VOCAL_CLEAR("vocal", "Voix claires", listOf(-2f, -1.5f, 0f, 2.5f, 4.5f, 4f, 1.5f)),
    NIGHT_MODE("night", "Mode Nuit", listOf(-3f, -1.5f, 1f, 2.5f, 3f, 1f, -2f)),
    CINEMA("cinema", "Cinéma", listOf(4f, 3f, 1.5f, 0f, 1.5f, 2.5f, 3f)),
    ROCK("rock", "Rock", listOf(4.5f, 3f, 1f, -1f, 0.5f, 3f, 4.5f)),
    POP("pop", "Pop", listOf(-1f, 2f, 3.5f, 2f, 0f, -0.5f, 2f)),
    ELECTRONIC("electronic", "Électro", listOf(5.5f, 4f, 1f, -1.5f, 1f, 3.5f, 5f)),
    JAZZ("jazz", "Jazz", listOf(2f, 1.5f, 0f, 2f, 2.5f, 1.5f, 2.5f)),
    CLASSICAL("classical", "Classique", listOf(3f, 2f, 0f, 0f, 0.5f, 2f, 3.5f)),
    ACOUSTIC("acoustic", "Acoustique", listOf(2.5f, 1.5f, 1f, 2f, 3f, 2.5f, 2f)),
    TREBLE_BOOST("treble", "Aigus nets", listOf(0f, 0f, 0f, 0.5f, 2f, 4.5f, 6f)),
    LOUDNESS("loudness", "Loudness doux", listOf(4.5f, 3f, 0.5f, -0.5f, 0.5f, 2.5f, 4f)),
    PODCAST("podcast", "Dialogue / Podcast", listOf(-4f, -2f, 0f, 3.5f, 5f, 3.5f, -1f)),
    CONCERT("concert", "Salle de concert", listOf(3.5f, 2.5f, 1f, 0.5f, 1.5f, 3f, 4f)),
    CUSTOM("custom", "Personnalisé", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f));

    companion object {
        val BAND_LABELS = listOf("31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "4 kHz")
        val BAND_FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1000, 4000)
        fun of(id: String?): EqPreset = entries.firstOrNull { it.id == id } ?: FLAT
    }
}

/** 2D Dynamic Tone Pad (X = warm..bright, Y = bass..airy) mapped onto 7 EQ bands. */
data class DynamicTonePadConfig(
    val enabled: Boolean = false,
    val x: Float = 0f, // -1 (chaud/doux) .. +1 (brillant/présence)
    val y: Float = 0f, // -1 (basses profondes) .. +1 (léger/aéré)
    val focused: Boolean = false,
) {
    fun toBandOffsetsDb(): List<Float> {
        if (!enabled) return List(7) { 0f }
        val gain = if (focused) 6.5f else 4.2f
        // coerceIn laisse passer NaN : un réglage corrompu ne doit pas
        // produire des gains NaN envoyés à l'égaliseur.
        val cx = if (x.isFinite()) x.coerceIn(-1f, 1f) else 0f
        val cy = if (y.isFinite()) y.coerceIn(-1f, 1f) else 0f
        val sub = (-cy * 0.85f - cx * 0.25f) * gain
        val low = (-cy * 0.65f - cx * 0.15f) * gain
        val lowMid = (-cy * 0.25f + cx * 0.10f) * gain
        val mid = (cx * 0.35f) * gain
        val hiMid = (cx * 0.65f + cy * 0.20f) * gain
        val presence = (cx * 0.85f + cy * 0.45f) * gain
        val air = (cx * 0.60f + cy * 0.85f) * gain
        return listOf(sub, low, lowMid, mid, hiMid, presence, air).map { it.coerceIn(-15f, 15f) }
    }
}

data class AutoEqProfile(
    val id: String,
    val name: String,
    val preampDb: Float = 0f,
    val bandsDb: List<Float> = List(7) { 0f },
) {
    companion object {
        val BUILT_INS = listOf(
            AutoEqProfile("off", "Désactivé (Direct)", 0f, listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)),
            AutoEqProfile("harman_oe_2018", "Harman Over-Ear 2018", -3.2f, listOf(3.8f, 3.0f, 0.5f, -0.5f, 1.5f, 2.8f, 1.5f)),
            AutoEqProfile("harman_ie_2019", "Harman In-Ear 2019", -4.0f, listOf(5.0f, 3.5f, 0.0f, -1.0f, 2.0f, 3.5f, 2.0f)),
        )

        fun searchUrl(modelQuery: String): String =
            "https://aeq.timschneeberger.me/?q=" + URLEncoder.encode(modelQuery.trim(), "UTF-8")

        /** Parses either AutoEq ParametricEQ text (`Filter N : ON PK Fc... Gain... dB`) or JSON array. */
        fun parse(raw: String, fallbackName: String = "AutoEq importé"): AutoEqProfile? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            if (trimmed.startsWith("{")) {
                return runCatching {
                    val o = JSONObject(trimmed)
                    val arr = o.optJSONArray("bands") ?: o.optJSONArray("gains")
                    val gains = if (arr != null && arr.length() >= 7) {
                        (0 until 7).map { arr.optDouble(it, 0.0).toFloat().takeIf { v -> v.isFinite() }?.coerceIn(-15f, 15f) ?: 0f }
                    } else List(7) { 0f }
                    AutoEqProfile(
                        id = "custom_${fallbackName.hashCode()}",
                        name = o.optString("name").ifBlank { fallbackName },
                        preampDb = o.optDouble("preamp", 0.0).toFloat().takeIf { it.isFinite() }?.coerceIn(-15f, 15f) ?: 0f,
                        bandsDb = gains,
                    )
                }.getOrNull()
            }
            val preamp = Regex("""Preamp:\s*(-?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
                .find(trimmed)?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(-15f, 15f) ?: 0f
            val filters = Regex("""Filter\s+\d+:\s+ON\s+\w+\s+Fc\s+(\d+)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
                .findAll(trimmed)
                .mapNotNull { m ->
                    val fc = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                    val g = m.groupValues[2].toFloatOrNull() ?: return@mapNotNull null
                    fc to g
                }.toList()
            if (filters.isEmpty()) return null
            val bins = EqPreset.BAND_FREQUENCIES_HZ.map { targetHz ->
                val nearby = filters.filter { (fc, _) ->
                    fc > 0 && maxOf(fc, targetHz).toFloat() / minOf(fc, targetHz) <= 1.6f
                }
                if (nearby.isEmpty()) 0f
                else (nearby.sumOf { it.second.toDouble() } / nearby.size)
                    .toFloat().coerceIn(-15f, 15f)
            }
            return AutoEqProfile("custom_${trimmed.hashCode()}", fallbackName, preamp, bins)
        }
    }
}

data class AudioProcessingConfig(
    val eqEnabled: Boolean = false,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val customBandsDb: List<Float> = List(7) { 0f },
    val tonePad: DynamicTonePadConfig = DynamicTonePadConfig(),
    val autoEq: AutoEqProfile? = null,
    val boostPercent: Int = 100,
    val drcEnabled: Boolean = false,
    val spatialEnabled: Boolean = false,
    val spatialStrength: Int = 450,
    val pitchCorrection: Boolean = true,
) {
    fun resolvedBandsDb(): List<Float> {
        val base = when {
            !eqEnabled -> List(7) { 0f }
            eqPreset == EqPreset.CUSTOM -> List(7) { i -> customBandsDb.getOrElse(i) { 0f } }
            else -> eqPreset.bandsDb
        }
        val pad = tonePad.toBandOffsetsDb()
        val aeq = autoEq?.bandsDb ?: List(7) { 0f }
        return (0 until 7).map { i ->
            val sum = base.getOrElse(i) { 0f } + pad[i] + aeq.getOrElse(i) { 0f }
            if (sum.isFinite()) sum.coerceIn(-15f, 15f) else 0f
        }
    }
}

class PlayerAudioEffectsController {
    private var currentSessionId: Int = 0
    private var loudness: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var virtualizer: Virtualizer? = null
    private var dynamics: DynamicsProcessing? = null
    private var lastConfig: AudioProcessingConfig = AudioProcessingConfig()

    /**
     * Dernier échec d'effet, lisible par l'interface : avant, un effet
     * refusé par l'appareil ne laissait qu'une ligne de journal et le
     * réglage semblait appliqué sans l'être.
     */
    @Volatile
    var lastError: String? = null
        private set

    fun attach(audioSessionId: Int, config: AudioProcessingConfig = lastConfig) {
        if (audioSessionId <= 0) return
        if (currentSessionId != audioSessionId) {
            release()
            currentSessionId = audioSessionId
        }
        apply(config)
    }

    fun apply(config: AudioProcessingConfig) {
        lastConfig = config
        lastError = null
        val session = currentSessionId
        if (session <= 0) return

        // 1. Loudness boost (100%..200%) + AutoEq preamp compensation
        runCatching {
            if (loudness == null) loudness = LoudnessEnhancer(session)
            val preamp = config.autoEq?.preampDb ?: 0f
            val boostGain = 2000.0 * kotlin.math.log10(config.boostPercent.coerceIn(100, 200) / 100.0)
            val preampMb = (preamp * 100f).toInt()
            // Le préampli AutoEq est le plus souvent négatif : le borner
            // à 0 et n'activer l'effet que sur boost le rendait inopérant
            // (courbe EQ appliquée sans sa compensation, saturation).
            val totalMb = (boostGain + preampMb).toInt().coerceIn(-1_500, 2_000)
            loudness?.setTargetGain(totalMb)
            loudness?.enabled = totalMb != 0
        }.onFailure { err ->
            lastError = "LoudnessEnhancer indisponible : " + (err.message ?: err.javaClass.simpleName)
            // Ne pas garder un effet cassé : la prochaine application
            // doit pouvoir le recréer (changement de sortie, session).
            runCatching { loudness?.release() }
            loudness = null
            EsLog.e("Player", "AudioEffects", "LoudnessEnhancer indisponible", err.message ?: err.javaClass.simpleName)
        }

        // 2. 7-band EQ + Tone Pad + AutoEq curve
        val bands = config.resolvedBandsDb()
        val hasEq = bands.any { kotlin.math.abs(it) > 0.05f }
        runCatching {
            if (hasEq || equalizer != null) {
                if (equalizer == null) equalizer = Equalizer(0, session)
                val eq = equalizer ?: return@runCatching
                eq.enabled = hasEq
                if (hasEq) {
                    val count = eq.numberOfBands.toInt()
                    val range = eq.bandLevelRange
                    val minMb = range.getOrElse(0) { (-1500).toShort() }.toInt()
                    val maxMb = range.getOrElse(1) { (1500).toShort() }.toInt()
                    for (b in 0 until count) {
                        val centerHz = eq.getCenterFreq(b.toShort()) / 1000
                        val nearestIdx = EqPreset.BAND_FREQUENCIES_HZ.indices.minByOrNull { idx ->
                            kotlin.math.abs(EqPreset.BAND_FREQUENCIES_HZ[idx] - centerHz)
                        } ?: 0
                        val targetMb = (bands[nearestIdx] * 100f).toInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(b.toShort(), targetMb.toShort())
                    }
                }
            }
        }.onFailure { err ->
            lastError = "Equalizer indisponible : " + (err.message ?: err.javaClass.simpleName)
            // Ne pas garder un effet cassé : la prochaine application
            // doit pouvoir le recréer (changement de sortie, session).
            runCatching { equalizer?.release() }
            equalizer = null
            EsLog.e("Player", "AudioEffects", "Equalizer indisponible", err.message ?: err.javaClass.simpleName)
        }

        // 3. Spatial / Virtualizer
        runCatching {
            if (config.spatialEnabled || virtualizer != null) {
                if (virtualizer == null) virtualizer = Virtualizer(0, session)
                virtualizer?.enabled = config.spatialEnabled
                if (config.spatialEnabled && virtualizer?.strengthSupported == true) {
                    virtualizer?.setStrength(config.spatialStrength.coerceIn(0, 1000).toShort())
                }
            }
        }.onFailure { err ->
            lastError = "Virtualizer indisponible : " + (err.message ?: err.javaClass.simpleName)
            // Ne pas garder un effet cassé : la prochaine application
            // doit pouvoir le recréer (changement de sortie, session).
            runCatching { virtualizer?.release() }
            virtualizer = null
            EsLog.e("Player", "AudioEffects", "Virtualizer indisponible", err.message ?: err.javaClass.simpleName)
        }

        // 4. DRC Limiter (API 28+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                if (config.drcEnabled || dynamics != null) {
                    if (dynamics == null) {
                        val dpConfig = DynamicsProcessing.Config.Builder(
                            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                            2,
                            false, 0,
                            false, 0,
                            false, 0,
                            true,
                        ).build()
                        dynamics = DynamicsProcessing(0, session, dpConfig)
                    }
                    dynamics?.enabled = config.drcEnabled
                }
            }.onFailure { err ->
                lastError = "DynamicsProcessing indisponible : " + (err.message ?: err.javaClass.simpleName)
            // Ne pas garder un effet cassé : la prochaine application
            // doit pouvoir le recréer (changement de sortie, session).
            runCatching { dynamics?.release() }
            dynamics = null
            EsLog.e("Player", "AudioEffects", "DynamicsProcessing indisponible", err.message ?: err.javaClass.simpleName)
            }
        }
    }

    fun release() {
        runCatching { loudness?.release() }
        runCatching { equalizer?.release() }
        runCatching { virtualizer?.release() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamics?.release() }
        }
        loudness = null
        equalizer = null
        virtualizer = null
        dynamics = null
        currentSessionId = 0
    }
}
