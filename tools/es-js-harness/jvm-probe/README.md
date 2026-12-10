# Sonde JVM — le moteur reel de l'application

Node ne suffit pas : il a fallu executer `io.github.dokar3:quickjs-kt`
1.0.0-alpha13 lui-meme pour trouver le defaut qui vidait tous les
catalogues `.js`.

**Ce que la sonde a revele** : `evaluate<String?>("(async () => …)()")`
ne rend PAS la valeur de la promesse, il rend sa representation
textuelle, `Promise { <state>: "fulfilled" }`. Cote Kotlin,
`parseToJsonElement` echouait sans bruit et chaque appel rendait une
liste vide : succes, 0 resultat, aucune erreur.

| protocole | resultat |
|-----------|----------|
| `return` depuis une promesse | 32 caracteres inutilisables |
| resultat depose dans `globalThis.__esOut` | 5306 caracteres, 20 fiches |

## Lancer

```bash
curl -sO https://repo1.maven.org/maven2/io/github/dokar3/quickjs-kt-jvm/1.0.0-alpha13/quickjs-kt-jvm-1.0.0-alpha13.jar
# + kotlin-stdlib, kotlinx-coroutines-core-jvm, jsoup
kotlinc -jvm-target 11 -cp "$CP" Probe.kt -include-runtime -d probe.jar
java -cp "probe.jar:$CP" ProbeKt dist/cpasmieux.js
```

Le jar JVM embarque le binaire natif Linux x64 : aucun appareil requis.
A relancer avant toute modification de `JsProviderEngine`.
