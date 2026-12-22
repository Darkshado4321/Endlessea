# Endless Sea 2.0.29

## Des flux vérifiés avant la lecture

Un lien extrait n'est plus considéré automatiquement comme une vidéo valable. Endless Sea effectue maintenant une sonde légère avec les véritables en-têtes fournis par l'extension, notamment le référent et les cookies nécessaires au lecteur.

La fiche distingue quatre états : lien extrait, vérification en cours, flux vérifié et flux non vérifié. Une page HTML de connexion ou d'erreur reçue à la place d'une vidéo n'est plus présentée comme un flux fonctionnel.

La lecture démarre dès le premier candidat vérifié. Les autres extracteurs et sondes continuent en arrière-plan afin d'alimenter le cache et les solutions de repli sans imposer l'attente du serveur le plus lent.

Lorsqu'une erreur réseau, HTTP ou de manifeste est récupérable, le lecteur conserve la position et passe automatiquement au candidat vérifié suivant. Les erreurs de décodage ou d'appareil ne provoquent pas de rotation aveugle entre serveurs.

Les diagnostics indiquent le serveur et la catégorie d'échec, mais remplacent les URL et n'enregistrent jamais URL signée, cookie ou jeton.

## Extensions et catalogues plus cohérents

- Le cache de l'accueil et d'Explorer dépend maintenant de la version de l'extension et d'une empreinte SHA-256 stable de ses réglages. Changer de domaine, langue ou filtre ne ressert plus l'ancien catalogue pendant son délai de vie.
- Le dépôt officiel d'extensions possède désormais une validation automatique de l'index, des tailles, des empreintes SHA-256 et de la syntaxe des 27 scripts JavaScript.
- La liste persistante des sources dont les captchas doivent rester silencieux est appliquée au coordinateur réseau.

## Refonte achevée et code obsolète retiré

Les travaux de modularisation préparés depuis la version précédente sont réunis dans cette publication :

- ordre et visibilité des sections d'accueil configurables ;
- registre commun des styles, cartes paramétriques et import de thèmes JSON ;
- thème pouvant suivre la couverture consultée ;
- recherche tournante entre sources et suggestions par affinité ;
- fiches de personnages avec doubleurs navigables ;
- tranches d'épisodes portant les vrais numéros ;
- génériques issus d'une source de repli ;
- profils locaux avec bibliothèque, historique, recherches et boutons de saut cloisonnés ;
- suppression des anciennes fiches et présentations locales sans appelant.

## Lecteur et image

La chaîne de shaders multi-passes, l'import de fichiers GLSL et la bibliothèque de filtres sont reliés au moteur réellement utilisé. Les contrôles qui ne peuvent pas agir sur l'appareil restent désactivés au lieu de promettre un effet inexistant. Les replis d'effets vidéo restent séparés des erreurs de source afin de ne pas changer de serveur lorsqu'un pilote graphique est en cause.

## Validation

Les tests unitaires des sept modules, l'assemblage debug et release et les tests instrumentés Android API 26, 29 et 34 ont réussi avant la préparation de cette version.

La disponibilité des sites tiers peut varier après publication. La sonde et le repli réduisent les faux liens et les échecs transitoires, sans prétendre rendre un hébergeur indisponible accessible.
