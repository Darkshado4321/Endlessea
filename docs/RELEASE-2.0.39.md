# Endless Sea 2.0.39 — Abyss se télécharge aussi

## Le défaut

La 2.0.38 avait rendu les sources Abyss **lisibles** en déchiffrant dans le
lecteur. Elles restaient **non téléchargeables** : le moteur de téléchargement
n'ouvre que des URL, et un lien `esabyss://` n'en est pas une. Les MP4
d'Abyssplayer ayant leurs 64 premiers Kio chiffrés, aucun gestionnaire externe
ne peut les enregistrer non plus — ce que le lecteur sait déchiffrer, le
téléchargeur doit le déchiffrer de la même façon.

## Le correctif

- **Une seule implémentation.** Le déchiffrement (charge, blob `datas`,
  meilleure qualité, compteur CTR décalé) vit maintenant dans
  `core/.../abyss/EsAbyss.kt`. Le lecteur Media3 (`EsAbyssDataSource`) et le
  moteur de téléchargement l'appellent tous les deux : un fichier lu et un
  fichier enregistré sont donc produits par le même code.
- **`DownloadManager.runAbyssTask`** écrit le fichier **au fil du
  déchiffrement**, avec : reprise via le `.part` (le CDN répond correctement en
  `Range`), contrôle d'espace disque avant départ, refus d'un fichier suspect,
  empreinte SHA-256 et publication habituelles.
- **Un seul flux, volontairement.** Mesuré sur le CDN d'Abyss : **53 Mo/s** avec
  une connexion ; quatre connexions en parallèle sont refusées. Découper en
  tranches n'apporterait rien ici et multiplierait les reprises à gérer.
- **La sonde de lien dit la vérité.** Un lien Abyss était rejeté comme « schéma
  non HTTP », donc la ligne restait « non vérifiée » et le bouton de
  téléchargement inactif. La sonde ouvre maintenant le flux, déchiffre la tête
  et attend la boîte `ftyp` : c'est la seule vérification qui prouve que le
  fichier est jouable.
- La fiche affiche la **taille annoncée par le CDN** au lieu d'une estimation.

## Vérification

Les tests unitaires couvrent le point fragile hors réseau (décalage du compteur
CTR : positions 1, 15, 16, 17, 1234, 12 345, 65 535, plus un contrôle négatif
qui montre que sans décalage le résultat est faux).

Simulation complète de la boucle de téléchargement (`work/milly/tools/`), sur le
CDN réel :

| Contrôle | Résultat |
|---|---|
| reprise depuis 1 Mio dans un `.part` | fichier identique à une lecture d'un seul tenant |
| tête après reprise | `ftyp` / `isom` |
| octets au-delà de 64 Kio | servis en clair, non retouchés |
| référent manquant | HTTP 403 — il est donc toujours envoyé |

## Reste ouvert

Byse (signature ECDSA P-256 + captcha) reste hors de portée : rien n'a changé de
ce côté.
