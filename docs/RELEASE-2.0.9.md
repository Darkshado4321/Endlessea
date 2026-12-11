# Endless Sea 2.0.9

Version corrective : l'application ne doit plus se fermer pendant un téléchargement,
et le lecteur ne doit plus repasser au noir après un changement de réglage.

## L'application se fermait pendant les téléchargements

Le rapport de diagnostic du 11/12 donnait la cause exacte :

```
RuntimeException: Unable to start service DownloadService
Caused by: android.os.DeadSystemException
```

Deux défauts se cumulaient.

1. **Rafale de démarrages de service.** `ensureService()` est appelé à chaque
   opération de file — ajout, pause, reprise, changement de priorité — soit dix
   points d'appel. Mettre vingt épisodes en téléchargement groupé déclenchait
   donc vingt `startForegroundService` en quelques millisecondes. Sur Android 12
   (realme / ColorOS) cette rafale fait répondre au système une
   `DeadSystemException` depuis `handleServiceArgs` : elle remonte du framework,
   aucune protection applicative ne peut l'intercepter, et le processus est tué.
   Le service n'est désormais démarré que s'il ne tourne pas déjà, au maximum
   une fois par seconde, avec expiration du verrou si un démarrage reste sans
   réponse.

2. **Tempête de notifications.** Le moteur émet une progression par segment et
   par partie ; chaque émission appelait `NotificationManager.notify`, soit
   plusieurs centaines d'appels par seconde, ce qui sature le `system_server`.
   La notification de progression est maintenant limitée à une toutes les
   900 ms à pourcentage égal, avec un plancher de 350 ms.

Les notifications et les collecteurs du service sont par ailleurs protégés
individuellement : un échec de notification ne peut plus faire tomber le service.

## Le lecteur repassait au noir à chaque changement de réglage

Le repli existait déjà : quand la chaîne d'effets GPU échoue
(`ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED`), elle est retirée et la lecture
reprend. Mais `configureVideoEffects()` remettait `effectsFallbackDone` à
`false` à chaque réactivation. Conséquence : au moindre changement de réglage,
la chaîne GL déjà reconnue défaillante était réarmée, l'image repassait au noir,
et il fallait remettre le réglage d'origine pour retrouver la lecture.

Désormais, dès que l'appareil a refusé une fois le pipeline d'effets, le refus
est mémorisé pour la session : les réglages s'appliquent sans la chaîne GL au
lieu de renvoyer l'image au noir. Le repli restaure en outre l'intention de
lecture, pour ne plus laisser une image figée.

## Limite connue

Les effets vidéo restent indisponibles sur les appareils dont le pipeline
`VideoFrameProcessor` échoue : ils sont désactivés proprement plutôt que de
produire un écran noir. Ce n'est pas encore une correction du pipeline lui-même.
