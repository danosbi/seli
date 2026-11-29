#!/usr/bin/env python3
"""Direction de la Qibla calculée indépendamment d'Adhan (valeurs de référence de QiblaTest).

Cap initial du grand cercle (trigonométrie sphérique) du lieu vers la Kaaba, en degrés depuis le
nord géographique, sens horaire. Formule : https://www.movable-type.co.uk/scripts/latlong.html
(section « Bearing »). Coordonnées de la Kaaba : 21.4225241 N, 39.8261818 E.
"""
from math import atan2, cos, degrees, radians, sin

KAABA = (21.4225241, 39.8261818)

PLACES = {
    "paris": (48.8566, 2.3522),
    "bamako": (12.6392, -8.0029),
    "dakar": (14.6928, -17.4467),
    "london": (51.5074, -0.1278),
    "new_york": (40.7128, -74.0060),
    "jakarta": (-6.2088, 106.8456),
    "sydney": (-33.8688, 151.2093),
    "oslo": (59.9139, 10.7522),
}


def bearing(lat, lon, to=KAABA):
    p1, p2 = radians(lat), radians(to[0])
    dl = radians(to[1] - lon)
    y = sin(dl) * cos(p2)
    x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return (degrees(atan2(y, x)) + 360) % 360


if __name__ == "__main__":
    for name, (lat, lon) in PLACES.items():
        print(f"{name:10s} {lat:9.4f} {lon:10.4f} {bearing(lat, lon):8.3f}")
