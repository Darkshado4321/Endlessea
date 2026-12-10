# Écrire une extension Endless Sea en JavaScript

Un fichier `.js`, cinq fonctions, aucune compilation. Modèle prêt à copier :
`sources/_modele.js` (107 lignes, dont la moitié de commentaires).

## Les trois règles qui comptent

### 1. La ligne de manifeste

Première ligne du fichier, **sur une seule ligne**, sinon le paquet est refusé
sans explication utile :

```js
// @manifest {"id":"dev.endlesssea.ext.monsite","name":"Mon Site","version":1,"versionName":"1.0.0","apiVersion":1,…}
```

Pièges déjà rencontrés :

| champ | type attendu | erreur fréquente |
|-------|--------------|------------------|
| `author` | objet `{name, url}` | une chaîne → paquet rejeté |
| `description` | carte `{"fr":…,"en":…}` | une chaîne → paquet rejeté |
| `versionName` | chaîne, **obligatoire** | oubliée → paquet rejeté |
| `version` | entier | doit être **identique** à celle de `index.json` |

Contrôle : `node test/manifest.mjs dist/monsite.js`

### 2. Les fonctions sont globales

Elles sont déclarées au premier niveau du fichier. `build.sh` ajoute
automatiquement un pied de page qui les expose sur `globalThis` : sans lui,
l'application ne les voit pas et renvoie un catalogue vide **sans erreur**.

Contrôle : `node test/scope.mjs dist/monsite.js`

### 3. Tout passe par JSON

L'application et le script échangent uniquement du texte JSON. Les formes
attendues :

```js
getMainPage → { items: [SearchItem], page: 1, hasNextPage: true }
search      → idem
load        → { id, url, title, synopsis, posterUrl, type, seasons: [...] }
loadLinks   → [ VideoLink ]
```

`SearchItem` : `id`, `title`, `url`, `posterUrl`, `type`
(`MOVIE`/`SERIES`/`ANIME`), et en option `year`, `genres`, `audioLangs`.

## La bibliothèque `ES`

Ajoutée automatiquement par `build.sh` ; c'est elle qui évite d'écrire
le gros du code.

| appel | rôle |
|-------|------|
| `ES.http.get(url, referer)` | page HTML ; ne lève jamais sur un 403 |
| `ES.http.getFull(url, referer)` | `{ code, finalUrl, headers, body }` |
| `ES.http.postForm(url, form, referer, extra)` | formulaire |
| `ES.http.postJson(url, objet, referer)` | JSON |
| `ES.doc(html, base)` | sélecteurs CSS : `.select()`, `.first()`, `.text`, `.attr()` |
| `ES.hex.encode / decode` | transporte `data` entre `load` et `loadLinks` |
| `ES.resolveAll(urls, referer)` | **passe les hébergeurs aux 30 extracteurs intégrés** |
| `ES.tmdb.enrich(titre, année)` | affiche, synopsis, genres de secours |
| `ES.mirrors.resolve(...)` | domaines de repli quand le site déménage |
| `ES.log(msg)` | visible dans Diagnostics (depuis 2.0.4) |

Aussi disponibles sans préfixe : `setting(clé, défaut)`, `encodeUrl`,
`decodeUrl`, `atob`, `btoa`.

## Le cycle de travail

```bash
bash build.sh monsite            # assemble runtime + source -> dist/monsite.js
node test/manifest.mjs dist/monsite.js
node test/scope.mjs    dist/monsite.js
node test/live2.mjs    monsite   # banc d'essai Node, requêtes réelles
```

Puis, **avant toute publication**, le vrai moteur de l'application :

```bash
java -cp "probe.jar:…" ProbeKt dist/monsite.js 'await getMainPage(1, "films")'
```

Cette dernière étape n'est pas facultative : Node n'est pas QuickJS, et c'est
exactement cet écart qui a coûté quatre allers-retours sur CpasMieux.

## Publier

1. Copier `dist/monsite.js` dans `esx-pub/dist/`
2. Dans `index.json` : incrémenter `version` de l'index, ajouter l'entrée avec
   `kind: "JS"`, `apkUrl` vers le `.js`, `sha256` et `size` recalculés
3. `git push` — l'application propose la mise à jour

Aucune clé de signature, aucun Gradle, aucun APK. C'est tout l'intérêt de la
voie JS : un `.js` n'a pas de certificat, donc il s'installe même par-dessus
une extension `.esx` dont la clé d'origine est perdue.

## Ordre de grandeur

| extension | Kotlin | JavaScript |
|-----------|--------|------------|
| modèle minimal | ~250 lignes + Gradle | **107 lignes** |
| CpasMieux | 403 | 414 |
| Anime-Sama | 1 202 | 946 |

À peu près le même volume de code métier — mais sans module Gradle, sans
chaîne de compilation, sans keystore, et avec une boucle d'essai de quelques
secondes au lieu d'une demi-heure de CI.

## Ce qui reste délicat

Ce n'est pas le JavaScript qui est difficile, ce sont **les sites** :

- ils changent de sélecteurs sans prévenir (vostfree et muiflix sont morts
  ainsi) ;
- ils changent de protocole — Anime-Sama est passé le 12/11/2026 de
  `episodes.js` à des repères `lien:<n>` résolus par une API à jeton ;
- ils changent de domaine (d'où `ES.mirrors`) ;
- certains ajoutent Cloudflare (hqporner répond 403).

L'écriture prend une heure ; c'est l'enquête sur le site qui prend le temps.
