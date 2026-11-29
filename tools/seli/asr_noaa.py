#!/usr/bin/env python3
"""Heure de l'Asr (école standard) calculée indépendamment d'Adhan et d'Aladhan.

Position du soleil : algorithme du NOAA Solar Calculator (https://gml.noaa.gov/grad/solcalc/),
évaluée à l'instant même (déclinaison et équation du temps), puis recherche par dichotomie de
l'instant où la hauteur du soleil vaut atan(1 / (1 + tan|φ − δmidi|)).

Sert d'arbitre quand Adhan et Aladhan divergent de plus de 2 min sur l'Asr (Oslo aux équinoxes,
Paris le 25/10/2026) : les valeurs obtenues sont reprises dans AsrPrecisionTest.

Usage : python3 tools/seli/asr_noaa.py
"""

import datetime as dt
import math
from zoneinfo import ZoneInfo


def sun(t: dt.datetime) -> tuple[float, float]:
    """Déclinaison (degrés) et équation du temps (minutes) à l'instant t (UTC)."""
    jd = t.timestamp() / 86400 + 2440587.5
    T = (jd - 2451545) / 36525
    L0 = (280.46646 + T * (36000.76983 + T * 0.0003032)) % 360
    M = 357.52911 + T * (35999.05029 - 0.0001537 * T)
    e = 0.016708634 - T * (0.000042037 + 0.0000001267 * T)
    Mr = math.radians(M)
    C = (math.sin(Mr) * (1.914602 - T * (0.004817 + 0.000014 * T))
         + math.sin(2 * Mr) * (0.019993 - 0.000101 * T) + math.sin(3 * Mr) * 0.000289)
    lam = L0 + C - 0.00569 - 0.00478 * math.sin(math.radians(125.04 - 1934.136 * T))
    eps0 = 23 + (26 + ((21.448 - T * (46.815 + T * (0.00059 - T * 0.001813)))) / 60) / 60
    eps = eps0 + 0.00256 * math.cos(math.radians(125.04 - 1934.136 * T))
    decl = math.degrees(math.asin(math.sin(math.radians(eps)) * math.sin(math.radians(lam))))
    y = math.tan(math.radians(eps / 2)) ** 2
    L = math.radians(L0)
    eq = 4 * math.degrees(y * math.sin(2 * L) - 2 * e * math.sin(Mr) + 4 * e * y * math.sin(Mr) * math.cos(2 * L)
                          - 0.5 * y * y * math.sin(4 * L) - 1.25 * e * e * math.sin(2 * Mr))
    return decl, eq


def altitude(t: dt.datetime, lat: float, lon: float) -> float:
    d, eq = sun(t)
    minutes = t.hour * 60 + t.minute + t.second / 60
    hour_angle = math.radians((minutes + eq + 4 * lon) / 4 - 180)
    la, dr = math.radians(lat), math.radians(d)
    return math.degrees(math.asin(math.sin(la) * math.sin(dr) + math.cos(la) * math.cos(dr) * math.cos(hour_angle)))


def asr(date: dt.date, lat: float, lon: float, tz: str, factor: int = 1) -> str:
    midnight = dt.datetime(date.year, date.month, date.day, tzinfo=dt.timezone.utc)
    noon = midnight + dt.timedelta(minutes=720 - 4 * lon)
    for _ in range(3):
        _, eq = sun(noon)
        noon = midnight + dt.timedelta(minutes=720 - 4 * lon - eq)
    decl_noon, _ = sun(noon)
    target = math.degrees(math.atan(1 / (factor + math.tan(math.radians(abs(lat - decl_noon))))))
    lo, hi = noon, noon + dt.timedelta(hours=9)
    for _ in range(50):
        mid = lo + (hi - lo) / 2
        if altitude(mid, lat, lon) > target:
            lo = mid
        else:
            hi = mid
    return lo.astimezone(ZoneInfo(tz)).strftime("%H:%M:%S")


if __name__ == "__main__":
    for name, lat, lon, tz, d in [
        ("paris", 48.8566, 2.3522, "Europe/Paris", "2026-10-25"),
        ("paris", 48.8566, 2.3522, "Europe/Paris", "2026-09-23"),
        ("oslo", 59.9139, 10.7522, "Europe/Oslo", "2026-03-20"),
        ("oslo", 59.9139, 10.7522, "Europe/Oslo", "2026-09-23"),
        ("oslo", 59.9139, 10.7522, "Europe/Oslo", "2026-06-21"),
    ]:
        print(name, d, asr(dt.date.fromisoformat(d), lat, lon, tz))
