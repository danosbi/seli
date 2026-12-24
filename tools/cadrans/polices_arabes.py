#!/usr/bin/env python3
"""Ajoute les lettres et chiffres arabes et ourdous (Noto Sans Arabic) aux trois polices Outfit du cadran Galet.

Outfit n'a pas l'arabe : sans ceci, chaque montre prend sa propre police (une Naskh à pleins et déliés sur Wear OS), plus
petite que le reste et différente selon la marque. Un cadran ne peut pas nommer de police de repli : les deux doivent être dans
le même fichier. Les deux polices sont libres (SIL OFL 1.1, licences dans tools/cadrans/polices).

Usage : python3 tools/cadrans/polices_arabes.py     (seulement si une police source change ; les résultats sont dans le dépôt)
"""
import os
import tempfile
import unicodedata

from fontTools import merge, subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FONTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "polices")
SOURCE = os.path.join(FONTS, "source")
WEIGHTS = {"outfit_light": 300, "outfit_medium": 500, "outfit_semibold": 600}

# Ponctuation, lettres arabes et leurs signes, chiffres ٠-٩ ; puis les lettres propres à l'ourdou et les chiffres ۰-۹.
CHARACTERS = ([0x060C, 0x061B, 0x061F, 0x066A, 0x066B, 0x066C, 0x06D4] + list(range(0x0621, 0x0656)) + list(range(0x0660, 0x066A))
              + [ord(letter) for letter in "ٹپچڈڑژکگںھہۂۃیےۓئۀ"] + list(range(0x06F0, 0x06FA)))


def presentation_forms():
    """formes liées de ces lettres (début, milieu, fin de mot). La montre lie seule les lettres ; ces codes ne servent qu'à
    mesurer les textes sur l'ordinateur (tools/wff/polices.py). Ils ne pèsent rien : les dessins sont déjà là."""
    wanted = {chr(code) for code in CHARACTERS}
    codes = [*range(0xFB50, 0xFE00), *range(0xFE70, 0xFEFD)]
    return [code for code in codes if unicodedata.decomposition(chr(code)) and
            all(chr(int(base, 16)) in wanted for base in unicodedata.decomposition(chr(code)).split()[1:])]


def arabic_only(weight, path):
    """Noto Sans Arabic à cette graisse, réduite à [CHARACTERS] avec leurs liaisons"""
    font = instancer.instantiateVariableFont(TTFont(os.path.join(SOURCE, "noto_sans_arabic_variable.ttf")), {"wght": weight, "wdth": 100})
    options = subset.Options(layout_features=["*"], notdef_outline=True)
    reducer = subset.Subsetter(options)
    reducer.populate(unicodes=CHARACTERS + presentation_forms())
    reducer.subset(font)
    font.save(path)


def main():
    for name, weight in WEIGHTS.items():
        latin = os.path.join(SOURCE, f"{name}.ttf")
        with tempfile.TemporaryDirectory() as folder:
            arabic = os.path.join(folder, "arabe.ttf")
            arabic_only(weight, arabic)
            merged = merge.Merger().merge([latin, arabic])
        # Hauteur de ligne d'Outfit : toutes les places du cadran sont calculées avec elle.
        original = TTFont(latin)
        for table, fields in (("hhea", ("ascent", "descent", "lineGap")),
                              ("OS/2", ("sTypoAscender", "sTypoDescender", "sTypoLineGap", "usWinAscent", "usWinDescent"))):
            for field in fields:
                setattr(merged[table], field, getattr(original[table], field))
        merged.save(os.path.join(FONTS, f"{name}.ttf"))
        print(f"{name} : {os.path.getsize(os.path.join(FONTS, name + '.ttf')) // 1024} Ko")


if __name__ == "__main__":
    main()
