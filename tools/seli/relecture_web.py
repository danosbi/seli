# -*- coding: utf-8 -*-
"""Construit la page web de relecture d'une langue, à partager par un simple lien.

Le relecteur valide ou corrige chaque écran, puis envoie ses réponses par WhatsApp ou par copie. Il n'y a aucun serveur :
les réponses ne sont enregistrées que dans son navigateur.

Usage : python3 tools/seli/relecture_web.py [ar tr ur]

Entrée : docs/langues/<langue>/relecture-<langue>.html et captures/, écrits par relecture.py.
Sortie : out/relecture-web/<langue>/ (ignoré par git), à publier tel quel.
Sources de la page : relecture_web/ (page.html, style.css, relecture.js, textes.json).
"""
import base64
import html
import json
import pathlib
import re
import shutil
import sys

from PIL import Image

from relecture import DOCS, NAMES, PARTS, ROOT, T
from relecture_cadrans import read_faces_part

SOURCES = pathlib.Path(__file__).resolve().parent / "relecture_web"
OUTPUT = ROOT / "out/relecture-web"
LANGUAGES = ("ar", "tr", "ur")

FRENCH_PART_TITLES = {"ask": "Questions où nous hésitons", "play": "Fiche Google Play"}
FRENCH_PART_TITLES.update({key: title for key, title, _ in PARTS})


def plain_text(fragment):
    """Retire les balises HTML. Les <bdi> deviennent des isolats Unicode, pour garder l'ordre des mots arabes dans le français."""
    fragment = fragment.replace("<bdi>", "\u2068").replace("</bdi>", "\u2069")
    return html.unescape(re.sub(r"<[^>]+>", "", fragment)).strip()


def find_text(pattern, card_html):
    return plain_text(re.search(pattern, card_html, re.S)[1])


def is_translatable(shown, meaning):
    """Écarte les adresses, et les textes d'Android que relecture.py ne sait pas traduire (« de de de… »)."""
    is_address = "@" in shown or "github.io" in shown
    return not is_address and "de de de" not in meaning


def read_question(card_html):
    return {
        "lines": [plain_text(line) for line in re.findall(r'<p dir="ltr">(.*?)</p>', card_html, re.S)],
        "ask": find_text(r'<p class="l"[^>]*>(.*?)</p>', card_html),
    }


def read_play_listing(card_html):
    return {
        "listing": find_text(r'<p class="big"[^>]*>(.*?)</p>', card_html),
        "french": find_text(r'<p class="big fr">(.*?)</p>', card_html),
    }


def read_screen(card_html, capture, is_watch):
    found = re.findall(r"<dt[^>]*>(.*?)</dt><dd>(.*?)</dd>", card_html, re.S)
    pairs = [(plain_text(shown), plain_text(meaning)) for shown, meaning in found]
    width, height = Image.open(capture).size
    return {
        "image": capture.name,
        "image_path": capture,
        "width": width,
        "height": height,
        "round": is_watch,
        "pairs": [pair for pair in pairs if is_translatable(*pair)],
    }


def read_item(card_html, part_key, captures):
    """Une fiche : Q3 est une question, P2 un texte de la fiche Play, un simple numéro est un écran."""
    item_id = card_html[:card_html.index('"')]
    title = re.sub(r"^\w+\. ", "", find_text(r"<h3>(.*?)</h3>", card_html))
    item = {"id": item_id, "title": title}
    if item_id.startswith("Q"):
        item.update(read_question(card_html))
    elif item_id.startswith("P"):
        item.update(read_play_listing(card_html))
    else:
        item.update(read_screen(card_html, captures.pop(int(item_id)), is_watch=part_key != "phone"))
    return item


def read_parts(language):
    """Les parties du dossier et leurs fiches, dans l'ordre. Échoue si une fiche ou une capture est oubliée."""
    folder = DOCS / language
    page = (folder / f"relecture-{language}.html").read_text(encoding="utf-8")
    captures = {int(path.name[:3]): path for path in (folder / "captures").glob("*.jpg")}
    parts = []
    for section in page.split('<h2 id="')[1:]:
        key = section[:section.index('"')]
        cards = section.split('<div class="card" data-item="')[1:]
        parts.append({
            "id": key,
            "title": T[language]["parts"][key],
            "french": FRENCH_PART_TITLES[key],
            "items": [read_item(card, key, captures) for card in cards],
        })
    assert not captures, f"captures sans fiche : {sorted(captures)}"
    assert sum(len(part["items"]) for part in parts) == page.count('data-item="'), "fiches oubliées"
    return parts


def write_images(part, output_folder):
    """Les captures d'une partie dans un seul fichier : 8 fichiers au lieu de 170, chargés quand la partie s'ouvre."""
    images = {}
    for item in part["items"]:
        if "image" in item:
            content = item.pop("image_path").read_bytes()     # le chemin ne doit pas finir dans data.json
            images[item["image"]] = "data:image/jpeg;base64," + base64.b64encode(content).decode()
    if images:
        (output_folder / f"images-{part['id']}.json").write_text(json.dumps(images, indent=1), encoding="utf-8")


def fill_template(language, texts):
    """page.html, où chaque [[NOM]] est remplacé."""
    values = {
        "CODE": language,
        "DIR": T[language]["dir"],
        "NATIVE": NAMES[language][1],
        "TITLE": html.escape(texts["title"]),
        "LEAD": html.escape(texts["lead"]),
        # « < » est échappé pour qu'aucun texte ne puisse fermer la balise <script>.
        "TEXTS": json.dumps(texts, ensure_ascii=False).replace("<", "\\u003c"),
    }
    page = (SOURCES / "page.html").read_text(encoding="utf-8")
    for name, value in values.items():
        page = page.replace(f"[[{name}]]", value)
    return page


def build(language):
    parts = read_parts(language)
    question_count = len(parts[0]["items"])                   # la première partie est celle des questions
    parts.append(read_faces_part(language, first_question=question_count + 1))
    items = [item for part in parts for item in part["items"]]

    texts = json.loads((SOURCES / "textes.json").read_text(encoding="utf-8"))[language]
    texts["code"] = language
    texts["tips"] = T[language]["how"][3:5]     # mots religieux ; noms de villes laissés en lettres latines

    folder = OUTPUT / language
    shutil.rmtree(folder, ignore_errors=True)
    folder.mkdir(parents=True)
    for part in parts:
        write_images(part, folder)
    [face_capture] = (DOCS / language / "captures").glob("*-e-cadran.jpg")
    shutil.copy(face_capture, folder / "cadran.jpg")
    for name in ("style.css", "relecture.js"):
        shutil.copy(SOURCES / name, folder / name)
    (folder / "index.html").write_text(fill_template(language, texts), encoding="utf-8")
    (folder / "data.json").write_text(json.dumps(parts, ensure_ascii=False, indent=1), encoding="utf-8")

    size = sum(path.stat().st_size for path in folder.rglob("*") if path.is_file())
    print(f"{language} : {len(items)} fiches, {len(list(folder.iterdir()))} fichiers, {size // 1024} Ko")


if __name__ == "__main__":
    for requested in sys.argv[1:] or LANGUAGES:
        build(requested)
