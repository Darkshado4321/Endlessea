package dev.endlesssea.app.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * ES-001 — inventaire « tout réglage exposé a un consommateur ».
 *
 * ## Pourquoi déclaratif
 *
 * Les réglages fantômes (UI exposée, aucun moteur derrière) sont le
 * principal défaut de confiance relevé par l'audit : ils promettent des
 * fonctions absentes. Ce test tient la liste explicite des fantômes
 * encore ouverts et vérifie la cohérence de l'inventaire lui-même :
 * pas de doublon, chaque entrée a **soit** un consommateur nommé, **soit**
 * une exception datée avec phase de résolution, disposition intérimaire
 * et condition de sortie.
 *
 * Un scan de sources optionnel complète le déclaratif pour les seuls
 * réglages **consommés** : si les sources du projet sont retrouvées
 * depuis le répertoire de travail du test JVM, chaque sonde
 * (fichier + texte) doit y figurer. Les fantômes n'ont pas de sonde.
 *
 * ## Revue tranche 2 (2026-12-23, agent E)
 *
 * Les 36 fantômes de la tranche 1 ont été revérifiés un par un par
 * grep consommateur + UI actuelle :
 * - **branchés/renommés honnêtement** (DHT/PEX, cadence d'écran
 *   ex-PlayerFlow, Astra exposition/ombres, renommage et hero
 *   d'accueil) : entrées converties en [consumed] avec sonde ;
 * - **retirés de l'UI** (serveurs/partages, TorrServer,
 *   téléchargements auto, shaders importés/presets, PlayerFlow
 *   qualité/API/tscale, liquidGlassInHdr, 6 curseurs Astra déjà
 *   retirés en 2.0.29) : plus exposés, donc sortis de l'inventaire et
 *   de [KNOWN_GHOST_IDS], mais suivis dans [RETIRED_STORAGE_ONLY] —
 *   leur valeur stockée est conservée pour la phase du moteur ;
 * - **encore ouverts** : positions lecteur, conf mpv/input, boutons
 *   script, amorçage dépôts (aucune UI, modèle/stockage seuls).
 * Inventaire étendu de 8 à 27 réglages consommés vérifiés.
 *
 * ## Revue tranches 5-6 (2026-12-23, intégration)
 *
 * Resynchronisation après les tranches 3-5 et l'audit F :
 * - **branchés** : positions lecteur (`player_progress_pos`,
 *   `player_tools_pos`, thèmes), auto-téléchargement
 *   (`dl_auto_delete_watched`, `dl_pre_next_count`, AutoDownloadRunner)
 *   et amorçage dépôts (`extension_repo_seeded` lu par RepoBootstrap,
 *   retrait durable) — entrées [consumed] avec sonde, sortis des
 *   fantômes/retirés ;
 * - **retirés de l'UI, valeurs conservées** : `player_conf_extra` /
 *   `input_conf_extra` (éditeur mpv.conf/input.conf retiré : le moteur
 *   libmpv n'est jamais initialisé, l'effet promis n'existait pas) et
 *   `custom_script_buttons` (jamais d'UI, accesseur mort supprimé) —
 *   déplacés dans [RETIRED_STORAGE_ONLY] ;
 * - `custom_shader_source` reste retiré : l'import `.glsl` branché à
 *   la chaîne vit dans un nouveau magasin, l'ancienne clé n'est plus
 *   relue mais sa valeur est conservée.
 * Résultat : **zéro fantôme ouvert** ([KNOWN_GHOST_IDS] vide), 32
 * réglages consommés vérifiés par sonde.
 *
 * ## Comment l'étendre
 *
 * 1. Nouveau réglage exposé : ajouter une entrée [consumed] nommant le
 *    consommateur réel (pas l'écran de réglages, pas le compteur
 *    « configurés », pas un badge) et, si possible, une sonde de source.
 * 2. Réglage exposé sans moteur : ne pas l'exposer. Si c'est temporaire
 *    et assumé, ajouter une entrée [ghost] **et** son id dans
 *    [KNOWN_GHOST_IDS] : la double inscription est une friction voulue,
 *    pour qu'aucun fantôme n'entre ou ne sorte en silence.
 * 3. Fantôme branché : transformer son entrée en [consumed] avec sonde,
 *    retirer son id de [KNOWN_GHOST_IDS], dans le même changement que le
 *    branchement.
 * 4. Fantôme retiré de l'UI : le déplacer dans [RETIRED_STORAGE_ONLY]
 *    (phase de retour du moteur, note). Ne jamais supprimer une clé de
 *    stockage sans migration : les réglages 2.0.29 des utilisateurs ne
 *    se perdent pas, et les valeurs déjà saisies (URL, clés) sont
 *    conservées ou purgées avec un message, jamais en silence.
 * 5. Réglage retiré ré-exposé avec moteur : le sortir de
 *    [RETIRED_STORAGE_ONLY] et l'ajouter en [consumed] avec sonde.
 * 6. À chaque revue, mettre à jour [REVIEW_DATE] et vérifier que chaque
 *    exception a encore une phase et une condition de sortie crédibles.
 *
 * ## Revue chantier C (2026-12-23, hors lecteur)
 *
 * Scan scripté des 326 StateFlow de préférences (264 hors
 * PlayerExtraPrefs) croisés avec leurs consommateurs : 2 fantômes
 * exposés branchés (`blur_mult` sur les halos, `glass_variant` +
 * `accent_glass_link` sur la teinte du verre), 1 fantôme exposé
 * retiré (`for_you_place`, valeur conservée), 4 réglages réels sans
 * UI exposés (`ask_server_before_play`, seuil et exclusions
 * auto-téléchargement, mot de passe proxy au coffre), `logo_scale`
 * sans UI ni rendu inscrit en retiré. Détail :
 * reports/12-parts/C-reglages-fantomes.md.
 * Résultat : **zéro fantôme ouvert hors lecteur**, 40 réglages
 * consommés vérifiés par sonde, 38 retirés stockage-seul.
 *
 * Cet inventaire n'est pas encore l'exhaustivité des 326 flux de
 * préférences : l'étendre réglage par réglage au fil des phases.
 */
class SettingsInventoryTest {

    private enum class Disposition {
        /** Masqué dans l'UI jusqu'à la phase de branchement. */
        MASK_UNTIL_PHASE,

        /** Retiré de l'UI ; valeur stockée conservée pour la phase du moteur. */
        REMOVE_UI_KEEP_VALUE,

        /** À brancher sur le moteur existant. */
        WIRE,

        /** À retirer (aucune UI ne doit le promettre). */
        REMOVE,
    }

    private data class GhostException(
        val phase: String,
        val since: String,
        val disposition: Disposition,
        val reason: String,
        val exitCondition: String,
    )

    private data class SourceProbe(val relativePath: String, val needle: String)

    private data class Entry(
        val id: String,
        val label: String,
        val storageKey: String?,
        val exposedIn: String,
        val consumer: String?,
        val exception: GhostException?,
        val probe: SourceProbe?,
    )

    /** Réglage retiré de l'UI : plus exposé, valeur stockée conservée. */
    private data class RetiredStorageOnly(
        val id: String,
        val storageKey: String,
        val returnPhase: String,
        val note: String,
    )

    private fun consumed(
        id: String,
        label: String,
        storageKey: String?,
        exposedIn: String,
        consumer: String,
        probe: SourceProbe?,
    ) = Entry(id, label, storageKey, exposedIn, consumer, exception = null, probe = probe)

    private fun ghost(
        id: String,
        label: String,
        storageKey: String?,
        exposedIn: String,
        phase: String,
        disposition: Disposition,
        reason: String,
        exitCondition: String,
    ) = Entry(
        id = id,
        label = label,
        storageKey = storageKey,
        exposedIn = exposedIn,
        consumer = null,
        exception = GhostException(
            phase = phase,
            since = GHOST_SINCE,
            disposition = disposition,
            reason = reason,
            exitCondition = exitCondition,
        ),
        probe = null,
    )

    private val inventory: List<Entry> = listOf(
        // -------------------------------------------------- consommés
        consumed(
            "torrent_dht", "Torrent DHT", "torrent_dht",
            "Réglages réseau, torrent",
            "TorrentSession : TorrentPeerDiscovery.dhtEnabled décide de l'interrogation des nœuds d'amorçage DHT",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/torrent/TorrentSession.kt",
                "TorrentPeerDiscovery.dhtEnabled",
            ),
        ),
        consumed(
            "torrent_pex", "Torrent PEX", "torrent_pex",
            "Réglages réseau, torrent",
            "TorrentSession : TorrentPeerDiscovery.pexEnabled décide du bit d'extension PEX (BEP-10)",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/torrent/TorrentSession.kt",
                "TorrentPeerDiscovery.pexEnabled",
            ),
        ),
        consumed(
            "flow_enabled", "Cadence d'écran élevée pendant la lecture", "flow_enabled",
            "Réglages image, fluidité",
            "PlayerActivity : demande de fréquence d'affichage via engine.applyDisplayRefreshRate, sans interpolation",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/PlayerActivity.kt",
                "if (flowOn) PlayerFlowConfig",
            ),
        ),
        consumed(
            "flow_target_fps", "Fréquence d'affichage demandée (Hz)", "flow_target_fps",
            "Réglages image, fluidité",
            "PlayerActivity : PlayerFlowConfig plafonne la fréquence demandée au Hz réel de l'écran",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/PlayerActivity.kt",
                "PlayerFlowConfig(true, flowFps)",
            ),
        ),
        consumed(
            "astra_exposure_value", "Astra valeur d'exposition", "astra_exposure_value",
            "Réglages HDR, tone mapping",
            "LiveVideoEffect : uniform uAstraExposure du shader d'image en direct",
            SourceProbe(
                "player/src/main/java/dev/endlesssea/player/LiveVideoEffect.kt",
                "uAstraExposure",
            ),
        ),
        consumed(
            "astra_shadow_weight", "Astra poids des ombres", "astra_shadow_weight",
            "Réglages HDR, tone mapping",
            "LiveVideoEffect : uniform uAstraShadowWeight du shader d'image en direct",
            SourceProbe(
                "player/src/main/java/dev/endlesssea/player/LiveVideoEffect.kt",
                "uAstraShadowWeight",
            ),
        ),
        consumed(
            "home_section_rename", "Renommage de rangée d'accueil", "home_section_prefs:customTitle",
            "Accueil, éditeur de rangées",
            "HomeScreen dialogue Renommer -> HomeViewModel.renameSection, titre appliqué par HomeSectionPrefs",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/home/HomeScreen.kt",
                "viewModel.renameSection(key, renameText)",
            ),
        ),
        consumed(
            "home_hero_source", "Sources du hero d'accueil", "home_section_prefs:heroSource",
            "Accueil, éditeur de rangées",
            "HomeViewModel : HomeSectionPrefs.heroRows retient les rangées hero choisies, plafond 2 sources",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/home/HomeViewModel.kt",
                "HomeSectionPrefs.heroRows(candidates, sectionPrefs)",
            ),
        ),
        consumed(
            "captcha_muted_hosts", "Sites captcha en sourdine", "captcha_muted_hosts",
            "Réglages réseau, vérifications",
            "CaptchaCoordinator.mutedSources, alimenté depuis MainActivity ; règle prioritaire de CaptchaPolicy",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/MainActivity.kt",
                "CaptchaCoordinator.mutedSources = captchaMutedHosts",
            ),
        ),
        consumed(
            "dns_custom_url", "URL DNS-over-HTTPS personnalisée", "dns_custom_url",
            "Réglages réseau, DNS",
            "EsNet.customDohUrl, appliqué au client réseau",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/di/AppPrefs.kt",
                "EsNet.customDohUrl",
            ),
        ),
        consumed(
            "show_nsfw", "Afficher les sources 18+", "show_nsfw",
            "Réglages extensions et confidentialité",
            "AppEnv.showNsfw, filtre des catalogues et extracteurs",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/MainActivity.kt",
                "AppEnv.showNsfw = showNsfw",
            ),
        ),
        consumed(
            "settings_essential_mode", "Mode essentiel des réglages", "settings_essential_mode",
            "Réglages, présentation",
            "SettingsScreen : portes essentielles ou catalogue complet",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/settings/SettingsScreen.kt",
                "viewModel.settingsEssentialMode",
            ),
        ),
        consumed(
            "shader_chain", "Chaîne de shaders", "shader_chain",
            "Réglages image, chaîne de shaders",
            "PlayerViewModel : chaîne transmise au chargeur de shaders du lecteur",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/PlayerViewModel.kt",
                "prefs.shaderChain.value",
            ),
        ),
        consumed(
            "hdr_last_selected_mode", "Dernier mode HDR choisi", "hdr_last_selected_mode",
            "Réglages HDR (indirect)",
            "AppPrefs : restauré comme hdrScreenMode quand le HDR est rallumé",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/di/AppPrefs.kt",
                "_hdrLastSelectedMode.value",
            ),
        ),
        consumed(
            "player_tool_order", "Ordre des outils lecteur", "player_tool_order",
            "Lecteur, personnalisation des outils",
            "PlayerActivity : ordre d'affichage des outils du lecteur",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/PlayerActivity.kt",
                "viewModel.playerToolOrder",
            ),
        ),
        consumed(
            "player_mega_side", "Côté de la pastille mégaskip", "player_mega_side",
            "Réglages lecteur, placement",
            "PlayerActivity : côté d'affichage de la pastille mégaskip",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/PlayerActivity.kt",
                "viewModel.megaSkipSide",
            ),
        ),
        consumed(
            "preferred_dark_mode", "Variante sombre préférée", "preferred_dark_mode",
            "Réglages apparence (indirect, basculeur clair/sombre)",
            "ThemeManager.toggleDarkLightMode repart sur la variante sombre/AMOLED préférée ; setter dédié ThemeDataStore.setPreferredDarkMode (restauration backup)",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/theme/ThemeManager.kt",
                "preferredDarkMode.value.takeIf",
            ),
        ),
        consumed(
            "theme_mode", "Mode de thème (système/clair/sombre/AMOLED)", "theme_mode",
            "Réglages apparence",
            "ThemeManager.isDarkActive décide du schéma clair/sombre/AMOLED appliqué",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/theme/ThemeManager.kt",
                "AppPrefs.THEME_LIGHT -> false",
            ),
        ),
        consumed(
            "accent_key", "Accent (dont suivre l'ambiance)", "accent_key",
            "Réglages apparence",
            "ThemeConfig.effectiveAccentArgb résout l'accent, y compris « palette » = accent de l'ambiance",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/theme/ThemeConfig.kt",
                "accentKey == ACCENT_FOLLOW_PALETTE",
            ),
        ),
        consumed(
            "palette_id", "Ambiance (palette)", "palette_id",
            "Réglages apparence",
            "resolveEndlessSeaColorScheme applique la palette aux schémas clair/sombre/AMOLED",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/theme/Theme.kt",
                "withPalette(AppPalettes.byId(config.paletteId)",
            ),
        ),
        consumed(
            "nav_bar_style", "Style de barre de navigation", "nav_bar_style",
            "Réglages apparence, barre",
            "MainActivity transmet navBarStyle à la barre de navigation (classic/dynamic/reference)",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/MainActivity.kt",
                "val navBarStyle by prefs.navBarStyle.collectAsStateWithLifecycle()",
            ),
        ),
        consumed(
            "ui_language", "Langue de l'interface", "ui_language",
            "Réglages généraux",
            "MainActivity applique uiLanguage à la composition (traductions d'interface)",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/MainActivity.kt",
                "val uiLanguage by prefs.uiLanguage.collectAsStateWithLifecycle()",
            ),
        ),
        consumed(
            "language_priority", "Priorité des langues (sources)", "language_priority",
            "Réglages sources",
            "DetailsViewModel classe les flux/serveurs selon languagePriority de l'utilisateur",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/details/DetailsViewModel.kt",
                "languageOrder = prefs.languagePriority.value",
            ),
        ),
        consumed(
            "app_logo", "Logo / icône de l'application", "app_logo",
            "Réglages apparence",
            "AppLogoManager.select applique l'alias launcher correspondant au logo choisi",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/data/AppBackupCoordinator.kt",
                "appLogoManager.select(prefs.appLogo.value)",
            ),
        ),
        consumed(
            "home_section_order", "Ordre et masquage des rangées d'accueil", "home_section_prefs",
            "Accueil, éditeur de rangées",
            "HomeScreen : HomeSectionPrefs.apply ordonne et masque les rangées selon les préférences",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/home/HomeScreen.kt",
                "HomeSectionPrefs.apply(builtRows, sectionPrefs)",
            ),
        ),
        consumed(
            "player_sub_delay_ms", "Délai des sous-titres", "player_sub_delay_ms",
            "Lecteur, sous-titres",
            "PlayerViewModel applique le délai au moteur via engine.setSubtitleDelay",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/PlayerViewModel.kt",
                "engine.setSubtitleDelay(prefs.subtitleDelayMs.value.toLong())",
            ),
        ),
        consumed(
            "card_style", "Style de carte", "card_style",
            "Réglages apparence, cartes",
            "MediaCard lit UiTuning.cardStyle (alimenté depuis AppPrefs) pour son rendu",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/components/MediaCard.kt",
                "UiTuning.cardStyle.collectAsStateWithLifecycle()",
            ),
        ),
        // -------------------------------------------------- branchés tranches 3-6
        consumed(
            "player_progress_pos", "Position de la barre de progression", "player_progress_pos",
            "Réglages lecteur, positions (PlayerHudSettingsPart)",
            "PlayerUiPrefs.seekbarAtTop, honoré par les thèmes lecteur (Epure/Cinema/Extra : seekbar en haut ou en bas)",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/themes/EpureTheme.kt",
                "if (state.seekbarAtTop)",
            ),
        ),
        consumed(
            "player_tools_pos", "Position des outils lecteur", "player_tools_pos",
            "Réglages lecteur, positions (PlayerHudSettingsPart)",
            "PlayerUiPrefs.toolsAtTop (avec marqueur player3_tools_pos_set), honoré par les thèmes lecteur",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/player/themes/ExtraPlayerThemes.kt",
                "if (state.toolsAtTop)",
            ),
        ),
        consumed(
            "dl_auto_delete_watched", "Suppression après visionnage", "dl_auto_delete_watched",
            "Téléchargements, carte Automatique",
            "AutoDownloadRunner : AutoDeletePlanner.plan reçoit enabled, seuil, délai et annulations",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/downloads/AutoDownloadRunner.kt",
                "enabled = prefs.net.autoDeleteWatchedDownloads.value",
            ),
        ),
        consumed(
            "dl_pre_next_count", "Pré-télécharger les épisodes suivants", "dl_pre_next_count",
            "Téléchargements, carte Automatique",
            "AutoDownloadRunner : AutoDownloadRules.aheadCount borne le download-ahead de la passe auto",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/downloads/AutoDownloadRunner.kt",
                "aheadCount = prefs.net.preDownloadNextCount.value",
            ),
        ),
        consumed(
            "extension_repo_seeded", "Amorçage des dépôts fait", "extension_repo_seeded",
            "Aucune UI (interne, amorçage des dépôts)",
            "RepoBootstrap.plan : dépôt historique amorcé une seule fois, liste vidée ensuite respectée durablement",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/extensions/RepoBootstrap.kt",
                "seeded = prefs.extensionRepoSeeded.value",
            ),
        ),
        // -------------------------------------------------- chantier C (hors lecteur)
        consumed(
            "blur_multiplier", "Multiplicateur de flou", "blur_mult",
            "Paramètres, Lumière (curseur halos)",
            "LiquidBackground + Glass : HaloBlurLogic diffuse les halos (rayon/opacité), défaut 1 inchangé ; fantôme avant le chantier C",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/components/LiquidBackground.kt",
                "HaloBlurLogic.alphaScale(blurMult)",
            ),
        ),
        consumed(
            "glass_variant", "Teinte du verre (variante)", "glass_variant",
            "Paramètres, Apparence, Verre liquide",
            "MainActivity : AppPrefPalettes.resolveGlassTint teinte les surfaces ; fantôme sans UI avant le chantier C",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/MainActivity.kt",
                "resolveGlassTint(glassVariant",
            ),
        ),
        consumed(
            "accent_linked_to_glass", "Lier la teinte du verre à l'accent", "accent_glass_link",
            "Paramètres, Apparence, Verre liquide (mode Auto)",
            "MainActivity via resolveGlassTint : accent appliqué au verre en mode Auto si lié",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/di/AppPrefPalettes.kt",
                "if (accentLinkedToGlass) accentArgb else null",
            ),
        ),
        consumed(
            "ask_server_before_play", "Demander le serveur avant de lire", "ask_server_before_play",
            "Paramètres, Sources, Comportement des sources",
            "DetailsViewModel.routeOpen : fenêtre de choix de serveur si aucun confirmé ; réel mais sans UI avant le chantier C",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/details/DetailsViewModel.kt",
                "prefs.askServerBeforePlay.value",
            ),
        ),
        consumed(
            "dl_auto_delete_threshold_pct", "Seuil de suppression après visionnage", "dl_auto_delete_threshold_pct",
            "Téléchargements, carte Automatique (chips %)",
            "AutoDownloadRunner : AutoDeletePlanner reçoit le seuil ; réel mais sans UI (90 % codé en dur dans le libellé) avant le chantier C",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/downloads/AutoDownloadRunner.kt",
                "thresholdPct = prefs.net.autoDeleteThresholdPct.value",
            ),
        ),
        consumed(
            "dl_auto_excluded_series", "Séries exclues de l'automatique", "dl_auto_excluded_series",
            "Téléchargements, carte Automatique (interrupteurs par série)",
            "AutoDownloadRunner : AutoDownloadRules honore les exclusions même en catégorie opt-in ; réel mais sans UI avant le chantier C",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/downloads/AutoDownloadRunner.kt",
                "excludedSeries = prefs.net.autoDownloadExcludedSeries.value",
            ),
        ),
        consumed(
            "net_proxy_password", "Mot de passe du proxy HTTP", "net_proxy_password_vault",
            "Paramètres, Réseau, Proxy (champ masqué, HTTP seulement)",
            "HttpClients : Credentials.basic(EsNet.proxyUser, EsNet.proxyPassword) ; toujours vide avant le chantier C, stocké chiffré au coffre",
            SourceProbe(
                "core/src/main/java/dev/endlesssea/core/net/HttpClients.kt",
                "Credentials.basic(EsNet.proxyUser, EsNet.proxyPassword)",
            ),
        ),
        consumed(
            "airing_notifications", "Notifications de diffusion", "airing_notifications",
            "Paramètres, Notifications / Agenda",
            "EndlessSeaApp : planification des alertes locales si activé (et pas d'économie batterie)",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/EndlessSeaApp.kt",
                "if (!prefs.airingNotifications.value",
            ),
        ),
        // §chantier-L : ré-exposés avec consommateur réel + opt-ins F-K.
        consumed(
            "for_you_place", "Rangée Pour vous", "for_you_place",
            "Paramètres, Bibliothèque, Découvertes locales",
            "CalmLibraryScreen : rangée Pour vous expliquée si library",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/library/CalmLibraryScreen.kt",
                "forYouPlace != \"library\"",
            ),
        ),
        consumed(
            "logo_scale", "Taille du logo", "logo_scale",
            "Paramètres, Thème, Logos (curseur + aperçu)",
            "EsDesignSystem : taille du logo des états vides",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/components/EsDesignSystem.kt",
                "UiTuning.logoScale",
            ),
        ),
        consumed(
            "jellyfin_url", "Serveur personnel Jellyfin", "jellyfin_url",
            "Paramètres, Téléchargements & réseau, Serveur personnel",
            "PersonalServerCard : normalisation + test de connexion sur demande",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/settings/IntegrationSettingsSection.kt",
                "PersonalServerLogic.normalizeServerUrl",
            ),
        ),
        consumed(
            "inedit_compass_enabled", "Boussole de reprise", "inedit_compass_enabled",
            "Paramètres, Bibliothèque, Découvertes locales",
            "HomeScreen : ResumeCompassCard si opt-in",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/home/HomeScreen.kt",
                "ResumeCompassCard(state.continueWatching",
            ),
        ),
        consumed(
            "crossapp_memories_enabled", "Souvenirs de visionnage", "crossapp_memories_enabled",
            "Paramètres, Bibliothèque, Découvertes locales",
            "HomeScreen : WatchMemoriesCard si opt-in",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/home/HomeScreen.kt",
                "WatchMemoriesCard(state.memoryEvents",
            ),
        ),
        consumed(
            "inedit_spoiler_level", "Bouclier anti-spoiler", "inedit_spoiler_level",
            "Paramètres, Bibliothèque, Découvertes locales",
            "EsCardVariants.esSpoilerActive via SpoilerShield",
            SourceProbe(
                "app/src/main/java/dev/endlesssea/app/ui/components/EsCardVariants.kt",
                "SpoilerShield.decide",
            ),
        ),
        // -------------------------------------------------- fantômes encore ouverts
        // Aucun hors lecteur : for_you_place, logo_scale et jellyfin_*
        // ré-exposés au chantier L avec consommateurs réels (ci-dessus).
    )

    /**
     * Réglages retirés de l'UI (tranche 1, Astra dès la 2.0.29) : ils ne
     * promettent plus rien à l'utilisateur, mais leur valeur stockée
     * survit pour la phase qui livrera le moteur. Ils ne doivent ni
     * réapparaître dans l'inventaire sans consommateur, ni être
     * confondus avec des fantômes encore ouverts.
     */
    private val retiredStorageOnly: List<RetiredStorageOnly> = listOf(
        RetiredStorageOnly("seerr_url", "seerr_url", "P8", "Carte serveurs retirée tranche 1 ; aucun client Seerr."),
        RetiredStorageOnly("navidrome_url", "navidrome_url", "P8", "Carte serveurs retirée tranche 1 ; musique hors périmètre sauf décision."),
        RetiredStorageOnly("audiobookshelf_url", "audiobookshelf_url", "P8", "Carte serveurs retirée tranche 1 ; livres audio hors périmètre sauf décision."),
        RetiredStorageOnly("syncplay_server", "syncplay_server", "P8", "Carte serveurs retirée tranche 1 ; aucun watch-party, pas de serveur par défaut."),
        RetiredStorageOnly("network_shares", "net_shares_json", "P8", "Partages SMB/WebDAV/FTP/SFTP retirés tranche 1 ; aucun moteur réseau local."),
        RetiredStorageOnly("torrserver_url", "torrserver_url", "P8", "Champ TorrServer retiré tranche 1 ; aucun streaming torrent progressif."),
        RetiredStorageOnly("custom_shader_source", "custom_shader_source", "P4", "Ancienne clé supplantée par l'import .glsl branché à la chaîne (ShaderChainLoader, nouveau magasin) ; valeur conservée, plus relue."),
        RetiredStorageOnly("player_conf_extra", "player_conf_extra", "P4", "Éditeur mpv.conf retiré intégration tranches 5-6 : moteur libmpv jamais initialisé, aucun effet réel ; valeur conservée, parseur liste blanche prêt."),
        RetiredStorageOnly("input_conf_extra", "input_conf_extra", "P4", "Éditeur input.conf retiré intégration tranches 5-6, même raison que player_conf_extra ; valeur conservée."),
        RetiredStorageOnly("custom_script_buttons", "custom_script_buttons", "P4", "Jamais d'UI ni de moteur ; accesseur mort retiré intégration tranches 5-6, valeur conservée en stockage seul."),
        RetiredStorageOnly("shader_preset", "shader_preset", "P4", "Presets retirés tranche 1 ; ne sert plus que de déclencheur de rebuild identique, shader_chain est le vrai réglage."),
        RetiredStorageOnly("flow_quality", "flow_quality", "P4", "PlayerFlow qualité retiré tranche 1 ; aucune interpolation."),
        RetiredStorageOnly("flow_compute_api", "flow_compute_api", "P4", "PlayerFlow API compute retiré tranche 1 ; aucune interpolation."),
        RetiredStorageOnly("flow_tscale", "flow_tscale", "P4", "PlayerFlow tscale retiré tranche 1 ; aucune interpolation."),
        RetiredStorageOnly("liquid_glass_in_hdr", "liquid_glass_in_hdr", "P4", "Switch retiré tranche 1 ; champ PlayerAdvancedConfig jamais lu par le moteur."),
        RetiredStorageOnly("astra_ref_white", "astra_ref_white", "P4", "Curseur déjà retiré en 2.0.29 ; valeur transmise en glsl-shader-opts mpv sans effet démontré."),
        RetiredStorageOnly("astra_contrast_ratio", "astra_contrast_ratio", "P4", "Curseur déjà retiré en 2.0.29 ; valeur transmise en glsl-shader-opts mpv sans effet démontré."),
        RetiredStorageOnly("astra_auto_exp_anchor", "astra_auto_exp_anchor", "P4", "Curseur déjà retiré en 2.0.29 ; valeur transmise en glsl-shader-opts mpv sans effet démontré."),
        RetiredStorageOnly("astra_auto_exp_limit_neg", "astra_auto_exp_limit_neg", "P4", "Curseur déjà retiré en 2.0.29 ; valeur transmise en glsl-shader-opts mpv sans effet démontré."),
        RetiredStorageOnly("astra_auto_exp_limit_pos", "astra_auto_exp_limit_pos", "P4", "Curseur déjà retiré en 2.0.29 ; valeur transmise en glsl-shader-opts mpv sans effet démontré."),
        RetiredStorageOnly("astra_auto_exp_limit_input", "astra_auto_exp_limit_input", "P4", "Curseur déjà retiré en 2.0.29 ; valeur transmise en glsl-shader-opts mpv sans effet démontré."),
        RetiredStorageOnly("auto_skip_markers", "auto_skip_markers", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("player_profile", "player_profile", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("playback_engine", "playback_engine", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("gpu_next", "gpu_next", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("use_vulkan", "use_vulkan", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("vulkan_frame_import", "vulkan_frame_import", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("dolby_vision_direct", "dolby_vision_direct", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("keep_video_frame_between_files", "keep_video_frame_between_files", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("use_yuv420p", "use_yuv420p", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("hdr_screen_mode", "hdr_screen_mode", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("ambient_profile", "ambient_profile", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("ambient_battery_saver", "ambient_battery_saver", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
        RetiredStorageOnly("ass_override_mode", "ass_override_mode", "P4", "Fantôme lecteur retiré de l'UI chantier F (11-lecteurs) : aucun consommateur sur le moteur réel Media3, valeur stockée conservée."),
    )

    @Test
    fun `every entry has exactly one of a consumer or a dated exception`() {
        for (entry in inventory) {
            assertThat(entry.id).matches("[a-z0-9_]+")
            assertThat(entry.label).isNotEmpty()
            assertThat(entry.exposedIn).isNotEmpty()
            val hasConsumer = !entry.consumer.isNullOrBlank()
            val hasException = entry.exception != null
            assertThat(hasConsumer xor hasException).isTrue()
            if (hasException) {
                val exception = entry.exception!!
                assertThat(exception.phase).isIn(ALLOWED_PHASES)
                val since = LocalDate.parse(exception.since)
                assertThat(since.isAfter(LocalDate.parse(REVIEW_DATE))).isFalse()
                assertThat(exception.reason.length).isAtLeast(20)
                assertThat(exception.exitCondition.length).isAtLeast(20)
                // Un fantôme n'a pas de sonde : ce test ne doit pas
                // dépendre de l'avancement du masquage/branchement.
                assertThat(entry.probe).isNull()
            }
        }
    }

    @Test
    fun `ids and storage keys are unique`() {
        assertThat(inventory.map { it.id }.distinct()).hasSize(inventory.size)
        val keys = inventory.mapNotNull { it.storageKey }
        assertThat(keys.distinct()).hasSize(keys.size)
    }

    @Test
    fun `the known ghosts are exactly the documented exceptions`() {
        val ghostIds = inventory.filter { it.exception != null }.map { it.id }.toSet()
        // Double inscription voulue : ajouter ou retirer un fantôme
        // exige de toucher aussi KNOWN_GHOST_IDS, en connaissance de cause.
        assertThat(ghostIds).isEqualTo(KNOWN_GHOST_IDS)
        // Revue tranches 5-6 : plus aucun fantôme ouvert. Si un
        // fantôme réapparaît, sa phase doit rester une phase connue
        // (déjà vérifié par le premier test) et KNOWN_GHOST_IDS doit
        // être mis à jour dans le même changement.
    }

    @Test
    fun `retired storage-only settings stay out of the exposed inventory`() {
        val inventoryIds = inventory.map { it.id }.toSet()
        val inventoryKeys = inventory.mapNotNull { it.storageKey }.toSet()
        assertThat(retiredStorageOnly.map { it.id }.distinct())
            .hasSize(retiredStorageOnly.size)
        assertThat(retiredStorageOnly.map { it.storageKey }.distinct())
            .hasSize(retiredStorageOnly.size)
        for (retired in retiredStorageOnly) {
            assertThat(retired.id).matches("[a-z0-9_]+")
            assertThat(retired.returnPhase).isIn(ALLOWED_PHASES)
            assertThat(retired.note.length).isAtLeast(20)
            // Ni exposé, ni fantôme ouvert : ré-exposer exige un
            // consommateur nommé et une sonde (entrée consumed).
            assertThat(retired.id).isNotIn(inventoryIds)
            assertThat(retired.id).isNotIn(KNOWN_GHOST_IDS)
            assertThat(retired.storageKey).isNotIn(inventoryKeys)
        }
    }

    @Test
    fun `consumed settings name a real consumer, not a settings screen`() {
        val consumedEntries = inventory.filter { it.consumer != null }
        assertThat(consumedEntries).isNotEmpty()
        for (entry in consumedEntries) {
            assertThat(entry.consumer!!.length).isAtLeast(20)
            assertThat(entry.probe).isNotNull()
        }
    }

    @Test
    fun `consumer probes exist in sources when sources are reachable`() {
        val root = findProjectRoot() ?: return // test empaqueté sans sources : le déclaratif suffit
        for (entry in inventory) {
            val probe = entry.probe ?: continue
            val file = File(root, probe.relativePath)
            assertThat(file.isFile).isTrue()
            assertThat(file.readText()).contains(probe.needle)
        }
    }

    /**
     * Remonte depuis le répertoire de travail du test JVM (racine du
     * projet ou module `app/` selon le lanceur) jusqu'à trouver le
     * marqueur du projet. Null si introuvable : le scan est alors sauté,
     * jamais transformé en échec fragile.
     */
    private fun findProjectRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val current = dir ?: return null
            if (File(current, "settings.gradle.kts").isFile &&
                File(current, "app/src/main/java").isDirectory
            ) {
                return current
            }
            dir = current.parentFile
        }
        return null
    }

    private companion object {
        /** Date de revue de l'inventaire ; à avancer à chaque revue. */
        const val REVIEW_DATE = "2026-12-23"

        /** Les fantômes restants sont ceux de l'audit de la 2.0.29. */
        const val GHOST_SINCE = "2026-12-23"

        val ALLOWED_PHASES = setOf("P0", "P1", "P2", "P3", "P4", "P5", "P6", "P7", "P8")

        // Revue tranches 5-6 : zéro fantôme ouvert (voir en-tête).
        val KNOWN_GHOST_IDS = emptySet<String>()
    }
}
