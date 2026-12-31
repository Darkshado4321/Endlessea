# Revue du rapport du créateur d’extension

## Statut des affirmations face à Endless Sea 2.0.34

Cette revue compare les deux documents transmis au code effectivement publié. Elle ne valide pas les statistiques de sources, car les fichiers de sonde et leurs données brutes ne sont pas joints au dépôt.

> Anomalie de chronologie : les documents annoncent des mesures des 30 et 31 décembre 2026, dates postérieures à la date de cette revue (4 octobre 2026). Ces valeurs doivent donc être considérées comme non vérifiées tant que les journaux reproductibles correspondants ne sont pas fournis.

| Affirmation du rapport | État dans 2.0.34 | Conclusion |
|---|---|---|
| Pas de page JavaScript rendue | `http.getRendered` et `http.getRenderedFull`, WebView jetable et bornée | Déjà corrigé |
| Cookies seulement lisibles | `http.setCookies` écrit dans le bocal partagé HTTP/WebView | Déjà corrigé |
| Pas d’ECDSA P-256 | génération de paire, signature raw/DER et dérivation de clé publique | Déjà corrigé |
| Pas d’AES natif | AES-CBC/GCM, chiffrement CBC et Base64 URL dans le pont | Déjà corrigé |
| DASH rejeté | `StreamType.DASH`, détection MPD, lecture Media3/MPV et téléchargement | Affirmation périmée |
| Pas de HEAD | `EsRequest.Method.HEAD` et `http.request("HEAD", ...)` existaient déjà | API existante mais peu visible |
| `URL`, `URLSearchParams`, `TextEncoder`, `TextDecoder`, temporisateurs absents de QuickJS | Absents du moteur natif | Lacune réelle, corrigée par la branche de compatibilité |
| Corps HTTP uniquement textuel | `EsResponse.body` reste une chaîne | Limite réelle, non corrigée dans cette passe car elle exige une évolution d’API et des quotas binaires explicites |
| CAPTCHA/Turnstile contournable par extension | Le runtime signale `CaptchaRequired`; aucun contournement automatique | Limite volontaire maintenue |
| WebSocket et tâche continue absents | Non exposés au bac à sable | Limite volontaire maintenue |

## Correctifs de compatibilité ajoutés

- `URL` et `URLSearchParams` ;
- `TextEncoder` et `TextDecoder` UTF-8 ;
- `setTimeout`, `clearTimeout` et `queueMicrotask` ; `setInterval` est explicitement refusé pour empêcher les tâches permanentes ;
- raccourci `http.head` renvoyant code, URL finale et en-têtes ;
- tests QuickJS de résolution d’URL, UTF-8, temporisateur et HEAD ;
- documentation du pont mise à jour.

Les temporisateurs sont bornés à 60 secondes par délai et restent contenus dans la limite globale de 30 secondes d’un appel d’extension. Ils ne transforment pas une extension en service d’arrière-plan.

## Éléments non retenus

- aucun contournement de CAPTCHA, DRM, compte ou géoblocage ;
- aucun WebSocket ou processus permanent ;
- aucune confiance automatique dans les totaux `OK/PARTIEL/CASSÉ/BLOQUÉ` sans les journaux de vérification annoncés ;
- aucune modification directe du canal ou du pack d’extensions : ce travail concerne uniquement la compatibilité du runtime de l’application.
