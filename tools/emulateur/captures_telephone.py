#!/usr/bin/env python3
"""Captures de l'appli téléphone pour la relecture d'une langue : chaque onglet, chaque fenêtre, l'import du calendrier.

Usage : python3 tools/emulateur/captures_telephone.py <étiquette de langue, ex. ar-EG> <dossier> [groupe…]
        groupes : accueil, configurer, mosquee, calendrier, qibla, reglages, aide (tous par défaut)

La langue est donnée à la seule appli Seli (réglage « langue de l'appli » d'Android 13+), pas au téléphone. Version d'essai
seulement, avec une montre simulée (EssaiActivity). N'utilise que l'émulateur Seli_Phone (emulator-5570).
"""
import os
import re
import sys
import time

import captures as C

C.SERIAL = "emulator-5570"
PKG = "tech.bagaly.seli"
RES = os.path.join(C.scenarios.ROOT, "apps/seli/phone/src/main/res")
sh = C.sh


class Phone:
    def __init__(self, tag, folder):
        self.shots = C.Shots(folder)
        self.tag = tag
        path = os.path.join(RES, "values" if tag.startswith("fr") else "values-" + tag[:2], "strings.xml")
        with open(path, encoding="utf-8") as f:
            self.text = {k: v.replace("\\'", "'").replace("&amp;", "&") for k, v in re.findall(r'<string name="([a-z_0-9]+)"[^>]*>(.*?)</string>', f.read(), re.S)}
        w, h = map(int, re.search(r"(\d+)x(\d+)", sh("wm", "size")).groups())
        self.w, self.h = w, h

    def open(self, watch=None, calendar=False):
        sh("am", "force-stop", PKG)
        args = ["am", "start", "-W", "-n", f"{PKG}/tech.bagaly.seli.phone.essai.EssaiActivity"]
        if watch:
            args += ["--es", "montre", watch]
        if calendar:
            args += ["--ez", "calendrier", "true"]
        sh(*args)
        time.sleep(3)

    def nodes(self):
        for _ in range(3):
            sh("uiautomator", "dump", "/sdcard/seli-ui.xml")
            raw = C.adb("exec-out", "cat", "/sdcard/seli-ui.xml").decode("utf-8", "replace")
            if "<?xml" in raw:
                return [(n.get("text") or n.get("content-desc") or "", list(map(int, re.findall(r"-?\d+", n.get("bounds")))))
                        for n in C.ET.fromstring(raw[raw.index("<?xml"):]).iter("node")]
            time.sleep(1)
        return []

    def scroll(self, up=False):
        a, b = self.h * 70 // 100, self.h * 30 // 100
        if up:
            a, b = b, a
        sh("input", "swipe", str(self.w // 2), str(a), str(self.w // 2), str(b), "700")
        time.sleep(1)

    def top(self):
        for _ in range(8):
            sh("input", "swipe", str(self.w // 2), str(self.h * 30 // 100), str(self.w // 2), str(self.h * 80 // 100), "150")
        time.sleep(1)

    def tap(self, key, last=False, search=True, literal=False):
        """touche le texte d'une ressource, en défilant jusqu'à lui ; [last] : le plus bas (l'onglet, pas le titre)"""
        want = key if literal else self.text[key].strip()
        for _ in range(9 if search else 1):
            found = [b for t, b in self.nodes() if t.replace("\u200f", "").strip() == want.replace("\u200f", "")]
            found = [b for b in found if last or b[3] < self.h * 91 // 100]
            if found:
                x0, y0, x1, y1 = found[-1 if last else 0]
                sh("input", "tap", str((x0 + x1) // 2), str((y0 + y1) // 2))
                time.sleep(1.5)
                return True
            if search:
                self.scroll()
        print("   INTROUVABLE :", key)
        return False

    def tab(self, key):
        self.tap(key, last=True, search=False)

    def back(self):
        sh("input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.2)

    def shot(self, name):
        self.shots.save(name)

    def pages(self, name, limit=6):
        """l'écran, défilé jusqu'en bas"""
        last = None
        for i in range(1, limit + 1):
            img = C.grab()
            body = img.crop((0, self.h // 20, self.w, self.h * 88 // 100))
            if last is not None and C.ImageChops.difference(body, last).getbbox() is None:
                break
            self.shots.save(f"{name}-{i}", img)
            last = body
            if i < limit:
                self.scroll()


def run(tag, folder, groups):
    sh("cmd", "locale", "set-app-locales", PKG, "--locales", tag)
    p = Phone(tag, folder)
    if "accueil" in groups:
        for mode in ("aucune", "sans-seli", "loin"):
            p.open(mode)
            p.pages("t1-accueil-montre-" + mode, 2)
        p.open()
        p.pages("t1-accueil", 4)
    if "configurer" in groups:
        p.open("neuve")
        p.pages("t2-configurer", 3)
        p.top()
        if p.tap("settings_city"):
            p.shot("t2-configurer-ville")
            field = [b for t, b in p.nodes() if b[3] - b[1] > 100 and b[2] - b[0] > p.w // 2 and b[3] < p.h * 7 // 10]
            if field:
                b = field[-1]
                sh("input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
                time.sleep(1)
                sh("input", "text", "Paris")
                time.sleep(2.5)
                p.shot("t2-configurer-ville-cherchee")
                hit = [b for t, b in p.nodes() if t.startswith("Paris") and t != "Paris"] or [b for t, b in p.nodes() if t == "Paris"][1:]
                if hit:
                    b = hit[0]
                    sh("input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
                    time.sleep(2)
        if p.tap("set_method"):
            p.shot("t2-configurer-methode")
            p.back()
        p.pages("t2-configurer-ville-choisie", 1)
    if "mosquee" in groups:
        p.open()
        p.tab("tab_mosque")
        p.pages("t3-mosquee", 4)
        if p.tap("mosque_find"):
            time.sleep(3)
            p.pages("t3-mosquee-resultat", 4)
    if "calendrier" in groups:
        p.open()
        p.tab("tab_mosque")
        p.tap("mosque_tab_year")
        p.pages("t4-calendrier", 3)
        p.open(calendar=True)
        time.sleep(3)
        p.tab("tab_mosque")
        p.tap("mosque_tab_year")
        p.pages("t4-calendrier-lu", 6)
        p.top()
        if p.tap("timetable_verify"):
            time.sleep(4)
            p.top()
            p.pages("t4-calendrier-verifie", 7)
            p.top()
            if p.tap("send_to_watch"):
                time.sleep(3)
                p.top()
                p.pages("t4-calendrier-envoye", 3)
    if "qibla" in groups:
        p.open()
        p.tab("qibla_title")
        time.sleep(2)
        p.pages("t5-qibla", 3)
    if "reglages" in groups:
        p.open()
        p.tab("settings_title")
        p.pages("t6-reglages", 8)
        for key in ("settings_city", "set_method", "set_asr", "set_high_lat", "prayer_jumuah", "set_hijri_offset", "set_imsak", "set_special", "set_digits"):
            if key == "set_digits" and tag.startswith("tr"):
                continue
            p.top()
            if p.tap(key):
                p.shot("t6-reglages-" + key.replace("settings_", "").replace("set_", "").replace("_", "-"))
                p.back()
    if "aide" in groups:
        p.open()
        p.tab("help_title")
        p.pages("t7-aide", 7)


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    run(sys.argv[1], sys.argv[2], sys.argv[3:] or ["accueil", "configurer", "mosquee", "calendrier", "qibla", "reglages", "aide"])
