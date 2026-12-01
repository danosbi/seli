#!/usr/bin/env python3
"""Images de la fiche Google Play préparées dans play/ (demande de Daouda du 01/12/2026).

- play/cadran/icone-ronde-512.png : icône du cadran, 512 × 512 px, ronde (coins transparents), même dessin que
  l'icône du cadran (croissant doré sur fond de nuit, gen_face.py).
- Les captures carrées de l'appli (play/appli/) sont prises sur emulator-5554 avec tools/emulateur/wear.py shot
  (454 × 454 px, rapport 1:1, sans cadre) : voir docs/publication.md, section 2.

Usage : python3 tools/seli/play_assets.py
"""
import os

from PIL import Image, ImageDraw

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
NIGHT, GOLD = (0x0F, 0x2A, 0x2E, 255), (0xD9, 0xA4, 0x41, 255)


def icon(n: int, ss: int = 4) -> Image.Image:
    """Même dessin que l'icône du cadran (gen_face.images), à la taille n."""
    m = n * ss
    big = Image.new("RGBA", (m, m), (0, 0, 0, 0))
    g = ImageDraw.Draw(big)
    g.ellipse((0, 0, m - 1, m - 1), fill=NIGHT)
    r = m * 0.30
    cx, cy = m * 0.47, m * 0.5
    g.ellipse((cx - r, cy - r, cx + r, cy + r), fill=GOLD)
    r2 = r * 0.84
    g.ellipse((cx - r2 + r * 0.42, cy - r2 - r * 0.18, cx + r2 + r * 0.42, cy + r2 - r * 0.18), fill=NIGHT)
    return big.resize((n, n), Image.LANCZOS)


if __name__ == "__main__":
    out = os.path.join(REPO, "play", "cadran", "icone-ronde-512.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    icon(512).save(out)
    print(out)
