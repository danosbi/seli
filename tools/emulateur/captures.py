#!/usr/bin/env python3
"""Captures de l'appli montre pour la relecture d'une langue : chaque écran, défilé jusqu'en bas, avec ses textes.

Usage : python3 tools/emulateur/captures.py <étiquette de langue, ex. ar-EG> <dossier> [groupe…]
        groupes : accueil, appli, reglages, ramadan, rappel (tous par défaut)

La langue de la montre doit déjà être la bonne. Version d'essai de Seli seulement : chaque écran s'ouvre directement
(extra « ecran » de MainActivity). Écrit <dossier>/<nom>-<n>.png et <nom>-<n>.json (les textes de haut en bas).
N'utilise que l'émulateur de Seli (emulator-5554).
"""
import io
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from PIL import Image, ImageChops

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scenarios  # noqa: E402

ADB, SERIAL = scenarios.ADB, scenarios.SERIAL
APP = "tech.bagaly.seli/.MainActivity"

ONBOARDING = [("bienvenue", "welcome", 3), ("position-trouvee", "located", 2), ("ville", "city", 2), ("methode", "method", 5),
              ("asr", "asr", 2), ("rappels", "reminders", 3), ("heure-exacte", "exact", 3), ("cest-pret", "done", 4),
              ("aussi-sur-le-telephone", "phone-app-onboarding", 4), ("configurer-sur-le-telephone", "phone-setup", 3)]
MAIN = [("aujourdhui", "today", 4), ("7-jours", "week", 3), ("aide-cadran", "face-help", 4), ("calendrier-ramadan", "ramadan-calendar", 2),
        ("mosquee", "mosque", 4), ("mosquee-date", "mosque-date/0", 2), ("mosquee-heure", "mosque-time/0/FAJR", 1)]
PAGES = [("reglages", "settings", 9), ("lieu", "PLACE", 2), ("methode", "METHOD", 6), ("asr", "ASR", 1), ("latitudes", "HIGH_LATITUDE", 3),
         ("ajustements", "ADJUSTMENTS", 4), ("ajuster-fajr", "adjust/FAJR", 1), ("angle-fajr", "CUSTOM_FAJR", 1), ("angle-icha", "CUSTOM_ISHA", 1),
         ("intervalle-fajr", "INTERVAL_FAJR", 1), ("intervalle-icha", "INTERVAL_ISHA", 1), ("decalage-hegirien", "HIJRI_OFFSET", 1), ("imsak", "IMSAK", 1),
         ("jours-speciaux", "SPECIAL_DAYS", 3), ("rappels", "REMINDERS", 5), ("rappel-avant", "REMINDER_ADVANCE", 2), ("iqama", "IQAMA", 3),
         ("iqama-asr", "iqama/ASR", 1), ("joumoua", "JUMUAH", 3), ("joumoua-heure", "JUMUAH_TIME", 1), ("joumoua-rappel", "JUMUAH_REMINDER", 2),
         ("langue", "LANGUAGE", 2), ("chiffres", "DIGITS", 1), ("appli-telephone", "PHONE_APP", 3), ("a-propos", "ABOUT", 5)]


def adb(*args):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, stdin=subprocess.DEVNULL, timeout=60).stdout


def sh(*args):
    return adb("shell", *args).decode("utf-8", "replace")


def grab():
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")


def texts():
    """textes visibles de haut en bas (arbre d'accessibilité), sans doublon"""
    sh("rm", "-f", "/sdcard/seli-ui.xml")
    try:
        sh("uiautomator", "dump", "/sdcard/seli-ui.xml")
    except subprocess.TimeoutExpired:
        return []
    raw = adb("exec-out", "cat", "/sdcard/seli-ui.xml").decode("utf-8", "replace")
    if "<?xml" not in raw:
        return []
    found = []
    for n in ET.fromstring(raw[raw.index("<?xml"):]).iter("node"):
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", n.get("bounds", ""))
        for kind in ("text", "content-desc"):
            t = (n.get(kind) or "").strip()
            if t and m and int(m[4]) > int(m[2]):
                found.append((int(m[2]), t, kind))
    out = []
    for y, t, kind in sorted(found, key=lambda f: f[0]):
        if t not in [o["texte"] for o in out]:
            out.append({"texte": t, "lu": kind == "content-desc"})
    return out


def body(img):
    """sans l'heure du haut, qui change"""
    return img.crop((0, 60, img.width, img.height))


class Shots:
    def __init__(self, folder):
        self.folder = folder
        os.makedirs(folder, exist_ok=True)

    def save(self, name, img=None, with_texts=True):
        (img or grab()).save(os.path.join(self.folder, name + ".png"))
        with open(os.path.join(self.folder, name + ".json"), "w", encoding="utf-8") as f:
            json.dump(texts() if with_texts else [], f, ensure_ascii=False, indent=1)
        print("  ", name, flush=True)

    def pages(self, name, limit):
        """capture l'écran affiché, le défile, jusqu'à ne plus bouger"""
        last = None
        for i in range(1, limit + 1):
            img = grab()
            if last is not None and ImageChops.difference(body(img), body(last)).getbbox() is None:
                break
            self.save(f"{name}-{i}", img)
            last = img
            if i < limit:
                sh("input", "swipe", "227", "360", "227", "110", "900")
                time.sleep(1.2)


def open_screen(route, wait=2.0):
    sh("am", "force-stop", "tech.bagaly.seli")
    args = ["am", "start", "-n", APP]
    if route != "today":
        args += ["--es", "ecran", route]
    sh(*args)
    time.sleep(3.0 + wait)


def run(tag, folder, groups):
    shots = Shots(folder)
    if "accueil" in groups:
        for name, route, limit in ONBOARDING:
            open_screen(route)
            shots.pages("a-" + name, limit)
    if "appli" in groups:
        for name, route, limit in MAIN:
            open_screen("mosque" if route.startswith("mosque-") else route)
            if route.startswith("mosque-"):
                sh("am", "start", "-n", APP, "--es", "ecran", route)
                time.sleep(2)
            shots.pages("b-" + name, limit)
    if "reglages" in groups:
        for name, page, limit in PAGES:
            if page == "DIGITS" and tag.startswith("tr"):
                continue
            open_screen(page if "/" in page or page == "settings" else f"settings/{page}")
            shots.pages("c-" + name, limit)
    if "ramadan" in groups:
        for scenario, screens in (("rappel-ramadan", ["today"]), ("veille-ramadan", ["today", "eve"]), ("ramadan-jour", ["today", "ramadan-calendar"]), ("ramadan-soir", ["today"]),
                                  ("veille-aid", ["today", "eve"]), ("aid-al-fitr", ["today"]), ("veille-dhoul-hijja", ["today", "eve"]), ("achoura", [])):
            date, hhmm, _ = scenarios.SCENARIOS[scenario]
            scenarios.set_time(date, hhmm)
            time.sleep(4)
            sh("input", "keyevent", "KEYCODE_HOME")
            time.sleep(4)
            shots.save(f"d-{scenario}-cadran")
            for route in screens:
                open_screen(route)
                shots.pages(f"d-{scenario}-{'question' if route == 'eve' else 'appli' if route == 'today' else 'calendrier'}", 1 if route == "today" else 3)
            sh("input", "keyevent", "KEYCODE_HOME")
            time.sleep(1.5)
            for _ in range(2):          # de droite à gauche, le carrousel des tuiles est de l'autre côté
                x = ("60", "400") if tag[:2] in ("ar", "ur") else ("400", "60")
            sh("input", "swipe", x[0], "227", x[1], "227", "250")
            time.sleep(4)
            shots.save(f"d-{scenario}-tuile")
            sh("input", "keyevent", "KEYCODE_HOME")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    run(sys.argv[1], sys.argv[2], sys.argv[3:] or ["accueil", "appli", "reglages", "ramadan"])
