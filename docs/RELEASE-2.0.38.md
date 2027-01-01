# Endless Sea 2.0.38 — Abyssplayer devient lisible

## Le défaut

Les sources Abyss (`player.abyssplayer.com`, `abyssplayer.com`, ex-Hydrax)
apparaissaient dans les mesures comme « non livrables » : le pack trouvait bien
la page du lecteur, mais tout lien qu'on en tirait échouait à la lecture.

Ce n'était pas une source morte. C'est un chiffrement, en deux étages :

| Étage | Ce qui est chiffré | Clé | Mode |
|---|---|---|---|
| 1 — la page | le JSON `media` du blob `datas` | `md5("user_id:slug:md5_id")` | AES-256-CTR, IV = 16 premiers octets de la clé |
| 2 — le fichier | **les 64 premiers Kio seulement** | `md5(nom du fichier)` | AES-256-CTR, IV = 16 premiers octets de la clé |

Mesuré boîte par boîte sur un fichier de 388 Mio : `ftyp` (32 o) et `moov`
(4 651 320 o) sont chiffrés, `free` et `mdat` sont **en clair dès l'octet
4 651 352**. La limite n'est donc pas la fin de `moov` — elle est fixe :
**65 536 octets**. Au-delà, un lecteur qui déchiffre « tout » détruit le fichier.

Conséquence : aucun lecteur externe ne peut ouvrir ces liens. Le seul endroit où
le verrou pouvait sauter, c'était le lecteur de l'application.

## Le correctif

Nouveau `player/.../EsAbyssDataSource.kt`, branché dans la chaîne Media3 de
`EsPlayer` :

- il accepte un lien **`esabyss://abyss/<charge>`** (charge = JSON en base64url)
  et laisse passer tous les autres schémas sans y toucher ;
- il refait l'étage 1 quand la charge ne porte pas déjà le blob, l'étage 2
  toujours, choisit la **meilleure qualité** (plus grand label numérique) et
  n'altère que les 64 premiers Kio ;
- les requêtes vers le CDN sont des **`Range`** : le lecteur demande la position
  qu'il veut, jamais le fichier entier.

Le point délicat est le décalage du compteur : en CTR, lire à la position `P`
exige d'avancer le compteur de `P/16` blocs **puis** de jeter `P%16` octets de
flot. Sans cela, la première avance du curseur rendrait des octets faux — c'est
le genre de bug qui « marche au début puis se met à sauter ».

Côté pack (v20 / `1.18.0`), l'extracteur `Abyss` ne fait plus qu'une chose :
relever le blob `datas` de la page et le mettre dans le lien. Aucune requête
supplémentaire à la lecture, aucun déchiffrement en JavaScript.

## Vérification

`work/milly/tools/verifie_abyss_app.js` rejoue en Node **exactement** ce que fait
le lecteur (même charge, même clés, mêmes `Range`, même décalage). Sur les 5
pages Abyss présentes dans les mesures, et sur trois œuvres différentes :

| Page | Qualité | Tête déchiffrée | Queue intacte | Décalage |
|---|---|---|---|---|
| `player.abyssplayer.com/hnDtmYuKhP` | 720p | `ftyp`/`isom` | oui | oui |
| `abyssplayer.com/Wl6XXx9to` | 1080p | `ftyp`/`isom` | oui | oui |
| `abyssplayer.com/rFpyyzP8E` | 720p | `ftyp`/`isom` | oui | oui |
| `player.abyssplayer.com/P06H5GebF` | 1080p | `ftyp`/`isom` | oui | oui |
| `abyssplayer.com/E8fvLknmR` | 1080p | `ftyp`/`mp42` | oui | oui |

« Queue intacte » = à la position 700 000 les octets servis sont déjà en clair et
ne sont pas touchés. « Décalage » = lire à 12 345 donne exactement les mêmes
octets qu'une lecture alignée à 12 336 décalée de 9.

## Limite connue

Ces liens sont **lisibles mais pas téléchargeables** : `ExternalDownload` et
`SourcePriorityEngine` n'acceptent que `http(s)`, donc un lien `esabyss://` est
classé non téléchargeable. Le téléchargement demandera de brancher le même
déchiffrement sur le moteur de téléchargement — c'est un chantier séparé, pas un
effet de bord de celui-ci.
