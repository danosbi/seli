#!/usr/bin/env python3
"""Écrit le message à donner à l'appli Claude, qui remplit la Play Console avec Daouda.

Les consignes viennent de prompt_appli_claude.txt, à côté de ce script ; les textes des fiches, de docs/publication.md (section 4),
pour n'avoir qu'une seule version de ces textes. Rien n'est envoyé.

Usage : python3 tools/publication/prompt_appli_claude.py
Sortie : out/publication/prompt-appli-claude-<version>.txt
"""
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
sys.path[:0] = [str(REPO / "tools/publication"), str(REPO / "tools/seli")]

import check_play_listing  # noqa: E402
import construire  # noqa: E402

PACKAGES = {"Appli": "FICHE DE L'APPLI (tech.bagaly.seli)", "Cadran": "FICHE DU CADRAN (tech.bagaly.watchface.seli)"}
LANGUAGES = {"FR": "Français", "EN": "Anglais"}
FIELDS = {"title": "Titre", "short": "Description courte", "long": "Description complète"}


def listings_text() -> str:
    """Les quatre fiches, prêtes à copier champ par champ."""
    listings = check_play_listing.parse((REPO / "docs/publication.md").read_text(encoding="utf-8"))
    parts = []
    for package, heading in PACKAGES.items():
        parts.append(f"=== {heading} ===")
        for code, language in LANGUAGES.items():
            for field, label in FIELDS.items():
                parts.append(f"[{language}] {label} :\n{listings[f'{package} — {code}'][field].strip()}")
    return "\n\n".join(parts)


def main() -> None:
    version, base_code = construire.version()
    watch_code, phone_code = base_code * 10 + 1, base_code * 10
    instructions = (Path(__file__).parent / "prompt_appli_claude.txt").read_text(encoding="utf-8")
    prompt = instructions.format(
        version=version,
        folder=str(REPO).replace(str(Path.home()), "~"),
        watch_code=watch_code,
        phone_code=phone_code,
        face_code=base_code,
        watch_file=f"seli-montre-{version}-{watch_code}.aab",
        phone_file=f"seli-telephone-{version}-{phone_code}.aab",
        face_file=f"seli-cadran-{version}-{base_code}.aab",
        listings=listings_text(),
    )
    output = REPO / "out/publication" / f"prompt-appli-claude-{version}.txt"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(prompt, encoding="utf-8")
    print(output)


if __name__ == "__main__":
    main()
