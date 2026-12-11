# Endless Sea 2.0.11

« Je ne vois pas trop la différence quand je change quelque chose » : c'était la
conséquence directe de la 2.0.10. En désactivant la chaîne d'effets pour
supprimer l'écran noir, j'avais aussi supprimé tout effet visible. Cette version
rend les réglages de couleur opérants sur cet appareil.

## Ce que montrait le diagnostic du 12/12 à 00:39

Un seul `VIDEO_EFFECTS_FALLBACK` au lieu de deux : le verrou persistant de la
2.0.10 fonctionne, la chaîne GL n'est plus réarmée en boucle. Mais la première
tentative échoue toujours, et les effets étaient donc perdus en totalité.

## Repli progressif au lieu du tout ou rien

Le shader maison fait 295 lignes et déclare une trentaine d'uniformes
(debanding, anime4k, bloom, tone mapping HDR, scanlines…). Sur ce pilote, il ne
compile pas — et c'est l'ensemble des effets qui tombait.

Désormais, si le shader complet est refusé, le lecteur se rabat sur un shader
minimal qui ne fait que la couleur : luminosité, contraste, saturation, teinte,
gamma, température. Il compile partout. Vous retrouvez donc un effet visible
quand vous bougez ces réglages, au lieu de ne plus rien voir.

Les effets avancés (agrandissement, debanding, anime4k, bloom) restent
indisponibles tant que le shader complet est refusé : le repli ne sait pas les
produire.

## Deux autres causes probables corrigées

- **`precision highp float` sans garde.** La précision haute n'est pas garantie
  en fragment shader OpenGL ES 2.0 ; certains pilotes refusent de compiler sur
  ce seul mot-clé. Les deux shaders la demandent maintenant sous condition
  (`GL_FRAGMENT_PRECISION_HIGH`), avec repli en `mediump`. Il est possible que
  cela suffise à faire passer le shader complet.
- **L'erreur réelle du pilote est enfin journalisée.** Jusqu'ici le diagnostic
  ne disait que « effets refusés par l'appareil » sans la cause. Le message de
  compilation est désormais enregistré sous `LiveVideoEffect / shader complet
  refuse` : c'est lui qui dira précisément ce que le pilote reproche.

## Le verrou expire à chaque mise à jour

Le blocage posé en 2.0.10 était enregistré définitivement. Il est maintenant
attaché au numéro de version : toute mise à jour le lève, puisqu'elle peut
apporter justement le correctif qui change la donne.

## À vérifier

Ouvrez une vidéo, puis faites varier **luminosité**, **saturation** ou
**contraste** : l'image doit réagir. Si elle ne réagit toujours pas, le nouveau
rapport de diagnostic contiendra cette fois le message exact du pilote.
