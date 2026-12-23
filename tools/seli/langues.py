# -*- coding: utf-8 -*-
"""Textes arabes, turcs et ourdous de Seli (montre, téléphone, cadran), tirés d'une seule source par langue :
tools/seli/langues/{ar,tr,ur}.txt (« clé = texte », listes « a|b », pluriels « clé#quantité », cadran « face.clé »).

Usage : python3 tools/seli/langues.py            écrit apps/seli/app/src/main/res/values-{ar,tr,ur}/strings.xml
        (puis gen_phone_strings.py pour le téléphone et gen_face.py pour le cadran, qui lisent la même source)

Refuse d'écrire si une chaîne manque, est en trop, ou n'a pas les mêmes paramètres que l'anglais.
"""
import pathlib
import re

HERE = pathlib.Path(__file__).resolve().parent
RES = HERE.parents[1] / "apps/seli/app/src/main/res"
CODES = ("ar", "tr", "ur")
QUANTITIES = {"ar": ("zero", "one", "two", "few", "many", "other"), "tr": ("one", "other"), "ur": ("one", "other")}
# L'espace insécable U+00A0 s'écrit « ~ » dans la source, pour se voir.
PARAM = re.compile(r"%(?:\d+\$)?0?\d*[ds]|\^\d")


def source(code):
    out = {}
    for n, line in enumerate((HERE / f"langues/{code}.txt").read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip() or line.startswith("# "):
            continue
        key, sep, value = line.partition(" = ")
        if not sep or not re.fullmatch(r"[a-z_0-9.]+(#[a-z]+)?", key):
            raise SystemExit(f"{code}.txt, ligne {n} : illisible : {line}")
        if key in out:
            raise SystemExit(f"{code}.txt, ligne {n} : {key} en double")
        value = value.strip()
        if len(value) > 1 and value[0] == value[-1] == '"':
            value = value[1:-1]
        out[key] = value.replace("~", "\u00a0")
    return out


RTL = ("ar", "ur")
RLM = "\u200f"


def direction(code, text):
    """Phrase arabe ou ourdoue qui commence par un mot latin (« Seli… ») ou par un nom inconnu (« %1$s… », souvent une
    ville en lettres latines) : marque invisible de droite à gauche devant, sinon tuile, complications, notifications
    et cadran l'écrivent dans l'ordre gauche-droite (vu sur Wear OS 4 le 23/12)."""
    if code not in RTL or not re.search("[\u0600-\u06ff]", text):
        return text
    first = re.search(r"%(?:\d+\$)?s|\^\d|[A-Za-z]|[\u0620-\u06ff]", re.sub(r"%(?:\d+\$)?0?\d*d", "", text))
    return RLM + text if first and not "\u0600" <= first[0][0] <= "\u06ff" else text


def face(code):
    return {k[5:]: direction(code, v) for k, v in source(code).items() if k.startswith("face.")}


def params(text):
    return sorted(PARAM.findall(text))


def esc(t):
    t = t.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'").replace('"', '\\"')
    return f'"{t}"' if t != t.strip(" ") else t


def entries(path):
    """[(genre, nom, corps)] des chaînes d'un strings.xml, dans l'ordre, sans les non traduisibles"""
    xml = re.sub(r"<!--.*?-->", "", pathlib.Path(path).read_text(encoding="utf-8"), flags=re.S)
    return [(m[1], m[2], m[4]) for m in re.finditer(r'<(string|string-array|plurals) name="([a-z_0-9]+)"([^>]*)>(.*?)</\1>', xml, re.S)
            if 'translatable="false"' not in m[3]]


def render(code, kind, name, model, src):
    """Lignes XML de [name] dans la langue [code] ; [model] = texte(s) anglais, pour contrôler les paramètres"""
    def check(text, ref, key):
        if params(text) != params(ref):
            raise SystemExit(f"{code} : {key} : paramètres {params(text)} au lieu de {params(ref)}")
        return esc(direction(code, text))
    if kind == "string":
        return [f'    <string name="{name}">{check(src[name], model, name)}</string>']
    if kind == "plurals":
        items = [f'        <item quantity="{q}">{esc(direction(code, src[f"{name}#{q}"]))}</item>' for q in QUANTITIES[code]]
        if params(src[f"{name}#other"]) != params(model["other"]):
            raise SystemExit(f"{code} : {name}#other : paramètres perdus")
        return [f'    <plurals name="{name}">', *items, '    </plurals>']
    values = src[name].split("|")
    if len(values) != len(model):
        raise SystemExit(f"{code} : {name} : {len(values)} éléments au lieu de {len(model)}")
    return [f'    <string-array name="{name}">', *(f"        <item>{esc(v)}</item>" for v in values), '    </string-array>']


def model(kind, body):
    if kind == "string":
        return body
    if kind == "plurals":
        return dict(re.findall(r'<item quantity="([a-z]+)">(.*?)</item>', body, re.S))
    return re.findall(r"<item>(.*?)</item>", body, re.S)


def main():
    english = entries(RES / "values-en/strings.xml")
    for code in CODES:
        src = source(code)
        missing = [n for k, n, _ in english if (n if k != "plurals" else f"{n}#other") not in src]
        if missing:
            raise SystemExit(f"{code} : manquent {missing}")
        lines = ['<?xml version="1.0" encoding="utf-8"?>',
                 f"<!-- Généré par tools/seli/langues.py depuis tools/seli/langues/{code}.txt : ne pas modifier ici. -->",
                 "<resources>"]
        for kind, name, body in english:
            lines += render(code, kind, name, model(kind, body), src)
        lines.append("</resources>")
        folder = RES / f"values-{code}"
        folder.mkdir(exist_ok=True)
        (folder / "strings.xml").write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"{code} : {len(english)} textes de la montre")


if __name__ == "__main__":
    main()
