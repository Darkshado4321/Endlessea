# Endless Sea 2.0.16

## Accueil plus lisible

Les **logos des extensions ont disparu** devant le titre des rangées de l'accueil. Les rangées portent déjà le nom de leur catégorie, et la même vignette répétée à chaque ligne encombrait la lecture sans rien apprendre.

Le réglage existe pour les remettre : **Réglages → Interface → « Logos des extensions sur l'accueil »**. Il est désactivé par défaut. La vignette reste visible là où elle sert vraiment à distinguer une source : le sélecteur « Choisir le fournisseur ».

## Côté extensions

Rien à installer : les correctifs ci-dessous voyagent avec l'index des extensions (v217) et s'appliquent dès son rafraîchissement.

- **Les 25 extensions sont désormais en JavaScript.** Plus aucun paquet compilé : ~25 Ko par extension au lieu de ~730 Ko, et un correctif se publie en minutes.
- **Cloudflare ne bloque plus en silence.** Le runtime renvoyait le contenu quel que soit le code HTTP, ce qui empêchait l'écran de résolution de s'ouvrir : un site protégé affichait un catalogue vide, sans message. Coflix est concerné et réparé.
- **Qualités de flux corrigées.** Un flux 240p s'affichait « ? » et pouvait passer devant le 1080p dans la liste des serveurs.
- **Recherches qui ne filtraient pas.** Plusieurs sites répondent « tout va bien » et servent des suggestions quand ils ne trouvent rien. Corrigé sur xHamster, Pornhub, PornOne et Noodle Magazine.
- **Deux extensions retirées** : `afterdark` (doublon de Movix + Frembed) et `moviebox` (service fermé).
