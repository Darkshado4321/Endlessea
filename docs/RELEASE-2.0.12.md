# Endless Sea 2.0.12

Deux pannes distinctes, deux causes trouvées. Les deux étaient des erreurs
silencieuses : le code échouait sans rien dire.

## Les effets vidéo : une variable qui n'existait pas

Le journal ajouté en 2.0.11 a immédiatement donné la réponse :

```
0:301: L0002: Undeclared variable 'source'
```

La dernière ligne du shader écrivait `gl_FragColor = vec4(..., source.a)` alors
que `source` n'était déclaré nulle part. Le shader ne compilait donc sur
**aucun** appareil, depuis le début. Ce n'était ni la précision, ni le nombre
d'uniformes, ni le GPU : juste une faute de frappe jamais détectée. La vidéo
étant opaque, l'alpha vaut maintenant `1.0`.

C'est pourquoi « rien ne bougeait » quand vous changiez un réglage.

## Pourquoi cela a pu passer inaperçu si longtemps

Un shader n'est pas compilé par Gradle : il est lu à l'exécution, sur
l'appareil. Une faute dedans ne casse donc aucune compilation. La CI valide
désormais tous les `.glsl` avec `glslangValidator` : une erreur de ce type fera
échouer la construction au lieu d'arriver jusqu'à vous.

## Les serveurs manquants : une chaîne au lieu d'une liste

Sur wiflix, movix, hdss, french-stream et adkami, aucun serveur n'apparaissait.
`ES.resolveAll` attend une **liste** d'adresses ; ces cinq extensions lui
passaient une **adresse seule**. L'appel levait « .filter is not a function »,
erreur aussitôt avalée par leur `try/catch` : résultat, zéro serveur et aucun
message. Xalaflix n'utilise pas `resolveAll` — d'où le fait qu'elle était la
seule à fonctionner.

`resolveAll` accepte maintenant les deux formes. Vérifié en conditions réelles :
wiflix 13 serveurs, french-stream 6, hdss 4, movix 3.

**Cette correction est déjà disponible** : elle est dans les extensions
(index v210), pas dans l'application. Allez dans les extensions et mettez à jour
wiflix, movix, hdss, french-stream et adkami.

## Outil de test réparé au passage

Le banc d'essai des extensions utilisait un analyseur HTML qui cherchait la
première balise fermante au lieu de la fermante appariée : toute carte
contenant des `div` imbriqués était tronquée. Il déclarait wiflix cassée alors
qu'elle allait bien. Il suit maintenant l'imbrication, comme Jsoup dans
l'application.
