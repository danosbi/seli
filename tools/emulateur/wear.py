#!/usr/bin/env python3
"""Pilotage d'un émulateur Wear OS pour les essais de Seli (captures, touchers par texte).

Usage :
  wear.py [-s SERIE] tap "Texte visible"        touche l'élément dont le texte contient « Texte visible »
  wear.py [-s SERIE] wait "Texte" [secondes]     attend qu'un texte apparaisse à l'écran
  wear.py [-s SERIE] texts                       liste les textes visibles
  wear.py [-s SERIE] shot chemin.png             capture d'écran
  wear.py [-s SERIE] swipe up|down|right         fait défiler (right = retour arrière sur Wear OS)
  wear.py [-s SERIE] type "niort" [envoyer] [azerty]  tape au clavier de la montre, touche par touche (puis envoie)

Saisie : ne pas utiliser « adb shell input text » dans le clavier de la montre (Gboard) : le texte s'affiche mais
le clavier envoie un texte vide et le système revient au choix voix / clavier (essai Wear OS 7 du 01/12). « type »
touche les vraies touches (disposition QWERTY de Gboard pour Wear, écran rond de 454 px : vérifiée sur Wear OS 7).

Le texte est cherché dans l'arbre d'accessibilité (uiautomator dump) : marche avec Compose.
"""

import argparse
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")

# Clavier Gboard pour Wear (QWERTY, écran de 454 px) : centre de chaque touche.
KEYS = {}
for row, y, xs in (("qwertyuiop", 203, (37, 83, 121, 162, 205, 246, 288, 331, 372, 416)),
                   ("asdfghjkl", 268, (44, 89, 135, 180, 227, 272, 318, 364, 410)),
                   ("zxcvbnm", 337, (84, 131, 178, 227, 273, 320, 370))):
    for ch, x in zip(row, xs):
        KEYS[ch] = (x, y)
KEYS[" "] = (227, 404)
SEND = (376, 131)

# Gboard en français (AZERTY, image Wear OS 4 de 5554, relevé le 01/12) : mêmes colonnes pour les deux premières
# rangées, six touches sur la troisième.
AZERTY = {}
for row, y, xs in (("azertyuiop", 203, (37, 83, 121, 162, 205, 246, 288, 331, 372, 416)),
                   ("qsdfghjklm", 268, (40, 85, 124, 165, 206, 248, 290, 330, 370, 412)),
                   ("wxcvbn", 333, (87, 143, 199, 255, 309, 366))):
    for ch, x in zip(row, xs):
        AZERTY[ch] = (x, y)
AZERTY[" "] = (227, 404)


def adb(serial, *args, capture=True):
    cmd = [ADB] + (["-s", serial] if serial else []) + list(args)
    return subprocess.run(cmd, capture_output=capture, check=True).stdout


def nodes(serial):
    adb(serial, "shell", "uiautomator", "dump", "/sdcard/seli-ui.xml")
    xml = adb(serial, "exec-out", "cat", "/sdcard/seli-ui.xml").decode("utf-8", "replace")
    root = ET.fromstring(xml[xml.index("<?xml"):] if "<?xml" in xml else xml)
    for n in root.iter("node"):
        label = n.get("text") or n.get("content-desc") or ""
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if label and m:
            x1, y1, x2, y2 = map(int, m.groups())
            yield label, ((x1 + x2) // 2, (y1 + y2) // 2)


def find(serial, text):
    """Correspondance exacte d'abord, sinon premier texte qui contient la recherche."""
    found = list(nodes(serial))
    for label, center in found:
        if label.strip().lower() == text.lower():
            return label, center
    for label, center in found:
        if text.lower() in label.lower():
            return label, center
    return None


def main():
    p = argparse.ArgumentParser()
    p.add_argument("-s", "--serial")
    p.add_argument("cmd")
    p.add_argument("args", nargs="*")
    a = p.parse_args()

    if a.cmd == "tap":
        hit = None
        for _ in range(3):  # l'élément peut être hors écran : on fait défiler pour le chercher
            hit = find(a.serial, a.args[0])
            if hit:
                break
            adb(a.serial, "shell", "input", "swipe", "227", "380", "227", "150", "300")
            time.sleep(0.8)
        if not hit:
            sys.exit(f"introuvable : {a.args[0]}")
        adb(a.serial, "shell", "input", "tap", str(hit[1][0]), str(hit[1][1]))
        print(f"toucher : {hit[0]!r} {hit[1]}")
    elif a.cmd == "wait":
        limit = time.time() + float(a.args[1] if len(a.args) > 1 else 20)
        while time.time() < limit:
            if find(a.serial, a.args[0]):
                print(f"présent : {a.args[0]}")
                return
            time.sleep(1)
        sys.exit(f"absent après attente : {a.args[0]}")
    elif a.cmd == "texts":
        for label, center in nodes(a.serial):
            print(center, label.replace("\n", " / "))
    elif a.cmd == "shot":
        data = adb(a.serial, "exec-out", "screencap", "-p")
        with open(a.args[0], "wb") as f:
            f.write(data)
        print(a.args[0])
    elif a.cmd == "swipe":
        moves = {"up": (227, 380, 227, 150), "down": (227, 150, 227, 380), "right": (30, 227, 400, 227)}
        x1, y1, x2, y2 = moves[a.args[0]]
        adb(a.serial, "shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), "300")
    elif a.cmd == "type":
        text = a.args[0].lower()
        keys = AZERTY if "azerty" in a.args[1:] else KEYS
        unknown = sorted(set(text) - set(keys))
        if unknown:
            sys.exit(f"touches absentes de la disposition : {unknown} (lettres a–z et espace seulement)")
        for ch in text:
            x, y = keys[ch]
            adb(a.serial, "shell", "input", "tap", str(x), str(y))
            time.sleep(0.35)
        if "envoyer" in a.args[1:]:
            time.sleep(0.8)
            adb(a.serial, "shell", "input", "tap", str(SEND[0]), str(SEND[1]))
        print(f"tapé : {text!r}")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
