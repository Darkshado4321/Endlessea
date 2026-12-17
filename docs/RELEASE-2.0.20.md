# Endless Sea 2.0.20

Version de correction : la 2.0.18 faisait disparaître des sources sans le dire.

## Régression corrigée

- **Les sources 18+ réapparaissent.** En 2.0.18, le réglage « Afficher les
  sources 18+ » — qui ne concernait jusque-là que la liste des dépôts — est
  devenu un filtre du catalogue, avec « masqué » pour valeur par défaut.
  Résultat : une douzaine d'extensions déjà installées ont disparu de
  l'accueil, d'Explorer et de la recherche, sans message, à cause d'un
  interrupteur que personne n'avait touché.

  Le masquage du catalogue est désormais un réglage **distinct**, qui ne
  masque **rien** par défaut : « Réglages → Dépôts → Masquer les sources 18+ ».
  Mettre à jour ne change plus ce que vous voyez ; c'est vous qui décidez.

- **AdKami n'est plus marqué 18+.** Ce catalogue d'animes était signalé comme
  source adulte dans l'index, à tort.

## Note

Un défaut de version ne doit jamais revenir sur un choix déjà fait par
l'utilisateur — ni sur une absence de choix. C'est la leçon de cette
correction, et la raison pour laquelle le nouveau réglage part de « ne rien
masquer » plutôt que de l'inverse.
