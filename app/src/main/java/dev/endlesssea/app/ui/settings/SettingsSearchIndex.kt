package dev.endlesssea.app.ui.settings

import java.text.Normalizer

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
)

object SettingsSearchIndex {

    val entries: List<SettingSearchEntry> = listOf(
        // Look & Theme
        SettingSearchEntry("theme_mode", "Mode d'affichage (Système / Clair / Sombre / AMOLED)", "Interface & Thème", "look", "look", "theme amoled oled clair sombre nuit contraste"),
        SettingSearchEntry("palette", "Material You, palettes M3, contraste & couleur personnalisée", "Interface & Thème", "look", "look", "palette abysse bleu material you dynamic color accent hex vibrant expressive monochrome contraste"),
        SettingSearchEntry("liquid_glass", "Verre liquide, flou et halos (Liquid Glass)", "Interface & Thème", "look", "look", "verre liquide glass flou blur halo glow liseres"),
        SettingSearchEntry("bg_image", "Image d'arrière-plan & opacité", "Interface & Thème", "look", "look", "fond image background wallpaper dim"),
        SettingSearchEntry("font_id", "Police & contour des textes", "Interface & Thème", "look", "look", "police typographie outfit rubik lora contour"),
        SettingSearchEntry("floating_bar", "Barre de navigation flottante & onglets", "Interface & Thème", "look", "layout", "barre flottante onglet demarrage start tab"),
        SettingSearchEntry("interface_style", "Style d'interface global (Endless Sea / Épuré M3 / Minimal)", "Interface & Thème", "look", "look", "style interface epure material 3 minimal sans encombrement"),
        SettingSearchEntry("card_style", "Style des cartes, historique & carrousel", "Interface & Thème", "look", "layout", "carte portrait vitrine moderne affiche carrousel pour vous"),
        SettingSearchEntry("ui_language", "Langue de l'application", "Interface & Thème", "look", "language", "langue francais english espanol traduction"),

        // Player: lecture
        SettingSearchEntry("megaskip", "MegaSkip & saut automatique (AniSkip / IntroDB)", "Lecteur, HDR & Image", "playback", "lecture", "megaskip aniskip introdb theintrodb intro outro recap generique"),
        SettingSearchEntry("player_gestures", "Gestes, luminosité, orientation & statistiques", "Lecteur, HDR & Image", "playback", "lecture", "geste luminosite pinch zoom orientation stats"),
        SettingSearchEntry("player_speed", "Vitesse par défaut & lecture privée", "Lecteur, HDR & Image", "playback", "lecture", "vitesse reprise resume prive confirmer"),

        // Player: decodeur
        SettingSearchEntry("decoder_profile", "Profil player, décodeur HW/HW+ & MediaCodec embed", "Lecteur, HDR & Image", "playback", "decodeur", "decodeur mediacodec hw+ profile fast high quality"),
        SettingSearchEntry("gpu_next_vulkan", "gpu-next, Vulkan expérimental & import de trames", "Lecteur, HDR & Image", "playback", "decodeur", "vulkan gpu-next opengl pbo frame import"),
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
        SettingSearchEntry("dl_storage", "Dossier SAF / carte SD & connexions parallèles", "Téléchargements & Réseau", "downloads", "downloads", "dossier stockage sd saf segments connexions"),
        SettingSearchEntry("dl_wifi_strict", "Profils WorkManager, Wi-Fi strict, batterie min, stockage & charge", "Téléchargements & Réseau", "downloads", "downloads", "workmanager wifi donnees mobiles batterie charge stockage profil horaire planification"),
        SettingSearchEntry("dl_torrents", "Torrents sur mobile, TorrServer, DHT & PEX", "Téléchargements & Réseau", "downloads", "downloads", "torrent torrserver dht pex mobile"),
        SettingSearchEntry("dl_dns_proxy", "DNS DoH, Proxy HTTP/SOCKS & User-Agent personnalisé", "Téléchargements & Réseau", "downloads", "downloads", "dns doh cloudflare google mullvad proxy socks http user-agent"),
        SettingSearchEntry("dl_shares", "Partages réseau (SMB / FTP / SFTP / WebDAV)", "Téléchargements & Réseau", "downloads", "downloads", "smb ftp sftp webdav partage reseau nas"),
        SettingSearchEntry("dl_media_servers", "Serveurs médias (Jellyfin, Seerr, Navidrome, Syncplay)", "Téléchargements & Réseau", "downloads", "downloads", "jellyfin seerr navidrome audiobookshelf syncplay"),

        // Library
        SettingSearchEntry("lib_merge_local", "Fusion bibliothèque locale & en ligne", "Bibliothèque & Historique", "library", "library", "fusion local en ligne bibliotheque historique caches"),
        SettingSearchEntry("lib_genres_tmdb", "Genres, alertes de diffusion, suivi auto & TMDB", "Bibliothèque & Historique", "library", "library", "genre alerte airing tmdb statistique"),

        // External / Other doors
        SettingSearchEntry("ext_catalog", "Dépôts d'extensions, modules .esx & catalogue", "Extensions & Dépôts", "sources", "sources", "extension depot repo repository .esx mise a jour source"),
        SettingSearchEntry("ext_repo_add", "Ajouter ou synchroniser un dépôt d'extensions", "Extensions & Dépôts", "sources", "sources", "ajouter depot synchroniser url index json github .esx"),
        SettingSearchEntry("dl_storage_reset", "Réinitialiser le dossier de stockage par défaut", "Téléchargements & Réseau", "downloads", "downloads", "reinitialiser dossier stockage defaut movies endlesssea"),
        SettingSearchEntry("trackers_11", "Trackers : LocalList, AniList, MAL, Kitsu, Trakt, TMDB…", "Comptes & suivi", "trackers", "trackers", "locallist anilist mal myanimelist kitsu shikimori simkl trakt bangumi mangaupdates mangabaka tmdb"),
        SettingSearchEntry("security_privacy", "Code PIN, blocage captures, contenu 18+, analytique Opt-In & reset", "Confidentialité & Maintenance", "data", "data", "pin verrouillage capture nsfw 18+ analytique opt-in diagnostics stats extension vider cache reset"),
        SettingSearchEntry("data_backup", "Sauvegarde et restauration JSON (bibliothèque, historique, sources)", "Confidentialité & Maintenance", "data", "data", "sauvegarde backup export import json restaurer fusionner bibliotheque historique"),
        SettingSearchEntry("about_diag", "Mises à jour GitHub & journal technique", "À propos & Diagnostic", "about", "about", "mise a jour github journal log erreur diagnostic version"),
    )

    fun search(query: String): List<SettingSearchEntry> {
        val clean = normalize(query).trim()
        if (clean.isBlank()) return emptyList()
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        return entries.filter { item ->
            val haystack = normalize("${item.title} ${item.categoryLabel} ${item.keywords}")
            tokens.all { tok -> tok in haystack }
        }
    }

    private fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
}
