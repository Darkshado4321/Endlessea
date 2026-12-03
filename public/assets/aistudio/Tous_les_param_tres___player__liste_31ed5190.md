# Tous les paramètres — Player (Android) — liste

## 1. Décodeur

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Profil player (`player_profile`) | Fast, Default, High Quality, GPU HQ, Low Latency, SW Fast | Fast |
| Essayer le décodage matériel (`try_hw_dec`) | on/off | true |
| Décodeur (bouton lecteur / feuille décodeur) | Auto (auto-copy), Auto (auto), SW (no), HW (mediacodec-copy), HW+ (mediacodec) | Auto |
| MediaCodec embed (`mediacodec_embed`)  | on/off — vidéo directe à l'écran, sans moteur player ; force HW ON, Dolby Vision direct ON ; bloque gpu-next, Vulkan, deband, YUV420P, Anime4K ; sans player : pas de sous-titres ni OSD | false |
| Utiliser gpu-next (`gpu_next`) | on/off (`vo=gpu-next`) ; sans Vulkan désactive Anime4K ; avertissement écran violet si Vulkan off (correctif : `opengl-pbo` off dans player.conf) | false  / true  |
| Vulkan expérimental (`use_vulkan`) | on/off ; grisé si build/appareil incompatible | false  / true  |
| Import des images Vulkan (`vulkan_frame_import`)  | Auto, Direct (direct sampling), Compute (compute shader), Fragment (fragment shader) | Auto |
| Dolby Vision direct (`dolby_vision_direct`)  | on/off — DV direct vers MediaCodec, sous-titres/OSD sur overlay | false |
| Dolby Vision Profile 7 (`dovi_profile7`)  | Automatic, Preserve (garder enhancement layer), Hdr10 (base HDR10 seule), Profile81 (convertir en 8.1) | Automatic |
| Dolby Vision  | Via moteur Media3/Native, selon codecs matériels de l'appareil ; routage Auto vers Media3 pour les éléments DV pris en charge | — |
| Dolby Vision  | Absent (vérifié) | — |
| Garder la dernière image entre fichiers (`keep_video_frame_between_files`)  | on/off | true |
| Utiliser le format YUV420P (`use_yuv420p`) | on/off — corrige écrans noirs / plus rapide, qualité réduite ; bloqué par MediaCodec embed  | false |
| Moteur de lecture (`playback_engine`)  | Auto, PLAYER, Native | Auto |
| Routage automatique  | Media3 pour Dolby Vision pris en charge et flux HLS/DASH ; PLAYER pour les fichiers ordinaires | — |
| Changement de moteur par vidéo  | Bascule PLAYER ↔ Media3/Native depuis les contrôles du décodeur, sans changer la préférence globale ; position, piste audio, sous-titres et rotation conservés (handoff) | — |
| Décodeur demandé (`requested_decoder`)  | Auto (`auto`), Auto-copy (`auto-copy`), SW (`no`), HW (`mediacodec-copy`), HW+ (`mediacodec`, zéro-copie) | « » (la politique de rendu décide) |
| Smart Render Backend  | Auto-sélection OpenGL/Vulkan et gpu/gpu-next selon le support de l'appareil ; gpu-next + Vulkan = seule sortie avec chemin d'import MediaCodec, donc HW+ (zéro-copie) ne s'engage que là ; un build sans support Vulkan réinitialise ces réglages sur OpenGL au premier lancement | — |
| Sous-titres doubles Media3  | Pistes dialogue + signes superposées | — |
| Chapitres Media3  | Timeline avec chapitres, actions de segments (intro, récap, outro, crédits) | — |
| Compatibilité audio Media3  | Décodeurs de la plateforme ; formats compatibles selon l'appareil | — |

### 1.1 Deband

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Debanding (`debanding`) | None, CPU, GPU — CPU bloqué en HW+ (HwPlusGuard)  ; CPU = gradfun  | None |
| Deband — itérations (`deband_iterations`) | 0–16 | 1 |
| Deband — seuil (`deband_threshold`) | 0–200 | 48 |
| Deband — portée (`deband_range`) | 1–64 | 16 |
| Deband — grain (`deband_grain`) | 0–200 | 32 |
| Deband player natif | `deband=yes/no`, `deband-iterations=0..16` (défaut 1 ; >4 pratiquement inutile), `deband-threshold=0..4096` (défaut 48), `deband-range=1..64` (défaut 16), `deband-grain=0..4096` (défaut 32) | — |

## 2. HDR — sortie écran / Dolby Vision / hdr-toys

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Sortie HDR écran (`hdr_screen_output`) | on/off | false |
| Mode HDR écran (`hdr_screen_mode`) | OFF, Linear Passthrough (hdr-toys, défaut à la 1re activation) , BT.2100 PQ (HDR10), BT.2100 HLG, BT.2020 (gamut), Linear HDR (natif player, inverse tone mapping = yes verrouillé, tone mapping = clip verrouillé) | Linear Passthrough  / Off  |
| Dernier mode HDR sélectionné (`hdr_last_selected_mode`)  | BT.2100 PQ, BT.2100 HLG, BT.2020, Linear | BT.2020 |
| Boost SDR vers HDR (`boost_sdr_to_hdr`) | on/off — pousse le SDR dans la plage HDR (pipeline Linear HDR) | true |
| Chaînes de shaders hdr-toys  | BT.2100 PQ : clip_both + pq_inv + astra + bottosson + bt1886 ; BT.2100 HLG : idem avec hlg_inv ; BT.2020 : bt1886_inv + bottosson + bt1886 ; Linear Passthrough : clip_both + pq_inv + astra + pq (sans gamut mapping), `contrast_ratio=1000000`, `reference_white` = pic écran (plafonné à 1000 nits, 1000 si non déclaré) | — |
| Profils hdr-toys internes  | BT_2100_PQ (`bt.2100-pq`, target-prim bt.2020, target-trc pq ; clip_both, pq_inv, astra, bottosson, bt1886 ; `auto_exposure_limit_positive=1.02`), BT_2100_HLG (hlg_inv, astra, bottosson, bt1886), BT_2020 (bt1886_inv, bottosson, bt1886), LINEAR (bt.2020 / linear) | — |
| Shaders hdr-toys embarqués | 8 fichiers  (`assets/shaders/hdr-toys/`) / 77 shaders GLSL  (`assets/shaders/hdr-toys/`) : gamut-mapping 4, tone-mapping 8, transfer-function 10 (+ 42 profils log), utils 13 | — |
| Liquid Glass en HDR (`liquid_glass_in_hdr`)  | on/off, avec avertissement | false |
| Options player possédées par le contrôleur HDR | `target-colorspace-hint`, `target-colorspace-hint-mode`, `target-prim`, `target-trc`, `target-peak`, `inverse-tone-mapping`, `tone-mapping`, `hdr-compute-peak`, `hdr-reference-white` (= 203), `tone-mapping-visualize` (= no), `glsl-shader-opts` | — |
| HdrToys  — Activer (`enable_hdrtoys`) | on/off | Non |
| HdrToys  — Tone mapping (`hdrtoys_tone_mapping`) | ASTRA, BT2390, Reinhard, Linear | ASTRA |
| HdrToys  — Gamut mapping (`hdrtoys_gamut_mapping`) | Bottosson, Clip, Jedypod | BOTTOSSON |
| HdrToys  — Fonctionnement | Injecte un profil conditionnel dans player.conf (`[bt.2100-pq]`, `profile-cond` = primaries bt.2020 et gamma pq) avec la chaîne : `clip_both` → `pq_inv` → tone mapping → gamut mapping → `bt1886` ; shaders embarqués : tone-mapping (astra, bt2390, bt2446a, bt2446c, linear, reinhard, st2094-10, false), gamut-mapping (bottosson, clip, jedypod, false), transfer-function (pq, bt1886, bt709, hlg, srgb, log : ACES, Apple Log, ARRI LogC3/C4, Canon CLog2/3, DaVinci, DJI D-Log, Fuji F-Log/2, GoPro, Kodak Cineon, Leica, Nikon N-Log, Panasonic V-Log, RED Log3G10, Sony S-Log2/3), utils (clip, exposure, invert, lut, range, transform…) | — |
| HDR10+  | Via moteur Media3/Native, selon codecs matériels | — |

### 2.1 hdr-toys — profils `hdr-toys.conf` (natural-harmonia-gropius/hdr-toys)

- Installation : copier `shaders`, `scripts`, `hdr-toys.conf` dans le dossier de config ; ajouter `include=~~/hdr-toys.conf` à `player.conf` ; ne pas définir `target-peak`, `icc-profile` ou options similaires dans `player.conf` ; `vo=gpu-next` obligatoire ; syntaxe `.hook` (libplacebo)
- En-tête : `target-colorspace-hint=no`, `tone-mapping=clip`, `gamut-mapping-mode=clip`
- `[bt.2100-pq]` — `profile-cond=get("video-params/primaries") == "bt.2020" and get("video-params/gamma") == "pq"`, `profile-restore=copy`, `target-prim=bt.2020`, `target-trc=pq` — chaîne : `utils/clip_both.glsl` → `transfer-function/pq_inv.glsl` → `tone-mapping/astra.glsl` → `gamut-mapping/bottosson.glsl` → `transfer-function/bt1886.glsl` — `glsl-shader-opts-append=auto_exposure_limit_positive=1.02`
- `[bt.2100-hlg]` — `profile-cond=... primaries == "bt.2020" and gamma == "hlg"`, `target-prim=bt.2020`, `target-trc=hlg` — chaîne : `utils/clip_both.glsl` → `transfer-function/hlg_inv.glsl` → `tone-mapping/astra.glsl` → `gamut-mapping/bottosson.glsl` → `transfer-function/bt1886.glsl`
- `[bt.2020]` — `profile-cond=... primaries == "bt.2020" and gamma == "bt.1886"`, `target-prim=bt.2020`, `target-trc=bt.1886` — chaîne : `transfer-function/bt1886_inv.glsl` → `gamut-mapping/bottosson.glsl` → `transfer-function/bt1886.glsl`
- `[linear]` — `profile-cond=get("file-format") == "exr_pipe" or "hdr_pipe" or "tiff_pipe"`, `profile-restore=copy`, `vf=format:gamma=linear`, `deband=no`, `scale=bilinear`, `target-prim=bt.2020`, `target-trc=linear` — chaîne : `utils/clip_black.glsl` → `utils/clip_alpha.glsl` → `tone-mapping/astra.glsl` → `gamut-mapping/bottosson.glsl` → `transfer-function/bt1886.glsl` — `glsl-shader-opts-append=spatial_stable_level=0`, `temporal_stable_duration=0`, `enable_metering=1` — (`gamut-mapping/clip.glsl` commenté dans ce profil)

### 2.2 hdr-toys — `tone-mapping/astra.glsl` — paramètres `//!PARAM`

| Paramètre | Min / Max | Défaut |
|---|---|---|
| `PTS`, `min_luma`, `max_luma`, `max_cll`, `max_fall`, `scene_max_r`, `scene_max_g`, `scene_max_b`, `scene_avg`, `max_pq_y`, `avg_pq_y` | — | 0.0 |
| `reference_white` | 1.0 / 1000.0 | 203.0 |
| `contrast_ratio` | 0.0 / 100000000.0 | 1000.0 |
| `auto_exposure_anchor` | 0.0 / 1.0 | 0.6 |
| `auto_exposure_limit_negative` | 0.0 / 5.0 | 2.3 |
| `auto_exposure_limit_positive` | 0.0 / 5.0 | 0.0 |
| `auto_exposure_limit_input` | 0 / 1 | 1 |
| `exposure_value`, `exposure_value_offset` | −64 / 64 | 0.0 |
| `shadow_weight` | 0.0 / 1.0 | 0.4 |
| `shadow_overshoot` | plage et défaut non relevés | — |
| Opérateurs `tone-mapping/` | `astra.glsl`, `bt2390.glsl`, `bt2446a.glsl`, `bt2446b.glsl`, `bt2446c.glsl`, `false.glsl`, `linear.glsl`, `reinhard.glsl`, `st2094-10.glsl`, `st2094-40.glsl`, `st2094-50.glsl`, `uwa005-1.glsl` — `dynamic` → JzCzhz, pic de frame ; `bt2390` → ICtCp, pic HDR ; `bt2446a` → YCbCr, pic HDR ; `bt2446c` → xyY, 1000 nits ; `reinhard` → YRGB, pic HDR ; `hable` → YRGB, pic HDR — `L_hdr` (pic HDR) défaut 1000 nits (`set glsl-shader-opts L_hdr=N`) ; `L_sdr` (pic SDR) défaut 203 nits (`set glsl-shader-opts L_sdr=N`) — remplacement d'opérateur : remplacer la ligne `glsl-shader=~~/shaders/hdr-toys/tone-mapping/dynamic.glsl` par `bt2446c.glsl` (ou autre) | — |
| `gamut-mapping/` | `bottosson.glsl`, `bt2407-annex1.glsl`, `bt2407-annex2.glsl`, `bt2407-annex2-zcam.glsl`, `bt2407-annex3.glsl`, `bt2407-annex4.glsl`, `bt2407-annex4-zcam.glsl`, `bt2407-annex5.glsl`, `bt2407-annex6.glsl`, `clip.glsl`, `false.glsl`, `jedypod.glsl`, `xu.glsl` — cités README : `clip`, `jedypod`, `bottosson`, `lea`, `toru`, `false` — `clip` = conversion exacte ; les autres = formes de compression — écran non BT.709 : remplacer toutes les lignes `gamut-mapping/*` par `gamut-mapping/clip.glsl` | — |
| `transfer-function/` | `bt1886.glsl`, `bt1886_inv.glsl`, `bt709.glsl`, `bt709_inv.glsl`, `hlg.glsl`, `hlg_inv.glsl`, `pq.glsl`, `pq_inv.glsl`, `srgb.glsl`, `srgb_inv.glsl` — sous-dossier `log/` — écran HDR/WCG : utiliser PQ au lieu de BT.1886, `reference_white` = pic de l'écran : `glsl-shader=~~/shaders/hdr-toys/transfer-function/pq.glsl`, `glsl-shader-opts-append=reference_white=1000`, `glsl-shader-opts-append=contrast_ratio=1000000` | — |
| `utils/` | `clip_alpha.glsl`, `clip_black.glsl`, `clip_both.glsl`, `clip_white.glsl`, `edge_detection.glsl`, `exposure.glsl`, `invert.glsl`, `iptpqc2.glsl`, `lut.glsl`, `pts.glsl`, `range.glsl`, `range_inv.glsl`, `transform.glsl` | — |

### 2.3 Tone mapping / gamut natifs player

- `tone-mapping` — `auto` (défaut : `bt.2390` sur vo=gpu, `spline` sur vo=gpu-next), `clip`, `mobius`, `reinhard`, `hable`, `bt.2390`, `gamma`, `linear`, `spline` (gpu-next), `bt.2446a` (gpu-next), `st2094-40` (gpu-next), `st2094-10`
- `tone-mapping-param`, `tone-mapping-knee-adaptation=0.0..1.0`, `tone-mapping-knee-minimum=0.0..0.5`, `tone-mapping-knee-maximum=0.5..1.0`, `tone-mapping-mode`, `tone-mapping-max-boost`
- `target-peak=auto|nits` — défaut `auto` ; SDR = 203 nits ; HDR = 203 × pic nominal de la fonction de transfert
- `target-prim`, `target-trc`, `target-colorspace-hint=yes|no`
- `hdr-compute-peak=auto|yes|no` — défaut `auto` ; `hdr-peak-percentile=0.0..100.0` ; `hdr-contrast-recovery=0.0..1.0`, `hdr-contrast-smoothness=0.0..1.0` ; `allow-delayed-peak-detect=yes|no` — défaut no (gpu-next)
- `gamut-mapping-mode` — `auto` (défaut), `clip`, `perceptual` (gpu-next), `relative` (gpu-next), `saturation` (gpu-next), `absolute` (gpu-next), `desaturate`, `darken` (gpu-next), `warn`, `linear` (gpu-next)
- `inverse-tone-mapping=yes|no` ; `icc-profile=<fichier>`, `icc-profile-auto`, `icc-cache-dir`
- `sharpen=<value>` — unsharp masking, `vo=gpu` uniquement ; >0 accentue, <0 floute

## 3. Anime4K / Upscaling

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Anime4K (`enable_anime4k`) | on/off ; incompatible gpu-next sans Vulkan ; bloqué par MediaCodec embed et par player.conf (`glsl-shaders`, `opengl-pbo`, `opengl-early-flush`, `vd-lavc-dr`, `gpu-api`, `gpu-context`)  ; si activé, bascule auto sur le moteur `gpu` legacy (shaders incompatibles avec gpu-next)  | false |
| Mode Anime4K (`anime4k_mode`) | OFF, A, B, C, A+, B+, C+, ARTCNN  ; OFF, A, B, C, A+, B+, C+  (pas d'ARTCNN) | OFF |
| Chaînes par mode  | A : Restore CNN → Upscale CNN x2 → AutoDownscalePre x2 → Upscale CNN x2 ; B : Restore CNN Soft → Upscale → AutoDownscalePre → Upscale ; C : Upscale Denoise CNN x2 → AutoDownscalePre → Upscale ; A+ : Restore → Upscale → AutoDownscalePre → Restore → Upscale ; B+ : Restore Soft → Upscale → AutoDownscalePre → Restore Soft → Upscale ; C+ : Upscale Denoise → AutoDownscalePre → Restore → Upscale ; ARTCNN : `Ani4Kv2_ArtCNN_C4F32_i2_CMP.glsl` seul (après `Anime4K_Clamp_Highlights.glsl`, toujours en premier) | — |
| Chaînes par mode  | Toujours `Anime4K_Clamp_Highlights` d'abord ; A : Restore → Upscale x2 → AutoDownscalePre x2 → Upscale x2 ; B : Restore Soft → Upscale x2 → AutoDownscalePre x2 → Upscale x2 ; C : Upscale Denoise x2 → AutoDownscalePre x2 → Upscale x2 ; A+ : A puis Restore → Upscale ; B+ : B puis Restore Soft → Upscale ; C+ : Denoise → AutoDownscalePre → Restore → Upscale | — |
| Qualité Anime4K (`anime4k_quality`) | FAST (shaders S), BALANCED (M), HIGH (L) | BALANCED  / FAST  |
| Activer en 4K (`anime4k_in_4k`)  | on/off — active Anime4K en 4K/8K (charge GPU/chaleur) | false |
| Garde-fou 4K/8K  | Désactivation automatique d'Anime4K pour le contenu haute résolution | — |
| Bridage thermique Anime4K  | Rétrogradation automatique de la qualité quand la marge thermique passe sous 40 % | — |
| Assombrir les lignes (`anime4k_darken`)  | on/off — passe Darken après l'upscaler (`Anime4K_Darken_Fast` / `HQ`) | false |
| Amincir les lignes (`anime4k_thin`)  | on/off — passe Thin (`Anime4K_Thin_Fast` / `HQ`) | false |
| Déflouter (`anime4k_deblur`)  | on/off — passe DoG Deblur avant darken/thin (`Anime4K_Deblur_DoG.glsl`), plus coûteux GPU | false |
| Shaders Anime4K embarqués | 23 fichiers  (`assets/shaders/anime4k/`) : `Anime4K_Clamp_Highlights`, `Anime4K_AutoDownscalePre_x2`, `Anime4K_Restore_CNN_S/M/L`, `Anime4K_Restore_CNN_Soft_S/M/L`, `Anime4K_Upscale_CNN_x2_S/M/L`, `Anime4K_Upscale_Denoise_CNN_x2_S/M/L`, `Anime4K_Darken_Fast/HQ/VeryFast`, `Anime4K_Thin_Fast/HQ/VeryFast`, `Anime4K_Deblur_DoG`, `Anime4K_Deblur_Original`, `Ani4Kv2_ArtCNN_C4F32_i2_CMP` — précision `mediump` (FP16) injectée, sauf passes FSR/ArtCNN en `highp` (FP32) ; 23 shaders  ; 15 fichiers  (`Anime4K_*` : Restore_CNN, Restore_CNN_Soft, Upscale_CNN_x2, Upscale_Denoise_CNN_x2, AutoDownscalePre_x2, Clamp_Highlights — chacun en S/M/L) | — |
| Tailles CNN | S (Small) — le plus rapide, qualité la plus basse ; M (Medium) — 2x plus lent que S ; L (Large) — 2x plus lent que M ; VL (Very Large) — 2x plus lent que L ; UL (Ultra Large) — 2x plus lent que VL, qualité la plus haute | — |

### 3.1 Anime4K — fichiers (bloc97/Anime4K, dossier `glsl/`)

- **Restore/** : `Anime4K_Clamp_Highlights.glsl`, `Anime4K_Restore_CNN_S/M/L/VL/UL.glsl`, `Anime4K_Restore_CNN_Soft_S/M/L/VL/UL.glsl`, `Anime4K_Restore_GAN_UL.glsl`, `Anime4K_Restore_GAN_UUL.glsl`
- **Upscale/** : `Anime4K_Upscale_CNN_x2_S/M/L/VL/UL.glsl`, `Anime4K_Upscale_Denoise_CNN_x2_S/M/L/VL/UL.glsl` (dossier `Upscale+Denoise/`), `Anime4K_Upscale_GAN_x2_S/M.glsl`, `Anime4K_Upscale_GAN_x3_L/VL.glsl`, `Anime4K_Upscale_GAN_x4_UL/UUL.glsl`, `Anime4K_3DGraphics_AA_Upscale_x2_US.glsl`, `Anime4K_3DGraphics_Upscale_x2_US.glsl`, `Anime4K_Upscale_DTD_x2.glsl`, `Anime4K_Upscale_DoG_x2.glsl`, `Anime4K_Upscale_Deblur_DoG_x2.glsl`, `Anime4K_Upscale_Deblur_Original_x2.glsl`, `Anime4K_Upscale_Original_x2.glsl`, `Anime4K_AutoDownscalePre_x2.glsl`, `Anime4K_AutoDownscalePre_x4.glsl`
- **Denoise/** : `Anime4K_Denoise_Bilateral_Mean.glsl`, `Anime4K_Denoise_Bilateral_Median.glsl`, `Anime4K_Denoise_Bilateral_Mode.glsl`
- **Deblur/** : `Anime4K_Deblur_DoG.glsl`, `Anime4K_Deblur_Original.glsl`
- **Experimental-Effects/** : `Anime4K_Darken_Fast/HQ/VeryFast.glsl`, `Anime4K_Thin_Fast/HQ/VeryFast.glsl`

### 3.2 Anime4K — modes complets (chaînes HQ, ordre = ordre des fichiers)

- **Mode A (HQ)** : `Clamp_Highlights` → `Restore_CNN_VL` → `Upscale_CNN_x2_VL` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_M` — cibles : la plupart des anime 1080p, certains anime 720p anciens, la plupart des vieux anime SD, fort flou, artefacts de rééchantillonnage, smearing de compression
- **Mode B (HQ)** : `Clamp_Highlights` → `Restore_CNN_Soft_VL` → `Upscale_CNN_x2_VL` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_M` — cibles : certains anime 1080p, la plupart des anime 720p, anime 1080p→720p downscalés, faible flou, ringing de downsampling
- **Mode C (HQ)** : `Clamp_Highlights` → `Upscale_Denoise_CNN_x2_VL` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_M` — cibles : anime 1080p→480p downscalés, rarement films d'animation 1080p, images sans dégradation, wallpapers, art Pixiv
- **Mode A+A (HQ)** : `Clamp_Highlights` → `Restore_CNN_VL` → `Upscale_CNN_x2_VL` → `Restore_CNN_M` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_M`
- **Mode B+B (HQ)** : chaîne Mode B + second passage Restore (même principe que A+A)
- **Mode C+A (HQ)** : `Clamp_Highlights` → `Upscale_Denoise_CNN_x2_VL` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Restore_CNN_M` → `Upscale_CNN_x2_M`
- **Modes secondaires** : A→A+A, B→B+B, C→C+A — réservés aux ratios d'upscale x2 ou plus — variantes libres : B+A, A+B, B+A+A (non officielles)
- **Modes Fast (GPU modestes) — tailles S/M** : Mode A (Fast) : `Clamp_Highlights` → `Restore_CNN_M` → `Upscale_CNN_x2_M` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_S` ; Mode B (Fast) : `Clamp_Highlights` → `Restore_CNN_Soft_M` → `Upscale_CNN_x2_M` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_S` ; Mode C (Fast) : `Clamp_Highlights` → `Upscale_Denoise_CNN_x2_M` → `AutoDownscalePre_x2` → `AutoDownscalePre_x4` → `Upscale_CNN_x2_S` — `profile=gpu-hq` dans ces blocs
- **Raccourcis `input.conf` documentés** : `CTRL+1` = Mode A (HQ), `CTRL+2` = Mode B (HQ), `CTRL+3` = Mode C (HQ), `CTRL+4` = Mode A+A (HQ), `CTRL+5` = Mode B+B (HQ), `CTRL+6` = Mode C+A (HQ), `CTRL+0` = off (`change-list glsl-shaders clr`)
- **Conditions `//!WHEN`** : `Anime4K_Upscale_CNN_x2_M` : `//!HOOK MAIN`, `//!WHEN OUTPUT.w MAIN.w / 1.200 > OUTPUT.h MAIN.h / 1.200 > *` (upscale ≥ 1,2x) ; `Anime4K_Restore_CNN_M` : `//!HOOK MAIN`, sans condition de taille ; `Anime4K_AutoDownscalePre_x2` : `//!HOOK MAIN`, `//!WHEN OUTPUT.w NATIVE.w / 2.0 < OUTPUT.h NATIVE.h / 2.0 < * OUTPUT.w NATIVE.w / 1.2 > OUTPUT.h NATIVE.h / 1.2 > * *` ; `Anime4K_AutoDownscalePre_x4` : `//!HOOK MAIN`, `//!WHEN OUTPUT.w NATIVE.w / 4.0 < OUTPUT.h NATIVE.h / 4.0 < * OUTPUT.w NATIVE.w / 2.4 > OUTPUT.h NATIVE.h / 2.4 > * *`
- **Android** : player ≥ juin 2021 requis ; bug connu player-android : `max(a, 0)` avec `a` en `vec4` ne compile pas → remplacer par `max(a, vec4(0))` / `max(a, vec4(0.0))`, sinon écran bleu ; config Android fonctionnelle citée : `vo=gpu-next`, `gpu-api=opengl`, `gpu-context=android`, `hwdec=mediacodec-copy`, `hwdec-codecs=all`, `vd-lavc-threads=4`, `dither-depth=auto`

### 3.3 FSRCNNX (igv/FSRCNN-TensorFlow)

- Fichiers (releases) : `FSRCNNX_x2_8-0-4-1.glsl` (8 filtres), `FSRCNNX_x2_16-0-4-1.glsl` (16 filtres), `FSRCNNX_x2_8-0-4-1_LineArt.glsl` (variante LineArt, dataset lignes plates uniquement), `FSRCNNX_x2_16-0-4-1_LineArt.glsl` (nom cité dans des configs ; présence en release non vérifiée) ; anciens (releases 1.0 et antérieures) : `FSRCNN_x2_r2_32-0-2.glsl`, `FSRCNN_x2_r2_16-0-2.glsl`, `FSRCNN_8-0-2_x2.glsl` ; version `0-4-1` ; réseaux entraînés avec `--distort=True` (réduction de légers artefacts de compression) ; variante « strong compression artifacts » citée dans la release (fichier séparé, nom non vérifié)
- Conditions et options : `//!WHEN OUTPUT.w LUMA.w / 1.2 > OUTPUT.h LUMA.h / 1.2 > *` (upscale ≥ 1,2x) ; `fbo-format=rgba16f` (rgba16hf pour Vulkan et d3d11) — requis ; `profile=gpu-hq` ; chaîne type : `FSRCNNX_x2_8-0-4-1.glsl` (luma x2) → `SSimDownscaler.glsl` (downscale) → `KrigBilateral.glsl` (chroma) ; `scale=spline36` (ou `ewa_lanczos`), `cscale=spline36`, `dscale=mitchell`, `dither-depth=auto`, `correct-downscaling=yes`, `linear-downscaling=yes` (ou `no` avec SSimDownscaler), `sigmoid-upscaling=yes`, `deband=yes` ; pour SSimDownscaler : `dscale=lanczos`, `linear-downscaling=no`

### 3.4 ArtCNN (Artoriuz/ArtCNN)

| Modèle | Architecture | Blocs / couches | Filtres | Paramètres | Usage |
|---|---|---|---|---|---|
| `R16F96` | R | 16 blocs résiduels | 96 | ~4 M | Reconstruction max, non temps réel |
| `R8F64` | R | 8 blocs résiduels | 64 | ~926 k | Non temps réel, équilibré |
| `C4F32` | C | 4 couches | 32 | ~48 k | Temps réel si matériel suffisant |
| `C4F16` | C | 4 couches | 16 | ~12 k | Temps réel, léger |
| `C` : convolutions + une longue connexion skip ; ONNX + GLSL — `R` : plus profond, blocs résiduels + short-skip ; ONNX uniquement | | | | | |
| Suffixes | Sans suffixe : doubleur luma neutre 2x ; `DS` : doubleur luma, débruite + accentue (denoise and sharpen) ; `DN` : doubleur luma, débruite + adoucit (denoise and soften) ; `Chroma` : reconstruction chroma ; contenu 4:2:0 BT.709 YCbCr ; chroma à upscaler en bilinéaire d'abord ; `Chroma_DN` : reconstruction + débruitage chroma ; contenu 4:2:0 BT.709 YCbCr bruité ; chroma en bilinéaire d'abord ; `JPEG444` : nettoyage artefacts JPEG ; JPEG 4:4:4 ; modèle 1x RGB ; `JPEG420` : nettoyage artefacts JPEG + corrige le sous-échantillonnage chroma ; JPEG 4:2:0 ; modèle 1x RGB | | | | |
| Fichiers GLSL (`GLSL/`) | `ArtCNN_C4F16.glsl`, `ArtCNN_C4F16_DN.glsl`, `ArtCNN_C4F16_DS.glsl`, `ArtCNN_C4F32.glsl`, `ArtCNN_C4F32_DN.glsl`, `ArtCNN_C4F32_DS.glsl`, `GLSL/Experiments/` (modèles expérimentaux) ; anciens / Legacy : `ArtCNN_Legacy_C4F16_DS_YCbCr.glsl`, `ArtCNN_Legacy_C4F16_RGB.glsl`, `ArtCNN_Legacy_C4F16_YCbCr.glsl` ; modèles ONNX uniquement (pas de GLSL) : `ArtCNN_R8F64`, `ArtCNN_R16F96`, `ArtCNN_R8F64_Chroma`, `ArtCNN_R8F64_Chroma_DN`, `ArtCNN_R8F64_JPEG444`, `ArtCNN_R8F64_JPEG420`, `ArtCNN_R8F64_JPEG444_YCbCr` (expérimental), `ArtCNN_R8F64_JPEG420_YCbCr` (expérimental) ; `ArtCNN_R16F96_Chroma` : retiré (gain insuffisant vs R8F64) | | | | |
| Conditions (`ArtCNN_C4F16.glsl`) | Passes : `Conv2D`, `Conv2D-1-ReLU`, `Conv2D-2-ReLU`, `Conv2D-3-ReLU` (+ passes suivantes) ; `//!HOOK LUMA`, `//!WIDTH LUMA.w 2.0 *`, `//!HEIGHT LUMA.h 2.0 *`, `//!COMPONENTS 4` ; `//!WHEN OUTPUT.w LUMA.w / 1.3 > OUTPUT.h LUMA.h / 1.3 > *` (upscale ≥ 1,3x) ; compute shader ; F16 = 16-bit float, F32 = 32-bit float ; limite d3d11 : seuls les builds C4F16 fonctionnent (C4F32 et `_CMP` dépassent les limites de constant-buffer / shared memory) | | | | |
| player.conf | `vo=gpu-next` ; `glsl-shader="path/to/shader/ArtCNN_C4F32.glsl"` (un seul modèle à la fois ; les combiner n'a pas de sens) ; mesures citées (2x, image anime) : ArtCNN-C4F32 35,63 dB / 7,2 ms ; ArtCNN-C4F16 34,42 dB / 2,0 ms (RTX 4090, CuNNy) | | | | |

### 3.5 SSimSuperRes (igv, gist 2364ffa6e81540f29cb7ab4c9bc05b6b)

- Auteur : Shiandow — `//!HOOK POSTKERNEL` — 4 passes : Downscaling I, Downscaling II, var, final pass
- Conditions : Downscaling I : `//!WHEN NATIVE_CROPPED.h OUTPUT.h <` ; Downscaling II : `//!WHEN NATIVE_CROPPED.w OUTPUT.w <` ; var : `//!WHEN NATIVE_CROPPED.h OUTPUT.h <` ; final pass : `//!WHEN NATIVE_CROPPED.h OUTPUT.h <` — actif uniquement en upscale (source < sortie)
- Paramètres : `Kernel(x) = MN(0.334, 0.333, abs(x))` — Mitchell, B=0,334, C=0,333 (2 occurrences, passes I et II) ; `taps = 2.0` (passes I et II) ; `spread = 1.0 / 4.0` (passe var) ; `oversharp = 0.5` (final pass) ; `taps = 3.0`, `Kernel(x) = cos(acos(-1.0)*(x)/taps)` — noyau Hann (final pass) ; `Luma(rgb) = dot(rgb*rgb, vec3(0.2126, 0.7152, 0.0722))`
- Options associées : `scale=haasnsoft`, `dscale=mitchell`, `cscale=ewa_lanczossoft`
- Variantes de Kernel (à éditer dans le fichier, 2 occurrences de `#define Kernel(x) MN(0.334, 0.333, abs(x))`) : Catmull-Rom : `MN(0, 0.5, abs(x))` ; Mitchell : `MN(0.334, 0.333, abs(x))` ; Robidoux : `MN(0.3782, 0.3109, abs(x))`

### 3.6 SSimDownscaler (igv, gist 36508af3ffc84410fe39761d6969be10)

- Auteur : Shiandow — `//!HOOK POSTKERNEL` — 4 passes : L2 pass 1, L2 pass 2, mean & R, final pass
- Conditions : L2 pass 1 : `//!WHEN NATIVE_CROPPED.h POSTKERNEL.h >` ; L2 pass 2 : `//!WHEN NATIVE_CROPPED.w POSTKERNEL.w >` ; mean & R : `//!WHEN NATIVE_CROPPED.h POSTKERNEL.h >` ; final pass : `//!WHEN NATIVE_CROPPED.h POSTKERNEL.h >` — actif uniquement en downscale (source > sortie)
- Paramètres : L2 pass 1/2 : `Kernel(x) = MN(.0, .5, abs(x))` — Catmull-Rom, B=0, C=0,5 ; `taps = 2.0` ; `axis = 1` puis `axis = 0` ; `offset = vec2(0,0)` ; variante 12/08/23 (deus0ww) : `Kernel(x) = MN(0.3782157550939987, 0.3108921224530007, abs(x))` — Robidoux ; `Luma(rgb) = dot(rgb, vec3(0.212655, 0.715158, 0.072187))` ; mean & R : `oversharp = 0.0`, `sigma_nsq = 10. / (255.*255.)`, `locality = 2.0`, `Kernel(x) = pow(1.0 / locality, abs(x))`, `taps = 3.0` ; final pass : `locality = 2.0`, `Kernel(x) = pow(1.0 / locality, abs(x))`, `taps = 3.0`, `Gamma(x) = pow(x, vec3(1.0/2.0))`, `GammaInv(x) = pow(clamp(x, 0.0, 1.0), vec3(2.0))`
- Options associées : `dscale=mitchell`, `linear-downscaling=no` — réglé pour Mitchell + `linear-downscaling=no`

### 3.7 KrigBilateral (igv / Shiandow, gist a015fc885d5c22e6891820ad89555637)

- 3 passes : 1. Downscaling Y pass 1 ; 2. Downscaling Y pass 2 ; 3. Upscaling UV
- Conditions (les 3 passes) : `//!HOOK CHROMA`, `//!WHEN CHROMA.w LUMA.w <` (chroma < luma, ex. 4:2:0)
- Pass 1 : `//!BIND LUMA`, `//!BIND HOOKED`, `//!SAVE LOWRES_Y`, `//!WIDTH LUMA.w`, `axis = 1`, `offset = vec2(0)`, `Kernel(x) = dot(vec3(0.42659, -0.49656, 0.076849), cos(vec3(0, 1, 2) * acos(-1.) * (x + 1.)))`
- Pass 2 : `//!BIND LOWRES_Y`, `//!BIND HOOKED`, `//!SAVE LOWRES_Y`, `axis = 0`, `offset = vec2(0)`, même `Kernel(x)`
- Pass 3 (Upscaling UV) : `//!BIND HOOKED`, `//!BIND LUMA`, `//!BIND LOWRES_Y`, `//!WIDTH LUMA.w`, `//!HEIGHT LUMA.h` — `sigma_nsq = 256.0 / (255.0 * 255.0)`, `N = 8`, `bitnoise = 1.0 / (2.0 * 255.0)`, `noise = 0.05`, `chromaOffset = vec2(0.0, 0.0)`, `lumaOffset = (-vec2(0.0, 0.0) * LUMA_size * CHROMA_pt)` (pass 1), `taps = 3`, `Kernel(x) = cos(acos(-1.0) * (x) / float(taps))` — noyau Hann, `radius = 1.5`, `localVar`, `Var = localVar + total.z`
- Options associées : `cscale=mitchell`, `sigmoid-upscaling=yes` — remplacé par CfL_Prediction dans classicjazz/player-config (benchmarks supérieurs, pas de problème chromaloc)

### 3.8 CfL Prediction — Chroma from Luma (Artoriuz/glsl-chroma-from-luma-prediction)

- **CfL_Prediction.glsl** — auteur : João Chrisóstomo, 2023, MIT — `//!HOOK CHROMA`, `//!WHEN CHROMA.w LUMA.w <` — 4 passes : 1. `Chroma From Luma Prediction (Hermite 1st step, Downscaling Luma)` — `//!BIND LUMA`, `//!BIND HOOKED`, `//!SAVE LUMA_LOWRES`, `//!WIDTH CHROMA.w`, `//!HEIGHT CHROMA.h` ; 2. `Chroma From Luma Prediction (Hermite 2nd step, Downscaling Luma)` ; 3. `Chroma From Luma Prediction (Upscaling Chroma)` — `//!BIND CHROMA`, `//!BIND LUMA`, `//!BIND LUMA_LOWRES` ; 12 pixels chroma, 12 pixels luma, `comp_wd` (distance) ; `chroma_min` / `chroma_max` (clamp) ; 4. `Chroma From Luma Prediction (Smoothing Chroma)` — paramètres `//!PARAM` : `chroma_offset_x` — `TYPE float`, défaut `0.0` ; `chroma_offset_y` — `TYPE float`, défaut `0.0` ; `distance_coeff` — `TYPE float`, `MINIMUM 0.0` ; `intensity_coeff` — `TYPE float`, `MINIMUM 0.0` (valeurs par défaut de `distance_coeff` / `intensity_coeff` : non relevées dans le fichier lu)
- **CfL_Prediction_Lite.glsl** — même auteur, version légère — 2 étapes : Downscaling Luma → Upscaling Chroma — `//!WHEN CHROMA.w LUMA.w <` — paramètres réglables (préréglés dans le fichier, lignes 55-57) : `ar_strength` (force anti-ringing), `mix_coeff` (balance spatial / statistique), `corr_exponent` (poids de la corrélation luma-chroma) — valeurs numériques par défaut : non vérifiées — usage cité : anime, sports, systèmes peu puissants

### 3.9 adaptive-sharpen (bacondither, port player)

- `//!HOOK OUTPUT`, `//!BIND HOOKED`, `//!DESC adaptive-sharpen` — conçu pour usage post-resize — exigences : entrée gamma-corrigée, cible de rendu en virgule flottante
- Paramètres (`#define`, second pass) : `curve_height = 1.0` — contrôle principal de la force [>0] ; `overshoot_ctrl = false` — autorise un overshoot plus élevé sur les pixels de bord ; `curveslope = 0.5` — pente de la courbe d'accentuation ; `L_compr_low = 0.167` — compression des hautes lumières, défaut (~6x) ; `L_compr_high = 0.334` — compression des hautes lumières, entouré de bords (~3x) ; `D_compr_low = 0.250` — compression des ombres, défaut (4x) ; `D_compr_high = 0.500` — compression des ombres, entouré de bords (2x) ; `scale_lim = 0.1` — changement max absolu avant compression [>0.01] ; `scale_cs = 0.056` — pente de compression au-dessus de `scale_lim` ; `pm_p = 1.0` — exposant de la moyenne de puissance [>0–1.0]
- Variantes de fichiers citées dans les configs : `adaptive-sharpen.glsl`, `Adaptive-sharpen-0.30.glsl`, `adasharp_luma.glsl` (le nombre = `curve_height`) — ordre des passes important : ordre inversé ou canal alpha tronqué = écran vert
- **AMD FidelityFX CAS v1.2 (port player par agyild)** : `//!HOOK LUMA` (2 passes : linéarisation, upsampling + sharpening) ; aussi variante `//!HOOK OUTPUT` — `//!PARAM Sharpness` — `TYPE CONSTANT float`, `MINIMUM 0.0`, `MAXIMUM 1.0`, défaut `0.0` — `//!PARAM BetterDiagonals` (plage non relevée) — `//!PARAM UsePreciseMath` (ancien nom `CAS_GO_SLOWER`) — `//!WHEN OUTPUT.w OUTPUT.h * LUMA.w LUMA.h * >` (upscale uniquement) — `//!WIDTH` / `//!HEIGHT` : jusqu'à 2x (au-delà, scalers player) — ancienne variante : `#define SHARPENING 1.0` (0.0–1.0), `#define CONTRAST 0.0` (0.0–1.0)

### 3.10 Chargement des shaders — options player.conf

- `glsl-shader=<fichier>` — charge un shader (remplace la liste)
- `glsl-shaders=<fichier1;fichier2;...>` — liste de shaders, séparateur `;` (Unix : `:` dans `input.conf` entre guillemets)
- `glsl-shaders-append=<fichier>` — ajoute un shader à la liste
- `glsl-shaders-clr` — vide la liste
- `glsl-shader-opts=<param=valeur,...>` / `glsl-shader-opts-append=<param=valeur>` — paramètres `//!PARAM` des shaders
- `profile=<nom>` — `high-quality`, `fast` ; `gpu-hq` = ancien alias déprécié de `high-quality`
- `profile-cond=<condition>` — profil conditionnel (ex. `get("video-params/primaries") == "bt.2020"`, `width`, `height`)
- `profile-restore=copy` / `copy-equal`
- `profile-desc=<description>`
- `include=~~/hdr-toys.conf`
- Chemins Android player-android : `/storage/emulated/0/Android/data/is.xyz.player/files/shaders/`
- Chemins Android génériques : `/storage/emulated/0/Documents/shaders/`
- `~~/` = dossier de config player
- Profils conditionnels (exemples documentés) : `[4K]` — hauteur ≥ 2160 : `CfL_Prediction` + `SSimSuperRes` ; pas de ravu-zoom ; `[1080p-1440p]` — hauteur ≥ 1080 et < 2160 : `ravu-zoom` + `CfL_Prediction` + `SSimSuperRes` ; `profile-cond` avec `width`, `height`, `video-params/primaries`, `video-params/gamma`, `file-format`

### 3.11 Options player natives — sortie vidéo / scalers

- `vo=<driver>` — `gpu`, `gpu-next` (défaut depuis player 0.41), `libplayer`, `mediacodec_embed`, `vdpau`, `vaapi`, `dmabuf-wayland`, `null`, `caca`, `sdl`, `x11`, `wayland`, `drm`, `kitty`, `tct`
- `gpu-api=<type1,type2,...>` — `auto` (défaut), `opengl`, `vulkan`, `d3d11`
- `gpu-context=<context1,context2,...>` — `android`, `d3d11`, `angle`, `x11`, `wayland`, `dxinterop`, `drm`, `x11egl`
- `opengl-es=<mode>` — `auto` (défaut), `yes` (GLES uniquement), `no` (GL desktop uniquement)
- `fbo-format=<fmt>` — `rgb8`, `rgb10`, `rgb10_a2`, `rgb16`, `rgb16f`, `rgb32f`, `rgba12`, `rgba16`, `rgba16f`, `rgba16hf`, `rgba32f`
- `spirv-compiler=<compiler>` — compilateur SPIR-V (Vulkan / d3d11) ; `gpu-debug=yes` ; `opengl-pbo`, `opengl-glfinish`, `opengl-swapinterval`
- `hwdec=<api1,api2,...|no|auto|auto-copy|auto-safe|auto-unsafe>` — valeurs d'API : `mediacodec`, `mediacodec-copy`, `mediacodec_embed`, `vaapi`, `vdpau`, `nvdec`, `d3d11va`, `d3d11va-copy`, `dxva2`, `videotoolbox`, `vulkan`, `cuda`, `drm`, `rkmpp` — `mediacodec` : requiert `vo=gpu --gpu-context=android` ou `vo=mediacodec_embed` (Android uniquement) — `mediacodec-copy` : copie les frames vers OpenGL — requis pour que les shaders GLSL traitent la vidéo
- `hwdec-codecs=<codec1,codec2,...|all>` — ex. `h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1` ; `hwdec-extra-frames=<auto|N>` ; `hwdec-image-format=<name>` ; `hwdec-software-fallback=<yes|no|N>` ; `hwdec-threads=<N>` ; `vd-lavc-fast=yes`, `vd-lavc-skiploopfilter=<skip|nonref|bidir|nonkey|all>`, `vd-lavc-threads=<N>`
- `profile=high-quality` — `scale=ewa_lanczossharp` + ajustements `hdr-peak-percentile`, `hdr-contrast-recovery` ; `profile=fast` — `scale=bilinear`, pas de dithering, pas de linear/sigmoid, pas de détection de pic HDR par frame ; `gpu-hq` — ancien alias déprécié de `high-quality` ; vérification locale : `player --show-profile=high-quality`
- `scale=<filter>` — upscale luma. Défaut : `lanczos`. Profil `fast` : `bilinear`. Profil `high-quality` : `ewa_lanczossharp`.
- `cscale=<filter>` — upscale chroma. Si non défini, suit `scale`. Ignoré si image non sous-échantillonnée.
- `dscale=<filter>` — downscale. Défaut : `hermite`.
- `tscale=<filter>` — interpolation temporelle (frames), seulement si `interpolation=yes`. Défaut : `oversample`.
- Valeurs documentées (manuel) : `bilinear`, `lanczos`, `ewa_lanczos`, `ewa_lanczossharp`, `ewa_lanczos4sharpest`, `mitchell`, `hermite`, `catmull_rom`, `oversample`, `linear`
- Valeurs `tscale` courantes : `oversample`, `linear`, `catmull_rom`, `mitchell`, `gaussian`, `bicubic` (ordre net → flou)
- Liste complète : `player --scale=help`, `player --tscale=help`
- Détails filtres : `mitchell` — B=1/3, C=1/3, support rayon 2.0 ; B/C réglables via `scale-param1` / `scale-param2` ; `catmull_rom` — B=0.0, C=0.5 ; `hermite` — B=0.0, support rayon 1.0 ; `ewa_lanczos` — alias `jinc`-windowed `jinc` ; rayon via `scale-radius` ; `ewa_lanczos4sharpest` — anti-ringing intégré sur `vo=gpu-next` ; `lanczos` — alias `sinc`-windowed `sinc` ; taps via `scale-radius`
- `scale-param1=<value>`, `scale-param2=<value>`, `cscale-param1`, `cscale-param2`, `dscale-param1`, `dscale-param2`, `tscale-param1`, `tscale-param2` — défaut `default`
- `scale-blur=<value>`, `cscale-blur`, `dscale-blur`, `tscale-blur`
- `scale-clamp=<0.0-1.0>`, `cscale-clamp`, `dscale-clamp`, `tscale-clamp` — défaut `0.0`, sauf `tscale-clamp` = `1.0`
- `scale-radius=<value>`, `cscale-radius`, `dscale-radius`, `tscale-radius`
- `scale-antiring=<value>`, `cscale-antiring`, `dscale-antiring`, `tscale-antiring` — défaut `0.0` ; `dscale-antiring` désactivé pour filtres séparables
- `scale-taper=<value>`, `scale-wtaper`, `dscale-taper`, `dscale-wtaper`, `cscale-taper`, `cscale-wtaper`, `tscale-taper`, `tscale-wtaper`
- `scale-window=<window>`, `cscale-window`, `dscale-window`, `tscale-window`
- `scale-wparam=<window>`, `cscale-wparam`, `dscale-wparam`, `tscale-wparam`
- `scaler-resizes-only`
- `correct-downscaling=<yes|no>` ; `linear-downscaling=<yes|no>` ; `sigmoid-upscaling=<yes|no>` ; `sigmoid-center=<value>` ; `sigmoid-slope=<value>` ; `linear-upscaling=<yes|no>` (option citée dans le manuel, section vo/gpu)
- `dither-depth=<N|no|auto>` — défaut `auto` ; `no` = pas de dithering ; `8` = dither 8 bits ; `dither=<fruit|ordered|error-diffusion|no>` — défaut `fruit` ; `dither-size-fruit=<2-8>` — défaut `6` (matrice 64x64) ; `temporal-dither=<yes|no>` ; `error-diffusion=<kernel>` — requiert compute shaders + shared memory ; repli `fruit` si insuffisant
- Pas de réglage UI pour `scale`/`scaler`, `dither`, `dither-depth`, `sigmoid-upscaling`, `linear-scaling`, `correct-downscaling`, `tone-mapping-mode` (hable/mobius…), `hdr-peak-percentile`  : seulement via player.conf (`video-scale-x/y`, `gamut-mapping-mode` cédables)

## 4. Interpolation de mouvement

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Interpolation de mouvement (`motion_interpolation_enabled`) | on/off — player `--motion-interpolation`, `vo=gpu-next` ; nécessite Vulkan 1.2 / Android 10+, `video-sync` display-* ; ne tourne pas avec MediaCodec embed | false |
| Cible FPS (`motion_interpolation_mode` / `motion_interpolation_target_fps`) | AUTO (jusqu'au taux max de l'écran), FIXED : 60, 30, 24 fps (bornes internes 15–240, plafonné au taux écran) | AUTO / 60 |
| États affichés | Interpolating, Passthrough, Waiting, Paused, Unsupported, … + source fps → sortie fps · Hz écran | — |
| Barrières | Build player requis, Vulkan 1.2 requis, gpu-next+Vulkan requis (bouton « Use GPU Next + Vulkan »), playerlib compatible, player.conf ne doit pas définir `motion-interpolation`, `video-sync` display-* requis, GPU avec compute requis | — |
| Bouton lecteur | MOTION_INTERPOLATION (si build compatible) | — |

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Interpolation (`playerflow_frame_interpolation`) | oui / non | non |
| FPS cible (`playerflow_target_fps`) | 48, 60, 72, 90, 96, 120, 144 | 120 |
| Qualité (`playerflow_quality`) | 0–100 | 60 |
| API de calcul (`playerflow_compute_api`) | Auto (0), OpenCL (1), Vulkan (2) | Auto |
| Soft Blend (débogage, `playerflow_soft_blend_debug`) | oui / non | non |
| Visibility Resolver (débogage, `playerflow_visibility_resolver_debug`) | oui / non | non |
| FPS effectif | Le FPS demandé est plafonné par la fréquence d'affichage (plus grand palier ≤ fréquence d'écran et ≤ cible) | — |
| Dimension max d'analyse (interne, selon FPS cible + qualité) | ≥144 fps : 288–320 ; ≥120 : 384–448 ; ≥96 : 320–432 ; ≥72 : 384–480 ; sinon 480–640 ; interpolé par la qualité, aligné sur 16 | — |
| Rayon de recherche (interne) | ≥144 : 4 (qualité ≥75) / 3 ; ≥120 : 5 / 4 ; ≥96 : 6 / 5 ; sinon 8 / 6 (seuil qualité 60) | — |
| Boutons lecteur | FRAME_INTERPOLATION (on/off) et FRAME_INTERPOLATION_FPS (FPS cible), ajoutables à la disposition des contrôles ; la lecture reprend à la même position | — |
| Disponibilité | PLAYER : APK arm64-v8a uniquement ; aussi disponible dans le lecteur Native/Media3 | — |
| FPS réel | Affiché dans l'écran de statistiques, dans les deux moteurs | — |

### 4.3 Interpolation — options player natives

- `interpolation=<yes|no>` ; `interpolation-threshold=<0..1,-1>` — défaut `0.01` ; `-1` = désactive la logique ; `interpolation-preserve=<yes|no>` — défaut on (gpu-next uniquement)
- `video-sync=<mode>` — `audio` (défaut), `display-resample`, `display-resample-vdrop`, `display-resample-desync`, `display-tempo`, `display-vdrop`, `display-adrop`, `display-desync`, `desync`
- `video-sync-max-video-change=<value>` ; `video-sync-max-factor=<value>` — défaut `5` ; `display-fps-override=<Hz>` ; `framedrop=<no|vo|decoder|decoder+vo>`
- Interpolation  : absente (vérifié : aucune option tscale / video-sync / display-sync)

## 5. Mode Ambiant

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Mode ambiant (`ambient_enabled`) | on/off | false |
| Style (`ambient_style`) | Glow, YouTube, Cinema, Echo, Mirror, Ambilight | Glow |
| Économiseur de batterie ambiant (`ambient_battery_saver`) | on/off | false |
| Profils rapides (par style) | Fast / Balanced / High Quality | — |
| Glow — échantillons de flou (`ambient_blur_samples`) | 4–64 (presets 8 / 18 / 24) | 12 |
| Glow — rayon max / portée (`ambient_max_radius`) | presets 0.15 / 0.28 / 0.35 | 0.15 |
| Glow — intensité (`ambient_glow_intensity`) | 0.1–4.0 (presets 1.2 / 1.45 / 1.5) | 1.2 |
| Glow — saturation (`ambient_sat_boost`) | 0–3 (presets 1.0 / 1.25 / 1.3) | 1.0 |
| Glow — vignette (`ambient_vignette_strength`) | 0–1 (presets 0.3 / 0.55 / 0.7) | 0.5 |
| Glow — chaleur (`ambient_warmth`) | −1…1 (presets 0.0) | 0.0 |
| Glow — courbe de fondu (`ambient_fade_curve`) | 0.2–5 (presets 1.2 / 1.7 / 1.8) | 1.5 |
| Glow — opacité (`ambient_opacity`) | 0–1 (presets 0.8 / 1.0 / 1.0) | 1.0 |
| Glow — fondu de bord (`ambient_glow_edge_blend`) | — | 0.005 |
| YouTube — fondu de bord (`ambient_youtube_edge_blend`) | — | 0.005 |
| Ambilight (`ambient_ambilight_*`) | blur 12 (presets 8/14/20), spread 0.12 (0.10/0.12/0.15), intensité 1.0 (1.0/1.0/1.1), saturation 1.0 (1.0/1.0/1.05), chaleur 0.0, courbe 2.4, opacité 1.0, vignette 0.0 ; taps 4–32, vibrance 1.18×sat, échantillonnage B-spline bicubique, courbe double phase | — |
| Cinema (`ambient_cinema_*`) | blur 14 (8/14/22), spread 0.18 (0.14/0.18/0.22), intensité 1.0 (0.9/1.0/1.1), saturation 1.0, chaleur 0.0, courbe 1.15, opacité 1.0, vignette 0.0 ; fond diffusé large rayon, image entière agrandie, intensité ×0.88, vibrance 1.08×sat | — |
| Echo (`ambient_echo_*`) | blur 9 (5/9/15, forcé impair), spread 0.14 (0.10/0.14/0.18), intensité 1.0 (0.9/1.0/1.1), saturation 1.0, chaleur 0.0, courbe 1.8, opacité 1.0, vignette 0.0 ; onde anisotrope 2D, smear tangentiel + diffusion transverse, vibrance 1.15×sat, intensité ×0.85 | — |
| Mirror (`ambient_mirror_*`) | blur 3 (3/3/5, forcé impair), spread 0.06 (0.05/0.06/0.08), intensité 1.0 (0.9/1.0/1.1), saturation 1.0, chaleur 0.0, courbe 2.0, opacité 1.0, vignette 0.0 ; réflexion UV repliée, barre du haut atténuée de 30 %, vibrance 0.92×sat, intensité ×0.55, roll-off 0.30 | — |
| Communs aux 5 shaders | dither IGN anti-banding, chaleur multiplicative (R 1+0.12×, G 1+0.05×, B 1−0.15×, noir vrai préservé), roll-off hautes lumières 0.55, noir pur au-delà de la portée ; pas de vitesse, pas de zones, pas de couleurs manuelles | — |
| Géométrie ambiante | panscan, zoom (2^zoom), pan X/Y, alignement, recentrage ; barres détectées à 1 px près | — |

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Style d'ambiance (`ambient_style`) | Glow, Cinema, Echo, Mirror, YouTube | Glow |
| Détail des styles (code) | Glow : halo échantillonné aux bords ; Cinema : projection zoomée grand rayon (fond cinéma diffus) ; Echo : ondulations concentriques ; Mirror : reflet façon table de verre ; YouTube : projection floue douce (type YouTube Ambient Mode). Tout sauf YouTube est rendu par la pipeline GLSL player | — |
| Activer l'ambiance (`ambient_enabled`) | oui / non | non |
| Échantillons de flou (`ambient_blur_samples`) | entier | 12 |
| Rayon max (`ambient_max_radius`) | flottant | 0,15 |
| Intensité du halo (`ambient_glow_intensity`) | flottant | 1,2 |
| Boost de saturation (`ambient_sat_boost`) | flottant | 1,0 |
| Vignettage (`ambient_vignette_strength`) | flottant | 0,5 |
| Chaleur (`ambient_warmth`) | flottant | 0,0 |
| Courbe de fondu (`ambient_fade_curve`) | flottant | 1,5 |
| Opacité (`ambient_opacity`) | flottant | 1,0 |
| Économiseur de batterie ambiance (`ambient_battery_saver`) | oui / non | non |
| Audio : mode ambiant (`audio_ambient_mode`) | oui / non | oui |
| Audio : fond palette pochette (`audio_palette_background`) | oui / non | oui |
| Bouton lecteur | AMBIENT_MODE (ajoutable aux contrôles) | — |

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Activer (`ambient_enabled`) | Oui / Non — bascule via le bouton « Ambience Mode » du lecteur (pas d'interrupteur dans les Réglages) | Non |
| Fonctionnement (code, non réglable par l'utilisateur) | Capture PixelCopy de la surface vidéo toutes les 250 ms (bitmap 32×18) ; 4 couleurs moyennes des bords (gauche, droite, haut, bas ; pixels noirs de letterbox ignorés, seuil > 15) ; saturation boostée ×1,35 (plafonnée 0,25–1,0), luminosité ×0,95 (plafonnée 0,30–0,80) ; lueur en dégradé sur les marges letterbox/pillarbox uniquement en mode Fit (ou ratio personnalisé), alpha 0,55, transition de couleur 400 ms ; suit zoom, pan et ratio en direct ; s'estompe si zoom < 0 | — |
| Aucun réglage utilisateur | pas de styles, pas de flou (blur), pas de rayon, pas d'intensité, pas de saturation, pas de vignette, pas de chaleur, pas de courbe, pas d'opacité, pas de presets — ces paramètres n'existent pas dans le code (vérifié dans `AmbientController.kt`, `AmbientGlowOverlay.kt`, `AmbientColors.kt`, `PlayerPreferences.kt`) | — |

## 6. Filtres vidéo (luminosité / couleurs)

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Luminosité / Saturation / Gamma / Contraste / Teinte (`filter_brightness`, `filter_saturation`, `filter_gamma`, `filter_contrast`, `filter_hue`) | entiers −100…+100 | 0 |
| Netteté (`filter_sharpness`) | entier −10…+10  (propriété player `sharpen`) ; −5…+5  | 0 |
| Presets intégrés (12, `FilterPreset`) | None (0,0,0,0,0,0) ; Vivid (lum 5, sat 25, con 15) ; Warm Tone (5,10,5,5,15) ; Cool Tone (0,5,10,0,−15) ; Soft Pastel (10,−15,−10,5) ; Cinematic (−5,−10,20,−5,5) ; Dramatic (−10,15,30,−10) ; Night Mode (−20,−5,5,−10) ; Nostalgic (5,−20,10,0,20) ; Ghibli Style (8,15,−5,5,5) ; Neon Pop (5,40,20) ; Deep Black (−15,5,25,−15) — ordre (luminosité, saturation, contraste, gamma, teinte), netteté 0 partout | None |
| Presets personnalisés (`filter_custom_presets`)  | nom (max 24 caractères, unicité insensible à la casse) + les 6 valeurs ci-dessus, stockés en JSON | liste vide |

## 7. Post-traitement et FX

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Post-traitement (`pp_enabled`) | on/off | false |
| Preset (`pp_preset`, 14) | None, Natural, Vivid, Anime, Clean, CelShaded, Cartoon, Cinematic, Dreamy, Retro, Bloom, Scanlines, WhiteBalance, Film | None |
| Chaînes par preset | Natural : NaturalColors ; Vivid : NaturalColors+Levels ; Anime : Denoise+Sharpen ; Clean : Denoise+Deband+Sharpen ; CelShaded : CelShading ; Cartoon : CartoonSoft ; Cinematic : Bloom+FilmicCurve+SplitToning+FilmGrain+Vignette ; Dreamy : Blur+Bloom ; Retro : ChromaticAberration+CRT+Vignette ; Bloom : Bloom ; Scanlines : Scanlines ; WhiteBalance : WhiteBalance ; Film : (FilmGrain et associés) | — |
| Effets et sous-paramètres (défauts) | NaturalColors : luma 1.2, chroma 1.2 ; Levels : noir entrée 0.0, blanc entrée 1.0, gamma 1.0, noir sortie 0.0, blanc sortie 1.0 ; Sharpen : quantité 0.6 ; Bloom : rayon 1.0, quantité 0.6 ; ColorGrade : saturation 1.0, luminosité 1.0, contraste 1.0, gamma 1.0 ; Denoise : force 0.1, rayon 1.0, courbe 1.0 ; CelShading : bandes 4.0, contraste de bande 0.5, bord de bande 0.15, détail 0.6, force contour 0.8, seuil contour 0.18, saturation 1.25 ; FilmicCurve : exposition 1.0, toe 1.2, shoulder 1.2, quantité 0.7 ; Blur : rayon 4.0, force 1.0, taille de focus 0.0, douceur de focus 0.4 ; Cartoon : force des bords 0.5, niveaux 4.0 ; CartoonSoft : bords 0.45, protection ombres 0.8, niveaux 6.0, lissage 0.75, saturation 1.15 ; ChromaticAberration : force 1.5, atténuation 2.0 ; Deband (post-traitement) : seuil 0.012, rayon 8.0, grain 0.004 ; FilmGrain : intensité 0.03, taille 1.0, coloré 0.0 ; LensDistortion : distorsion 0.1, zoom 1.0 ; MotionBlur : longueur 5.0, zoom 1.0, panoramique 0.0, angle 0.0, rotation 0.0 ; Reflections : horizon 0.55, quantité 0.35, atténuation 1.2, perspective 1.0, ondulation 0.0, vitesse d'ondulation 1.0 ; Scanlines : densité 340.0, intensité 0.5, teinte 1.0 ; SplitToning : teinte ombres 210.0, force ombres 0.0, teinte hautes lumières 45.0, force hautes lumières 0.0, balance 0.0 ; Vignette : force 0.6, aspect 1.0 ; WhiteBalance : température 0.0, teinte 0.0 ; CRT : densité 272.0, vitesse de défilement 1.0, saignement 1.0 | — |
| Bouton lecteur | POST_PROCESSING (ajoutable aux contrôles) | — |


| Nom | Valeurs / options | Défaut |
|---|---|---|
| Sharpen (`sharpen`) | `unsharp=5:5:0.8:3:3:0.4` | désactivé |
| Clarity (`clarity`) | `unsharp=7:7:0.4:7:7:0.0` | désactivé |
| Denoise (`denoise`) | `hqdn3d=3:3:6:6` | désactivé |
| Pop (`pop`) | `eq=contrast=1.06:saturation=1.10` | désactivé |
| Bouton lecteur | FX (ajoutable aux contrôles) | — |

## 8. Sous-titres

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Langues préférées (`sub_preferred_languages`) | texte libre, codes séparés par virgules (ex. `en,fr`), régional (2–3 lettres) ; vide = défaut vidéo | vide |
| Désactiver les sous-titres par défaut (`sub_disable_by_default`)  | on/off | Non |
| Chargement auto des sous-titres correspondants (`sub_autoload_enabled`) | on/off | true |
| Activer auto les sous-titres (`sub_auto_enable`)  | on/off | true |
| Dossier de sauvegarde des sous-titres téléchargés (`sub_save_folder`) | sélecteur ; action Effacer les sous-titres téléchargés  | vide |
| Dossier de polices (`sub_fonts_folder`) | sélecteur (copie, recharge) ; boutons Recharger les polices, Effacer le dossier de polices  ; polices synchronisées vers le stockage interne, extensions .ttf/.otf/.ttc/.woff/.woff2  | vide |
| Police (`sub_font`) | sans-serif (défaut) + polices Google téléchargées + polices personnalisées importées  ; import TTF/OTF avec validation et détection de doublons, un import unique s'applique immédiatement  | vide (= défaut) |
| Taille de police (`sub_font_size`) | int | 55 |
| Échelle primaire (`sub_scale`) / secondaire (`secondary_sub_scale`) | float ; secondaire : −1 = suit la piste principale  | 1.0 / 1.0  ; 1.0 / −1  |
| Taille de bordure (`sub_border_size`) | int | 3 |
| Gras (`sub_bold`) / Italique (`sub_italic`) | on/off | false |
| Justification (`sub_justify`) | Auto, Left, Center, Right | Auto |
| Position verticale primaire (`sub_pos`) / secondaire (`secondary_sub_pos`) | int (% de la hauteur) ; secondaire : −1 = évitement automatique du chevauchement  | 100 / 10  ; 100 / −1  |
| Décalage vertical (`sub_offset_y` / `secondary_sub_offset_y`, player)  | int (% hauteur, déplace toute la piste rendue, sous-titres image inclus) | 0 |
| Pincer pour zoomer le sous-titre secondaire (`secondary_sub_pinch_zoom`)  | on/off | false |
| Couleur du texte (`sub_color_text`) | blanc | blanc |
| Couleur de bordure (`sub_color_border`) | noir | noir |
| Style de bordure (`sub_border_style`) | OutlineAndShadow  ; OutlineAndShadow / OpaqueBox  | OutlineAndShadow |
| Décalage de l'ombre (`sub_shadow_offset`) / couleur de l'ombre (`sub_color_shadow`) | int / noir | 0 / noir |
| Couleur de fond (`sub_color_bg`) / rayon des coins du fond (`sub_back_radius`)  | transparent / int | transparent / 0 |
| Fusionner avec la vidéo (`sub_blend_with_video`)  | on/off | false |
| Sous-titres image (PGS, VobSub, DVB) — luminosité (`image_subs_brightness`)  | float | 1.0 |
| Sous-titres image — recoloration (`image_subs_override`) + couleur (`image_subs_color`)  | on/off + blanc | false / blanc |
| Remplacer les sous-titres ASS (`sub_override_ass`, = `sub-ass-override`) | on/off — aussi pour le secondaire | false |
| Forcer le sens de lecture (`sub_force_ltr`) | on/off | false |
| Échelle selon la fenêtre (`sub_scale_by_window`) | on/off | Oui  / oui  / non vérifié  |
| Encodage (`sub_encoding`)  | texte (`auto` par défaut) | `auto` |
| Délai par défaut (`sub_default_delay`) | int (ms) | 0 |
| Délai secondaire (`sub_secondary_default_delay`)  | ms ; MIN_VALUE = suit le principal | MIN_VALUE |
| Vitesse par défaut des sous-titres (`sub_default_speed`) | float | 1.0 |
| Vitesse secondaire (`sub_secondary_default_speed`)  | float ; −1 = suit le principal | −1 |
| Dossier du sélecteur (`sub_picker_path`)  | chemin | vide |
| Dossier du sélecteur de police (`sub_font_picker_path`)  | chemin | vide |
| Dossier de sous-titres personnalisé (`sub_custom_folder`)  | chemin | vide |
| Ouvrir le sélecteur à l'emplacement de la vidéo (`sub_open_at_video_location`)  | on/off | Non |
| Échelle par fenêtre, délai, vitesse, « voix entendue / texte vu »  | libellés de panneau lecteur | — |
| Sous-titres secondaires | primaire + secondaire avec auto-offset anti-chevauchement, modes ASS override Smart force/scale  ; désactivation explicite : possibilité de couper les sous-titres directement sans parcourir toutes les pistes  | — |
| Génération de sous-titres par la parole (Whisper) | expérimental, fournisseurs cloud ou hors-ligne  ; STT temps réel, voir §22  | — |
| TMDB | recherche média + saisons/épisodes pour sous-titres  | — |

### 8.1 Recherche de sous-titres en ligne

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Recherche en ligne — mode (`online_subtitle_search_mode`) | HYBRID, WYZIE, SUBHUB (alias `PLAYERRX_SUBTITLE_HUB`)  ; Wyzie, SubtitleHub, Hybrid (fusion des deux)  | HYBRID / Hybrid |
| SubtitleHub — sources (`subtitle_hub_sources`)  | choix multiples + « Toutes » : BetaSeries, Jimaku, SubDL, SubSource, Subs.ro, SubX  ; all (toutes sans clé), SubtitleCat, MovieSubtitles.org, MovieSubtitlesRT, My Subs, TVSubtitles, BetaSeries, Jimaku, SubDL.com, SubSource.net, Subs.ro, SubX  | {all} |
| Clés API stockées | `betaseries_api_key`, `jimaku_api_key`, `subdl_api_key`, `subsource_api_key`, `subs_ro_api_key`, `subx_api_key`, `wyzie_api_key` | vides |
| Langues de recherche (`subdl_languages`) | choix multiples + « Toutes les langues » | {en} |
| Wyzie — sources (`wyzie_sources`) | {all} par défaut ; groupes Gratuites / Payantes (payantes verrouillées sans clé)  ; Toutes, SubDL, Subf2m, OpenSubtitles, Podnapisi, Gestdown, AnimeTosho  | {all} |
| Wyzie — formats (`wyzie_formats`) / encodages (`wyzie_encodings`) | {srt, ass} / {utf-8}  ; SRT, ASS, SSA, VTT, SUB / ~60 encodages (ISO-8859-x, Cp125x, MS936/GB18030/GBK, Shift_JIS, EUC-JP/KR/CN, Big5, etc.)  | srt, ass / utf-8 |
| Wyzie — malentendants (`wyzie_hi`) | on/off | false |
| Wyzie — sous-titres IA (`wyzie_ai_subtitles`)  | all, human only, ai only | all |
| Clé API Wyzie (`wyzie_api_key`)  | texte — requise pour la recherche (à obtenir sur `sub.wyzie.io/redeem`) | vide |
| Clé API SubDL (`subdl_api_key`)  | texte (clé personnelle) | vide |
| Recherche « plus intelligente »  | Meilleure précision pour séries et films ; erreurs explicites (clé manquante/invalide, limite de débit, erreur réseau, aucun résultat) ; le champ clé API est en haut de la section Recherche de sous-titres | — |
| SubtitleHub  | Absent (vérifié) — sources en ligne : Wyzie (agrégateur) et SubDL uniquement | — |

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Traduction des sous-titres (globale, `ai_subtitle_translation_enabled_v2`) | oui / non | non |
| Traduction dans le lecteur (`ai_player_subtitle_translation_enabled`) | oui / non (opt-in séparé ; ne s'active jamais automatiquement) | non |
| Fournisseur de traduction intégrée (`ai_embedded_subtitle_translation_provider`) | Google Translate (gratuit), Google Cloud, DeepL, Gemini, OpenAI-compatible | Google Translate |
| Endpoint de traduction intégrée | URL | ` |
| Clé API traduction intégrée | — | « » |
| Modèle de traduction intégrée | — (vide = défaut du fournisseur) | « » |
| Langue cible des sous-titres intégrés (`ai_embedded_subtitle_target_language`) | code de langue | « » |
| Langues de traduction auto (`ai_auto_translate_languages`) | codes séparés par des virgules (ex. en,es,fr) | « » |
| Prompt personnalisé de traduction (`ai_custom_subtitle_translation_prompt`) | texte | « » |
| Prompt personnalisé de formatage (`ai_custom_subtitle_format_prompt`) | texte | « » |
| Formatage des sous-titres par IA (`ai_subtitle_format_enabled`) | oui / non | oui |
| Repli de police automatique pour la traduction (`ai_automatic_subtitle_font_fallback`) | oui / non | oui |
| Génération de sous-titres en temps réel / STT (`ai_realtime_subs_enabled`) | oui / non | oui |
| Génération de sous-titres (format de sortie, `ai_subtitle_generation_output_format`) | srt… | srt |
| Fournisseur STT (`ai_stt_provider`) | OpenCode, Groq, OpenAI, Anthropic, OpenRouter, Together | Groq |
| Modèle STT / langue STT | — | « » |

## 9. Audio (réglages vidéo inclus)

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Langues audio préférées (`audio_preferred_languages`) | texte libre, codes séparés par virgules, minuscules ; vide = défaut vidéo | vide |
| Délai audio par défaut (`audio_delay_default`) | ms (entier) | 0 |
| Correction de hauteur (`audio_pitch_correction`) | on/off | true |
| Normalisation du volume (`audio_volume_normalization`) | on/off (player `af`) | false |
| Audio spatial (`audio_spatial_audio`)  | on/off (player `af`) | false |
| Compression de plage dynamique / DRC (`audio_drc_enabled`)  | on/off (player `af`) | false |
| Ignorer le focus audio (`ignore_audio_focus`)  | on/off | false |
| Canaux audio (`audio_channels`) | AutoSafe, Auto, Mono, Stereo, ReverseStereo | AutoSafe |
| Plafond du boost de volume (`audio_volume_boost_cap`) | curseur 0–200 (0 = désactivé ; player `volume-max`)  ; %  ; entier  | 30 |
| Sortie audio (`audio_output`)  | Auto, AudioTrack (`audiotrack`), AAudio (`aaudio`, faible latence), OpenSL ES (`opensles`) | Auto |
| Sortie audio (sélecteur)  | Haut-parleur, Bluetooth, filaire, USB (une icône par appareil, routes silencieuses masquées) | — |
| Passthrough surround (`audio_passthrough`)  | Off, Dolby Digital (`ac3,eac3`), Dolby Digital + DTS (`ac3,eac3,dts`), Tout (`ac3,eac3,dts,dts-hd,truehd` — incl. TrueHD / DTS-HD) ; force AudioTrack | Off |
| Passthrough audio  | Absent (vérifié) | — |
| Passthrough audio (SPDIF/HDMI)  | Non vérifié — aucun réglage nommé trouvé dans strings.xml ni dans les préférences audio | — |
| Dossier du sélecteur audio (`audio_picker_path`)  | chemin | vide |
| Ouvrir le sélecteur à l'emplacement de la vidéo (`audio_open_at_video_location`)  | on/off | Oui |
| Qualité vidéo en ligne (HLS)  | démarrage sur le rendu de plus haute qualité ; changement de rendu depuis Video Quality, y compris live ; `hls-bitrate` dans player.conf prioritaire | — |
| Badge LIVE (streams live)  | affiché dans la seekbar | — |
| Proxy HLS (`enable_hls_proxy`)  | oui / non | oui |

### 9.1 Égaliseur 7 bandes + AutoEq

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Égaliseur (`audio_equalizer_enabled`)  | on/off | false |
| Égaliseur — mode (`audio_equalizer_mode`) | DYNAMIC, MANUAL | DYNAMIC |
| Égaliseur — bandes (`audio_equalizer_bands`)  | 7 bandes, gains −12…+12 dB (défaut 0), sérialisées en CSV | 0 partout |
| Égaliseur — bandes  | 7 bandes : 31 Hz, 62 Hz, 125 Hz, 250 Hz, 500 Hz, 1 kHz, 4 kHz ; plage ±15 dB ; gains persistés entre sessions | 0,0,0,0,0,0,0 |
| Égaliseur — pad Tone (`audio_equalizer_tone_x`, `audio_equalizer_tone_y`)  | Warm / Forward / Bright, Tilt, Contour | 0, 0 |
| Égaliseur — Tone pad dynamique  | Tone X, Tone Y (0 par défaut), Tone Focused (non) ; 4 pas × 3 dB ; réglages persistés | — |
| Égaliseur — largeur de bande (`audio_equalizer_focused`)  | Broad, Focused | Broad |
| Égaliseur — boost de volume (`audio_equalizer_volume_boost`)  / (`audio_equalizer_volume_boost_db`)  | — / dB | 0 |
| Égaliseur — presets | Flat, Acoustic, Bass boost, Bass cut, Vocal, Treble boost, Treble cut, Loudness, Spoken word, Electronic, Rock, Hip hop, Jazz, Classical, Small speakers, Late night, Custom | Flat  |
| Gains des presets (dB, dans l'ordre des 7 bandes)  | Flat (0,0,0,0,0,0,0) ; Acoustic (3,2,1,2,1,2,2) ; Bass Boost (8,6,4,2,0,0,0) ; Bass Cut (−8,−6,−4,0,0,0,0) ; Vocal (−4,−2,1,4,4,2,0) ; Treble Boost (0,0,0,0,2,4,6) ; Treble Cut (0,0,0,0,−2,−4,−6) ; Loudness (7,4,0,−2,0,4,7) ; Spoken Word (−6,−3,2,4,3,0,−2) ; Electronic (6,4,1,0,2,4,5) ; Rock (5,3,−1,−3,1,4,5) ; Hip Hop (7,5,1,−1,1,2,3) ; Jazz (4,2,0,1,2,3,4) ; Classical (4,3,2,0,2,3,4) ; Small Speakers (6,4,2,0,−1,−2,−2) ; Late Night (4,2,1,0,−1,−2,−3) ; Custom (0,0,0,0,0,0,0) | — |
| Bouton lecteur EQUALIZER  | ajoutable aux contrôles | — |
| AutoEq — profil casque (`audio_autoeq_profile`)  | recherche de casque, preset mesuré (« Preamp X.X dB, N filters ») | vide |
| AutoEq — activé (`audio_autoeq_enabled`)  | on/off | true |
| AutoEq — cible Harman (`audio_eq_target_in_ear`)  | In-ear 2019, Over-ear 2018 | Over-ear (false) |
| AutoEq  | Non vérifié — aucun réglage nommé AutoEq trouvé ; l'égaliseur propose des presets nommés et un mode dynamique (tone pad) | — |
| Égaliseur  | Absent (vérifié) — aucune occurrence dans le code ; AutoEq absent aussi | — |
| Paroles — récupération auto en ligne (`lyrics_auto_fetch_online`)  | on/off | true |
| Paroles — traduction auto (`lyrics_auto_translate`, hors Play Store)  | on/off | false  / non  |
| Paroles — langue cible (`lyrics_target_language`) | liste des langues / code | en |
| Paroles — affichage traduction (`lyrics_translation_display_mode`) | DualLine, Replace | DualLine |
| Paroles flottantes (`floating_lyrics_enabled`)  | on/off — nécessite « Display over other apps » ; ancrées à droite (`floating_lyrics_dock_end`, défaut true), position verticale (`floating_lyrics_y`, défaut 350) | false |
| Artwork haute qualité (`high_quality_artwork`)  | on/off — cover Apple Music jusqu'à 3000 px, puis TIDAL, même avec art embarqué ; mise en cache | true |
| Visualiseur audio (`show_audio_visualizer`)  | oui / non | non |
| Style de visualiseur (`audio_visualizer_style`)  | Blob, Galaxy, Cuboid, Particle | Blob |
| Mode veille audio (`audio_standby_mode`)  | oui / non | non |
| Délai de veille (`audio_standby_delay_seconds`)  | secondes | 5 |

## 10. Lecteur — lecture et comportement

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Orientation (`player_orientation`) | Free, Video, Portrait, Reverse Portrait, Sensor Portrait, Landscape, Reverse Landscape, Sensor Landscape ; + Intelligente  | Video |
| Reprise de lecture (`resume_playback_mode`) | Always resume, Ask every time, Never, Only for longer videos  ; Toujours reprendre, Demander, Toujours recommencer  | Always  / Toujours reprendre  |
| Reprise auto quand « Demander » (`auto_resume_on_ask`)  | on/off | Oui |
| Durée minimale de reprise (`resume_minimum_video_duration_seconds`)  | curseur 0–3600 s (visible si « Only for longer videos ») | 100 s |
| Sauvegarder la position en quittant (`save_position`) | on/off | true |
| Seuil « vu » (`watched_threshold`) | curseur 0–100 % ; 0 = jamais marqué vu automatiquement  ; pourcentage 1–100  | 95 % |
| Fermer après la fin de la vidéo (`close_after_eof`) | on/off | true |
| Lecture en arrière-plan vidéo (`automatic_background_playback`) | on/off — continue après Accueil, changement d'app, écran éteint | false |
| Lecture en arrière-plan (`background_playback_mode`)  | Toujours, Audio seulement, Vidéo seulement, Jamais | Audio seulement |
| Arrière-plan aussi avec Retour (`video_background_on_back`)  | on/off | true |
| PiP automatique à la navigation (`auto_pip_on_navigation`) | on/off | false |
| PiP avec Retour (`auto_pip_on_back`)  | on/off | true |
| PiP sur Accueil uniquement (`pip_on_home`)  | on/off (Home → PiP, Back ferme le lecteur) | Non |
| PiP uniquement sur geste Accueil (`auto_pip_home_gesture_only`)  | on/off | non |
| Mini-lecteur vidéo (`enable_video_mini_player`, dépend de la lecture en arrière-plan)  | on/off | non |
| Lire directement dans le mini-lecteur (`play_in_mini_player_directly`)  | on/off (lecture « headless » dans la barre inférieure, sans ouvrir le lecteur plein écran) | Non |
| Lecture automatique vidéo suivante (`autoplay_next_video`) | on/off | true |
| Lecture automatique audio suivant (`autoplay_next_audio`)  | on/off | true |
| Lecture auto à l'ouverture (`autoplay_on_open`)  | on/off | Oui |
| Afficher les contrôles à la lecture (`show_controls_on_play`)  | on/off | Non |
| Mode playlist (`playlist_mode`) | on/off | true |
| Vue playlist (`playlist_view_mode_list`) | Liste / Grille | Liste |
| Garder l'écran allumé en pause (`keep_screen_on_when_paused`) | on/off | false |
| Reprise auto après déverrouillage (`autoplay_after_screen_unlock`)  | on/off | false |
| Projection sur écran externe (`external_display_projection`)  | on/off | false |
| Mémoriser la luminosité (`remember_brightness`) | on/off | false |
| Luminosité par défaut (`default_brightness`) | float, −1 = non définie | −1 |
| Afficher MediaInfo dans le sélecteur (`enable_mediainfo_intent`)  | on/off | true |
| Liens de flux web (`enable_web_stream_link_intents`)  | on/off | true |
| Ouvrir les M3U radio dans la musique (`open_radio_m3u_in_music`)  | on/off | oui |
| Vitesse par défaut (`default_speed`) | float | 1.0× |
| Presets de vitesse (`default_speed_presets`) | 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 3.5, 4.0 ; + 5.0, 6.0, 7.0, 8.0  | — |
| Préréglages de cycle de vitesse (`speed_cycle_presets`)  | ensemble modifiable | 1.0, 1.25, 1.5, 1.75, 2.0 |
| Maintenir pour vitesse multiple (`hold_for_multiple_speed`) | 0 (= désactivé), 0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4× | 2× |
| Mémorisation de la vitesse au maintien (`long_press_speed_memory_mode`)  | Réinitialiser, Globale, Par vidéo | Réinitialiser |
| Mode répétition (`repeat_mode`) | OFF, Repeat All, Repeat One  ; Off / One / All (valeurs exactes non vérifiées)  | OFF |
| Lecture aléatoire (`shuffle_enabled`) | on/off | false |
| Volume affiché en % (`display_volume_as_percentage`) | on/off | true |
| Inverser volume/luminosité (`display_volume_on_right`) | on/off | false |
| Durée double-tap (`double_tap_to_seek_duration`) | presets 3, 5, 10, 15, 20, 25, 30 s + Personnalisé (1–120 s)  ; secondes (entier)  | 10 s |
| Durée de seek TV / D-pad (`tv_seek_duration`)  | presets 3, 5, 10, 15, 20, 25, 30 s + Personnalisé (1–120 s) | 10 s |
| Afficher les ovales de double-tap (`show_double_tap_ovals`) | on/off | true |
| Afficher le temps pendant le seek (`show_seek_time_while_seeking`) | on/off | true |
| Afficher la plage mise en mémoire tampon (`show_buffered_range`)  | on/off | true |
| Afficher les indicateurs de chapitres (`show_chapter_indicators`)  | on/off | true |
| Seeking précis (`use_precise_seeking`) | on/off ; désactivé si `hr-seek` imposé par player.conf  | false |
| Durée de saut personnalisée (`custom_skip_duration`) | curseur 5–180 s (bouton Custom Skip)  ; secondes  | 90 s |
| Inverser la durée affichée (`invert_duration`) | on/off | false |
| Temps restant selon la vitesse (`speed_adjusted_remaining_time`)  | on/off (à 2x, une vidéo de 2 min affiche 1 min restante) | Non |
| Tiroir des contrôles (`show_controls_drawer`)  | on/off | true |
| Barre d'état système / Barre de navigation système (`show_system_status_bar`, `show_system_navigation_bar`) | on/off | false |
| Fenêtre zone sûre (`safe_area_window`)  | on/off | false |
| Réduire les animations (`reduce_motion`) | on/off | false  / Oui  / oui  |
| Cercle de chargement (`show_loading_circle`) | on/off | true |
| Gestes autorisés dans les panneaux (`allow_gestures_in_panels`) | on/off | false |
| Délai de disparition des contrôles (`player_time_to_disappear`) | téléphone : 500–5000 ms par pas de 500 + Personnalisé (100–1 000 000 000 000 ms) ; TV : 4000, 4500, 5000, 7500, 10000 ms (min 4000)  ; millisecondes (entier)  | 4000 ms |
| Format de l'horloge (`player_clock_format`)  | System, 12 hour, 24 hour | System |
| Animation des contrôles (`controls_anim_style`) | Default, Cinematic Scale, Fluid Expand, Gentle Bounce, Minimal Fade, None  ; Default, Elastic Bounce, Cinematic Scale, Slide Up, Minimal Fade (5 styles, README)  | Default |
| Animation d'ouverture vidéo (`video_open_animation`) | Default, Fade from Black, Zoom Burst, Slide Up, Cinema Bars, None  | Default |
| Style de navigation (`app_nav_style`) | Fluid (Default), Depth, Fade through, Soft fade, None (désactive aussi les animations d'onglets)  | Default |
| Style de mouvement de navigation (`navigation_motion_style`)  | Expressive Parallax, Depth Zoom (SharedZ), Classic Slide | Expressive Parallax |
| Vitesse d'animation (`animation_speed`) | 0.25–2.5× (Très rapide <0.6, Rapide <0.9, Normale <1.1, Lente <1.6, Très lente)  ; multiplicateur (0,5 = moitié, 2,0 = double)  | 1.0 |
| Overlays suivent le zoom vidéo (`overlays_follow_video_zoom`)  | on/off — sous-titres + OSD statistiques suivent le zoom | false |
| Zoom vidéo par défaut (`default_video_zoom`) | float | 0 |
| Pan & zoom activé (`pan_and_zoom_enabled`) | on/off | false |
| Zoom avancé (`advanced_zoom_enabled`)  | on/off (échelle X/Y indépendantes) | Non |
| Échelle X / Y par défaut (`default_video_scale_x`, `default_video_scale_y`)  | float | 1,0 |
| Décalage horizontal / vertical par défaut (`default_video_pan_x`, `default_video_pan_y`)  | float | 0 |
| Toasts de l'app (`show_app_toasts`)  | on/off | true |
| Overlays / pastilles  (tous on/off, défaut true sauf indiqué) | Volume, Luminosité, Vitesse maintenue, Ratio d'aspect, Niveau de zoom, Répétition/aléatoire, Retour d'action (boutons personnalisés, ambiance, glisser de sous-titre, scripts Lua), Indicateur de reprise (avec Recommencer), Statut fournisseur/réseau (défaut **false**) | true |
| Overlays (pastilles)  | Pastille volume (`show_volume_gesture_overlay`), luminosité (`show_brightness_gesture_overlay`), vitesse maintenue (`show_hold_speed_overlay`), ratio (`show_aspect_ratio_overlay`), niveau de zoom (`show_zoom_level_overlay`), repeat/shuffle (`show_repeat_shuffle_overlay`), retour d'action (`show_action_feedback_overlay`), statut fournisseur/réseau (`show_provider_status_overlay`, défaut non), ovales de double-tap, temps de seek pendant le seek | oui (sauf statut fournisseur/réseau : non) |
| Aspect (`last_video_aspect`) | Fit Screen, Stretch, Crop (+ ratios personnalisés) | Fit |
| Ratios d'aspect personnalisés (`custom_aspect_ratios`) | ensemble de chaînes | vide |
| Dernier ratio personnalisé (`last_custom_aspect_ratio`) | float, −1 = aucun | −1 |
| Mémoriser le ratio vidéo (`remember_video_aspect`)  | on/off | Non |
| Mémoriser le ratio par vidéo (`remember_video_aspect_per_video`)  | on/off | non |
| Ratio vidéo par défaut (`default_video_aspect`)  | Adapter (Fit), Rogner (Crop), Étirer (Stretch) | Adapter |
| Ratio personnalisé par défaut (`default_custom_aspect_ratio`)  | float ; −1 = aucun | −1,0 |
| Recadrage auto des bandes noires (`auto_crop_black_bars`)  | on/off | non |
| Opacité du dégradé du lecteur (`player_gradient_opacity`)  | float 0–1 | 1,0 |
| Afficher l'overlay de vitesse dynamique (`show_dynamic_speed_overlay`)  | on/off | Oui |
| Afficher l'indicateur de vitesse (`show_speed_indicator_overlay`)  | on/off | Oui |
| Afficher le cercle de recherche par double-tap (`show_circular_double_tap_seek`)  | on/off | Oui |
| Seekbar ondulée (`use_wavy_seekbar`)  | on/off | Oui  / oui  |
| Contrôles sous la seekbar (`bottom_controls_below_seekbar`)  | on/off | Non |
| Position des contrôles de lecture (`playback_controls_position`)  | Centre de l'écran / Barre du bas / Masqués | Centre |
| Afficher la seekbar pendant la recherche (`show_seekbar_when_seeking`)  | on/off | Non |
| Seekbar blanche (`white_seekbar`)  | on/off | Non |
| Chapitres sur la seekbar (`show_seekbar_chapters`)  | on/off (chapitres + signets affichés comme bornes) | Oui |
| Lecture anticipée sur la seekbar (`show_seekbar_read_ahead`)  | on/off | Oui |
| Masquer le texte OSD (`hide_osd_text_v2`)  | on/off | Non |
| Dernier onglet de la feuille « Plus » (`last_more_sheet_tab`)  | entier (onglet mémorisé) | 0 |
| Désactiver les boutons multimédias externes (`disable_media_buttons`)  | on/off | Non |
| Statistiques — page par défaut (`enabled_stats_page`) | entier (0 = off ; pages 1–7 ; page 7 : heure, réseau, batterie, thermique, CPU, mémoire, cache, torrent)  ; 0 Désactivé ; 1 Vue d'ensemble (CPU/GPU, sync A/V, frames perdues, horloge) ; 2 Timing des frames (décodage/rendu, scaler) ; 3 Cache (tampon, cache démultiplexeur, plages seekables) ; 4 Raccourcis clavier ; 5 Liste des pistes ; 6 (README) Moniteur système live : FPS, frames perdues, codecs, sparkline réseau, batterie  | 0 |
| MediaScope — résolution d'analyse (`media_scope_analysis_resolution`)  | int | 360 |
| MediaScope — fréquence d'images (`media_scope_frame_rate`)  | int | 5 |
| Minuteur vidéo | aucun minuteur vidéo dans le code  (seul un minuteur musique/audiobook existe) ; minuteur d'arrêt (Sleep Timer)  : presets 15, 30, 45, 60, 90, 120 min ; curseur personnalisé 5–180 min (pas de 5 min) ; minuteur de sommeil  : presets 15/30/45/60 min (README) ; sélecteur de durée | — |

### 10.1 Marqueurs de saut intro / outro (IntroDB)

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Marqueurs de saut intro/outro (`enable_introdb`)  | on/off | true |
| Fournisseur de segments (`intro_segment_provider`)  | IntroDB, TIDB (TheIntroDB v3), AniSkip (Anime v2), Anime Skip, Hybrid (All Providers), SkipDB  ; IntroDB, TIDB (The IntroDB), AniSkip (Anime), Anime Skip, Hybrid (le plus rapide)  | Hybrid |
| Détecter intro/outro depuis les chapitres (`detect_intro_outro_from_chapters`) | on/off | true |
| Mots-clés d'intro/outro personnalisés (`custom_intro_keywords_enabled` + texte, `custom_outro_keywords_enabled` + texte) | on/off + texte libre (ex. « Intro, Opening, OP » / « Outro, Ending, ED ») | off / vide |
| Saut automatique de l'intro / de l'outro (`auto_skip_intro`, `auto_skip_outro`) | on/off | false |
| Saut en un tap  | Segments intro, outro, récap, crédits, aperçu | — |
| Saut de segments intro/outro  | Absent (chapitres et signets manuels uniquement ; pas de détection de segments) | — |

### 10.2 Chapitres, signets, clips, Frame Review

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Chapitres & signets (feuille Chapitres)  | Chapitres intégrés + signets manuels fusionnés sur une seule chronologie ; toucher = sauter ; double-tap saut atterrit aussi sur les signets ; signet = position (ms) + titre + date de création | — |
| Double-tap sur chapitre pour sauter (`double_tap_chapter_to_skip`)  | on/off | Non |
| Navigation par image (Frame Review)  | Image précédente/suivante (`frame-back-step` / `frame-step`), affichage image actuelle / totale, capture d'écran | — |
| Navigation image par image (Frame Review)  | Bouton FRAME_NAVIGATION ; avance/recul image par image avec affichage du numéro d'image | — |
| Bouton FRAME_NAVIGATION  | ajoutable à la disposition des contrôles | — |
| Export de clip (ClipExport)  | Intervalle A–B avec précision ms ; Fast (Lossless Copy, copie de flux, démarre à la keyframe la plus proche) ; Exact Frame (Transcode, précis à l'image) | — |
| Clips  | Créer un clip, rogner et créer un clip, sauvegarder, effacer, export avec progression % | — |
| Bouton CLIP  | ajoutable à la disposition des contrôles | — |
| Boucle A–B | Points A et B, bouton dédié ; boucle avec marqueurs visuels sur la seekbar  | — |
| Compresseur vidéo (FFmpeg)  | Presets (taille cible en Mo, résolution cible, fps cible, ratio de taille 0–1), presets personnalisés, compression par lot, total d'espace économisé affiché | — |
| Miroir / retournement vertical  | Boutons MIRROR, VERTICAL_FLIP | — |
| Saut personnalisé  | Bouton CUSTOM_SKIP (90 s par défaut) | — |

## 11. Gestes

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Retour haptique (`haptic_feedback_enabled`)  | on/off | true |
| Balayages page principale (`main_page_swipes_enabled`) / onglets imbriqués (`nested_tab_swipes_enabled`)  | on/off | true |
| Confirmer Retour pour quitter (`confirm_back_to_exit`)  | on/off | false |
| Geste luminosité (`gestures_brightness`) / geste volume (`volume_brightness`) | on/off | true |
| Pincer pour zoomer (`pinch_to_zoom_gesture`) | on/off | true |
| Glisser horizontal pour seek (`horizontal_swipe_to_seek`) | on/off | true |
| Afficher la seekbar pendant le seek horizontal (`show_seekbar_during_horizontal_seeking`)  | on/off | false |
| Sensibilité du glisser horizontal (`horizontal_swipe_sensitivity`) | curseur 0.020–0.100 ; Faible (<30), Moyen (<55), Élevé  ; float  | 0.05 |
| Pincer pour zoomer les sous-titres (`pinch_to_zoom_subtitles`) | on/off | true |
| Glisser les sous-titres → dialogue de seek (`swipe_subtitles_to_seek_dialog`)  | on/off | true |
| Glisser vers sous-titre suivant/précédent (`swipe_to_subtitle_seek`)  | on/off | Oui |
| Déplacer le sous-titre en glissant (`move_subtitle_by_dragging`)  | on/off | Oui |
| Pincer pour redimensionner le sous-titre (`pinch_to_resize_subtitle`)  | on/off | Oui |
| Inverser la direction du glisser sous-titres (`swipe_subtitles_invert_direction`)  | on/off | false |
| Glisser vers le haut au centre (`enable_center_swipe_up_gesture`)  | on/off | true |
| Geste vertical au centre = position des sous-titres (`center_vertical_subtitle_position_gesture`)  | on/off | true |
| Exiger le double-tap pour chaque seek (`require_double_tap_for_every_seek`)  | on/off | false |
| Largeur des zones de double-tap (`double_tap_seek_area_width`) | 20, 25, 30, 35, 40, 45 %  ; pourcentage (entier)  | 35 % |
| Actions par zone (gauche / centre / droite)  | None, PlayPause, Seek, Custom (Custom = codes Lua `DoubleTapLeft` / `DoubleTapCenter` / `DoubleTapRight` ; centre : seulement None, PlayPause, Custom) | gauche Seek, centre PlayPause, droite Seek |
| Geste simple gauche / centre / droite  (`left_double_tap_gesture`, `center_drag_gesture`, `right_drag_gesture`) | Aucun, Rechercher, Rechercher sous-titre, Lecture/Pause, Personnalisé, Précédent, Suivant | gauche Rechercher, centre Lecture/Pause, droite Rechercher |
| Geste double-tap gauche / glisser centre / glisser droit  (`left_double_tap_gesture`, `center_drag_gesture`, `right_drag_gesture`) | None, Seek, PlayPause, Custom | gauche Seek, centre PlayPause, droite Seek |
| Tap simple au lieu du double-tap (`use_single_tap_for_left/center/right`)  | on/off | false |
| Tap simple au centre (`use_single_tap_for_center`)  | on/off | Non |
| Tap simple gauche/droite (`use_single_tap_for_left_right`)  | on/off | Non |
| Empêcher le tap sur la seekbar (`prevent_seekbar_tap`)  | on/off | Non |
| Recherche relative (`use_relative_seeking`)  | on/off | Oui |
| Relâcher pour annuler (`enable_release_to_cancel`)  | on/off | Oui |
| Inverser le double-tap (`reverse_double_tap`)  | on/off | Non |
| Contrôles instantanés (`instant_controls_toggle`)  | on/off (off = les contrôles attendent la fenêtre de double-tap ; on = bascule immédiate au lever du doigt, peut clignoter pendant une recherche) | Non |
| Touches multimédia Précédent / Lecture / Suivant (`media_previous_gesture`, `media_play_gesture`, `media_next_gesture`) | None, PlayPause, Seek, Custom (codes Lua `MediaPrevious` / `MediaPlay` / `MediaNext` ; Lecture : seulement None, PlayPause, Custom)  ; Aucun, Rechercher, Rechercher sous-titre, Lecture/Pause, Personnalisé, Précédent, Suivant  ; None, Seek, PlayPause, Custom  | Précédent Seek, Lecture PlayPause, Suivant Seek |
| Balayage listes vidéo — droite (`video_swipe_right`) / gauche (`video_swipe_left`)  | None, ToggleWatched, AddToPlaylist, PlayNext, AddToQueue, Delete, MarkNew, LastPlayed, Finished, ClearHistory | droite ToggleWatched, gauche AddToPlaylist |
| Balayage listes vidéo — largeur de zone par côté  | curseur 1–50 % | 25 % |
| Actions de balayage séparées pour l'audio (`separate_audio_swipe_actions`)  | on/off ; audio : seulement None, AddToPlaylist, PlayNext, AddToQueue, Delete | false (audio droite None, gauche AddToPlaylist) |
| Toucher la miniature pour sélectionner (`tap_thumbnail_to_select`) | on/off | false |
| Gestes personnalisés (Custom)  | Définis dans `input.conf` avec les codes : `MBTN_LEFT_DBL` (double-tap gauche), `MBTN_MID_DBL` (centre), `MBTN_RIGHT_DBL` (droite), `PREV`, `PLAYPAUSE`, `NEXT` | — |
| Multi-tap continu  | Triple/quadruple tap pour continuer à seeker sans lever le doigt (README) | — |
| Glisser sous-titres (long-press centre)  | Déplacer les sous-titres verticalement (README) | — |
| Boost de volume par geste  | Le glisser vertical de volume peut dépasser 100 % jusqu'au plafond de boost (30 %) | — |

## 12. Disposition des contrôles (Player Layout)

### 12.1 Boutons disponibles (union)

BACK_ARROW (fixe), VIDEO_TITLE (fixe), BOOKMARKS_CHAPTERS, PLAYBACK_SPEED, DECODER, HDR_MODE, SCREEN_ROTATION, FRAME_NAVIGATION, VIDEO_ZOOM, PICTURE_IN_PICTURE, CAST, ASPECT_RATIO, LOCK_CONTROLS, VIDEO_QUALITY, AUDIO_TRACK, SUBTITLES, CLIP, MORE_OPTIONS, CURRENT_CHAPTER, REPEAT_MODE, SHUFFLE, MIRROR, VERTICAL_FLIP, AB_LOOP, CUSTOM_SKIP, BACKGROUND_PLAYBACK, AMBIENT_MODE, POST_PROCESSING , TIME_NETWORK , EQUALIZER , SCOPES , PLAYLIST , MOTION_INTERPOLATION (si build compatible) , FRAME_INTERPOLATION , FRAME_INTERPOLATION_FPS , FX , SLEEP_TIMER  (feuille Plus), SWITCH_PLAYER_LAYOUT , NONE (réservé).

- **player** : 35 types.
- **player** : 32 types : BACK_ARROW, VIDEO_TITLE, BOOKMARKS_CHAPTERS, PLAYBACK_SPEED, DECODER, HDR_MODE, SCREEN_ROTATION, FRAME_NAVIGATION, VIDEO_ZOOM, PICTURE_IN_PICTURE, CAST, ASPECT_RATIO, LOCK_CONTROLS, VIDEO_QUALITY, AUDIO_TRACK, SUBTITLES, CLIP, MORE_OPTIONS, CURRENT_CHAPTER, REPEAT_MODE, SHUFFLE, MIRROR, VERTICAL_FLIP, AB_LOOP, CUSTOM_SKIP, BACKGROUND_PLAYBACK, AMBIENT_MODE, TIME_NETWORK, EQUALIZER, FRAME_INTERPOLATION, FRAME_INTERPOLATION_FPS, FX, NONE.
- **player** : Retour, Titre vidéo, Signets/Chapitres, Vitesse, Décodeur, Rotation, Navigation par image, Zoom, PiP, Ratio, Verrouiller, Piste audio, Sous-titres, Plus, Chapitre actuel, Répéter, Aléatoire, Miroir, Retournement vertical, Boucle A-B, Saut personnalisé, Lecture en arrière-plan, Mode Ambiant, Minuteur, Qualité vidéo, Aucun.

### 12.2 Zones et défauts

| Zone | player | player | player |
|---|---|---|---|
| Haut gauche (`top_left_controls`) | BACK_ARROW, VIDEO_TITLE | BACK_ARROW, VIDEO_TITLE | BACK_ARROW, VIDEO_TITLE |
| Haut droite (`top_right_controls`) | CAST, AUDIO_TRACK, SUBTITLES, MORE_OPTIONS | VIDEO_QUALITY, CURRENT_CHAPTER, DECODER, AUDIO_TRACK, SUBTITLES, MORE_OPTIONS | CAST, CURRENT_CHAPTER, DECODER, AUDIO_TRACK, SUBTITLES, MORE_OPTIONS |
| Bas droite (`bottom_right_controls`) | PLAYLIST, ASPECT_RATIO, SWITCH_PLAYER_LAYOUT, CLIP | PICTURE_IN_PICTURE, ASPECT_RATIO | FRAME_NAVIGATION, CLIP, VIDEO_ZOOM, PICTURE_IN_PICTURE, ASPECT_RATIO |
| Bas gauche (`bottom_left_controls`) | LOCK_CONTROLS, PLAYBACK_SPEED | LOCK_CONTROLS, BACKGROUND_PLAYBACK, SCREEN_ROTATION, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, AB_LOOP | BACKGROUND_PLAYBACK, LOCK_CONTROLS, SCREEN_ROTATION, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, AB_LOOP |
| Rangée portrait (`portrait_bottom_controls`) | CAST, SCREEN_ROTATION, SWITCH_PLAYER_LAYOUT, AUDIO_TRACK, SUBTITLES, PLAYBACK_SPEED, BACKGROUND_PLAYBACK, LOCK_CONTROLS, MORE_OPTIONS, CLIP | VIDEO_QUALITY, DECODER, AUDIO_TRACK, SUBTITLES, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, SCREEN_ROTATION, LOCK_CONTROLS, BACKGROUND_PLAYBACK, PICTURE_IN_PICTURE, ASPECT_RATIO | CAST, SCREEN_ROTATION, DECODER, AUDIO_TRACK, SUBTITLES, BOOKMARKS_CHAPTERS, PLAYBACK_SPEED, BACKGROUND_PLAYBACK, REPEAT_MODE, SHUFFLE, VIDEO_ZOOM, FRAME_NAVIGATION, CLIP, ASPECT_RATIO, PICTURE_IN_PICTURE, LOCK_CONTROLS, MORE_OPTIONS |
| Feuille « Plus » (`more_sheet_controls`)  | — | VIDEO_QUALITY, SCREEN_ROTATION, DECODER, AUDIO_TRACK, SUBTITLES, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, VIDEO_ZOOM, FRAME_NAVIGATION, ASPECT_RATIO, PICTURE_IN_PICTURE, LOCK_CONTROLS, SLEEP_TIMER | — |
| « More Sheet »  | — | — | Accès rapide à tous les boutons et contrôles personnalisés (README) |

- Un bouton = une seule zone paysage à la fois ; réorganisation par glisser-déposer (appui long) ; Réinitialiser par défaut ; aperçu en direct .
- Feuille « Plus »  — onglets : Contrôles (boutons configurés dans `more_sheet_controls`), Esthétique (Verre, Mode Ambiant, etc.), Gestes (Pincer pour zoomer, pincer pour redimensionner le sous-titre, etc.), Réglages (réglages rapides du lecteur), Interaction (interrupteurs d'interaction).

### 12.3 Placement, seekbar, HUD

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Placement de la seekbar (`portrait/landscape_seekbar_placement`)  | AboveButtons, BelowButtons (séparé portrait/paysage) | AboveButtons |
| Placement des contrôles de lecture (`portrait/landscape_playback_controls_placement`)  | Center, AboveSeekbar, BelowSeekbar (paysage : BelowSeekbar = « With button row ») | portrait Center, paysage BelowSeekbar |
| Position des contrôles de lecture (`portrait_playback_controls_position`)  | AboveSeekbar, BelowSeekbar | AboveSeekbar |
| Style de seekbar (`seekbar_style`) | Thick, Normal, Standard, Wavy, Slim, Liquid  ; Standard, Wavy (ondulée), Thick (épaisse), Circular (circulaire), Simple  ; Normal, Standard, Wavy, Thick, Slim  | Thick  / Standard  |
| Thème des contrôles (`player_controls_theme`)  | Classic, Glass, Glossy | Classic |
| Masquer le fond des boutons (`hide_player_buttons_background`) | on/off  | non |
| Forcer le fond sombre des boutons (`force_dark_player_buttons_background`)  | on/off | false |
| Afficher le conteneur externe de la seekbar (`show_seekbar_outer_container`)  | on/off | non |
| Opacité du fond des boutons (`player_buttons_background_opacity`)  | curseur 0–100 % par pas de 5 % | 55 % |
| Badges de format média (`show_media_format_badges`)  | on/off — résolution, codec vidéo, bit depth, HDR (HDR10, HDR10+, Dolby Vision), IMAX, 3D, audio (Dolby Atmos, TrueHD, Dolby Digital Plus, DTS:X, DTS-HD MA), canaux, source (Remux, WEB-DL, Blu-ray…) | true |
| Coloriser les badges (`colorize_media_format_badges`)  | on/off — couleurs de marque vs symboles couleur thème + logos gris | true |
| Badges médias (`show_media_badges`)  | on/off | oui |
| Style de badges vidéo (`video_badge_style`)  | `text` (badges intégrés) ; packs de badges par marqueurs / packs distants | `text` |
| HUD persistant dans la vidéo (`persistent_status_enabled`)  | on/off | false |
| HUD — ligne de progression (`persistent_status_progress_line`)  | on/off | false |
| HUD — position (`persistent_status_position`)  | Top, Bottom | Top |
| HUD — emplacements (`PersistentStatusSlot`)  | None, PlaybackProgress, CurrentTime, BatteryStatus — gauche défaut CurrentTime, centre BatteryStatus, droite PlaybackProgress (TV : pas de BatteryStatus) | — |
| HUD — préférer l'heure de fin / afficher la vitesse / micro-batterie  | on/off | true / true / true |
| Verrouillage des contrôles  | One-Tap Unlock (bouton en haut selon le côté touché), Double-Back Unlock (1er Retour = rappel, 2e rapide = déverrouille) | — |
| Verrouillage « Slide to Unlock »  | Mécanisme de glissement quand les contrôles sont verrouillés (README) | — |
| Basculer lecteur vidéo/audio (`SWITCH_PLAYER_LAYOUT`)  | bouton « Switch to audio / video player », lecture continue | — |

## 13. Apparence

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Mode sombre (`dark_mode`) | System, Dark, Light | System |
| Thème de l'app (`app_theme`) | 33 noms  : Default, Classic, Dynamic (Material You), Aurora, Cloudflare, Cotton Candy, Doom, Green Apple, Midnight, Mocha, Strawberry, Tidal, Nord, Tako, Yin Yang, Yotsuba, Sapphire, Sunset, Ocean, Forest, Rose Gold, Violet, Amber, Coral, Slate, Dracula, Monochrome, Catppuccin, Gruvbox, Tokyo Night, Kanagawa, Rosé Pine, Lavender ; 33 thèmes  : Default, Dynamic (Material You dynamique), Catppuccin, Cloudflare, CottonCandy, Doom, GreenApple, Gruvbox, Kanagawa, Lavender, Midnight, Mocha, Strawberry, Tidal, Nord, RosePine, TakoGreen, TokyoNight, YinYang, Yotsuba, Sapphire, Sunset, Ocean, Forest, RoseGold, Violet, Amber, Coral, Slate, Dracula, Monochrome ; 32 thèmes  : Default, Dynamic (Material You), Catppuccin, Aurora, Cloudflare, CottonCandy, Doom, GreenApple, Gruvbox, Kanagawa, Lavender, Midnight, Mocha, Strawberry, Tidal, Nord, RosePine, TakoGreen, TokyoNight, YinYang, Yotsuba, Sapphire, Sunset, Ocean, Forest, RoseGold, Violet, Amber, Coral, Slate, Dracula, Monochrome | Lavender  / Default  / Monochrome  |
| Préréglage de thème (`theme_preset`)  | Default, Warm, Cool, Forest, Rose, Monochrome, Lavender, Ocean, Aurora, Amber, Crimson, Emerald, Mint (styles de palette : VIBRANT / TONAL_SPOT / MONOCHROME / EXPRESSIVE) | « Default » |
| AMOLED noir pur (`amoled_mode`) | on/off ; désactivé en mode Light  ; chaque thème a une variante AMOLED  | false |
| Material You (`material_you`)  | on/off | Oui |
| Adapter les contrôles du lecteur au thème (`match_player_controls_to_theme`)  | on/off | Non |
| Lecteur toujours en mode sombre (`player_always_dark_mode`)  | on/off | Oui |
| Thèmes personnalisés (`custom_theme`, `selected_custom_theme_name`)  | créer / modifier / supprimer ; thème dérivé du fond d'écran masqué du sélecteur | — |
| Éditeur de thème personnalisé  | modes Light / Dark / Amoled ; 4 couleurs de base (hex, clair et sombre) : primary, secondary, tertiary, background ; surcharges pour tous les autres rôles (OnPrimary, OnSecondary, OnTertiary, PrimaryContainer, OnPrimaryContainer, SecondaryContainer, OnSecondaryContainer, TertiaryContainer, OnTertiaryContainer, Surface, OnSurface, SurfaceVariant, OnSurfaceVariant, OnBackground, SurfaceDim, SurfaceBright, SurfaceContainerLowest/Low/Container/High/Highest, Outline, OutlineVariant, SurfaceTint, InverseSurface, InverseOnSurface, InversePrimary, Error, OnError, ErrorContainer, OnErrorContainer, PrimaryFixed, OnPrimaryFixed(Variant), SecondaryFixed, TertiaryFixed, Scrim) ; aperçu ; réinitialisation par rôle | — |
| Thèmes personnalisés (`custom_themes`)  | Thèmes média (image/vidéo) : nom, média, overlay, flou, luminosité, saturation, visibilité, opacité de surface (0,94), échelle, décalage X/Y, mode d'ajustement (`crop`), mode d'aspect (`screen`), texte sombre, vidéo en boucle, muet, couleurs primaire/fond/texte | [] |
| Thème personnalisé actif (`active_custom_theme_id`)  | id | « » |
| Fond d'écran — image (`custom_wallpaper_uri`)  | sélecteur ; suppression possible | — |
| Fond d'écran — zoom (`custom_wallpaper_zoom`)  | curseur 1–3 (pincement) | 1 |
| Fond d'écran — décalages X/Y (`custom_wallpaper_offset_x/y`)  | curseurs −1…1 (glisser) | 0 |
| Fond d'écran — mode d'échelle (`custom_wallpaper_scale_mode`)  | Fit, Fill | Fit |
| Fond d'écran — flou (`custom_wallpaper_blur`)  | curseur 0–40 | 0 |
| Fond d'écran — alpha (`custom_wallpaper_alpha`)  | — | 1 |
| Fond d'écran — dériver les couleurs du thème (`custom_wallpaper_use_colors`)  | on/off | false |
| Icône de l'app — fonds (23)  | Black, White, Charcoal, Indigo, Violet, Lagoon, Azure, Lilac, Mint, Ember, Crimson, Rose, Peach, Amber, Lemon, Lime, Forest, Teal, Sky, Cobalt, Plum, Cocoa, Wallpaper | Black |
| Icône de l'app — marques (5)  | Solid, Gradient, White, Black, Classic | Solid |
| Animations de fond (`background_type`, 17)  | NONE, RANDOM, Circles, Rings, Shapes, Grid, Lava, Bokeh, Snow, Rain, Sakura, Fireflies, Bubbles, Space, Aurora, Particles, Constellation | NONE |
| Animation de fond — intervalle aléatoire (`random_background_interval`)  | EACH_LAUNCH (défaut ; autres valeurs : choix en grille 3 colonnes) | EACH_LAUNCH |
| Animation de fond — parallaxe (`background_parallax`)  | on/off | true |
| Animation de fond — par-dessus le fond d'écran (`background_over_wallpaper`)  | on/off | true |
| Thèmes saisonniers (`seasonal_themes`)  | on/off (défaut true sauf TV) | true |
| Utiliser la police système (`use_system_font`) | on/off | false |
| Police Google (`google_font_family`, `google_font_revision`)  | chaîne vide = Google Sans Flex par défaut | vide / 0 |
| Échelle de l'UI (`app_ui_scale`)  | curseur 0.5–1.5 ; redémarrage requis | 0.95 |
| Lignes de nom illimitées (`unlimited_name_lines`) | on/off | false |
| Forme des badges de réglages (`settings_badge_shape`)  | non vérifié (valeur stockée : nom de forme) | `SQUIRCLE` |
| Pilule de navigation  | Glisser la pilule du bas pour changer d'onglet (README) | — |
| Ordre de la barre de navigation (`bottom_navigation_order`)  | HOME (fixe, premier, obligatoire), MUSIC, NETWORK, JELLYFIN, PROFILE — réordonnable | HOME, MUSIC, NETWORK, JELLYFIN, PROFILE |
| Ordre des onglets (`bottom_nav_order`)  | liste ordonnée (texte) | `home,shorts,recents,playlists,network,you` |
| Visibilité des onglets  | `show_music_tab` (true), `show_profile_tab` (true), `show_network_tab` (false), `show_jellyfin_tab` (false) | — |
| Onglets affichés  | Accueil (`show_home_tab`, oui), Musique (`show_music_tab`, oui), Récents (`show_recents_tab`, oui), Playlists (`show_playlists_tab`, oui), Réseau (`show_network_tab`, non), Jellyfin (`show_jellyfin_tab`, non), Navidrome (`show_navidrome_tab`, non), Livres audio (`show_audiobooks_tab`, non), Profil (`show_profile_tab`, oui) | — |
| Affichage auto de l'onglet Jellyfin (`auto_show_jellyfin_tab`)  | on/off | oui |
| Onglet Vous / Récents / Playlists / Réseau  (`enable_tab_you`, `enable_tab_recents`, `enable_tab_playlists`, `enable_tab_network`) | on/off | Oui |
| Sections du profil (`profile_section_order`, `profile_hidden_sections`)  | RECENTS, RECENTLY_ADDED, PLAYLISTS, SNAPSHOTS, STATISTICS — réordonnables, masquables  ; ordre réorganisable, ensemble masqué  | — |
| Profil — nom / image (`profile_name`, `profile_image_path`) | texte / chemin | vide |
| Nom de profil personnalisé (`custom_profile_name`) / Image de profil personnalisée (`custom_profile_image_path`)  | texte libre / chemin de fichier | vide |
| Bouton flottant Lecture rapide (`show_quick_play_fab`, `quick_play_fab_direct`) | on/off | true / false |
| Masquer le bouton Lecture flottant, afficher Lecture dans l'en-tête (`hide_play_fab_show_in_header`)  | on/off | Non |
| Barre de navigation — lueur (`navigation_bar_glow`)  | on/off | true |
| Barre de navigation — legacy (`legacy_navigation_bar`)  | on/off (défaut true sur Android < 12) | true |
| Barre de navigation — flou progressif (`progressive_navigation_blur`)  | on/off (incompatible avec la barre legacy) | true sauf bas de gamme |
| Mini-lecteur connecté à la navigation (`connected_mini_player_navigation`)  | on/off | true |
| Badge « NEW » — afficher (`show_unplayed_old_video_label`) | on/off | true |
| Badge « NEW » — seuil (`unplayed_old_video_days`) | curseur 0–30 jours (0 = illimité)  ; nombre de jours (entier)  ; jours  | 7 |
| Icône Communauté (`show_community_icon`)  | on/off | Oui |
| Afficher les boutons Suivant/Précédent (`show_next_previous_buttons`)  | on/off | Oui |
| Animation de rebond (`enable_bounce_animation`)  | on/off | Non |
| Afficher les fichiers cachés (`show_hidden_files`, apparence)  | on/off | Non |
| Miniatures — afficher (`show_video_thumbnails`) | on/off (false sur TV)  | true |
| Miniatures — générateur (`thumbnail_generator`)  | Auto, Native, MediaStore | Auto |
| Miniatures — mode (`thumbnail_mode`) | Smart (embedded + 33 %), FirstFrame, FrameAtPosition, EmbeddedThumbnail | Smart |
| Miniatures — position du cadre (`thumbnail_frame_position`) | curseur 0–100 % | 33 % |
| Miniatures — cache non plafonné (`thumbnail_cache_uncapped`)  | on/off | false |
| Miniatures réseau (`show_network_thumbnails`) | on/off | false |
| Stratégie de miniature (`thumbnail_strategy`)  | FirstFrame (première image), Position (position %) | FirstFrame |
| Position de la miniature (`thumbnail_position_percent`)  | 0–100 % | 30 % |
| Qualité des miniatures (`thumbnail_quality`)  | Balanced (720p), High (1080p), Ultra (1440p) | High |
| Miniatures de dossiers (`show_folder_thumbnails`)  | on/off | non |
| Cartes vidéo — champs/puces  | extension (false), durée (false), taille (false), résolution (false), framerate dans résolution (false), indicateur sous-titres (false), indicateur support codec (false), barre de progression (true), miniatures grises si vu (true), titres centrés en grille (true) | — |
| Cartes dossier — puces  | nombre total de vidéos (true), durée totale (false), taille totale (false), date (false), chemin du dossier (false), miniatures de dossier (false) | — |
| Chips vidéo  | Extension (non), Durée (oui), Taille (oui), Résolution (non), fps dans résolution (non), indicateur sous-titres (non), indicateur support codec (non), barre de progression (oui), titres de grille centrés (oui) | — |
| Chips dossier  | Nombre total de vidéos (oui), durée totale (non), taille totale (oui), date (non), chemin du dossier (oui) | — |
| Extension de fichier (`show_file_extension`)  | on/off (affiche l'extension sur les cartes média) | Non |
| Pastille taille (`show_size_chip`)  | on/off | Oui |
| Pastille résolution (`show_resolution_chip`)  | on/off | Non |
| Fréquence d'images dans la résolution (`show_framerate_in_resolution`)  | on/off | Non |
| Indicateur de sous-titres (`show_subtitle_indicator`)  | on/off | Non |
| Barre de progression (`show_progress_bar`)  | on/off | Oui |
| Pastille nombre total de vidéos (`show_total_videos_chip`)  | on/off | Oui |
| Pastille durée totale (`show_total_duration_chip`)  | on/off | Non |
| Pastille taille totale (`show_total_size_chip`)  | on/off | Oui |
| Pastille date (`show_date_chip`)  | on/off | Non |
| Chemin du dossier (`show_folder_path`)  | on/off | Oui |

### 13.1 Liquid Glass

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Liquid Glass (`liquid_glass_enabled`)  | on/off (opt-in ; bascule la vidéo en TextureView ; forcé off sur Android ≤ 11) | false |
| Liquid Glass — flou (`liquid_glass_blur`)  | curseur 0–2 (20 pas, affiché en %) | 1 |
| Liquid Glass — opacité (`liquid_glass_opacity`)  | 0–1 | 1 |
| Liquid Glass — hauteur de réfraction (`liquid_glass_refraction_height`)  | 0–2 | 1 |
| Liquid Glass — quantité de réfraction (`liquid_glass_refraction_amount`)  | 0–2 | 1 |
| Liquid Glass — saturation (`liquid_glass_saturation`)  | 0–2 | 1 |
| Liquid Glass — contraste (`liquid_glass_contrast`)  | 0–2 | 1 |
| Liquid Glass — luminosité (`liquid_glass_brightness`)  | −1…1 | 0 |
| Liquid Glass — effet de profondeur (`liquid_glass_depth_effect`)  | on/off | false |
| Liquid Glass — aberration chromatique (`liquid_glass_chromatic_aberration`)  | on/off | true |
| Liquid Glass — vibrance (`liquid_glass_vibrancy`)  | on/off | true |
| Liquid Glass — style de reflet (`liquid_glass_highlight_style`)  | Component, Default, Ambient, Plain | Component |
| Liquid Glass — force / largeur / flou du reflet  | curseurs (défaut 1 / 1 / 1) ; bouton Réinitialiser ; aperçu live | 1 |
| Surfaces Liquid Glass (`liquid_glass_surfaces`)  | on/off | non |
| Opacité du verre (`glass_surface_opacity`)  | flottant | 0,88 |
| Reflet du verre (`glass_surface_highlight`)  | flottant | 0,18 |
| Force du givre (`glass_frost_strength`)  | flottant | 1,0 |
| Force de réfraction (`glass_refraction_strength`)  | flottant | 1,0 |
| Force de profondeur (`glass_depth_strength`)  | flottant | 1,0 |
| Intensité du mouvement (`glass_motion_intensity`)  | flottant | 1,0 |
| Force du liseré lumineux (`glass_rim_strength`)  | flottant | 1,0 |
| Largeur du liseré (`glass_rim_width`)  | flottant | 1,2 |
| Douceur du liseré (`glass_rim_softness`)  | flottant | 0,5 |
| Réfraction de lentille (`lens_refraction`)  | flottant | 1,0 |
| Profondeur de lentille (`lens_depth`)  | flottant | 1,0 |
| Bord coloré de lentille (`lens_colour_edge`)  | on/off | oui |
| Contrôles du lecteur en verre — Liquid Glass (`enable_glass_player_controls`)  | on/off (style glassmorphisme sur les boutons) | Non |
| Fond de seekbar en verre (`enable_glass_seekbar_background`)  | on/off (glassmorphisme sur la piste de progression) | Non |
| Contrôles Shorts en verre (`enable_glass_shorts_controls`)  | on/off (glassmorphisme sur les boutons d'action) | Non |

## 14. Bibliothèque / Navigateur / Dossiers

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Tri des dossiers (`folder_sort_type` / `folder_sort_order`) | Title, Date, Size, VideoCount ; Ascending, Descending  ; Titre, Durée, Date, Taille, Nombre de vidéos ; ordre Croissant/Décroissant mémorisé par critère  | Title / Ascending  ; Titre / Croissant (Durée, Date, Taille, Nombre : Décroissant)  |
| Tri des vidéos (`video_sort_type` / `video_sort_order`) | Title, Duration, Date, Size ; Ascending, Descending | Title / Ascending  ; Titre / Croissant (Durée, Date, Taille : Décroissant)  |
| Tri des playlists (`playlist_sort_type` / `playlist_item_sort_type`)  | Original, Name, Location, DateAdded, LastPlayed, ItemCount, Category ; Ascending, Descending | Original |
| Tri des récents (`recent_sort_type`)  | LastPlayed, Name ; ordre Descending | LastPlayed |
| Tri des captures (`snapshot_sort_type` / `snapshot_folder_sort_type`) | CapturedAt, VideoTitle, Position (Descending) ; Name, CreatedAt, ItemCount (Ascending) | CapturedAt / Name |
| Tri réseau (`network_sort_type`, `network_layout_mode`) | Title, Date, Size (Ascending) ; LIST, GRID  ; Title, Date, Size / Ascending, Descending  ; Titre, Date, Taille (dossiers toujours d'abord) ; ordre par critère  | Title / LIST  ; Title / Ascending  ; Titre / Croissant (Date, Taille : Décroissant)  |
| Tri livres audio (`audiobook_sort_type` / `audiobook_sort_order`)  | Title, Author, Duration, Progress, LastPlayed, DateAdded / Ascending, Descending | Title / Ascending |
| Jellyfin — layout (`jellyfin_layout_mode`, `jellyfin_music_view_mode`)  | LIST, GRID | GRID |
| Navidrome — vue (`navidrome_view_mode`)  | LIST, GRID | GRID |
| Mode d'affichage des dossiers (`folder_view_mode`) | AlbumView (Folder View), FileManager (Tree View), MediaLibrary (Media Library) | AlbumView |
| Double volet tablette (`dual_pane_for_tablet`)  | on/off | true |
| Colonnes de grille (0 = automatique)  | dossiers portrait/paysage, vidéos portrait/paysage, dossiers/vidéos double volet portrait/paysage ; `manual_grid_columns_enabled` | false |
| Colonnes grille dossiers portrait / paysage  | entier ; 1–4 (téléphone) / 1–8 (tablette)  | 3 (4 sur tablette) / 5 |
| Colonnes grille vidéos portrait / paysage  | entier ; 1–4 / 1–8  | 2 (4 sur tablette) / 4 |
| Colonnes IPTV (portrait / paysage)  | 1–4 / 1–8 | 2 / 4 |
| Colonnes manuelles (`manual_grid_columns_enabled`, `iptv_manual_grid_columns_enabled`)  | on/off | non |
| Mode de disposition (`media_layout_mode`, `folder_view_folder_layout_mode`, `folder_view_video_layout_mode`, `separate_folder_video_layout`) | LIST, GRID, MOSAIC (Mosaic réservé aux captures)  ; Liste, Grille  ; List, Grid, Mosaic (Mosaic : uniquement la vue des captures)  | LIST |
| Dispositions Jellyfin / réseau / livres audio / IPTV  | Jellyfin Grid ; réseau List ; livres audio Grid ; IPTV List | — |
| Vues par page (snapshots, récents, playlists…)  | chacune : layout, colonnes manuelles, miniatures, lignes de nom illimitées (false), titres centrés (true), extension, durée, taille, résolution, framerate, sous-titres, codec, progression (true), gris si vu (true), date, nombre d'éléments (true), emplacement (true), catégorie (true), détails du stream (true), taille pochette audio (48) | — |
| Tailles des pochettes  | `music_cover_art_size` (48), `music_grid_cover_art_size` (145) | — |
| Défilement auto vers la dernière vidéo lue (`auto_scroll_to_last_played`) | on/off | false |
| Aplatissement de l'arborescence (`tree_flatten_depth`)  | Off (0), 1, 2, 3, 4, 5 niveaux, Unlimited | Unlimited |
| Aplatir les dossiers (`flatten_folders`)  | on/off (en arborescence : replie les dossiers sans média propre vers leur unique enfant contenant des médias) | Non |
| Inclure l'audio / les images dans le navigateur (`include_audio_browser`, `include_images_in_browser`)  | on/off | false |
| Inclure le navigateur audio (`include_audio_browser`)  | on/off | non |
| Afficher les fichiers audio (`show_audio_files`)  | on/off | Non |
| Durée audio minimale (`minimum_audio_duration_seconds`)  | 0 (curseur 0–120 s, pas de 5 s)  ; secondes  | 0 |
| Type de médiathèque (`media_library_type`)  | Video, Audio | Video |
| Supprimer le dossier avec tout son contenu (`delete_folder_all_contents`)  | on/off | false |
| Dossier de stockage racine (`base_storage_folder`)  | sélecteur SAF ; crée les sous-dossiers `Backup`, `Downloads`, `fonts`, `Subtitles`, `scripts`, `script-opts`, `shaders` ; définit l'emplacement player.conf, le dossier des polices et la sauvegarde des sous-titres  | vide |
| Dossiers exclus (`blacklisted_folders`, `blacklisted_audio_folders`) | liste noire vidéo/audio ; portée d'ajout : BOTH, VIDEO_ONLY, AUDIO_ONLY ; tout effacer  ; ensembles ; portée Both / Video Only / Audio Only  ; ensemble de chemins (disparaissent immédiatement de la liste)  | vide |
| Liste blanche (`whitelist_enabled`, `whitelisted_folders`)  | on/off + ensemble | false / vide |
| Dossiers épinglés (`pinned_folders`, `pinned_videos`)  | — | — |
| Filtres de scan — durée vidéo minimale (`scan_minimum_video_duration_seconds`)  | 0, 5, 15, 30, 60 s (0 = sans limite) | 0 |
| Filtres de scan — taille minimale (`scan_minimum_media_file_size_bytes`)  | 0, 500 Ko, 1 Mo, 5 Mo | 0 |
| Dossiers cachés .nomedia — maître (`include_nomedia_folders`)  | on/off | false |
| Inclure le contenu `.nomedia` (`include_no_media_content`)  | on/off | Non |
| Dossiers cachés — scan par vue (`hidden_scan_enabled_library/tree/folders`)  | on/off | true |
| Dossiers cachés — politique partagée  | marqueurs partagés (true), dossiers point partagés (true), noms de marqueurs (défaut {`.nomedia`}, ajout/suppression/renommage), marqueurs ignorés par vue | — |
| Marqueurs de dossier masqué (`hidden_folder_marker_names`)  | noms de fichiers | {.nomedia} |
| Afficher les fichiers cachés réseau (`network_show_hidden_files`)  | on/off (masque aussi les fichiers cachés/système SMB/WebDAV) | Non |
| Afficher les fichiers cachés (`show_hidden_files`, navigateur)  | on/off | Non |
| Afficher le chemin en arborescence (`show_tree_view_path`)  | on/off | Non |
| Section Filtres du dialogue de tri dépliée (`sort_dialog_filters_expanded`)  | on/off (mémorisé, par vue) | Oui |
| Build Play Store — dossiers SAF (`scoped_hidden_folder_uris`)  | autorisations d'arbres SAF ; sections dossiers sélectionnés / non autorisés | — |
| Racines d'analyse de la bibliothèque (`library_scan_roots`)  | ensemble de racines SAF autorisées (analyse hybride) | vide |
| Maintenance de la bibliothèque  | Forcer une nouvelle analyse ; Effacer le cache (métadonnées + miniatures, confirmation) | — |
| Réanalyser la bibliothèque / Effacer le cache des métadonnées / Effacer l'historique de lecture  | actions | — |
| Dossier sécurisé — PIN (`pin_length`)  | 4 ou 6 chiffres (hash salé stocké, jamais en clair)  ; PIN (hash + sel), question de récupération, point d'entrée masquable, biométrie, « ne plus demander » avant déplacer/restaurer/supprimer/masquer  | 4 |
| Dossier sécurisé — question de sécurité  | texte + réponse hashée salée (minuscules, sans espaces) | — |
| Dossier sécurisé — biométrie (`secure_folder_biometric_enabled`)  | on/off | false |
| Dossier sécurisé — masquer l'entrée (`secure_folder_entry_hidden`)  | on/off (accessible via icône réglages sur l'écran PIN, double-tap sur l'en-tête) | false |
| Dossier sécurisé — ne plus demander  | `secure_folder_dont_ask_move`, `secure_folder_dont_ask_restore`, `secure_folder_dont_ask_delete` | false |
| Dossier sécurisé — réinitialisation complète  | PIN, question, biométrie, masquage, flags | — |
| Historique & lecture récente  | Activer « Lus récemment » (`enable_recently_played`, Oui) ; Supprimer auto les fichiers effacés de l'historique (`auto_remove_deleted_from_history`, Non) ; Exclure la lecture externe de l'historique (`exclude_external_playback_from_history`, Non) ; Marquer comme (feuille) : Vu / Non vu (par élément) | — |
| Playlists automatiques  | Playlist « Ajoutés récemment » (`show_recently_added_playlist`, Oui) ; Playlist « Les plus lus » (`show_most_played_playlist`, Oui) | — |
| Statistiques de visionnage (`enable_watch_statistics`)  | on/off ; onglet Profil : 7 derniers jours (tap sur une barre = ce jour), galerie de captures et dossiers, capture d'image | non |
| Collections intelligentes (`enable_smart_collections`)  | on/off | non |
| Diagnostics de lecture (`enable_playback_diagnostics`)  | on/off | non |
| Rapport de santé de la bibliothèque (`enable_library_health_report`)  | on/off | non |
| Filtres de qualité média (`enable_media_quality_filters`)  | on/off | non |
| Journal d'activité de la bibliothèque (`enable_library_activity_log`)  | on/off | non |
| Historique récent (`enable_recently_played`)  | on/off | oui |

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Épingler dossier / vidéo / audio | Action (menu de sélection) — l'élément reste en haut du navigateur, garde son ordre d'épingle quel que soit le tri, suit les renommages, supprimé si le fichier disparaît ; badge épingle sur la miniature | — |
| Épingles séparées par vue (`isolatedPreference`, clé non vérifiée) | Oui / Non — dossiers épinglés isolés entre vue Arborescence et vue Album ; les épingles de médias sont toujours partagées entre les vues | Oui |
| Portées d'épingle (`PinScope`) | TREE (arborescence), ALBUM (album), MEDIA (médias, toujours partagée) | — |
| Signets manuels (Bookmarks) | Création de signets sur n'importe quelle vidéo ; fusion avec les chapitres intégrés dans la feuille Chapitres ; visibles sur la seekbar ; bouton Chapitres/Signets toujours disponible même sans chapitres | — |

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Activer Shorts (`enable_shorts`) | Oui / Non | Oui |
| Défilement auto des Shorts (`shorts_auto_swipe`) | Oui / Non | Non |
| Contrôles Shorts en verre (`enable_glass_shorts_controls`) | Oui / Non (glassmorphisme sur les boutons d'action) | Non |
| Bouton Retour dans Shorts (`show_shorts_back_button`) | Oui / Non | Oui |
| Inclure les vidéos horizontales courtes (`shorts_include_horizontal`) | Oui / Non | Non |
| Durée max des vidéos horizontales (`shorts_max_horizontal_minutes`) | Minutes (entier) | 1 min |
| Dossiers sources des Shorts (`shorts_source_folders`) | Ensemble de dossiers (vide = tous) | Vide |
| Vidéos bloquées (BlockedShortsScreen) | Liste des vidéos bloquées, gérable | — |
| Flux Shorts | Chargement progressif au fil de la découverte (sans analyse complète de la bibliothèque) ; la vidéo ouverte explicitement est épinglée en tête | — |

## 15. Réseau / Serveurs / Téléchargements

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Streaming P2P torrent (`enable_p2p_streaming`)  | on/off (si build torrent) ; lecture directe de torrents, liens magnet, fichiers .torrent, sélection multi-fichiers, priorisation des pièces, diagnostics de transfert  | true  / oui  |
| Torrents — téléchargement  | ouvrir un magnet / `.torrent` → Download (au lieu de Play) ; par fichier dans les torrents multi-fichiers ; états : en file, téléchargement, à réessayer, téléchargé ; suivi/annulation dans Downloads ; vérification avant apparition dans le sous-dossier `Torrents` de l'emplacement de téléchargement | — |
| Signets de dossiers réseau (`network_folder_bookmarks`)  | liste {`connectionId`, `path`, `folderName`} ; ajouter/retirer, suppression par connexion | — |
| Favoris de dossiers réseau (`network_folder_bookmarks`)  | liste (id de connexion, chemin, nom) | [] |
| Connexions réseau (champs) | name, protocol (défaut « SMB »), host (obligatoire), port (défaut 445, 0–65535), username, password (jamais restauré depuis l'export), path (défaut `/`), isAnonymous (false), lastConnected (0), autoConnect (forcé false à l'import), useHttps (false) | — |
| Protocoles réseau intégrés | SMB, FTP, WebDAV (clients intégrés) ; SFTP (découverte LAN)  ; SMB (port 445), FTP (21), WebDAV (80), SFTP (22)  ; SMB (port 445), FTP (port 21), WebDAV (port 80)  — SFTP absent  | — |
| Trouver les serveurs proches (LAN)  | scan du sous-réseau local : SMB, FTP, SFTP, WebDAV + serveurs annoncés | — |
| DLNA / UPnP  | navigation serveurs, ajout par URL de description | — |
| Actions sur une connexion  | Connecter, Parcourir, Modifier, Connexion auto, Supprimer (appui long) | — |
| Tri des fichiers réseau  | Nom (naturel), date de modification, taille ; dossiers d'abord | — |
| Miniatures réseau | Mises en cache par connexion et par taille (téléchargées une fois)  | — |
| Liens réseau récents (`played_network_links`)  | Nom lisible au-dessus de l'URL complète ; bouton Tout effacer | — |
| Lecture d'URL directe  | Champ URL + bouton Coller/Lire combiné | — |
| Source musicale (`media_server_music_source_provider`)  | LOCAL, JELLYFIN, NAVIDROME, AUDIOBOOKS  ; Local, Jellyfin, Navidrome  | LOCAL |
| Source des livres audio (`media_server_audiobook_source_provider`)  | LOCAL, AUDIOBOOKSHELF | LOCAL |
| Jellyfin | liste des serveurs (nom, utilisateur • URL, badge « Actif ») ; Définir comme actif, Modifier, Déconnecter ; Ajouter un serveur  ; client natif : bibliothèques, recherche films/séries, lecture directe ; ligne « Next Up » ; affichage auto de l'onglet ; retry des appels API  ; URL du serveur (`jellyfin_server_url`, chiffré AES256-GCM), identifiant utilisateur (`jellyfin_user_id`, chiffré), jeton d'accès (`jellyfin_access_token`, chiffré), identifiant d'appareil (`jellyfin_device_id`, UUID auto), nom d'utilisateur (`username`), nom d'appareil (`device_name`, 32 caractères max, modèle de l'appareil), Activer la cible distante (`enable_remote`, Non — apparaît dans la liste « Lire sur » de Jellyfin ; enregistre le lecteur via `/Sessions/Capabilities` + WebSocket), Connexion / Déconnexion  | — |
| Seerr  | `seerr_server_url` (""), `seerr_api_key` (""), `seerr_use_jellyfin_auth` (true), `seerr_user_email`, `seerr_user_display_name`, `seerr_username`, `seerr_user_avatar`, `seerr_user_id` (−1), `seerr_user_permissions` (0), `seerr_is_logged_in` (false) ; effacement de session  ; URL du serveur, clé API, auth Jellyfin (oui par défaut), e-mail/nom d'utilisateur/avatar/id/permissions, connecté (non) ; découverte, recherche, statut de disponibilité, demandes de saisons, lecture directe du contenu Jellyfin disponible  | — |
| Seerr  | Absent (vérifié) | — |
| Navidrome / Audiobookshelf  | liste des serveurs ; Ajouter / modifier / supprimer ; serveur actif  ; bibliothèque musicale distante, navigation consciente du serveur  ; navigation livres audio, chapitres, artwork, recherche dans la timeline  | — |
| Navidrome  | Absent (vérifié) | — |
| Emplacement de téléchargement (`download_location_tree_uri`, `download_location_path`, `download_location_child_name`)  | URI SAF (vide = dossier privé de l'app) ; sous-dossier `Downloads` créé sous le dossier racine | — |
| Syncplay  | Rejoindre une salle Syncplay pour synchroniser pause, reprise, seek et position avec d'autres spectateurs | — |
| Catalogue Stream  | Catalogue intégré + add-ons compatibles, liens directs ouverts dans le lecteur avec le moteur préféré ; enrichissement des affiches par clés de métadonnées (v2.1.5) | — |
| IPTV / radio  | Listes IPTV, playlists radio ouvertes dans le lecteur musical avec infos station/morceau et pochette ; playlist Radio dédiée | — |
| Partage local (WebShare)  | Serveur HTTP local + QR code pour partager des fichiers avec les appareils proches sur le réseau local | — |
| Google Cast  | Bouton Cast natif, découverte Chromecast/TV, transfert titre/état/position, cast de fichiers locaux via serveur LAN temporaire tokenisé (byte-range, CORS), cast de flux HTTP(S), retour au téléphone à la position du récepteur | — |
| Cast  | aucun réglage Cast dédié — seul le bouton CAST du lecteur ; Google Cast (Default Media Receiver, handoff position, serveur LAN temporaire avec byte-range + CORS, retour au téléphone à la position du récepteur) | — |
| Playlists M3U  | Lecture de playlists M3U locales, export/partage en M3U | — |

## 16. Outils de recherche

| Outil | Détail |
|---|---|
| Recherche de réglages | recherche intégrée en haut de l'écran Réglages (+ recherche dans les réglages du lecteur, avec favoris en cœur)  ; recherche plein texte sur ~186 réglages répertoriés (catégories : Apparence, Lecteur, Disposition du lecteur, Gestes, Audio, Décodeur, Sous-titres, Médias & Bibliothèque, Shorts, Intégrations, Avancé, Dossiers, À propos)  ; recherche dans les réglages (avec suggestions et requêtes récentes)  |
| Recherche floue (FuzzySearch)  | Recherche approximative dans les réglages et les médias |
| Recherche de fichiers | sélecteur de fichiers (TV : télécommande, grandes lignes, focus visible, Retour = dossier parent ; Search filtre le dossier courant ; Grant access / System picker)  |
| Recherche de sous-titres en ligne | Wyzie, SubtitleHub (6 sources), Hybrid (fusion) — voir §8.1 |
| Recherche média TMDB | recherche de films/séries + saisons/épisodes (sous-titres, enrichissement affiches/synopsis)  |
| Recherche de casque AutoEq  | « Headphone or measurement source », recherche, « No matching headphones », « Choose headphones » |
| Recherche de modèles IA | liste des modèles par fournisseur (OpenAI, Anthropic, Groq, OpenRouter, Together, OpenCode Zen, OpenAI-compatible custom)  ; modèle sélectionné (par fournisseur) / modèles disponibles  |
| Recherche de paroles en ligne  | LRCLIB (+ sources locales/embarquées) ; qualité d'horodatage : Word-synced, Partly word-synced, Line-synced, Plain text |
| Recherche dans la bibliothèque | recherche titres, dossiers, playlists, récents ; surlignage du dernier titre lu  ; globale (long-press sur un résultat = options)  ; routage de recherche audio→musique / vidéo→vidéo  |
| Recherche  | Globale ; recherche dans les réglages ; recherche dans la timeline (Audiobookshelf) | — |

## 17. player.conf / input.conf + overrides

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Emplacement de stockage player.conf (`player_conf_storage_location_uri`) | URI SAF du dossier de config player ; vide = stockage interne | vide |
| player.conf | texte (défaut vide) ; éditeur intégré avec coloration syntaxique, brouillon auto-sauvegardé (800 ms), indicateur « modifications non enregistrées », dialogue d'abandon, aide intégrée (liste des options player) ; sauvegarde externe + cache interne  ; texte complet, éditeur intégré (Sora, coloration TextMate)  ; texte libre (éditeur intégré, ConfigEditorScreen)  | vide |
| input.conf | texte (défaut vide) ; même éditeur, aide sur les commandes ; `filesDir/input.conf` (+ externe si configuré)  ; texte complet, éditeur intégré  | vide |
| Fichier player.conf / input.conf par défaut dans le repo  | AUCUN (seuls des fichiers de coloration syntaxique TextMate existent sous `assets/textmate/`) | — |
| Synchronisation du dossier player (PlayerConfigSync)  | Synchronise player.conf, input.conf, scripts/, script-opts/, shaders/ (.glsl/.hook/.comp), fonts/ (.ttf/.otf/.ttc/.woff/.woff2) depuis le dossier utilisateur vers le stockage interne avant l'init de libplayer ; sinon utilise le contenu des préférences | — |
| Propriété player.conf (`player_conf_overrides`) | ensemble de clés ; case à trois états par groupe (tout/rien/partiel) + compteur ; alias gérés (`sub-back-color`/`sub-shadow-color`, `sub-border-color`/`sub-outline-color`, `sub-border-size`/`sub-outline-size`, `script-opts`/`script-opts-append`) ; « Tout réinitialiser »  ; ensemble de catégories ou d'options individuelles cédées à player.conf ; les fonctions de l'app concernées se désactivent alors  | — |
| Groupes cédables à player.conf  | Renderer : `profile`, `gpu-api`, `gpu-context` (+ `android-keep-video-frame` si player) ; Decoder : `hwdec`, `hwdec-codecs`, `vd-lavc-dr`, `vd-lavc-film-grain` (+ `android-vulkan-aimagereader-backend` si player) ; HDR & Shaders : `target-prim`, `target-trc`, `target-peak`, `target-colorspace-hint`, `target-colorspace-hint-mode`, `inverse-tone-mapping`, `tone-mapping`, `tone-mapping-visualize`, `gamut-mapping-mode`, `hdr-compute-peak`, `hdr-reference-white`, `glsl-shaders`, `glsl-shader-opts`, `opengl-pbo`, `opengl-early-flush`, `video-scale-x`, `video-scale-y` (+ `android-dolby-vision-output`, `demuxer-dovi-profile7` si DV direct) ; Video Filters : `vf`, `brightness`, `contrast`, `saturation`, `gamma`, `hue`, `sharpen`, `deband`, `deband-iterations`, `deband-threshold`, `deband-range`, `deband-grain` ; Video Geometry : `video-zoom`, `video-pan-x`, `video-pan-y`, `video-aspect-override`, `video-crop`, `panscan` ; Audio Output : `alang`, `audio-file-auto`, `cover-art-auto`, `audio-display`, `audio-delay`, `audio-normalize-downmix`, `volume-max`, `ao`, `audio-spdif` ; Audio Filters : `af`, `audio-channels` ; Subtitle Loading : `slang`, `sub-auto`, `sub-file-paths`, `subs-fallback`, `sub-fonts-dir`, `sub-codepage`, `embeddedfonts`, `sub-font-provider` ; Subtitle Style : `sub-delay`, `sub-speed`, `sub-font`, `sub-font-size`, `sub-bold`, `sub-italic`, `sub-justify`, `sub-color`, `sub-back-color`, `sub-border-color`, `sub-shadow-color`, `sub-border-size`, `sub-outline-size`, `sub-border-style`, `sub-shadow-offset`, `sub-back-radius`, `sub-scale`, `sub-pos`, `sub-margin-x`, `sub-ass-override`, `sub-ass-justify`, `sub-vsfilter-bidi-compat`, `secondary-sub-delay`, `secondary-sub-scale`, `secondary-sub-pos`, `secondary-sub-ass-override`, `blend-subtitles` (+ `sub-offset-y`, `secondary-sub-offset-y`, `image-subs-brightness`, `image-subs-override`, `image-subs-color` si player) ; Playback Timing : `speed`, `audio-pitch-correction`, `hr-seek`, `hr-seek-framedrop`, `video-sync`, `framedrop` (+ `motion-interpolation`, `display-fps-override` si motion) ; Network Buffering : `hls-bitrate`, `cache`, `cache-pause`, `cache-pause-wait`, `demuxer-max-bytes`, `demuxer-lavf-o` ; YTDLP (masqué si yt-dlp désactivé) : `ytdl`, `ytdl-format`, `ytdl-raw-options`, `script-opts-append` ; OSD : `osd-font`, `osd-margin-x`, `osd-margin-y` | — |
| Catégories d'override (14)  | Renderer (`profile`, `gpu-api`, `gpu-context`, `vulkan-swap-mode`) ; Flow Compute (`playerflow-compute-api`, `playerflow-soft-blend`) ; Decoder (`hwdec`, `hwdec-codecs`, `vd-lavc-dr`, `vd-lavc-queue`, `vd-lavc-o`, `vd-lavc-film-grain`) ; HDR & Shaders (`target-prim`, `target-trc`, `target-peak`, `target-colorspace-hint`, `target-colorspace-hint-mode`, `inverse-tone-mapping`, `tone-mapping`, `tone-mapping-visualize`, `gamut-mapping-mode`, `hdr-compute-peak`, `hdr-reference-white`, `glsl-shaders`, `glsl-shader-opts`, `opengl-pbo`, `opengl-early-flush`, `video-scale-x`, `video-scale-y`) ; Video Filters (`vf`, `brightness`, `contrast`, `saturation`, `gamma`, `hue`, `sharpen`, `deband`, `deband-iterations`, `deband-threshold`, `deband-range`, `deband-grain`) ; Video Geometry (`video-zoom`, `video-pan-x`, `video-pan-y`, `video-aspect-override`, `panscan`) ; Audio Output (`alang`, `audio-display`, `audio-delay`, `audio-normalize-downmix`, `volume-max`) ; Audio Filters (`af`, `audio-channels`) ; Subtitle Loading (`slang`, `sub-auto`, `sub-file-paths`, `subs-fallback`, `sub-fonts-dir`, `sub-codepage`, `embeddedfonts`, `sub-font-provider`) ; Subtitle Style (`sub-delay`, `sub-speed`, `sub-font`, `sub-font-size`, `sub-bold`, `sub-italic`, `sub-justify`, `sub-color`, `sub-back-color`, `sub-border-color`, `sub-shadow-color`, `sub-border-size`, `sub-outline-size`, `sub-border-style`, `sub-shadow-offset`, `sub-scale`, `sub-pos`, `sub-margin-x`, `sub-scale-by-window`, `sub-use-margins`, `sub-ass-override`, `sub-ass-justify`, `secondary-sub-delay`, `secondary-sub-speed`, `secondary-sub-scale`, `secondary-sub-pos`, `secondary-sub-margin-x`, `secondary-sub-ass-override`, `blend-subtitles`) ; Playback Timing (`speed`, `audio-pitch-correction`, `hr-seek`, `hr-seek-framedrop`, `video-sync`, `display-fps-override`, `framedrop`) ; Network Buffering (`hls-bitrate`, `http-allow-redirect`, `cache`, `cache-pause`, `cache-pause-wait`, `demuxer-readahead-secs`, `demuxer-max-bytes`, `demuxer-lavf-o`) ; yt-dlp (`ytdl`, `ytdl-path`, `ytdl-format`, `ytdl-raw-options`, `script-opts-append`) ; OSD (`osd-margin-x`, `osd-margin-y`) | — |
| Fonctionnalités désactivées si option cédée  | HDR_OUTPUT, ANIME4K, AMBIENT, AUDIO_TRACK_SELECTION (`alang`), SUBTITLE_TRACK_SELECTION (`slang`), SUBTITLE_DISCOVERY, VIDEO_ZOOM, VIDEO_ASPECT, HARDWARE_DECODER | — |

## 18. Scripts Lua / JS et boutons personnalisés

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Activer les scripts Lua (`enable_lua_scripts`) | on/off | false  / non  |
| Scripts sélectionnés (`selected_lua_scripts`) | ensemble de noms de fichiers `.lua` / `.js` (dossier `scripts/`) ; activer/désactiver, partager, modifier (éditeur intégré), créer (+) ; liste inactive sans emplacement de stockage  ; ensemble de noms de fichiers (.lua/.js, dans le dossier player de l'utilisateur)  ; ensemble  | vide |
| Scripts — chargement | Lua (.lua) et JavaScript (.js) ; éditeur Sora avec coloration TextMate ; chargement sans redémarrage ; support `require()` via `script-modules/`  ; Lua (.lua) et JavaScript (.js) ; chargement à l'exécution sans redémarrage ; support des modules Lua (`script-modules/`, `require()`) ; éditeur Sora avec coloration TextMate  ; écran de gestion + éditeur Lua intégré (LuaScriptEditorScreen)  | — |
| Boutons personnalisés (`custom_buttons_json`) | 8 emplacements (gauche 0–3, droite 4–7) ; par bouton : `id` (UUID), `title`, `content` (script au tap), `longPressContent` (appui long, ""), `onStartup` (au démarrage, ""), `enabled` (true), `scriptLanguage` : LUA, JS (défaut LUA) ; import/export XML  ; 8 emplacements réordonnables ; chaque bouton : titre, commande (tap), commande appui long, commande au démarrage, activé/désactivé ; export/import XML  ; JSON — boutons exécutant du Lua, du JavaScript ou des commandes player  | `[]` |
| Commandes personnalisées  | fichier `PLAYERRX_CUSTOM_COMMANDS.md` présent à la racine du repo | — |

## 19. Avancé / Mises à jour / Données

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Langue de l'app (`AppLanguage`)  | SystemDefault, English (en), Arabic (ar), German (de), Spanish (es), French (fr), Hindi (hi), Japanese (ja), Portuguese Brazil (pt-BR), Russian (ru), Simplified Chinese (zh-CN), Ukrainian (uk) ; redémarrage requis | System |
| Langue de l'app (`app_language`)  | Liste des locales prises en charge : en, ar, az, bn-rBD, de, es, fa, hi, in, pt-rBR, ru, tr, uk, zh-rCN, zh-rTW (+ français via réglage langue) | Système (chaîne vide) |
| Sauvegarde automatique (`auto_backup_enabled`)  | on/off ; écrit le XML dans `Backup` quand les réglages changent ; conservation des 7 derniers fichiers | false |
| Export / import des réglages  | Export XML (`playerrx_settings_AAAAMMJJ_HHMMSS.xml`) ; Import XML (statistiques importés/ignorés/version/erreurs ; mots de passe réseau jamais restaurés ; redémarrage requis) | — |
| Exporter les réglages  | Action → fichier XML (toutes les préférences + connexions réseau ; horodatage d'export) | — |
| Importer les réglages  | Action ← fichier XML (restauration) | — |
| Sauvegarde / restauration des réglages  | Export XML (`playerSettings`) : préférences + base de données + connexions réseau ; import | — |
| Récemment lus (`enable_recently_played`) | on/off | true |
| Effacer l'historique de lecture | confirmation, compteur d'éléments récents  | — |
| Effacer le cache  | miniatures (taille affichée), polices (taille + nombre .otf/.ttf), config player.conf+input.conf (taille affichée) | — |
| Vider le cache des miniatures / de configuration / Supprimer les polices mises en cache  | actions (confirmation pour les miniatures) | — |
| Journalisation verbeuse (`verbose_logging`) | on/off | true sauf en release  ; Oui en build debug, Non sinon  ; non (opt-in ; avertissements et erreurs toujours visibles)  |
| Taille du journal de débogage (`debug_log_size_mb`)  | curseur 1–10 Mo | 3 |
| Exporter les journaux  | infos appareil + tampon de log (limité par `debug_log_size_mb`)  ; copie les logs à partager avec les développeurs (Dump logs)  | — |
| Mise à jour bêta (`update_use_ci_builds`)  | on/off — builds CI (« Beta builds may contain bugs ») | — |
| Vérification automatique des mises à jour (`ui_auto_check_for_updates`)  | on/off — « Check on startup » (masqué si builds CI) | — |
| Télécharger et installer automatiquement (`update_auto_install`)  | on/off — Android S+ seulement (masqué si builds CI) | — |
| Vérifier les mises à jour maintenant  | bouton (écran À propos) | — |
| Canaux Stable/Preview distincts  | ABSENTS — seul le basculement bêta/CI existe ; canal Experimental supprimé en v3.1.1 | — |
| Vérification auto des mises à jour (`auto_update`)  | on/off (vérification au démarrage) | Oui |
| Vérifier les mises à jour  | action manuelle (toujours exécutée) ; intervalle de vérification auto : 1 heure minimum entre deux vérifications automatiques (les versions ignorées restent ignorées ; une mise à jour connue s'affiche quand même à la réouverture) | 1 h |
| Journal des modifications des builds preview  | Commits entre le build actuel et le plus récent, liens cliquables, note « N commits de plus » au-delà de 20 | — |
| Mise à jour intégrée  | Vérification auprès des releases GitHub (canaux stable / preview), version ignorable, vérification au démarrage ; sélection de l'APK par architecture | — |
| Écran Codecs (`CodecCapabilitiesScreen`)  | capacités de décodage de l'appareil | — |
| Informations codec  | Écran en lecture seule (codecs disponibles) | — |
| Écran À propos  | version, Hall of Fame, bibliothèques open source (nom, artefact, licence, description, lien) | — |
| Activer l'activité Media Info (`enable_media_info_activity`)  | on/off (apparaît dans le sélecteur d'intentions système ; Media Info liste aussi les dates du fichier) | Non |
| Style de notification (`notification_style`)  | None (aucune), Media (MediaStyle classique), Progress (centré progression + chapitres, Android 16+ / SDK 36+) | Media |
| Onboarding  | Flux de permissions au premier lancement ; tutoriel de démonstration optionnel | — |
| Syncplay  | aucun réglage trouvé dans le code | — |
| Compression vidéo (FFmpeg)  | aucune occurrence dans le code (seule la compression PNG des captures 0–9 et la qualité JPEG/WebP existent) | — |

## 20. Captures

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Captures — format (`screenshot_format`) | PNG, WEBP  ; PNG, JPG, JPEG, WebP  ; PNG `player_snapshot_<horodatage>.png` dans `Pictures/playerSnaps`  | PNG |
| Captures — inclure les sous-titres (`include_subtitles_in_snapshot`) | on/off | false |
| Captures — modèle de nom (`screenshot_template`)  | texte, variables : `%f` titre/fichier, `%p` position (s), `%Y %m %d`, `%H %M %S`, `%wH %wM %wS %wT` heure murale | `player_snapshot_%Y%m%d_%H%M%S` |
| Captures — qualité JPEG/WebP (`screenshot_quality`) | 1–100  ; 0–100  | 90 |
| Captures — compression PNG (`screenshot_png_compression`) | 0–9  ; entier  | 7 |
| Captures — WebP sans perte (`screenshot_webp_lossless`, si WEBP) | on/off | false |
| Captures — dossier (`last_snapshot_folder_id`)  / (`screenshot_folder_uri`)  | sélecteur de dossier, −1 = aucun  ; URI  | −1 / « » |

## 21. Thermique et batterie — Adaptive Shader Budget 

| Nom | Valeurs / options | Défaut |
|---|---|---|
| ThermalMonitor | Échantillonne la marge thermique toutes les 10 s pendant la lecture | — |
| Budget shader ambiant adaptatif | Marge ≥ 0,80 : sans plafond ; 0,60–0,80 : max 12 ; 0,40–0,60 : max 8 ; < 0,40 : max 4 (Éco) ; toujours ≤ budget configuré par l'utilisateur (ex. 24) | — |
| Bridage Anime4K | Rétrogradation/désactivation quand la marge thermique < 40 % | — |
| Optimisation sondage arrière-plan | Intervalle de sondage de position doublé quand les contrôles sont masqués (−50 % de réveils JNI) | — |
| Sondage des stats | Boucle de 1 s → 2 s quand la lecture est en pause | — |
| Taux de rafraîchissement dynamique | Adapte le taux de rafraîchissement de l'écran au fps de la vidéo (README) | non vérifié (aucun réglage nommé trouvé) |
| Garde thermique automatique pour Anime4K  | Pas de garde thermique automatique dans le code (seul un avertissement textuel en 4K) ; pas de limitation automatique 4K/8K autre que `anime4k_in_4k` off par défaut | — |

## 22. IA (fournisseurs et fonctions) 

| Nom | Valeurs / options | Défaut |
|---|---|---|
| IA activée (`ai_enabled`)  | oui / non | non |
| Fournisseur (`ai_provider`)  | OpenCode, Groq, OpenAI, Anthropic, OpenRouter, Together | OpenCode |
| Clés API par fournisseur  | `ai_opencode_api_key`, `ai_groq_api_key`, `ai_openai_api_key`, `ai_anthropic_api_key`, `ai_openrouter_api_key`, `ai_together_api_key` | « » |
| URL de base OpenAI (`ai_openai_base_url`)  | vide = endpoint officiel OpenAI | « » |
| Modèle sélectionné (par fournisseur) / modèles disponibles  | — | « » / `[]` |
| Renommage de fichiers par IA (`ai_rename_enabled`)  | oui / non | oui |
| Prompt personnalisé de renommage (`ai_custom_rename_prompt`)  | texte | « » |
| Prompt personnalisé global (`ai_custom_prompt_enabled` / `ai_custom_prompt`)  | oui / non ; texte | non / « » |
| Dernière vérification (`ai_last_verified`)  | horodatage | 0 |
| Fournisseurs IA  | OpenAI, Anthropic, Groq, OpenRouter, Together, OpenCode Zen, OpenAI-compatible custom (liste des modèles par fournisseur) | — |
| Intégration IA (hors Play Store)  | catégorie Réglages | — |
| Traduction IA des sous-titres  | voir §8.2 | — |
| Génération de sous-titres par la parole (Whisper)  | expérimental, fournisseurs cloud ou hors-ligne | — |
