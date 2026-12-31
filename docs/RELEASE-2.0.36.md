# Endless Sea 2.0.36 — accueil fluide et runtime d’extensions complet

## Accueil et bannière héro

- Une nouvelle variante verre traite directement toute la bannière avec transparence, reflet et profondeur, sans ajouter de carte par-dessus l’image.
- Les variantes Vitrine et Vitrine épurée deviennent des traitements éditoriaux de la bannière elle-même.
- Les grandes héro restent bord à bord derrière la barre supérieure ; le carrousel compact historique demeure le réglage par défaut.
- Les libellés visibles décrivent désormais le rendu plutôt que ses références de conception.

## Historique

- La nouvelle Vitrine horizontale propose un visuel paysage plus ample tout en conservant une carte strictement horizontale.
- Les styles Classique, Verre dépoli et Affiche immersive restent disponibles.
- Les proportions, la progression et les informations restent lisibles sur les écrans étroits.

## Navigation et réglages

- Téléchargements peut de nouveau être ajouté à la barre flottante depuis les réglages, mais reste masqué par défaut et accessible dans Explorer.
- Les badges de réglages, notamment le nombre de genres, restent sur une ligne au lieu d’être comprimés verticalement.
- Le gestionnaire de genres réserve davantage de place aux noms et compacte ses commandes sur les petits écrans.

## Extensions JavaScript

- Le runtime fournit maintenant `URL`, `URLSearchParams`, `TextEncoder` et `TextDecoder` aux extensions QuickJS.
- `setTimeout`, `clearTimeout` et `queueMicrotask` utilisent une horloge hôte annulable et bornée à 30 secondes.
- Les intervalles permanents sont explicitement refusés afin qu’une extension ne devienne jamais une tâche d’arrière-plan.
- `http.head` simplifie les requêtes HEAD et renvoie le code HTTP, l’URL finale et les en-têtes.
- Ces ajouts complètent les capacités déjà présentes : pages rendues, cookies partagés, AES, attestations P-256 et lecture DASH.

## Sécurité et performances

- Les temporisateurs restent soumis à la limite globale d’exécution d’une extension.
- Le rendu de page reste sérialisé, borné et isolé.
- Aucun contournement automatique de CAPTCHA, DRM, compte ou blocage régional n’est ajouté.
