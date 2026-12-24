"""Largeur des textes du cadran, toutes langues. Hanken Grotesk n'a ni l'arabe ni l'ourdou : Wear OS prend alors sa police
Noto Naskh Arabic UI pour ces caractères seulement (tools/wff/polices/, copiée de l'image Wear OS 4, SIL OFL 1.1). Elle
ne sert qu'à mesurer : elle n'est pas livrée avec le cadran. Une police de cadran qui a ses lettres arabes est mesurée telle quelle.

PIL ne lie pas les lettres : chacune est remplacée par sa forme de présentation Unicode (début, milieu, fin de mot).
"""
import os
import unicodedata

from fontTools.ttLib import TTFont
from PIL import ImageFont

HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "polices")


def _arabic(ch):
    return "\u0600" <= ch <= "\u06ff" or "\u0750" <= ch <= "\u077f" or "\ufb50" <= ch <= "\ufefc"


def _forms():
    """{lettre : {"initial" | "medial" | "final" : caractère}} d'après les formes de présentation d'Unicode"""
    out = {}
    for code in [*range(0xFB50, 0xFE00), *range(0xFE70, 0xFEFD)]:
        kind, *base = unicodedata.decomposition(chr(code)).split() or [""]
        if len(base) == 1 and kind in ("<initial>", "<medial>", "<final>"):
            out.setdefault(chr(int(base[0], 16)), {})[kind[1:-1]] = chr(code)
    return out


FORMS = _forms()


def linked(text):
    """[text] avec la forme liée de chaque lettre arabe ; une lettre sans forme connue reste telle quelle"""
    out = []
    for i, ch in enumerate(text):
        mine = FORMS.get(ch, {})
        prev = next((c for c in reversed(text[:i]) if not unicodedata.combining(c)), "")
        nxt = next((c for c in text[i + 1:] if not unicodedata.combining(c)), "")
        before = "initial" in FORMS.get(prev, {}) and "final" in mine
        after = "initial" in mine and "final" in FORMS.get(nxt, {})
        kind = "medial" if before and after else "final" if before else "initial" if after else None
        out.append(mine.get(kind, ch))
    return "".join(out)


class Police:
    """Se comporte comme une police PIL (getlength, getmetrics)."""

    def __init__(self, path, size):
        self.main = ImageFont.truetype(path, int(size))
        # Galet a ses propres lettres arabes (tools/cadrans/polices_arabes.py).
        self.own_arabic = 0x0627 in TTFont(path).getBestCmap()
        weight = "Regular" if "regular" in os.path.basename(path) else "Bold"
        self.arabic = ImageFont.truetype(os.path.join(HERE, f"NotoNaskhArabicUI-{weight}.ttf"), int(size))

    def getlength(self, text):
        total, run, kind = 0.0, "", None
        for ch in linked(text.replace("\u200b", "").replace("\u200f", "")):
            k = _arabic(ch) and not self.own_arabic
            if run and k != kind:
                total += (self.arabic if kind else self.main).getlength(run)
                run = ""
            run, kind = run + ch, k
        return total + ((self.arabic if kind else self.main).getlength(run) if run else 0.0)

    def getmetrics(self):
        return self.main.getmetrics()
