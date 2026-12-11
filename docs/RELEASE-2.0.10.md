# Endless Sea 2.0.10

Suite du correctif du lecteur, d'après le rapport de diagnostic du 12/12 à 00:09.

## Ce que montrait le diagnostic

Le plantage au téléchargement n'est pas réapparu : la trace enregistrée datait
encore du 11/12 en 2.0.8. Le correctif de la 2.0.9 tient.

Le lecteur, lui, montrait que le verrou posé en 2.0.9 ne suffisait pas :

```
00:09:10  VIDEO_EFFECTS_FALLBACK  effets video refuses (ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED)
00:09:18  ERROR_CODE_TIMEOUT      Unexpected runtime error
00:09:19  VIDEO_EFFECTS_FALLBACK  effets video refuses (ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED)
00:09:23  ERROR_CODE_TIMEOUT      Unexpected runtime error
```

Deux replis en neuf secondes : le refus était mémorisé dans l'instance du
lecteur, or celle-ci est recréée à chaque ouverture. Le drapeau était donc
perdu et la chaîne GL défaillante réarmée aussitôt.

## Corrections

1. **Le refus est persisté** (`gpu_effects_blocked` dans les préférences). Il
   survit à la recréation du lecteur et au redémarrage de l'application. Le
   moteur est verrouillé avant la première tentative, et non après un énième
   échec.

2. **`ERROR_CODE_TIMEOUT` compte désormais comme un échec d'effets** lorsque la
   chaîne GL est active. Quand celle-ci se bloque, ExoPlayer ne rend pas
   toujours une erreur d'effets mais un délai dépassé au détachement de
   surface — ce que montrent les quatre timeouts ci-dessus.

3. **Porte de sortie explicite.** Choisir soi-même le pipeline dans
   Réglages → Pipeline de rendu (« HDR Natif » ou « Texture GPU ») réarme les
   effets. En revanche, cocher un effet (debanding, HDR, amélioration) bascule
   bien en mode texture mais ne lève plus le verrou : sans cette distinction,
   l'écran noir serait revenu dès la première case cochée.

## Limite connue

Sur cet appareil, le pipeline `VideoFrameProcessor` échoue réellement : les
effets vidéo restent donc désactivés. L'objectif de cette version est que la
lecture fonctionne malgré tout, sans écran noir ni image figée — pas encore de
réparer le pipeline lui-même.
