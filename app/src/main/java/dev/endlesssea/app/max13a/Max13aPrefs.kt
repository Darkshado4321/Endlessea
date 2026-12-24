package dev.endlesssea.app.max13a

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * §max13-A — préférences locales du chantier A (accueil/fiche/
 * historique). Fichier séparé `max13a`: aucune clé existante déplacée,
 * tout est opt-in (défaut = comportement actuel), aucune télémétrie.
 * Le périmètre du chantier interdit de toucher AppPrefs/Paramètres :
 * les interrupteurs vivent donc dans les écrans propriétaires
 * (éditeur d'accueil, paramètres de fiche, gestion d'historique).
 */
object Max13aPrefs {
    const val FILE = "max13a"
    const val KEY_DEDUP_ROWS = "dedup_rows"
    const val KEY_SURPRISE = "surprise_row"
    const val KEY_REASONS = "suggestion_reasons"
    const val KEY_HERO_ROTATION = "hero_rotation"
    const val KEY_DETAILS_PROGRESS = "details_progress"
    const val KEY_HISTORY_STATS = "history_stats"
    const val KEY_MATERIAL = "material_variant"
    const val KEY_MATERIAL_INTENSITY = "material_intensity"
    const val KEY_HIDDEN_IDS = "not_interested_ids"
    const val KEY_SNOOZES = "continue_snoozes"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun bool(context: Context, key: String, default: Boolean = false): Boolean =
        prefs(context).getBoolean(key, default)

    fun setBool(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }

    fun material(context: Context): MaterialLogic.Variant =
        MaterialLogic.Variant.fromId(prefs(context).getString(KEY_MATERIAL, null))

    fun setMaterial(context: Context, variant: MaterialLogic.Variant) {
        prefs(context).edit().putString(KEY_MATERIAL, variant.id).apply()
    }

    fun intensity(context: Context): Int =
        prefs(context).getInt(KEY_MATERIAL_INTENSITY, 60).coerceIn(0, 100)

    fun setIntensity(context: Context, value: Int) {
        prefs(context).edit()
            .putInt(KEY_MATERIAL_INTENSITY, value.coerceIn(0, 100)).apply()
    }

    fun hiddenIds(context: Context): Set<String> =
        DiscoveryLogic.decodeIdSet(prefs(context).getString(KEY_HIDDEN_IDS, null))

    fun hideId(context: Context, id: String) {
        val next = hiddenIds(context) + id
        prefs(context).edit()
            .putString(KEY_HIDDEN_IDS, DiscoveryLogic.encodeIdSet(next)).apply()
    }

    fun unhideAll(context: Context) {
        prefs(context).edit().remove(KEY_HIDDEN_IDS).apply()
    }

    fun snoozes(context: Context, nowMs: Long): Map<String, Long> =
        DiscoveryLogic.decodeSnoozes(prefs(context).getString(KEY_SNOOZES, null), nowMs)

    fun snooze(context: Context, mediaId: String, untilMs: Long) {
        val next = snoozes(context, System.currentTimeMillis()) + (mediaId to untilMs)
        prefs(context).edit()
            .putString(KEY_SNOOZES, DiscoveryLogic.encodeSnoozes(next)).apply()
    }

    fun clearSnoozes(context: Context) {
        prefs(context).edit().remove(KEY_SNOOZES).apply()
    }
}

/** État Compose réactif sur une clé booléenne max13a (écoute les changements). */
@Composable
fun rememberMax13aBool(key: String, default: Boolean = false): Pair<Boolean, (Boolean) -> Unit> {
    val context = LocalContext.current
    var value by remember(key) {
        mutableStateOf(Max13aPrefs.bool(context, key, default))
    }
    DisposableEffect(key) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == key) value = Max13aPrefs.bool(context, key, default)
        }
        val sp = Max13aPrefs.prefs(context)
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value to { next: Boolean ->
        value = next
        Max13aPrefs.setBool(context, key, next)
    }
}

/** État Compose réactif matériau + intensité. */
@Composable
fun rememberMax13aMaterial(): Triple<MaterialLogic.Variant, Int, (MaterialLogic.Variant, Int) -> Unit> {
    val context = LocalContext.current
    var variant by remember { mutableStateOf(Max13aPrefs.material(context)) }
    var intensity by remember { mutableStateOf(Max13aPrefs.intensity(context)) }
    DisposableEffect(Unit) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == Max13aPrefs.KEY_MATERIAL) {
                variant = Max13aPrefs.material(context)
            }
            if (changed == Max13aPrefs.KEY_MATERIAL_INTENSITY) {
                intensity = Max13aPrefs.intensity(context)
            }
        }
        val sp = Max13aPrefs.prefs(context)
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return Triple(variant, intensity) { nextVariant, nextIntensity ->
        variant = nextVariant
        intensity = nextIntensity.coerceIn(0, 100)
        Max13aPrefs.setMaterial(context, nextVariant)
        Max13aPrefs.setIntensity(context, nextIntensity)
    }
}
