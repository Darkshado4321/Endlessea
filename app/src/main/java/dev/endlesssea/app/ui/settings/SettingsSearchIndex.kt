package dev.endlesssea.app.ui.settings

import dev.endlesssea.app.ui.search.normalizeSearchText

/**
 * Index de recherche individuel des paramètres permettant de sauter directement
 * vers la catégorie et l'onglet exacts d'un réglage.
 */
data class SettingSearchEntry(
    val id: String,
    val title: String,
    val categoryLabel: String,
    val doorId: String,
    val subPart: String,
    val keywords: String,
    /**
     * Tag de la ligne a faire clignoter en arrivant sur la page, quand la
     * ligne visee en porte un. Null = on ouvre simplement la bonne page.
     */
    val rowTag: String? = null,
)

object SettingsSearchIndex {

    val entries: List<SettingSearchEntry> = listOf(
        // Look & Theme
        SettingSearchEntry("theme_mode", "Mode d'affichage (Système / Clair / Sombre / AMOLED)", "Interface & Thème", "look", "look", "theme amoled oled clair sombre nuit contraste"),
        SettingSearchEntry("palette", "Material You, palettes M3, contraste & couleur personnalisée", "Interface & Thème", "look", "look", "palette abysse bleu material you dynamic color accent hex vibrant expressive monochrome contraste", rowTag = "theme_dynamic_color_switch"),
        SettingSearchEntry("liquid_glass", "Verre liquide, flou et halos (Liquid Glass)", "Interface & Thème", "look", "look", "verre liquide glass flou blur halo glow liseres"),
        SettingSearchEntry("bg_image", "Image d'arrière-plan & opacité", "Interface & Thème", "look", "look", "fond image background wallpaper dim"),
        SettingSearchEntry("font_id", "Police & contour des textes", "Interface & Thème", "look", "look", "police typographie outfit rubik lora contour"),
        SettingSearchEntry("floating_bar", "Barre de navigation flottante & onglets", "Interface & Thème", "look", "layout", "barre flottante onglet demarrage start tab"),
        SettingSearchEntry("interface_style", "Style d'interface global (Endless Sea / Épuré M3 / Minimal)", "Interface & Thème", "look", "look", "style interface epure material 3 minimal sans encombrement"),
        SettingSearchEntry("card_style", "Style des cartes, historique & carrousel", "Interface & Thème", "look", "layout", "carte portrait vitrine moderne affiche carrousel pour vous"),
        SettingSearchEntry("search_order", "Alterner les sources dans la recherche", "Extensions & dépôts", "sources", "sources", "recherche resultat ordre alterner tourniquet source groupe multi extensions", rowTag = "settings_search_interleave"),
        SettingSearchEntry("card_spec", "Réglage fin de la carte (largeur, affiche, titre)", "Interface & Thème", "look", "layout", "carte largeur hauteur affiche bandeau titre lignes arrondi personnalise parametrique dartotsu"),
        SettingSearchEntry("imported_theme", "Thème importé depuis un fichier JSON", "Interface & Thème", "look", "look", "theme json import importer fichier couleur palette personnalise exporter dartotsu", rowTag = "appearance_imported_theme_card"),
        SettingSearchEntry("follow_cover", "Thème suivant l'affiche consultée", "Interface & Thème", "look", "look", "theme affiche couverture couleur dominante suivre fiche dartotsu follow cover"),
        SettingSearchEntry("ui_language", "Langue de l'application", "Interface & Thème", "look", "language", "langue francais english espanol traduction"),

        // Player: lecture
        SettingSearchEntry("megaskip", "MegaSkip & saut automatique (AniSkip / IntroDB)", "Lecteur, HDR & Image", "playback", "lecture", "megaskip aniskip introdb theintrodb intro outro recap generique", rowTag = "player_custom_skip_row"),
        SettingSearchEntry("player_gestures", "Gestes, luminosité, orientation & statistiques", "Lecteur, HDR & Image", "playback", "lecture", "geste luminosite pinch zoom orientation stats"),
        SettingSearchEntry("player_tap_actions", "Actions du double appui et de l'appui long", "Lecteur, HDR & Image", "playback", "lecture", "double tap appui long geste zone gauche droite centre capture ecran episode suivant vitesse", rowTag = "gesture_dt_left_seek"),
        SettingSearchEntry("player_speed", "Vitesse par défaut & lecture privée", "Lecteur, HDR & Image", "playback", "lecture", "vitesse reprise resume prive confirmer", rowTag = "player_default_speed_row"),

        // Player: decodeur
        SettingSearchEntry("decoder_profile", "Profil player, décodeur HW/HW+ & MediaCodec embed", "Lecteur, HDR & Image", "playback", "decodeur", "decodeur mediacodec hw+ profile fast high quality", rowTag = "mediacodec_embed_switch"),
        SettingSearchEntry("gpu_next_vulkan", "gpu-next, Vulkan expérimental & import de trames", "Lecteur, HDR & Image", "playback", "decodeur", "vulkan gpu-next opengl pbo frame import", rowTag = "gpu_next_switch"),
        SettingSearchEntry("dolby_vision", "Dolby Vision direct & Profile 7", "Lecteur, HDR & Image", "playback", "decodeur", "dolby vision dovi profile 7 media3"),
        SettingSearchEntry("auto_fps", "Fréquence d'images auto (Hz) & rendu Texture/Surface", "Lecteur, HDR & Image", "playback", "decodeur", "fps hz frequence auto frame rate surface texture"),

        // Player: deband & upscale
        SettingSearchEntry("deband", "Deband GPU / CPU (itérations, seuil, grain)", "Lecteur, HDR & Image", "playback", "deband", "deband 8bit banding grain seuil"),
        SettingSearchEntry("upscale_cas", "Upscale CAS 4K, netteté & garde thermique", "Lecteur, HDR & Image", "playback", "deband", "upscale cas 4k 1080p 1440p nettete sharpen thermique"),

        // Player: hdr
        SettingSearchEntry("hdr_screen", "Sortie écran HDR, boost SDR et Liquid Glass HDR", "Lecteur, HDR & Image", "playback", "hdr", "hdr sdr boost liquid glass ecran"),
        SettingSearchEntry("hdr_toys_astra", "hdr-toys & tone mapping ASTRA (8 réglages)", "Lecteur, HDR & Image", "playback", "hdr", "hdr-toys astra tone mapping gamut bottosson"),
        SettingSearchEntry("native_tone_mapping", "Tone mapping natif, target_peak & gamut", "Lecteur, HDR & Image", "playback", "hdr", "target peak inverse tone mapping gamut"),

        // Player: extra (Anime4K, Shaders, PlayerFlow, Ambient, Audio, HUD, Clés ST)
        SettingSearchEntry("anime4k_shaders", "Anime4K (A/B/C/A+/B+/C+) & Shaders GLSL personnalisés", "Lecteur, HDR & Image", "playback", "extra", "anime4k shader glsl hook preset upscale"),
        SettingSearchEntry("color_post_fx", "12 préréglages couleur & 14 effets Post-FX (Bloom, CRT…)", "Lecteur, HDR & Image", "playback", "extra", "filtre couleur post fx bloom vignette scanlines"),
        SettingSearchEntry("playerflow", "PlayerFlow (interpolation FPS, OpenCL/Vulkan, tscale)", "Lecteur, HDR & Image", "playback", "extra", "playerflow interpolation 60fps 120fps tscale oversample"),
        SettingSearchEntry("ambient_mode", "Mode Ambiant (6 styles, profils & économie batterie)", "Lecteur, HDR & Image", "playback", "extra", "ambient mode ambiance lumiere bordures"),
        SettingSearchEntry("audio_eq_autoeq", "Audio Pro : EQ 7 bandes, Tone Pad, AutoEq, DRC, Spatializer", "Lecteur, HDR & Image", "playback", "extra", "audio equaliseur eq autoeq tone pad drc spatializer visualizer lrclib"),
        SettingSearchEntry("player_hud_theme", "Apparence HUD (Classique / Glass / Glossy / Pur), 8 barres & Danmaku", "Lecteur, HDR & Image", "playback", "extra", "hud classic glass glossy pur seekbar danmaku capture player.conf input.conf"),
        SettingSearchEntry("hud_customization", "Opacité HUD, délai de masquage auto & mode compact", "Lecteur, HDR & Image", "playback", "extra", "hud opacite transparence autohide compact lecture vue"),
        SettingSearchEntry("subtitle_ass_providers", "Sous-titres ASS (5 modes), traduction auto & clés API", "Lecteur, HDR & Image", "playback", "extra", "sous titre ass override traduction wyzie opensubtitles subdl subsource betaseries"),

        // Player: langues
        SettingSearchEntry("audio_sub_prefs", "Langue audio préférée, qualité, sous-titres & Jimaku", "Lecteur, HDR & Image", "playback", "langues", "langue vf vostfr qualite pip jimaku sous-titres doubles"),

        // Downloads & Network
        SettingSearchEntry("dl_storage", "Dossier SAF / carte SD & connexions parallèles", "Téléchargements & Réseau", "downloads", "downloads", "dossier stockage sd saf segments connexions", rowTag = "downloads_storage_folder_row"),
        SettingSearchEntry("dl_wifi_strict", "Profils WorkManager, Wi-Fi strict, batterie min, stockage & charge", "Téléchargements & Réseau", "downloads", "downloads", "workmanager wifi donnees mobiles batterie charge stockage profil horaire planification", rowTag = "settings_net_workmanager_card"),
        SettingSearchEntry("dl_torrents", "Torrents sur mobile, TorrServer, DHT & PEX", "Téléchargements & Réseau", "downloads", "downloads", "torrent torrserver dht pex mobile", rowTag = "net_torrent_mobile_switch"),
        SettingSearchEntry("dl_dns_proxy", "DNS DoH, Proxy HTTP/SOCKS & User-Agent personnalisé", "Téléchargements & Réseau", "downloads", "downloads", "dns doh cloudflare google mullvad proxy socks http user-agent", rowTag = "settings_net_proxy_card"),
        SettingSearchEntry("dl_shares", "Partages réseau (SMB / FTP / SFTP / WebDAV)", "Téléchargements & Réseau", "downloads", "downloads", "smb ftp sftp webdav partage reseau nas", rowTag = "settings_net_shares_card"),
        SettingSearchEntry("dl_media_servers", "Serveurs médias (Jellyfin, Seerr, Navidrome, Syncplay)", "Téléchargements & Réseau", "downloads", "downloads", "jellyfin seerr navidrome audiobookshelf syncplay"),

        // Library
        SettingSearchEntry("lib_merge_local", "Fusion bibliothèque locale & en ligne", "Bibliothèque & Historique", "library", "library", "fusion local en ligne bibliotheque historique caches", rowTag = "settings_merge_local_switch"),
        SettingSearchEntry("lib_genres_tmdb", "Genres, alertes de diffusion, suivi auto & TMDB", "Bibliothèque & Historique", "library", "library", "genre alerte airing tmdb statistique", rowTag = "settings_manage_genres_row"),

        // External / Other doors
        SettingSearchEntry("ext_catalog", "Dépôts d'extensions, modules .esx & catalogue", "Extensions & Dépôts", "sources", "sources", "extension depot repo repository .esx mise a jour source"),
        SettingSearchEntry("ext_repo_add", "Ajouter ou synchroniser un dépôt d'extensions", "Extensions & Dépôts", "sources", "sources", "ajouter depot synchroniser url index json github .esx"),
        SettingSearchEntry("dl_storage_reset", "Réinitialiser le dossier de stockage par défaut", "Téléchargements & Réseau", "downloads", "downloads", "reinitialiser dossier stockage defaut movies endlesssea"),
        SettingSearchEntry("trackers_11", "Trackers : LocalList, AniList, MAL, Kitsu, Trakt, TMDB…", "Comptes & suivi", "trackers", "trackers", "locallist anilist mal myanimelist kitsu shikimori simkl trakt bangumi mangaupdates mangabaka tmdb"),
        SettingSearchEntry("security_privacy", "Code PIN, blocage captures, contenu 18+, analytique Opt-In & reset", "Confidentialité & Maintenance", "data", "data", "pin verrouillage capture nsfw 18+ analytique opt-in diagnostics stats extension vider cache reset", rowTag = "settings_applock_row"),
        SettingSearchEntry("data_backup", "Sauvegarde et restauration JSON (bibliothèque, historique, sources)", "Confidentialité & Maintenance", "data", "data", "sauvegarde backup export import json restaurer fusionner bibliotheque historique", rowTag = "settings_export_backup_row"),

        // Téléchargements — réglages unitaires
        SettingSearchEntry("dl_wifi_only", "Wi-Fi uniquement pour les téléchargements", "Téléchargements & Réseau", "downloads", "downloads", "wifi uniquement donnees mobiles cellulaire reseau telechargement"),
        SettingSearchEntry("dl_pause_mobile", "Suspendre la file sur données mobiles", "Téléchargements & Réseau", "downloads", "downloads", "suspendre pause file donnees mobiles cellulaire forfait"),
        SettingSearchEntry("dl_data_saver", "Économie de données (une connexion par fichier)", "Téléchargements & Réseau", "downloads", "downloads", "economie donnees data saver connexion unique bande passante segment"),
        SettingSearchEntry("dl_battery_opt", "Optimisation batterie & réveils en arrière-plan", "Téléchargements & Réseau", "downloads", "downloads", "batterie optimisation reveil arriere plan demarrage doze"),
        SettingSearchEntry("dl_charging_only", "Uniquement pendant la charge (requiresCharging)", "Téléchargements & Réseau", "downloads", "downloads", "charge chargeur secteur branche requirescharging", rowTag = "dl_require_charging_switch"),
        SettingSearchEntry("dl_storage_low", "Exiger un stockage suffisant (requiresStorageNotLow)", "Téléchargements & Réseau", "downloads", "downloads", "stockage espace disque faible plein requiresstoragenotlow", rowTag = "dl_require_storage_not_low_switch"),
        SettingSearchEntry("dl_battery_low", "Suspendre si batterie faible (requiresBatteryNotLow)", "Téléchargements & Réseau", "downloads", "downloads", "batterie faible suspendre requiresbatterynotlow", rowTag = "dl_require_battery_not_low_switch"),
        SettingSearchEntry("dl_window", "Planifier une fenêtre horaire de téléchargement", "Téléchargements & Réseau", "downloads", "downloads", "fenetre horaire planifier nuit heure creuse programmer", rowTag = "dl_schedule_enabled_switch"),
        SettingSearchEntry("dl_delete_watched", "Supprimer automatiquement après visionnage", "Téléchargements & Réseau", "downloads", "downloads", "supprimer automatique apres visionnage espace libere termine"),
        SettingSearchEntry("dl_captcha_auto", "Ouvrir automatiquement les vérifications anti-robot", "Téléchargements & Réseau", "downloads", "downloads", "captcha anti-robot cloudflare verification challenge", rowTag = "net_captcha_auto_open_switch"),
        SettingSearchEntry("dl_captcha_muted", "Sites en sourdine (vérifications anti-robot)", "Téléchargements & Réseau", "downloads", "downloads", "captcha sourdine muet ignorer site domaine anti-robot cloudflare", rowTag = "captcha_mute_field"),

        // Bibliothèque — réglages unitaires
        SettingSearchEntry("lib_resume_banner", "Bandeau Reprendre sur la fiche", "Bibliothèque & Historique", "library", "library", "reprendre resume bandeau progression fiche continuer"),
        SettingSearchEntry("lib_mark_watched", "Marquer automatiquement les épisodes vus", "Bibliothèque & Historique", "library", "library", "marquer vu automatique episode progression"),
        SettingSearchEntry("lib_sync_trackers", "Synchroniser la progression vers les trackers", "Bibliothèque & Historique", "library", "library", "synchroniser progression tracker anilist mal simkl"),
        SettingSearchEntry("lib_local_history", "Fichiers locaux dans l'historique", "Bibliothèque & Historique", "library", "library", "fichier local historique lecture hors ligne"),
        SettingSearchEntry("lib_hidden_files", "Afficher les fichiers cachés", "Bibliothèque & Historique", "library", "library", "fichier cache masque point dotfile explorateur"),
        SettingSearchEntry("lib_airing_alerts", "Alertes de sortie d'épisodes", "Bibliothèque & Historique", "library", "library", "alerte notification sortie episode diffusion airing"),

        // Extensions & dépôts
        SettingSearchEntry("ext_auto_update", "Mise à jour auto des extensions sur Wi-Fi", "Extensions & Dépôts", "sources", "sources", "mise a jour automatique extension wifi arriere plan", rowTag = "settings_ext_auto_update_switch"),
        SettingSearchEntry("ext_nsfw", "Afficher ou masquer les sources 18+", "Extensions & Dépôts", "sources", "sources", "nsfw adulte 18+ masquer afficher source sensible", rowTag = "settings_ext_nsfw_switch"),
        SettingSearchEntry("ext_unhide", "Tout réafficher (sources masquées)", "Extensions & Dépôts", "sources", "sources", "reafficher masquer source cachee restaurer", rowTag = "settings_sources_show_all"),

        // Confidentialité & maintenance — réglages unitaires
        SettingSearchEntry("data_screenshots", "Bloquer les captures d'écran", "Confidentialité & Maintenance", "data", "data", "capture ecran screenshot bloquer flag secure confidentialite"),
        SettingSearchEntry("data_auto_update", "Mise à jour automatique de l'application", "Confidentialité & Maintenance", "data", "data", "mise a jour application version nouvelle avertir", rowTag = "settings_check_update_row"),
        SettingSearchEntry("data_auto_backup", "Sauvegarde automatique (interne + Documents)", "Confidentialité & Maintenance", "data", "data", "sauvegarde automatique documents interne periodique", rowTag = "settings_auto_local_backup_switch"),
        SettingSearchEntry("data_backup_folder", "Dossier de sauvegarde personnalisé", "Confidentialité & Maintenance", "data", "data", "dossier sauvegarde personnalise saf emplacement", rowTag = "settings_backup_custom_folder_row"),
        SettingSearchEntry("data_diagnostics", "Diagnostics, journal d'erreurs & traces en direct", "Confidentialité & Maintenance", "data", "data", "diagnostic journal erreur log plantage crash trace realme", rowTag = "settings_open_diagnostics_row"),
        SettingSearchEntry("data_export_diag", "Exporter les diagnostics (.txt)", "Confidentialité & Maintenance", "data", "data", "exporter diagnostic txt journal appareil fichier", rowTag = "settings_export_logs_txt_row"),
        SettingSearchEntry("data_debug_overlay", "Overlay debug flottant", "Confidentialité & Maintenance", "data", "data", "overlay debug flottant developpeur fps", rowTag = "settings_floating_debug_switch"),
        SettingSearchEntry("data_clear_cache", "Vider les caches", "Confidentialité & Maintenance", "data", "data", "vider cache nettoyer espace image memoire", rowTag = "settings_clear_cache_row"),
        SettingSearchEntry("data_clear_partial", "Supprimer les téléchargements incomplets", "Confidentialité & Maintenance", "data", "data", "supprimer incomplet partiel telechargement echoue nettoyer"),
        SettingSearchEntry("data_reset", "Revenir aux paramètres par défaut", "Confidentialité & Maintenance", "data", "data", "reinitialiser reset defaut usine effacer reglages", rowTag = "settings_reset_defaults_row"),
        SettingSearchEntry("data_source_code", "Code de l'application & extensions sur GitHub", "Confidentialité & Maintenance", "about", "about", "github code source depot licence open source"),
        SettingSearchEntry("about_diag", "Mises à jour GitHub & journal technique", "À propos & Diagnostic", "about", "about", "mise a jour github journal log erreur diagnostic version"),
    )

    fun search(query: String): List<SettingSearchEntry> {
        val clean = normalizeSearchText(query)
        if (clean.isBlank()) return emptyList()
        return entries.withIndex()
            .mapNotNull { (index, item) ->
                settingSearchScore(item, clean)?.let { score -> Triple(item, score, index) }
            }
            .sortedWith(compareByDescending<Triple<SettingSearchEntry, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
    }

    /** Classe les réglages précis avant les catégories qui citent le terme incidemment. */
    internal fun settingSearchScore(item: SettingSearchEntry, normalizedQuery: String): Int? {
        val title = normalizeSearchText(item.title)
        val category = normalizeSearchText(item.categoryLabel)
        val keywords = normalizeSearchText(item.keywords)
        val haystack = "$title $category $keywords"
        val tokens = normalizedQuery.split(' ').filter(String::isNotBlank)
        if (tokens.any { it !in haystack }) return null

        var score = when {
            title == normalizedQuery -> 1_200
            title.startsWith(normalizedQuery) -> 900
            normalizedQuery in title -> 700
            normalizedQuery in keywords -> 420
            normalizedQuery in category -> 180
            else -> 100
        }
        tokens.forEach { token ->
            score += when {
                title.startsWith(token) -> 100
                token in title -> 70
                token in keywords -> 35
                token in category -> 15
                else -> 0
            }
        }
        return score
    }
}
