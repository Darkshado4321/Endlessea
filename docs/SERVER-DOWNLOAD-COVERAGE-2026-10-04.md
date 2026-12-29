# Couverture de téléchargement des serveurs — 2026-10-04

## Correction

La préparation d'un téléchargement ne s'arrête plus au premier MP4/HLS trouvé.
Tous les lecteurs `EMBED` HTTP(S) déclarés par une extension sont maintenant
présentés au registre partagé des extracteurs, même si un autre serveur a déjà
fourni un flux direct.

Pour chaque serveur :

1. le pack partagé tente la résolution MP4, HLS ou DASH ;
2. les en-têtes du lecteur et du flux sont fusionnés (`Referer`, cookies, etc.) ;
3. la langue, les sous-titres et les métadonnées du flux sont conservés ;
4. jusqu'à trois serveurs inconnus passent immédiatement par le sniffer WebView ;
5. les autres restent résolus à la demande par `DownloadManager` lorsque
   l'utilisateur les choisit.

Une résolution d'extracteur est bornée à douze secondes par serveur afin qu'un
hébergeur hors ligne ne bloque pas tous les autres.

## Protocoles

Le moteur de téléchargement prend en charge : fichiers directs, HLS, DASH,
liens signés à rafraîchir, en-têtes Referer/Origin, sous-titres et reprise. Les
pages de lecteurs passent d'abord par le pack d'extracteurs puis, si nécessaire,
par le sniffer headless.

## Validation locale

La vérification Gradle complète reste indisponible dans cet environnement : le
projet Android exige Java 17 et l'image locale fournit Java 11 ; Maven échoue en
plus sur la négociation TLS. La modification est limitée au chemin existant et
utilise l'API `VideoLink.derive` déjà compilée dans `extensions-api`.
