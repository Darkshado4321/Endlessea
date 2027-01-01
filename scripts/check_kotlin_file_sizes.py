#!/usr/bin/env python3
"""Empêche les nouveaux monolithes Kotlin et toute croissance de la dette connue."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
SOURCE_ROOT = ROOT / "app/src/main/java"
MAX_LINES = 2500

# Dette héritée à résorber après stabilisation de l'APK. Ces plafonds sont
# stricts : toute ligne ajoutée échoue, tandis qu'une extraction les réduit.
LEGACY_LIMITS = {
    Path("app/src/main/java/dev/endlesssea/app/ui/player/PlayerViewModel.kt"): 3201,
    Path("app/src/main/java/dev/endlesssea/app/ui/details/DetailsViewModel.kt"): 2598,
    Path("app/src/main/java/dev/endlesssea/app/di/AppPrefs.kt"): 2573,
}

violations: list[tuple[Path, int, int]] = []
legacy_debt: list[tuple[Path, int]] = []
for path in SOURCE_ROOT.rglob("*.kt"):
    count = sum(1 for _ in path.open(encoding="utf-8"))
    relative = path.relative_to(ROOT)
    limit = LEGACY_LIMITS.get(relative, MAX_LINES)
    if count > limit:
        violations.append((relative, count, limit))
    elif count > MAX_LINES:
        legacy_debt.append((relative, count))

if violations:
    print("Monolithes Kotlin nouveaux ou agrandis :", file=sys.stderr)
    for path, count, limit in sorted(violations, key=lambda item: item[1], reverse=True):
        print(f"{path}: {count} lignes (plafond {limit})", file=sys.stderr)
    print("Extraire un état, un protocole réseau ou un sous-système cohérent.", file=sys.stderr)
    raise SystemExit(1)

if legacy_debt:
    print("Dette Kotlin héritée, plafonnée sans régression :")
    for path, count in sorted(legacy_debt, key=lambda item: item[1], reverse=True):
        print(f"- {path}: {count} lignes")
print(f"Découpage Kotlin : aucun nouveau fichier ne dépasse {MAX_LINES} lignes.")
