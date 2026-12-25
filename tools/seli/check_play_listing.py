#!/usr/bin/env python3
"""Contrôle des fiches Google Play de docs/publication.md (section 4).

Pour chacune des quatre fiches (appli et cadran, FR et EN) : titre <= 30 caractères, description courte <= 80,
description longue <= 4000 (limites de la Play Console, comptées en caractères Unicode, retours à la ligne compris).
Vérifie aussi qu'aucune fiche ne manque, qu'aucun champ n'est vide et qu'il ne reste pas de Markdown (** ou __),
que la Play Console afficherait tel quel, et qu'aucune fiche ne dit Seli payante.

Usage : python3 tools/seli/check_play_listing.py [chemin/vers/publication.md]
Code de sortie 0 si tout est bon, 1 sinon.
"""
import re
import sys
from pathlib import Path

LIMITS = {"title": 30, "short": 80, "long": 4000}
EXPECTED = ["Appli — FR", "Appli — EN", "Cadran — FR", "Cadran — EN"]
# docs/langues/fiches-play.md : arabe, turc, ourdou
NEW_LANGUAGES = [f"{paquet} — {langue}" for langue in ("AR", "TR", "UR") for paquet in ("Appli", "Cadran")]
LABELS = {"Titre": "title", "Title": "title", "Courte": "short", "Short": "short", "Longue": "long", "Long": "long"}


def parse(text: str) -> dict[str, dict[str, str]]:
    section = text.split("## 4.", 1)[1].split("\n## ", 1)[0]
    listings: dict[str, dict[str, str]] = {}
    current = None
    lines = section.splitlines()
    i = 0
    while i < len(lines):
        line = lines[i]
        heading = re.fullmatch(r"\*\*(.+?)\*\*", line.strip())
        if heading:
            current = heading.group(1)
            listings[current] = {}
        elif current:
            field = re.match(r"^(Titre|Title|Courte|Short|Longue|Long)\s*:\s*(.*)$", line)
            if field:
                key = LABELS[field.group(1)]
                value = field.group(2)
                if key == "long" and not value:
                    # Description longue : le bloc ```text qui suit, mot pour mot.
                    assert lines[i + 1].startswith("```"), f"{current} : bloc ```text attendu après « {line} »"
                    j = i + 2
                    while not lines[j].startswith("```"):
                        j += 1
                    value = "\n".join(lines[i + 2:j])
                    i = j
                listings[current][key] = value
        i += 1
    return listings


def says_seli_is_paid(text: str) -> bool:
    """Un prix, ou le mot « payant » ailleurs que dans la phrase sur nos autres cadrans (facultatifs, décision du 25/12/2026)."""
    about_seli = re.sub(r"[^.\n]*(?:payants et facultatifs|paid and optional)[^.\n]*", "", text)
    return re.search(r"payant|\bpaid\b|€", about_seli, re.I) is not None


def main() -> int:
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[2] / "docs/publication.md"
    listings = parse(path.read_text(encoding="utf-8"))
    problems = []
    for name in EXPECTED if path.name != "fiches-play.md" else NEW_LANGUAGES:
        if name not in listings:
            problems.append(f"{name} : fiche absente")
            continue
        for key, limit in LIMITS.items():
            value = listings[name].get(key, "").strip()
            n = len(value)
            ok = 0 < n <= limit
            if not value:
                problems.append(f"{name} {key} : vide")
            elif n > limit:
                problems.append(f"{name} {key} : {n} caractères > {limit} (« {value[:60]}… »)")
            if "**" in value or "__" in value:
                problems.append(f"{name} {key} : Markdown restant (** ou __)")
            if says_seli_is_paid(value):
                problems.append(f"{name} {key} : parle d'un prix, alors que Seli est gratuite (décision du 23/12/2026)")
            print(f"{'ok ' if ok else 'KO '} {name:<12} {key:<5} {n:>4} / {limit}")
    for p in problems:
        print("ERREUR", p)
    print("Fiches Play : " + ("tout est dans les limites" if not problems else f"{len(problems)} problème(s)"))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
