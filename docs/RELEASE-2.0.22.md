# Endless Sea 2.0.22

Correctifs d'interface, contrôle des vérifications anti-robot, et nettoyage du dépôt.

## Les vérifications anti-robot ne s'imposent plus

Jusqu'ici, une page de vérification pouvait surgir au premier plan sans prévenir,
en pleine navigation. Un interrupteur la contrôle désormais :

> Réglages → Réseau → **Ouvrir automatiquement les vérifications anti-robot**

Laissé activé par défaut : rien ne change tant que vous n'y touchez pas. Désactivé,
la source concernée échoue proprement au lieu d'ouvrir une page.

## Fiche d'un titre

- **Le doublon « Continuer : ▶ Continuer — »** est corrigé. L'étiquette de reprise
  arrivait déjà préfixée de certaines sources, et le préfixe était ajouté une
  seconde fois.
- **Le bouton de téléchargement quitte la barre Info**, où il encombrait sans
  servir, et laisse la place à « Rechercher d'autres sources ». Le téléchargement
  par lot reste disponible dans l'onglet Épisodes : rien n'est perdu.

## Réglages d'une extension : le défilement fonctionne

La fenêtre de réglages était bornée à une hauteur fixe de 460 points. En paysage,
en multifenêtre ou sur un écran modeste, l'écran disponible est plus petit : le
contenu était rogné et la fin de la liste restait inatteignable. La hauteur suit
maintenant celle de la fenêtre.

## Lecteur : l'interface Cinéma arrive dans le code

Nouveau HUD, panneaux image et son, aperçu **Avant / Après** glissable et écran de
réglages simplifié du lecteur. Ces écrans sont intégrés et compilés, **pas encore
branchés** : vous ne les verrez pas à l'écran dans cette version. Ils arriveront
une fois reliés au lecteur, sans rien casser de l'existant.

## Fondations ajoutées (invisibles pour l'instant)

Déduplication des fiches entre extensions, collections personnalisées, statistiques
de visionnage locales, profils utilisateurs, recherche unifiée multi-sources, mode
hors ligne strict, téléchargement intelligent, mémoire de réglages par vidéo,
gestion des sous-titres externes. Ces modules sont livrés avec leurs tests mais ne
sont pas encore reliés à l'interface.

## Dépôt

Description et sujets renseignés, badges et modèles de tickets ajoutés, 948 Ko de
captures résiduelles supprimées.

## À savoir sur la signature

Les APK sont signés avec la clé de débogage publique du dépôt, pour que les mises à
jour s'installent par-dessus la version précédente. Cette clé n'est pas un secret :
n'installez que des APK venant de la page des versions officielle, et vérifiez
l'empreinte publiée dans `SHA256SUMS.txt`.
