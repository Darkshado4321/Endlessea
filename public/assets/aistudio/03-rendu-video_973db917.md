# Module 3 — Rendu vidéo (décodage, upscaling, HDR, interpolation, filtres, ambiance)

**Règle d'indépendance.** Ce module n'importe aucun autre module. Il a ses propres réglages, son propre stockage et sa propre interface. Il ne communique que par le contrat de données (voir 00-contrat-et-regles.md). Si un autre module manque, celui-ci fonctionne quand même. Tout accès réseau utilise le bloc réseau de ce module (proxy, DNS, User-Agent), pas celui d'un autre.

Format : nom (clé technique) : valeurs ou plage — défaut.


## Décodeur / Moteur / Rendu

- Profil player (player_profile): Fast, Default, High Quality, GPU HQ, Low Latency, SW Fast — Fast
- Essayer le décodage matériel (try_hw_dec): — true
- Décodeur (bouton lecteur / feuille décodeur): Auto (auto-copy), Auto (auto), SW (no), HW (mediacodec-copy), HW+ (mediacodec) — Auto
- MediaCodec embed (mediacodec_embed): on/off — vidéo directe à l'écran, sans moteur player; force HW ON, Dolby Vision direct ON; bloque gpu-next, Vulkan, deband, YUV420P, Anime4K; sans player: pas de sous-titres ni OSD — false
- Utiliser gpu-next (gpu_next): on/off (vo=gpu-next); sans Vulkan désactive Anime4K; avertissement écran violet si Vulkan off (correctif: opengl-pbo off dans player.conf) — false / true
- Vulkan expérimental (use_vulkan):; grisé si incompatible — false / true
- Import des images Vulkan (vulkan_frame_import): Auto, Direct (direct sampling), Compute (compute shader), Fragment (fragment shader) — Auto
- Dolby Vision direct (dolby_vision_direct): — DV direct vers MediaCodec, sur overlay — false
- Dolby Vision Profile 7 (dovi_profile7): Automatic, Preserve (garder enhancement layer), Hdr10 (base HDR10 seule), Profile81 (convertir en 8.1) — Automatic
- Dolby Vision: Via moteur, selon codecs matériels de l'appareil; routage Auto vers Media3 pour les éléments DV pris en charge
- Dolby Vision: Absent (vérifié)
- Garder la dernière image entre fichiers (keep_video_frame_between_files): — true
- Utiliser le format YUV420P (use_yuv420p): — corrige écrans noirs / plus rapide, qualité réduite; bloqué par MediaCodec embed — false
- Moteur de lecture (playback_engine): Auto, PLAYER, Native — Auto
- Routage automatique: Media3 pour Dolby Vision pris en charge et flux HLS/DASH; PLAYER pour les fichiers ordinaires
- Changement de moteur par vidéo: Bascule PLAYER ↔ Media3/Native depuis les contrôles du décodeur, sans changer la préférence globale; position, piste audio, sous-titres et rotation conservés (handoff)
- Décodeur demandé (requested_decoder): Auto (auto), Auto-copy (auto-copy), SW (no), HW (mediacodec-copy), HW+ (mediacodec, zéro-copie) — « » (la politique de rendu décide)
- Smart Render Backend: Auto-sélection et selon le support de l'appareil; gpu-next + Vulkan = seule sortie avec chemin d'import MediaCodec, donc HW+ (zéro-copie) ne s'engage que là; un build sans support Vulkan réinitialise ces réglages sur OpenGL au premier lancement
- Sous-titres doubles Media3: Pistes dialogue + signes superposées
- Compatibilité audio Media3: Décodeurs de la plateforme; formats compatibles selon l'appareil
- Essayer le décodage matériel: (défaut oui)
- Utiliser gpu-next: (défaut non)
- Debanding: Aucun (défaut), CPU, GPU
- Mise à l'échelle haute qualité: (défaut non) — ewa_lanczossharp
- Mise à l'échelle adaptative des shaders (IA performance): (défaut non) — baisse auto de la qualité Anime4K en cas de frames perdues / retardées
- Utiliser le format YUV420P: (défaut oui)
- Décodeur (sélecteur, panneau lecteur): Auto (auto-copy), Auto (auto), SW (no), HW (mediacodec-copy), HW+ (mediacodec)
- Décodage logiciel — vidéo (software_decoding_key / videoSoftwareDecoding): Automatique (-1), HW+SW (0), SW+HW (2), HW+ (3), HW (1) — écran ancien; nouvel écran: Automatique, Matériel, Logiciel puis Matériel, Matériel puis Logiciel
- Décodage logiciel — audio (audioSoftwareDecoding): Automatique, Matériel, Logiciel puis Matériel, Matériel puis Logiciel
- Décodeur interne: Media3 / ExoPlayer, pistes vidéo / audio / sous-titres, DRM
- Gestionnaire de cache différent: — défaut: non
- Commentaires / Communauté (Commentum): Open Closet, Leaderboard, Avatar Decorations, Nameplates, Profile Effects, Custom Banners, notifications Comment Replies / Mentions / Votes, Markdown Guide, Privacy & Safety, Help & Support — rendu des décorations / nameplates / effets / bannières: chacun
- Décodage matériel: Auto, SW, HW, HW+
- Rendu ASS: résolution des polices, espaces manquants, graisses gras
- Sous-titres multilignes TV qui se chevauchent: corrigé; repli décodeur natif amélioré
- Moteurs: Media3, moteur Player (bascule automatique)
- Moteur de recherche: DuckDuckGo / Google / Bing / Brave
- Mise à jour: 1×/jour, ~50 Mo
- Sites: Yo / Facebook / Instagram / TikTok / X + 1000+ sites
- DRM: jamais supporté
- Moteurs de recherche — a2_searchEngines + cache searchEngineCache / searchEngineCacheAge — recherche de torrents (service du développeur)
- Options player personnalisées: liste vide par défaut; format 1 ligne = 1 option: `key=value`, `#` commentaire, ligne vide ignorée, préfixe `--` accepté, guillemets `\" \"` / `' '` retirés, ligne sans `=` = interrupteur (`key` = `key=yes`, `no-key` = `key=no`); effet bureau uniquement (noyau lecteur)
- exoPlayerInitEffectGraphInAdvance: on, défaut true (Android, graphe d'effets ExoPlayer préparé à l'avance pour l'amélioration vidéo)
- VideoResolverSettings: driver: AUTO (défaut), CHROME, EDGE; headless: on, défaut true; resourceExtractionTimeoutSeconds: défaut 8, options 3, 5, 8, 10, 15, 20, 30; dataSourceBrowserConcurrency: défaut 8, options 1, 2, 4, 8, 12, 16, 24, 32
- GPU nouvelle génération (défaut: non)
- Utiliser YUV420P (défaut: oui)
- Dans le lecteur: Décodeur (Auto / Auto-copie / Logiciel / Matériel / Matériel+; valeurs `auto` / `auto-copy` / `no` / `mediacodec-copy` / `mediacodec`); Filtres vidéo: Luminosité, Saturation, Contraste, Gamma, Teinte
- Si rendu haute qualité activé (WebGPU, voir Avancées): Vue double page: Jamais (défaut) / Toujours / Large; Largeur min. continue 1–100 (défaut 100); Écart continu 1–100 (défaut 10); Mode encoche: Ignorer / Éviter (défaut) / Décaler; Mode encoche double page: Ignorer (défaut) / Éviter / Décaler; Animation de transition: Basique / Retourner / Retourner à gauche / Retourner à droite / Empiler à gauche / Empiler à droite / Empiler vers le haut / Empiler vers le bas / Sphère / Cube intérieur / Cube extérieur / Fondu / Fondu blanc / Aucune; Animation de transition (double page): mêmes 14 valeurs; Rogner au lieu de zoomer; Désactiver les gestes de double-clic; Rendu rapide uniquement; Shaders WGSL importés par l'utilisateur (fichiers `.wgsl`, aucun shader intégré): Filtres d'image (liste, dans l'ordre) / Filtres de tuiles (liste, dans l'ordre) / Upscaler (1 max, sinon défaut) / Downscaler (1 max, sinon défaut), chaque shader avec ses paramètres (`//!PARAM`, valeurs réglables)
- Lecteur: Utiliser le rendu haute qualité (WebGPU; défaut: non)
- Vue d'ensemble (hub Lecteur): Lecteur interne, Décodeur, Audio, Boutons personnalisés, Avancé. Sur TV: Lecteur TV (bêta) — lecteur pensé pour la télécommande / lecteur d'origine.
- Activer gpu-next: oui/non, défaut non
- Utiliser le format de pixel YUV420P: oui/non, défaut oui
- Réglages de debanding (panneau vidéo en lecture): Itérations 0–16 (défaut 1), Seuil 0–200 (défaut 48), Plage 1–64 (défaut 16), Grain 0–200 (défaut 32)
- Filtres vidéo (panneau vidéo en lecture, chacun −100 à +100, défaut 0): Luminosité, Saturation, Contraste, Gamma, Teinte

## Anime4K / Upscaling

- Anime4K (enable_anime4k): on/off; incompatible gpu-next sans Vulkan; bloqué par MediaCodec embed et par player.conf (glsl-shaders, opengl-pbo, opengl-early-flush, vd-lavc-dr, gpu-api, gpu-context); si activé, bascule auto sur le moteur gpu legacy (shaders incompatibles avec gpu-next) — false
- Mode Anime4K (anime4k_mode): OFF, A, B, C, A+, B+, C+, ARTCNN; OFF, A, B, C, A+, B+, C+ (pas d'ARTCNN) — OFF
- Chaînes par mode: A: Restore CNN → Upscale CNN x2 → AutoDownscalePre x2 → Upscale CNN x2; B: Restore CNN Soft → Upscale → AutoDownscalePre → Upscale; C: Upscale Denoise CNN x2 → AutoDownscalePre → Upscale; A+: Restore → Upscale → AutoDownscalePre → Restore → Upscale; B+: Restore Soft → Upscale → AutoDownscalePre → Restore Soft → Upscale; C+: Upscale Denoise → AutoDownscalePre → Restore → Upscale; ARTCNN: Ani4Kv2_ArtCNN_C4F32_i2_CMP.glsl seul (après Anime4K_Clamp_Highlights.glsl, toujours en premier)
- Chaînes par mode: Toujours Anime4K_Clamp_Highlights d'abord; A: Restore → Upscale x2 → AutoDownscalePre x2 → Upscale x2; B: Restore Soft → Upscale x2 → AutoDownscalePre x2 → Upscale x2; C: Upscale Denoise x2 → AutoDownscalePre x2 → Upscale x2; A+: A puis Restore → Upscale; B+: B puis Restore Soft → Upscale; C+: Denoise → AutoDownscalePre → Restore → Upscale
- Qualité Anime4K (anime4k_quality): FAST (shaders S), BALANCED (M), HIGH (L) — BALANCED / FAST
- Activer en 4K (anime4k_in_4k): — active Anime4K en (charge ) — false
- Garde-fou: Désactivation automatique d'Anime4K pour le contenu haute résolution
- Bridage thermique Anime4K: Rétrogradation automatique de la qualité quand la marge thermique passe sous 40 %
- Assombrir les lignes (anime4k_darken): — passe Darken après l'upscaler (Anime4K_Darken_Fast / HQ) — false
- Amincir les lignes (anime4k_thin): — passe Thin (Anime4K_Thin_Fast / HQ) — false
- Déflouter (anime4k_deblur): — passe DoG Deblur avant (Anime4K_Deblur_DoG.glsl), plus coûteux GPU — false
- Shaders Anime4K embarqués: 23 fichiers (/anime4k/): Anime4K_Clamp_Highlights, Anime4K_AutoDownscalePre_x2, /L, /L, /L, /L, /VeryFast, /VeryFast, Anime4K_Deblur_DoG, Anime4K_Deblur_Original, Ani4Kv2_ArtCNN_C4F32_i2_CMP — précision mediump (FP16) injectée, sauf passes en highp (FP32); 23 shaders; 15 fichiers (Anime4K_*: Restore_CNN, Restore_CNN_Soft, Upscale_CNN_x2, Upscale_Denoise_CNN_x2, AutoDownscalePre_x2, Clamp_Highlights — chacun en /L)
- Tailles CNN: S (Small) — le plus rapide, qualité la plus basse; M (Medium) — 2x plus lent que S; L (Large) — 2x plus lent que M; VL (Very Large) — 2x plus lent que L; UL (Ultra Large) — 2x plus lent que VL, qualité la plus haute
- Restore/: Anime4K_Clamp_Highlights.glsl, //UL.glsl, //UL.glsl, Anime4K_Restore_GAN_UL.glsl, Anime4K_Restore_GAN_UUL.glsl
- Upscale/: //UL.glsl, //UL.glsl (dossier Upscale+Denoise/),,,, Anime4K_3DGraphics_AA_Upscale_x2_US.glsl, Anime4K_3DGraphics_Upscale_x2_US.glsl, Anime4K_Upscale_DTD_x2.glsl, Anime4K_Upscale_DoG_x2.glsl, Anime4K_Upscale_Deblur_DoG_x2.glsl, Anime4K_Upscale_Deblur_Original_x2.glsl, Anime4K_Upscale_Original_x2.glsl, Anime4K_AutoDownscalePre_x2.glsl, Anime4K_AutoDownscalePre_x4.glsl
- Denoise/: Anime4K_Denoise_Bilateral_Mean.glsl, Anime4K_Denoise_Bilateral_Median.glsl, Anime4K_Denoise_Bilateral_Mode.glsl
- Deblur/: Anime4K_Deblur_DoG.glsl, Anime4K_Deblur_Original.glsl
- Experimental-Effects/: /VeryFast.glsl, /VeryFast.glsl
- Mode A (HQ): Clamp_Highlights → Restore_CNN_VL → Upscale_CNN_x2_VL → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_M — cibles: la plupart des anime 1080p, certains anime 720p anciens, la plupart des vieux anime SD, fort flou, artefacts de rééchantillonnage, smearing de compression
- Mode B (HQ): Clamp_Highlights → Restore_CNN_Soft_VL → Upscale_CNN_x2_VL → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_M — cibles: certains anime 1080p, la plupart des anime 720p, anime 1080p→720p downscalés, faible flou, ringing de downsampling
- Mode C (HQ): Clamp_Highlights → Upscale_Denoise_CNN_x2_VL → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_M — cibles: anime 1080p→480p downscalés, rarement films d'animation 1080p, images sans dégradation, wallpapers, art Pixiv
- Mode A+A (HQ): Clamp_Highlights → Restore_CNN_VL → Upscale_CNN_x2_VL → Restore_CNN_M → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_M
- Mode B+B (HQ): chaîne Mode B + second passage Restore (même principe que A+A)
- Mode C+A (HQ): Clamp_Highlights → Upscale_Denoise_CNN_x2_VL → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Restore_CNN_M → Upscale_CNN_x2_M
- Modes secondaires: A→A+A, B→B+B, C→C+A — réservés aux ratios d'upscale x2 ou plus — variantes libres: B+A, A+B, B+A+A (non officielles)
- Modes Fast (GPU modestes) — tailles: Mode A (Fast): Clamp_Highlights → Restore_CNN_M → Upscale_CNN_x2_M → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_S; Mode B (Fast): Clamp_Highlights → Restore_CNN_Soft_M → Upscale_CNN_x2_M → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_S; Mode C (Fast): Clamp_Highlights → Upscale_Denoise_CNN_x2_M → AutoDownscalePre_x2 → AutoDownscalePre_x4 → Upscale_CNN_x2_S — profile=gpu-hq dans ces blocs
- Raccourcis input.conf documentés: CTRL+1 = Mode A (HQ), CTRL+2 = Mode B (HQ), CTRL+3 = Mode C (HQ), CTRL+4 = Mode A+A (HQ), CTRL+5 = Mode B+B (HQ), CTRL+6 = Mode C+A (HQ), CTRL+0 = off (change-list glsl-shaders clr)
- Conditions //!WHEN: Anime4K_Upscale_CNN_x2_M: //!HOOK MAIN, //!WHEN OUTPUT.w MAIN.w / 1.200 > OUTPUT.h MAIN.h / 1.200 > * (upscale ≥ 1,2x); Anime4K_Restore_CNN_M: //!HOOK MAIN, sans condition de taille; Anime4K_AutoDownscalePre_x2: //!HOOK MAIN, //!WHEN OUTPUT.w NATIVE.w / 2.0 < OUTPUT.h NATIVE.h / 2.0 < * OUTPUT.w NATIVE.w / 1.2 > OUTPUT.h NATIVE.h / 1.2 > * *; Anime4K_AutoDownscalePre_x4: //!HOOK MAIN, //!WHEN OUTPUT.w NATIVE.w / 4.0 < OUTPUT.h NATIVE.h / 4.0 < * OUTPUT.w NATIVE.w / 2.4 > OUTPUT.h NATIVE.h / 2.4 > * *
- Android: player ≥ juin 2021 requis; bug connu player-android: max(a, 0) avec a en vec4 ne compile pas → remplacer par max(a, vec4(0)) / max(a, vec4(0.0)), sinon écran bleu; config Android fonctionnelle citée: vo=gpu-next, gpu-api=opengl, gpu-context=android, hwdec=mediacodec-copy, hwdec-codecs=all, vd-lavc-threads=4, dither-depth=auto
- Fichiers (releases): FSRCNNX_x2_8-0-4-1.glsl (8 filtres), FSRCNNX_x2_16-0-4-1.glsl (16 filtres), FSRCNNX_x2_8-0-4-1_LineArt.glsl (variante LineArt, dataset lignes plates uniquement), FSRCNNX_x2_16-0-4-1_LineArt.glsl (nom cité dans des configs; présence en release non vérifiée); anciens (releases 1.0 et antérieures): FSRCNN_x2_r2_32-0-2.glsl, FSRCNN_x2_r2_16-0-2.glsl, FSRCNN_8-0-2_x2.glsl; version 0-4-1; réseaux entraînés avec --distort=True (réduction de légers artefacts de compression); variante « strong compression artifacts » citée dans la release (fichier séparé, nom non vérifié)
- Conditions et options: //!WHEN OUTPUT.w LUMA.w / 1.2 > OUTPUT.h LUMA.h / 1.2 > * (upscale ≥ 1,2x); fbo-format=rgba16f (rgba16hf pour Vulkan et d3d11) — requis; profile=gpu-hq; chaîne type: FSRCNNX_x2_8-0-4-1.glsl (luma x2) → SSimDownscaler.glsl (downscale) → KrigBilateral.glsl (chroma); scale=spline36 (ou ewa_lanczos), cscale=spline36, dscale=mitchell, dither-depth=auto, correct-downscaling=yes, linear-downscaling=yes (ou no avec SSimDownscaler), sigmoid-upscaling=yes, deband=yes; pour SSimDownscaler: dscale=lanczos, linear-downscaling=no
- Modèle: Architecture — Blocs / couches — Filtres — Paramètres — Usage
- R16F96: R — 16 blocs résiduels — 96 — ~4 M — Reconstruction max, non temps réel
- R8F64: R — 8 blocs résiduels — 64 — ~926 k — Non temps réel, équilibré
- C4F32: C — 4 couches — 32 — ~48 k — Temps réel si matériel suffisant
- C4F16: C — 4 couches — 16 — ~12 k — Temps réel, léger
- C: convolutions + une longue connexion skip; ONNX + GLSL — R: plus profond, blocs résiduels + short-skip; ONNX uniquement
- Suffixes: Sans suffixe: doubleur luma neutre 2x; DS: doubleur luma, débruite + accentue (denoise and sharpen); DN: doubleur luma, débruite + adoucit (denoise and soften); Chroma: reconstruction chroma; contenu 4:2:0 BT.709 YCbCr; chroma à upscaler en bilinéaire d'abord; Chroma_DN: reconstruction + débruitage chroma; contenu 4:2:0 BT.709 YCbCr bruité; chroma en bilinéaire d'abord; JPEG444: nettoyage artefacts JPEG; JPEG 4:4:4; modèle 1x RGB; JPEG420: nettoyage artefacts JPEG + corrige le sous-échantillonnage chroma; JPEG 4:2:0; modèle 1x RGB
- Fichiers GLSL (GLSL/): ArtCNN_C4F16.glsl, ArtCNN_C4F16_DN.glsl, ArtCNN_C4F16_DS.glsl, ArtCNN_C4F32.glsl, ArtCNN_C4F32_DN.glsl, ArtCNN_C4F32_DS.glsl, / (modèles expérimentaux); anciens / Legacy: ArtCNN_Legacy_C4F16_DS_YCbCr.glsl, ArtCNN_Legacy_C4F16_RGB.glsl, ArtCNN_Legacy_C4F16_YCbCr.glsl; modèles ONNX uniquement (pas de GLSL): ArtCNN_R8F64, ArtCNN_R16F96, ArtCNN_R8F64_Chroma, ArtCNN_R8F64_Chroma_DN, ArtCNN_R8F64_JPEG444, ArtCNN_R8F64_JPEG420, ArtCNN_R8F64_JPEG444_YCbCr (expérimental), ArtCNN_R8F64_JPEG420_YCbCr (expérimental); ArtCNN_R16F96_Chroma: retiré (gain insuffisant vs R8F64)
- Conditions (ArtCNN_C4F16.glsl): Passes: Conv2D, Conv2D-1-ReLU, Conv2D-2-ReLU, Conv2D-3-ReLU (+ passes suivantes); //!HOOK LUMA, //!WIDTH LUMA.w 2.0 *, //!HEIGHT LUMA.h 2.0 *, //!COMPONENTS 4; //!WHEN OUTPUT.w LUMA.w / 1.3 > OUTPUT.h LUMA.h / 1.3 > * (upscale ≥ 1,3x); compute shader; F16 = 16-bit float, F32 = 32-bit float; limite d3d11: seuls les builds C4F16 fonctionnent (C4F32 et _CMP dépassent les limites de constant-buffer / shared memory)
- player.conf: vo=gpu-next; glsl-shader="path/to/shader/ArtCNN_C4F32.glsl" (un seul modèle à la fois; les combiner n'a pas de sens); mesures citées (2x, image anime): ArtCNN-C4F32 35,63 dB / 7,2 ms; ArtCNN-C4F16 34,42 dB / 2,0 ms (RTX 4090, CuNNy)
- Conditions: Downscaling I: //!WHEN NATIVE_CROPPED.h OUTPUT.h <; Downscaling II: //!WHEN NATIVE_CROPPED.w OUTPUT.w <; var: //!WHEN NATIVE_CROPPED.h OUTPUT.h <; final pass: //!WHEN NATIVE_CROPPED.h OUTPUT.h < — actif uniquement en upscale (source < sortie)
- Paramètres: Kernel(x) = MN(0.334, 0.333, abs(x)) — Mitchell, B=0,334, C=0,333 (2 occurrences, passes I et II); taps = 2.0 (passes I et II); spread = 1.0 / 4.0 (passe var); oversharp = 0.5 (final pass); taps = 3.0, Kernel(x) = cos(acos(-1.0)*(x)/taps) — noyau Hann (final pass); Luma(rgb) = dot(rgb*rgb, vec3(0.2126, 0.7152, 0.0722))
- Options associées: scale=haasnsoft, dscale=mitchell, cscale=ewa_lanczossoft
- Variantes de Kernel (à éditer dans le fichier, 2 occurrences de #define Kernel(x) MN(0.334, 0.333, abs(x))): Catmull-Rom: MN(0, 0.5, abs(x)); Mitchell: MN(0.334, 0.333, abs(x)); Robidoux: MN(0.3782, 0.3109, abs(x))
- Conditions: L2 pass 1: //!WHEN NATIVE_CROPPED.h POSTKERNEL.h >; L2 pass 2: //!WHEN NATIVE_CROPPED.w POSTKERNEL.w >; mean & R: //!WHEN NATIVE_CROPPED.h POSTKERNEL.h >; final pass: //!WHEN NATIVE_CROPPED.h POSTKERNEL.h > — actif uniquement en downscale (source > sortie)
- Paramètres: L2 pass: Kernel(x) = MN(.0,.5, abs(x)) — Catmull-Rom, B=0, C=0,5; taps = 2.0; axis = 1 puis axis = 0; offset = vec2(0,0); variante /23 (deus0ww): Kernel(x) = MN(0.3782157550939987, 0.3108921224530007, abs(x)) — Robidoux; Luma(rgb) = dot(rgb, vec3(0.212655, 0.715158, 0.072187)); mean & R: oversharp = 0.0, sigma_nsq = 10. / (255.*255.), locality = 2.0, Kernel(x) = pow(1.0 / locality, abs(x)), taps = 3.0; final pass: locality = 2.0, Kernel(x) = pow(1.0 / locality, abs(x)), taps = 3.0, Gamma(x) = pow(x, vec3), GammaInv(x) = pow(clamp(x, 0.0, 1.0), vec3(2.0))
- Options associées: dscale=mitchell, linear-downscaling=no — réglé pour Mitchell + linear-downscaling=no
- 3 passes: 1. Downscaling Y pass 1; 2. Downscaling Y pass 2; 3. Upscaling UV
- Conditions (les 3 passes): //!HOOK CHROMA, //!WHEN CHROMA.w LUMA.w < (chroma < luma, ex. 4:2:0)
- Pass 1: //!BIND LUMA, //!BIND HOOKED, //!SAVE LOWRES_Y, //!WIDTH LUMA.w, axis = 1, offset = vec2(0), Kernel(x) = dot(vec3(0.42659, -0.49656, 0.076849), cos(vec3(0, 1, 2) * acos(-1.) * (x + 1.)))
- Pass 2: //!BIND LOWRES_Y, //!BIND HOOKED, //!SAVE LOWRES_Y, axis = 0, offset = vec2(0), même Kernel(x)
- Pass 3 (Upscaling UV): //!BIND HOOKED, //!BIND LUMA, //!BIND LOWRES_Y, //!WIDTH LUMA.w, //!HEIGHT LUMA.h — sigma_nsq = 256.0 / (255.0 * 255.0), N = 8, bitnoise = 1.0 / (2.0 * 255.0), noise = 0.05, chromaOffset = vec2(0.0, 0.0), lumaOffset = (-vec2(0.0, 0.0) * LUMA_size * CHROMA_pt) (pass 1), taps = 3, Kernel(x) = cos(acos(-1.0) * (x) / float(taps)) — noyau Hann, radius = 1.5, localVar, Var = localVar + total.z
- Options associées: cscale=mitchell, sigmoid-upscaling=yes — remplacé par CfL_Prediction dans classicjazz/player-config (benchmarks supérieurs, pas de problème chromaloc)
- CfL_Prediction.glsl — auteur: João Chrisóstomo, 2023, MIT — //!HOOK CHROMA, //!WHEN CHROMA.w LUMA.w < — 4 passes: 1. Chroma From Luma Prediction (Hermite 1st step, Downscaling Luma) — //!BIND LUMA, //!BIND HOOKED, //!SAVE LUMA_LOWRES, //!WIDTH CHROMA.w, //!HEIGHT CHROMA.h; 2. Chroma From Luma Prediction (Hermite 2nd step, Downscaling Luma); 3. Chroma From Luma Prediction (Upscaling Chroma) — //!BIND CHROMA, //!BIND LUMA, //!BIND LUMA_LOWRES; 12 pixels chroma, 12 pixels luma, comp_wd (distance); chroma_min / chroma_max (clamp); 4. Chroma From Luma Prediction (Smoothing Chroma) — paramètres //!PARAM: chroma_offset_x — TYPE float, défaut 0.0; chroma_offset_y — TYPE float, défaut 0.0; distance_coeff — TYPE float, MINIMUM 0.0; intensity_coeff — TYPE float, MINIMUM 0.0 (valeurs par défaut de distance_coeff / intensity_coeff: non relevées dans le fichier lu)
- CfL_Prediction_Lite.glsl — même auteur, version légère — 2 étapes: Downscaling Luma → Upscaling Chroma — //!WHEN CHROMA.w LUMA.w < — paramètres réglables (préréglés dans le fichier, lignes 55-57): ar_strength (force anti-ringing), mix_coeff (balance spatial / statistique), corr_exponent (poids de la corrélation luma-chroma) — valeurs numériques par défaut: non vérifiées — usage cité: anime, sports, systèmes peu puissants
- //!HOOK OUTPUT, //!BIND HOOKED, //!DESC adaptive-sharpen — conçu pour usage post-resize — exigences: entrée gamma-corrigée, cible de rendu en virgule flottante
- Paramètres (#define, second pass): curve_height = 1.0 — contrôle principal de la force [>0]; overshoot_ctrl = false — autorise un overshoot plus élevé sur les pixels de bord; curveslope = 0.5 — pente de la courbe d'accentuation; L_compr_low = 0.167 — compression des hautes lumières, défaut (~6x); L_compr_high = 0.334 — compression des hautes lumières, entouré de bords (~3x); D_compr_low = 0.250 — compression des ombres, défaut (4x); D_compr_high = 0.500 — compression des ombres, entouré de bords (2x); scale_lim = 0.1 — changement max absolu avant compression [>0.01]; scale_cs = 0.056 — pente de compression au-dessus de scale_lim; pm_p = 1.0 — exposant de la moyenne de puissance [>0–1.0]
- Variantes de fichiers citées dans les configs: adaptive-sharpen.glsl, Adaptive-sharpen-0.30.glsl, adasharp_luma.glsl (le nombre = curve_height) — ordre des passes important: ordre inversé ou canal alpha tronqué = écran vert
- AMD FidelityFX CAS v1.2 (port player par agyild): //!HOOK LUMA (2 passes: linéarisation, upsampling + sharpening); aussi variante //!HOOK OUTPUT — //!PARAM Sharpness — TYPE CONSTANT float, MINIMUM 0.0, MAXIMUM 1.0, défaut 0.0 — //!PARAM BetterDiagonals (plage non relevée) — //!PARAM UsePreciseMath (ancien nom CAS_GO_SLOWER) — //!WHEN OUTPUT.w OUTPUT.h * LUMA.w LUMA.h * > (upscale uniquement) — //!WIDTH / //!HEIGHT: jusqu'à 2x (au-delà, scalers player) — ancienne variante: #define SHARPENING 1.0 (0.0–1.0), #define CONTRAST 0.0 (0.0–1.0)
- glsl-shader=<fichier> — charge un shader (remplace la liste)
- glsl-shaders=<fichier1;fichier2;...> — liste de shaders, séparateur; (Unix:: dans input.conf entre guillemets)
- glsl-shaders-append=<fichier> — ajoute un shader à la liste
- glsl-shaders-clr — vide la liste
- glsl-shader-opts=<param=valeur,...> / glsl-shader-opts-append=<param=valeur> — paramètres //!PARAM des shaders
- profile=<nom> — high-quality, fast; gpu-hq = ancien alias déprécié de high-quality
- profile-cond=<condition> — profil conditionnel (ex. get("") == "bt.2020", width, height)
- profile-restore=copy / copy-equal
- profile-desc=<description>
- include=~~/hdr-toys.conf
- Chemins Android player-android: /storage/emulated/0/Android/data/is.xyz.player/files/shaders/
- Chemins Android génériques: ///shaders/
- ~~/ = dossier de config player
- Profils conditionnels (exemples documentés): [4K] — hauteur ≥ 2160: CfL_Prediction + SSimSuperRes; pas de ravu-zoom; [1080p-1440p] — hauteur ≥ 1080 et < 2160: ravu-zoom + CfL_Prediction + SSimSuperRes; profile-cond avec width, height,,, file-format
- vo=<driver> — gpu, gpu-next (défaut depuis player 0.41), libplayer, mediacodec_embed, vdpau, vaapi, dmabuf-wayland, null, caca, sdl, x11, wayland, drm, kitty, tct
- gpu-api=<type1,type2,...> — auto (défaut), opengl, vulkan, d3d11
- gpu-context=<context1,context2,...> — android, d3d11, angle, x11, wayland, dxinterop, drm, x11egl
- opengl-es=<mode> — auto (défaut), yes (GLES uniquement), no (GL desktop uniquement)
- fbo-format=<fmt> — rgb8, rgb10, rgb10_a2, rgb16, rgb16f, rgb32f, rgba12, rgba16, rgba16f, rgba16hf, rgba32f
- spirv-compiler=<compiler> — compilateur SPIR-V (Vulkan / d3d11); gpu-debug=yes; opengl-pbo, opengl-glfinish, opengl-swapinterval
- hwdec=<api1,api2,...|no|auto|auto-copy|auto-safe|auto-unsafe> — valeurs d'API: mediacodec, mediacodec-copy, mediacodec_embed, vaapi, vdpau, nvdec, d3d11va, d3d11va-copy, dxva2, videotoolbox, vulkan, cuda, drm, rkmpp — mediacodec: requiert vo=gpu --gpu-context=android ou vo=mediacodec_embed (Android uniquement) — mediacodec-copy: copie les frames vers OpenGL — requis pour que les shaders GLSL traitent la vidéo
- hwdec-codecs=<codec1,codec2,...|all> — ex. h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1; hwdec-extra-frames=<auto|N>; hwdec-image-format=<name>; hwdec-software-fallback=<yes|no|N>; hwdec-threads=<N>; vd-lavc-fast=yes, vd-lavc-skiploopfilter=<skip|nonref|bidir|nonkey|all>, vd-lavc-threads=<N>
- profile=high-quality — scale=ewa_lanczossharp + ajustements hdr-peak-percentile, hdr-contrast-recovery; profile=fast — scale=bilinear, pas de dithering, pas de linear/sigmoid, pas de détection de pic HDR par frame; gpu-hq — ancien alias déprécié de high-quality; vérification locale: player --show-profile=high-quality
- scale=<filter> — upscale luma. Défaut: lanczos. Profil fast: bilinear. Profil high-quality: ewa_lanczossharp.
- cscale=<filter> — upscale chroma. Si non défini, suit scale. Ignoré si image non sous-échantillonnée.
- dscale=<filter> — downscale. Défaut: hermite.
- tscale=<filter> — interpolation temporelle (frames), seulement si interpolation=yes. Défaut: oversample.
- Valeurs documentées (manuel): bilinear, lanczos, ewa_lanczos, ewa_lanczossharp, ewa_lanczos4sharpest, mitchell, hermite, catmull_rom, oversample, linear
- Valeurs tscale courantes: oversample, linear, catmull_rom, mitchell, gaussian, bicubic (ordre net → flou)
- Liste complète: player --scale=help, player --tscale=help
- Détails filtres: mitchell — B=, C=, support rayon 2.0; réglables via scale-param1 / scale-param2; catmull_rom — B=0.0, C=0.5; hermite — B=0.0, support rayon 1.0; ewa_lanczos — alias jinc-windowed jinc; rayon via scale-radius; ewa_lanczos4sharpest — anti-ringing intégré sur vo=gpu-next; lanczos — alias sinc-windowed sinc; taps via scale-radius
- scale-param1=<value>, scale-param2=<value>, cscale-param1, cscale-param2, dscale-param1, dscale-param2, tscale-param1, tscale-param2 — défaut default
- scale-blur=<value>, cscale-blur, dscale-blur, tscale-blur
- scale-clamp=<0.0-1.0>, cscale-clamp, dscale-clamp, tscale-clamp — défaut 0.0, sauf tscale-clamp = 1.0
- scale-radius=<value>, cscale-radius, dscale-radius, tscale-radius
- scale-antiring=<value>, cscale-antiring, dscale-antiring, tscale-antiring — défaut 0.0; dscale-antiring désactivé pour filtres séparables
- scale-taper=<value>, scale-wtaper, dscale-taper, dscale-wtaper, cscale-taper, cscale-wtaper, tscale-taper, tscale-wtaper
- scale-window=<window>, cscale-window, dscale-window, tscale-window
- scale-wparam=<window>, cscale-wparam, dscale-wparam, tscale-wparam
- scaler-resizes-only
- correct-downscaling=<yes|no>; linear-downscaling=<yes|no>; sigmoid-upscaling=<yes|no>; sigmoid-center=<value>; sigmoid-slope=<value>; linear-upscaling=<yes|no> (option citée dans le manuel, section )
- dither-depth=<N|no|auto> — défaut auto; no = pas de dithering; 8 = dither 8 bits; dither=<fruit|ordered|error-diffusion|no> — défaut fruit; dither-size-fruit=<2-8> — défaut 6 (matrice 64x64); temporal-dither=<yes|no>; error-diffusion=<kernel> — requiert compute shaders + shared memory; repli fruit si insuffisant
- Pas de réglage UI pour scale/scaler, dither, dither-depth, sigmoid-upscaling, linear-scaling, correct-downscaling, tone-mapping-mode (hable/mobius…), hdr-peak-percentile: seulement via player.conf (, gamut-mapping-mode cédables)
- Activer Anime4K: (défaut non)
- Mode Anime4K: OFF (défaut), A, B, C, A+, B+, C+
- A: Restore CNN → Upscale CNN x2 → AutoDownscalePre x2 → Upscale CNN x2
- B: Restore CNN Soft → Upscale CNN x2 → AutoDownscalePre x2 → Upscale CNN x2
- C: Upscale Denoise CNN x2 → AutoDownscalePre x2 → Upscale CNN x2
- A+: Restore → Upscale → AutoDownscalePre → Restore → Upscale
- B+: Restore Soft → Upscale → AutoDownscalePre → Restore Soft → Upscale
- C+: Upscale Denoise → AutoDownscalePre → Restore → Upscale
- Toujours en premier
- Qualité Anime4K: FAST (S), BALANCED (M, défaut), HIGH (L)
- Shaders copiés: → stockage interne; chaîne jointe par
- Fichiers utilisés
- Activer shaders (shaders): — défaut: non
- Profil shader (shaderProfile): MID-END, HIGH-END, CUSTOM — défaut: MID-END
- Shader choisi (shader): nom, vide = aucun — défaut: vide
- Shaders personnalisés (customShaders): liste de fichiers — défaut: vide
- MID-END — Mode A (Fast)
- MID-END — Mode B (Fast)
- MID-END — Mode C (Fast)
- MID-END — Mode A+A (Fast): Clamp_Highlights, Restore_CNN_VL, Upscale_CNN_x2_VL, Restore_CNN_M, Upscale_CNN_x2_M
- MID-END — Mode B+B (Fast): Clamp_Highlights, Restore_CNN_Soft_VL, Upscale_CNN_x2_VL, Restore_CNN_Soft_M, Upscale_CNN_x2_M
- MID-END — Mode C+A (Fast): Clamp_Highlights, Upscale_Denoise_CNN_x2_VL, Restore_CNN_M, Upscale_CNN_x2_M
- HIGH-END — Mode A (HQ): Clamp_Highlights, Restore_CNN_VL, Upscale_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M
- HIGH-END — Mode B (HQ): Clamp_Highlights, Restore_CNN_Soft_VL, Upscale_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M
- HIGH-END — Mode C (HQ): Clamp_Highlights, Upscale_Denoise_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M
- HIGH-END — Mode A+A (HQ): Clamp_Highlights, Restore_CNN_VL, Upscale_CNN_x2_VL, Restore_CNN_M, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M
- HIGH-END — Mode B+B (HQ): Clamp_Highlights, Restore_CNN_Soft_VL, Upscale_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Restore_CNN_Soft_M, Upscale_CNN_x2_M
- HIGH-END — Mode C+A (HQ): Clamp_Highlights, Upscale_Denoise_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Restore_CNN_M, Upscale_CNN_x2_M
- Installation Anime4K: téléchargement zip Anime4K v4.0.1, import, suppression
- Import shader: fichiers
- Pas d'autre upscaler embarqué: FSRCNNX, ArtCNN: absents du code
- Télécharger les shaders: bouton — ~17 Mo, fichier (dépôt, dossier)
- Activer les shaders (Enable Shaders): (défaut: non) — nécessite le moteur MediaKit; si activé sans choix, mode B sélectionné
- Supprimer les shaders (Delete Shaders): bouton
- Profil appareil (Device Performance Tier / Choose Shader Profile): MID-END, HIGH-END — suffixe du shader: (Fast) en MID-END, (HQ) en HIGH-END
- Mode de shader (Shader Mode): Default (aucun shader), Mode A, Mode B, Mode C, Mode A+A, Mode B+B, Mode C+A — noms des shaders:; A = lignes, B = doux, garde le grain, C = débruitage + upscale, A+A = plus lourd, B+B = lourd, C+A = propre puis net
- Presets de couleurs (Color Preset / currentVisualProfile): natural (défaut), vivid, cinema, anime_soft (Soft), warm, cool, anime_4k, cinema_hdr, vivid_pop, dark, grayscale — chaque preset: 3 couleurs
- Raccourcis clavier (Desktop uniquement): CTRL+1 = Mode A, CTRL+2 = Mode B, CTRL+3 = Mode C, CTRL+4 = Mode A+A, CTRL+5 = Mode B+B, CTRL+6 = Mode C+A, CTRL+0 = réinitialiser / effacer les shaders
- Style Anime4K: off (défaut) — choix: off, a = Sharpen, b = De-blur, c = Denoise
- Niveau GPU: mid — choix: mid, high
- Fichiers téléchargés à la demande (~0,8 Mo, dossier, 11 fichiers)
- Chaînes Mid: Clamp_Highlights → Restore_CNN_M / Restore_CNN_Soft_M / Upscale_Denoise_CNN_x2_M → Upscale_CNN_x2_M
- Chaînes High (VL): mêmes + AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M
- Scalers associés: sans amélioration lanczos, dscale hermite; haute qualité spline36, dscale mitchell; sinon bilinear
- Rendu gpu-next quand l'amélioration est active
- SubtitleAssOverride: No, Yes, Scale, Force, Strip — menu déroulant 5 voies (v0.5.214)

## HDR / Tone mapping

- Sortie HDR écran (hdr_screen_output): — false
- Mode HDR écran (hdr_screen_mode): OFF, Linear Passthrough (hdr-toys, défaut à la 1re activation), BT.2100 PQ (HDR10), BT.2100 HLG, BT.2020 (gamut), Linear HDR (natif player, inverse tone mapping = yes verrouillé, tone mapping = clip verrouillé) — Linear Passthrough / Off
- Dernier mode HDR sélectionné (hdr_last_selected_mode): BT.2100 PQ, BT.2100 HLG, BT.2020, Linear — BT.2020
- Boost SDR vers HDR (boost_sdr_to_hdr): — pousse le SDR dans la plage HDR (pipeline Linear HDR) — true
- Chaînes de shaders hdr-toys: BT.2100 PQ: clip_both + pq_inv + astra + bottosson + bt1886; BT.2100 HLG: idem avec hlg_inv; BT.2020: bt1886_inv + bottosson + bt1886; Linear Passthrough: clip_both + pq_inv + astra + pq (sans gamut mapping), contrast_ratio=1000000, reference_white = pic écran (plafonné à 1000 nits, 1000 si non déclaré)
- Profils hdr-toys internes: BT_2100_PQ (bt.2100-pq, target-prim bt.2020, target-trc pq; clip_both, pq_inv, astra, bottosson, bt1886; auto_exposure_limit_positive=1.02), BT_2100_HLG (hlg_inv, astra, bottosson, bt1886), BT_2020 (bt1886_inv, bottosson, bt1886), LINEAR (bt.2020 / linear)
- Shaders hdr-toys embarqués: 8 fichiers (/hdr-toys/) / 77 shaders GLSL (/hdr-toys/): gamut-mapping 4, tone-mapping 8, transfer-function 10 (+ 42 profils log), utils 13
- Liquid Glass en HDR (liquid_glass_in_hdr):, avec avertissement — false
- Options player possédées par le contrôleur HDR: target-colorspace-hint, target-colorspace-hint-mode, target-prim, target-trc, target-peak, inverse-tone-mapping, tone-mapping, hdr-compute-peak, hdr-reference-white (= 203), tone-mapping-visualize (= no), glsl-shader-opts
- HdrToys — Activer (enable_hdrtoys): — Non
- HdrToys — Tone mapping (hdrtoys_tone_mapping): ASTRA, BT2390, Reinhard, Linear — ASTRA
- HdrToys — Gamut mapping (hdrtoys_gamut_mapping): Bottosson, Clip, Jedypod — BOTTOSSON
- HdrToys — Fonctionnement: Injecte un profil conditionnel dans player.conf ([bt.2100-pq], profile-cond = primaries bt.2020 et gamma pq) avec la chaîne: clip_both → pq_inv → tone mapping → gamut mapping → bt1886; shaders embarqués: tone-mapping (astra, bt2390, bt2446a, bt2446c, linear, reinhard, st2094-10, false), gamut-mapping (bottosson, clip, jedypod, false), transfer-function (pq, bt1886, bt709, hlg, srgb, log: ACES, Apple Log, ARRI LogC3/C4, Canon CLog2/3, DaVinci, DJI D-Log, Fuji F-Log/2, GoPro, Kodak Cineon, Leica, Nikon N-Log, Panasonic V-Log, RED Log3G10, Sony S-Log2/3), utils (clip, exposure, invert, lut, range, transform…)
- HDR10+: Via moteur, selon codecs matériels
- Installation: copier shaders, scripts, hdr-toys.conf dans le dossier de config; ajouter include=~~/hdr-toys.conf à player.conf; ne pas définir target-peak, icc-profile ou options similaires dans player.conf; vo=gpu-next obligatoire; syntaxe.hook (libplacebo)
- En-tête: target-colorspace-hint=no, tone-mapping=clip, gamut-mapping-mode=clip
- [bt.2100-pq] — profile-cond=get("") == "bt.2020" and get("") == "pq", profile-restore=copy, target-prim=bt.2020, target-trc=pq — chaîne: → → → → — glsl-shader-opts-append=auto_exposure_limit_positive=1.02
- [bt.2100-hlg] — profile-cond=... primaries == "bt.2020" and gamma == "hlg", target-prim=bt.2020, target-trc=hlg — chaîne: → → → →
- [bt.2020] — profile-cond=... primaries == "bt.2020" and gamma == "bt.1886", target-prim=bt.2020, target-trc=bt.1886 — chaîne: → →
- [linear] — profile-cond=get("file-format") == "exr_pipe" or "hdr_pipe" or "tiff_pipe", profile-restore=copy, vf=format:gamma=linear, deband=no, scale=bilinear, target-prim=bt.2020, target-trc=linear — chaîne: → → → → — glsl-shader-opts-append=spatial_stable_level=0, temporal_stable_duration=0, enable_metering=1 — ( commenté dans ce profil)
- PTS, min_luma, max_luma, max_cll, max_fall, scene_max_r, scene_max_g, scene_max_b, scene_avg, max_pq_y, avg_pq_y: 0.0
- reference_white: 1.0 / 1000.0 — 203.0
- contrast_ratio: 0.0 / 100000000.0 — 1000.0
- auto_exposure_anchor: 0.0 / 1.0 — 0.6
- auto_exposure_limit_negative: 0.0 / 5.0 — 2.3
- auto_exposure_limit_positive: 0.0 / 5.0 — 0.0
- auto_exposure_limit_input: 0 / 1 — 1
- exposure_value, exposure_value_offset: −64 / 64 — 0.0
- shadow_weight: 0.0 / 1.0 — 0.4
- shadow_overshoot: plage et défaut non relevés
- Opérateurs tone-mapping/: astra.glsl, bt2390.glsl, bt2446a.glsl, bt2446b.glsl, bt2446c.glsl, false.glsl, linear.glsl, reinhard.glsl, st2094-10.glsl, st2094-40.glsl, st2094-50.glsl, uwa005-1.glsl — dynamic → JzCzhz, pic de frame; bt2390 → ICtCp, pic HDR; bt2446a → YCbCr, pic HDR; bt2446c → xyY, 1000 nits; reinhard → YRGB, pic HDR; hable → YRGB, pic HDR — L_hdr (pic HDR) défaut 1000 nits (set glsl-shader-opts L_hdr=N); L_sdr (pic SDR) défaut 203 nits (set glsl-shader-opts L_sdr=N) — remplacement d'opérateur: remplacer la ligne glsl-shader=~~// par bt2446c.glsl (ou autre)
- gamut-mapping/: bottosson.glsl, bt2407-annex1.glsl, bt2407-annex2.glsl, bt2407-annex2-zcam.glsl, bt2407-annex3.glsl, bt2407-annex4.glsl, bt2407-annex4-zcam.glsl, bt2407-annex5.glsl, bt2407-annex6.glsl, clip.glsl, false.glsl, jedypod.glsl, xu.glsl — cités README: clip, jedypod, bottosson, lea, toru, false — clip = conversion exacte; les autres = formes de compression — écran non BT.709: remplacer toutes les lignes gamut-mapping/* par
- transfer-function/: bt1886.glsl, bt1886_inv.glsl, bt709.glsl, bt709_inv.glsl, hlg.glsl, hlg_inv.glsl, pq.glsl, pq_inv.glsl, srgb.glsl, srgb_inv.glsl — sous-dossier log/ — écran: utiliser PQ au lieu de BT.1886, reference_white = pic de l'écran: glsl-shader=~~//, glsl-shader-opts-append=reference_white=1000, glsl-shader-opts-append=contrast_ratio=1000000
- utils/: clip_alpha.glsl, clip_black.glsl, clip_both.glsl, clip_white.glsl, edge_detection.glsl, exposure.glsl, invert.glsl, iptpqc2.glsl, lut.glsl, pts.glsl, range.glsl, range_inv.glsl, transform.glsl
- tone-mapping — auto (défaut: bt.2390 sur vo=gpu, spline sur vo=gpu-next), clip, mobius, reinhard, hable, bt.2390, gamma, linear, spline (gpu-next), bt.2446a (gpu-next), st2094-40 (gpu-next), st2094-10
- tone-mapping-param, tone-mapping-knee-adaptation=0.0..1.0, tone-mapping-knee-minimum=0.0..0.5, tone-mapping-knee-maximum=0.5..1.0, tone-mapping-mode, tone-mapping-max-boost
- target-peak=auto|nits — défaut auto; SDR = 203 nits; HDR = 203 × pic nominal de la fonction de transfert
- target-prim, target-trc, target-colorspace-hint=yes|no
- hdr-compute-peak=auto|yes|no — défaut auto; hdr-peak-percentile=0.0..100.0; hdr-contrast-recovery=0.0..1.0, hdr-contrast-smoothness=0.0..1.0; allow-delayed-peak-detect=yes|no — défaut no (gpu-next)
- gamut-mapping-mode — auto (défaut), clip, perceptual (gpu-next), relative (gpu-next), saturation (gpu-next), absolute (gpu-next), desaturate, darken (gpu-next), warn, linear (gpu-next)
- inverse-tone-mapping=yes|no; icc-profile=<fichier>, icc-profile-auto, icc-cache-dir
- sharpen=<value> — unsharp masking, vo=gpu uniquement; >0 accentue, <0 floute

## Interpolation

- Interpolation de mouvement (motion_interpolation_enabled): on/off — player --motion-interpolation, vo=gpu-next; nécessite Vulkan 1.2 / Android 10+, video-sync display-*; ne tourne pas avec MediaCodec embed — false
- Cible FPS (motion_interpolation_mode / motion_interpolation_target_fps): AUTO (jusqu'au taux max de l'écran), FIXED: 60, 30, 24 fps (bornes internes 15–240, plafonné au taux écran) — AUTO / 60
- États affichés: Interpolating, Passthrough, Waiting, Paused, Unsupported, … + source fps → sortie fps · Hz écran
- Barrières: Build player requis, Vulkan 1.2 requis, gpu-next+Vulkan requis (bouton « Use GPU Next + Vulkan »), playerlib compatible, player.conf ne doit pas définir motion-interpolation, video-sync display-* requis, GPU avec compute requis
- Bouton lecteur: MOTION_INTERPOLATION (si build compatible)
- Interpolation (playerflow_frame_interpolation): oui / non — non
- FPS cible (playerflow_target_fps): 48, 60, 72, 90, 96, 120, 144 — 120
- Qualité (playerflow_quality): 0–100 — 60
- API de calcul (playerflow_compute_api): Auto (0), OpenCL (1), Vulkan (2) — Auto
- Soft Blend (débogage, playerflow_soft_blend_debug): oui / non — non
- Visibility Resolver (débogage, playerflow_visibility_resolver_debug): oui / non — non
- FPS effectif: Le FPS demandé est plafonné par la fréquence d'affichage (plus grand palier ≤ fréquence d'écran et ≤ cible)
- Dimension max d'analyse (interne, selon FPS cible + qualité): ≥144 fps: 288–320; ≥120: 384–448; ≥96: 320–432; ≥72: 384–480; sinon 480–640; interpolé par la qualité, aligné sur 16
- Rayon de recherche (interne): ≥144: 4 (qualité ≥75) / 3; ≥120: 5 / 4; ≥96: 6 / 5; sinon 8 / 6 (seuil qualité 60)
- Boutons lecteur: FRAME_INTERPOLATION et FRAME_INTERPOLATION_FPS (FPS cible), ajoutables à la disposition des contrôles; la lecture reprend à la même position
- Disponibilité: PLAYER: APK arm64-v8a uniquement; aussi disponible dans le lecteur Native/Media3
- FPS réel: Affiché dans l'écran de statistiques, dans les deux moteurs
- interpolation=<yes|no>; interpolation-threshold=<0..1,-1> — défaut 0.01; -1 = désactive la logique; interpolation-preserve=<yes|no> — défaut on (gpu-next uniquement)
- video-sync=<mode> — audio (défaut), display-resample, display-resample-vdrop, display-resample-desync, display-tempo, display-vdrop, display-adrop, display-desync, desync
- video-sync-max-video-change=<value>; video-sync-max-factor=<value> — défaut 5; display-fps-override=<Hz>; framedrop=<no|vo|decoder|decoder+vo>
- Interpolation: absente (vérifié: aucune option tscale / video-sync / display-sync)
- Mouvement fluide: (défaut non)
- Mode d'interpolation: Anime (oversample, défaut), Cinéma (mitchell), Net (catmull_rom), Basse consommation (linear)
- Limite FPS d'interpolation: entier (défaut 0 = aucune)
- Réglages appliqués quand activée: tscale = mode choisi, interpolation = yes, video-sync = display-resample, interpolation-threshold = -1, video-sync-max-audio-change = 0.125, video-sync-max-video-change = 1, correct-pts = yes, gpu-dumb-mode = no, display-fps-override = taux de l'écran; décodage matériel: mediacodec-copy si gpu-next, sinon mediacodec,mediacodec-copy
- Incompatible: Anime4K + gpu-next (Anime4K ignoré si gpu-next activé)
- Essayer le décodage matériel (pref_try_hwdec): (oui)
- Activer gpu-next (pref_gpu_next): (non) — vidéo violette possible si désactivé sur anciens téléphones
- Debanding (pref_video_debanding): None (défaut), CPU, GPU
- Utiliser le format YUV420P (use_yuv420p): (oui)
- Mode de décodage matériel (feuille Plus, en lecture): Auto (auto-copy), Auto (auto), SW (no), HW (mediacodec-copy), HW+ (mediacodec)
- Codecs matériels (librairie player): H.264, HEVC, MPEG-4, MPEG-2 Video, VP8, VP9, AV1
- Décodeur (decoder): auto-safe, auto, sw, hw, hw-plus — défaut: auto (Android), sw (Linux), hw (iOS)
- Mapping décodeur Android: sw = no; hw = mediacodec-copy; hw-plus = mediacodec; auto-safe = auto-safe; auto = auto
- Sortie vidéo (videoOutput, Android): auto, gpu, gpu-next — défaut: auto
- Rendu logiciel (softwareRender, hors mobile): — défaut: non
- Sortie audio (audioOutput): auto + pilotes détectés (liste) — défaut: auto
- Périphérique audio (audioDevice): auto + périphériques détectés — défaut: auto
- Canaux audio (audioChannels): auto, stereo, 5.1, 7.1 — défaut: auto
- Tampon (bufferMb): 16–512 Mo — défaut: 64 Mo
- Correction de hauteur (pitchCorrection): — filtre scaletempo2=max-speed=8 — défaut: oui
- Fixe moteur: network-timeout 60; demuxer-lavf-o seg_max_retry=300; cache-pause-initial yes; cache-pause-wait 8; demuxer-max-bytes 256MiB; cache-on-disk no (mobile)
- Repli logiciel auto: bascule en logiciel après échec
- Moteur de lecture (Player Engine, mobile uniquement): MediaKit (player) / Native Player — Android: ExoPlayer natif (PiP natif, HDR); iOS: AVPlayer natif (AirPlay, PiP natif, HDR) — défaut: MediaKit
- Décodeur (Decoder, Android): HW+ (mediacodec-copy), HW (mediacodec), SW (no)
- Décodeur (autres plateformes, à titre de repère): HW+/HW videotoolbox, SW no; Windows HW+ d3d11va-copy, HW d3d11va, SW no; Linux HW+ vaapi-copy, HW vaapi, SW no
- Rendu vidéo (Video Renderer): Auto (GPU auto), GPU, GPU Next (Vulkan, expérimental, haute performance), MediaCodec Embed (Android uniquement, rendu direct sur surface)
- Moteur audio (Audio Engine, Android): Auto (audiotrack), audiotrack, opensles
- Moteur audio (autres plateformes): Windows Auto (WASAPI) / WASAPI / SDL; Auto (CoreAudio) / CoreAudio; Linux Auto (PulseAudio) / PulseAudio / ALSA / SDL
- Utiliser Libass pour les sous-titres: (défaut: non) — nécessite le moteur MediaKit
- Décodeur vidéo: copy (défaut) — choix: copy = Hardware+ (recommandé), direct = Hardware (plus rapide), sw = logiciel, auto
- Mapping matériel: copy → mediacodec-copy, direct → mediacodec, sw → aucun, auto → auto-safe; anciens hw/hw+ migrés vers copy
- Reprise avec décodeur logiciel en cas d'échec: oui (v2.3.7)
- Sortie vidéo: auto — choix: auto, gpu, gpu-next, mediacodec_embed
- Lecteur Android natif par défaut (v2.3.7), bascule possible vers le lecteur basé sur le moteur player
- Lecteur TV natif: vrai
- Mode décodeur TV: hardwareOnly (0), hardwareFirst (1), softwareFirst (2) — défaut effectif hardwareFirst (ancien réglage logiciel = vrai comme repli)
- Repli automatique vers l'autre lecteur: faux
- Lecteur externe: paquet externe vide par défaut (lecteur intégré utilisé); identifiant du lecteur Android intégré

## Mode Ambiant

- Mode ambiant (ambient_enabled): — false
- Style (ambient_style): Glow, Yo, Cinema, Echo, Mirror, Ambilight — Glow
- Économiseur de batterie ambiant (ambient_battery_saver): — false
- Profils rapides (par style): Fast / Balanced / High Quality
- Glow — échantillons de flou (ambient_blur_samples): 4–64 (presets 8 / 18 / 24) — 12
- Glow — rayon max / portée (ambient_max_radius): presets 0.15 / 0.28 / 0.35 — 0.15
- Glow — intensité (ambient_glow_intensity): 0.1–4.0 (presets 1.2 / 1.45 / 1.5) — 1.2
- Glow — saturation (ambient_sat_boost): 0–3 (presets 1.0 / 1.25 / 1.3) — 1.0
- Glow — vignette (ambient_vignette_strength): 0–1 (presets 0.3 / 0.55 / 0.7) — 0.5
- Glow — chaleur (ambient_warmth): −1…1 (presets 0.0) — 0.0
- Glow — courbe de fondu (ambient_fade_curve): 0.2–5 (presets 1.2 / 1.7 / 1.8) — 1.5
- Glow — opacité (ambient_opacity): 0–1 (presets 0.8 / 1.0 / 1.0) — 1.0
- Glow — fondu de bord (ambient_glow_edge_blend): 0.005
- Yo — fondu de bord (ambient_yo_edge_blend): 0.005
- Ambilight (ambient_ambilight_*): blur 12 (presets /20), spread 0.12 (/0.15), intensité 1.0 (/1.1), saturation 1.0 (/1.05), chaleur 0.0, courbe 2.4, opacité 1.0, vignette 0.0; taps 4–32, vibrance 1.18×sat, échantillonnage B-spline bicubique, courbe double phase
- Cinema (ambient_cinema_*): blur 14 (/22), spread 0.18 (/0.22), intensité 1.0 (/1.1), saturation 1.0, chaleur 0.0, courbe 1.15, opacité 1.0, vignette 0.0; fond diffusé large rayon, image entière agrandie, intensité ×0.88, vibrance 1.08×sat
- Echo (ambient_echo_*): blur 9 (/15, forcé impair), spread 0.14 (/0.18), intensité 1.0 (/1.1), saturation 1.0, chaleur 0.0, courbe 1.8, opacité 1.0, vignette 0.0; onde anisotrope 2D, smear tangentiel + diffusion transverse, vibrance 1.15×sat, intensité ×0.85
- Mirror (ambient_mirror_*): blur 3 (/5, forcé impair), spread 0.06 (/0.08), intensité 1.0 (/1.1), saturation 1.0, chaleur 0.0, courbe 2.0, opacité 1.0, vignette 0.0; réflexion UV repliée, barre du haut atténuée de 30 %, vibrance 0.92×sat, intensité ×0.55, roll-off 0.30
- Communs aux 5 shaders: dither IGN anti-banding, chaleur multiplicative (R 1+0.12×, G 1+0.05×, B 1−0.15×, noir vrai préservé), roll-off hautes lumières 0.55, noir pur au-delà de la portée; pas de vitesse, pas de zones, pas de couleurs manuelles
- Géométrie ambiante: panscan, zoom (2^zoom), pan, alignement, recentrage; barres détectées à 1 px près
- Style d'ambiance (ambient_style): Glow, Cinema, Echo, Mirror, Yo — Glow
- Détail des styles (code): Glow: halo échantillonné aux bords; Cinema: projection zoomée grand rayon (fond cinéma diffus); Echo: ondulations concentriques; Mirror: reflet façon table de verre; Yo: projection floue douce (type Yo Ambient Mode). Tout sauf Yo est rendu par la pipeline GLSL player
- Activer l'ambiance (ambient_enabled): oui / non — non
- Échantillons de flou (ambient_blur_samples): entier — 12
- Rayon max (ambient_max_radius): flottant — 0,15
- Intensité du halo (ambient_glow_intensity): flottant — 1,2
- Boost de saturation (ambient_sat_boost): flottant — 1,0
- Vignettage (ambient_vignette_strength): flottant — 0,5
- Chaleur (ambient_warmth): flottant — 0,0
- Courbe de fondu (ambient_fade_curve): flottant — 1,5
- Opacité (ambient_opacity): flottant — 1,0
- Économiseur de batterie ambiance (ambient_battery_saver): oui / non — non
- Audio: mode ambiant (audio_ambient_mode): oui / non — oui
- Audio: fond palette pochette (audio_palette_background): oui / non — oui
- Bouton lecteur: AMBIENT_MODE (ajoutable aux contrôles)
- Activer (ambient_enabled): Oui / Non — bascule via le bouton « Ambience Mode » du lecteur (pas d'interrupteur dans les Réglages) — Non
- Fonctionnement (code, non réglable par l'utilisateur): Capture PixelCopy de la surface vidéo toutes les 250 ms (bitmap 32×18); 4 couleurs moyennes des bords (gauche, droite, haut, bas; pixels noirs de letterbox ignorés, seuil > 15); saturation boostée ×1,35 (plafonnée 0,25–1,0), luminosité ×0,95 (plafonnée 0,30–0,80); lueur en dégradé sur les marges uniquement en mode Fit (ou ratio personnalisé), alpha 0,55, transition de couleur 400 ms; suit zoom, pan et ratio en direct; s'estompe si zoom < 0
- Aucun réglage utilisateur: pas de styles, pas de flou (blur), pas de rayon, pas d'intensité, pas de saturation, pas de vignette, pas de chaleur, pas de courbe, pas d'opacité, pas de presets — ces paramètres n'existent pas dans le code (vérifié dans AmbientController.kt, AmbientGlowOverlay.kt, AmbientColors.kt, PlayerPreferences.kt)

## Filtres vidéo / Couleurs / Post-traitement

- Debanding (debanding): None, CPU, GPU — CPU bloqué en HW+ (HwPlusGuard); CPU = gradfun — None
- Deband — itérations (deband_iterations): 0–16 — 1
- Deband — seuil (deband_threshold): 0–200 — 48
- Deband — portée (deband_range): 1–64 — 16
- Deband — grain (deband_grain): 0–200 — 32
- Deband player natif: deband=yes/no, deband-iterations=0..16 (défaut 1; >4 pratiquement inutile), deband-threshold=0..4096 (défaut 48), deband-range=1..64 (défaut 16), deband-grain=0..4096 (défaut 32)
- Luminosité / Saturation / Gamma / Contraste / Teinte (filter_brightness, filter_saturation, filter_gamma, filter_contrast, filter_hue): entiers −100…+100 — 0
- Netteté (filter_sharpness): entier −10…+10 (propriété player sharpen); −5…+5 — 0
- Presets intégrés (12, FilterPreset): None (0,0,0,0,0,0); Vivid (lum 5, sat 25, con 15); Warm Tone (5,10,5,5,15); Cool Tone (0,5,10,0,−15); Soft Pastel (10,−15,−10,5); Cinematic (−5,−10,20,−5,5); Dramatic (−10,15,30,−10); Night Mode (−20,−5,5,−10); Nostalgic (5,−20,10,0,20); Ghibli Style (8,15,−5,5,5); Neon Pop (5,40,20); Deep Black (−15,5,25,−15) — ordre (luminosité, saturation, contraste, gamma, teinte), netteté 0 partout — None
- Presets personnalisés (filter_custom_presets): nom (max 24 caractères, unicité insensible à la casse) + les 6 valeurs ci-dessus, stockés en JSON — liste vide
- Post-traitement (pp_enabled): — false
- Preset (pp_preset, 14): None, Natural, Vivid, Anime, Clean, CelShaded, Cartoon, Cinematic, Dreamy, Retro, Bloom, Scanlines, WhiteBalance, Film — None
- Chaînes par preset: Natural: NaturalColors; Vivid: NaturalColors+Levels; Anime: Denoise+Sharpen; Clean: Denoise+Deband+Sharpen; CelShaded: CelShading; Cartoon: CartoonSoft; Cinematic: Bloom+FilmicCurve+SplitToning+FilmGrain+Vignette; Dreamy: Blur+Bloom; Retro: ChromaticAberration+CRT+Vignette; Bloom: Bloom; Scanlines: Scanlines; WhiteBalance: WhiteBalance; Film: (FilmGrain et associés)
- Effets et sous-paramètres (défauts): NaturalColors: luma 1.2, chroma 1.2; Levels: noir entrée 0.0, blanc entrée 1.0, gamma 1.0, noir sortie 0.0, blanc sortie 1.0; Sharpen: quantité 0.6; Bloom: rayon 1.0, quantité 0.6; ColorGrade: saturation 1.0, luminosité 1.0, contraste 1.0, gamma 1.0; Denoise: force 0.1, rayon 1.0, courbe 1.0; CelShading: bandes 4.0, contraste de bande 0.5, bord de bande 0.15, détail 0.6, force contour 0.8, seuil contour 0.18, saturation 1.25; FilmicCurve: exposition 1.0, toe 1.2, shoulder 1.2, quantité 0.7; Blur: rayon 4.0, force 1.0, taille de focus 0.0, douceur de focus 0.4; Cartoon: force des bords 0.5, niveaux 4.0; CartoonSoft: bords 0.45, protection ombres 0.8, niveaux 6.0, lissage 0.75, saturation 1.15; ChromaticAberration: force 1.5, atténuation 2.0; Deband (post-traitement): seuil 0.012, rayon 8.0, grain 0.004; FilmGrain: intensité 0.03, taille 1.0, coloré 0.0; LensDistortion: distorsion 0.1, zoom 1.0; MotionBlur: longueur 5.0, zoom 1.0, panoramique 0.0, angle 0.0, rotation 0.0; Reflections: horizon 0.55, quantité 0.35, atténuation 1.2, perspective 1.0, ondulation 0.0, vitesse d'ondulation 1.0; Scanlines: densité 340.0, intensité 0.5, teinte 1.0; SplitToning: teinte ombres 210.0, force ombres 0.0, teinte hautes lumières 45.0, force hautes lumières 0.0, balance 0.0; Vignette: force 0.6, aspect 1.0; WhiteBalance: température 0.0, teinte 0.0; CRT: densité 272.0, vitesse de défilement 1.0, saignement 1.0
- Bouton lecteur: POST_PROCESSING (ajoutable aux contrôles)
- Nom: Valeurs / options — Défaut
- Sharpen (sharpen): unsharp=5:5:0.8:3:3:0.4 — désactivé
- Clarity (clarity): unsharp=7:7:0.4:7:7:0.0 — désactivé
- Denoise (denoise): hqdn3d=3:3:6:6 — désactivé
- Pop (pop): eq=contrast=1.06:saturation=1.10 — désactivé
- Bouton lecteur: FX (ajoutable aux contrôles)
- Luminosité: -100 à +100 (défaut 0)
- Saturation: -100 à +100 (défaut 0)
- Contraste: -100 à +100 (défaut 0)
- Gamma: -100 à +100 (défaut 0)
- Teinte: -100 à +100 (défaut 0)
- Netteté: -5 (flou) à +5 (net) (défaut 0)
- Deband (filtre): itérations 0–16 (défaut 1); seuil 0–200 (défaut 48); portée 1–64 (défaut 16); grain 0–200 (défaut 32)
- Deband CPU: vf = gradfun=radius=12, deband = no
- Deband GPU: deband = yes + les 4 valeurs ci-dessus
- Thèmes de filtres (presets, valeurs luminosité / contraste / saturation / gamma / teinte / netteté)
- Défaut: 0 / 0 / 0 / 0 / 0 / 0
- Anime: 0 / 5 / 20 / 0 / 0 / 1
- Cinéma: -5 / 15 / -10 / -5 / 0 / 0
- Chaud (Warm): 0 / 0 / 5 / 0 / -5 / 0
- Froid (Cold): 0 / 0 / -5 / 0 / 5 / 0
- Nuit (Night): -20 / -10 / 0 / -10 / 0 / 0
- Niveaux de gris (Grayscale): 0 / 0 / -100 / 0 / 0 / 0
- Vibrant: 0 / 10 / 30 / 0 / 0 / 0
- Vintage: 0 / 10 / -30 / -10 / -5 / 0
- Contraste élevé (HighContrast): -10 / 30 / 0 / 0 / 0 / 0
- Application d'un thème: réinitialise deband (itérations 0, grain 0, seuil 32, portée 16)
- Luminosité (brightness): -100 à +100 (0)
- Saturation (saturation): -100 à +100 (0)
- Contraste (contrast): -100 à +100 (0)
- Gamma (gamma): -100 à +100 (0)
- Teinte (hue): -100 à +100 (0)
- Bouton Réinitialiser; avertissement affiché si gpu-next désactivé
- Réinitialiser les couleurs: bouton Réinitialiser, par type de couleur
- Luminosité personnalisée (pref_custom_brightness_key): (non); valeur (custom_brightness_value): 0
- Filtre couleur (pref_color_filter_key): (non); valeur (color_filter_value): 0; mode (color_filter_mode): Défaut, Multiplier, Écran, Superposition (Android 9+), Éclaircir (Android 9+), Assombrir (Android 9+)
- Niveaux de gris (pref_grayscale): (non)
- Couleurs inversées (pref_inverted_colors): (non)
- Luminosité (colorBrightness): entier — défaut: 0
- Contraste (colorContrast): entier — défaut: 0
- Saturation (colorSaturation): entier — défaut: 0
- Gamma (colorGamma): entier — défaut: 0
- Teinte (colorHue): entier — défaut: 0
- Presets (colorPresets): default (0,0,0,0,0); vivid (saturation 25, contraste 8); pop (saturation 35, contraste 10, gamma 5); soft (contraste -8, saturation -5, luminosité 3); cinematic (contraste 15, saturation -10, gamma -5); bright (luminosité 10, gamma 8); night (luminosité -8, contraste 5, saturation -5); mono (saturation -100); custom — défaut: default
- Luminosité / Contraste / Saturation / Gamma / Teinte: chacun −100..100, défaut 0
- Profils ( ordre luminosité, contraste, saturation, gamma, teinte)
- Natural: 0, 0, 0, 0, 0
- Cinema: 2, 12, 8, 5, 0
- Cinema Dark: −12, 18, 6, 12, −1
- Anime: 10, 22, 30, −3, 3
- Anime Vibrant: 14, 28, 42, −6, 4
- Anime Soft: 8, 16, 25, −1, 2
- Vivid: 8, 25, 35, 2, 1
- Warm: 3, 10, 15, 2, 6
- Cool: 1, 8, 12, 1, −6
- Grayscale: 2, 20, −100, 8
- Filtre contenu: filtre adulte
- Type: movie, series, channel, tv
- Pagination: extra skip, page de 100 éléments
- Date: extra date, format AAAA-MM-JJ (guide électronique natif)
- Filtres côté app: type (films, séries, les deux), genre, année (plage), note IMDb / TMDB, langue, qualité
- SponsorBlock: défaut oui (true) + filtres
- Couleur du thème: 8 couleurs — défaut vert
- Filtres principaux — a2_mainFilters — statuts: ACTIVE, PAUSED, WAITING, ERROR, REMOVED, COMPLETE — défaut: tous
- Filtre rapide `KEY_QUICK_FILTER`: Oui / Non, défaut Oui
- Couleurs 32 bits `enhanced_colors`: Oui / Non
- Couleur arrière-plan: Noir (défaut)
- Filtre couleur / luminosité: luminosité, teinte, niveaux de gris, inversion
- Couleur des indicateurs de statut: oui
- Filtrer les sources par catégories (défaut: non)
- État par défaut du filtre de la liste de sélectionné (défaut: non, si actif)
- Précharger la couleur de la bibliothèque (défaut: non)
- Précharger la couleur de couverture de la bibliothèque: oui/non, défaut oui

## Captures / Thermique / Divers

- ThermalMonitor: Échantillonne la marge thermique toutes les 10 s pendant la lecture
- Budget shader ambiant adaptatif: Marge ≥ 0,80: sans plafond; 0,60–0,80: max 12; 0,40–0,60: max 8; < 0,40: max 4 (Éco); toujours ≤ budget configuré par l'utilisateur (ex. 24)
- Bridage Anime4K: Rétrogradation/désactivation quand la marge thermique < 40 %
- Optimisation sondage arrière-plan: Intervalle de sondage de position doublé quand les contrôles sont masqués (−50 % de réveils JNI)
- Sondage des stats: Boucle de 1 s → 2 s quand la lecture est en pause
- Taux de rafraîchissement dynamique: Adapte le taux de rafraîchissement de l'écran au fps de la vidéo (README) — non vérifié (aucun réglage nommé trouvé)
- Garde thermique automatique pour Anime4K: Pas de garde thermique automatique dans le code (seul un avertissement textuel en 4K); pas de limitation automatique autre que anime4k_in_4k off par défaut
- Ignorer la batterie

# Compléments (présents dans les autres fichiers, absents du rapport unique)

## Décodeur

- Bouton Réinitialiser ; avertissement affiché si gpu-next désactivé
- **Upscaling / shaders** : absent vérifié — aucun réglage Anime4K, shader, upscaling, débruitage, netteté, HDR / tone mapping dans les fichiers de réglages lus
| Dolby Vision  | Via moteur Media3/Native, selon codecs matériels de l'appareil ; routage Auto vers Media3 pour les éléments DV pris en charge | — |
| Dolby Vision  | Absent (vérifié) | — |
| Routage automatique  | Media3 pour Dolby Vision pris en charge et flux HLS/DASH ; PLAYER pour les fichiers ordinaires | — |
| Changement de moteur par vidéo  | Bascule PLAYER ↔ Media3/Native depuis les contrôles du décodeur, sans changer la préférence globale ; position, piste audio, sous-titres et rotation conservés (handoff) | — |
| Smart Render Backend  | Auto-sélection OpenGL/Vulkan et gpu/gpu-next selon le support de l'appareil ; gpu-next + Vulkan = seule sortie avec chemin d'import MediaCodec, donc HW+ (zéro-copie) ne s'engage que là ; un build sans support Vulkan réinitialise ces réglages sur OpenGL au premier lancement | — |
| Sous-titres doubles Media3  | Pistes dialogue + signes superposées | — |
| Compatibilité audio Media3  | Décodeurs de la plateforme ; formats compatibles selon l'appareil | — |
| Deband player natif | `deband=yes/no`, `deband-iterations=0..16` (défaut 1 ; >4 pratiquement inutile), `deband-threshold=0..4096` (défaut 48), `deband-range=1..64` (défaut 16), `deband-grain=0..4096` (défaut 32) | — |

## Shaders / Upscaling

| Installation Anime4K | téléchargement zip Anime4K v4.0.1, import, suppression | — |
| Import shader | fichiers `.glsl`, `.hook` | — |
| Pas d'autre upscaler embarqué | FSRCNNX, ArtCNN : absents du code | — |

## Moteur / Décodeur

| Mapping décodeur Android | sw = no ; hw = mediacodec-copy ; hw-plus = mediacodec ; auto-safe = auto-safe ; auto = auto | — |
| Repli logiciel auto | bascule en logiciel après échec | — |

## HDR

| Shaders hdr-toys embarqués | 8 fichiers  (`assets/shaders/hdr-toys/`) / 77 shaders GLSL  (`assets/shaders/hdr-toys/`) : gamut-mapping 4, tone-mapping 8, transfer-function 10 (+ 42 profils log), utils 13 | — |
| HDR10+  | Via moteur Media3/Native, selon codecs matériels | — |
| Paramètre | Min / Max | Défaut |

## Anime4K / Upscaling

| Garde-fou 4K/8K  | Désactivation automatique d'Anime4K pour le contenu haute résolution | — |
| Bridage thermique Anime4K  | Rétrogradation automatique de la qualité quand la marge thermique passe sous 40 % | — |
| Tailles CNN | S (Small) — le plus rapide, qualité la plus basse ; M (Medium) — 2x plus lent que S ; L (Large) — 2x plus lent que M ; VL (Very Large) — 2x plus lent que L ; UL (Ultra Large) — 2x plus lent que VL, qualité la plus haute | — |
| Modèle | Architecture | Blocs / couches | Filtres | Paramètres | Usage |
| player.conf | `vo=gpu-next` ; `glsl-shader="path/to/shader/ArtCNN_C4F32.glsl"` (un seul modèle à la fois ; les combiner n'a pas de sens) ; mesures citées (2x, image anime) : ArtCNN-C4F32 35,63 dB / 7,2 ms ; ArtCNN-C4F16 34,42 dB / 2,0 ms (RTX 4090, CuNNy) | | | | |
- `correct-downscaling=<yes|no>` ; `linear-downscaling=<yes|no>` ; `sigmoid-upscaling=<yes|no>` ; `sigmoid-center=<value>` ; `sigmoid-slope=<value>` ; `linear-upscaling=<yes|no>` (option citée dans le manuel, section vo/gpu)

## Interpolation de mouvement

| États affichés | Interpolating, Passthrough, Waiting, Paused, Unsupported, … + source fps → sortie fps · Hz écran | — |
| Bouton lecteur | MOTION_INTERPOLATION (si build compatible) | — |
| FPS effectif | Le FPS demandé est plafonné par la fréquence d'affichage (plus grand palier ≤ fréquence d'écran et ≤ cible) | — |
| Boutons lecteur | FRAME_INTERPOLATION (on/off) et FRAME_INTERPOLATION_FPS (FPS cible), ajoutables à la disposition des contrôles ; la lecture reprend à la même position | — |
| Disponibilité | PLAYER : APK arm64-v8a uniquement ; aussi disponible dans le lecteur Native/Media3 | — |
| FPS réel | Affiché dans l'écran de statistiques, dans les deux moteurs | — |
- `interpolation=<yes|no>` ; `interpolation-threshold=<0..1,-1>` — défaut `0.01` ; `-1` = désactive la logique ; `interpolation-preserve=<yes|no>` — défaut on (gpu-next uniquement)
- `video-sync-max-video-change=<value>` ; `video-sync-max-factor=<value>` — défaut `5` ; `display-fps-override=<Hz>` ; `framedrop=<no|vo|decoder|decoder+vo>`

## Mode Ambiant

| Communs aux 5 shaders | dither IGN anti-banding, chaleur multiplicative (R 1+0.12×, G 1+0.05×, B 1−0.15×, noir vrai préservé), roll-off hautes lumières 0.55, noir pur au-delà de la portée ; pas de vitesse, pas de zones, pas de couleurs manuelles | — |
| Géométrie ambiante | panscan, zoom (2^zoom), pan X/Y, alignement, recentrage ; barres détectées à 1 px près | — |
| Bouton lecteur | AMBIENT_MODE (ajoutable aux contrôles) | — |
| Aucun réglage utilisateur | pas de styles, pas de flou (blur), pas de rayon, pas d'intensité, pas de saturation, pas de vignette, pas de chaleur, pas de courbe, pas d'opacité, pas de presets — ces paramètres n'existent pas dans le code (vérifié dans `AmbientController.kt`, `AmbientGlowOverlay.kt`, `AmbientColors.kt`, `PlayerPreferences.kt`) | — |

## Post-traitement et FX

| Chaînes par preset | Natural : NaturalColors ; Vivid : NaturalColors+Levels ; Anime : Denoise+Sharpen ; Clean : Denoise+Deband+Sharpen ; CelShaded : CelShading ; Cartoon : CartoonSoft ; Cinematic : Bloom+FilmicCurve+SplitToning+FilmGrain+Vignette ; Dreamy : Blur+Bloom ; Retro : ChromaticAberration+CRT+Vignette ; Bloom : Bloom ; Scanlines : Scanlines ; WhiteBalance : WhiteBalance ; Film : (FilmGrain et associés) | — |
| Bouton lecteur | POST_PROCESSING (ajoutable aux contrôles) | — |
| Nom | Valeurs / options | Défaut |
| Bouton lecteur | FX (ajoutable aux contrôles) | — |

## Thermique et batterie

| ThermalMonitor | Échantillonne la marge thermique toutes les 10 s pendant la lecture | — |
| Budget shader ambiant adaptatif | Marge ≥ 0,80 : sans plafond ; 0,60–0,80 : max 12 ; 0,40–0,60 : max 8 ; < 0,40 : max 4 (Éco) ; toujours ≤ budget configuré par l'utilisateur (ex. 24) | — |
| Bridage Anime4K | Rétrogradation/désactivation quand la marge thermique < 40 % | — |
| Optimisation sondage arrière-plan | Intervalle de sondage de position doublé quand les contrôles sont masqués (−50 % de réveils JNI) | — |
| Sondage des stats | Boucle de 1 s → 2 s quand la lecture est en pause | — |
| Taux de rafraîchissement dynamique | Adapte le taux de rafraîchissement de l'écran au fps de la vidéo (README) | non vérifié (aucun réglage nommé trouvé) |
