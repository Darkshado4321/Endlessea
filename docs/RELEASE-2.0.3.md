# Endless Sea 2.0.3 — lire un hébergeur que l'application ne connaît pas

Jusqu'ici, un lien d'hébergeur sans extracteur dédié était un échec sec :
« aucun lecteur disponible ». Cette version ajoute un filet universel, de quoi
savoir quels extracteurs écrire ensuite, et un paquet d'extracteurs
corrigeable sans republier l'application.

## Le filet universel

Quand aucun extracteur ne sait traiter une adresse — hébergeur inconnu, ou
hébergeur connu qui a changé son code — l'application charge la page dans un
navigateur hors écran et intercepte le flux réellement joué.

Conséquence pour les auteurs d'extensions : **il n'est plus nécessaire de
déclarer un extracteur**. Renvoyer un lien marqué `EMBED` suffit.

Ce filet rattrape, il ne remplace pas : comptez 5 à 20 secondes au lieu d'une,
un seul flux, aucun choix de qualité, aucun sous-titre. Il n'est sollicité
qu'en dernier recours, et toute erreur de sa part se solde par une liste vide,
jamais par un plantage.

## Savoir quels extracteurs écrire

L'écran **Diagnostics** liste désormais les hébergeurs lus par détection
automatique, classés par fréquence, avec le nombre de tentatives, de réussites
et le temps de réponse. Les hébergeurs jamais lus apparaissent en rouge.
C'est la liste de travail : les plus fréquents méritent un vrai extracteur.

## Pack Extracteurs

Les 30 extracteurs d'hébergeurs intégrés à l'application existent maintenant
aussi en paquet JavaScript installable depuis le dépôt d'extensions (28 Ko).

Quand un hébergeur casse son lecteur, le correctif ne demande plus une
nouvelle version de l'application : le paquet est mis à jour depuis le dépôt
et prend la main sur la version intégrée. Si le paquet échoue, la version
intégrée est quand même essayée derrière, puis le filet universel.

Le paquet corrige au passage une erreur présente dans la version intégrée :
la qualité annoncée par le lecteur d'un hébergeur (`label: "1080p"`) n'était
jamais lue, faute d'une interversion de deux groupes de capture.

## Corrections

- Un paquet d'extensions sans catalogue — comme le Pack Extracteurs —
  n'apparaît plus comme une source vide dans Explorer et la recherche.
- Le banc d'essai des scripts d'extension (`tools/es-js-harness`) ignorait les
  sélecteurs d'attribut (`iframe[src]`) et les listes séparées par virgule,
  pourtant acceptés par l'application : il déclarait en échec des scripts
  corrects.

## Pour tester

1. Installer cette version.
2. Extensions → dépôt → installer **Pack Extracteurs**.
3. Ouvrir un film, lancer un lecteur peu courant.
4. Diagnostics → « Hébergeurs sans extracteur dédié » se remplit au fil des
   lectures.
