#!/usr/bin/env python3
"""Construit la liste de villes hors ligne de Seli à partir de GeoNames (CC BY 4.0).

Entrées (à télécharger dans un dossier à part, puis à passer en argument) :
  https://download.geonames.org/export/dump/cities15000.zip      (villes de plus de 15 000 habitants)
  https://download.geonames.org/export/dump/alternateNamesV2.zip (noms français : « Le Caire », « La Mecque »…)
  https://download.geonames.org/export/dump/admin1CodesASCII.txt (régions : distinguer les homonymes)

Sortie : apps/seli/app/src/main/assets-shared/cities.tsv.gz, une ville par ligne, triées par population
décroissante (l'ordre sert au classement de la recherche, sans stocker la population) :

  nom <TAB> nom français (vide s'il est identique) <TAB> pays <TAB> latitude <TAB> longitude <TAB> fuseau
      <TAB> région (seulement pour les homonymes d'un même pays, sinon vide)

Cahier des charges 18.7 : ne garder que nom, pays, latitude, longitude, fuseau. Le nom français est
ajouté pour que la recherche en français trouve « Le Caire », « Londres », « Tombouctou ». La région n'est
ajoutée qu'aux villes qui ont un homonyme dans le même pays (« Springfield, Illinois / Missouri… », revue du 01/12).

Usage : python3 -I tools/seli/build_cities.py <dossier contenant cities15000.txt et alternateNamesV2.txt>
"""

import gzip
import math
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "apps/seli/app/src/main/assets-shared/cities.tsv.gz"


def distance_km(a: dict, b: dict) -> float:
    la1, la2 = math.radians(a["lat"]), math.radians(b["lat"])
    dla, dlo = la2 - la1, math.radians(b["lon"] - a["lon"])
    h = math.sin(dla / 2) ** 2 + math.cos(la1) * math.cos(la2) * math.sin(dlo / 2) ** 2
    return 2 * 6371 * math.asin(math.sqrt(h))


def drop_numbered_districts(cities: list[dict]) -> list[dict]:
    """Retire les arrondissements numérotés (« Paris 05 Panthéon », « Lyon 03 ») classés comme villes
    (PPL) par GeoNames, quand la ville du même nom est à moins de 25 km dans le même pays."""
    by_name = {}
    for c in cities:
        by_name.setdefault((c["name"], c["cc"]), []).append(c)
    kept = []
    for c in cities:
        m = re.match(r"^(.+?) \d{1,2}(\b|e|er)", c["name"])
        parents = by_name.get((m.group(1), c["cc"]), []) if m else []
        if any(distance_km(c, p) < 25 for p in parents):
            continue
        kept.append(c)
    return kept


def main(src: pathlib.Path) -> None:
    cities = []
    for line in (src / "cities15000.txt").open(encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        # Les quartiers (PPLX, « section of populated place ») donneraient « Paris 03 Temple »
        # comme ville la plus proche : on ne garde que les villes elles-mêmes.
        if f[7] == "PPLX":
            continue
        cities.append({
            "id": f[0], "name": f[1], "cc": f[8], "lat": float(f[4]), "lon": float(f[5]),
            "pop": int(f[14] or 0), "tz": f[17], "admin1": f"{f[8]}.{f[10]}",
        })
    cities = drop_numbered_districts(cities)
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

    regions = {}
    for line in (src / "admin1CodesASCII.txt").open(encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        if len(f) >= 2:
            regions[f[0]] = f[1]
    homonyms: dict[tuple[str, str], int] = {}
    for c in cities:
        homonyms[(c["name"].casefold(), c["cc"])] = homonyms.get((c["name"].casefold(), c["cc"]), 0) + 1

    cities.sort(key=lambda c: -c["pop"])
    rows = []
    for c in cities:
        if not c["tz"]:
            continue
        fr = french.get(c["id"], (None, ""))[1]
        if fr == c["name"]:
            fr = ""
        region = regions.get(c["admin1"], "") if homonyms[(c["name"].casefold(), c["cc"])] > 1 else ""
        rows.append("\t".join([c["name"], fr, c["cc"], f"{c['lat']:.4f}", f"{c['lon']:.4f}", c["tz"], region]))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(OUT, "wt", encoding="utf-8", compresslevel=9) as out:
        out.write("\n".join(rows) + "\n")
    with_fr = sum(1 for r in rows if r.split("\t")[1])
    with_region = sum(1 for r in rows if r.split("\t")[6])
    print(f"{len(rows)} villes ({with_fr} avec un nom français, {with_region} homonymes avec leur région) -> {OUT} "
          f"({OUT.stat().st_size // 1024} Kio)")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
