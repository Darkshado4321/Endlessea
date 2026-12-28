# Passe Unslop — Endless Sea

Méthode adaptée de **unslop** par Damir Sokolovsky
([heydamir/unslop](https://github.com/heydamir/unslop)), sous licence CC BY 4.0.

## Direction

- **Caractère :** cinémathèque calme, précise et dense.
- **Monde :** affiches, bannières et progression de lecture — pas des effets décoratifs abstraits.
- **Couleur :** portée principalement par les médias ; chrome neutre et accent réservé à l’action principale.
- **Moment fort :** un carrousel ou une bannière de contenu, jamais plusieurs halos concurrents.
- **Détail distinctif :** regroupement clair par source et catalogues propres à chaque site.

## Audit

### Corrigé dans la passe initiale

- Le preset par défaut mettait simultanément en avant verre liquide, pilule flottante,
  cartes vitrées et historique décoratif : trop de matériaux concurrents.
- Le chrome par défaut portait davantage la personnalité que les affiches.
- Les téléchargements en cartes ajoutaient des surfaces alors qu’une liste dense est
  plus lisible pour une tâche utilitaire.
- L’exploration en grille mélangeait les sources ; les rangées par source donnent une
  hiérarchie plus utile et propre au produit.
- Plusieurs moteurs de recherche renvoyaient des taxonomies comme si elles étaient des
  fiches. Les chaînes, genres, interprètes et studios ont maintenant leur comportement.

### Direction appliquée au preset par défaut

- surface minimale et navigation flottante discrète ;
- contenu média comme source principale de couleur ;
- carrousel cinématographique unique ;
- fiche en bannière continue ;
- historique régulier, sans matériau supplémentaire ;
- téléchargements en liste dense ;
- exploration regroupée par source;
- barre flottante à ombre courte, bordure neutre et mouvement sans rebond;
- espace réservé sous le contenu et les messages afin que la barre ne masque plus la dernière action;
- variantes orbe et verre débarrassées de leurs dégradés concurrents;
- résultats chaîne, genre, interprète et studio rendus comme des destinations compactes, plus comme des affiches vides.

Les variantes verre, liquide, aurore et néon restent disponibles comme choix explicites.
Elles ne sont pas supprimées : la personnalisation existante est conservée et le preset
par défaut devient simplement plus intentionnel.

## Prochaines passes

1. normaliser les rayons, espacements et hauteurs des composants partagés ;
2. réduire les graisses 700–900 et les capitales décoratives hors métadonnées ;
3. vérifier les contrastes des textes secondaires dans les variantes verre ;
4. remplacer les animations permanentes non informatives par une transition courte ;
5. contrôler chaque écran principal sur téléphone, tablette et TV avant release.
