# Endless Sea 2.0.2 — intégration de la variante reçue

Cette version fusionne la variante du code reçue en archive avec les corrections
déjà publiées, puis répare tout ce qui ne compilait pas dans cette variante.
La chaîne d'intégration continue est verte de bout en bout : tests unitaires des
sept modules **et** assemblage de l'APK de débogage.

## Ce que la variante apporte

- **Découpage du module applicatif** : la fiche média, le lecteur et les
  préférences sont répartis en modules d'aide dédiés (téléchargement par lot,
  enrichissement, conversions, commandes du lecteur, sous-titres, réglages
  vidéo, palettes) au lieu de quelques fichiers monolithiques.
- **Moteur de providers JavaScript** : les extensions peuvent désormais être de
  simples scripts, avec un pont réseau (requêtes, en-têtes, redirections), un
  état conservé entre les appels et une ligne de manifeste en tête de fichier.
- **Cache média et passerelle de lecture externe** côté lecteur.
- **Système de composants d'interface** partagé.

## Ce qui a été corrigé pendant l'intégration

- **Conflits de fusion** tranchés en gardant les acquis de sécurité : sauvegarde
  désactivée, règles d'extraction de données, politique réseau, en-têtes de
  navigateur au téléchargement, limite de tâches par hôte.
- **Interface de lecture unique** : la variante réintroduisait quatre apparences
  de barre de contrôle ; le rendu unique est conservé.
- **Moteur JavaScript non compilable** : il visait des signatures inexistantes.
  Fiche d'identité, catégories, pagination, détails par saison, requêtes typées
  et amorçage du script ont été réécrits contre l'interface réelle, et la
  détection des scripts, appelée à trois endroits sans jamais être définie, a
  été ajoutée.
- **Bibliothèque du moteur** ramenée à une version compatible avec le
  compilateur et le niveau d'API du projet.
- **Sérialisation JSON de la fiche média** : les échappements perdus dans
  l'archive cassaient l'analyse du fichier ; les listes passent par le
  constructeur JSON.
- **Helpers extraits raccordés** aux types réels (métadonnées publiques,
  identifiant de fiche, erreurs d'exploration, sous-titres externes, indicateur
  thermique, imports manquants).
- **Tests** : le test de bout en bout du moteur, qui dépend d'une bibliothèque
  native, passe en test instrumenté ; le test des commandes du lecteur est
  réécrit contre l'implémentation réelle.
- **Magasin de clés de débogage** ajouté : l'assemblage échouait à la validation
  de signature. Les mises à jour s'installent par-dessus la version précédente.

## Vérifications

- Tests unitaires : les sept modules passent.
- APK de débogage assemblé par l'intégration continue et joint à cette release.
- Aucun `!!` ni appel bloquant dans le code de production.
- Aucune mention d'application tierce dans les sources, la documentation ou les
  notices.

## Extensions

Dépôt à coller dans l'application :
`https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/index.json`
— index v196, 26 extensions en 1.5.6.
