#!/usr/bin/env python3
"""Refuse les couleurs brutes dans les deux composants principaux de la fiche.

La fiche doit dériver ses couleurs de MaterialTheme/DetailsGlassPalette afin que
les palettes utilisateur, le thème clair et le mode AMOLED restent effectifs.
Color.Transparent est intentionnellement autorisé : ce n'est pas une teinte.
"""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
FILES = (
    ROOT / "app/src/main/java/dev/endlesssea/app/ui/details/DetailsGlassComponents.kt",
    ROOT / "app/src/main/java/dev/endlesssea/app/ui/details/DetailsHeroSection.kt",
)
FORBIDDEN = re.compile(
    r"\bColor\s*\(\s*0x[0-9A-Fa-f_]+\s*\)|"
    r"\bColor\.(?:White|Black|Gray|DarkGray|LightGray|Red|Green|Blue|Yellow|Cyan|Magenta)\b"
)

errors: list[str] = []
for path in FILES:
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if FORBIDDEN.search(line):
            errors.append(f"{path.relative_to(ROOT)}:{number}: {line.strip()}")

if errors:
    print("Couleurs brutes interdites dans la fiche thémable :", file=sys.stderr)
    print("\n".join(errors), file=sys.stderr)
    print("Utiliser MaterialTheme.colorScheme ou DetailsGlassPalette.", file=sys.stderr)
    raise SystemExit(1)

print("Fiche thémable : aucune couleur brute détectée.")
