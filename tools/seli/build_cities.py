#!/usr/bin/env python3
"""Construit la liste de villes hors ligne de Seli à partir de GeoNames (CC BY 4.0).

Entrées (à télécharger dans un dossier à part, puis à passer en argument) :
  https://download.geonames.org/export/dump/cities15000.zip      (villes de plus de 15 000 habitants)
  https://download.geonames.org/export/dump/alternateNamesV2.zip (noms français : « Le Caire », « La Mecque »…)

Sortie : apps/seli/app/src/main/assets/cities.tsv.gz, une ville par ligne, triées par population
décroissante (l'ordre sert au classement de la recherche, sans stocker la population) :

  nom <TAB> nom français (vide s'il est identique) <TAB> pays <TAB> latitude <TAB> longitude <TAB> fuseau

Cahier des charges 18.7 : ne garder que nom, pays, latitude, longitude, fuseau. Le nom français est
ajouté pour que la recherche en français trouve « Le Caire », « Londres », « Tombouctou ».

Usage : python3 -I tools/seli/build_cities.py <dossier contenant cities15000.txt et alternateNamesV2.txt>
"""

import gzip
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "apps/seli/app/src/main/assets/cities.tsv.gz"


def main(src: pathlib.Path) -> None:
    cities = []
    for line in (src / "cities15000.txt").open(encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        cities.append({
            "id": f[0], "name": f[1], "cc": f[8], "lat": float(f[4]), "lon": float(f[5]),
            "pop": int(f[14] or 0), "tz": f[17],
        })
    ids = {c["id"] for c in cities}

    # Nom français : le nom préféré s'il existe, sinon le plus court (ni familier, ni historique).
    french: dict[str, tuple[int, str]] = {}
    for line in (src / "alternateNamesV2.txt").open(encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        if len(f) < 8 or f[2] != "fr" or f[1] not in ids:
            continue
        if f[6] == "1" or f[7] == "1":  # isColloquial, isHistoric
            continue
        rank = (0 if f[4] == "1" else 1, len(f[3]))
        best = french.get(f[1])
        if best is None or rank < best[0]:
            french[f[1]] = (rank, f[3])

    cities.sort(key=lambda c: -c["pop"])
    rows = []
    for c in cities:
        if not c["tz"]:
            continue
        fr = french.get(c["id"], (None, ""))[1]
        if fr == c["name"]:
            fr = ""
        rows.append("\t".join([c["name"], fr, c["cc"], f"{c['lat']:.4f}", f"{c['lon']:.4f}", c["tz"]]))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(OUT, "wt", encoding="utf-8", compresslevel=9) as out:
        out.write("\n".join(rows) + "\n")
    with_fr = sum(1 for r in rows if r.split("\t")[1])
    print(f"{len(rows)} villes ({with_fr} avec un nom français) -> {OUT} ({OUT.stat().st_size // 1024} Kio)")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
