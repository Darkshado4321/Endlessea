# Étude de Stremio — protocole d'extensions distantes

État de lecture : 22 décembre 2026. Sources principales : protocole et schémas
officiels du `stremio-addon-sdk`, plus l'organisation publique de Stremio Web.

- https://github.com/Stremio/stremio-addon-sdk/blob/master/docs/protocol.md
- https://github.com/Stremio/stremio-addon-sdk/blob/master/docs/api/README.md
- https://github.com/Stremio/stremio-addon-sdk/blob/master/docs/api/responses/manifest.md
- https://github.com/Stremio/stremio-addon-sdk/blob/master/docs/api/responses/stream.md

## 1. Différence fondamentale avec Endless Sea

Une extension Endless Sea est aujourd'hui surtout un `.esx` exécuté dans
l'application. Une extension Stremio est un **service HTTP déclaratif** : le
client lit `manifest.json`, puis appelle des routes JSON normalisées :

- `/catalog/{type}/{id}.json` ;
- `/meta/{type}/{id}.json` ;
- `/stream/{type}/{videoId}.json` ;
- `/subtitles/{type}/{videoId}.json`.

Le serveur distant ne reçoit aucun accès au stockage, à la base Room ou au
processus Android. Cette séparation réduit fortement le risque d'une extension
tierce, au prix d'une dépendance au serveur qui l'héberge.

**Décision :** ne pas remplacer les `.esx`, utiles aux parseurs locaux et au
mode hors ligne. Ajouter plus tard un transport HTTP compatible Stremio comme
**deuxième famille d'extensions**, conformément à ce que notre documentation
d'architecture annonçait déjà.

## 2. Les mécanismes réellement utiles

### 2.1 Manifeste de capacités précis

Stremio ne se contente pas d'une liste générale de fonctionnalités. Chaque
ressource peut déclarer les types pris en charge et les préfixes d'identifiants
acceptés. Un fournisseur de flux IMDb peut, par exemple, déclarer uniquement
`stream + movie/series + idPrefix tt`.

Endless Sea sait déjà déclarer les types, catégories et capacités, mais ne
route pas encore les demandes selon un couple **ressource + type + famille
d'identifiant**.

**À retenir :** ajouter au futur transport distant une matrice de capacités,
sans alourdir immédiatement le contrat `.esx`.

### 2.2 Identifiant canonique partagé

Plusieurs addons Stremio peuvent répondre au même identifiant IMDb. Le catalogue
peut venir d'un addon, les métadonnées d'un autre, les flux de plusieurs autres
et les sous-titres d'un dernier.

Endless Sea garde surtout des identifiants préfixés par la source. Les
`externalIds` (TMDB, AniList, MAL…) existent, mais ne sont pas encore une clé de
routage générale.

**À retenir :** construire une identité canonique séparée de l'identifiant de
source. C'est le préalable à une vraie recherche de serveurs multi-extension,
sans recherche textuelle fragile.

### 2.3 Plusieurs fournisseurs interrogés en parallèle

Stremio demande les flux à tous les addons compatibles. Chaque réponse contient
une liste, puis le client agrège les résultats. Endless Sea possède déjà une
meilleure granularité à l'intérieur d'une extension avec `loadLinksFlow`, mais
la fiche commence encore par sa source d'origine et n'appelle les extracteurs
partagés qu'en repli.

**À retenir pour le chantier final de fiabilité :** interroger en parallèle les
fournisseurs compatibles avec l'identifiant canonique, afficher chaque lien dès
son arrivée, dédupliquer, puis classer par santé, langue et qualité.

### 2.4 Indications attachées au flux

Un flux Stremio peut fournir :

- des en-têtes de requête via `proxyHeaders` ;
- `notWebReady`, pour signaler qu'une lecture directe est inadaptée ;
- `bingeGroup`, signature permettant de reprendre le même type de flux à
  l'épisode suivant ;
- nom de fichier, taille et empreinte vidéo pour retrouver les sous-titres ;
- restriction géographique.

Endless Sea transporte déjà les en-têtes dans `VideoLink`, mémorise le serveur
principal d'un titre et sait classer les serveurs. Il lui manque surtout une
signature de continuité explicite et des informations de validation du flux.

**À retenir :** étendre les métadonnées de lien uniquement lorsque le chantier
de validation réelle commencera ; ne pas créer maintenant des champs sans
producteur.

## 3. Ce qu'il ne faut pas copier

- IPFS, Usenet et archives multi-volumes : hors de notre besoin actuel.
- Le modèle « une réponse HTTP complète par addon » : notre flux progressif est
  préférable pour afficher les serveurs rapides sans attendre les autres.
- Les événements `player`/`library` envoyés aux addons : ils exposent l'activité
  de visionnage. Notre suivi doit rester local ou explicitement autorisé.
- La confiance implicite dans un flux parce qu'il figure dans une réponse JSON :
  cela ne prouve pas qu'il joue réellement, défaut précisément visé par notre
  chantier final.

## 4. Plan retenu

### Avant la release finale

1. Terminer les fonctionnalités et correctifs déjà engagés.
2. Conserver `loadLinksFlow` et le classement de santé existants.
3. Lors du chantier final : validation légère réelle, démarrage au premier flux
   valide, collecte parallèle, repli automatique et diagnostic contextuel.

### Après stabilisation du moteur

1. Modèle `RemoteAddonManifest` limité à `catalog`, `meta`, `stream`,
   `subtitles`.
2. Client HTTP sans exécution de code distant, limites de taille et délais.
3. Adaptateur Stremio vers les modèles Endless Sea.
4. Identité canonique (`imdb`, `tmdb`, `anilist`, etc.) et routage par capacités.
5. Installation par URL de manifeste avec avertissement de confidentialité.

## 5. Conclusion

La meilleure idée de Stremio n'est pas son interface : c'est la séparation
entre **catalogue, métadonnées, flux et sous-titres**, chacun pouvant venir d'un
fournisseur différent sans exécuter son code dans l'application.

Pour la release en cours, le gain immédiat vient toutefois de notre chantier de
fiabilité, pas de l'ajout précipité d'un nouveau protocole. La compatibilité
Stremio doit être construite sur un moteur de flux déjà capable de vérifier,
classer et remplacer proprement les serveurs.
