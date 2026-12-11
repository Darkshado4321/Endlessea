# Endless Sea 2.0.8 — fiches de personnages hors animation

## « Aucune fiche trouvée pour ce personnage »

La fiche de casting introduite en 2.0.6 interrogeait **AniList**, qui
n'indexe que l'animation japonaise. Pour une série ou un film en prises de
vues réelles — *Silo*, par exemple — la recherche revenait forcément vide, et
la feuille ne savait rien dire d'autre.

Le code et la requête étaient corrects ; c'est la source qui ne pouvait pas
répondre.

Quand AniList ne trouve rien, l'application bascule maintenant sur **TMDB**,
qui indexe le casting de tout le reste :

1. le nom affiché est le plus souvent celui du **personnage** : on part de
   l'œuvre d'origine, on récupère son casting et on retrouve l'interprète ;
2. à défaut, le nom est cherché directement comme celui d'un **interprète** ;
3. la biographie est prise en français, et en anglais si la traduction
   manque — beaucoup de fiches ne sont pas traduites.

« Apparaît dans » est classé par **nombre de votes** et non par popularité :
cette dernière remontait les plateaux de télévision et les talk-shows avant
les films.

Le libellé s'adapte : « Voix » pour l'animation, « Interprété par » pour les
prises de vues réelles.

La clef TMDB de votre compte est utilisée si vous en avez configuré une ;
sinon celle du moteur d'extensions prend le relais, donc rien à régler.
