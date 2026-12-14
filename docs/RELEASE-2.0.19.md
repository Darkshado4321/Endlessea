# Endless Sea 2.0.19

Suite de la 2.0.18 : les lecteurs qui restaient muets.

## Lecture

- **Hébergeurs à domaine jetable.** VOE — utilisé entre autres par Anime-Sama —
  ne sert plus sa page de lecteur sur une adresse stable : il renvoie 700 octets
  de JavaScript vers un domaine renouvelé toutes les quelques semaines.
  L'extracteur VOE savait traiter la page d'arrivée, mais il n'était jamais
  appelé : l'adresse de départ ne figurait dans la liste d'aucun extracteur.
  L'app suit désormais ce renvoi avant d'abandonner, et redonne la main à
  l'extracteur nommé — pour ces domaines comme pour ceux qui n'existent pas
  encore. Trois sauts au maximum, jamais deux fois le même hôte.
- **Nouvel extracteur AnsEmbed** (`ansembed.net`), l'autre hébergeur
  d'Anime-Sama resté sans lecteur.
- **Anime-Sama : genres corrigés.** « Science-fiction » était coupé en deux
  genres parce que la liste était découpée sur le tiret autant que sur la
  virgule. Les doublons du menu sont également écartés.

## Note

Le banc d'essai interne ne résolvait aucun lien de lecture : toute extension
déléguant ses liens était comptée en échec, ce qui fabriquait de faux défauts.
Il résout maintenant pour de vrai, et Anime-Sama passe 11 contrôles sur 11.
