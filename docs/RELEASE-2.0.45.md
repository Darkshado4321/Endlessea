# Endless Sea 2.0.45 — SendVid reste un serveur, et les « sans serveur » reculent

Suite directe de la 2.0.44, après un retour précis : « Sendvid n'est pas un
serveur ? Je crois qu'il marche mais il y a juste des bugs » et « dans les
extensions vérifiées, il y a beaucoup qui n'ont pas de serveur ou manquantes ».

## 1. SendVid n'est plus écarté

La 2.0.44 écartait les fichiers mesurés sous 900 ko en les traitant d'extraits.
C'était trop brutal : un fichier court reste un fichier. Le filtre par la taille
est **supprimé** ; seuls les vrais signes d'aperçu restent écartés (boucles
`/vp/<id>/p320-180.mp4`, dossiers `preview/tmb/sample`, hôtes publicitaires).
SendVid réapparaît donc dans la liste d'Anime-Sama, à côté de Vidmoly.

Quand un fichier direct mesure moins de deux mégaoctets pour un épisode de plus
de deux minutes, la ligne l'indique désormais — « extrait probable, pas l'épisode
entier » — sans retirer le serveur : l'utilisatrice voit la mesure et décide.

## 2. « Beaucoup sans serveur » : six causes distinctes corrigées

Mesuré source par source sur les 131 extensions vérifiées (`diagnostic_rapide.js`,
une fiche par source, écriture au fil de l'eau) : **119 OK / 130** au départ.

| Cause | Sources débloquées | Correctif |
|---|---|---|
| Abyssplayer ignoré (le lecteur chiffre son blob) | banglaplex, et toute fiche dont le lecteur est `abyssplayer.com` | l'extension passe la page à l'application sous la forme `esabyss://abyss/…`, qu'`EsAbyss` sait déjà déchiffrer ; le lien était en plus rejeté comme « difforme » par le filtre d'URL |
| NHPlayer (base64 dans `data-id`) | animeidhentai | décodage `<url mp4>\|<expiration>\|<signature>` |
| Flux RSS pris pour un épisode | hentaivideo | `makeEpisode` refuse `/feed`, `?feed=`, `/rss/` |
| Lecteur `.php` avec vignette en paramètre | fyptt | l'extension d'image se lit sur le **chemin**, plus sur la requête (deux endroits : `isNoiseUrl`, `embedUrlsFrom`) |
| Entités HTML dans les `iframe` | fyptt et clones | `&#038;` → `&` avant résolution |
| Doublons de jetons d'autorisation | erotictube | `utc`, `cdn`, `md5`, `secure` sortis de la clé de fichier |

## 3. Ce qui reste ouvert, dit franchement

| Source | Constat mesuré |
|---|---|
| bangbros, pornflip, turkporno | lecteur monté en JavaScript (`w3play.cdnly.pics` : jeton `player-session`, API non publiée) — rien à lire dans le HTML |
| coflix, frenchstream | 0 lecteur dans le HTML : ces sites posent leur iframe en JavaScript. L'application tente la page rendue avant de conclure |
| effedupmovies, animegg, tubi | catalogue : `effedupmovies` répond 401 avec un défi JS, les deux autres ne rendent pas de cartes dans le harnais |
| xmoviesforyou | la fiche ne publie qu'une redirection publicitaire (`adtng.com`) |
