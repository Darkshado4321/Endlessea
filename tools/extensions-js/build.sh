#!/usr/bin/env bash
# Assemble runtime partage + source -> un fichier .js installable.
#
#   ./build.sh            # toutes les sources
#   ./build.sh coflix     # une seule
#
# Le manifeste `// @manifest {...}` de la source est remonte en 1re ligne :
# JsProviderEngine.parseManifest le cherche en debut de fichier.

set -euo pipefail
cd "$(dirname "$0")"

RUNTIME="runtime/es-runtime.js"
EXPORTS="runtime/es-exports.js"
OUT="dist"
mkdir -p "$OUT"

build_one() {
  local src="$1"
  local name
  name="$(basename "$src" .js)"
  local manifest extractors
  manifest="$(grep -m1 '^// @manifest ' "$src" || true)"
  extractors="$(grep -m1 '^// @extractors ' "$src" || true)"

  if [ -z "$manifest" ]; then
    echo "  ✗ $name : pas de ligne '// @manifest {...}'" >&2
    return 1
  fi

  {
    echo "$manifest"
    if [ -n "$extractors" ]; then echo "$extractors"; fi
    echo "// ---- genere par build.sh, ne pas editer a la main ----"
    cat "$RUNTIME"
    echo ""
    # Les métadonnées sont déjà remontées en tête : les conserver dans la
    # source créerait deux déclarations susceptibles de diverger.
    grep -v -E '^// @(manifest|extractors) ' "$src"
    echo ""
    # Pied de page obligatoire : rend les fonctions globales meme si le
    # moteur evalue le script comme un module (sinon repli vide silencieux).
    cat "$EXPORTS"
  } > "$OUT/$name.js"

  printf '  ✓ %-16s %6s octets\n' "$name" "$(wc -c < "$OUT/$name.js")"
}

echo "Assemblage des sources en script :"
if [ $# -gt 0 ]; then
  for n in "$@"; do
    if [ -f "sources/$n.js" ]; then
      build_one "sources/$n.js"
    elif [ -f "$n.js" ]; then
      build_one "$n.js"
    else
      echo "  ✗ $n : source introuvable" >&2
      exit 1
    fi
  done
else
  for f in sources/*.js; do
    case "$(basename "$f")" in _*) continue ;; esac
    build_one "$f"
  done
fi
echo "-> $OUT/"
