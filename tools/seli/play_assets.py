#!/usr/bin/env python3
"""Visuels des deux fiches Google Play, tirés de vraies captures de l'émulateur (rien n'est dessiné à la main).

Entrée : play/captures/<langue>/… (454 × 454 px, emulator-5554, tools/emulateur/wear.py shot). Sortie :

  play/appli/icone-512.png                       carré plein (Google arrondit lui-même)
  play/cadran/icone-512.png                      le cadran rond, jusqu'aux bords (règle WO-G4), sans texte ajouté
  play/<fiche>/presentation-1024x500-<langue>.png  image de présentation
  play/<fiche>/<langue>/montre-N-….png           captures Wear OS : 1:1, sans cadre ni transparence (WO-G5, WO-G6)
  play/<fiche>/<langue>/telephone-N.png          captures « téléphone » 1080 × 1920 (la fiche en exige 2 à 8)

Usage : python3 tools/seli/play_assets.py
"""
import os
import shutil

from PIL import Image, ImageDraw, ImageFilter, ImageFont

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PLAY = os.path.join(REPO, "play")
FONTS = os.path.join(REPO, "faces/seli/app/src/main/res/font")
NIGHT, NIGHT_LIGHT, GOLD = (0x0F, 0x2A, 0x2E), (0x1D, 0x4A, 0x4F), (0xD9, 0xA4, 0x41)
GOLD_LIGHT, SAND, GRAY = (0xF3, 0xD4, 0x8A), (0xF3, 0xEA, 0xD8), (0xB9, 0xC3, 0xBD)

# Captures Wear OS, dans l'ordre de la fiche : (nom du fichier source, nom à envoyer, légende de l'image « téléphone »).
SHOTS = {
    "appli": [
        ("aujourdhui", "aujourdhui", {"fr": "Les prières du jour", "en": "Today's prayers"}),
        ("tuile", "tuile", {"fr": "Une tuile, sans ouvrir l'appli", "en": "A tile, without opening the app"}),
        ("ramadan", "ramadan", {"fr": "Mode Ramadan automatique", "en": "Automatic Ramadan mode"}),
        ("qibla", "qibla", {"fr": "La direction de la Qibla", "en": "The Qibla direction"}),
        ("semaine", "7-jours", None),
        ("tuile-ramadan", "tuile-ramadan", None),
    ],
    "cadran": [
        ("cadran", "jour", {"fr": "La prochaine prière, d'un coup d'œil", "en": "The next prayer at a glance"}),
        ("cadran-ramadan", "ramadan", {"fr": "Imsak et iftar en Ramadan", "en": "Imsak and iftar in Ramadan"}),
        ("cadran-achoura", "jour-special", {"fr": "Les jours spéciaux", "en": "Special days"}),
        ("cadran-vert", "vert", {"fr": "Trois couleurs au choix", "en": "Three accent colours"}),
        ("cadran-blanc", "blanc", None),
        # Ce qu'on voit tant que l'appli Seli n'est pas installée (16/12) : pas de déception après l'installation.
        ("cadran-sans-appli", "sans-appli", {"fr": "Sans l'appli : soleil et dates", "en": "Without the app: sun and dates"}),
    ],
}
# Bandeau au bas d'une image « téléphone » (16/12) : les horaires viennent de l'appli. Jamais sur une capture de montre,
# où Google n'admet aucun texte ajouté (WO-G5).
RIBBONS = {
    "cadran": {"fr": "Horaires de prière avec l'appli Seli", "en": "Prayer times with the Seli app"},
    "cadran-sans-appli": {
        "fr": "Lever et coucher du soleil,\ndate et date hégirienne", "en": "Sunrise and sunset,\ndate and Hijri date",
    },
}
# Image de présentation : titre et phrase, repris des fiches (docs/publication.md, section 4).
BANNERS = {
    "appli": ("aujourdhui", {
        "fr": ("Seli", "Horaires de prière\net Ramadan,\nsur la montre"),
        "en": ("Seli", "Prayer times\n& Ramadan,\non your watch"),
    }),
    "cadran": ("cadran", {
        "fr": ("Seli", "Le cadran : l'heure,\nla prochaine prière,\nla date hégirienne"),
        "en": ("Seli", "The watch face: the time,\nthe next prayer,\nthe Hijri date"),
    }),
}


def font(weight, size):
    return ImageFont.truetype(os.path.join(FONTS, f"hanken_grotesk_{weight}.ttf"), size)


def source(lang, name):
    return Image.open(os.path.join(PLAY, "captures", lang, f"{name}.png")).convert("RGB")


def disc(img, size):
    """Capture ronde (les coins noirs de l'émulateur deviennent transparents)."""
    ss = 4
    mask = Image.new("L", (size * ss, size * ss), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size * ss - 1, size * ss - 1), fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    # Deux pixels de bord retirés : sinon un liseré noir reste autour du cadran.
    img = img.crop((2, 2, img.width - 2, img.height - 2))
    out.paste(img.resize((size, size), Image.LANCZOS), (0, 0), mask.resize((size, size), Image.LANCZOS))
    return out


def app_icon(n=512, ss=4):
    """Le croissant de l'icône de l'appli (ic_launcher_foreground.xml) : zone visible de 72 dp sur 108."""
    m, k = n * ss, n * ss / 72
    img = Image.new("RGB", (m, m), NIGHT)
    d = ImageDraw.Draw(img)
    for (cx, cy, r), color in (((54, 54, 24), GOLD), ((63, 49, 20), NIGHT)):
        x, y, rr = (cx - 18) * k, (cy - 18) * k, r * k
        d.ellipse((x - rr, y - rr, x + rr, y + rr), fill=color)
    return img.resize((n, n), Image.LANCZOS)


def backdrop(w, h, cx, cy, radius):
    """Fond de nuit, un peu plus clair derrière la montre."""
    img = Image.new("RGB", (w, h), NIGHT)
    glow = Image.new("L", (w, h), 0)
    ImageDraw.Draw(glow).ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=255)
    img.paste(Image.new("RGB", (w, h), NIGHT_LIGHT), (0, 0), glow.filter(ImageFilter.GaussianBlur(radius // 3)))
    return img


def put_watch(img, capture, cx, cy, size):
    r, ss = size // 2 + max(4, size // 90), 4
    ring = Image.new("RGBA", (2 * r * ss, 2 * r * ss), (0, 0, 0, 0))
    ImageDraw.Draw(ring).ellipse((0, 0, 2 * r * ss - 1, 2 * r * ss - 1), fill=(0, 0, 0, 255), outline=GOLD + (255,),
                                 width=ss * max(2, size // 220))
    ring = ring.resize((2 * r, 2 * r), Image.LANCZOS)
    img.paste(ring, (cx - r, cy - r), ring)
    img.paste(capture, (cx - size // 2, cy - size // 2), capture)


def banner(slug, lang):
    name, texts = BANNERS[slug]
    title, line = texts[lang]
    img = backdrop(1024, 500, 752, 250, 230)
    put_watch(img, disc(source(lang, name), 400), 752, 250, 400)
    d = ImageDraw.Draw(img)
    lines = line.split("\n")
    top = 250 - (104 + 44 * len(lines)) // 2
    d.text((72, top), title, font=font("bold", 84), fill=GOLD_LIGHT)
    for i, text in enumerate(lines):
        d.text((74, top + 112 + i * 44), text, font=font("semibold", 33), fill=SAND)
    return img


def phone(lang, name, caption):
    img = backdrop(1080, 1920, 540, 1080, 420)
    put_watch(img, disc(source(lang, name), 860), 540, 1080, 860)
    d = ImageDraw.Draw(img)
    size = 76
    while font("bold", size).getlength(caption) > 940:
        size -= 2
    d.text((540, 330), caption, font=font("bold", size), fill=SAND, anchor="mm")
    d.text((540, 440), "Wear OS", font=font("semibold", 40), fill=GOLD_LIGHT, anchor="mm")
    if name in RIBBONS:
        lines = RIBBONS[name][lang].split("\n")
        f, step = font("bold", 48), 62
        half = max(f.getlength(t) for t in lines) / 2 + 56
        top, bottom = 1700 - step * len(lines) / 2 - 34, 1700 + step * len(lines) / 2 + 34
        d.rounded_rectangle((540 - half, top, 540 + half, bottom), radius=56, fill=GOLD)
        for i, t in enumerate(lines):
            d.text((540, 1700 + (i - (len(lines) - 1) / 2) * step), t, font=f, fill=NIGHT, anchor="mm")
    return img


def main():
    for slug, shots in SHOTS.items():
        folder = os.path.join(PLAY, slug)
        shutil.rmtree(folder, ignore_errors=True)
        for lang in ("fr", "en"):
            os.makedirs(os.path.join(folder, lang))
            banner(slug, lang).save(os.path.join(folder, f"presentation-1024x500-{lang}.png"))
            n = 0
            for i, (name, label, caption) in enumerate(shots, 1):
                source(lang, name).save(os.path.join(folder, lang, f"montre-{i}-{label}.png"))
                if caption:
                    n += 1
                    phone(lang, name, caption[lang]).save(os.path.join(folder, lang, f"telephone-{n}.png"))
    app_icon().save(os.path.join(PLAY, "appli", "icone-512.png"))
    disc(source("fr", "cadran"), 512).save(os.path.join(PLAY, "cadran", "icone-512.png"))
    print("play/ : visuels des deux fiches générés")


if __name__ == "__main__":
    main()
