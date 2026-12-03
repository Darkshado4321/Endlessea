# Téléchargeurs / gestionnaires de téléchargement open-source pour Android — tous les paramètres (fouille GitHub, 2026-12-02)

**Méthode :** chaque dépôt vérifié sur GitHub (README, releases, écrans de paramètres, `strings.xml`, code source). Aucune valeur inventée : seulement ce qui est dans les repos / releases. Aucun lecteur audio autonome. Le mot interdit par la consigne n'apparaît nulle part dans ce rapport.

**Repos utilisés :** `Kaos599/Maglev`, `JunkFood02/Seal`, `deniscerri/ytdlnis`, `nexonic-technologies/nexonic-download-manager`, `GopeedLab/gopeed`, `TachibanaGeneralLaboratories/download-navi`, `ajk1889/HTTP-Downloader2`, `nueex/JetBird`, `mayusi/EmuHelper`, `devgianlu/Aria2App`, `devgianlu/Aria2Android`, `proninyaroslav/libretorrent`, `d-gibr1l/comfort`, `sureshsoudararajan/Glypdl`, `aiyu-ayaan/Pull`, `linroid/Ketch`, `frostwire/frostwire`, `BiglySoftware/BiglyBT-Android`, `erickok/transdroid`, `boranseasonnew/zenithw-android`, `YueMiyuki/Risuko`, `anefzaoui/misterdownloadmanager`, `SalehTZ/snag`, `tharunbirla/FetchIt`, `omer73364/uTube`, `prajwalch/TorrentSearch`, `XiaoYouChR/Ghost-Downloader-3`, `SibtainOcn/Hazel`.

---

## 1. Maglev — `Kaos599/Maglev` (GPL-3.0, Android 7+, v1.1, commit `242c8d08`)

### Téléchargement
- Parties par téléchargement : 1 / 2 / 4 / 8 — défaut 4
- Limite de vitesse téléchargement / envoi : Illimitée / 1 / 2 / 5 / 10 Mo/s / personnalisée 0,1–1000 Mo/s
- Connexions max par torrent : 10–500
- Téléchargements actifs max : 1–50
- Envois actifs max : 1–50
- Ratio de seed : ×1 / ×1,5 / ×2 / ×3
- Durée de seed : 1 h / 6 h / 24 h
- Wi-Fi seul : oui/non — défaut oui (vrai)
- Seed sur données mobiles : oui/non
- VPN seul : oui/non
- Liste blanche SSID : oui/non + SSID autorisés
- Port d'écoute : 1024–65535
- UPnP : oui/non
- DHT : oui/non
- LSD (découverte locale) : oui/non
- Proxy SOCKS5 : oui/non + hôte / port / identifiants
- Filtre IP : oui/non + fichier de filtre
- Télécharger seulement en charge : oui/non
- Coupure batterie : Off / 15 % / 20 % / 30 %
- Planification : règles Pause / Limite (plages horaires)
- Dossier de téléchargement : défaut `Download/Maglev` ; SAF
- Reprise : oui/non

### Navigateur intégré
- Moteur de recherche : DuckDuckGo / Google / Bing / Brave
- Zoom texte : 80–200 %
- Pages sombres : oui/non
- Mode bureau : oui/non
- Adblock : oui/non — 42 000+ domaines (StevenBlack) + listes de blocage
- Politique pop-up : oui/non
- Navigation privée : oui/non
- Historique : oui/non

### Détection vidéo
- HLS / DASH : `.m3u8` / `.mpd` — oui/non
- AES-128 : oui/non
- Flux simultanés max : jusqu'à 6

### Recherche de torrents
- Sources : 40+ (en-tête 50+) sources
- Catégories : oui/non
- Délai d'attente : 5 / 8 / 15 s
- Limite de résultats : 25 / 50 / 100
- Masquer les torrents morts : oui/non
- Uploadeurs de confiance : oui/non
- Filtres adultes : oui/non
- RSS : téléchargement automatique — oui/non
- Watch : oui/non

### Sous-titres
- Sources : 21 sources gratuites
- Formats : `.srt` / `.ass` / `.vtt`
- Options malentendants : oui/non

### Apparence
- Thème : OLED / Dim / Clair / Système
- Couleurs d'accent : oui/non + choix
- Polices : Clean / Retro / Mono

### Notifications
- Notifications de progression / fin : oui/non

### Mises à jour / sauvegarde
- Mises à jour : demander / télécharger / automatique
- Sauvegarde : réglages / sources / flux / planification / assistant / torrents / téléchargements — clés API jamais exportées
- Assistant optionnel : oui/non

### Lacunes de la fouille
- Section Retry (503) non récupérée ; intervalles RSS / Watch non récupérés ; libellés malentendants non récupérés ; liste des 21 sources de sous-titres non récupérée ; `DEFAULT_SETTINGS` du moteur non lu ; aucun paramètre « budget de données » trouvé.

---

## 2. Seal — `JunkFood02/Seal` (GPL-3.0, commit `5a4f5fb` du 2026-11-25, stable citée v1.13.1)

### Général
- Commande personnalisée : oui/non
- Mise à jour auto de yt-dlp : oui/non
- Canal yt-dlp : Stable / Nightly — défaut Nightly
- Intervalle de mise à jour : quotidien / hebdomadaire (défaut) / mensuel
- Notification de mise à jour : oui/non
- Configurer avant le téléchargement : oui/non
- Miniature : oui/non
- Mode débogage : oui/non
- Mode privé : oui/non
- Désactiver l'aperçu : oui/non
- Playlist : oui/non
- Archive de téléchargement : oui/non
- SponsorBlock : oui/non

### Dossiers
- Dossier vidéo / dossier audio / dossier de commande : chemins
- SD via SAF : oui/non
- Sous-dossier : oui/non
- Titre de playlist (sous-dossier) : oui/non
- Dossier privé : oui/non
- Modèle de sortie : défaut `%(title)s.%(ext)s`
- Restreindre les noms de fichiers : oui/non

### Format
- Audio : M4A / OPUS
- Qualité audio : meilleure / 192 / 128 / 64 / 32 / la plus basse (kbps)
- Convertir : MP3 / M4A
- Intégrer les métadonnées : oui/non
- Rogner l'illustration : oui/non
- Vidéo : Qualité / Compatibilité
- Résolution vidéo : meilleure / 2160p / 1440p / 1080p / 720p / 480p / 360p / la plus basse
- Intégrer la miniature : oui/non
- Remuxer MKV : oui/non
- Tri de format : oui/non
- Clip vidéo : oui/non
- Multi-audio : oui/non
- Sous-titres : langue par défaut `en.*,.*-orig` ; convertir ass / lrc / srt / vtt ; automatiques / traduits ; intégrer ; conserver

### Réseau
- Limite de débit : défaut 1000
- Téléchargement sur mobile : défaut non (false)
- aria2c : oui/non
- Proxy : oui/non + hôte / port
- Fragments simultanés : 1 / 8 (défaut) / 16 / 32
- Forcer IPv4 : oui/non
- Cookies : profils via WebView

### Commande personnalisée
- Modèles de commande personnalisée : oui/non + texte libre

### Apparence
- Thème sombre : système / activé / désactivé
- Contraste élevé : oui/non
- Couleur dynamique : oui/non
- Couleur de base (seed color) : oui/non + choix
- Palette : TonalSpot / Spritz / FruitSalad / Vibrant / Monochrome
- Langue : oui/non + choix

### Interaction
- Type de téléchargement initial : Audio / Vidéo / Playlist / Commande — défaut Vidéo

### Dépannage / À propos / Mise à jour
- Mise à jour auto de l'app : défaut oui (true)
- Canal de mise à jour : Stable / Pre-release

---

## 3. YTDLnis — `deniscerri/ytdlnis` (GPL-3.0, Android 7.0+, commit `a10119a` du 2026-12-01, v1.9.1.1)

### Général
- Langue : oui/non + choix
- Thème : Système / Sombre / Clair
- Icône : oui/non + choix
- Couleur d'accent : Material You + couleurs
- Contraste élevé : oui/non
- Masquer les miniatures : oui/non
- Modifier la carte de téléchargement : oui/non
- Afficher par-dessus les apps : oui/non
- Recommandations YouTube : Désactivé / NewPipe / API YouTube / sources yt-dlp / Personnalisé
- Clé API YouTube : texte
- Extracteur : yt-dlp / NewPipe
- Source des formats : oui/non + choix
- Locale : 238 pays
- Destination de démarrage : Accueil / Historique / File / Plus
- Moteur de recherche : ytsearch / ytsearchmusic / scsearch / bilisearch / etc.
- Vérification du presse-papiers : oui/non
- Suggestions de recherche : oui/non
- Gestes de balayage : oui/non
- Afficher le terminal : oui/non
- Compteurs de téléchargement : oui/non
- Ignorer la batterie : oui/non

### Dossiers
- Chemins musique / vidéo / commande / cache : oui/non + chemins
- Accès à tous les fichiers : oui/non
- Vérifier le stockage : oui/non
- Cache d'abord : oui/non
- no_part : oui/non
- Conserver le cache : oui/non
- Modèle de nom de fichier : défaut `%(uploader).30B - %(title).170B`
- Sauvegarder le sous-dossier : oui/non
- Rogner / restreindre les noms de fichiers : oui/non

### Téléchargement
- Incognito : oui/non
- Carte de téléchargement : oui/non
- Téléchargement rapide : oui/non
- Empêcher les doublons : oui/non
- Délai de téléchargement : 0–0 (plage)
- Chemin d'archive : oui/non
- Réseaux facturés (metered) : défaut oui (true)
- Forcer IPv4 : oui/non
- Cookies : oui/non
- Proxy SOCKS5 : oui/non + hôte / port
- Type préféré : Auto / Audio / Vidéo / Commande
- Fragments simultanés : défaut 1
- Téléchargements simultanés : défaut 1
- Limite de débit : oui/non + valeur
- Tampon (buffer) : oui/non + valeur
- Timeout socket : oui/non + valeur
- aria2 : oui/non
- Journal (log) : oui/non
- Nettoyer les restes : oui/non
- Réessais : oui/non + nombre
- Planificateur : AlarmManager / WorkManager
- Plage planifiée : 00:00–05:00 (défaut)

### Traitement
- SponsorBlock : défaut oui (true) + filtres
- DeArrow : oui/non
- mtime : oui/non
- Description : oui/non
- Commandes supplémentaires : oui/non + texte
- Forcer les images clés (keyframes) : oui/non
- Intégrer les métadonnées : oui/non
- Audio : débit jusqu'à 968 kbps ; intégrer / rogner la miniature ; intégrer les paroles ; sauvegarder `.lrc` ; playlist comme album ; langue audio ~100 langues ; codec M4A / OPUS ; format mp3 / m4a / aac / alac / flac / opus / wav / vorbis
- Vidéo : intégrer / écrire / automatiques sous-titres ; langue sous-titres défaut `.*-orig` ; format sous-titres srt / ass / lrc / vtt ; miniature PNG / JPG (défaut jpg) ; chapitres ; format vidéo mp4 / webm / mkv / mov / avi / flv / gif ; ré-encodage ; vidéo compatible ; codec VP9 / HEVC ; qualité meilleure / ~2160p / ~1440p / ~1080p / ~720p / ~480p / ~360p / ~240p / pire ; preset FFmpeg veryfast–slow ; retirer l'audio ; télécharger aussi l'audio

### Mise à jour
- Mise à jour auto de yt-dlp : oui/non
- Mettre à jour pendant le téléchargement : oui/non
- Source yt-dlp : Stable / Nightly / Master
- Mise à jour de l'app : oui/non
- Ignorer les mises à jour : oui/non
- Bêta / nightly : oui/non
- Paquets : Python / NodeJS / Deno / FFmpeg / Aria2c
- Méthode d'installation APK : système / shizuku / externe
- Vérification de mise à jour en arrière-plan : oui/non

### Avancé
- Clients lecteur YouTube : liste
- PO tokens : oui/non
- Langue de l'app pour les métadonnées : oui/non + choix
- Arguments d'extracteur : oui/non + texte
- Tri de format / importance : oui/non
- disable.info.json : oui/non
- Pas de vérification de certificat : oui/non
- En-tête User-Agent : oui/non + texte
- Pas de playlist plate (no flat playlist) : oui/non
- Réinitialiser les préférences : action

### Sauvegarde / restauration
- Sauvegarde automatique : défaut oui (true)
- Catégories : réglages / résultats de recherche / téléchargements / file / planifiés / annulés / en erreur / sauvegardés / cookies / modèles / raccourcis / historique de recherche / sources observées

### Carte de téléchargement / divers
- Audio / vidéo / commande ; coupes ; rognage ; paroles via lrclib.net ; SponsorBlock en chapitres ; édition en masse ; listes de liens `.txt` ; file d'attente ; planification ; sources observées ; vérification de doublons ; terminal bash complet ; notifications live Android 16 ; historique ; gestionnaire de fichiers ; cookies via navigateur intégré

---

## 4. Nexonic Download Manager — `nexonic-technologies/nexonic-download-manager` (MIT, Android 10+, v0.36.6, HEAD 2026-12-02)

### Langue / apparence
- Langue : système + 110 langues
- Apparence : système / clair / sombre
- Schémas de couleurs : Ocean / Forest / Midnight / Contraste élevé / personnalisé (Sombre, Accent, Arrière-plan, avertissement contraste < 3:1)
- Police : système / sans / serif / mono
- Taille du texte : 85 / 100 / 115 / 130 / 150 %
- Tailles : binaire / iec / décimal
- Vitesses : octets / bits
- Dates : absolues / relatives

### Debrid
- Real-Debrid / AllDebrid / Premiumize : oui/non
- Clé API : texte
- Liste des sites : oui/non

### Téléchargements
- Connexions automatiques : oui/non — défaut oui (démarre à 4, double si vitesse +10 %/s)
- Connexions par téléchargement : 1–256 — défaut 8 (le README Android annonce jusqu'à 32 — divergence relevée)
- Téléchargements simultanés : 1–6 — défaut 3
- Limite de vitesse : Ko/s — défaut 0 (illimitée)
- Règles de planification de vitesse : `Lun-Ven 09:00-17:00 300` (format jour + plage + limite)
- Wi-Fi seul : oui/non — défaut non
- Seulement en charge : oui/non — défaut non
- Pause batterie faible : oui/non — défaut non (seuil 15 %)
- Budget de données : Mo / toutes les X heures — défaut 24 h, plage 1–744 h
- Liste de blocage torrent : URL https
- VPN seul : oui/non — défaut non
- Demander avant de télécharger : oui/non — défaut oui
- Pop-up pour les liens partagés : oui/non — défaut oui
- Dossiers par type : oui/non — défaut oui
- Rôle de navigateur par défaut : oui/non
- Catégories personnalisées : max 50, avec types / sites / dossier / icône
- Catégories intégrées : Compressé / Documents / Musique / Vidéo / Programmes / Images / Modèles / Autre — avec listes complètes d'extensions
- Sauvegarder les sous-titres avec les vidéos : oui/non — défaut non
- Son seul : original / mp3 / opus / flac
- Reprises manuelles : 0–3
- Supprimer les fichiers manquants : oui/non
- Enregistrer dans : `Download/Nexonic` (SAF)

### Notifications
- Fin / échec : oui/non — défaut oui
- Sons : oui/non
- Vibration : oui/non — défaut oui
- Heures silencieuses : `22:00-07:00`
- Notification permanente de premier plan : oui/non

### Planificateur
- Démarrage Plus tard (quotidien) : oui/non — défaut 02:00

### Navigateur / confidentialité
- Bloquer les cookies tiers : oui/non — défaut oui
- Moteur de recherche : DuckDuckGo / Google / Bing / Brave / Startpage / Ecosia
- Page d'accueil : URL
- Effacer cookies / cache / historique : actions

### Moteur vidéo
- Mise à jour : 1×/jour, ~50 Mo
- Sites : YouTube / Facebook / Instagram / TikTok / X + 1000+ sites
- DRM : jamais supporté

### Rapports de crash
- Rapports de crash locaux : oui/non

### Ajout de téléchargement (par téléchargement)
- Liens ; motif de lot `file[01-50].jpg`, `{jpg,png}` ; filtre Conserver seulement ; renommer ; qualité max 6 résolutions + audio seul ; Démarrer / Plus tard / Annuler ; connexion ; Importer Copier en cURL ; détection de doublons

### Liste / gestion
- Vues Tout / Non terminé / Terminé ; filtres ; recherche ; sélection multiple
- Statuts : QUEUED / DOWNLOADING / PAUSED / LATER / COMPLETE / FAILED
- Actualiser le lien : oui/non

### Navigateur intégré
- `bookmarks.txt` ; Trouvé sur cette page ; appui long = télécharger ; détection magnet / `.torrent` / `nexonic://` ; Partager → Télécharger avec Nexonic

### Torrents
- Torrents : oui/non — défaut non (désactivés par défaut)
- Magnet / `.torrent` : oui/non
- Sélection de fichiers : priorité 4 / 0
- Statistiques : oui/non
- Liste de blocage : oui/non

### RSS
- Nom ; URL ; activé — défaut oui (true) ; intervalleMinutes — défaut 30 min (min 15) ; regex inclure / exclure ; qualité ; taille min / max Mo — défaut 0 ; oneOfEachEpisode — défaut non ; skipExisting — défaut oui (true) ; RSS 2.0 / 1.0 / Atom ; max 5000 vus

### Lot de profils (Profile Batch)
- Filtres de / à ; mots-clés ; secondes min / max ; type tout ; max — défaut 500, limite 5000 ; Télécharger maintenant / Ajouter à la file ; Trouver des vidéos

### Médiathèque / widget
- Médiathèque : oui/non
- Widget : titre ; vitesse totale ; Tout mettre en pause ; Ajouter le lien copié ; actualisation max 1×/s

### Service de premier plan / permissions
- Service de premier plan : oui/non
- Permissions : INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, SCHEDULE_EXACT_ALARM, CAMERA

---

## 5. Gopeed — `GopeedLab/gopeed` (GPLv3, Flutter + Go, v2.0.0+5, HEAD 2026-12-01, 23 langues)

### Basique
- Thème : système / clair / sombre
- Couleur du thème : 8 couleurs — défaut vert
- Langue : système + 23
- Liens d'extension de navigateur : oui/non
- Lancer au démarrage : Windows / Linux seulement
- Barre de menu : macOS seulement
- Fenêtre de progression / notification : bureau seulement
- Arrière-plan iOS : iOS seulement
- À propos : oui/non
- Analytique : oui/non — défaut oui (true)
- Notifier les nouvelles versions : oui/non — défaut oui (true)

### Téléchargements — Général
- Dossier de téléchargement : chemin
- Catégories : Program / Video / Music / Document — avec extensions par défaut
- Catégoriser automatiquement : oui/non — défaut non
- Max en cours : 1–256 — défaut 5
- Téléchargement direct par défaut : oui/non — défaut non
- Démarrage auto des tâches : oui/non — défaut non
- Torrent auto activé : oui/non — défaut non / supprimer après téléchargement : oui/non — défaut non
- Supprimer auto les tâches de fichiers manquants : oui/non — défaut non

### HTTP
- User-Agent : défaut Chrome 116
- Connexions : 1–256 — défaut 16
- Utiliser le ctime du serveur : oui/non — défaut non
- Extraction auto : Go — défaut non / modèle Dart — défaut oui
- Supprimer après extraction : oui/non
- Réessais illimités : oui/non — défaut non / Max réessais 0–100 — défaut 5

### FTP
- Connexions : 1–32 — défaut 4
- TLS : aucun / explicite / implicite

### BitTorrent
- Port d'écoute : 0–65535 — défaut 0 (aléatoire)
- DHT : oui/non — défaut oui
- PEX : oui/non — défaut oui
- Seed conservé : oui/non — défaut non / Ratio de seed — défaut 1.0 / Temps de seed — défaut 120 min
- S'abonner au tracker : oui/non / Mise à jour auto des trackers : oui/non — défaut oui
- Ajouter un tracker : oui/non
- Définir comme client BT par défaut : Windows seulement

### HLS
- Connexions : 1–256 — défaut 8
- Max réessais : 0–30 — défaut 5
- Timeout : 30 s (modèle Go, pas dans l'interface Réglages)
- Préchargement : Go — oui (true) / Dart — non (false)

### ED2K
- Ports TCP / UDP : 0–65535 — défaut 0
- Liste de serveurs : défaut 7 serveurs ; server.met ; nodes.dat

### Avancé — API
- Activer : oui/non — défaut non
- Écoute : `127.0.0.1:9999` ; tcp ; token
- MCP : oui/non — défaut non

### Réseau
- Proxy : aucun / système / personnalisé (HTTP / HTTPS / SOCKS5, hôte / port / utilisateur / mot de passe)
- Miroir GitHub : oui/non — défaut oui ; miroirs jsdelivr `https://fastly.jsdelivr.net/gh`, ghProxy `https://fastgit.cc`

### Développeur
- Webhook : oui/non — défaut non
- Script : oui/non — défaut non (bureau seulement)
- Dossier de logs : chemin
- ExtraConfig : oui/non + texte

### Par tâche
- URL ; Renommer ; Connexions — défaut 16 ; Dossier ; Proxy par tâche ; En-tête HTTP ; Ignorer la vérification de certificat ; Torrent auto / supprimer ; Extraction auto / mot de passe ; Checksum MD5 / SHA-1 / SHA-256 ; Trackers ; sélection de fichiers ; protocoles HTTP / HTTPS, FTP / FTPS / FTPES, HLS `.m3u8`, BitTorrent, ed2k
- Gestion des tâches : pause / reprise / réessayer / lot / recherche / filtres ; historique ; carte de vitesse globale ; renommage auto
- Extensions JS ; boutique gopeed.com/store ; goja + FFmpeg WASM
- Pas de navigateur intégré
- Service de premier plan Android : canal `gopeed_service`, LOW, autoRunOnBoot oui (true), allowWakeLock / WiFiLock oui (true), notification Android 13+, API 21
- Pas de widget d'accueil trouvé

### Absences vérifiées dans Gopeed
- Pas de limite de vitesse ; pas de Wi-Fi seul ; pas de réglage données mobiles ; pas de seulement en charge ; pas de batterie faible ; pas de planificateur ; pas de budget de données ; pas de VPN seul ; pas de sons / vibration / heures silencieuses ; pas de sous-titres ; pas de conversion audio ; pas de RSS ; pas de debrid ; pas de miroirs / metalink.

---

## 6. Download Navi — `TachibanaGeneralLaboratories/download-navi` (GPL-3.0, Android 4.4+, dernière activité 2025-05-24, branche `master`)

### Apparence
- Thème : Light (0, défaut) / Dark (1) / Black (2)

### Notifications
- Notification de progression : oui/non — défaut oui
- Notification de fin : oui/non — défaut oui
- Notification en attente : oui/non — défaut oui
- Jouer un son : oui/non — défaut oui
- Son de notification : sonnerie système par défaut (modifiable)
- Voyant LED : oui/non — défaut oui
- Couleur du voyant LED : couleur primaire de l'app (défaut)
- Vibration : oui/non — défaut oui

### Comportement
- Connexions non facturées uniquement (ex. Wi-Fi, Ethernet) : oui/non — défaut non
- Roaming activé : oui/non — défaut oui
- Démarrage automatique (relance l'app au démarrage + reprend les téléchargements non mis en pause manuellement) : oui/non — défaut non
- Garder le CPU éveillé : oui/non — défaut non
- Télécharger seulement en charge : oui/non — défaut non
- Contrôle batterie (pause tout si batterie sous le seuil ; seuil ignoré pendant la charge) : oui/non — défaut non
  - Pourcentage batterie personnalisé : oui/non — défaut non
  - Valeur du pourcentage personnalisé : nombre % (défaut = niveau « batterie faible » du système Android)
- Timeout : millisecondes — défaut 20 000 ms ; 0 = infini
- Remplacer les téléchargements en double (même URL déjà dans la liste) : oui/non — défaut oui
- Connexion auto (connexion auto à l'ouverture du dialogue d'ajout) : oui/non — défaut oui
- User-Agent : liste prédéfinie de 6 + saisie libre
  - `Mozilla/5.0 (Linux; U; Android 4.1; en-us; DV Build/Donut)` (défaut, 1er de la liste)
  - `Mozilla/5.0 (compatible; MSIE 10.0; Windows NT 6.1; Trident/6.0)`
  - `Mozilla/5.0 (Windows NT 6.1; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/60.0.3112.113 Safari/537.36`
  - `Mozilla/5.0 (Windows NT 6.1; WOW64; rv:54.0) Gecko/20100101 Firefox/54.0`
  - `Opera/9.80 (Windows NT 6.1) Presto/2.12.388 Version/12.17`
  - `Mozilla/5.0 (Macintosh; Intel Mac OS X 10_12_6) AppleWebKit/603.3.8 (KHTML, like Gecko) Version/10.1.2 Safari/603.3.8`

### Limitations
- Téléchargements actifs max : nombre — défaut 3
- Nombre max de tentatives : nombre — défaut 5 ; 0 = sans tentative
- Limite de vitesse par partie : KiB/s — défaut 0 = sans limite

### Stockage
- Enregistrer les téléchargements dans : dossier — défaut dossier Téléchargements par défaut
- Déplacer après téléchargement : oui/non — défaut non
  - Déplacer après téléchargement vers : dossier — défaut dossier Téléchargements par défaut
- Supprimer le fichier en cas d'erreur : oui/non — défaut non
- Pré-allouer l'espace disque : oui/non — défaut oui ; Android 5.0+

### Navigateur intégré
- Page de démarrage : URL — défaut `https://duckduckgo.com`
- Moteur de recherche : Baidu / Bing / DuckDuckGo (défaut) / Google / MetaGer / Oscobo / Qwant / Swisscows / Yahoo / Yandex
- Autoriser JavaScript : oui/non — défaut oui
- Autoriser les fenêtres popup : oui/non — défaut non
- Activer le cache : oui/non — défaut oui + Effacer le cache (action)
- Activer les cookies : oui/non — défaut oui + Supprimer les cookies (action)
- Do Not Track : oui/non — défaut oui
- Barre d'adresse en bas : oui/non — défaut oui
- Icône du navigateur dans le lanceur : oui/non — défaut non
- Désactiver le navigateur du système (le navigateur ne sera plus dispo pour ouvrir les liens) : oui/non — défaut non
- Masquer l'icône du menu (masque l'icône navigateur du menu principal) : oui/non — défaut non
- Fonctions relevées dans le code / releases : favoris, page de bureau, zoom par pincement, mode contenu mixte, gestion des URI `data:`, bouton fermer + bouton page de démarrage, détection de téléchargement depuis les navigateurs externes, téléchargement Google Drive (via navigateur intégré uniquement)

### Dialogue d'ajout de téléchargement (par téléchargement)
- URL, nom de fichier, description, dossier de destination, type MIME
- Nombre de parties : 1 à 256 dans le code (`MIN_PIECES = 1`, `MAX_PIECES = 256`) ; le README annonce « max 16 » (écart relevé)
- Décompresser l'archive automatiquement : oui/non (Android 8.0+) — formats archives : zip, tar, 7z, ar, cpio, dump ; formats compresseurs : gzip, bzip2, xz, lzma, Pack200, DEFLATE, DEFLATE64, Z. RAR retiré (release : « RAR decompression support has been removed due to a nonfree license »)
- Checksum : MD5 (32 caractères hex) / SHA-256 (64 caractères hex), vérification après téléchargement, notification en cas d'erreur de validation
- En-tête HTTP Referer : champ texte
- Remplacer le fichier : oui/non
- Réessayer (reprise) : oui/non
- Connexions non facturées uniquement (par téléchargement) : oui/non
- Bouton Presse-papiers dans le dialogue ; options sauvegardées à la fermeture du dialogue

### Liste / gestion
- Pause / reprise (par fichier et Tout mettre en pause / Tout reprendre)
- Catégories (filtre tiroir) : Toutes / Other / Archive / Video / Audio / Image / Document
- Tri : aucun / nom / taille / date d'ajout, sens croissant / décroissant
- Recherche (inclut la description)
- Arrêter l'application (menu + action de notification)
- Notifications d'avancement avec action d'arrêt ; notification fermable en pause

### Divers (drapeaux internes, sans écran dédié trouvé)
- Demander la désactivation de l'optimisation batterie : oui/non — défaut oui
- Demander la permission de notification : oui/non — défaut oui

---

## 7. HTTP-Downloader2 — `ajk1889/HTTP-Downloader2` (MIT, Android 5.0+, ABANDONNÉ — README : « The project is not under active development. But contributions are welcome. », créé 2022-02-26)

### Modes de téléchargement (écran d'accueil)
- Safely download a file (téléchargement le plus sûr)
- Download as several parts (plusieurs parties)
  - Nombre de parties : saisie libre — défaut 2 ; 1 si fichier < 100 Ko
  - Style : in parallel / one after the other
- Download a File part (une seule partie d'un fichier)
  - Décalage (offset) + limite (limit), unités GB / MB / KB / bytes
- Download using 2 (or more) devices (téléchargement multi-appareils, partage des données par QR code)
  - Part de cet appareil, partage des données de téléchargement
- Resume a failed download (reprise d'un téléchargement échoué, même depuis d'autres apps)
- Modes d'interface : Mode simple / Mode avancé (`SimpleActivity` / `AdvancedDownload`)

### Réglages — Téléchargement
- Dossier de téléchargement par défaut : stockage interne `HTTP-Downloads/` (défaut) ou dossier SAF choisi (arborescence de documents)
- Toujours demander le dossier de téléchargement (promptDownloadName) : oui/non — défaut oui
- Téléchargements parallèles max : nombre — défaut 10 ; min 1 ; max 99
- Ajouter en cas de conflit de nom (reprend à la fin du fichier existant et ajoute ; sinon renommage auto) : oui/non — défaut non
- Réessayer automatiquement au retour de la connexion : oui/non — défaut non
- Désactiver le son de notification : oui/non — défaut non
- Afficher le temps restant dans la notification : oui/non — défaut oui
- Limite de vitesse de téléchargement (globale) : curseur logarithmique 0–1000, illimitée par défaut (`Int.MAX_VALUE`) ; affichage « Maximum download speed: X/s »
- Intervalle de rafraîchissement (stream / reconnexion continue) : 1 s / 2 s (défaut 2000 ms) / 3 s / 5 s / 8 s / 12 s — visible seulement si le mode serveur de streaming a déjà été montré
- Effacer la liste des téléchargements (action)
- Réinitialiser les réglages (action ; restaure : dossier interne, 10 parallèles, page d'accueil Google, limite historique 500, tri auto oui, son non, ajout en conflit non)

### Réglages — Navigateur intégré
- Page d'accueil du navigateur : URL — défaut `https://www.google.com/`
- Limite de stockage de l'historique : nombre d'éléments — défaut 500 ; max 5000 ; 0 = pas d'historique ; > 1000 = avertissement « History may hang on low end devices »
- Bloquer les popups : oui/non — défaut oui
- Préférer le mode bureau : oui/non — défaut non
- Ignorer les erreurs SSL : oui/non — défaut non ; choix au moment de l'activation : « Ignore anyway (unsafe) » / « Remain safe » / « Ignore for this session »
- Effacer les données de navigation : cases à cocher Historique (coché) / Cache (coché) / Cookies (décoché) / Stockage des sites (décoché)
- User-Agent (Browser environment) : Default (défaut) / Windows / Ubuntu / Mac / iPhone / Chrome / FireFox / Custom (saisie libre, exemple Chrome 83 Android 10)
- Menu navigateur (par onglet) : mode bureau par onglet, forcer le mode onglet unique (redémarre le navigateur, pages perdues), sauvegarder la page (hors-ligne), ouvrir dans un navigateur externe, partager le lien, favoris, historique, scanner QR, paramètres, quitter
- Recherche : Google (`https://www.google.com/search?q=`) ; suggestions de recherche ; favoris ; pages sauvegardées ; historique

### Par téléchargement (dialogue des réglages d'un élément)
- Limite de vitesse (par téléchargement ; « Use speed limit on Settings » = reprend la limite globale)
- Planifier ce téléchargement : heure de démarrage (sélecteur d'heure ; avertissement : liens expirés, économiseur de batterie, appareil éteint, réseau coupé)
- Mode serveur de streaming : oui/non — visible seulement pour vidéo/audio, non terminé, longueur connue ; délai de rafraîchissement 1–12 s
- Partager les données de téléchargement (QR code ; avertissement : peut contenir session/token)
- Copier l'URL ; rafraîchir le lien de téléchargement (nouveau lien pour reprendre)

### Téléchargement avancé (AdvancedDownload)
- URL, nom de fichier, choisir dossier / choisir fichier existant (reprise/ajout)
- En-têtes HTTP : champ texte libre personnalisable + affichage des en-têtes requête/réponse
- Décalage (offset) + limite (limit) : valeur + unité GB / MB / KB / bytes
- Diviser (split) : case à cocher ; nombre de parties — défaut 2 ; méthode : in parallel / one after other
- Créer un fichier vide d'abord : oui/non — défaut oui, recommandé
- Visualisation du téléchargement (parts offset / à télécharger / reste)
- Avertissement fichier > 4 Go sur FAT32 probable (case « ne plus afficher ») ; avertissement espace insuffisant ; détection espace libre

### Divers
- Sauvegarde / restauration (fichier zip portable, compatible v0.4.9+) : cases Paramètres de l'app (défaut oui) / Éléments de téléchargement (défaut oui) / Données du navigateur (défaut non)
- Tri auto du joncteur de fichiers (File Joiner : assembler des parties) : oui/non — défaut oui
- Envoyer des données d'usage anonymes : oui/non (chaîne `useNonPersonalizedAds`, défaut « 1 »)
- Aide / FAQ (site `resonance00x0.github.io/http-downloader/`) ; signaler un bug (e-mail + journal joint)
- Aucun réglage trouvé pour : décompression d'archives, thème/apparence, Wi-Fi uniquement, détection de liens/images, notifications autres que son/temps restant
- Le drapeau interne `isMegaFirstTime` existe dans `Pref.kt` mais aucun écran/réglage MEGA n'a été trouvé — non listé comme réglage.

---

## 8. JetBird — `nueex/JetBird` (GPL-3.0, Android 10 (API 29)+, v1.0, créé 2026-11-21, Kotlin, compagnon de PS MTP Explorer / PS4)

### Réglages — Connexion (Transfer Mode)
- Transfer mode : None (défaut, téléchargements téléphone uniquement) / USB Transfer / Wireless Transfer
- USB Transfer : câble USB de données, Android Open Accessory, sans réseau local ; destination PS4 `/psmtp/Downloads/`
- Wireless Transfer : Wi-Fi local, TLS à certificat épinglé, appairage SPAKE2
  - Adresse IP PS4 (IPv4 locale, ex. `192.168.1.100`, mémorisée `last_console`)
  - Request Six-Digit Code (demande un code à la PS4)
  - Six-digit code : saisie 6 chiffres affichés sur la PS4
  - Scan PS4 QR code (via `QrScanActivity`)
  - Prérequis côté PS4 : PS4 jailbreakée, GoldHEN actif, PS MTP Explorer 3.0+ ; dans PS MTP Explorer : Settings → Direct Download, mode correspondant

### Réglages — Apparence
- Theme : System (défaut) / Light / Dark
- App Language : English (défaut) / Français / العربية (RTL complet) / Español / Русский / 简体中文 / हिन्दी

### Réglages — Téléchargements
- Download folder : Default JetBird folder (`Download/JetBird`, défaut) / Choose custom folder (SAF, `ACTION_OPEN_DOCUMENT_TREE`)
- Download parts : 1 (défaut) / 2 / 4 / 8 (curseur à paliers `SteppedSeekBar`) ; repli automatique en flux unique si le serveur ne supporte pas le multi-parties
- Catégories automatiques sous `Download/JetBird` (par extension, sinon par MIME) :
  - Compressed : zip, rar, 7z, tar, gz, tgz, bz2, xz, zst, cab, iso
  - Packages : pkg, apk, apks, xapk, aab, obb, ipa, deb, rpm, msi
  - Videos : mp4, mkv, avi, mov, webm, wmv, m4v, mpg, mpeg, 3gp, ts
  - Audio : mp3, m4a, wav, flac, aac, ogg, opus, wma, aiff
  - Images : jpg, jpeg, png, gif, webp, heic, avif, svg, bmp, tiff
  - Documents : pdf, txt, doc, docx, xls, xlsx, ppt, pptx, csv, md, rtf, odt, ods, odp, epub, mobi, log
  - Other : le reste
- Aucun réglage trouvé pour : limite de vitesse, Wi-Fi uniquement, nombre de téléchargements simultanés, décompression d'archives

### Réglages — App
- Automatic Check for Updates : oui/non (bascule)
- Check for Updates (action)
- Guide (ouvre le projet GitHub) ; About nueex ; version affichée (ex. v1.0)
- Invite à désactiver l'optimisation batterie (écran d'accueil) pour les longs transferts écran verrouillé ; service de premier plan, notifications vitesse/progression en direct

### Formulaire d'ajout de téléchargement (par téléchargement)
- URL, nom de fichier (suggestion auto depuis `Content-Disposition` + taille détectée avant démarrage), affichage stockage téléphone / PS4 libre/total (« Checking PS4 storage… », tapoter pour réessayer)
- Save File on Phone : oui/non — défaut non (le flux passe par la mémoire vers la PS4 ; copie vérifiée sur Android si activé ; désactivé + grisé si Direct PS4 Download activé)
- Parallel Install : oui/non — installe les `.pkg` compatibles dans l'installateur PS4 pendant que les octets arrivent (USB, sans fil ou Direct) ; nettoyage auto des données temporaires du paquet
- Section Advanced (visible si Direct activé) :
  - Direct PS4 Download : oui/non — envoie le lien HTTPS + en-têtes du navigateur à la console ; la console télécharge seule ; le téléphone peut se déconnecter après « Sent to PS4 »
- Boutons : Save to queue (mettre en file) / démarrage ; pause, reprise vérifiée, file d'attente, arrêt
- Menu par tâche : Open phone copy / Share phone copy / Delete / View Error / Stop / Remove from queue / Remove from history

### Navigateur intégré
- Ad Blocker : oui/non — défaut oui — listes embarquées : EasyList, EasyPrivacy, uBlock Origin (`easylist.txt.gz`, `easyprivacy.txt.gz`, `ublock-2026.txt.gz`, `ublock-ads.txt.gz`, `ublock-mobile.txt.gz`, `ublock-privacy.txt.gz`) ; blocage requêtes, popups, éléments cosmétiques
- Desktop Site : oui/non — défaut non
- Search engine : Google / Bing / DuckDuckGo
- Multi-onglets avec restauration après redémarrage, favoris, historique persistant, tirer-pour-rafraîchir, retour/avant/recharger
- Browser Settings → Clear browsing data : cache, cookies, données de sites, historique (les favoris sont conservés ; ferme les onglets ouverts)
- Détection intelligente : nom de fichier depuis `Content-Disposition` + taille avant démarrage/queue

---

## 9. EmuHelper — `mayusi/EmuHelper` (MIT sauf UnRAR licence RARLAB, Android 10 (API 29)+ et Windows 10+, v1.0.0, créé 2026-06-06, Kotlin Multiplatform)

### Réglages — Apparence
- Theme : System (défaut) / Light / Dark (puces `FilterChip`)

### Réglages — Vitesse de téléchargement
- Connections per file (segments) : curseur 1–16 — défaut 16
- Files at once (concurrence) : curseur 1–4 — défaut 2
- Max throughput (16 conns × 2 files) : préréglage en un tap (16 connexions × 2 fichiers)
- Reset to defaults : remet segments = 16, concurrence = 2
- Plafond dur total : 24 connexions (DownloadManager ; « 16 × 2 = 32 désirées, mais le DownloadManager plafonne à 24 »)

### Réglages — Vitesse (suite)
- Wi-Fi only : oui/non — défaut non — « Only download on Wi-Fi; blocks on mobile data » ; si activé, le passage en données mobiles met vraiment la tâche en pause et reprend au retour du Wi-Fi (v0.8.0)

### Réglages — Après téléchargement
- Extract .zip archives : oui/non — défaut non — décompression auto des `.zip` dans le dossier de destination
- Extraction RAR (RAR4 et RAR5, UnRAR officiel ; archives solides et multi-volumes ; protégées par mot de passe = conservées telles quelles) : proposée par lot, pas un interrupteur de réglage dans l'écran Settings
- Fichiers staging `.part` + validation de taille + vérification checksum (calculée pendant le téléchargement) ; fichiers déjà complets détectés et ignorés ; nettoyage auto des partiels orphelins

### Réglages — Expérimental
- Faster multi-mirror downloads (moteur adaptatif, `adaptive_download_engine`) : oui/non — défaut oui depuis v0.7.0 (connexions HTTP/2 réutilisées, réparties sur les miroirs Internet Archive) ; défaut non en v0.5.0/0.5.1/0.5.2 (release v0.5.2 : « off by default and experimental », correctif d'échec vers la moitié du téléchargement) ; désactivé = retour au téléchargeur statique à chemin unique

### Réglages — Stockage
- Download folder : stockage privé de l'app (défaut) / dossier personnalisé SAF
  - Change folder… (sélecteur SAF) / Use default folder (si dossier personnalisé)
- Dossiers par liste : chaque liste sauvegardée peut avoir son propre dossier de destination (menu de la liste → « Set download folder » ; effaçable)
- Dossiers de sortie par catégorie, fusion insensible à la casse (ex. `psp` existant réutilisé)

### Réglages — Test de vitesse réseau
- Run speed test / Cancel : résultat en Mbit/s + MB/s + verdict + « ≈ X min per GB »
- Device (lecture seule) : Model / RAM (Mo libres / Mo total) / CPU cores / App version

### Compte & sources (Internet Archive)
- Connexion compte Internet Archive : compte gratuit ; flux guidé de création de compte intégré ; identifiants chiffrés (EncryptedSharedPreferences sur Android, DPAPI Windows) ; reconnexion silencieuse + reprise en cas d'expiration de session (HTTP 401, v0.9.1)
- Sources HTTP configurées : via `Catalog.kt` (fichier ignoré, généré depuis `Catalog.kt.template` aux listes vides) ; catalogue distant actualisable (optionnel, désactivé par défaut ; ne peut qu'ajouter/remplacer, jamais retirer les sources intégrées)
- Source health check (dans About) : ping de chaque endpoint configuré, joignable ou non
- Recherche dans tout Internet Archive (recherche publique, avec avertissement unique sur le contenu non vérifié) ; Add from a link (lien ou identifiant archive.org)
- Point important : le dépôt est sans contenu par design. La liste exacte des collections du build précompilé n'est PAS dans le dépôt. Consoles nommées dans README/CHANGELOG : PS4 (v1.0.0), Xbox + Xbox 360 (v0.7.0), PS1 et N64 (citées en exemple pour les dossiers par liste). Ne pas présenter une liste de consoles complète comme sourcée. Le `Catalog.kt.template` n'a pas pu être récupéré (404 sur le chemin cité dans le README — chemin réel introuvable, le fichier est git-ignoré).

### Listes, historique, sécurité
- Listes : créer/assembler une sélection, sauvegarder (fichier portable ou import depuis une URL), tri et recherche dans la bibliothèque de listes, date de création, gestion par liste, consoles favorites (étoiles en tête du sélecteur), dernières consoles sélectionnées mémorisées
- Historique : voir, re-télécharger, copier un nom de fichier ; entrées tapotables (ouvrir le dossier / copier le nom)
- Bibliothèque sur l'appareil : parcourt le dossier de téléchargement, groupé par dossier de catégorie, tailles + total ; fichiers « not tracked » signalés ; vérification à la demande (re-hachage comparé au checksum du téléchargement)
- Security scan (après téléchargement, sur l'appareil, best-effort) : recherche de hash connu-mauvais, type réel vs déclaré, sécurité d'archive (zip-slip / zip-bomb), heuristiques d'exécutables Windows ; badge de sécurité coloré + détails ; déplacer les fichiers signalés en Quarantine ; ne supprime ni ne bloque jamais automatiquement
- Notifications : progression en direct (nombre, %, vitesse) ; contrôles de notification ; permission de notification (Android 13+)
- Mises à jour in-app : notes de correctif + installation en un tap ; vérifie l'APK (hôte officiel GitHub + SHA-256 publié) ; rejet par version possible ; rappel doux max 1 fois / 24 h si mise à jour rejetée
- Journal d'erreurs local (dans About) : sur l'appareil, jamais envoyé ; consultable, copiable, partageable
- Assistant de staging de fichiers : guidé, copie uniquement les fichiers choisis par l'utilisateur vers le dossier d'import d'une autre app
- Reprise après interruption (même crash ou redémarrage) ; pause/reprise/retrait/annulation ; service de premier plan en arrière-plan ; limitation thermique (réduit les connexions si l'appareil chauffe, puis remonte)
- Permissions : Internet, notification (Android 13+), SAF (dossier choisi), installation de paquets (pour la mise à jour in-app)
- Pas de navigateur intégré (navigation dans les collections de l'app, pas de navigateur web) ; pas de réglage trouvé pour : limite de vitesse en Ko/s, planification, user-agent, thème autre que System/Light/Dark

---

## 10. Aria2App — `devgianlu/Aria2App` (GPL-3.0, v5.10.0 du 13-07-2025, `versionCode` 231, `minSdk` 21)

### Réglages — Général
- Mode nuit — `nightMode` — booléen — défaut non (false)
- Masquer les métadonnées — `a2_hideMetadata` — booléen — défaut non — masque les métadonnées ayant déclenché un autre téléchargement
- Taux de mise à jour — `a2_updateRate` — SeekBar 1–10 s — défaut 1
- Délai réseau — `a2_networkTimeout` — SeekBar 1–60 s — défaut 5
- Infos affichées sur la carte de téléchargement — `a2_customInfo` — multi-choix — valeurs : `DOWNLOAD_SPEED`, `UPLOAD_SPEED`, `REMAINING_TIME`, `COMPLETED_LENGTH`, `CONNECTIONS`, `SEEDERS` — défaut `DOWNLOAD_SPEED` + `REMAINING_TIME` — `SEEDERS` exclu si pas un torrent
- Vérifier la version aria2 au démarrage — `a2_runVersionCheckAtStartup` — booléen — défaut oui (true)
- Ajouter les meilleurs trackers aux nouveaux téléchargements — `a2_addBestTrackers` — booléen — défaut non — sources XIU2 / TrackersListCollection
- Ignorer la boîte de dialogue WebView — `a2_skipWebViewDialog` — booléen — défaut non
- Effacer les cookies WebView — `webView_clearCookies` — booléen — défaut oui (true)
- Page d'accueil WebView — `webView_homepage` — chaîne
- Ajouter un raccourci WebView à l'écran d'accueil — si `ShortcutManager` supporté
- Moteurs de recherche — `a2_searchEngines` + cache `searchEngineCache` / `searchEngineCacheAge` — recherche de torrents (service du développeur)
- Options rapides — `a2_quickOptionsMixed` (actif), `a2_globalQuickOptions` / `a2_quickOptions` (dépréciés) — sous-ensemble d'options choisi par l'utilisateur, affiché en tête
- Dernier profil utilisé — `lastUsedProfile`
- Tri principal — `a2_mainSorting` — valeurs : `NAME`, `STATUS`, `PROGRESS`, `DOWNLOAD_SPEED`, `UPLOAD_SPEED`, `COMPLETED_LENGTH`, `LENGTH` — défaut `STATUS`
- Filtres principaux — `a2_mainFilters` — statuts : `ACTIVE`, `PAUSED`, `WAITING`, `ERROR`, `REMOVED`, `COMPLETE` — défaut : tous

### Profils (import / export JSON)
- Nom du multi-profil — `name` — notifications activées par profil — `notificationsEnabled`
- Importer les profils — fichier `*/*` (limite 10 Mo) ; Exporter les profils — fichier `aria2app-profiles-<5 car. aléatoires>.json` dans `Downloads` externe
- Connexion :
  - Méthode de connexion — `connectionMethod` : `HTTP` / `WEBSOCKET`
  - Adresse — `address` (adresse / nom d'hôte, drapeau pays via GeoIP)
  - Port — `port` (entier)
  - Endpoint — `endpoint` — défaut `/jsonrpc`
  - Chiffrement — `encryption` / `serverSsl` — booléen — `http`→`https`, `ws`→`wss`
  - Certificat personnalisé — `certificate` (X509) — si chiffrement
  - Désactiver la vérification du nom d'hôte — `hostnameVerifier` — booléen
  - Adresse complète calculée affichée : `<protocole>://<adresse>:<port><endpoint>`
- Authentification :
  - Méthode : `NONE` / `TOKEN` / `HTTP`
  - Token — `serverToken` — obligatoire si `TOKEN`
  - Nom d'utilisateur — `serverUsername` — obligatoire si `HTTP`
  - Mot de passe — `serverPassword` — obligatoire si `HTTP`
- Condition de connectivité — un `UserProfile` par condition dans un même multi-profil :
  - Type : `ALWAYS` / `WIFI` / `MOBILE` / `ETHERNET` / `BLUETOOTH`
  - SSID Wi-Fi — `ssids` (liste, séparés par `, `) — seulement si `WIFI`
  - Profil par défaut — `isDefault` — booléen
- Profil « In-App downloader » (aria2 local intégré) :
  - `localhost`, port aléatoire 2000–8000, token aléatoire 8 caractères, endpoint `/jsonrpc`, méthode `WEBSOCKET`, notifications oui (true)
  - États : service démarré / non démarré / non configuré ; démarrage impossible sans permission d'écriture stockage

### Téléchargement direct — global
- Utiliser un téléchargeur externe — `dd_useExternal` — booléen — défaut non — envoie au système / une autre app ; dossier impossible en externe
- Chemin de téléchargement — `dd_downloadPath` — défaut dossier `Downloads` public — sélecteur de dossier (`ACTION_OPEN_DOCUMENT_TREE` avant Android R)
- Téléchargements simultanés max — `dd_maxSimultaneousDownloads` — SeekBar 1–10 — défaut 3
- Reprendre les téléchargements — `dd_resume` — booléen — défaut oui (true) — reprise des téléchargements en pause au démarrage
- Les 3 derniers réglages sont masqués/désactivés si `dd_useExternal` = oui (true)

### Téléchargement direct — par profil (un seul type à la fois)
- Type : `WEB` / `FTP` / `SFTP` / `SMB`
- Web (HTTP/HTTPS) : adresse (`addr`, URL de base), auth — booléen, nom d'utilisateur, mot de passe (auth Basic), `serverSsl` — booléen, certificat X509, `hostnameVerifier` — booléen
- FTP/FTPS : hôte (`hostname`), port (défaut 21), chemin (`path`, défaut `/`), nom d'utilisateur, mot de passe, `serverSsl` — booléen, certificat X509, `hostnameVerifier` — booléen
- SFTP : hôte, port, chemin (défaut `/`), nom d'utilisateur, mot de passe, clé d'hôte (`hostKey`, défaut `\"\"`) — bouton « vérifier la connexion » (première connexion / dépannage)
- Samba/SMB : hôte, anonyme — booléen, nom d'utilisateur, mot de passe, domaine (`domain`), nom du partage (`shareName`), chemin (défaut `/`, relatif au partage jusqu'au dossier de téléchargement d'aria2)

### Notifications
- Activer le service de notification — `a2_enableNotifications` — booléen — défaut oui (true)
- Types de notification — `a2_selectedNotifications` — multi-choix — valeurs : `START` (début), `PAUSE`, `STOP`, `COMPLETE`, `ERROR`, `BTCOMPLETE` (torrent terminé) — défaut : tous
- Démarrer le service de notification au démarrage — `a2_enableNotificationsAtBoot` — booléen — défaut oui (true)
- Service de premier plan (id notification 42, canal `foreground`), action « Arrêter le service » ; mode par téléchargement (GID) via Messenger

### Options aria2
- Options globales — `getGlobalOptions` / `changeGlobalOptions`
- Options par téléchargement — `getDownloadOptions(gid)` / `changeDownloadOptions(gid)`
- Options rapides — sous-ensemble défini par l'utilisateur
- Export des options (fichier) ; avertissement : options non permanentes, réinitialisées au redémarrage
- La liste des options n'est PAS codée en dur dans l'app : elle est renvoyée par le serveur aria2 via RPC (toutes les options aria2 du serveur sont éditables clé/valeur)

### Ajout de téléchargements (libellés `strings.xml` vérifiés)
- Ajouter une URI — `addUri` ; Ajouter un torrent — `addTorrent` ; Ajouter un Metalink — `addMetalink`
- Rechercher des torrents — `searchTorrent` (moteur du développeur)
- Partage de lien : ajout direct OU ouverture WebView pour intercepter le téléchargement (sites sans URL permanente) ; mode bureau WebView (`desktopMode`)
- Mettre en pause à l'ajout — `startPaused` (« Pause download when added »)
- Limite de la fouille : les fichiers d'écrans d'ajout (`AddUriFragment` / `AddTorrentFragment` / `AddMetalinkFragment`) n'ont pas été localisés à leurs chemins supposés (404) — seuls leurs libellés `strings.xml` sont repris, sans champs inventés.

---

## 11. Aria2Android — `devgianlu/Aria2Android` (GPL-3.0, v2.7.0, `versionCode` 77, `minSdk` 21, `targetSdk` 36, parfums `standard` / `foss`, sous-module `devgianlu/aria2lib`)

### Réglages de l'app (un seul écran Général)
- Mode nuit — `nightMode` — booléen

### Clés propres
- Démarrer au démarrage — `startAtBoot` — booléen — défaut non (false) — `BootCompletedReceiver` (`ACTION_BOOT_COMPLETED`)
- Démarrer à l'ouverture de l'app — `startWithApp` — booléen — défaut non (false)
- Début de la session courante — `currentSessionStart` — horodatage (durée de session affichée)
- `bundledWithAria2App` — drapeau de migration (bundle avec Aria2App)

### Clés aria2lib
- Délai de mise à jour des notifications — `updateDelay` — entier (secondes) — défaut 1
- Afficher les performances — `showPerformance` — booléen — défaut oui (true) — notification persistante pendant l'exécution du service
- Port RPC — `rpcPort` — entier — défaut 6800 — validé 1–65535
- Token RPC — `rpcToken` — chaîne (`--rpc-secret`) — champ obligatoire non vide dans l'interface (erreur `invalidToken` si vide) ; valeur par défaut non rapportée ici (chaîne secrète dans le code source, non reproduite)
- Autoriser l'origine « * » — `allowOriginAll` — booléen — défaut non (false) — en-tête `Access-Control-Allow-Origin: *`
- Écouter sur toutes les interfaces — `listenAll` — booléen — défaut non (false)
- Vérifier le certificat — `checkCertificate` — booléen — défaut non (false) — vérification des pairs via autorités de certification
- Dossier de sortie — `outputPath` — défaut dossier `Downloads` public — sélecteur de dossier (avant Android R) ; chemin invalide / non inscriptible refusé
- Options personnalisées — `customOptions` — objet JSON clé/valeur (sans valeur par défaut)
- Sauvegarder la session — `saveSession` — booléen — défaut oui (true)
- Fournisseur de config nue — `bareConfigProvider` — nom de classe

### Écran de configuration (catégories)
- Général : chemin de sortie ; sauvegarder la session ; vérifier le certificat ; démarrer le service au démarrage ; démarrer le service à l'ouverture de l'app ; options personnalisées (nombre d'options affiché, ouvre `ConfigEditorActivity`)
- RPC : port RPC ; token RPC ; écouter sur toutes les interfaces ; Access-Control-Allow-Origin all
- Notifications : afficher les performances ; intervalle de mise à jour (s)
- Logs : journal en direct (100 lignes max, `Aria2Ui.MAX_LOG_LINES`) ; effacer les logs ; adresses IP des interfaces réseau affichées
- Écran verrouillé/déverrouillé selon l'état du service ; permission `WRITE_EXTERNAL_STORAGE` demandée avant Android 13 (refus = service impossible à démarrer) ; fichier de session créé dans le dossier de fichiers de l'app (`session`) si `saveSession`

### Options personnalisées aria2
- Ajouter / modifier / supprimer une option — paire clé + valeur (le préfixe `--` est retiré à la saisie)
- Importer une configuration (depuis un fichier) ; exporter la configuration ; exporter le fichier de session
- Stockage JSON dans les préférences ; appliquées au démarrage du service, après les paramètres codés en dur modifiables, avant ceux non modifiables

### Paramètres aria2 codés en dur au lancement
- Modifiables par les options personnalisées : `--save-session-interval 30` (si `saveSession`) ; `--async-dns true` + `--async-dns-server <net.dns1,net.dns2 système>` ; `--check-certificate true` + `--ca-certificate <cacerts>` (si `checkCertificate`, sinon `--check-certificate false`)
- Non modifiables (écrasent les options personnalisées) : `--daemon false` ; `--enable-color false` ; `--enable-rpc true` ; `--rpc-secret <RPC_TOKEN>` ; `--rpc-listen-port <RPC_PORT>` ; `--dir <OUTPUT_DIRECTORY>` ; `--rpc-listen-all <RPC_LISTEN_ALL>` ; `--rpc-allow-origin-all <RPC_LISTEN_ALL>` — observé dans le code : `rpc-allow-origin-all` reprend la valeur de `listenAll`, pas celle de `allowOriginAll`
- Si `saveSession` : `--input-file <fichier session>` + `--save-session <fichier session>`
- Service : bouton Démarrer/Arrêter (icônes lecture/stop), activité TV dédiée (`TvActivity`, Leanback), menu principal : Options personnalisées / Import-Export / Préférences ; binaire aria2 embarqué (`libaria2c.so`)

---

## 12. LibreTorrent — `proninyaroslav/libretorrent` (GPLv3+, v4.1.1, `versionCode` 9000350, `minSdk` 24, miroir GitHub, source GitLab)

### Apparence
- Thème — liste : Système (valeur `0`, défaut) / Clair (`1`) / Sombre (`2`) — le libellé « Noir » (valeur 3) existe dans `strings.xml` mais n'est pas dans la liste ; le noir pur passe par le commutateur « Fonds noirs »
- Langue — liste — défaut `system` (défaut système) — 35+ langues
- Couleurs dynamiques — booléen — défaut oui (true)
- Fonds noirs — booléen — défaut non (false) — fonds noirs en thème sombre
- Notifications :
  - Notification de fin de torrent — booléen — défaut oui (true)
  - Jouer un son — booléen — défaut oui (true) — absent de `xml-v26`
  - Son de notification — sélecteur de sonnerie — défaut sonnerie de notification système — absent de `xml-v26`
  - Indicateur LED — booléen — défaut oui (true) — absent de `xml-v26`
  - Couleur de la LED — sélecteur de couleur — défaut couleur de marque (`branding_color`) — absent de `xml-v26`
  - Vibration — booléen — défaut oui (true) — absent de `xml-v26`
  - Sur Android 26+, les sous-réglages son / sonnerie / LED / vibration de la notification de fin disparaissent (canaux de notification système)
- Notification de premier plan :
  - Filtre de statut — liste : Tous (`0`) / En téléchargement (`1`, défaut) / Téléchargé (`2`) / Téléchargement des métadonnées (`3`) / Erreur (`4`)
  - Tri — liste (valeurs `0`–`12`) : Nom (A–Z / Z–A) / Date d'ajout (plus récent / plus ancien) / Taille (plus petit / plus grand) / Progression (plus petite / plus grande) / ETA (plus petit / plus grand) / Popularité (plus petite / plus grande) / Pas de tri — défaut Progression décroissante (`7`)
  - Bouton pause combiné — booléen — défaut non (false) — combine pause tout / reprendre tout en un interrupteur

### Comportement
- Seulement les connexions non facturées — booléen — défaut non (false) — Wi-Fi / Ethernet uniquement
- Roaming — booléen — défaut oui (true)
- Démarrage automatique — booléen — défaut non (false) — lance l'app au démarrage de l'appareil
- Trackers par défaut — texte multi-lignes — défaut `\"\"` — un tracker par ligne ; ajoutés automatiquement à chaque torrent ajouté ; utilisés pour récupérer les liens magnet
- Gestion de l'alimentation :
  - Rester en cours d'exécution — booléen — défaut oui (true) — laisse l'app en arrière-plan
  - Fermer après la fin de tous les téléchargements — booléen — défaut non (false)
  - Garder l'appareil éveillé — booléen — défaut non (false)
  - Télécharger et envoyer seulement en charge — booléen — défaut non (false) — met tous les torrents en pause hors chargeur
  - Contrôle de la batterie — booléen — défaut non (false) — dépend de « seulement en charge » — met en pause si batterie sous le seuil (seuil ignoré en charge)
  - Pourcentage de batterie personnalisé — booléen — défaut non (false) — dépend du contrôle de batterie
  - Valeur du pourcentage personnalisé — curseur, pas de 5 — défaut niveau d'alerte batterie basse du système (`config_lowBatteryWarningLevel`)

### Réseau
- Paramètres du proxy — ouvre la sous-page Proxy
- Paramètres I2P — ouvre la sous-page I2P
- Mode anonyme — ouvre la sous-page
- DHT — booléen — défaut oui (true)
- LSD (découverte locale) — booléen — défaut oui (true)
- µTP — booléen — défaut oui (true)
- UPnP — booléen — défaut oui (true)
- NAT-PMP — booléen — défaut oui (true)
- Afficher les erreurs NAT — booléen — défaut non (false)
- Connexions sortantes pour le seed — booléen — défaut oui (true)
- Valider les certificats des trackers HTTPS — booléen — défaut oui (true)
- Ports :
  - Utiliser un port aléatoire — booléen — défaut oui (true) — port de départ aléatoire dans [37000, 57000], port de fin = début + 10
  - Plage de ports (désactivée si port aléatoire) : début — défaut `37000` ; fin — défaut `57010`
- Chiffrement :
  - Connexions entrantes — liste : Préférer (`0`, défaut) / Exiger (`1`) / Désactivé (`2`)
  - Connexions sortantes — liste identique — défaut Préférer (`0`)
- Filtrage IP :
  - Filtrage IP — booléen — défaut non (false)
  - Chemin du fichier de filtre — défaut `null` — formats eMule `.dat` et PeerGuardian `.p2p`

### Proxy
- Type de proxy — liste : (Aucun) (`0`, défaut) / SOCKS4 (`1`) / SOCKS5 (`2`) / HTTP (`3`)
- Adresse — texte — défaut `\"\"`
- Port — nombre — défaut `8080`
- Utiliser aussi pour les connexions — booléen — défaut oui (true) — trackers, pairs et web-seeds via proxy ; DHT non affectée
- Exiger le proxy pour toutes les connexions — booléen — défaut non (false) — désactive DHT, LSD, UPnP et NAT-PMP tant que le proxy est actif
- Nécessite une authentification — booléen — défaut non (false)
- Nom d'utilisateur — texte — défaut `\"\"` — dépend de l'authentification
- Mot de passe — mot de passe — défaut `\"\"` — dépend de l'authentification ; mot de passe enregistré en fichier classique
- Application du proxy différée — booléen — défaut non (false) (interne, `applyProxy`)

### I2P
- Activer I2P — booléen — défaut non (false) — via pont SAM
- Hôte du pont SAM — texte — défaut `127.0.0.1`
- Port du pont SAM — nombre — défaut `7656`
- Autoriser les essaims mixtes — booléen — défaut non (false) — pairs classiques dans les essaims I2P
- Paramètres avancés de tunnel (dépendent d'I2P activé) — curseurs :
  - Quantité de tunnels entrants — 1–10, pas 1 — défaut 3
  - Quantité de tunnels sortants — 1–10, pas 1 — défaut 3
  - Longueur des tunnels entrants — 1–7, pas 1 — défaut 3
  - Longueur des tunnels sortants — 1–7, pas 1 — défaut 3
  - Variance de longueur entrante — 0–7, pas 1 — défaut 0
  - Variance de longueur sortante — 0–7, pas 1 — défaut 0
- Application I2P différée — booléen — défaut non (false) (interne, `applyI2p` ; appliqué après redémarrage)

### Mode anonyme
- Utiliser le mode anonyme — interrupteur — défaut non (false)
- Effets (résumé du code) : pas de user-agent pour les torrents non privés ; trackers uniquement via proxy ; sockets d'écoute fermés ; connexions entrantes via proxy SOCKS5 ou I2P ; NAT-PMP, UPnP, DHT et découverte locale désactivés

### Stockage
- E/S disque POSIX — booléen — défaut non (false) — pour certains systèmes de fichiers de carte SD / pas d'espace d'adressage 64 bits
- Enregistrer les torrents dans — sélecteur de dossier — défaut dossier de téléchargement par défaut (`file://…`)
- Déplacer après le téléchargement :
  - Déplacer après le téléchargement — booléen — défaut non (false)
  - Déplacer après le téléchargement dans — sélecteur de dossier — défaut dossier de téléchargement par défaut
- Enregistrer les fichiers .torrent :
  - Enregistrer les fichiers .torrent — booléen — défaut non (false) — enregistrés au démarrage du téléchargement
  - Enregistrer les fichiers .torrent dans — sélecteur de dossier — défaut dossier de téléchargement par défaut
- Dossier surveillé :
  - Dossier surveillé — booléen — défaut non (false) — les `.torrent` du dossier sont ajoutés automatiquement
  - Dossier à surveiller — sélecteur de dossier — défaut dossier de téléchargement par défaut
  - Supprimer le fichier .torrent après l'ajout — booléen — défaut non (false)

### Limitations
- Gestion automatique — booléen — défaut non (false) — le torrent peut être repris / mis en pause automatiquement (ouvre le dialogue auto-manage)
- Nombre max de connexions — nombre — défaut `200` (min 2)
- Nombre max de connexions par torrent — nombre — défaut `40` (min 2)
- Nombre max de slots d'envoi par torrent — nombre signé — défaut `4` (`-1` = sans limite, selon le dialogue)
- Vitesse :
  - Vitesse max de téléchargement — nombre — défaut `0` (= illimité)
  - Vitesse max d'envoi — nombre — défaut `0` (= illimité)
- File d'attente des torrents (dialogue auto-manage) :
  - Nombre max de téléchargements actifs — défaut 4
  - Nombre max d'envois actifs — défaut 4
  - Nombre max de torrents actifs — défaut 6

### Planification
- Heure de démarrage — booléen — défaut non (false)
- Heure de démarrage — sélecteur d'heure — défaut `540` min (9 h 00)
- Heure d'arrêt — booléen — défaut non (false)
- Heure d'arrêt — sélecteur d'heure — défaut `1260` min (21 h 00)
- Activer le Wi-Fi — case à cocher — défaut non (false) — Wi-Fi activé au démarrage planifié, désactivé à l'arrêt planifié
- Exécuter une seule fois — case à cocher — défaut non (false)

### Flux RSS / Atom
- Actualisation automatique des canaux — booléen — défaut non (false) (ouvre les sous-réglages : activer l'actualisation, intervalle, seulement sur connexions non facturées, roaming)
- Intervalle d'actualisation — liste (ms) : 15 min (`900000`) / 30 min (`1800000`) / 1 h (`3600000`) / 2 h (`7200000`, défaut) / 6 h (`21600000`) / 12 h (`43200000`) / 1 jour (`86400000`)
- Seulement sur connexions non facturées — booléen — défaut non (false)
- Roaming (actualisation) — booléen — défaut oui (true)
- Conserver les articles — liste (ms) : 1 jour (`86400000`) / 2 jours / 4 jours (`345600000`, défaut) / 1 semaine / 2 semaines / 1 mois / 2 mois / 3 mois / Indéfiniment (`0`)
- Démarrage automatique des torrents — booléen — défaut oui (true)
- Pas de doublon — booléen — défaut oui (true) — ignore les titres de fichiers déjà présents
- Par canal (ajout / modification de canal) : nom (optionnel) ; URL du flux ; filtre — mots séparés par `|` dont l'un doit figurer dans le nom, ou expression régulière, un filtre par ligne ; utiliser une expression régulière — `feed_use_regex` — booléen ; téléchargement automatique des torrents — `feed_auto_download` — désactivé par défaut à la création d'un canal ; télécharger immédiatement / ne pas télécharger immédiatement (par article) ; sauvegarder / restaurer une sauvegarde des canaux ; marquer comme lu / non lu

### Streaming
- Activer le streaming — interrupteur — défaut oui (true) — accès aux fichiers d'un torrent par HTTP/S depuis un navigateur ou un lecteur
- Nom d'hôte — texte — défaut `127.0.0.1` — dépend du streaming activé
- Port — nombre — défaut `8800` — dépend du streaming activé

### Journal / logging (pas de `pref_journal.xml` sur `master`)
- Activer le journal — booléen — défaut `SESSION_LOGGING` (build)
- Taille max du journal — entier — défaut `10000`
- Nombre max d'entrées de journal stockées — `pref_journal_max_stored_entries`
- Filtres du journal : session — défaut oui (true) ; DHT — défaut non (false) ; pairs/connexions — défaut non (false) ; UPnP/NAT-PMP — défaut non (false) ; torrent — défaut non (false)
- Enregistrer le journal dans — `pref_journal_save_log_to` ; démarrer / arrêter l'enregistrement

### Ajout, détail et création de torrents (hors écran Réglages)
- Ajout de torrent : fichier `.torrent`, lien HTTP(S), lien magnet, récupération automatique depuis le presse-papiers ; dossier de sauvegarde ; sélection des fichiers ; démarrer le torrent (`add_torrent_start_after_add`) ; téléchargement séquentiel (`add_torrent_sequential_download`) ; télécharger d'abord les premiers et derniers morceaux (`add_torrent_download_first_last_pieces`) ; ignorer le manque d'espace (`add_torrent_ignore_free_space`)
- Fichiers d'un torrent : priorité par fichier — Élevée / Normale / Faible (ignorer le fichier) / Mixte ; changement de priorité pendant le téléchargement ; déplacement des fichiers pendant le téléchargement
- Détail d'un torrent : téléchargement séquentiel ; état, vitesse, téléchargé, ETA, seeds, pairs, leechers, envoyé, ratio de partage, temps actif, temps de seed, morceaux (téléchargés/total, taille de morceau), trackers (état : fonctionne / ne fonctionne pas / mise à jour / pas encore contacté ; ajout/suppression/partage d'URL) ; re-vérification (recheck) ; annonce forcée aux trackers
- Tri de la liste principale : Nom / Date d'ajout / Taille / Progression / ETA / Popularité / Pas de tri — sens croissant / décroissant ; filtres par statut et par date ; tags
- Création de torrent : fichier ou dossier à partager ; URLs de trackers (une par ligne, par ordre de priorité) ; URLs de web-seeds (une par ligne) ; commentaires ; taille des morceaux — Auto / 16 KiB / 32 KiB / 64 KiB / 128 KiB / 256 KiB / 512 KiB / 1 MiB / 2 MiB / 4 MiB / 8 MiB / 16 MiB / 32 MiB ; version du torrent — Hybride / V1 seulement / V2 seulement ; options : démarrer le seed (`option_start_seeding`), torrent privé (`option_private_torrent`) ; ignorer des fichiers (`skip_files`, noms séparés par `|`) ; dossier de sauvegarde du `.torrent`
- Suppression : supprimer avec les fichiers téléchargés — `delete_torrent_dialog_delete_with_downloaded_files`
- Permissions / divers : demander l'accès à tous les fichiers (défaut oui (true)) ; afficher l'avertissement « tous les fichiers » (défaut oui (true)) ; demander la permission de notification (défaut oui (true)) ; dernier dossier du gestionnaire de fichiers (`pref_key_filemanager_last_dir`) ; Android TV ; interface tablette ; BitTorrent 2.0 et WebTorrent (libtorrent4j)
- Limite de la fouille : API GitHub non authentifiée en rate-limit — lectures faites via `raw.githubusercontent.com` (+ miroir GitLab pour `strings_non_translatable.xml`) ; aucun `pref_journal.xml` ni `arrays.xml` sur `master` — les listes sont dans `strings_non_translatable.xml`, le journal dans `SettingsRepository`.

---

## 13. Autres téléchargeurs vérifiés (existence + licence + version ; réglages détaillés non extraits en profondeur — vérification partielle)

- **Comfort** — `d-gibr1l/comfort` — GPL-3.0 — Android 7+ — yt-dlp / gallery-dl / Instaloader / Spotify / aria2 / ffmpeg / Python 3.14.
- **Glypdl** — `sureshsoudararajan/Glypdl` — GPL-3.0-or-later — v4.0.0 — minSdk 26 — dossier `/storage/emulated/0/Download/Glypdl/`.
- **Pull** — `aiyu-ayaan/Pull` — GPL-3.0 — v0.1.1-alpha.4 — Wi-Fi seul : oui.
- **Ketch** — `linroid/Ketch` — Apache-2.0 — Android 8+ — v0.10.5 — permet de vérifier les interfaces réseau, mais pas de bascule Wi-Fi seul dédiée.
- **FrostWire** — `frostwire/frostwire` — GPL-3.0 — Android 3.2.4 build 780 — Wi-Fi seul : oui — vérification partielle.
- **BiglyBT Android** — `BiglySoftware/BiglyBT-Android` — GPL-2.0-or-later — v1.3.4.3 — vérification partielle.
- **Transdroid / Transdrone** — `erickok/transdroid` — GPL-3.0 — v2.5.29 — télécommande de clients torrent distants, ne télécharge pas lui-même — vérification partielle.
- **ZenithW Android** — `boranseasonnew/zenithw-android` — AGPL-3.0-only — README seulement.
- **Risuko** — `YueMiyuki/Risuko` — MIT — Tauri v2 + Vue 3 — build Android existant mais APK en releases non confirmé.
- **Mister Download Manager** — `anefzaoui/misterdownloadmanager` — GPL-3.0 — aperçu Android seulement, compilation depuis la source.
- **Snag** — `SalehTZ/snag` — GPL-3.0 — Flutter — Android 7+.
- **FetchIt** — `tharunbirla/FetchIt` — MIT — v1.4 nov. 2024 — dormant depuis nov. 2024, presque aucun réglage.
- **uTube** — `omer73364/uTube` — MIT — v2.6.0 — vérification partielle.
- **TorrentSearch** — `prajwalch/TorrentSearch` — MIT — v0.5.2 — compagnon de recherche seulement, ouvre les magnets en externe, ne télécharge pas lui-même.
- **Ghost Downloader 3** — `XiaoYouChR/Ghost-Downloader-3` — v4.6.3 — ~21 600 étoiles — Python/Qt — APK Android 9+ arm64-v8a — vérification partielle.
- **Hazel** — `SibtainOcn/Hazel` — GPL-3.0-or-later — Android 7+ — Wi-Fi seul : oui — 1500+ sites — vérification partielle.
- **K-Snag** — existence confirmée via AlternativeTo mais dépôt GitHub introuvable, réglages non extractibles — classé non vérifiable.

---

## 14. Exclus — et pourquoi

- **NovaDL** — propriétaire / TUI PyPI, pas une app Android.
- **JDownloader** — bureau seulement ; l'app Android MyJDownloader est une télécommande.
- **GetTube Android** — abandonné ~2020, pas de source GitHub.
- **Download-Engine** — Windows / Mac / Linux seulement.
- **ZenDownload** — bureau Tauri.
- **Unchained** — Real-Debrid seulement.
- **Total / TDownloader** — source fermée.
- **khushpanchal/Ketch** — bibliothèque, pas une app.
- **uGet Android** — abandonné 2019.
- **KnightLoader** — serveur auto-hébergé + télécommande.
- **YunX** — Android vérifié mais liens cloud chinois, pertinence limitée, non examiné en détail.
- **Nimbus** — bibliothèque Kotlin.
- **SnagOtter** — PWA / site web.
- **Lecteurs audio autonomes** — exclus par consigne.

---

## 15. Wi-Fi seul — récapitulatif (important : James ne veut pas utiliser les données mobiles pour les téléchargements)

- **Wi-Fi seul confirmé, avec bascule dédiée :** Maglev (défaut oui) ; EmuHelper (défaut non, pause réelle sur données mobiles) ; Download Navi (« Connexions non facturées uniquement », défaut non, global + par téléchargement) ; LibreTorrent (« Seulement les connexions non facturées », défaut non) ; Pull ; FrostWire ; Hazel.
- **Wi-Fi seul confirmé indirectement :** Seal (téléchargement sur mobile : défaut non) ; YTDLnis (réseaux facturés : défaut oui — donc téléchargement sur réseaux facturés autorisé par défaut, à désactiver) ; Nexonic (Wi-Fi seul : défaut non).
- **Condition de connectivité par profil :** Aria2App (ALWAYS / WIFI / MOBILE / ETHERNET / BLUETOOTH, avec liste SSID).
- **Pas de Wi-Fi seul :** Gopeed (absence vérifiée) ; HTTP-Downloader2 (aucun réglage trouvé) ; JetBird (aucun réglage trouvé) ; Ketch (vérification d'interfaces seulement, pas de bascule).
- **Non vérifié en détail :** les autres apps de la section 13.

---

## 16. Limites de vérification / points à signaler

1. **Maglev :** section Retry (503) non récupérée ; intervalles RSS / Watch, libellés malentendants, liste des 21 sources de sous-titres et `DEFAULT_SETTINGS` du moteur non lus ; aucun paramètre « budget de données » trouvé.
2. **Nexonic :** divergence README (« jusqu'à 32 » connexions) vs code (1–256, défaut 8).
3. **Download Navi :** écart README (« Multi part downloading (max 16) ») vs code (`MAX_PIECES = 256`) ; dernière release exacte non lisible dans le crawl de la page Releases (contenu tronqué), dernière activité du dépôt : 2025-05-24.
4. **HTTP-Downloader2 :** projet abandonné ; aucun réglage MEGA malgré le drapeau interne `isMegaFirstTime`.
5. **EmuHelper :** liste exacte des collections/consoles du build précompilé absente du dépôt (contenu fourni par l'opérateur) ; seules PS4, Xbox, Xbox 360, PS1, N64 sont nommées dans README/CHANGELOG ; `Catalog.kt.template` non récupérable (404).
6. **Aria2App / Aria2Android / LibreTorrent :** API GitHub non authentifiée en rate-limit pendant la fouille — lectures via `raw.githubusercontent.com` (+ miroir GitLab pour LibreTorrent) ; écrans d'ajout d'Aria2App non localisés (404) — seuls les libellés `strings.xml` repris ; `pref_journal.xml` et `arrays.xml` absents sur `master` de LibreTorrent ; token RPC par défaut d'Aria2Android non reproduit (chaîne secrète dans le code source).
7. **Groupe Download Navi / EmuHelper :** `/tmp` plein (512 Mo, 100 %) — les clones `git` initiaux de JetBird/EmuHelper ont échoué faute de place ; contourné en lisant les fichiers via `raw.githubusercontent.com`.
8. **Section 13 :** vérification partielle (releases / blogs / F-Droid plutôt que code direct) pour FrostWire, BiglyBT, Transdroid, ZenithW, Risuko, uTube, Ghost Downloader 3, Hazel ; FetchIt dormant ; Mister Download Manager et Risuko en aperçu / compilation depuis la source ; Transdroid et TorrentSearch ne téléchargent pas eux-mêmes ; dépôt de K-Snag introuvable.
9. **Aria2Android :** `--rpc-allow-origin-all` reprend la valeur de `listenAll` dans le code, pas celle de `allowOriginAll`.
10. **LibreTorrent :** le thème « Noir » (valeur 3) existe dans `strings.xml` mais pas dans la liste des thèmes ; le noir pur passe par « Fonds noirs » ; sur Android 26+, les sous-réglages son / sonnerie / LED / vibration de la notification de fin disparaissent.
