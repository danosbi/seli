# -*- coding: utf-8 -*-
"""La partie « Aiguilles et Galet » des pages web de relecture (appelée par relecture_web.py).

Ces cadrans reprennent les textes de Seli (prières, dates, jours spéciaux), déjà relus dans les autres parties. On ne montre
donc que ce qui est nouveau : les mots de l'éditeur du cadran, les questions où l'on hésite et les fiches Google Play.

Numéros des fiches : A1 et G1 pour les cadrans, A2 à A4 et G2 à G4 pour leurs fiches Play, et la suite des « Q » pour les questions.
"""
import json
import pathlib
from xml.etree import ElementTree

from PIL import Image

import check_play_listing as play
from relecture import ROOT
from sens import unescape

QUESTIONS_FILE = pathlib.Path(__file__).resolve().parent / "relecture_web/cadrans.json"
FRENCH_TITLE = "Nouveaux cadrans : Aiguilles et Galet"
LOCALES = {"ar": "ar-EG", "tr": "tr-TR", "ur": "ur-PK"}
LISTING_FIELDS = (("title", "titre"), ("short", "description courte"), ("long", "description longue"))

# Mots propres à chaque cadran, dans l'ordre de l'éditeur. Les autres chaînes sont les mêmes que dans Seli.
FACES = (
    {
        "letter": "A",
        "name": "Aiguilles",
        "folder": "aiguilles",
        "capture": "p192-{language}.jpg",
        "strings": ("app_name", "cfg_coloris", "col_terre", "col_nuit", "col_sauge", "slot_perle", "slot_gauche", "slot_droite", "slot_bas"),
    },
    {
        "letter": "G",
        "name": "Galet",
        "folder": "galet",
        "capture": "8-{locale}.jpg",
        "strings": ("color_teal", "color_sand", "slot_left", "slot_middle", "slot_right", "slot_top"),
    },
)


def read_strings(path):
    """{clé : texte} d'un fichier strings.xml."""
    return {node.get("name"): unescape(node.text or "") for node in ElementTree.parse(path).iter("string")}


def face_screen(face, language):
    """Le cadran en image, avec ses mots nouveaux et leur sens."""
    file_name = face["capture"].format(language=language, locale=LOCALES[language])
    capture = ROOT / "docs/cadrans-payants" / face["folder"] / "images" / file_name
    resources = ROOT / "faces" / face["folder"] / "app/src/main/res"
    translated = read_strings(resources / f"values-{language}/strings.xml")
    french = read_strings(resources / "values-fr/strings.xml")
    width, height = Image.open(capture).size
    return {
        "id": face["letter"] + "1",
        "title": f"Cadran {face['name']}",
        "image": f"{face['folder']}.jpg",
        "image_path": capture,
        "width": width,
        "height": height,
        "round": True,
        "pairs": [(translated[key], french[key]) for key in face["strings"]],
    }


def read_listings(face):
    """Les fiches Play du cadran, par langue. parse() ne lit que la section « ## 4. » : on lui présente tout le fichier ainsi."""
    text = (ROOT / "docs/cadrans-payants" / face["folder"] / "fiches-play.md").read_text(encoding="utf-8")
    return play.parse("## 4.\n" + text.replace("## ", "### "))


def face_listing(face, language):
    listings = read_listings(face)
    translated, french = listings[f"Cadran — {language.upper()}"], listings["Cadran — FR"]
    return [
        {
            "id": f"{face['letter']}{number}",
            "title": f"{face['name']}, fiche Google Play : {label}",
            "listing": translated[field].strip(),
            "french": french[field].strip(),
        }
        for number, (field, label) in enumerate(LISTING_FIELDS, 2)
    ]


def read_faces_part(language, first_question):
    """La partie complète, au même format que celles de relecture_web.py."""
    texts = json.loads(QUESTIONS_FILE.read_text(encoding="utf-8"))[language]
    screens = [face_screen(face, language) for face in FACES]
    questions = [
        {"id": f"Q{number}", "title": f"Q{number}", **question}
        for number, question in enumerate(texts["questions"], first_question)
    ]
    listings = [item for face in FACES for item in face_listing(face, language)]
    return {"id": "faces", "title": texts["title"], "french": FRENCH_TITLE, "items": screens + questions + listings}
