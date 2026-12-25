package dev.endlesssea.app.ui.settings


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
    /**
     * Réglage qui manipule un secret (clé API, code, mot de passe, compte) :
     * le résultat de recherche porte un avertissement « ne pas partager ».
     */
    val sensitive: Boolean = false,
    /** Réglage visuel : le résultat annonce l'aperçu (atelier d'interface). */
    val hasPreview: Boolean = false,
)

object SettingsSearchIndex {

    val entries: List<SettingSearchEntry> = listOf(
        // Look & Theme
        SettingSearchEntry("theme_mode", "Mode d'affichage (Système / Clair / Sombre / AMOLED)", "Interface & Thème", "look", "look", "theme amoled oled clair sombre nuit contraste", hasPreview = true),
        SettingSearchEntry("palette", "Material You, palettes M3, contraste & couleur personnalisée", "Interface & Thème", "look", "look", "palette abysse bleu material you dynamic color accent hex vibrant expressive monochrome contraste", rowTag = "theme_dynamic_color_switch", hasPreview = true),
        SettingSearchEntry("liquid_glass", "Verre liquide, flou et halos (Liquid Glass)", "Interface & Thème", "look", "look", "verre liquide glass flou blur halo glow liseres", hasPreview = true),
        SettingSearchEntry("bg_image", "Image d'arrière-plan & opacité", "Interface & Thème", "look", "look", "fond image background wallpaper dim", hasPreview = true),
        SettingSearchEntry("font_id", "Police & contour des textes", "Interface & Thème", "look", "look", "police typographie outfit rubik lora contour"),
        SettingSearchEntry("floating_bar", "Barre de navigation flottante & onglets", "Interface & Thème", "look", "layout", "barre flottante onglet demarrage start tab", hasPreview = true),
        SettingSearchEntry("interface_style", "Style d'interface global (Endless Sea / Épuré M3 / Minimal)", "Interface & Thème", "look", "look", "style interface epure material 3 minimal sans encombrement", hasPreview = true),
        SettingSearchEntry("card_style", "Style des cartes, historique & carrousel", "Interface & Thème", "look", "layout", "carte portrait vitrine moderne affiche carrousel pour vous", hasPreview = true),
        SettingSearchEntry("search_order", "Alterner les sources dans la recherche", "Extensions & dépôts", "sources", "sources", "recherche resultat ordre alterner tourniquet source groupe multi extensions", rowTag = "settings_search_interleave"),
        // §chantier-C : réglages réels enfin exposés, donc cherchables.
        SettingSearchEntry("ask_server", "Demander le serveur avant de lire", "Extensions & dépôts", "sources", "sources", "serveur choix lecture fiche lien direct demander confirmer", rowTag = "settings_ask_server_switch"),
        SettingSearchEntry("glass_tint", "Teinte du verre (variantes de couleur)", "Interface & Thème", "look", "look", "verre teinte couleur variante ocean emeraude rubis accent lie auto", rowTag = "glass_variant_auto", hasPreview = true),
        SettingSearchEntry("card_spec", "Réglage fin de la carte (largeur, affiche, titre)", "Interface & Thème", "look", "layout", "carte largeur hauteur affiche bandeau titre lignes arrondi personnalise parametrique", hasPreview = true),
        SettingSearchEntry("imported_theme", "Thème importé depuis un fichier JSON", "Interface & Thème", "look", "look", "theme json import importer fichier couleur palette personnalise exporter", rowTag = "appearance_imported_theme_card", hasPreview = true),
        SettingSearchEntry("interface_workshop", "Atelier d'interface : éditeurs par famille de styles", "Interface & Thème", "look", "layout", "atelier interface famille style variante surface barre carrousel cartes fiche bibliotheque lecteur apercu cadre telephone tablette tv contraste personnalise preset", rowTag = "workshop_card", hasPreview = true),
        SettingSearchEntry("workshop_families", "Familles de styles (accueil, explorer, recherche, téléchargements…)", "Interface & Thème", "look", "layout", "famille accueil home explorer explore recherche search telechargements downloads fond background navigation navbar surface glass amoled", hasPreview = true),
        SettingSearchEntry("ui_profile_transfer", "Exporter / importer un profil d'interface (.esui.json)", "Interface & Thème", "look", "layout", "exporter importer profil interface esui json preset partager fichier rapport repli inconnu", rowTag = "ui_profile_transfer_card"),
        SettingSearchEntry("custom_background_local", "Fond personnalisé copié localement (EXIF retiré)", "Interface & Thème", "look", "look", "fond personnalise image copie locale exif arriere plan wallpaper profil perdu retirer", rowTag = "pick_bg_image_button", hasPreview = true),
        SettingSearchEntry("follow_cover", "Thème suivant l'affiche consultée", "Interface & Thème", "look", "look", "theme affiche couverture couleur dominante suivre fiche follow cover", hasPreview = true),
        SettingSearchEntry("ui_language", "Langue de l'application", "Interface & Thème", "look", "language", "langue francais english espanol traduction"),

        // Player : lecture
        SettingSearchEntry("megaskip", "MegaSkip & saut automatique (AniSkip / IntroDB)", "Lecteur, HDR & Image", "playback", "lecture", "megaskip aniskip introdb theintrodb intro outro recap generique", rowTag = "player_custom_skip_row"),
        SettingSearchEntry("player_gestures", "Gestes, luminosité, orientation & statistiques", "Lecteur, HDR & Image", "playback", "lecture", "geste luminosite pinch zoom orientation stats"),
        SettingSearchEntry("player_tap_actions", "Actions du double appui et de l'appui long", "Lecteur, HDR & Image", "playback", "lecture", "double tap appui long geste zone gauche droite centre capture ecran episode suivant vitesse", rowTag = "gesture_dt_left_seek"),
        SettingSearchEntry("player_speed", "Vitesse par défaut & lecture privée", "Lecteur, HDR & Image", "playback", "lecture", "vitesse reprise resume prive confirmer", rowTag = "player_default_speed_row"),

        // Player : decodeur
        SettingSearchEntry("decoder_profile", "Décodeur MediaCodec (logiciel / matériel) & MediaCodec intégré", "Lecteur, HDR & Image", "playback", "decodeur", "decodeur mediacodec hw sw logiciel materiel embed integre profile", rowTag = "mediacodec_embed_switch"),
        SettingSearchEntry("gpu_next_vulkan", "Anciens réglages mpv inactifs (gpu-next, Vulkan, profil)", "Lecteur, HDR & Image", "playback", "decodeur", "vulkan gpu-next opengl pbo frame import mpv inactif profil moteur"),
        SettingSearchEntry("dolby_vision", "Dolby Vision Profile 7 (base HDR10 seule)", "Lecteur, HDR & Image", "playback", "decodeur", "dolby vision dovi profile 7 hdr10 media3 direct"),
        SettingSearchEntry("auto_fps", "Fréquence d'images auto (Hz) & rendu Texture/Surface", "Lecteur, HDR & Image", "playback", "decodeur", "fps hz frequence auto frame rate surface texture"),

        // Player : deband & upscale
        SettingSearchEntry("deband", "Deband doux / fort (itérations, seuil, portée, grain)", "Lecteur, HDR & Image", "playback", "deband", "deband 8bit banding grain seuil iterations portee cpu gpu"),
        SettingSearchEntry("upscale_cas", "Upscale CAS 4K, netteté & garde thermique", "Lecteur, HDR & Image", "playback", "deband", "upscale cas 4k 1080p 1440p nettete sharpen thermique"),

        // Player : hdr
        SettingSearchEntry("hdr_screen", "Boost SDR shader (autorisation et intensité)", "Lecteur, HDR & Image", "playback", "hdr", "hdr sdr boost ecran pq hlg bt2020 inactif"),
        SettingSearchEntry("hdr_toys_astra", "hdr-toys & tone mapping ASTRA", "Lecteur, HDR & Image", "playback", "hdr", "hdr-toys astra tone mapping gamut bottosson"),
        SettingSearchEntry("native_tone_mapping", "Tone mapping inversé (boost SDR shader)", "Lecteur, HDR & Image", "playback", "hdr", "inverse tone mapping boost sdr target peak gamut"),

        // Player : extra (Anime4K, cadence d'écran, Ambient, Audio, HUD, Clés ST)
        SettingSearchEntry("anime4k_shaders", "Anime4K approximé shader (A/B/C/A+/B+/C+) & agrandir 4K", "Lecteur, HDR & Image", "playback", "extra", "anime4k upscale shader texture surface inactif"),
        SettingSearchEntry("color_post_fx", "12 préréglages couleur & 14 effets Post-FX (Bloom, CRT…)", "Lecteur, HDR & Image", "playback", "extra", "filtre couleur post fx bloom vignette scanlines"),
        SettingSearchEntry("playerflow", "Cadence d'écran élevée pendant la lecture (Hz)", "Lecteur, HDR & Image", "playback", "extra", "cadence ecran hz frequence fluidite 60fps 120fps"),
        SettingSearchEntry("ambient_mode", "Mode Ambiant décoratif (6 styles, couleurs du thème)", "Lecteur, HDR & Image", "playback", "extra", "ambient mode ambiance lumiere bordures halo decoratif"),
        SettingSearchEntry("audio_eq_autoeq", "Audio Pro : EQ 7 bandes, Tone Pad, AutoEq, DRC, Spatializer", "Lecteur, HDR & Image", "playback", "extra", "audio equaliseur eq autoeq tone pad drc spatializer visualizer lrclib"),
        SettingSearchEntry("player_hud_theme", "Thème du lecteur, positions, presets & Danmaku", "Lecteur, HDR & Image", "playback", "extra", "hud theme cinema epure minimal pro verre tv seekbar outils positions preset danmaku capture", hasPreview = true),
        SettingSearchEntry("hud_customization", "Opacité HUD, délai de masquage auto & mode compact", "Lecteur, HDR & Image", "playback", "extra", "hud opacite transparence autohide compact lecture vue", rowTag = "player_extra_subtitles_hud"),
        SettingSearchEntry("subtitle_ass_providers", "Sous-titres : ASS inactif (mpv), traduction & clés API", "Lecteur, HDR & Image", "playback", "extra", "sous titre ass override inactif mpv traduction google gemini openai deepl wyzie opensubtitles subdl subsource betaseries", sensitive = true),

        // Player : langues
        SettingSearchEntry("audio_sub_prefs", "Langue audio préférée, qualité, sous-titres & Jimaku", "Lecteur, HDR & Image", "playback", "langues", "langue vf vostfr qualite pip jimaku sous-titres doubles"),

        SettingSearchEntry("player_mpv_inactive", "libmpv inactif : téléchargement et réglages conservés", "Lecteur, HDR & Image", "playback", "extra", "libmpv mpv inactif telecharger natif ass moteur avance", rowTag = "player_extra_mpv"),
        SettingSearchEntry("player_watched_threshold", "Marquer comme vu à partir de (%)", "Lecteur, HDR & Image", "playback", "extra", "vu seuil pourcentage historique reprendre tracker"),
        SettingSearchEntry("player_gesture_zones", "Zones gestuelles du double appui", "Lecteur, HDR & Image", "playback", "extra", "zones gestuelles tiers centre bords double appui"),
        SettingSearchEntry("player_still_watching", "« Vous regardez toujours ? » après N épisodes", "Lecteur, HDR & Image", "playback", "extra", "toujours regarder still watching episodes enchainement", rowTag = "player_extra_still_watching"),
        SettingSearchEntry("player_screenshot_format", "Format de capture d'écran (PNG / JPG / WebP)", "Lecteur, HDR & Image", "playback", "extra", "capture ecran screenshot format png jpg webp"),
        SettingSearchEntry("player_visualizer", "Visualiseur décoratif (ne réagit pas au son)", "Lecteur, HDR & Image", "playback", "extra", "visualiseur audio decoratif blob galaxie barres particules"),
        SettingSearchEntry("player_auto_resume_downloads", "Reprendre les téléchargements après coupure", "Lecteur, HDR & Image", "playback", "lecture", "reprise automatique telechargements coupure recovery resume"),

        // Downloads & Network
        SettingSearchEntry("dl_storage", "Dossier SAF / carte SD & connexions parallèles", "Téléchargements & réseau", "downloads", "downloads", "dossier stockage sd saf segments connexions", rowTag = "downloads_storage_folder_row"),
        SettingSearchEntry("dl_wifi_strict", "Profils WorkManager, Wi-Fi strict, batterie min, stockage & charge", "Téléchargements & réseau", "downloads", "downloads", "workmanager wifi donnees mobiles batterie charge stockage profil horaire planification", rowTag = "settings_net_workmanager_card"),
        SettingSearchEntry("dl_torrents", "Torrents sur mobile, DHT & PEX", "Téléchargements & réseau", "downloads", "downloads", "torrent dht pex mobile", rowTag = "net_torrent_mobile_switch"),
        SettingSearchEntry("dl_dns_proxy", "DNS DoH, Proxy HTTP/SOCKS & User-Agent personnalisé", "Téléchargements & réseau", "downloads", "downloads", "dns doh cloudflare google mullvad proxy socks http user-agent mot de passe authentification", rowTag = "settings_net_proxy_card", sensitive = true),

        // Library
        SettingSearchEntry("lib_merge_local", "Fusion bibliothèque locale & en ligne", "Bibliothèque & Historique", "library", "library", "fusion local en ligne bibliotheque historique caches", rowTag = "settings_merge_local_switch"),
        SettingSearchEntry("lib_genres_tmdb", "Genres, alertes de diffusion, suivi auto & TMDB", "Bibliothèque & Historique", "library", "library", "genre alerte airing tmdb statistique", rowTag = "settings_manage_genres_row"),

        // External / Other doors
        SettingSearchEntry("ext_catalog", "Dépôts d'extensions, modules .esx & catalogue", "Extensions & dépôts", "sources", "sources", "extension depot repo repository .esx mise a jour source"),
        SettingSearchEntry("ext_repo_add", "Ajouter ou synchroniser un dépôt d'extensions", "Extensions & dépôts", "sources", "sources", "ajouter depot synchroniser url index json github .esx", rowTag = "settings_add_repo_btn"),
        SettingSearchEntry("dl_storage_reset", "Réinitialiser le dossier de stockage par défaut", "Téléchargements & réseau", "downloads", "downloads", "reinitialiser dossier stockage defaut movies endlesssea"),
        SettingSearchEntry("trackers", "Trackers : LocalList, AniList, MAL, Kitsu, Trakt, TMDB…", "Comptes & suivi", "trackers", "trackers", "locallist anilist mal myanimelist kitsu shikimori simkl trakt bangumi tmdb", sensitive = true),
        SettingSearchEntry("security_privacy", "Code PIN, blocage captures, contenu 18+, analytique Opt-In & reset", "Confidentialité & Maintenance", "data", "data", "pin verrouillage capture nsfw 18+ analytique opt-in diagnostics stats extension vider cache reset", rowTag = "settings_applock_row", sensitive = true),
        SettingSearchEntry("data_backup", "Sauvegarde et restauration JSON (bibliothèque, historique, sources)", "Confidentialité & Maintenance", "data", "data", "sauvegarde backup export import json restaurer fusionner bibliotheque historique", rowTag = "settings_export_backup_row", sensitive = true),

        // Téléchargements — réglages unitaires
        SettingSearchEntry("dl_wifi_only", "Wi-Fi uniquement pour les téléchargements", "Téléchargements & réseau", "downloads", "downloads", "wifi uniquement donnees mobiles cellulaire reseau telechargement", rowTag = "downloads_wifi_only_switch"),
        SettingSearchEntry("dl_pause_mobile", "Suspendre la file sur données mobiles", "Téléchargements & réseau", "downloads", "downloads", "suspendre pause file donnees mobiles cellulaire forfait", rowTag = "downloads_mobile_data_switch"),
        SettingSearchEntry("dl_data_saver", "Économie de données (une connexion par fichier)", "Téléchargements & réseau", "downloads", "downloads", "economie donnees data saver connexion unique bande passante segment", rowTag = "downloads_data_saver_switch"),
        SettingSearchEntry("dl_battery_opt", "Optimisation batterie & réveils en arrière-plan", "Téléchargements & réseau", "downloads", "downloads", "batterie optimisation reveil arriere plan demarrage doze", rowTag = "downloads_battery_opt_switch"),
        SettingSearchEntry("dl_charging_only", "Uniquement pendant la charge (requiresCharging)", "Téléchargements & réseau", "downloads", "downloads", "charge chargeur secteur branche requirescharging", rowTag = "dl_require_charging_switch"),
        SettingSearchEntry("dl_storage_low", "Exiger un stockage suffisant (requiresStorageNotLow)", "Téléchargements & réseau", "downloads", "downloads", "stockage espace disque faible plein requiresstoragenotlow", rowTag = "dl_require_storage_not_low_switch"),
        SettingSearchEntry("dl_battery_low", "Suspendre si batterie faible (requiresBatteryNotLow)", "Téléchargements & réseau", "downloads", "downloads", "batterie faible suspendre requiresbatterynotlow", rowTag = "dl_require_battery_not_low_switch"),
        SettingSearchEntry("dl_window", "Planifier une fenêtre horaire de téléchargement", "Téléchargements & réseau", "downloads", "downloads", "fenetre horaire planifier nuit heure creuse programmer", rowTag = "dl_schedule_enabled_switch"),
        SettingSearchEntry("dl_captcha_auto", "Ouvrir automatiquement les vérifications anti-robot", "Téléchargements & réseau", "downloads", "downloads", "captcha anti-robot cloudflare verification challenge", rowTag = "net_captcha_auto_open_switch"),
        SettingSearchEntry("dl_captcha_muted", "Sites en sourdine (vérifications anti-robot)", "Téléchargements & réseau", "downloads", "downloads", "captcha sourdine muet ignorer site domaine anti-robot cloudflare", rowTag = "captcha_mute_field"),

        // Bibliothèque — réglages unitaires
        SettingSearchEntry("lib_resume_banner", "Bandeau Reprendre sur la fiche", "Bibliothèque & Historique", "library", "library", "reprendre resume bandeau progression fiche continuer", rowTag = "settings_resume_prompt_switch"),
        SettingSearchEntry("lib_mark_watched", "Marquer automatiquement les épisodes vus", "Bibliothèque & Historique", "library", "library", "marquer vu automatique episode progression", rowTag = "settings_auto_mark_watched_switch"),
        SettingSearchEntry("lib_sync_trackers", "Synchroniser la progression vers les trackers", "Bibliothèque & Historique", "library", "library", "synchroniser progression tracker anilist mal simkl", rowTag = "settings_auto_mark_watched_switch"),
        SettingSearchEntry("lib_local_history", "Fichiers locaux dans l'historique", "Bibliothèque & Historique", "library", "library", "fichier local historique lecture hors ligne", rowTag = "settings_local_history_switch"),
        SettingSearchEntry("lib_hidden_files", "Afficher les fichiers cachés", "Bibliothèque & Historique", "library", "library", "fichier cache masque point dotfile explorateur", rowTag = "settings_hidden_files_switch"),
        SettingSearchEntry("lib_airing_alerts", "Alertes de sortie d'épisodes", "Bibliothèque & Historique", "library", "library", "alerte notification sortie episode diffusion airing", rowTag = "settings_airing_notifications_switch"),

        // Extensions & dépôts
        SettingSearchEntry("ext_auto_update", "Mise à jour auto des extensions sur Wi-Fi", "Extensions & dépôts", "sources", "sources", "mise a jour automatique extension wifi arriere plan", rowTag = "settings_ext_auto_update_switch"),
        SettingSearchEntry("ext_nsfw", "Afficher ou masquer les sources 18+", "Extensions & dépôts", "sources", "sources", "nsfw adulte 18+ masquer afficher source sensible", rowTag = "settings_ext_nsfw_switch"),
        SettingSearchEntry("ext_unhide", "Tout réafficher (sources masquées)", "Extensions & dépôts", "sources", "sources", "reafficher masquer source cachee restaurer", rowTag = "settings_sources_show_all"),

        // Confidentialité & maintenance — réglages unitaires
        SettingSearchEntry("data_screenshots", "Bloquer les captures d'écran", "Confidentialité & Maintenance", "data", "data", "capture ecran screenshot bloquer flag secure confidentialite", rowTag = "settings_block_capture_switch"),
        SettingSearchEntry("data_auto_update", "Mise à jour automatique de l'application", "Diagnostic & projet", "about", "about", "mise a jour application version nouvelle avertir", rowTag = "settings_check_update_row"),
        SettingSearchEntry("data_auto_backup", "Sauvegarde automatique (interne)", "Confidentialité & Maintenance", "data", "data", "sauvegarde automatique documents interne periodique", rowTag = "settings_auto_local_backup_switch"),
        SettingSearchEntry("data_backup_folder", "Dossier de sauvegarde personnalisé", "Confidentialité & Maintenance", "data", "data", "dossier sauvegarde personnalise saf emplacement", rowTag = "settings_backup_custom_folder_row"),
        SettingSearchEntry("data_diagnostics", "Diagnostics, journal d'erreurs & traces en direct", "Confidentialité & Maintenance", "data", "data", "diagnostic journal erreur log plantage crash trace realme", rowTag = "settings_open_diagnostics_row"),
        SettingSearchEntry("data_export_diag", "Exporter les diagnostics (.txt)", "Confidentialité & Maintenance", "data", "data", "exporter diagnostic txt journal appareil fichier", rowTag = "settings_export_logs_txt_row"),
        SettingSearchEntry("data_debug_overlay", "Overlay debug flottant", "Diagnostic & projet", "about", "about", "overlay debug flottant developpeur fps", rowTag = "settings_floating_debug_switch"),
        SettingSearchEntry("data_clear_cache", "Vider les caches", "Confidentialité & Maintenance", "data", "data", "vider cache nettoyer espace image memoire", rowTag = "settings_clear_cache_row"),
        SettingSearchEntry("data_clear_partial", "Supprimer les téléchargements incomplets", "Confidentialité & Maintenance", "data", "data", "supprimer incomplet partiel telechargement echoue nettoyer", rowTag = "settings_clear_partial_row"),
        SettingSearchEntry("data_reset", "Revenir aux paramètres par défaut", "Confidentialité & Maintenance", "data", "data", "reinitialiser reset defaut usine effacer reglages", rowTag = "settings_reset_defaults_row"),
        SettingSearchEntry("data_source_code", "Code de l'application & extensions sur GitHub", "Confidentialité & Maintenance", "about", "about", "github code source depot licence open source"),
        SettingSearchEntry("subtitle_api_keys", "Clés API sous-titres & traduction (secrets)", "Lecteur vidéo", "playback", "extra", "cle api key wyzie opensubtitles subdl subsource betaseries deepl libretranslate secret mot de passe", rowTag = "settings_subtitle_keys_card", sensitive = true),
        SettingSearchEntry("player_shaders", "Shaders & chaînes d'effets (.glsl)", "Lecteur vidéo", "playback", "shaders", "shader glsl chaine effet image importer"),
        SettingSearchEntry("ext_priority", "Priorité des sources & ordre de recherche", "Extensions & dépôts", "sources", "sources", "priorite ordre source classement langue lecture telechargement"),
        SettingSearchEntry("ext_health", "Santé des sources (test de disponibilité)", "Extensions & dépôts", "sources", "sources", "sante source test panne lenteur disponibilite diagnostic extension"),
        SettingSearchEntry("dl_permissions_sd", "Autorisations & carte SD", "Téléchargements & réseau", "downloads", "downloads", "autorisation permission carte sd stockage acces dossier", rowTag = "downloads_storage_permissions"),
        SettingSearchEntry("data_pin", "Code de verrouillage de l'application (secret)", "Données & confidentialité", "data", "data", "pin code verrouillage secret mot de passe deverrouiller", rowTag = "settings_applock_row", sensitive = true),
        SettingSearchEntry("interface_preview", "Aperçu des styles : cartes, historique, barre, lecteur", "Interface & disposition", "interface", "layout", "apercu preview style carte historique reprise barre lecteur atelier voir avant", rowTag = "workshop_card", hasPreview = true),
        // §chantier-L : découvertes locales opt-in + serveur personnel + code d'apparence
        SettingSearchEntry("integration_compass", "Boussole de reprise & budget temps", "Bibliothèque & Historique", "library", "library", "boussole reprise budget temps minutes hors ligne local", rowTag = "integration_compass_switch", hasPreview = true),
        SettingSearchEntry("integration_memories", "Souvenirs de visionnage", "Bibliothèque & Historique", "library", "library", "souvenirs il y a un an anniversaire oubliee historique local", rowTag = "integration_memories_switch"),
        SettingSearchEntry("integration_weekly_goal", "Objectif hebdomadaire de visionnage", "Bibliothèque & Historique", "library", "library", "objectif hebdomadaire semaine titres progression"),
        SettingSearchEntry("integration_dynamic_categories", "Catégories dynamiques de bibliothèque", "Bibliothèque & Historique", "library", "library", "categories dynamiques rattraper telecharges pause regles", rowTag = "integration_dynamic_categories_switch"),
        SettingSearchEntry("integration_spoiler", "Bouclier anti-spoiler gradué", "Bibliothèque & Historique", "library", "library", "spoiler anti-spoiler voile synopsis affiche forteresse", hasPreview = true),
        SettingSearchEntry("integration_trust", "Confiance expliquée des sources", "Bibliothèque & Historique", "library", "library", "confiance source sante raisons local extension", rowTag = "integration_trust_switch"),
        SettingSearchEntry("integration_for_you", "Rangée Pour vous en bibliothèque", "Bibliothèque & Historique", "library", "library", "pour vous suggestions recommandations genres bibliotheque", rowTag = "integration_for_you_library"),
        SettingSearchEntry("personal_server", "Serveur personnel : connexion et lecture", "Téléchargements & réseau", "downloads", "downloads", "jellyfin serveur personnel local nas adresse cle api", rowTag = "personal_server_url", sensitive = true),
        SettingSearchEntry("appearance_code", "Code d'apparence & ADN d'interface", "Interface & disposition", "interface", "layout", "code apparence adn style partager importer theme accent", rowTag = "appearance_code_copy", hasPreview = true),
        SettingSearchEntry("logo_scale", "Taille du logo dans l'interface", "Thème & couleurs", "look", "look", "logo taille echelle apercu interface", rowTag = "logo_scale_slider", hasPreview = true),
        // §13-E : matériaux visuels + bilan extensions, en mots simples.
        SettingSearchEntry("materials_studio", "Matériaux : verre liquide, dépoli, néon, aurora, AMOLED", "Thème & couleurs", "look", "look", "materiau verre liquide glass depoli neon aurora mesh amoled transparent reflet flou contraste lisible eco performance apercu avant apres", rowTag = "materials_studio_card", hasPreview = true),
        SettingSearchEntry("glass_fine", "Voile du verre & assombrissement derrière le texte", "Thème & couleurs", "look", "look", "verre voile assombrissement scrim overlay lisibilite texte fond clair", rowTag = "material_glass_scrim_slider", hasPreview = true),
        SettingSearchEntry("about_diag", "Mises à jour GitHub & journal technique", "À propos & Diagnostic", "about", "about", "mise a jour github journal log erreur diagnostic version"),
        // §tranche15-E : notifications, widgets, profils, serveur en lecture.
        SettingSearchEntry("notif_center", "Notifications : horaire calme, rappel, regroupement", "Bibliothèque & Historique", "library", "library", "notification horaire calme nuit silence rappel avant sortie regrouper resume extensions sauvegarde", rowTag = "notif_group_switch"),
        SettingSearchEntry("widgets_home", "Widgets d'écran d'accueil : thème et lignes", "Bibliothèque & Historique", "library", "library", "widget ecran accueil reprendre nouveaux episodes telechargements raccourcis theme clair sombre transparent lignes", rowTag = "widget_updated_switch", hasPreview = true),
        SettingSearchEntry("personal_server_library", "Bibliothèque du serveur personnel (lecture)", "Téléchargements & réseau", "downloads", "downloads", "serveur personnel bibliotheque lecture film serie episode reprise progression nas local", rowTag = "personal_server_open", sensitive = true),
        SettingSearchEntry("profiles_privacy", "Profils : vie privée, incognito, enfant", "Bibliothèque & Historique", "library", "library", "profil enfant incognito vie privee notifications generique code pin dupliquer", rowTag = "profile_privacy_toggle", sensitive = true),
        SettingSearchEntry("tracker_capabilities", "Comptes de suivi : ce que chaque service synchronise", "Comptes & suivi", "trackers", "trackers", "tracker compte suivi progression note import liste capacites service", sensitive = true),
        SettingSearchEntry("ext_settings_types", "Réglages d'extension : curseurs, choix multiples, réinitialiser", "Extensions & dépôts", "sources", "sources", "extension reglage curseur choix multiple categorie reinitialiser defaut source"),
    )

    /**
     * Recherche classée (logique pure, testée) : tous les mots de la requête
     * doivent apparaître (titre, catégorie ou mots-clés, sans accents), puis
     * les résultats sont triés par pertinence — titre exact/préfixe d'abord,
     * puis mots du titre, puis mots-clés — à égalité, titre le plus court
     * (le plus précis) puis ordre du catalogue.
     * Avant, l'ordre de déclaration décidait : « wifi » pouvait remonter un
     * réglage d'extensions avant le réglage Wi-Fi des téléchargements.
     */
    fun search(query: String, limit: Int = 24): List<SettingSearchEntry> {
        val tokens = settingsTokens(query)
        if (tokens.isEmpty() || limit <= 0) return emptyList()
        val phrase = tokens.joinToString(" ")
        return entries
            .mapIndexedNotNull { index, item ->
                val title = normalizeSettingsText(item.title)
                val haystack = normalizeSettingsText(
                    "${item.title} ${item.categoryLabel} ${item.keywords}",
                )
                // §13-E : synonymes en mots simples (« nuit » trouve
                // sombre/AMOLED, « son » trouve audio…). Un mot est
                // satisfait par lui-même ou par un de ses synonymes ;
                // les correspondances directes gardent le meilleur score.
                val synonyms = dev.endlesssea.app.max13e.SettingsSynonyms.map
                fun tokenMatches(token: String, text: String): Boolean =
                    token in text || synonyms[token].orEmpty().any {
                        dev.endlesssea.app.max13e.SettingsSynonyms.normalize(it) in text
                    }
                if (!tokens.all { tokenMatches(it, haystack) }) return@mapIndexedNotNull null
                val score = when {
                    title == phrase -> 0
                    title.startsWith(phrase) -> 1
                    phrase in title -> 2
                    tokens.all { it in title } -> 3
                    tokens.any { it in title } -> 4
                    tokens.all { tokenMatches(it, title) } -> 5
                    else -> 6
                }
                Triple(score, title.length, item) to index
            }
            .sortedWith(compareBy({ it.first.first }, { it.first.second }, { it.second }))
            .map { it.first.third }
            .distinctBy { it.id }
            .take(limit)
    }
}
