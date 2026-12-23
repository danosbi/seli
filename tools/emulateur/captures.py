#!/usr/bin/env python3
"""Captures de l'appli montre pour la relecture d'une langue : chaque écran, défilé jusqu'en bas, avec ses textes.

Usage : python3 tools/emulateur/captures.py <étiquette de langue, ex. ar-EG> <dossier> [groupe…]
        groupes : accueil, appli, qibla, reglages, cadran, rappel, ramadan (tous par défaut), complications (demande un
        cadran d'essai installé : tools/emulateur/cadran-essai/)

La langue de la montre doit déjà être la bonne. Version d'essai de Seli seulement : chaque écran s'ouvre directement
(extra « ecran » de MainActivity). Écrit <dossier>/<nom>-<n>.png et <nom>-<n>.json (les textes de haut en bas).
N'utilise que l'émulateur de Seli (emulator-5554). Repart de réglages connus (TrialSettings.kt) ;
CHIFFRES=EASTERN ou WESTERN impose les chiffres.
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
        ("mosquee", "mosque", 4), ("mosquee-date", "mosque-date/0", 2), ("mosquee-heure", "mosque-time/0/FAJR", 1), ("mosquee-resultat", "mosque-result", 4)]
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


class Stuck(Exception):
    """l'émulateur ne donne plus d'image : l'écran entier est à recommencer"""


def again(step, *args):
    """fait [step], et le recommence en entier si l'émulateur s'est bloqué"""
    for attempt in range(3):
        try:
            return step(*args)
        except (Stuck, subprocess.TimeoutExpired) as e:
            print("   on recommence :", e, flush=True)
            time.sleep(10)
    raise SystemExit("abandon : l'émulateur ne répond plus")


def grab():
    for attempt in range(4):        # l'émulateur reste parfois muet : on recommence
        try:
            out = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, stdin=subprocess.DEVNULL, timeout=15).stdout
            return Image.open(io.BytesIO(out)).convert("RGB")
        except (subprocess.TimeoutExpired, OSError):
            sh("pkill", "-9", "-x", "screencap")
            sh("input", "keyevent", "KEYCODE_WAKEUP")
            time.sleep(3)
    sh("am", "force-stop", "tech.bagaly.seli")
    raise Stuck("capture impossible : l'émulateur ne répond pas")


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


def go_home():
    """le cadran, d'où que l'on vienne : sur le cadran, la touche Accueil ouvrirait la liste des applis"""
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh("am", "start", "-W", "-n", APP)
    time.sleep(2)
    sh("input", "keyevent", "KEYCODE_HOME")
    time.sleep(3)


def alarm(action):
    """instant (secondes) du prochain réveil de Seli pour cette action"""
    dump = sh("dumpsys", "alarm")
    at = re.findall(r"origWhen (\d+) whenElapsed \d+ tech\.bagaly\.seli\}\s*tag=\*walarm\*:tech\.bagaly\.seli\.action\." + action + r"\s", dump)
    return min(map(int, at)) // 1000 if at else None


def ring(shots, name, action):
    """avance l'horloge juste avant le prochain réveil, attend le rappel, le capture à l'arrivée puis ouvert"""
    sh("am", "force-stop", "tech.bagaly.seli")      # efface les rappels précédents ; l'ouverture repose les réveils
    go_home()
    at = alarm(action)
    if at is None:
        raise Stuck(f"pas de réveil {action}")
    sh("settings", "put", "global", "auto_time", "0")
    sh("date", f"@{at - 3}")
    for _ in range(20):
        time.sleep(1)
        if "tech.bagaly.seli" in sh("dumpsys", "notification", "--noredact").split("Notification List")[-1].split("mArchive")[0]:
            break
    time.sleep(1.5)
    if action == "ASK_EVE":     # le rappel de l'Icha arrive à la même minute et la cache : ouverte depuis la liste
        time.sleep(30)
        go_home()
        go_home()
        sh("input", "swipe", "227", "360", "227", "110", "900")
        time.sleep(3)
        shown = [t["texte"] for t in texts()]
        asked = next((t for t in shown if t.rstrip().endswith(("?", "؟"))), None)
        if len(shown) < 8 and asked:        # la liste ; seule, la question s'ouvre directement
            tap_text(asked)
            time.sleep(2.5)
        for _ in range(4):                  # revient en haut de la notification, sans la fermer
            if "Seli" in [t["texte"] for t in texts()]:
                break
            sh("input", "swipe", "227", "180", "227", "290", "900")
            time.sleep(1.2)
        else:
            raise Stuck("la question n'est pas affichée")
        shots.pages(name, 3)
        go_home()
        return
    shots.save(name + "-arrivee")
    sh("input", "swipe", "227", "360", "227", "110", "900")
    time.sleep(1.5)
    shots.save(name + "-suite")
    go_home()


def reminder(shots, name, day, hhmm, action):
    scenarios.set_time(day, hhmm)
    time.sleep(3)
    ring(shots, name, action)


def ambient(shots, name):
    """cadran en veille, redessiné à la minute suivante"""
    sh("input", "keyevent", "KEYCODE_SLEEP")
    time.sleep(66 - int(sh("date", "+%S").strip() or 0))
    shots.save(name, with_texts=False)
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    time.sleep(1.5)


def tap_text(text):
    """touche le texte affiché ; faux s'il n'est pas à l'écran"""
    sh("uiautomator", "dump", "/sdcard/seli-ui.xml")
    raw = adb("exec-out", "cat", "/sdcard/seli-ui.xml").decode("utf-8", "replace")
    for n in ET.fromstring(raw[raw.index("<?xml"):]).iter("node"):
        if n.get("text") == text:
            x0, y0, x1, y1 = map(int, re.findall(r"-?\d+", n.get("bounds")))
            sh("input", "tap", str((x0 + x1) // 2), str((y0 + y1) // 2))
            return True
    return False


def qibla(shots, anyway):
    """boussole : la précision est imposée (extra « precision », version d'essai) ; sur batterie, champ terrestre normal"""
    sh("dumpsys", "battery", "unplug")
    adb("emu", "sensor", "set", "magnetic-field", "0:21:-43")
    time.sleep(2)
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh("am", "force-stop", "tech.bagaly.seli")
    sh("am", "start", "-n", APP, "--es", "ecran", "qibla", "--ei", "precision", "1")
    time.sleep(6)
    shots.pages("b-qibla-calibrer", 3)
    time.sleep(28)          # après 30 s : « Calibration difficile », « Réessayer »
    shots.pages("b-qibla-difficile", 4)
    for _ in range(3):
        if tap_text(anyway):
            break
        sh("input", "swipe", "227", "300", "227", "180", "600")
        time.sleep(1.2)
    time.sleep(3)
    shots.pages("b-qibla-sans-calibration", 4)
    sh("am", "force-stop", "tech.bagaly.seli")
    sh("am", "start", "-n", APP, "--es", "ecran", "qibla", "--ei", "precision", "1")
    time.sleep(5)
    sh("am", "start", "-n", APP, "--ei", "precision", "3")
    time.sleep(1.6)
    shots.save("b-qibla-calibree")
    time.sleep(4)
    shots.pages("b-qibla-avec-calibration", 4)
    sh("dumpsys", "battery", "reset")


def open_screen(route, wait=2.0):
    sh("am", "force-stop", "tech.bagaly.seli")
    args = ["am", "start", "-W", "-n", APP]
    if route != "today":
        args += ["--es", "ecran", route]
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh(*args)
    time.sleep(3.0 + wait)


def screen(shots, name, route, limit, parent=None):
    """ouvre l'écran (par-dessus [parent] s'il en a besoin) et le capture en entier"""
    open_screen(parent or route)
    if parent:
        sh("am", "start", "-n", APP, "--es", "ecran", route)
        time.sleep(2)
    shots.pages(name, limit)


def face(shots, name, with_ambient=False, settle=20):
    go_home()
    time.sleep(settle)      # après un changement d'heure, les emplacements se remplissent en plusieurs secondes
    if settle > 45:         # la question de la veille arrive après l'heure réglée : elle resterait devant le cadran
        sh("am", "force-stop", "tech.bagaly.seli")
        go_home()
        time.sleep(15)
    go_home()               # referme une notification arrivée entre-temps
    shots.save(name)
    if with_ambient:
        ambient(shots, name + "-veille")


def tile(shots, name):
    """la tuile Seli, remise au début du carrousel puis attendue : le système l'affiche après son chargement"""
    surface = ["am", "broadcast", "-a", "com.google.android.wearable.app.DEBUG_SURFACE", "--es", "operation"]
    seli = ["--ecn", "component", "tech.bagaly.seli/.tile.SeliTileService"]
    for _ in range(3):
        go_home()
        sh(*surface, "remove-tile", *seli)
        time.sleep(2)
        index = re.search(r"Index=\[(\d+)\]", sh(*surface, "add-tile", *seli))
        time.sleep(3)
        sh("am", "broadcast", "-a", "com.google.android.wearable.app.DEBUG_SYSUI", "--es", "operation", "show-tile", "--ei", "index", index[1] if index else "0")
        for _ in range(12):
            time.sleep(3)
            if len(texts()) > 6:        # la ville ou « Demain », le compte à rebours, les prières et leurs heures
                time.sleep(1)
                shots.save(name)
                go_home()
                return
    print("   TUILE NON AFFICHÉE", name, flush=True)


def run(tag, folder, groups):
    shots = Shots(folder)
    trial = ["am", "broadcast", "-n", "tech.bagaly.seli/.debug.TrialSettingsReceiver"]
    again(sh, *trial, *(["--es", "chiffres", os.environ["CHIFFRES"]] if os.environ.get("CHIFFRES") else []))
    time.sleep(3)
    again(open_screen, "today", 4)     # première ouverture, plus lente
    if "accueil" in groups:
        for name, route, limit in ONBOARDING:
            # Sans l'autorisation, l'écran explique l'heure exacte ; avec, il dit seulement que c'est prêt.
            if route == "exact":
                sh("appops", "set", "tech.bagaly.seli", "SCHEDULE_EXACT_ALARM", "deny")
            again(screen, shots, "a-" + name, route, limit)
            if route == "exact":
                sh("appops", "set", "tech.bagaly.seli", "SCHEDULE_EXACT_ALARM", "allow")
    if "appli" in groups:
        for name, route, limit in MAIN:
            again(screen, shots, "b-" + name, route, limit, "mosque" if route.startswith("mosque-") else None)
    if "qibla" in groups:
        name = "values-" + tag[:2] if tag[:2] != "fr" else "values"
        with open(os.path.join(scenarios.ROOT, "apps/seli/app/src/main/res", name, "strings.xml"), encoding="utf-8") as f:
            anyway = re.search(r'name="qibla_anyway">(.*?)<', f.read())[1]
        again(qibla, shots, anyway)
    if "cadran" in groups:
        scenarios.set_time("2026-12-23", "13:30")        # jours blancs ; l'Asr ensuite
        again(face, shots, "e-cadran", True)
        again(tile, shots, "e-tuile")
    if "complications" in groups:
        scenarios.FACE = "tech.bagaly.watchface.seliessai"      # reposé à la place de Seli après chaque changement d'heure
        scenarios.set_face(scenarios.FACE)
        for scenario in ("jour-ordinaire", "ramadan-soir", "aid-al-fitr"):
            scenarios.set_time(*scenarios.SCENARIOS[scenario][:2])
            again(face, shots, f"e-complications-{scenario}", False, 45)
    if "rappel" in groups:
        for name, day, hhmm, action in (("f-rappel", "2026-12-23", "13:30", "REMIND"), ("f-rappel-iftar", "2027-02-20", "17:30", "REMIND"),
                                        ("f-question-ramadan", "2027-02-06", "18:10", "ASK_EVE")):
            again(reminder, shots, name, day, hhmm, action)
    if "reglages" in groups:
        for name, page, limit in PAGES:
            if page == "DIGITS" and tag.startswith("tr"):
                continue
            again(screen, shots, "c-" + name, page if "/" in page or page == "settings" else f"settings/{page}", limit)
    if "ramadan" in groups:
        for scenario, screens in (("rappel-ramadan", ["today"]), ("veille-ramadan", ["today", "eve"]), ("ramadan-jour", ["today", "ramadan-calendar"]), ("ramadan-soir", ["today"]),
                                  ("veille-aid", ["today", "eve"]), ("aid-al-fitr", ["today"]), ("veille-dhoul-hijja", ["today", "eve"]), ("achoura", [])):
            date, hhmm, _ = scenarios.SCENARIOS[scenario]
            scenarios.set_time(date, hhmm)
            again(face, shots, f"d-{scenario}-cadran", scenario in ("ramadan-soir", "aid-al-fitr"), 50 if scenario == "veille-dhoul-hijja" else 20)
            for route in screens:
                again(screen, shots, f"d-{scenario}-{'question' if route == 'eve' else 'appli' if route == 'today' else 'calendrier'}", route, 1 if route == "today" else 3)
            if scenario in ("ramadan-jour", "aid-al-fitr"):
                again(tile, shots, f"d-{scenario}-tuile")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    run(sys.argv[1], sys.argv[2], sys.argv[3:] or ["accueil", "appli", "qibla", "reglages", "cadran", "rappel", "ramadan"])
