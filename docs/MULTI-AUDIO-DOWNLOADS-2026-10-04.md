# Téléchargements multi-audio — 2026-10-04

## Fichiers directs

Un MP4/MKV/WebM direct est toujours téléchargé octet pour octet : toutes les
pistes audio déjà présentes dans le conteneur sont donc conservées.

## DASH

Le manifeste DASH est analysé par langue et conserve une piste au meilleur
débit pour chaque langue. Jusqu'à quatre pistes sont téléchargées, puis
remuxées avec la vidéo dans un seul MP4, sans ré-encodage.

- les métadonnées de langue portées par les pistes sont conservées ;
- les segments de chaque période sont assemblés dans l'ordre ;
- si le conteneur ou un codec empêche le remux, les pistes sont publiées en
  fichiers audio annexes au lieu d'être perdues ;
- une vidéo déjà muxée garde ses pistes d'origine.

## HLS

Les déclarations `EXT-X-MEDIA:TYPE=AUDIO` sont récupérées jusqu'à quatre pistes.
Elles restent enregistrées comme fichiers audio associés, car un flux HLS TS
ne peut pas être remuxé proprement avec `MediaMuxer` dans tous les cas. Les
pistes fMP4/M4A sont conservées sans ré-encodage.

## Variantes de sources

L'option « Télécharger toutes les langues audio » continue de créer une tâche
par variante de source lorsque les langues sont exposées sous forme de liens
séparés. Elle complète le traitement interne des manifests multi-audio.
