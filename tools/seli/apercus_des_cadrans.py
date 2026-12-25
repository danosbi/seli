#!/usr/bin/env python3
"""Petites images rondes de nos cadrans pour l'écran « Cadrans » de la montre et du téléphone.

  python3 tools/seli/apercus_des_cadrans.py <dossier des aperçus>

Le dossier contient une image carrée par cadran, nommée d'après la fin de son paquet (neige.png, galet.png…).
Sortie : apps/seli/app/src/main/res-shared/drawable-nodpi/face_<nom>.webp, lue par les deux applis.
"""
import pathlib
import sys

from PIL import Image, ImageDraw

DEPOT = pathlib.Path(__file__).resolve().parents[2]
SORTIE = DEPOT / "apps/seli/app/src/main/res-shared/drawable-nodpi"
# 56 dp sur un téléphone à trois points par dp : la plus grande taille affichée.
COTE = 168
# Le masque est dessiné plus grand puis réduit, pour un bord lisse.
FINESSE = 4


def masque_rond():
    grand = Image.new("L", (COTE * FINESSE, COTE * FINESSE), 0)
    ImageDraw.Draw(grand).ellipse((0, 0, COTE * FINESSE - 1, COTE * FINESSE - 1), fill=255)
    return grand.resize((COTE, COTE), Image.LANCZOS)


def reduire(source, masque):
    cadran = Image.open(source).convert("RGBA").resize((COTE, COTE), Image.LANCZOS)
    rond = Image.new("RGBA", (COTE, COTE), (0, 0, 0, 0))
    rond.paste(cadran, (0, 0), masque)
    return rond


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    apercus = sorted(pathlib.Path(sys.argv[1]).glob("*.png"))
    if not apercus:
        sys.exit(f"Aucune image .png dans {sys.argv[1]}")
    SORTIE.mkdir(parents=True, exist_ok=True)
    masque = masque_rond()
    for source in apercus:
        cible = SORTIE / f"face_{source.stem}.webp"
        reduire(source, masque).save(cible, "WEBP", quality=82, method=6)
        print(f"{cible.relative_to(DEPOT)} : {cible.stat().st_size / 1000:.1f} ko")


if __name__ == "__main__":
    main()
