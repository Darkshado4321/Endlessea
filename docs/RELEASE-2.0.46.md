# Endless Sea 2.0.46 — les serveurs lents arrivent enfin

Question posée après la 2.0.45 : « Ce 45 s, il y a des serveurs qui se chargent
tard non ? Comment il va faire ». La réponse était dans le code : **il ne les
attendait pas**. Cette version ne cherche pas plus vite, elle arrête de perdre
ce qui arrive après la fenêtre d'attente.

## 1. Le défaut : la fenêtre d'attente *annulait* l'extraction

`loadLinks` enveloppait la collecte des serveurs dans un
`withTimeoutOrNull(35 s)`. À l'expiration, Kotlin **annule** le bloc : la
collecte entière mourait, pas seulement l'attente. Un lecteur qui répondait à la
40ᵉ seconde — cas réel sur des sources qui interrogent cinq hébergeurs l'un après
l'autre — était donc perdu alors qu'il allait livrer. Le filet de sécurité de
45 s fermait ensuite le témoin en annonçant « aucun serveur ».

## 2. Ce qui change

- La collecte vit dans une **tâche fille superviseuse** (`SupervisorJob`). Au
  bout des 35 s, on cesse seulement de l'**attendre** ; elle continue, publie
  chaque serveur **dès son arrivée** et s'arrête d'elle-même.
- Nouvelle carte `extractionEnCours` : la fiche sait, épisode par épisode, si le
  moteur travaille encore.
- `publishLinks` retire le témoin **et** le message d'échec dès qu'un serveur
  arrive : un serveur tardif s'affiche sans relance, sans changer d'épisode.
- Le filet parle maintenant **en deux temps** :
  - à 45 s, si le moteur travaille encore — « Toujours en recherche après 45 s
    — des serveurs répondent lentement, ils s'afficheront dès qu'ils arrivent »
    (le témoin reste) ;
  - à 90 s — « Le moteur cherche encore (90 s) — les serveurs lents restent
    attendus » ;
  - le témoin n'est éteint que si la collecte est réellement terminée.
- Le bloc « aucun lien » ne dit plus « cette source n'a renvoyé aucun serveur »
  quand la collecte tourne : il affiche « La source cherche encore ses
  serveurs… » et laisse le témoin.
- La raison d'un échec reste attachée à l'épisode (`raisonRef`), donc l'écran
  n'affiche plus un message générique après une erreur réelle.

Rien ne change pour les sources rapides : premier serveur affiché, lecture
possible, collecte arrêtée dès qu'il y a de quoi lire dans les langues
proposées.

## 3. Découpage (le plafond de 2 500 lignes tient)

`DetailsViewModel.kt` était repassé au-dessus du plafond vérifié par la CI.
Trois sous-systèmes en sont sortis, sans changer de comportement :

| Nouveau fichier | Contenu |
|---|---|
| `DetailsDeviceFiles.kt` | lecture des fichiers sur l'appareil (téléchargements gérés + SAF) et calcul de la reprise (`ResumeSnapshot`) |
| `DetailsDownloadExtras.kt` | openings/endings téléchargeables, épisode synthétique d'un extra, téléchargement d'une piste de sous-titres |

`DetailsViewModel.kt` : **2 500 lignes** (`scripts/check_kotlin_file_sizes.py`
passe).

## Interfaces : presets, barre du haut adaptée et image de la fiche

- **Presets d'interface** enrichis : **nuvio**, **zangetsu**, **cloudstream**
  (valeurs corrigées vers des ids valides), et deux nouveaux presets
  **Arvio** et **Sozo**.
- **Galerie d'interfaces** dans les réglages : chaque preset affiche un badge
  **Actif** (vert) quand il correspond au profil courant, un badge
  **Par défaut**, un bouton **Défaut** pour choisir le preset par défaut, et
  une bannière **Interface personnalisée** lorsque le profil ne correspond à
  aucun preset.
- **Barre du haut adaptée aux presets** : la barre flottante de la fiche
  adapte son rayon de coin et son rembourrage au style d'interface
  (endless_sea → 24dp, epure_m3 → 18dp, minimal → 14dp).
- **Fiche — image** : un bouton **image** dans la barre flottante ouvre un
  dialog d'aperçu affichant le poster (ou la bannière). Le bouton
  **Télécharger** enregistre l'image dans la galerie (dossier
  `Pictures/EndlessSea`), avec indicateur **Téléchargé**.

## État des sources travaillées en parallèle

- **coflix** : la fiche n'expose aucun `<iframe>` ; le lecteur lit un JSON
  `#cfx-player-config` et interroge `playback/<id>?mode=server&server=<id>`.
  L'extension suit ce chemin (elle le faisait déjà) et **Vidmoly · VF** sort
  désormais en 1440p. Restent hors d'atteinte sur cette fiche : Emmmbed
  (page « vérification de sécurité »), Playmogo (Cloudflare Turnstile), Voe
  (DDoS-Guard), Lecteurvideo (403), Morencius (« embed restricted for this
  domain »).
- Les autres sources de la liste (`frenchstream`, `tubi`, `animegg`,
  `bangbros`, `pornflip`, `turkporno`, `xmoviesforyou`, `samehadaku`,
  `effedupmovies`) gardent leur état documenté dans `RELEASE-2.0.45.md` :
  catalogue rendu en JavaScript, lecteur derrière un challenge, ou 401.

## Vérifications

- `python3 scripts/check_kotlin_file_sizes.py` : aucun fichier de `:app` au-delà
  de 2 500 lignes.
- Compilation et tests : Android CI (workflow `android-ci.yml`) sur ce commit.

## 5. Retour à une base qui compile

La branche `main` contenait depuis la veille un commit de fusion
(`8ea9f6a`, « Fusion 2.0.45 + correctifs ») qui ne compilait pas :
930 erreurs dans le module `app`, une dizaine de symboles référencés mais
jamais committés (`KeywordBlacklist`, `NotificationPrivacy`, `max13g`,
`EsBadgeInput`…), `:core` cassé (`toString(Locale)` inexistant) et un pont mpv
appelé sans ses fonctions. Aucune release ne pouvait en sortir.

La 2.0.46 part donc de la **dernière base vérifiée** (2.0.45, `ce611be9`) et
n'ajoute que le correctif des serveurs lents. Le commit de fusion reste
accessible sur la branche `sauvegarde/fusion-8ea9f6a` : rien n'est perdu, il
suffira de le reprendre fichier par fichier quand ses manques seront comblés.
