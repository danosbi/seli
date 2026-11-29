#!/usr/bin/env python3
"""Récupère les tables de référence utilisées par les tests de core/.

Deux sources, toutes deux publiques :

1. Tables officielles reprises par la bibliothèque Adhan (dépôt batoulapps/adhan-kotlin,
   dossier Shared/Times, licence MIT). Chaque fichier cite sa source officielle
   (ummulqura.org.sa, moonsighting.com, awqaf.gov.ae, islam.gov.qa, Diyanet…).
2. Service public Aladhan (https://aladhan.com/prayer-times-api), implémentation
   indépendante d'Adhan, interrogé pour Paris, Bamako, Dakar, La Mecque et Oslo aux
   solstices et équinoxes 2026, pour chaque méthode de Seli, et pour la date hégirienne
   (calendrier Umm al-Qura, calendarMethod=UAQ).

Aucune donnée personnelle n'est envoyée : seulement les coordonnées des villes ci-dessous.

Usage : python3 tools/seli/fetch_references.py
Écrit dans apps/seli/core/src/test/resources/reference/.
"""

import datetime
import json
import pathlib
import time
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "apps/seli/core/src/test/resources/reference"

ADHAN_FIXTURES = {
    "makkah-ummalqura.json": "Makkah-UmmAlQura.json",
    "london-moonsighting-hanafi.json": "London-MoonsightingCommittee.json",
    "ankara-turkey.json": "Ankara-Turkey.json",
    "doha-qatar.json": "Doha-Qatar.json",
    "dubai-gulf.json": "Dubai-Gulf.json",
    "kuwait-kuwait.json": "Kuwait City-Kuwait.json",
    "singapore-singapore.json": "Singapore-Singapore.json",
}
ADHAN_RAW = "https://raw.githubusercontent.com/batoulapps/adhan-kotlin/main/Shared/Times/"

CITIES = {
    "paris": (48.8566, 2.3522, "Europe/Paris"),
    "bamako": (12.6392, -8.0029, "Africa/Bamako"),
    "dakar": (14.6928, -17.4467, "Africa/Dakar"),
    "makkah": (21.4225, 39.8262, "Asia/Riyadh"),
    "oslo": (59.9139, 10.7522, "Europe/Oslo"),
}

# Équinoxes et solstices 2026, plus les deux changements d'heure en France.
DATES = ["2026-03-20", "2026-06-21", "2026-09-23", "2026-12-21"]
DST_DATES = ["2026-03-29", "2026-10-25"]

# Id Seli -> paramètres Aladhan (method, methodSettings éventuels).
METHODS = {
    "mwl": {"method": "3"},
    "mf12": {"method": "99", "methodSettings": "12,0 min,12"},
    "fr15": {"method": "99", "methodSettings": "15,0 min,15"},
    "gmp18": {"method": "99", "methodSettings": "18,0 min,18"},
    "egypt": {"method": "5"},
    "karachi": {"method": "1"},
    "isna": {"method": "2"},
    "ummalqura": {"method": "4"},
}

# Dates grégoriennes dont on veut la date hégirienne Umm al-Qura.
HIJRI_DATES = [
    "2026-02-17", "2026-02-18", "2026-03-19", "2026-03-20", "2026-05-26", "2026-05-27",
    "2026-06-16", "2026-06-17", "2026-06-25", "2026-11-29", "2027-02-07", "2027-02-08",
    "2027-03-09", "2027-03-10", "2027-05-16", "2027-05-17",
]


def get(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "seli-reference-fetcher"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.read()


def high_latitude_rule(lat: float) -> str:
    # Même règle que la règle « Automatique » de core/ : septième de la nuit au-delà de 48°.
    return "2" if abs(lat) > 48.0 else "1"


def aladhan_timings(date: str, lat: float, lon: float, tz: str, params: dict, school: str) -> dict:
    d = datetime.date.fromisoformat(date)
    query = {
        "latitude": lat, "longitude": lon, "timezonestring": tz, "school": school,
        "latitudeAdjustmentMethod": high_latitude_rule(lat), **params,
    }
    url = f"https://api.aladhan.com/v1/timings/{d:%d-%m-%Y}?" + urllib.parse.urlencode(query)
    data = json.loads(get(url))["data"]
    t = data["timings"]
    time.sleep(0.15)
    return {
        "url": url,
        "fajr": t["Fajr"], "sunrise": t["Sunrise"], "dhuhr": t["Dhuhr"],
        "asr": t["Asr"], "maghrib": t["Maghrib"], "isha": t["Isha"],
    }


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    retrieved = datetime.date.today().isoformat()

    for name, remote in ADHAN_FIXTURES.items():
        (OUT / name).write_bytes(get(ADHAN_RAW + urllib.parse.quote(remote)))

    entries = []
    for city, (lat, lon, tz) in CITIES.items():
        dates = DATES + (DST_DATES if city == "paris" else [])
        for date in dates:
            for method, params in METHODS.items():
                entries.append({"city": city, "date": date, "method": method, "madhab": "standard",
                                **aladhan_timings(date, lat, lon, tz, params, "0")})
            entries.append({"city": city, "date": date, "method": "mwl", "madhab": "hanafi",
                            **aladhan_timings(date, lat, lon, tz, METHODS["mwl"], "1")})

    hijri = []
    for date in HIJRI_DATES:
        d = datetime.date.fromisoformat(date)
        url = f"https://api.aladhan.com/v1/gToH/{d:%d-%m-%Y}?calendarMethod=UAQ"
        h = json.loads(get(url))["data"]["hijri"]
        hijri.append({"gregorian": date, "year": int(h["year"]), "month": h["month"]["number"],
                      "day": int(h["day"]), "url": url})
        time.sleep(0.15)

    cities = {c: {"latitude": v[0], "longitude": v[1], "timezone": v[2]} for c, v in CITIES.items()}
    doc = {
        "source": "Aladhan Prayer Times API (https://aladhan.com/prayer-times-api), implémentation "
                  "indépendante d'Adhan ; hautes latitudes : milieu de la nuit, ou septième de la nuit "
                  "au-delà de 48° ; hégirien : calendarMethod=UAQ (Umm al-Qura)",
        "retrieved": retrieved,
        "cities": cities,
        "timings": entries,
        "hijri": hijri,
    }
    (OUT / "aladhan-2026.json").write_text(json.dumps(doc, ensure_ascii=False, indent=1) + "\n")
    print(f"{len(entries)} horaires, {len(hijri)} dates hégiriennes -> {OUT}")


if __name__ == "__main__":
    main()
