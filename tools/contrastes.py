#!/usr/bin/env python3
"""Contrastes WCAG 2.1 des cadrans payants : 4,5:1 au moins pour les textes, 3:1 pour les très grands chiffres et les traits.

Chaque générateur (tools/cadrans/gen_<cadran>.py) déclare CONTRASTES : [(libellé, couleur, fond, minimum)], avec un fond par
cas (sur un dégradé : la couleur la plus défavorable sous le texte). Couleurs « #RRGGBB » ou « #FFRRGGBB ».
Usage : python3 tools/contrastes.py [aiguilles] [galet]        code de sortie 1 si un contraste manque
"""
import importlib
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "cadrans"))


def lum(c):
    c = c.lstrip("#")[-6:]
    v = [int(c[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    r, g, b = (x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in v)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def ratio(a, b):
    x, y = sorted((lum(a), lum(b)), reverse=True)
    return (x + 0.05) / (y + 0.05)


if __name__ == "__main__":
    bad = 0
    for slug in sys.argv[1:] or [s for s in ("aiguilles", "galet") if os.path.exists(os.path.join(sys.path[0], f"gen_{s}.py"))]:
        for label, fg, bg, least in importlib.import_module(f"gen_{slug}").CONTRASTES:
            r = ratio(fg, bg)
            bad += r < least
            print(f"{'ok ' if r >= least else 'NON'} {slug:10} {r:5.2f} (min {least})  {label}  {fg} sur {bg}")
    print("contrastes insuffisants :", bad)
    sys.exit(1 if bad else 0)
