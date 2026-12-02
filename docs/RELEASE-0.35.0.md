# EndlessSea 0.35.0 — Installation, extensions et flux

Cette version corrige l'installation d'une mise à jour déjà téléchargée, et rend visibles l'origine des extensions, les données mobiles et la sauvegarde.

## Mise à jour de l'application

- L'installation ne cherche plus un emplacement FileProvider qui n'existe pas. Le fichier téléchargé est remis au système par une session d'installation.
- Si l'écran de confirmation ne s'ouvre pas, le fichier reste dans le dossier privé `updates`. Le dialogue propose de l'installer sans le retélécharger.
- Si l'installation depuis cette application n'est pas autorisée, Endless Sea ouvre le réglage correspondant et garde le fichier prêt.

## Extensions

- À l'ouverture, les extensions déjà installées se mettent à jour depuis leur dépôt quand une version plus récente est publiée. Une extension nouvelle n'est jamais installée toute seule.
- Un appui sur une extension ouvre ses détails : auteur, dépôt ou fichier local en bac à sable, description et permissions.
- Un bouton ouvre la page GitHub de l'extension quand elle est publiée là, sinon la page de l'application.
- Les réglages ont aussi un bouton pour voir l'application et le dépôt d'extensions sur GitHub.

## Statistiques, sauvegarde et suivi

- Statistiques affiche les données reçues et envoyées par l'application, et permet d'autoriser ou non les données mobiles.
- Désactivées, les téléchargements, les torrents et les mises à jour d'extensions attendent un réseau non facturé.
- La sauvegarde automatique est visible dans Statistiques et s'écrit à l'ouverture, au plus une fois par jour.
- Si un jeton de suivi n'est pas clair, un bouton ouvre le site officiel du service. L'application n'invente aucun secret.

## Lecture

- Un lien torrent fourni par une extension est envoyé au moteur déjà présent. Ce n'est pas un catalogue.
- Les boutons du lecteur peuvent monter ou descendre depuis Plus.
- Le cadrage propose centrer, ajuster, étirer, 16:9, 4:3 et les autres ratios déjà disponibles.
- Une liste IPTV M3U ou un flux HTTP / HLS peut être chargé depuis Téléchargements. Les adresses UDP ne sont pas lues.

## Installation

Télécharger **endless-sea-0.35.0-debug.apk**.
