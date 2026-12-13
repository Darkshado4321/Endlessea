# Endless Sea 2.0.18

Version consacrée aux retours sur la 2.0.17.

## Corrections

- **Bande-annonce : l'image revient.** Le lecteur intégré n'ouvre plus sa propre
  fenêtre de dialogue. Une fenêtre de dialogue est translucide, et une surface
  vidéo se compose *sous* elle : on entendait le son sans jamais voir l'image.
  Le lecteur est maintenant un calque de la fiche elle-même, comme le lecteur
  principal qui, lui, a toujours fonctionné. Le geste « retour » le ferme.
- **Retirer une fiche de la bibliothèque.** L'onglet « Par défaut » n'offrait
  aucun moyen de retirer un titre : la fonction existait, mais n'était appelée
  que depuis un écran qui n'est plus affiché. Appui long sur une fiche →
  « Retirer de la bibliothèque ».
- **« Pas de serveur » dans toutes les extensions.** Un `catch` d'extension
  avalait le défi Cloudflare au lieu de le laisser remonter, et le type de
  l'exception se perdait à la frontière entre le moteur JavaScript et l'app :
  la vérification n'était jamais proposée. Les deux maillons sont réparés.
- **Anime-Sama.** Le site a déménagé sur `anime-sama.tv` ; l'ancien domaine
  rendait une page de transfert sur *toutes* ses adresses, y compris l'API.
  L'extension suit le déménagement.
- **Diagnostic des lecteurs.** Le journal confondait « aucun extracteur pour
  cet hôte » et « un extracteur existe mais n'a rien rendu ». Il les distingue
  désormais (`extracteur-absent` / `extracteur-muet`) : sans cela, on cherche à
  écrire un extracteur qui est déjà là.

## Changements demandés

- **Recherche et tirage au hasard déplacés.** Ils quittent les rangées de
  l'accueil pour l'écran « Tout voir », où l'on vient justement chercher un
  titre dans une longue liste. Le compteur reste sur la rangée.
- **Filtrer le catalogue.** Dans Réglages → Dépôts : masquer les sources 18+, et
  choisir une par une les extensions visibles. Une source masquée reste
  installée — ses extracteurs continuent de servir les autres sources.
- **Bouton du menu : trois points** au lieu de trois barres. Trois barres
  annoncent un tiroir de navigation ; ce menu ouvre une liste d'actions.

## Connu

- Les liens Anime-Sama reviennent correctement du site, mais deux hébergeurs
  (`jeremyparticipantanything.com`, `ansembed.net`) n'ont pas encore
  d'extracteur. Le renifleur de dernier recours prend le relais, sans garantie.
