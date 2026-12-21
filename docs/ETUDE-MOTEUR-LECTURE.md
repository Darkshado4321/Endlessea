# Remplacer mpv — étude et décision

## 0. Pourquoi mpv « ne marche pas trop »

Il ne marche pas **du tout**, et pas à cause d'un réglage.

```
$ grep -rn "initializeIfNeeded" --include=*.kt .
player/.../LibMpvPlayerBridge.kt:74:    fun initializeIfNeeded(   <- la définition
player/.../MpvRuntimeStatus.kt:9:  * `initializeIfNeeded` n'ayant aucun appelant.
```

Un seul résultat en dehors d'un commentaire : **la déclaration elle‑même**.
`MpvRuntimeStatus` n'est référencé que par son propre fichier de test.

Conclusion : **mpv n'a jamais décodé une seule image dans cette
application**. Tout est là — téléchargement des bibliothèques natives à la
demande, `LOAD_ORDER` des neuf `.so`, installation dans
`filesDir/mpv/<abi>/`, construction des options par `buildMpvOptions()` — et
rien ne l'appelle. C'est une chaîne complète branchée sur un interrupteur
qui n'existe pas.

Cela change la nature de la demande. Il ne s'agit pas de remplacer un moteur
décevant par un meilleur : il s'agit d'en brancher un **premier**.

Et cela disqualifie d'emblée les quatre forks de mpv de la liste
(`mpvRx`, `REX-Player`, `Mpv-infinity`) : ils corrigent des défauts de mpv
que nous n'avons jamais pu rencontrer. Notre problème n'est pas la qualité
de mpv, c'est son intégration — et aucun fork ne la fournit pour une
application tierce.

## 1. Ce que nous avons déjà, et qu'il ne faut pas jeter

L'audit d'image (`docs/AUDIT-IMAGE.md` §5) a établi que la chaîne OpenGL
maison est **complète et fonctionnelle, sans mpv** :

| Traitement | État | Où |
| --- | --- | --- |
| Debanding (force, seuil, grain) | fait | `live_video_es2.glsl` l.14, 56 |
| Tone mapping HDR (4 modes) | fait | l.15, 135 |
| Gamut (3 modes) | fait | `uGamutMode` |
| Anime4K | fait | `uAnime4kMode` |
| Netteté / RCAS | fait | `sharpen_es2.glsl` |
| Bloom, scanlines, vignette | fait | l.16 |
| Shaders `.glsl` fournis par l'utilisateur | **manque** | — |
| Filtres libavfilter | **manque** | — |

Autrement dit : le **rendu** est déjà à nous et ne dépend pas du moteur. Ce
qu'un moteur doit apporter, c'est le **décodage** — et c'est exactement là
que Media3 seul est limité.

## 2. Les candidats

### libVLC (`videolan/vlc-android`)
Vrai moteur complet, très robuste. Mais il **remplace** la surface de rendu
et possède sa propre pile de filtres : notre chaîne OpenGL, nos effets, nos
gestes, notre HUD seraient à refaire ou à abandonner. L'AAR pèse lourd (tous
les ABI). C'est l'option « on change d'application », pas « on change de
moteur ». Contraire à la consigne « même rendu, mêmes fonctionnalités ».

### Kodi, Jellyfin
Écosystèmes, pas bibliothèques. Jellyfin‑android **intègre** ExoPlayer et
libVLC plutôt que de fournir un moteur. Rien à embarquer.

### Les petits lecteurs (`pureframe`, `NekoVideo`, `moneytoo/Player`, `iris`, `only_player`)
Tous construits sur Media3/ExoPlayer, souvent avec les décodeurs FFmpeg en
plus. Ils confirment le choix d'architecture dominant mais n'offrent rien à
réutiliser directement.

### NextPlayer / **NextLib** — retenu
`anilbeesetti/nextplayer` est un lecteur Media3 réputé pour lire « tout ».
Son secret est extrait dans une bibliothèque publiée sur Maven Central :
**`io.github.anilbeesetti:nextlib-media3ext`**.

Ce qu'elle ajoute à Media3 :

- **Décodeurs vidéo logiciels FFmpeg** : H.264, HEVC, VP8, VP9, et **AV1 via
  dav1d** — donc les fichiers que le décodeur matériel du téléphone refuse
  passent quand même.
- **Décodeurs audio FFmpeg** : AC3, EAC3, **DTS (dca)**, **MLP/TrueHD**,
  ALAC, AMR, Vorbis, Opus, FLAC… C'est le gros point faible de Media3 nu,
  et la principale raison pour laquelle on voulait mpv.
- **Sous‑titres ASS/SSA par libass** : styles, positionnement, animations,
  karaoké, polices attachées au Matroska. Media3 ne fait qu'une
  approximation textuelle des ASS. Pour de l'animé sous‑titré, c'est **la**
  différence visible.
- PGS, VobSub, DVB (sous‑titres image).
- `MediaInfoBuilder` et `MediaThumbnailRetriever` : informations de piste et
  vignettes de prévisualisation par FFmpeg.

Et surtout, le mode de branchement est une simple fabrique de rendus :

```kotlin
val renderersFactory = NextRenderersFactory(context)
    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
ExoPlayer.Builder(context).setRenderersFactory(renderersFactory).build()
```

`EXTENSION_RENDERER_MODE_ON` signifie : *le matériel d'abord, FFmpeg en
secours quand le matériel ne sait pas*. C'est précisément la politique qu'on
veut, et elle se décide par un réglage.

## 3. Pourquoi c'est supérieur à mpv **pour nous**

| Critère | mpv (tel qu'intégré) | NextLib |
| --- | --- | --- |
| Fonctionne aujourd'hui | non, zéro appelant | oui, 3 lignes |
| Distribution | release GitHub maison, 9 `.so` téléchargés au premier lancement | dépendance Maven Central, dans l'APK |
| Garde notre chaîne OpenGL | non, mpv rend lui‑même | **oui**, Media3 reste la source, notre `SurfaceTexture` reste en place |
| Garde HUD, gestes, 20 outils, égaliseur | non, à refaire | **oui**, inchangés |
| ASS complet | oui | oui (même libass) |
| DTS / TrueHD | oui | oui |
| AV1 logiciel | oui | oui (dav1d) |
| Shaders `.glsl` arbitraires | oui | non — mais notre chaîne GL peut les charger, c'est du ressort du rendu, pas du moteur |

La seule capacité réellement perdue est l'interpréteur de shaders mpv ; or
nous avons déjà un pipeline GLSL à nous, qui est le bon endroit pour lire un
`.glsl` utilisateur. Ce n'est pas une raison d'embarquer un moteur entier.

## 4. Le prix à payer

`nextlib-media3ext` est versionné **conjointement avec Media3** : la plus
ancienne version publiée est `1.7.1-0.9.0`, la plus récente
`1.12.0-rc01-0.20.0`. Le projet est aujourd'hui sur **media3 1.5.1**.

Adopter NextLib impose donc de **monter Media3 de 1.5.1 à au moins 1.7.1**.
C'est une mise à jour transversale (le lecteur, le téléchargement, la
session média) à faire seule, dans son propre commit, validée par la CI
avant d'ajouter quoi que ce soit.

## 5. Plan retenu

1. Monter `media3` 1.5.1 → 1.7.1 seul. CI verte exigée.
2. Ajouter `nextlib-media3ext` et brancher `NextRenderersFactory` derrière un
   réglage à trois états, qui reprend la sémantique de la bibliothèque :
   *matériel seul* / *FFmpeg en secours* (défaut) / *FFmpeg prioritaire*.
3. Brancher `FfmpegSubtitleExtractorsFactory` + `withFfmpegSubtitles` pour
   l'ASS par libass, en passant **la même** fabrique de sources de données
   que le lecteur, afin que les en‑têtes HTTP et l'authentification des
   extensions s'appliquent aussi aux sous‑titres externes.
4. Remplacer `PlaybackEngineChoice.PLAYER` (« Lecteur avancé », qui désigne
   aujourd'hui un chemin mort) et retirer le téléchargement des natifs mpv —
   **sans supprimer la release `mpv-natives-0.5.1`**, dont des versions déjà
   installées dépendent.
5. Afficher dans les réglages le moteur **réellement** utilisé et le
   décodeur retenu pour la piste en cours, par cohérence avec la règle « un
   réglage doit montrer son effet ».

---

# 6. Ce qui a été construit (suite)

L'utilisateur a précisé : **ce n'était pas Anime4K seul**, les autres
shaders ne marchaient pas davantage. C'est exact, et pour deux raisons
distinctes qu'il faut séparer.

## 6.1 Deux causes, pas une

**Les fichiers de `assets/shaders/mpv/` visaient libmpv.**
`cinema_sharpen_rcas.glsl` et `cinema_upscale_lite.glsl` sont corrects et
dans le bon format. Ils n'ont simplement jamais été chargés, puisque le
seul code capable de les lire était celui de libmpv, jamais initialisé.
Deux fichiers irréprochables, utilisés par personne.

**Les effets du gros `live_video_es2.glsl` tournaient, mais en une passe.**
Ils produisaient donc une approximation, structurellement. Dans les trois
cas qui comptent, la séparation en passes *est* l'algorithme :

| Traitement | Pourquoi une passe ne suffit pas |
| --- | --- |
| Anime4K | la restauration lit le gradient de ses **voisins** : il faut une carte de traits déjà complète |
| FSR | RCAS doit opérer **à la résolution de sortie**, sur une image déjà reconstruite par EASU |
| Debanding | il faut mesurer la planéité **avant** de décider où lisser, sinon on ne distingue pas une bande large d'une texture fine |

## 6.2 L'exécuteur

`MpvShaderRuntime` exécute les plans. On pourrait croire qu'il suffit
d'émettre un `GlEffect` Media3 par passe, puisque chaque effet possède
déjà sa cible de rendu. C'est faux, à cause de `BIND` : la chaîne de
Media3 est **linéaire**, chaque étape ne reçoit que la sortie de la
précédente. Or la restauration Anime4K relit à la fois l'image d'origine
et la carte de traits calculée deux passes plus tôt. D'où le registre de
textures nommées.

Ce code ne peut pas être vérifié par la CI — il demande un vrai pilote.
Il est donc écrit pour échouer **visiblement mais sans casse** : toute
erreur de compilation ou de framebuffer désactive la chaîne entière et
laisse passer l'image intacte, et la raison est conservée pour
l'affichage. Tout ou rien, parce qu'une chaîne amputée d'une passe ne
donne pas « un peu moins d'effet » : elle donne un rendu faux, les passes
suivantes lisant une texture jamais écrite.

## 6.3 La bibliothèque

| Shader | Passes | Principe |
| --- | --- | --- |
| Anime4K — Restauration | 2 | Sobel, puis resserrage vers l'extrême le plus proche (pas de halo) |
| Anime4K — Agrandissement ×2 | 2 | moyenne **le long** du trait, puis affinage à la résolution doublée |
| FSR | 2 | EASU à noyau orienté vers l'écran, puis RCAS |
| Debanding | 2 | planéité sur trois rayons, lissage en anneau, puis tramage |

Le tramage de la dernière n'est pas une coquetterie : un dégradé
parfaitement lissé se requantifie sur un écran 8 bits et les bandes
reviennent. Un bruit d'amplitude inférieure au pas de quantification est
la seule façon d'y échapper.

## 6.4 L'import

`UserShaderStore` accepte vos propres `.glsl`. C'est le seul sens dans
lequel « plus puissant que mpv » veut dire quelque chose : même langage,
même format, mais dans un lecteur qui garde son interface, ses gestes et
son égaliseur. Le contenu est analysé **avant** d'être écrit — un fichier
incompris n'entre pas dans la liste, où il figurerait comme actif tout en
ne faisant rien.

## 6.5 Ce qui reste

1. Brancher `MpvShaderRuntime` dans `LiveVideoEffect` et exposer la
   sélection dans les réglages, avec aperçu avant/après.
2. Monter Media3 1.5.1 → 1.7.1, seul, CI verte exigée.
3. Ajouter NextLib : décodeurs FFmpeg (DTS, TrueHD, AV1 dav1d) et
   sous-titres ASS par libass.
4. Retirer le chemin mpv mort — **sans supprimer** la release
   `mpv-natives-0.5.1`, dont des installations existantes dépendent.
