# Audit de la chaîne image (§2 du cahier des charges)

Fait sur `694dd2e`. Objet : établir ce qui agit réellement sur l'image
avant d'ajouter quoi que ce soit.

## Conclusion en une phrase

**Tout le volet « image » adossé à libmpv est inopérant** : la lecture se
fait exclusivement par ExoPlayer (Media3), et libmpv n'est jamais
initialisé. Les réglages HDR, tone mapping, deband et netteté mpv sont
présentés à l'utilisateur, générés, affichés en aperçu — et n'atteignent
jamais le moteur de rendu.

Ce n'est pas une régression introduite récemment : le code n'a jamais eu
d'appelant pour ce chemin.

## Les trois constats, et comment ils ont été établis

### 1. `initializeIfNeeded` n'a aucun appelant

`LibMpvPlayerBridge.initializeIfNeeded(...)` est la seule fonction qui
appelle `MPVLib.create` puis `init`. Une recherche sur l'ensemble du dépôt
ne trouve **aucun** appel.

Le pont est bien instancié (`EsPlayer.kt:86`) et trois méthodes lui sont
adressées — `setSubDelayMs`, `setAudioDelayMs`, `release`. Mais toutes
sortent immédiatement si `initialized` est faux, ce qui est toujours le
cas. `attachSurface` n'est jamais appelé non plus.

La lecture passe donc par `ExoPlayer`, construit juste en dessous
(`EsPlayer.kt:88`).

### 2. `config=no` rend les fichiers de configuration inutiles

`initializeIfNeeded` pose `setOptionString("config", "no")` : même si
libmpv était initialisé, il ne lirait **aucun** `player.conf` ni
`hdr-toys.conf`.

Or `HdrToysConfigGenerator.buildPlayerConf` et `buildHdrToysConf`
produisent précisément ces fichiers. Leur unique appelant est
`PlayerHdrSettingsPart.kt:250`, une boîte intitulée « Aperçu player.conf &
hdr-toys.conf ». Le contenu est donc **affiché à l'utilisateur mais jamais
écrit ni appliqué**.

Conséquence : `tone-mapping`, `target-peak`, `hdr-compute-peak`,
`gamut-mapping-mode`, `inverse-tone-mapping`, `deband` et ses quatre
paramètres, `sharpen`, et toute la chaîne hdr-toys (astra, bottosson, pq,
hlg) sont sans effet.

### 3. Deux shaders livrés sans appelant

`assets/shaders/mpv/cinema_upscale_lite.glsl` et
`cinema_sharpen_rcas.glsl` sont inclus dans l'APK. Aucun code ne les
référence : ni par leur nom, ni par le répertoire `shaders/mpv`.

À distinguer des shaders OpenGL de l'effet « Live Video »
(`live_video_*.glsl`, `sharpen_es2.glsl`, `vertex_es2.glsl`), eux
réellement chargés par `LiveVideoEffect.kt` — ce chemin-là fonctionne, et
reste la seule retouche d'image effective aujourd'hui.

## Ce que ce lot apporte

Les briques nécessaires, pas la promesse :

- `HdrToysConfigGenerator.buildMpvOptions(config, backend)` rend les mêmes
  réglages sous forme de paires applicables par `setOptionString`, seule
  voie compatible avec `config=no`. Un test compare sa sortie à celle de
  `buildPlayerConf` pour que les deux ne divergent pas.
- `RemasterPreset` donne un point d'entrée aux deux shaders orphelins,
  avec dégradation automatique quand `gpu-next` manque et désactivation
  franche sous `mediacodec_embed`, qui court-circuite le rendu GPU.
- `LibMpvPlayerBridge.initializeIfNeeded` accepte désormais ces options et
  ces shaders et les pose avant `init`.

## Ce qui reste à faire, et pourquoi ce n'est pas fait ici

Activer le chemin libmpv demande de router la lecture vers lui : création,
`attachSurface` sur la `Surface` de l'écran lecteur, gestion du cycle de
vie, bascule de repli vers Media3 en cas d'échec, et passage des pistes
audio et sous-titres. C'est un changement de moteur de lecture, pas un
réglage.

Il n'est pas raisonnable de le livrer sans essai sur un appareil réel :
aucun test automatisé ne couvre le rendu, et un défaut y se traduit par un
écran noir plutôt que par une erreur visible en CI.

**Décision proposée** : installer d'abord les natifs mpv à la demande
(release `mpv-natives-0.5.1`, déjà publiée), vérifier la lecture sur
appareil, puis brancher les options et les shaders — qui sont prêts.

## Recommandation immédiate

Tant que le chemin n'est pas actif, les réglages du volet HDR et image mpv
devraient être soit masqués, soit accompagnés d'une mention indiquant
qu'ils exigent le moteur mpv. Les laisser réglables sans effet est la
situation la plus trompeuse des trois.


---

## 5. Correction de cet audit — le debanding et HDR-toys n'ont jamais eu besoin de mpv

**Cette section corrige une erreur des sections précédentes, et le lot de code
qui en avait découlé.**

J'avais conclu que le debanding, le tone-mapping HDR-toys et la netteté
« mpv sharpen » ne passaient que par libmpv, donc qu'ils étaient réglables
sans aucun effet tant que le moteur dormait. J'avais en conséquence grisé huit
contrôles derrière un bandeau « Réglages inactifs — mpv requis ».

**C'était faux.** La vérification complète du chemin montre ceci :

| Maillon | Fichier | Ce qu'il fait |
|---|---|---|
| Préférences | `AppPrefs.kt` | `debanding`, `deband_threshold`, `deband_grain`, `enable_hdr_toys`, `astra_*`, `gamut_mapping_mode` |
| Pont | `PlayerVideoSettingsHelper.kt` | recopie **tout cela** dans `LiveVideoSettings` |
| Uniformes | `LiveVideoEffect.kt` | `uDebandStrength`, `uHdrToneMapMode`, `uGamutMode`, `uAnime4kMode` |
| Shader | `assets/shaders/live_video_es2.glsl` | **implémente réellement** deband, ASTRA, gamut, Anime4K |

Les quatre maillons existent et se tiennent. Ces réglages **fonctionnent sur
le moteur Media3**, sans mpv. En les grisant, j'ai retiré à l'utilisateur des
fonctionnalités qui marchaient.

La vraie condition d'inactivité est tout autre : **le rendu MediaCodec
embarqué**. Le helper le dit sans ambiguïté par ses `if (cfg.mediacodecEmbed)`,
qui remettent à zéro `debandMode`, `hdrToneMapMode`, `hdrBoost` et `gamutMode`.
Le bandeau et les gardes pointent désormais cette condition-là.

### Ce que cela change pour la demande « une alternative à mpv »

Elle est **déjà en place pour l'essentiel**, et c'est le chemin OpenGL :

| Fonction mpv | Équivalent sans mpv | État |
|---|---|---|
| debanding | `uDebandStrength` + seuil + grain | **fait** |
| tone-mapping HDR | ASTRA, BT.2390, Reinhard, Linear | **fait** |
| gamut mapping | Bottosson, Clip, Jedypod | **fait** |
| mise à l'échelle Anime4K | `uAnime4kMode` + paliers | **fait** |
| netteté | `sharpen_es2.glsl` + `uAnime4kStrength` | **fait** |
| shaders `.glsl` quelconques de l'utilisateur | — | **non** : seul le chemin mpv sait charger un shader arbitraire |
| `vf-add`, filtres libavfilter | — | **non** |

Autrement dit, la seule chose que mpv apporterait encore est **l'exécution de
shaders fournis par l'utilisateur** et les filtres libavfilter. Tout le reste
du traitement d'image annoncé dans les réglages est couvert sans lui.

### Leçon

Ma section 2 avait pourtant énoncé la bonne règle — « désactiver un réglage
exige de trier ce qui passe vraiment par le moteur » — et je l'ai appliquée
aux seuls réglages ASTRA EV/ombres, en supposant les autres pour mpv sans
remonter leur chemin jusqu'au shader. **Énoncer la règle ne dispense pas de
l'appliquer à chaque ligne.** Le coût ici : un lot entier qui a dégradé
l'application au lieu de l'améliorer.
