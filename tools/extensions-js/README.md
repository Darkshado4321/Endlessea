# Extensions en JavaScript

Source de vérité des extensions `.js` publiées sur
`Darkshado4321/endlesssea-extensions`. Contrairement aux `.esx`, ces fichiers
ne demandent ni compilateur, ni toolchain Android, ni clé de signature.

Le répertoire `sources/` contient désormais les **26 catalogues** de l'index
stable v236, et non plus seulement Anime-Sama/CpasMieux. `build.sh` assemble
chaque source avec le runtime partagé ; `_modele.js` reste un gabarit et n'est
jamais produit par un build global. Les fichiers `dist/` sont générés et
ignorés par Git : toute correction doit être faite dans `sources/`.

## `extractors-pack.js`

Portage des 30 extracteurs d'hébergeurs intégrés à l'application
(`BuiltInExtractors.kt`, `BuiltInExtraExtractors.kt`,
`BuiltInExtendedHostExtractors.kt`).

Il ne fournit aucun catalogue : son champ `types` est vide, ce qui le fait
écarter d'Explorer et de la recherche par
`ExtensionRegistry.enabledCatalogExtensions()`, tout en restant visible de
`collectExtractors()`.

Sa priorité est `10`, celle des extracteurs intégrés est `-10`.
`SharedExtractorRegistry` trie par priorité décroissante : le pack passe donc
devant dès qu'il est installé, et la version compilée reste essayée derrière
si le pack échoue. Le renifleur WebView intervient en dernier recours.

**Intérêt** : un hébergeur change son lecteur sans prévenir. Avec les
extracteurs compilés, le correctif impose une republication complète de l'APK.
Ici, une ligne corrigée dans ce fichier, un `git push`, et l'application
propose la mise à jour.

**Limite assumée** : un script ne peut pas lire le User-Agent de
l'application, donc les liens rendus ne portent que `Referer`. Le lecteur
applique son propre User-Agent, ce qui convient aux hébergeurs traités ici.

## Essais

```sh
node test/source-set.mjs     # 26 catalogues, ids uniques, cinq points d'entrée
node test/pack.test.mjs      # logique pure : déballage packer, regex, aiguillage
node test/pack.bridges.mjs   # appels dom() contre les ponts de ../es-js-harness
bash build.sh
node test/manifest.mjs dist/*.js
```

`scope.mjs` vérifie aussi les exports dans QuickJS lorsqu'une installation
locale de `quickjs-emscripten` est disponible.

Aucune dépendance : Node seul suffit.

## Publication

1. Modifier le fichier.
2. Faire passer les deux bancs d'essai.
3. Copier dans `endlesssea-extensions/dist/`, recalculer `sha256` et `size`
   dans `index.json`, incrémenter `version` (racine) et le `version` de
   l'entrée.

Rappel : l'en-tête `// @manifest {...}` et la ligne `// @extractors [...]`
doivent chacune tenir **sur une seule ligne** — `JsProviderEngine` les lit
avec une expression régulière en mode `MULTILINE` où `.` ne franchit pas un
retour à la ligne.

## Contrôle obligatoire avant publication

```sh
node test/manifest.mjs <fichier.js>
```

`ExtensionManifest` (`extensions-api/.../manifest/ManifestModels.kt`) impose
`id`, `name`, `version`, `versionName`, `apiVersion`, déclare `author` comme
un objet `{name,url}` et `description` comme une carte `{"fr":"…"}`.
kotlinx.serialization refuse le manifeste en bloc au moindre écart, et
l'application n'affiche qu'un laconique « invalid .js package ».

Deux paquets ont été publiés ininstallables pour cette raison.

Vérifier aussi que le `version` du manifeste est **identique** à celui de
l'entrée d'`index.json` : sinon l'application compare la version installée à
une version annoncée différente et propose la mise à jour sans fin.

## Portee : export global obligatoire

Evalue comme **module**, un script ne rend pas ses declarations de haut
niveau globales. `JsProviderEngine` teste `typeof getMainPage === 'function'`
et, si le test echoue, rend son repli vide : **succes, 0 resultat, aucune
erreur**. Un catalogue vide sans le moindre message.

Verifie dans un vrai QuickJS :

| mode   | `typeof getMainPage` |
|--------|----------------------|
| global | `function`           |
| module | `undefined`          |

`build.sh` ajoute donc `runtime/es-exports.js` en pied de page. Controle :

```
node test/scope.mjs dist/*.js
```
