# Endless Sea 2.0.31 — catalogue restauré et mémoire maîtrisée

Cette version corrige la régression signalée après la publication 2.0.30 et accompagne la restauration du catalogue complet d’extensions.

## Extensions restaurées

- Le dépôt officiel republie désormais les 484 entrées préservées au lieu de limiter le catalogue visible aux 64 sources déjà validées.
- Le sous-catalogue vérifié reste disponible séparément dans `index.stable.json`.
- Les sources partielles, bloquées ou temporairement en panne restent visibles avec leur état documenté : elles ne sont plus supprimées du catalogue.
- Les 64 entrées stables conservent leurs versions plus récentes et leurs correctifs déjà validés.

## Mémoire et stabilité

- Les contrôles de santé utilisent maintenant des instances JavaScript transitoires, fermées après chaque sonde.
- Les runtimes QuickJS parcourus par le diagnostic ne s’accumulent plus dans le cache global.
- Une vérification complète traite les sources par petits groupes de deux au lieu de créer des centaines de tâches simultanément.
- La purge ou la mise à jour d’une extension ferme également son ancien runtime.

Ces changements ciblent le plantage `OutOfMemoryError` observé sur un appareil limité à 384 Mio de tas pendant une passe sur de nombreuses sources.

## Lecture et téléchargements

- Les correctifs 2.0.30 restent présents : téléchargement de tous les serveurs déclarés, DASH multi-audio, paramètres signés HLS, sécurité WebView et contrôle SHA-256 des mises à jour.
- Aucun extracteur ou serveur déjà validé n’est retiré.
