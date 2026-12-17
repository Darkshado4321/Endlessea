# Endless Sea 2.0.23

Version de correction, issue d'un rapport de test sur appareil. Quatre défauts
réels corrigés, dont un plantage franc.

## Le panneau Audio / Égaliseur ne fait plus planter l'application

C'était un plantage immédiat : ouvrir Audio ou Égaliseur dans le lecteur fermait
l'application. La cause tient en un caractère. L'étiquette du gain était écrite

```kotlin
"$boostPercent % (+%.1f dB)".format(gainDb)
```

Le `%` du pourcentage n'était pas doublé. Java l'a donc lu comme le début d'un
spécificateur de format et a avalé les caractères suivants — `+`, espace, `(` —
comme des drapeaux. Or les drapeaux « + » et « espace » sont incompatibles :
`IllegalFormatFlagsException`, application fermée. Tout le dépôt a été balayé :
c'était la seule occurrence, et un test fige désormais la chaîne corrigée.

## La recherche de sous-titres n'affiche plus des numéros

La liste de résultats montrait des suites de chiffres au lieu de noms. L'addon
OpenSubtitles ne renvoie presque jamais de nom de fichier, et le code se rabattait
sur son champ `id`, un identifiant numérique brut. Les noms sont maintenant
construits dans cet ordre : nom de fichier réel, sinon nom déduit de l'URL, sinon
« Langue · source ». L'identifiant n'est plus jamais affiché.

## Les titres ne sont plus truffés de `&#39;`

Les sites écrivent les apostrophes et les accents sous forme d'entités HTML.
`L&#39;Attaque des Titans`, `Tom &amp; Jerry` s'affichaient tels quels. Le décodage
se fait désormais au point d'entrée du moteur d'extensions — titres, synopsis,
genres, titres d'épisodes — donc toute l'application reçoit du texte propre, quelle
que soit l'extension. Une entité inconnue est laissée intacte plutôt que supprimée :
aucun caractère ne peut être perdu.

## Les réglages d'extension ne sont plus à l'étroit

La fenêtre se dimensionnait sur son contenu et restait très étroite, ce qui tassait
libellés et curseurs sur deux ou trois lignes. Elle occupe maintenant 96 % de la
largeur de l'écran, en complément du défilement corrigé en 2.0.22.

## À savoir sur la signature

Les APK sont signés avec la clé de débogage publique du dépôt, pour que les mises à
jour s'installent par-dessus la version précédente. Cette clé n'est pas un secret :
n'installez que des APK venant de la page des versions officielle, et vérifiez
l'empreinte publiée dans `SHA256SUMS.txt`.
