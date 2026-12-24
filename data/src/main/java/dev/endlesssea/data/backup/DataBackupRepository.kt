package dev.endlesssea.data.backup

import androidx.room.withTransaction
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.data.db.GenreEntity
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.data.db.ProfileEntity
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.data.db.SearchHistoryEntity
import dev.endlesssea.data.db.SkipButtonEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupExportOptions(
    val includeRepos: Boolean = true,
    val includeExtensions: Boolean = true,
    val includeSkipButtons: Boolean = true,
    val includePreferences: Boolean = true,
    val extensionSettings: Map<String, Map<String, String>> = emptyMap(),
    /**
     * §backup-3-magasins (ES-010) : entités profils lues dans Room.
     * Les empreintes PIN ne sont écrites que dans un export chiffré
     * (voir [BackupSecretPolicy]) ; en clair elles sont omises.
     */
    val includeProfiles: Boolean = true,
    /**
     * §backup-3-magasins (ES-010) : entrées brutes du DataStore thème
     * (clé DataStore -> valeur typée), fournies par le module app qui seul
     * connaît ThemeDataStore. Vide = section absente (ancien comportement).
     */
    val themeEntries: Map<String, Any?> = emptyMap(),
)

data class BackupPreview(
    val version: Int,
    val exportedAtMs: Long,
    val mediaCount: Int,
    val episodeCount: Int,
    val libraryCount: Int,
    val historyCount: Int,
    val genreCount: Int,
    val repoCount: Int,
    val extensionCount: Int,
    val trackerLinkCount: Int,
    val searchHistoryCount: Int,
    val skipButtonCount: Int,
    val prefsCount: Int,
    val sourceLinesOnly: Int = 0,
    val extensionSettingsCount: Int = 0,
    val encrypted: Boolean = false,
    /** §backup-3-magasins : profils présents dans la sauvegarde (0 = section absente/ancienne). */
    val profileCount: Int = 0,
    /** §backup-3-magasins : entrées DataStore thème présentes (0 = section absente/ancienne). */
    val themeEntryCount: Int = 0,
    /**
     * Noms (jamais les valeurs) des clés secrètes exclues d'un export en
     * clair, tels qu'inscrits dans la sauvegarde. Sert d'avertissement UI.
     */
    val secretsExcluded: List<String> = emptyList(),
    /**
     * §sans-manga : entrées de lecture ignorées à l'import (comptées,
     * jamais importées). 0 pour une sauvegarde EndlessSea normale.
     */
    val mangaIgnoredCount: Int = 0,
) {
    val totalRecords: Int
        get() = libraryCount + historyCount + repoCount + extensionCount +
            trackerLinkCount + genreCount + searchHistoryCount + skipButtonCount + sourceLinesOnly + extensionSettingsCount +
            profileCount + themeEntryCount
}

/**
 * §backup-secrets (ES-012) — politique d'exclusion des secrets.
 *
 * Un export **en clair** (auto-backup rotatif miroité dans Documents,
 * export manuel sans mot de passe) ne contient aucun secret : clés API,
 * jetons, identifiants clients des trackers, empreintes de verrouillage.
 * Un export **chiffré** par mot de passe les contient, pour qu'une
 * restauration sur installation neuve soit complète ; c'est l'option
 * « complète » à recommander dans l'UI.
 *
 * Même règle pour les profils : l'empreinte PBKDF2 du PIN (et son sel)
 * n'est écrite que dans un export chiffré. En clair, le profil est
 * restauré sans PIN plutôt que d'exposer une empreinte attaquable
 * hors-ligne dans un fichier lisible par d'autres applications.
 *
 * Logique pure (aucune dépendance Android) : testée unitairement.
 */
object BackupSecretPolicy {

    /** Clés SharedPreferences secrètes connues (inventaire AppPrefs/extra/net). */
    private val exactSecretKeys = setOf(
        "app_lock_hash",
        "anime_schedule_token",
        "jimaku_key",
        "wyzie_api_key",
        "os_v1_api_key",
        "subdl_api_key",
        "subsource_api_key",
        "betaseries_api_key",
        "sub_translate_api_key",
        "jellyfin_key",
    )

    fun isSecretPrefKey(key: String): Boolean {
        if (key in exactSecretKeys) return true
        // Identifiants clients OAuth des trackers : tracker_client_<service>.
        if (key.startsWith("tracker_client_")) return true
        // Filet pour les clés futures du même magasin : un suffixe qui
        // désigne sans ambiguïté un secret. Aucune clé 2.0.29 non secrète
        // ne se termine ainsi (vérifié sur l'inventaire des getters).
        // `_vault` / `_hash` ajoutés à l'intégration tranches 5-6 : un
        // futur `webdav_password_vault` ou une empreinte de verrouillage
        // entrée dans ce magasin ne doit pas partir en clair (audit F).
        // Aucune clé non secrète actuelle ne se termine ainsi.
        return key.endsWith("_api_key") || key.endsWith("_token") ||
            key.endsWith("_secret") || key.endsWith("_password") ||
            key.endsWith("_vault") || key.endsWith("_hash")
    }

    /** Retire les secrets d'une map de préférences ; retourne aussi leurs noms. */
    fun stripSecretPrefs(prefs: Map<String, Any?>): Pair<Map<String, Any?>, List<String>> {
        val excluded = prefs.keys.filter(::isSecretPrefKey).sorted()
        if (excluded.isEmpty()) return prefs to emptyList()
        return prefs.filterKeys { !isSecretPrefKey(it) } to excluded
    }

    /** Même filtrage, clé par clé, dans les réglages d'extensions. */
    fun stripSecretExtensionSettings(
        settings: Map<String, Map<String, String>>,
    ): Pair<Map<String, Map<String, String>>, List<String>> {
        val excluded = sortedSetOf<String>()
        val cleaned = settings.mapValues { (pkg, entries) ->
            entries.filterKeys { key ->
                val secret = isSecretPrefKey(key)
                if (secret) excluded += "$pkg/$key"
                !secret
            }
        }.filterValues { it.isNotEmpty() }
        return cleaned to excluded.toList()
    }

    /** Profil sans empreinte PIN, pour un export en clair. */
    fun stripProfilePin(profile: ProfileEntity): ProfileEntity =
        if (profile.pinHash == null && profile.pinSalt == null) profile
        else profile.copy(pinHash = null, pinSalt = null)
}

/**
 * §backup-validation (ES-011) — validation de type à l'import.
 *
 * Avant ce garde-fou, toute clé/type était accepté : une sauvegarde
 * artisanale ou corrompue pouvait écrire par exemple `theme_mode` en
 * chaîne, et le premier `getInt` au démarrage levait ClassCastException.
 * Ici, une valeur dont le type ne correspond pas au type attendu de la
 * clé fait **rejeter toute la sauvegarde avant la moindre écriture**
 * (validation transactionnelle dans parseJsonBundle, partagée par
 * l'aperçu et la restauration).
 *
 * Élargissements numériques sûrs acceptés (anciennes sauvegardes) :
 * int -> long/float, long dans les bornes Int -> int. Booléen, chaîne
 * et ensemble de chaînes sont stricts. Une clé inconnue (future ou
 * d'une autre version) est acceptée si sa valeur est d'un type
 * SharedPreferences valide : elle ne peut pas casser un getter connu.
 *
 * Le registre ci-dessous est l'inventaire des getters de
 * AppPrefs/PlayerExtraPrefs/NetworkDownloadPrefs (2.0.29) ; toute
 * nouvelle préférence doit y être ajoutée avec son type.
 */
object BackupPrefTypeValidator {

    /** Type attendu d'une clé, ou null si la clé est inconnue. */
    fun expectedType(key: String): String? = when {
        key in boolKeys -> "bool"
        key in intKeys -> "int"
        key in longKeys -> "long"
        key in floatKeys -> "float"
        key in setKeys -> "set"
        key in stringKeys -> "str"
        // Clés dynamiques connues, toutes des chaînes (JSON ou identifiant).
        key.startsWith("tracker_client_") -> "str"
        key.startsWith("section_skin_") -> "str"
        key.startsWith("lib_cat_items_") -> "str"
        key.startsWith("home_section_prefs_") -> "str" // accueil par profil (tranche 5)
        key.startsWith("bookmarks_") -> "str"
        else -> null
    }

    /**
     * Valide et normalise une map décodée. Lève IllegalArgumentException
     * (message destiné à l'utilisateur) au premier type invalide.
     */
    fun validatePrefs(prefs: Map<String, Any?>): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        for ((key, value) in prefs) {
            require(key.isNotBlank()) { "Sauvegarde invalide : clé de préférence vide" }
            out[key] = validateValue(key, value, expectedType(key))
        }
        return out
    }

    /** Même validation pour les entrées du DataStore thème (clés connues). */
    fun validateThemeEntries(entries: Map<String, Any?>): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        for ((key, value) in entries) {
            val expected = themeEntryTypes[key]
                ?: throw IllegalArgumentException("Sauvegarde invalide : entrée thème inconnue « $key »")
            out[key] = validateValue(key, value, expected)
        }
        return out
    }

    /** Types des clés du DataStore thème (ThemeDataStore, module app). */
    val themeEntryTypes: Map<String, String> = mapOf(
        "theme_mode" to "int",
        "preferred_dark_mode" to "int",
        "dynamic_color" to "bool",
        "accent_key" to "str",
        "custom_accent_argb" to "long",
        "palette_id" to "str",
        "palette_style" to "str",
        "contrast_level" to "str",
        "ui_brightness" to "int",
        "text_outline" to "bool",
        "font_id" to "str",
        "custom_themes_json" to "str",
        "imported_theme_json" to "str",
        "poster_color_intensity" to "float",
    )

    private fun validateValue(key: String, value: Any?, expected: String?): Any {
        fun invalid(): Nothing = throw IllegalArgumentException(
            "Sauvegarde invalide : type incorrect pour « $key »" +
                (expected?.let { " (attendu : $it)" } ?: ""),
        )
        if (value == null) invalid()
        return when (expected) {
            "bool" -> value as? Boolean ?: invalid()
            "str" -> value as? String ?: invalid()
            "set" -> {
                val set = value as? Set<*> ?: invalid()
                if (set.all { it is String }) set.filterIsInstance<String>().toSet() else invalid()
            }
            "int" -> when (value) {
                is Int -> value
                is Long -> if (value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) value.toInt() else invalid()
                else -> invalid()
            }
            "long" -> when (value) {
                is Long -> value
                is Int -> value.toLong()
                else -> invalid()
            }
            "float" -> when (value) {
                is Float -> if (value.isFinite()) value else invalid()
                is Double -> if (value.isFinite()) value.toFloat() else invalid()
                is Int -> value.toFloat()
                is Long -> value.toFloat()
                else -> invalid()
            }
            // Clé inconnue : seuls les types SharedPreferences valides passent.
            null -> when (value) {
                is Boolean, is String, is Int, is Long -> value
                is Float -> if (value.isFinite()) value else invalid()
                is Double -> if (value.isFinite()) value.toFloat() else invalid()
                is Set<*> ->
                    if (value.all { it is String }) value.filterIsInstance<String>().toSet() else invalid()
                else -> invalid()
            }
            else -> invalid()
        }
    }

    /**
     * §backup-3-magasins : le profil actif restauré doit exister, sinon
     * les données cloisonnées deviennent inaccessibles. Retombe sur le
     * profil par défaut. Logique pure.
     */
    fun resolveActiveProfileId(requested: String?, knownProfileIds: Set<String>): String =
        if (!requested.isNullOrBlank() && requested in knownProfileIds) requested
        else ProfileEntity.DEFAULT_ID

    private val boolKeys: Set<String> = setOf(
        "accent_glass_link", "airing_notifications", "allow_mobile_data", "ambient_battery_saver",
        "ambient_enabled", "anime4k_4k", "ask_server_before_play", "astra_auto_exp_limit_input",
        "audio_drc", "audio_pitch_correction", "audio_spatial", "auto_frame_rate",
        "auto_local_backup", "auto_resume", "auto_skip_markers", "auto_translate_descriptions",
        "bar_wide", "battery_optimization", "block_capture", "bloom_enabled",
        "boost_sdr_to_hdr", "captcha_auto_open", "card_animation", "danmaku_enabled",
        "dl_auto_background", "dl_auto_delete_watched", "dl_data_saver", "dl_require_battery_not_low", "dl_require_charging",
        "dl_require_storage_not_low", "dl_schedule_enabled", "dl_strict_offline", "dolby_vision_direct", "enable_animation",
        "enable_hdr_toys", "eq_enabled", "ext_auto_update", "extension_repo_seeded",
        "first_run_done", "floating_bar", "floating_debug_overlay", "flow_enabled",
        "follow_cover_theme", "gesture_pinch_zoom", "gesture_swap_vb", "glass_bg_follow_banner",
        "glass_enabled", "gpu_effects_blocked", "gpu_next", "grain_enabled",
        "hdr_compute_peak", "hdr_screen_output", "hide_floating_bar", "hide_nsfw_catalog",
        "immersive_mode", "include_ai_subtitles", "inverse_tone_mapping", "keep_video_frame_between_files",
        "liquid_glass_in_hdr", "local_in_history", "mediacodec_embed", "merge_local_library",
        "nav_doors_v41", "nav_doors_v42", "pip_enabled", "play_confirm", "player14_dock_compact", "player14_poster_color",
        "player_essential_v1", "player_hud_compact", "player_hud_defaults_v2", "player_persistent_hud",
        "player_progress_round", "player_stats", "player3_secondary_sub_bottom",
        "player3_tools_pos_set", "prefer_direct_download", "private_playback",
        "record_history", "resume_prompt", "search_results_only", "seek_hide_thumb",
        "settings_essential_mode", "show_hidden_files", "show_lyrics_overlay", "show_nsfw",
        "show_row_source_icons", "skip_auto_credits", "skip_auto_intro", "skip_auto_preview",
        "skip_auto_recap", "skip_provider_aniskip", "skip_provider_introdb", "skip_provider_theintrodb",
        "skip_show_button", "statistics_tab_migrated", "storage_prompt_dismissed", "text_outline",
        "thermal_guard", "tone_pad_enabled", "tone_pad_focused", "torrent_dht",
        "torrent_mobile_data", "torrent_pex", "tracker_auto_mark", "tracker_enrich_tmdb",
        "translucent_nav", "try_hw_dec", "update_auto_check", "use_poster_color",
        "use_vulkan", "use_yuv420p", "wifi_only", "wifi_prefetch",
    )

    private val intKeys: Set<String> = setOf(
        "bar_lift", "bar_margin", "bg_blur", "bg_dim",
        "border_strength", "card_gap", "deband_grain", "deband_iterations",
        "deband_range", "deband_threshold", "dl_auto_clean_days", "dl_min_battery",
        "dl_pre_next_count", "dl_sched_end_h", "dl_sched_start_h", "dl_speed_limit_kb",
        "flow_quality", "flow_target_fps", "glass_overlay", "glass_scrim",
        "gpu_effects_blocked_build", "liquid_glass", "mega_skip_sec", "net_proxy_port",
        "parts", "player_audio_boost", "player_audio_delay_ms", "player_framing_mode",
        "player_hud_autohide_sec", "player_progress_thickness", "player3_still_watching",
        "player3_watched_threshold", "player_screen_brightness", "player_sub_delay_ms",
        "seek_buffer", "seek_thumb", "skip_countdown", "skip_sec",
        "sub_bg_alpha", "sub_bottom", "sub_text_color", "target_peak",
        "tasks", "tasks_per_source", "theme_mode", "ui_brightness",
        "upscale_target",
    )

    private val longKeys: Set<String> = setOf(
        "player3_secondary_sub_delay_ms",
    )

    private val floatKeys: Set<String> = setOf(
        "ambient_blur", "ambient_intensity", "ambient_saturation", "ambient_spread",
        "astra_auto_exp_anchor", "astra_auto_exp_limit_neg", "astra_auto_exp_limit_pos", "astra_contrast_ratio",
        "astra_exposure_value", "astra_ref_white", "astra_shadow_weight", "bar_scale",
        "card_scale", "cf_brightness", "cf_contrast", "cf_gamma",
        "cf_hue", "cf_saturation", "cf_sharpness", "cf_temp",
        "danmaku_opacity", "fx_bloom", "fx_scanlines", "fx_vignette",
        "logo_scale", "mpv_sharpen", "player14_poster_intensity", "player_hud_opacity", "speed",
        "sub_scale", "tone_pad_x", "tone_pad_y", "vf_bright",
        "vf_contrast", "vf_gamma", "vf_hue", "vf_sat",
        "vf_sharp", "vf_temp", "video_scale", "video_sharpen",
    )

    private val setKeys: Set<String> = setOf(
        "bar_tabs", "captcha_muted_hosts", "hidden_catalog_sources", "hidden_player_buttons",
    )

    private val stringKeys: Set<String> = setOf(
        "accent", "active_profile_id", "ambient_profile", "ambient_style",
        "anime4k_mode", "anime4k_tier", "anime_schedule_token", "app_lock_hash",
        "app_logo", "ass_override_mode", "audio_visualizer", "audiobookshelf_url",
        "autoeq_custom_raw", "autoeq_id", "backup_tree_uri", "betaseries_api_key",
        "bg_image_uri", "bookmarks_$mediaId", "card_spec_json", "card_style",
        "carousel_style", "color_filter_preset", "custom_script_buttons", "custom_shader_source",
        "custom_sub_font_dir", "debanding", "default_tracker_service", "dl_power_profile",
        "dns_custom_url", "dns_mode", "dovi_profile7", "download_priority_criteria",
        "eq_bands_csv", "eq_preset", "es_p6_library", "es_p6_profiles",
        "ext_languages", "extension_repos",
        "flow_compute_api", "flow_tscale", "font_id", "for_you_place",
        "gamut_mapping_mode", "gesture_dt_center", "gesture_dt_left", "gesture_dt_right",
        "gesture_longpress", "glass_variant", "hdr_last_selected_mode", "hdr_screen_mode",
        "hdr_toys_gamut_mapping", "hdr_toys_tone_mapping", "history_card_style", "home_section_prefs",
        "input_conf_extra", "jellyfin_key", "jellyfin_url", "jimaku_key",
        "language_priority", "lib_categories", "local_file_meta", "local_folder_view",
        "local_poster_shape", "local_video_dirs", "logo_tint", "metadata_language",
        "nav_bar_style", "nav_label_mode", "navidrome_url", "net_proxy_host",
        "net_proxy_type", "net_proxy_user", "net_shares_json", "net_user_agent",
        "os_v1_api_key", "palette", "playback_engine", "playback_memory",
        "playback_priority_criteria", "playback_quality", "player_conf_extra", "player_mega_side",
        "player_orientation", "player_profile", "player_progress_pos", "player_theme",
        "player3_gesture_preset", "player3_theme_override",
        "player_theme_before_essential", "player_tool_order", "player_tools_pos", "post_fx_mode",
        "poster_shape", "pref_audio_lang", "requested_decoder", "screenshot_format",
        "search_excluded", "search_result_order", "season_poster_shape", "seerr_url",
        "server_order", "server_ranks", "shader_chain", "shader_preset",
        "source_priority", "start_tab", "storage_history", "storage_uri",
        "style_interface", "sub_translate_api_key", "sub_translate_provider", "subdl_api_key",
        "subsource_api_key", "syncplay_server", "tab_order", "tone_mapping",
        "torrserver_url", "tracker_client_", "ui_language", "upscale_level",
        "vf_preset", "vf_presets", "video_enhance", "video_render",
        "vulkan_frame_import", "wyzie_api_key",
    )
}

/**
 * Sérialisation JSON des sections préférences / réglages d'extensions /
 * profils. Logique pure (org.json seulement) : testée sans Android.
 */
internal object BackupJsonCodec {

    internal fun encodePrefs(prefs: Map<String, Any?>): JSONObject {
        val out = JSONObject()
        prefs.forEach { (k, v) ->
            val wrapped = when (v) {
                is Boolean -> JSONObject().put("t", "bool").put("v", v)
                is Int -> JSONObject().put("t", "int").put("v", v)
                is Long -> JSONObject().put("t", "long").put("v", v)
                is Float -> JSONObject().put("t", "float").put("v", v.toDouble())
                is Double -> JSONObject().put("t", "float").put("v", v)
                is String -> JSONObject().put("t", "str").put("v", v)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.filterIsInstance<String>()))
                else -> null
            }
            if (wrapped != null) out.put(k, wrapped)
        }
        return out
    }

    /**
     * Décodage **strict** (§backup-validation) : le format typé
     * `{"t":…,"v":…}` écrit par [encodePrefs] doit correspondre
     * exactement au type annoncé, et le format historique non typé
     * (sauvegardes anciennes/artisanales) n'accepte que des scalaires
     * SharedPreferences valides. Tout le reste lève
     * [IllegalArgumentException] avant la moindre écriture, au lieu
     * d'être silencieusement converti (`optBoolean` sur une chaîne
     * donnait `false`) ou déposé avec un type qui casserait un getter.
     */
    internal fun decodePrefs(obj: JSONObject?): Map<String, Any?> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = decodePrefValue(k, obj.opt(k))
        }
        return out
    }

    private fun decodePrefValue(key: String, raw: Any?): Any {
        fun invalid(): Nothing =
            throw IllegalArgumentException("Sauvegarde invalide : type incorrect pour « $key »")
        return when (raw) {
            is JSONObject -> {
                if (!raw.has("t") || !raw.has("v")) invalid()
                val v = raw.opt("v")
                when (raw.opt("t")) {
                    "bool" -> v as? Boolean ?: invalid()
                    "int" -> when (v) {
                        is Int -> v
                        is Long -> if (v in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) v.toInt() else invalid()
                        else -> invalid()
                    }
                    "long" -> when (v) {
                        is Long -> v
                        is Int -> v.toLong()
                        else -> invalid()
                    }
                    "float" -> when (v) {
                        is Double -> if (v.isFinite()) v.toFloat() else invalid()
                        is Int -> v.toFloat()
                        is Long -> v.toFloat()
                        else -> invalid()
                    }
                    "str" -> v as? String ?: invalid()
                    "set" -> decodeStringSet(key, v)
                    else -> invalid()
                }
            }
            is Boolean, is Int, is Long, is String -> raw
            is Double -> if (raw.isFinite()) raw.toFloat() else invalid()
            is JSONArray -> decodeStringSet(key, raw)
            else -> invalid()
        }
    }

    private fun decodeStringSet(key: String, raw: Any?): Set<String> {
        val arr = raw as? JSONArray
            ?: throw IllegalArgumentException("Sauvegarde invalide : type incorrect pour « $key »")
        return (0 until arr.length()).map { i ->
            arr.opt(i) as? String
                ?: throw IllegalArgumentException("Sauvegarde invalide : type incorrect pour « $key »")
        }.toSet()
    }

    internal fun encodeExtensionSettings(settings: Map<String, Map<String, String>>): JSONObject {
        val out = JSONObject()
        settings.forEach { (pkg, entries) ->
            val obj = JSONObject()
            entries.forEach { (k, v) -> obj.put(k, v) }
            if (obj.length() > 0) out.put(pkg, obj)
        }
        return out
    }

    /**
     * Décodage strict : chaque réglage d'extension est une chaîne
     * (format d'export). Un nombre/objet à la place rejette la
     * sauvegarde au lieu d'être converti en texte en silence.
     */
    internal fun decodeExtensionSettings(obj: JSONObject?): Map<String, Map<String, String>> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, Map<String, String>>()
        val pkgKeys = obj.keys()
        while (pkgKeys.hasNext()) {
            val pkg = pkgKeys.next()
            val entryObj = obj.opt(pkg) as? JSONObject
                ?: throw IllegalArgumentException("Sauvegarde invalide : réglages d'extension illisibles pour « $pkg »")
            val map = linkedMapOf<String, String>()
            val entryKeys = entryObj.keys()
            while (entryKeys.hasNext()) {
                val k = entryKeys.next()
                map[k] = entryObj.opt(k) as? String
                    ?: throw IllegalArgumentException("Sauvegarde invalide : type incorrect pour « $pkg/$k »")
            }
            if (map.isNotEmpty()) out[pkg] = map
        }
        return out
    }

    // ------------------------------------------------ §backup-3-magasins : profils

    internal fun profileToJson(e: ProfileEntity) = JSONObject().apply {
        put("id", e.id)
        put("name", e.name)
        // JSONObject.put(String, Object?) retire la clé si null :
        // avatarUri/accentColor/pin* absents = null à la relecture.
        put("avatarUri", e.avatarUri)
        put("accentColor", e.accentColor)
        put("pinHash", e.pinHash)
        put("pinSalt", e.pinSalt)
        put("nsfwAllowed", e.nsfwAllowed)
        put("createdAt", e.createdAt)
        put("position", e.position)
    }

    /**
     * Lecture **stricte** des profils : un champ du mauvais type rejette
     * toute la sauvegarde (avant écriture) plutôt que de créer un profil
     * à moitié valide. Doublons d'id : rejetés aussi.
     */
    internal fun parseProfiles(root: JSONObject): List<ProfileEntity> {
        val arr = root.optJSONArray("profiles") ?: return emptyList()
        val profiles = (0 until arr.length()).map { i ->
            val o = arr.opt(i) as? JSONObject
                ?: throw IllegalArgumentException("Sauvegarde invalide : profil illisible")
            jsonToProfile(o)
        }
        require(profiles.distinctBy { it.id }.size == profiles.size) {
            "Sauvegarde invalide : profils en double"
        }
        return profiles
    }

    private fun jsonToProfile(o: JSONObject): ProfileEntity {
        fun invalid(field: String): Nothing =
            throw IllegalArgumentException("Sauvegarde invalide : type incorrect pour le champ profil « $field »")
        fun reqString(field: String): String =
            (o.opt(field) as? String)?.takeIf { it.isNotBlank() } ?: invalid(field)
        fun optString(field: String): String? = when (val v = o.opt(field)) {
            null, JSONObject.NULL -> null
            is String -> v.takeIf { it.isNotEmpty() }
            else -> invalid(field)
        }
        fun optLong(field: String): Long? = when (val v = o.opt(field)) {
            null, JSONObject.NULL -> null
            is Int -> v.toLong()
            is Long -> v
            else -> invalid(field)
        }
        val pinHash = optString("pinHash")
        val pinSalt = optString("pinSalt")
        // Une empreinte sans sel (ou l'inverse) est inexploitable :
        // mieux vaut rejeter que restaurer un PIN impossible à vérifier.
        require((pinHash == null) == (pinSalt == null)) {
            "Sauvegarde invalide : empreinte PIN de profil incomplète"
        }
        return ProfileEntity(
            id = reqString("id"),
            name = reqString("name"),
            avatarUri = optString("avatarUri"),
            accentColor = optLong("accentColor"),
            pinHash = pinHash,
            pinSalt = pinSalt,
            nsfwAllowed = when (val v = o.opt("nsfwAllowed")) {
                null, JSONObject.NULL -> false
                is Boolean -> v
                else -> invalid("nsfwAllowed")
            },
            createdAt = optLong("createdAt") ?: 0L,
            position = when (val v = o.opt("position")) {
                null, JSONObject.NULL -> 0
                is Int -> v
                is Long -> if (v in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) v.toInt()
                    else invalid("position")
                else -> invalid("position")
            },
        )
    }
}

class DataBackupRepository(
    private val db: EsDatabase,
) {

    companion object {
        /**
         * v3 (§backup-3-magasins) : ajoute `profiles`, `themeDataStore`
         * et `secretsExcluded`. Les sauvegardes v1/v2 (2.0.29) restent
         * importables : sections absentes = aucun changement pour ces
         * magasins. Une version supérieure inconnue est rejetée sans effet.
         */
        const val CURRENT_VERSION = 3
        const val FORMAT_TAG = "endless_sea_backup"
        const val MAX_BACKUP_BYTES = 20L * 1024L * 1024L
    }

    suspend fun exportJson(
        portablePrefs: Map<String, Any?> = emptyMap(),
        options: BackupExportOptions = BackupExportOptions(),
        password: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val media = db.mediaDao().all()
        val episodes = db.episodeDao().all()
        val library = db.libraryDao().allEverywhere()
        val history = db.watchHistoryDao().allEverywhere()
        val genres = db.genreDao().all()
        val repos = if (options.includeRepos) db.repoDao().all() else emptyList()
        val extensions = if (options.includeExtensions) db.extensionDao().all() else emptyList()
        val trackerLinks = db.trackerDao().allLinks()
        val searchHistory = db.searchHistoryDao().allEverywhere()
        val skipButtons = if (options.includeSkipButtons) db.skipDao().allButtons() else emptyList()
        val profiles = if (options.includeProfiles) db.profileDao().all() else emptyList()

        // §backup-secrets (ES-012) : en clair, aucun secret ne sort, même
        // si l'appelant a fourni les préférences complètes. Le filtrage
        // est ici, au point unique d'écriture, pas chez chaque appelant.
        val pwd = password?.trim()?.takeIf { it.isNotEmpty() }
        val encrypted = pwd != null
        val (safePrefs, excludedPrefKeys) =
            if (encrypted) portablePrefs to emptyList()
            else BackupSecretPolicy.stripSecretPrefs(portablePrefs)
        val (safeExtSettings, excludedExtKeys) =
            if (encrypted) options.extensionSettings to emptyList()
            else BackupSecretPolicy.stripSecretExtensionSettings(options.extensionSettings)
        val safeProfiles =
            if (encrypted) profiles else profiles.map(BackupSecretPolicy::stripProfilePin)
        val pinOmitted = !encrypted && profiles.any { it.pinHash != null }
        val secretsExcluded = (excludedPrefKeys + excludedExtKeys +
            if (pinOmitted) listOf("profiles/pin") else emptyList()).sorted()

        val root = JSONObject().apply {
            put("format", FORMAT_TAG)
            put("version", CURRENT_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("media", JSONArray(media.map(::mediaToJson)))
            put("episodes", JSONArray(episodes.map(::episodeToJson)))
            put("library", JSONArray(library.map(::libraryToJson)))
            put("watchHistory", JSONArray(history.map(::historyToJson)))
            put("genres", JSONArray(genres.map(::genreToJson)))
            put("repos", JSONArray(repos.map(::repoToJson)))
            put("extensions", JSONArray(extensions.map(::extensionToJson)))
            if (options.includeExtensions && safeExtSettings.isNotEmpty()) {
                put("extensionSettings", BackupJsonCodec.encodeExtensionSettings(safeExtSettings))
            }
            put("trackerLinks", JSONArray(trackerLinks.map(::trackerLinkToJson)))
            put("searchHistory", JSONArray(searchHistory.map(::searchToJson)))
            put("skipButtons", JSONArray(skipButtons.map(::skipButtonToJson)))
            put("preferences", if (options.includePreferences) BackupJsonCodec.encodePrefs(safePrefs) else JSONObject())
            if (options.includeProfiles) {
                put("profiles", JSONArray(safeProfiles.map(BackupJsonCodec::profileToJson)))
            }
            if (options.includePreferences && options.themeEntries.isNotEmpty()) {
                // Validation aussi à l'export : ne jamais écrire une
                // entrée thème que notre propre import rejetterait.
                put("themeDataStore", BackupJsonCodec.encodePrefs(
                    BackupPrefTypeValidator.validateThemeEntries(options.themeEntries),
                ))
            }
            if (secretsExcluded.isNotEmpty()) {
                put("secretsExcluded", JSONArray(secretsExcluded))
            }
        }
        val plain = root.toString(2)
        if (pwd != null) PortableBackupCrypto.encryptJson(plain, pwd) else plain
    }

    fun inspectBackup(rawInput: String, password: String? = null): Result<BackupPreview> = runCatching {
        val trimmed = rawInput.trim()
        require(trimmed.isNotEmpty()) { "Fichier vide" }
        require(trimmed.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Sauvegarde trop volumineuse (> 20 Mio)"
        }
        if (trimmed.startsWith("{")) {
            val wasEncrypted = PortableBackupCrypto.isEncryptedEnvelope(trimmed)
            val resolvedJson = if (wasEncrypted) {
                PortableBackupCrypto.decryptJson(trimmed, password)
            } else {
                trimmed
            }
            val root = JSONObject(resolvedJson)
            val parsed = parseJsonBundle(root)
            parsed.preview.copy(encrypted = wasEncrypted)
        } else {
            val urls = parsePlainRepoLines(trimmed)
            require(urls.isNotEmpty()) { "Aucune sauvegarde JSON ni adresse source valide trouvée" }
            BackupPreview(
                version = 1,
                exportedAtMs = 0L,
                mediaCount = 0,
                episodeCount = 0,
                libraryCount = 0,
                historyCount = 0,
                genreCount = 0,
                repoCount = urls.size,
                extensionCount = 0,
                trackerLinkCount = 0,
                searchHistoryCount = 0,
                skipButtonCount = 0,
                prefsCount = 0,
                sourceLinesOnly = urls.size,
            )
        }
    }

    suspend fun restore(
        rawInput: String,
        merge: Boolean,
        password: String? = null,
        onRestoreExtensionSettings: (settings: Map<String, Map<String, String>>, merge: Boolean) -> Unit = { _, _ -> },
        /**
         * [allowSecrets] n'est vrai que si la sauvegarde était chiffrée :
         * un fichier en clair ne doit jamais pouvoir déposer un secret
         * (clé API, jeton) dans les préférences, même artisanalement.
         */
        onRestorePrefs: (values: Map<String, Any?>, merge: Boolean, allowSecrets: Boolean) -> Unit = { _, _, _ -> },
        /** Entrées DataStore thème validées ; section absente = pas d'appel. */
        onRestoreThemeEntries: (entries: Map<String, Any?>, merge: Boolean) -> Unit = { _, _ -> },
    ): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawInput.trim()
            require(trimmed.isNotEmpty()) { "Fichier vide" }
            require(trimmed.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                "Sauvegarde trop volumineuse (> 20 Mio)"
            }
            if (!trimmed.startsWith("{")) {
                val urls = parsePlainRepoLines(trimmed)
                require(urls.isNotEmpty()) { "Aucune sauvegarde JSON ni adresse source valide trouvée" }
                val entities = urls.map { url ->
                    RepoEntity(
                        url = url,
                        name = url.substringAfter("://").substringBefore('/').ifBlank { url },
                        enabled = true,
                    )
                }
                db.withTransaction {
                    if (!merge) db.repoDao().deleteAll()
                    db.repoDao().upsertAll(entities)
                }
                return@runCatching BackupPreview(
                    version = 1,
                    exportedAtMs = 0L,
                    mediaCount = 0,
                    episodeCount = 0,
                    libraryCount = 0,
                    historyCount = 0,
                    genreCount = 0,
                    repoCount = entities.size,
                    extensionCount = 0,
                    trackerLinkCount = 0,
                    searchHistoryCount = 0,
                    skipButtonCount = 0,
                    prefsCount = 0,
                    sourceLinesOnly = entities.size,
                )
            }

            val wasEncrypted = PortableBackupCrypto.isEncryptedEnvelope(trimmed)
            val resolvedJson = if (wasEncrypted) {
                PortableBackupCrypto.decryptJson(trimmed, password)
            } else {
                trimmed
            }
            val root = JSONObject(resolvedJson)
            // §backup-validation : tout est validé ici, avant la moindre
            // écriture (Room, préférences, thème). Un type invalide
            // rejette la sauvegarde entière sans effet.
            val bundle = parseJsonBundle(root)
            var knownProfileIds: Set<String> = emptySet()

            db.withTransaction {
                if (!merge) {
                    db.episodeDao().deleteAll()
                    db.mediaDao().deleteAll()
                    db.libraryDao().deleteEverywhere()
                    db.watchHistoryDao().deleteEverywhere()
                    db.genreDao().deleteAll()
                    db.repoDao().deleteAll()
                    db.extensionDao().deleteAll()
                    db.trackerDao().deleteAllLinks()
                    db.searchHistoryDao().clearEverywhere()
                    db.skipDao().deleteAllButtons()

                    if (bundle.media.isNotEmpty()) {
                        db.mediaDao().upsertAll(bundle.media)
                    }
                    if (bundle.episodes.isNotEmpty()) {
                        val knownMediaIds = db.mediaDao().all().mapTo(hashSetOf()) { it.id }
                        val validEpisodes = bundle.episodes.filter { it.mediaId in knownMediaIds }
                        if (validEpisodes.isNotEmpty()) db.episodeDao().upsertAll(validEpisodes)
                    }
                    if (bundle.library.isNotEmpty()) db.libraryDao().upsertAll(bundle.library)
                    if (bundle.watchHistory.isNotEmpty()) db.watchHistoryDao().upsertAll(bundle.watchHistory)
                    if (bundle.trackerLinks.isNotEmpty()) db.trackerDao().upsertLinks(bundle.trackerLinks)
                } else {
                    val plan = CrossSourceBackupMerger.plan(
                        existingMedia = db.mediaDao().all(),
                        existingLibrary = db.libraryDao().allEverywhere(),
                        existingHistory = db.watchHistoryDao().allEverywhere(),
                        existingLinks = db.trackerDao().allLinks(),
                        incomingMedia = bundle.media,
                        incomingEpisodes = bundle.episodes,
                        incomingLibrary = bundle.library,
                        incomingHistory = bundle.watchHistory,
                        incomingLinks = bundle.trackerLinks,
                    )
                    if (plan.mergedMedia.isNotEmpty()) {
                        db.mediaDao().upsertAll(plan.mergedMedia)
                    }
                    if (plan.mergedEpisodes.isNotEmpty()) {
                        val knownMediaIds = db.mediaDao().all().mapTo(hashSetOf()) { it.id }
                        val validEpisodes = plan.mergedEpisodes.filter { it.mediaId in knownMediaIds }
                        if (validEpisodes.isNotEmpty()) db.episodeDao().upsertAll(validEpisodes)
                    }
                    if (plan.mergedLibrary.isNotEmpty()) {
                        db.libraryDao().upsertAll(plan.mergedLibrary)
                    }
                    if (plan.mergedHistory.isNotEmpty()) {
                        db.watchHistoryDao().upsertAll(plan.mergedHistory)
                    }
                    if (plan.mergedTrackerLinks.isNotEmpty()) {
                        db.trackerDao().upsertLinks(plan.mergedTrackerLinks)
                    }
                }

                if (bundle.genres.isNotEmpty()) {
                    val normalizedGenres = if (merge) {
                        val existingNames = db.genreDao().all().map { it.name.lowercase() }.toSet()
                        bundle.genres.filter { it.name.lowercase() !in existingNames }.map { it.copy(id = 0L) }
                    } else {
                        bundle.genres
                    }
                    if (normalizedGenres.isNotEmpty()) db.genreDao().upsertAll(normalizedGenres)
                } else if (!merge) {
                    db.genreDao().insertAll(EsDatabase.SEED_GENRES)
                }

                if (bundle.repos.isNotEmpty()) {
                    db.repoDao().upsertAll(bundle.repos)
                }

                if (bundle.extensions.isNotEmpty()) {
                    db.extensionDao().upsertAll(bundle.extensions)
                }

                if (bundle.searchHistory.isNotEmpty()) {
                    db.searchHistoryDao().upsertAll(bundle.searchHistory)
                }

                if (bundle.skipButtons.isNotEmpty()) {
                    val buttons = if (merge) {
                        val existingLabels = db.skipDao().allButtons().map { it.label.lowercase() }.toSet()
                        bundle.skipButtons.filter { it.label.lowercase() !in existingLabels }.map { it.copy(id = 0L) }
                    } else {
                        bundle.skipButtons
                    }
                    if (buttons.isNotEmpty()) db.skipDao().upsertButtons(buttons)
                }

                // §backup-3-magasins (ES-010) : profils, dans la même
                // transaction que les données cloisonnées par profileId.
                // Section absente (sauvegarde 2.0.29) ou vide : on ne
                // touche pas aux profils existants, sinon une ancienne
                // sauvegarde rendrait les données inaccessibles.
                val existingProfiles = db.profileDao().all()
                if (bundle.profiles.isNotEmpty()) {
                    val existingById = existingProfiles.associateBy { it.id }
                    if (!merge) {
                        val incomingIds = bundle.profiles.mapTo(hashSetOf()) { it.id }
                        existingProfiles
                            .filter { it.id != ProfileEntity.DEFAULT_ID && it.id !in incomingIds }
                            .forEach { db.profileDao().delete(it.id) }
                    }
                    bundle.profiles.forEach { incoming ->
                        // Sauvegarde en clair : pas d'empreinte PIN dedans.
                        // Ne jamais effacer silencieusement le PIN déjà
                        // présent sur l'appareil pour ce profil.
                        val existing = existingById[incoming.id]
                        val toStore = if (incoming.pinHash == null && existing?.pinHash != null) {
                            incoming.copy(pinHash = existing.pinHash, pinSalt = existing.pinSalt)
                        } else {
                            incoming
                        }
                        db.profileDao().upsert(toStore)
                    }
                }
                knownProfileIds = db.profileDao().all().mapTo(hashSetOf()) { it.id }
            }

            if (bundle.extensionSettings.isNotEmpty()) {
                // Même règle que les préférences : pas de secret déposé
                // depuis un fichier en clair.
                val settings = if (wasEncrypted) bundle.extensionSettings
                    else BackupSecretPolicy.stripSecretExtensionSettings(bundle.extensionSettings).first
                if (settings.isNotEmpty()) onRestoreExtensionSettings(settings, merge)
            }
            if (bundle.prefs.isNotEmpty() || !merge) {
                var prefsToRestore = bundle.prefs
                // Le profil actif doit exister après restauration.
                if (prefsToRestore.containsKey("active_profile_id")) {
                    val resolved = BackupPrefTypeValidator.resolveActiveProfileId(
                        prefsToRestore["active_profile_id"] as? String,
                        knownProfileIds + ProfileEntity.DEFAULT_ID,
                    )
                    if (resolved != prefsToRestore["active_profile_id"]) {
                        prefsToRestore = prefsToRestore + ("active_profile_id" to resolved)
                    }
                }
                onRestorePrefs(prefsToRestore, merge, wasEncrypted)
            }
            if (bundle.themeEntries.isNotEmpty()) {
                onRestoreThemeEntries(bundle.themeEntries, merge)
            }

            bundle.preview.copy(encrypted = wasEncrypted)
        }
    }

    private data class ParsedBundle(
        val preview: BackupPreview,
        val media: List<MediaEntity>,
        val episodes: List<EpisodeEntity>,
        val library: List<LibraryEntity>,
        val watchHistory: List<WatchHistoryEntity>,
        val genres: List<GenreEntity>,
        val repos: List<RepoEntity>,
        val extensions: List<ExtensionEntity>,
        val extensionSettings: Map<String, Map<String, String>>,
        val trackerLinks: List<TrackerLinkEntity>,
        val searchHistory: List<SearchHistoryEntity>,
        val skipButtons: List<SkipButtonEntity>,
        val prefs: Map<String, Any?>,
        val profiles: List<ProfileEntity>,
        val themeEntries: Map<String, Any?>,
    )

    private fun parseJsonBundle(root: JSONObject): ParsedBundle {
        val hasKnownSection = listOf(
            "format", "media", "episodes", "library", "watchHistory", "watch_history",
            "history", "genres", "repos", "extensions", "extensionSettings", "trackerLinks", "tracker_links",
            "searchHistory", "skipButtons", "preferences", "prefs", "profiles", "themeDataStore",
        ).any { root.has(it) }
        require(hasKnownSection) { "Format JSON non reconnu comme sauvegarde Endless Sea" }

        // §backup-validation : en-tête et types de sections vérifiés
        // avant toute écriture. Une section présente mais du mauvais
        // type (ex. "preferences": "…") rejette la sauvegarde au lieu
        // d'être lue comme vide — ce qui, en remplacement, effacerait
        // les réglages existants.
        if (root.has("format")) {
            require(root.opt("format") == FORMAT_TAG) {
                "Format JSON non reconnu comme sauvegarde Endless Sea"
            }
        }
        val version = when (val rawVersion = root.opt("version")) {
            null, JSONObject.NULL -> 1
            is Int -> rawVersion
            is Long -> if (rawVersion in 1..CURRENT_VERSION.toLong()) rawVersion.toInt()
                else throw IllegalArgumentException("Version de sauvegarde non prise en charge : $rawVersion")
            else -> throw IllegalArgumentException("Sauvegarde invalide : version illisible")
        }
        require(version in 1..CURRENT_VERSION) {
            "Version de sauvegarde non prise en charge : $version (maximum $CURRENT_VERSION)"
        }
        for (section in listOf(
            "media", "episodes", "library", "watchHistory", "watch_history", "history",
            "genres", "repos", "extensions", "trackerLinks", "tracker_links",
            "searchHistory", "search_history", "skipButtons", "skip_buttons",
            "profiles", "secretsExcluded",
        )) {
            if (root.has(section) && !root.isNull(section)) {
                require(root.opt(section) is JSONArray) {
                    "Sauvegarde invalide : section « $section » illisible"
                }
            }
        }
        for (section in listOf("extensionSettings", "preferences", "prefs", "themeDataStore")) {
            if (root.has(section) && !root.isNull(section)) {
                require(root.opt(section) is JSONObject) {
                    "Sauvegarde invalide : section « $section » illisible"
                }
            }
        }

        val media = arrayOrEmpty(root, "media").mapNotNull(::jsonToMedia)
        val episodes = arrayOrEmpty(root, "episodes").mapNotNull(::jsonToEpisode)
        val library = arrayOrEmpty(root, "library").mapNotNull(::jsonToLibrary)
        val history = (arrayOrEmpty(root, "watchHistory") +
            arrayOrEmpty(root, "watch_history") +
            arrayOrEmpty(root, "history")).mapNotNull(::jsonToHistory)
            // §profils : même épisode dans deux profils = deux progressions.
            .distinctBy { it.profileId to it.episodeId }
        val genres = arrayOrEmpty(root, "genres").mapNotNull(::jsonToGenre)
        val repos = arrayOrEmpty(root, "repos").mapNotNull(::jsonToRepo)
        val extensions = arrayOrEmpty(root, "extensions").mapNotNull(::jsonToExtension)
        val extSettings = BackupJsonCodec.decodeExtensionSettings(root.optJSONObject("extensionSettings"))
        val trackerLinks = (arrayOrEmpty(root, "trackerLinks") + arrayOrEmpty(root, "tracker_links"))
            .mapNotNull(::jsonToTrackerLink)
        val searchHistory = (arrayOrEmpty(root, "searchHistory") + arrayOrEmpty(root, "search_history"))
            .mapNotNull(::jsonToSearchHistory)
        val skipButtons = (arrayOrEmpty(root, "skipButtons") + arrayOrEmpty(root, "skip_buttons"))
            .mapNotNull(::jsonToSkipButton)
        // §sans-manga : les fiches de lecture et tout ce qui s'y rattache
        // sont ignorés et comptés, jamais importés.
        val readingMediaIds = media.filter { isReadingMediaType(it.type) }
            .mapTo(hashSetOf()) { it.id }
        val mangaIgnoredCount = readingMediaIds.size
        val keptMedia = media.filterNot { it.id in readingMediaIds }
        val keptEpisodes = episodes.filterNot { it.mediaId in readingMediaIds }
        val keptLibrary = library.filterNot { it.mediaId in readingMediaIds }
        val keptHistory = history.filterNot { it.mediaId in readingMediaIds }
        val keptTrackerLinks = trackerLinks.filterNot { it.mediaId in readingMediaIds }
        val prefsObj = root.optJSONObject("preferences") ?: root.optJSONObject("prefs")
        // Décodage strict + validation de type par clé connue.
        val prefs = BackupPrefTypeValidator.validatePrefs(BackupJsonCodec.decodePrefs(prefsObj))
        val profiles = BackupJsonCodec.parseProfiles(root)
        val themeEntries = BackupPrefTypeValidator.validateThemeEntries(
            BackupJsonCodec.decodePrefs(root.optJSONObject("themeDataStore")),
        )
        val secretsExcluded = root.optJSONArray("secretsExcluded")?.let { arr ->
            (0 until arr.length()).map { i ->
                arr.opt(i) as? String
                    ?: throw IllegalArgumentException("Sauvegarde invalide : secretsExcluded illisible")
            }
        } ?: emptyList()

        val preview = BackupPreview(
            version = version,
            exportedAtMs = root.optLong("exportedAtMs", root.optLong("exported_at", 0L)),
            mediaCount = keptMedia.size,
            episodeCount = keptEpisodes.size,
            libraryCount = keptLibrary.size,
            historyCount = keptHistory.size,
            genreCount = genres.size,
            repoCount = repos.size,
            extensionCount = extensions.size,
            trackerLinkCount = keptTrackerLinks.size,
            searchHistoryCount = searchHistory.size,
            skipButtonCount = skipButtons.size,
            prefsCount = prefs.size,
            extensionSettingsCount = extSettings.values.sumOf { it.size },
            profileCount = profiles.size,
            themeEntryCount = themeEntries.size,
            secretsExcluded = secretsExcluded,
            mangaIgnoredCount = mangaIgnoredCount,
        )
        return ParsedBundle(
            preview = preview,
            media = keptMedia,
            episodes = keptEpisodes,
            library = keptLibrary,
            watchHistory = keptHistory,
            genres = genres,
            repos = repos,
            extensions = extensions,
            extensionSettings = extSettings,
            trackerLinks = keptTrackerLinks,
            searchHistory = searchHistory,
            skipButtons = skipButtons,
            prefs = prefs,
            profiles = profiles,
            themeEntries = themeEntries,
        )
    }

    private fun parsePlainRepoLines(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
            .toList()

    private fun arrayOrEmpty(obj: JSONObject, key: String): List<JSONObject> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun mediaToJson(e: MediaEntity) = JSONObject().apply {
        put("id", e.id)
        put("extensionId", e.extensionId)
        put("type", e.type)
        put("title", e.title)
        put("titleKey", e.titleKey)
        put("altTitlesJson", e.altTitlesJson)
        put("synopsis", e.synopsis)
        put("posterUrl", e.posterUrl)
        put("bannerUrl", e.bannerUrl)
        put("year", e.year)
        put("status", e.status)
        put("rating", e.rating)
        put("genresJson", e.genresJson)
        put("languagesJson", e.languagesJson)
        put("studiosJson", e.studiosJson)
        put("episodeCount", e.episodeCount)
        put("durationMin", e.durationMin)
        put("externalIdsJson", e.externalIdsJson)
        put("customTitle", e.customTitle)
        put("customCoverUri", e.customCoverUri)
        put("cachedAt", e.cachedAt)
    }

    private fun jsonToMedia(o: JSONObject): MediaEntity? {
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val title = o.optString("title").takeIf { it.isNotBlank() } ?: return null
        return MediaEntity(
            id = id,
            extensionId = o.optString("extensionId", id.substringBefore(':', "")),
            type = o.optString("type", "ANIME"),
            title = title,
            titleKey = o.optString("titleKey", title.lowercase()),
            altTitlesJson = o.optString("altTitlesJson", "[]"),
            synopsis = o.optNullableString("synopsis"),
            posterUrl = o.optNullableString("posterUrl"),
            bannerUrl = o.optNullableString("bannerUrl"),
            year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
            status = o.optNullableString("status"),
            rating = if (o.has("rating") && !o.isNull("rating")) o.optDouble("rating") else null,
            genresJson = o.optString("genresJson", "[]"),
            languagesJson = o.optString("languagesJson", "[]"),
            studiosJson = o.optString("studiosJson", "[]"),
            episodeCount = if (o.has("episodeCount") && !o.isNull("episodeCount")) o.optInt("episodeCount") else null,
            durationMin = if (o.has("durationMin") && !o.isNull("durationMin")) o.optInt("durationMin") else null,
            externalIdsJson = o.optString("externalIdsJson", "{}"),
            customTitle = o.optNullableString("customTitle"),
            customCoverUri = o.optNullableString("customCoverUri"),
            cachedAt = o.optLong("cachedAt", System.currentTimeMillis()),
        )
    }

    private fun episodeToJson(e: EpisodeEntity) = JSONObject().apply {
        put("id", e.id)
        put("mediaId", e.mediaId)
        put("season", e.season)
        put("number", e.number.toDouble())
        put("title", e.title)
        put("thumbnailUrl", e.thumbnailUrl)
        put("durationMs", e.durationMs)
        put("airDate", e.airDate)
        put("data", e.data)
    }

    private fun jsonToEpisode(o: JSONObject): EpisodeEntity? {
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        return EpisodeEntity(
            id = id,
            mediaId = mediaId,
            season = if (o.has("season") && !o.isNull("season")) o.optInt("season") else null,
            number = o.optDouble("number", 1.0).toFloat(),
            title = o.optNullableString("title"),
            thumbnailUrl = o.optNullableString("thumbnailUrl"),
            durationMs = if (o.has("durationMs") && !o.isNull("durationMs")) o.optLong("durationMs") else null,
            airDate = o.optNullableString("airDate"),
            data = o.optString("data", ""),
        )
    }

    private fun libraryToJson(e: LibraryEntity) = JSONObject().apply {
        put("mediaId", e.mediaId)
        put("category", e.category)
        put("favorite", e.favorite)
        put("addedAt", e.addedAt)
        put("customGenresJson", e.customGenresJson)
        put("sortOverride", e.sortOverride)
        put("status", e.status)
        // §profils : conserver le propriétaire, sinon une restauration verserait
        // la bibliothèque de tous les profils dans le profil par défaut.
        put("profileId", e.profileId)
    }

    private fun jsonToLibrary(o: JSONObject): LibraryEntity? {
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        return LibraryEntity(
            mediaId = mediaId,
            category = o.optString("category", "ANIME"),
            favorite = o.optBoolean("favorite", false),
            addedAt = o.optLong("addedAt", System.currentTimeMillis()),
            customGenresJson = o.optNullableString("customGenresJson"),
            sortOverride = o.optNullableString("sortOverride"),
            status = o.optString("status", "NONE"),
            // Sauvegarde antérieure aux profils : tout revient au profil par défaut.
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun historyToJson(e: WatchHistoryEntity) = JSONObject().apply {
        put("episodeId", e.episodeId)
        put("mediaId", e.mediaId)
        put("positionMs", e.positionMs)
        put("durationMs", e.durationMs)
        put("watched", e.watched)
        put("updatedAt", e.updatedAt)
        put("profileId", e.profileId)
    }

    private fun jsonToHistory(o: JSONObject): WatchHistoryEntity? {
        val episodeId = o.optString("episodeId").takeIf { it.isNotBlank() } ?: return null
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        return WatchHistoryEntity(
            episodeId = episodeId,
            mediaId = mediaId,
            positionMs = o.optLong("positionMs", 0L),
            durationMs = o.optLong("durationMs", 0L),
            watched = o.optBoolean("watched", false),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun genreToJson(e: GenreEntity) = JSONObject().apply {
        put("id", e.id)
        put("name", e.name)
        put("visible", e.visible)
        put("position", e.position)
        put("builtin", e.builtin)
    }

    private fun jsonToGenre(o: JSONObject): GenreEntity? {
        val name = o.optString("name").takeIf { it.isNotBlank() } ?: return null
        return GenreEntity(
            id = o.optLong("id", 0L),
            name = name,
            visible = o.optBoolean("visible", true),
            position = o.optInt("position", 0),
            builtin = o.optBoolean("builtin", false),
        )
    }

    private fun repoToJson(e: RepoEntity) = JSONObject().apply {
        put("url", e.url)
        put("name", e.name)
        put("enabled", e.enabled)
        put("addedAt", e.addedAt)
        put("lastSyncAt", e.lastSyncAt)
        put("etag", e.etag)
    }

    private fun jsonToRepo(o: JSONObject): RepoEntity? {
        val url = o.optString("url").takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: return null
        return RepoEntity(
            url = url,
            name = o.optString("name", url),
            enabled = o.optBoolean("enabled", true),
            addedAt = o.optLong("addedAt", System.currentTimeMillis()),
            lastSyncAt = o.optLong("lastSyncAt", 0L),
            etag = o.optNullableString("etag"),
        )
    }

    private fun extensionToJson(e: ExtensionEntity) = JSONObject().apply {
        put("pkg", e.pkg)
        put("name", e.name)
        put("version", e.version)
        put("versionName", e.versionName)
        put("apiVersion", e.apiVersion)
        put("author", e.author)
        put("descriptionJson", e.descriptionJson)
        put("languagesJson", e.languagesJson)
        put("typesJson", e.typesJson)
        put("capabilitiesJson", e.capabilitiesJson)
        put("repoUrl", e.repoUrl)
        put("iconUrl", e.iconUrl)
        put("status", e.status)
        put("trust", e.trust)
        put("permissionsJson", e.permissionsJson)
        put("certSha256", e.certSha256)
        put("packageSha256", e.packageSha256)
        put("installedAt", e.installedAt)
        put("lastUsedAt", e.lastUsedAt)
        put("lastError", e.lastError)
    }

    private fun jsonToExtension(o: JSONObject): ExtensionEntity? {
        val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: return null
        return ExtensionEntity(
            pkg = pkg,
            name = o.optString("name", pkg),
            version = o.optInt("version", 1),
            versionName = o.optString("versionName", "1.0.0"),
            apiVersion = o.optInt("apiVersion", 1),
            author = o.optString("author", ""),
            descriptionJson = o.optString("descriptionJson", "{}"),
            languagesJson = o.optString("languagesJson", "[]"),
            typesJson = o.optString("typesJson", "[]"),
            capabilitiesJson = o.optString("capabilitiesJson", "{}"),
            repoUrl = o.optNullableString("repoUrl"),
            iconUrl = o.optNullableString("iconUrl"),
            status = o.optString("status", "ENABLED"),
            trust = o.optString("trust", "USER_INSTALLED"),
            permissionsJson = o.optString("permissionsJson", "[]"),
            certSha256 = o.optNullableString("certSha256"),
            packageSha256 = o.optString("packageSha256", ""),
            installedAt = o.optLong("installedAt", System.currentTimeMillis()),
            lastUsedAt = o.optLong("lastUsedAt", 0L),
            lastError = o.optNullableString("lastError"),
        )
    }

    private fun trackerLinkToJson(e: TrackerLinkEntity) = JSONObject().apply {
        put("mediaId", e.mediaId)
        put("service", e.service)
        put("remoteId", e.remoteId)
        put("title", e.title)
        put("totalEpisodes", e.totalEpisodes)
        put("progress", e.progress)
        put("status", e.status)
        put("lastEpisodeId", e.lastEpisodeId)
        put("pendingSync", e.pendingSync)
        put("autoMatchEpisodes", e.autoMatchEpisodes)
        put("autoMatchSeason", e.autoMatchSeason)
        put("updatedAt", e.updatedAt)
    }

    private fun jsonToTrackerLink(o: JSONObject): TrackerLinkEntity? {
        val mediaId = o.optString("mediaId").takeIf { it.isNotBlank() } ?: return null
        val service = o.optString("service").takeIf { it.isNotBlank() } ?: return null
        val remoteId = o.optString("remoteId").takeIf { it.isNotBlank() } ?: return null
        return TrackerLinkEntity(
            mediaId = mediaId,
            service = service,
            remoteId = remoteId,
            title = o.optString("title", ""),
            totalEpisodes = o.optInt("totalEpisodes", 0),
            progress = o.optInt("progress", 0),
            status = o.optString("status", "PLANNING"),
            lastEpisodeId = o.optString("lastEpisodeId", ""),
            pendingSync = o.optBoolean("pendingSync", false),
            autoMatchEpisodes = o.optBoolean("autoMatchEpisodes", false),
            autoMatchSeason = if (o.has("autoMatchSeason") && !o.isNull("autoMatchSeason")) o.optInt("autoMatchSeason") else null,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun searchToJson(e: SearchHistoryEntity) = JSONObject().apply {
        put("query", e.query)
        put("timestamp", e.timestamp)
        // §profils : sans cette clé, une restauration reverserait l'historique de
        // tous les profils dans le profil par défaut.
        put("profileId", e.profileId)
    }

    private fun jsonToSearchHistory(o: JSONObject): SearchHistoryEntity? {
        val q = o.optString("query").takeIf { it.isNotBlank() } ?: return null
        return SearchHistoryEntity(
            query = q,
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
            // Sauvegarde antérieure aux profils : tout appartient au profil par défaut.
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun skipButtonToJson(e: SkipButtonEntity) = JSONObject().apply {
        put("id", e.id)
        put("label", e.label)
        put("seconds", e.seconds)
        put("position", e.position)
        put("enabled", e.enabled)
        put("profileId", e.profileId)
    }

    private fun jsonToSkipButton(o: JSONObject): SkipButtonEntity? {
        val label = o.optString("label").takeIf { it.isNotBlank() } ?: return null
        return SkipButtonEntity(
            id = o.optLong("id", 0L),
            label = label,
            seconds = o.optInt("seconds", 85).coerceIn(1, 3600),
            position = o.optInt("position", 0),
            enabled = o.optBoolean("enabled", true),
            profileId = o.optString("profileId").takeIf { it.isNotBlank() } ?: "default",
        )
    }

    private fun isReadingMediaType(type: String): Boolean {
        val normalized = type.trim().uppercase()
        return normalized.contains("MANGA") || normalized.contains("MANHWA") ||
            normalized.contains("MANHUA") || normalized.contains("WEBTOON") ||
            normalized.contains("NOVEL")
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}
