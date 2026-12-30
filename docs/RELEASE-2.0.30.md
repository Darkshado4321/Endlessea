# Endless Sea 2.0.30 — HLS signé et sécurité WebView

Cette version intègre uniquement les correctifs utiles du dossier Drive « Peut être », sans remplacer ni retirer les fonctions plus récentes de l’application.

## Lecture et téléchargements

- Propage les paramètres signés des manifestes HLS maîtres vers les variantes, pistes audio, sous-titres, clés et segments relatifs.
- Rétablit ainsi la lecture et le téléchargement de certains HLS multi-audio dont les sous-manifestes répondaient HTTP 403.
- Conserve la résolution de tous les serveurs et le téléchargement DASH multi-audio des versions précédentes.

## Sécurité et stabilité

- Désactive l’accès aux fichiers locaux et au contenu Android dans les WebView CAPTCHA et le détecteur de flux.
- Refuse le contenu mixte dans la WebView CAPTCHA.
- Borne le nombre et la longueur des URL capturées par le détecteur headless.
- Borne également son délai d’exécution et masque les chemins ou jetons dans les diagnostics.
- Vérifie automatiquement l’empreinte SHA-256 de l’APK quand la release fournit `SHA256SUMS.txt`.

## Compatibilité

- Aucun retrait de fonctionnalité.
- Les anciennes releases sans fichier de sommes restent compatibles avec le programme de mise à jour.
