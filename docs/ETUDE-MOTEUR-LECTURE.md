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
