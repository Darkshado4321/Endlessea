# Endless Sea 2.0.44 — « 0 Mo » n'existe plus, et les serveurs ne mentent plus

Cette version suit la 2.0.43. Elle corrige deux choses vues à l'écran :
« Sendvid 0 Mo » sur Anime-Sama et les serveurs affichés en double.

## 1. « Sendvid 0 Mo » — la sonde de taille n'avait jamais tourné

`tailleFichier` (moteur des extensions) appelait `JSON.parse(headersFor(url))`
alors que `headersFor` rend **un objet**, pas une chaîne JSON. La ligne levait
une `SyntaxError` aussitôt attrapée par le `catch` du dessous : la sonde
renvoyait toujours `null`, donc **aucun extrait n'était jamais écarté** et un
MP4 de 36 789 octets (SendVid sur Anime-Sama : cinq secondes de démonstration)
passait pour le flux de l'épisode.

| Correctif (canal extensions v168) | Effet |
|---|---|
| `headersFor()` utilisé tel quel | la sonde `Range: bytes=0-0` tourne enfin |
| `Referer` du lien (au lieu du fichier lui-même) | plus de faux « lien mort » sur les CDN protégés (dirtyship, doeda) |
| taille lue seulement sur `200`/`206` et seulement si le type est `video/*` | une page d'erreur de 9 octets ou un manifeste de 952 octets ne passent plus pour un extrait |
| `Content-Length` ignoré sur un `206` sans `Content-Range` | plus de « 1 ko » sur un épisode entier |
| boucles `/vp/<n>/p320-180.mp4` écartées | EroticTube : 12 serveurs → 1 (le vrai flux de 204 867 ko) |
| liens répondant 404/410 écartés | FapGoat : 15 serveurs → 2 (720p 116 Mo, 1080p 225 Mo) |

## 2. Les serveurs « redondants »

Même fichier, deux jetons d'autorisation différents : EroticTube publiait
`…/1769668996.mp4?utc=A` et `…/1769668996.mp4?utc=B`, affichés comme deux
serveurs. `utc`, `cdn`, `md5`, `secure` rejoignent la liste des paramètres qui
n'identifient pas un fichier ; le doublon disparaît.

## 3. L'affichage de la taille

`formatVideoSize` arrondissait au mégaoctet : tout fichier sous 0,5 Mo
s'affichait « 0 Mo ». Sous le mégaoctet, l'écran affiche maintenant des
kilo-octets (« 34 Ko »). Une taille inconnue garde son libellé « Taille non
annoncée » — on ne formate que ce qui est réellement mesuré.

## Mesures (harnais `essai_multi`, 26 sources, 3 fiches chacune)

| Source | Avant | Après |
|---|---|---|
| erotictube | 37 liens, 6 vérifiés | **3 liens, 3 vérifiés** |
| fapgoat | 75 liens, 10 vérifiés | **10 liens, 10 vérifiés** |
| animesama | SendVid 36 ko compté comme serveur | SendVid écarté, Vidmoly conservé |
| dirtyship | 2 liens (sonde aveugle) | 2 liens, 2 vérifiés |
| doeda | 3 liens | 3 liens, 3 vérifiés |
| freeporno | 3 liens | 3 liens, 3 vérifiés |

Aucune source n'a perdu ses liens : badtv passe même de « vide » à 7 liens
vérifiés, et al4a de 3 à 8.
