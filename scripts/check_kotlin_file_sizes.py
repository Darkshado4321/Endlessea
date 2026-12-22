#!/usr/bin/env python3
"""Empêche la recréation de fichiers Kotlin monolithiques dans :app."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
SOURCE_ROOT = ROOT / "app/src/main/java"
MAX_LINES = 2500

oversized: list[tuple[Path, int]] = []
for path in SOURCE_ROOT.rglob("*.kt"):
    count = sum(1 for _ in path.open(encoding="utf-8"))
    if count > MAX_LINES:
        oversized.append((path, count))

if oversized:
    print(f"Fichiers Kotlin dépassant la limite de {MAX_LINES} lignes :", file=sys.stderr)
    for path, count in sorted(oversized, key=lambda item: item[1], reverse=True):
        print(f"{path.relative_to(ROOT)}: {count} lignes", file=sys.stderr)
    print("Extraire un état, un protocole réseau ou un sous-système cohérent.", file=sys.stderr)
    raise SystemExit(1)

print(f"Découpage Kotlin : aucun fichier de :app ne dépasse {MAX_LINES} lignes.")
