#!/usr/bin/env python3
"""Vérifie les permissions du manifeste FUSIONNÉ de la version de publication de l'appli (bibliothèques comprises,
dont celles du widget, en alpha) contre la liste du cahier des charges. Sort en erreur si une permission s'ajoute
ou si une permission interdite apparaît (CLAUDE.md).

Usage : (cd apps/seli && ./gradlew assembleRelease) puis python3 tools/seli/check_permissions.py
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
MANIFEST = ROOT / "apps/seli/app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml"

# Cahier des charges (section 18) et décisions : rien d'autre.
ALLOWED = {
    "android.permission.ACCESS_COARSE_LOCATION",   # position approximative, à l'ouverture de l'appli seulement
    "android.permission.POST_NOTIFICATIONS",       # rappels et question de la veille
    "android.permission.RECEIVE_BOOT_COMPLETED",   # reprogrammer après un redémarrage
    "android.permission.SCHEDULE_EXACT_ALARM",     # rappels à l'heure (accordée par l'utilisateur)
    "android.permission.VIBRATE",                  # rappels vibrants
    # Permission interne d'androidx.core (signature, propre à l'appli) : récepteurs dynamiques non exportés.
    "tech.bagaly.seli.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
FORBIDDEN = {
    "android.permission.INTERNET", "android.permission.ACCESS_BACKGROUND_LOCATION", "android.permission.USE_EXACT_ALARM",
    "android.permission.ACTIVITY_RECOGNITION", "android.permission.BODY_SENSORS", "android.permission.ACCESS_FINE_LOCATION",
    "com.google.android.gms.permission.AD_ID",
}


def main() -> int:
    if not MANIFEST.exists():
        print(f"manifeste fusionné absent : {MANIFEST} (lancer assembleRelease)")
        return 1
    found = set(re.findall(r'<uses-permission[^>]*android:name="([^"]+)"', MANIFEST.read_text()))
    for p in sorted(found):
        print(("ok  " if p in ALLOWED else "EN TROP ") + p)
    extra = found - ALLOWED
    bad = found & FORBIDDEN
    if extra or bad:
        print(f"Permissions hors du cahier : {sorted(extra)} ; interdites : {sorted(bad)}")
        return 1
    print(f"{len(found)} permissions, toutes prévues par le cahier")
    return 0


if __name__ == "__main__":
    sys.exit(main())
