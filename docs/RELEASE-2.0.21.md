# Endless Sea 2.0.21

L'application repasse de 105 Mo à une taille normale.

## Taille de l'installation

La 2.0.20 embarquait **libmpv et FFmpeg** — les bibliothèques du lecteur
avancé — pour **quatre architectures** à la fois, soit 88,9 Mo de code natif
dont votre téléphone n'utilise qu'un quart. L'APK était passé de 11,7 à
105 Mo : neuf fois plus long à télécharger, et impossible à installer sur un
appareil un peu juste en stockage.

Ces bibliothèques **ne sont plus dans l'application**. Elles se téléchargent
à la demande, uniquement pour l'architecture de votre appareil (~10 Mo), et
seulement si vous les demandez :

> Réglages → Lecteur → **Lecteur avancé (libmpv)** → Télécharger

## Rien n'est perdu sans ce téléchargement

Le lecteur avancé apporte le décodage natif et les sous-titres ASS/SSA stylés.
Sans lui, la lecture passe par Media3, qui convient à la plupart des vidéos :
l'application reste complète, c'est un supplément et non un prérequis.

## Sécurité

Ces bibliothèques s'exécutent avec tous les droits de l'application : leur
téléchargement est donc vérifié par empreinte SHA-256, et l'archive est
rejetée au moindre écart. Seuls les neuf fichiers attendus sont extraits,
pour qu'une archive ne puisse pas déposer autre chose.

## Correction liée

L'application annonçait le lecteur avancé comme disponible dès que sa classe
Java était présente, même quand la bibliothèque native refusait de se charger
— elle aurait affiché un lecteur inexistant avant d'échouer. La disponibilité
exige désormais un chargement natif réussi.
