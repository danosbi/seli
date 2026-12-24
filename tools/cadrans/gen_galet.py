#!/usr/bin/env python3
"""Génère le cadran « Galet » (faces/galet) : cahier docs/cadrans-payants/cahier.md, puis planche « après la revue extérieure »
(24/12/2026).

Une seule version, Watch Face Format 2 (Wear OS 5 et plus) : la météo, les textes courbes et la lecture d'un réglage dans une
expression n'existent pas avant. hasCode="false", aucune permission : la prière vient de l'appli Seli par ses complications, la
santé des fournisseurs de la montre.

Emplacements, dans l'ordre où TalkBack les lit (l'ordre de déclaration), huit au plus :
  1  date hégirienne   Seli (HijriDateService)      sans Seli : la date seule, sur la ligne de la batterie
  0  pastille          Seli (FacePrayerService)     sans Seli : lever ou coucher du soleil
  6  ligne du bas      Seli (FaceLineService)       sans Seli, ou sans iqama connue : phase de la lune
  3  jauge de gauche   pas
  4  jauge du milieu   cœur
  5  jauge de droite   notifications
  7  côté gauche       au choix (calories conseillées)
  8  côté droit        au choix (minutes actives conseillées)

Réglage « Affichage » : chaque emplacement n'est déclaré qu'une fois, et dessiné ou non selon le niveau (prototype du 24/12,
docs/decisions.md). Déclaré deux fois, le choix de l'utilisateur serait perdu en changeant de niveau.

Usage : python3 tools/cadrans/gen_galet.py     puis  python3 tools/wff/wf.py validate galet
                                                     python3 tools/wff/lint_faces.py galet
Captures de comparaison : GALET_JAUGE=0.4 (taux forcé), GALET_ACCENT=or|sable, GALET_AFFICHAGE=1|2 (niveau par défaut),
GALET_METEO=-12 (température forcée, nuage : l'émulateur n'a pas de météo), GALET_COTES=jauge|texte (calories et minutes
actives d'essai, version debug de Seli). Regénérer sans elles avant de committer.
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw

import commun as C

sys.path.insert(0, os.path.join(C.REPO, "tools", "seli"))
import langues  # noqa: E402  (textes déjà traduits de Seli)

SLUG = "galet"
S = C.S
FONTS = ("outfit_light", "outfit_medium", "outfit_semibold")
LIGHT, MED, SEMI = FONTS
CREAM, DIM, GOLD_DIM = "#FFF2ECE0", "#FF9C988F", "#FFA88A4E"     # crème ; veille : gris, prière et date hégirienne
TRACK, WELL, EDGE_DIM = "#FF262626", "#FF0E0E0E", "#FF2C3A38"    # jauges ; bord de la pastille en veille
FORCED = os.environ.get("GALET_JAUGE")
FORCED_WEATHER = os.environ.get("GALET_METEO")
SIDE_TRIAL = os.environ.get("GALET_COTES")       # « jauge » ou « texte » : les fournisseurs d'essai de Seli (version debug) sur les côtés

# Teinte de la pastille selon le numéro envoyé par Seli (FacePrayerService) : (remplissage, fond). Texte crème à 4,5:1 au moins.
PRAYER_COLORS = {
    1: ("#FF396AAB", "#FF0C1117"),      # Fajr
    2: ("#FF396AAB", "#FF0C1117"),      # Chourouq
    3: ("#FF836517", "#FF19150A"),      # Dhohr, Joumou'a
    4: ("#FFA05717", "#FF1A110A"),      # Asr
    5: ("#FFB44534", "#FF180E0C"),      # Maghrib, iftar
    6: ("#FF5361BE", "#FF0D0E17"),      # Icha
}
URGENT = "#FFF3D48A"                    # bord des 15 dernières minutes

# Réglage « Affichage » : la valeur dans une expression est l'identifiant de l'option choisie.
FULL, NO_SIDES, MINIMAL = "0", "1", "2"
LEVEL = "[CONFIGURATION.affichage]"
IS_MINIMAL = f"{LEVEL} == {MINIMAL}"

# Couleur d'accent, un seul réglage : [0] texte clair (date hégirienne, secondes), [1] remplissage de la pastille, au plus
# clair (bout de la jauge), [2] fond de la pastille, [3] fond des secondes, [4] « dans 2 h 54 » et traits de la limite.
# Le remplissage [1] ne sert qu'à une jauge qui ne vient pas de Seli. La maquette va de #127A6C à #2FD3B4, où le texte crème tombe à 1,6:1. La teinte est gardée, la clarté
# s'arrête là où le crème et « dans 2 h 54 » restent à 4,5:1 (SHADE l'assombrit encore vers le début de la jauge).
ACCENTS = {
    "sarcelle": ("#FF7DF0D6", "#FF117568", "#FF0C1F1C", "#FF0E3B35", "#FFBFF7EA"),
    "or": ("#FFF3D48A", "#FF816126", "#FF1F1809", "#FF3B2D10", "#FFF7E6BC"),
    "sable": ("#FFE6D9BE", "#FF736852", "#FF1D1A14", "#FF38322A", "#FFF0E8D8"),
}
SHADE = "#30000000"
A = [f"[CONFIGURATION.accent.{i}]" for i in range(5)]

CONTRASTES = [("heure", CREAM, "#FF000000", 3), ("date", CREAM, "#FF000000", 4.5), ("valeurs des jauges", CREAM, "#FF000000", 4.5),
              ("AM / PM", DIM, "#FF000000", 4.5), ("veille : heure", DIM, "#FF000000", 3),
              ("veille : date, « dans 2 h 54 »", DIM, "#FF000000", 4.5), ("veille : prière, date hégirienne", GOLD_DIM, "#FF000000", 4.5)]
for _n, (_light, _fill, _bg, _sec, _sub) in ACCENTS.items():
    CONTRASTES += [(f"{_n} : date hégirienne", _light, "#FF000000", 4.5), (f"{_n} : secondes", _light, _sec, 4.5),
                   (f"{_n} : prière sur le fond sombre", CREAM, _bg, 4.5), (f"{_n} : prière sur le remplissage le plus clair", CREAM, _fill, 4.5),
                   (f"{_n} : « dans 2 h 54 » sur le fond sombre", _sub, _bg, 4.5),
                   (f"{_n} : « dans 2 h 54 » sur le remplissage le plus clair", _sub, _fill, 4.5),
                   (f"{_n} : traits de la limite sur le remplissage", _sub, _fill, 3), (f"{_n} : traits de la limite sur le fond", _sub, _bg, 3),
                   (f"{_n} : soleil dans la pastille", "#FF" + C.SUN[1:], _bg, 3)]
CONTRASTES += [(f"jauge {n}", c, WELL, 3) for n, c in (("pas", C.STEPS), ("cœur", C.HEART), ("autre donnée", CREAM))]
CONTRASTES += [(f"pastille {_n}, {_part}", CREAM, _color, 4.5) for _n, _pair in PRAYER_COLORS.items() for _part, _color in zip(("remplissage", "fond"), _pair)]
CONTRASTES += [(f"15 dernières minutes, bord sur la teinte {_n}", URGENT, _pair[0], 3) for _n, _pair in PRAYER_COLORS.items()]
CONTRASTES += [("batterie", C.BATTERY, "#FF000000", 3), ("météo", C.WEATHER, "#FF000000", 3)]


# ---------------------------------------------------------------- textes
def seli_texts():
    """textes du cadran Seli repris tels quels (arabe, turc, ourdou : tools/seli/langues)"""
    fr_en = {"slot_next": ("Next prayer", "Prochaine prière"), "slot_hijri": ("Hijri date", "Date hégirienne"),
             "cfg_accent": ("Accent colour", "Couleur d'accent"), "color_gold": ("Gold", "Or"),
             "open_setup": ("Open Seli to set up", "Ouvrez Seli pour configurer"),
             "open_or_install": ("Open or install Seli", "Ouvrez ou installez Seli"),
             "get_seli": ("Prayers: Seli app", "Prières : appli Seli"),
             "sr_heure": ("%1$s:%2$s%3$s", "%1$s h %2$s%3$s"), "sr_batterie": ("Battery %1$s percent", "Batterie %1$s pour cent")}
    own = {c: langues.face(c) for c in langues.CODES}
    out = {k: dict({"en": en, "fr": fr}, **{c: own[c][k] for c in own}) for k, (en, fr) in fr_en.items()}
    for k in ("open_setup", "open_or_install", "get_seli"):      # une seule ligne : tout est lié
        out[k] = {c: t.replace(" ", "\u00a0") for c, t in out[k].items()}
    return out


ALL = ("en", "fr", "ar", "tr", "ur")
STRINGS = dict(seli_texts(), **{
    "app_name": {k: "Galet" for k in ALL},
    "color_teal": {"en": "Teal", "fr": "Sarcelle", "ar": "تركوازي", "tr": "Turkuaz", "ur": "فیروزی"},
    "color_sand": {"en": "Sand", "fr": "Sable", "ar": "رملي", "tr": "Kum", "ur": "ریتیلا"},
    "slot_left": {"en": "Left gauge", "fr": "Jauge de gauche", "ar": "المؤشر الأيسر", "tr": "Sol gösterge", "ur": "بایاں گیج"},
    "slot_middle": {"en": "Middle gauge", "fr": "Jauge du milieu", "ar": "المؤشر الأوسط", "tr": "Orta gösterge", "ur": "درمیانی گیج"},
    "slot_right": {"en": "Right gauge", "fr": "Jauge de droite", "ar": "المؤشر الأيمن", "tr": "Sağ gösterge", "ur": "دایاں گیج"},
    "slot_side_left": {"en": "Left side", "fr": "Côté gauche", "ar": "الجانب الأيسر", "tr": "Sol kenar", "ur": "بایاں کنارہ"},
    "slot_side_right": {"en": "Right side", "fr": "Côté droit", "ar": "الجانب الأيمن", "tr": "Sağ kenar", "ur": "دایاں کنارہ"},
    "slot_line": {"en": "Bottom line", "fr": "Ligne du bas", "ar": "السطر السفلي", "tr": "Alt satır", "ur": "نچلی سطر"},
    "cfg_affichage": {"en": "Display", "fr": "Affichage", "ar": "العرض", "tr": "Görünüm", "ur": "ڈسپلے"},
    "level_full": {"en": "Full", "fr": "Complet", "ar": "كامل", "tr": "Tam", "ur": "مکمل"},
    "level_no_sides": {"en": "No side data", "fr": "Sans les côtés", "ar": "بدون الجوانب", "tr": "Kenarlar olmadan", "ur": "کناروں کے بغیر"},
    "level_minimal": {"en": "Minimal", "fr": "Épuré", "ar": "مبسّط", "tr": "Sade", "ur": "سادہ"},
    # Phases de la lune, dans l'ordre de [MOON_PHASE_TYPE]
    "moon_0": {"en": "New moon", "fr": "Nouvelle lune", "ar": "محاق", "tr": "Yeni ay", "ur": "نیا چاند"},
    "moon_1": {"en": "Waxing crescent", "fr": "Premier croissant", "ar": "هلال متزايد", "tr": "Büyüyen hilal", "ur": "بڑھتا ہلال"},
    "moon_2": {"en": "First quarter", "fr": "Premier quartier", "ar": "التربيع الأول", "tr": "İlk dördün", "ur": "پہلا چوتھائی"},
    "moon_3": {"en": "Waxing gibbous", "fr": "Gibbeuse croissante", "ar": "أحدب متزايد", "tr": "Büyüyen ay", "ur": "بڑھتا چاند"},
    "moon_4": {"en": "Full moon", "fr": "Pleine lune", "ar": "بدر", "tr": "Dolunay", "ur": "پورا چاند"},
    "moon_5": {"en": "Waning gibbous", "fr": "Gibbeuse décroissante", "ar": "أحدب متناقص", "tr": "Küçülen ay", "ur": "گھٹتا چاند"},
    "moon_6": {"en": "Last quarter", "fr": "Dernier quartier", "ar": "التربيع الأخير", "tr": "Son dördün", "ur": "آخری چوتھائی"},
    "moon_7": {"en": "Waning crescent", "fr": "Dernier croissant", "ar": "هلال متناقص", "tr": "Küçülen hilal", "ur": "گھٹتا ہلال"},
    "sr_meteo": {"en": "Weather: %1$s %2$s", "fr": "Météo : %1$s %2$s", "ar": "الطقس: %1$s %2$s", "tr": "Hava durumu: %1$s %2$s", "ur": "موسم: %1$s %2$s"},
    "sr_muet": {k: "" for k in ALL},
})

# « dans 2 h 54 » : formes déjà traduites de Seli (cmp_moment_in et duration_*). {h} heures, {m} minutes.
COUNTDOWN = {"en": ("in {h} h {m} min", "in {m} min"), "fr": ("dans {h} h {m}", "dans {m} min"), "ar": ("بعد {h} س {m} د", "بعد {m} د"),
             "tr": ("{h} sa {m} dk sonra", "{m} dk sonra"), "ur": ("{h} گھ {m} م میں", "{m} منٹ میں")}
RTL = ("ar", "ur")
WEST, ARABIC, URDU = "0123456789", "٠١٢٣٤٥٦٧٨٩", "۰۱۲۳۴۵۶۷۸۹"
# Titres des fournisseurs du système. Cœur : « BPM » (Wear OS 6, même en arabe). Tout autre titre garde l'icône du fournisseur et une couleur neutre.
STEPS_TITLES, HEART_TITLES = C.STEPS_TITLES, ("BPM", "bpm")
# Agenda sans événement (Wear OS 4, fr en tr ur ; en arabe « -- », voir ring_slot) : le fournisseur envoie une icône presque noire, le cadran dessine la sienne.
NO_EVENT = ("Aucun", "None", "Yok", "کوئی نہیں")
C.ICONS["agenda"] = (f'<g {C.STROKE}><rect x="4" y="5.4" width="16" height="14.6" rx="2.6"/><path d="M4 9.8 h16"/><path d="M8.4 3.4 v3.4"/><path d="M15.6 3.4 v3.4"/></g>'
                     '<rect x="13" y="13.2" width="3.8" height="3.8" rx="0.9" fill="{c}"/>')
C.COLORS["agenda"] = CREAM[:1] + CREAM[3:]

# Icônes de la planche du 24/12, au trait de 2 px, centrées sur (0, 0) dans un carré de 26 unités.
_LINE = 'fill="none" stroke="{c}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"'
OUTLINE_ICONS = {
    "empreintes": (C.STEPS, f'<g {_LINE}><path d="M-6 -9 C-2 -10 0 -6 -1 -2 L-1.5 2 L-7 2 L-8 -3 C-8.5 -6 -8 -8.5 -6 -9 Z"/>'
                            '<path d="M-7 5 L-1.5 5 L-2 8 C-2.5 10 -6.5 10 -7 8 Z"/><path d="M5 -5 C8 -6 9.5 -3 9 0 L8.5 4 L3.5 4 L2.5 0 C2 -2.5 3 -4.5 5 -5 Z"/>'
                            '<path d="M3.5 7 L8.5 7 L8 10 C7.5 12 4 12 3.6 10 Z"/></g>'),
    "coeur_trait": (C.HEART, f'<path transform="translate(-10.5 -9.5) scale(1.5)" d="{C.HEART_PATH}" fill="none" stroke="{{c}}" stroke-width="1.34" stroke-linejoin="round"/>'),
    "cloche_trait": ("#F2ECE0", f'<g {_LINE}><path d="M-8 6 h16 l-2.5 -3.5 v-5 a5.5 5.5 0 0 0 -11 0 v5 z"/><path d="M-2.2 8.5 a2.2 2.2 0 0 0 4.4 0"/></g>'),
    "flamme": (C.CALORIES, f'<path {_LINE} d="M1 -11 C2 -7 6 -6 7 -1 C8 3 6.5 8 1.5 9.5 C-3.5 10.5 -7.5 7 -7.5 2.5 C-7.5 -0.5 -6 -2.5 -4.5 -3.5 C-4.5 -1 -3.5 0.5 -2 1 C-2.5 -3 -1.5 -7.5 1 -11 Z"/>'
                           '<path d="M0.5 9 C-2.5 8.5 -3.5 6 -2.5 3.5 C-1.5 4.5 -0.5 4.5 0.5 3 C1 5 3.5 5.5 3 7.5 C2.6 8.6 1.6 9 0.5 9 Z" fill="{c}"/>'),
    "coureur": (C.BATTERY, f'<g {_LINE}><circle cx="3" cy="-9" r="2.4"/><path d="M1.5 -5 L-1 2 L4 5 L3 11"/><path d="M-1 2 L-5 7 L-9 7"/>'
                           '<path d="M1.5 -5 L-4 -3 L-6 1"/><path d="M1.5 -5 L5 -1 L9 -2"/></g>'),
    "minaret": ("#FFFFFF", f'<g {_LINE}><path d="M-4 10 V-2 L0 -6 L4 -2 V10 Z"/><path d="M0 -6 V-10"/><path d="M-6 10 H6"/><path d="M-4 1 H4"/></g>'),
    "couchant": ("#FFFFFF", f'<g {_LINE}><path d="M-6 2 a6 6 0 0 1 12 0"/><path d="M-11 2 H11"/><path d="M-2.6 5.8 L0 8.4 L2.6 5.8"/><path d="M0 -10 V-7.4"/>'
                            '<path d="M-7.6 -6.4 L-6 -4.6"/><path d="M7.6 -6.4 L6 -4.6"/></g>'),
}


# Icônes de la ligne du bas : de l'air de chaque côté, dans l'image. Une espace entre l'icône et le mot ne suffit pas : le
# moteur ne dessine pas celles du début d'un texte (Wear OS 5, 24/12). Largeur en unités, 26 sans marge.
PADDED_ICONS = {"minaret": 26, "couchant": 36, **{f"nom_lune_{k}": 33 for k in range(8)}}


def padded_moon_svg(phase):
    """la lune de la ligne du bas : celle du haut de l'écran, avec de l'air de chaque côté"""
    margin = (PADDED_ICONS[f"nom_lune_{phase}"] - 26) / 2
    moon = moon_svg(phase).replace("<svg ", f'<svg x="{margin}" y="0" width="26" height="26" ', 1)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {26 + 2 * margin:g} 26">{moon}</svg>'


def outline_svg(name):
    color, drawing = OUTLINE_ICONS[name]
    width = PADDED_ICONS.get(name, 26)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{-width / 2:g} -13 {width} 26">{drawing.replace("{c}", color)}</svg>'

# ---------------------------------------------------------------- petites briques XML
HIDE = '<Variant mode="AMBIENT" target="alpha" value="0" />'
SHOW = '<Variant mode="AMBIENT" target="alpha" value="255" />'
T_, N_ = "[COMPLICATION.TEXT]", "textLength([COMPLICATION.TEXT])"
TITLE = "[COMPLICATION.TITLE]"
PICTURE = "[COMPLICATION.MONOCHROMATIC_IMAGE]"
# Anti-marquage : en veille, tout le dessin glisse ensemble de ± 2 px, chaque minute (25 positions).
DX, DY = "([MINUTE] % 5 - 2)", "(floor([MINUTE] / 5) % 5 - 2)"


def params(*exprs):
    return "".join(f'<Parameter expression="{e}" />' for e in exprs)


def tpl(fmt, *exprs):
    return f"<Template>{fmt}{params(*exprs)}</Template>"


def text(cx, base, w, size, family, color, content, align="CENTER"):
    """texte d'une ligne : [cx] centre (ou bord, selon [align]), [base] ligne de base"""
    h = round(size * 1.26) + 2
    x = cx - w / 2 if align == "CENTER" else cx if align == "START" else cx - w
    return (f'<PartText x="{round(x)}" y="{round(base - 0.37 * size - h / 2)}" width="{w:g}" height="{h}"><Text align="{align}" ellipsis="TRUE">'
            f'<Font family="{family}" size="{size}" color="{color}">{content}</Font></Text></PartText>')


def group(name, x, y, w, h, content, extra="", alpha=""):
    return f'<Group name="{name}" x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}"{alpha}>{extra}{content}</Group>'


def active(name, w, h, content):
    return group(name, 0, 0, w, h, content, HIDE)


def ambient(name, w, h, content):
    """contenu de veille, avec le décalage anti-marquage"""
    move = f'<Transform target="x" value="{DX}" /><Transform target="y" value="{DY}" />'
    return group(name, 0, 0, w, h, group(f"{name}_decale", 0, 0, w, h, content, move), SHOW, ' alpha="0"')


def both(name, day, night, w, h):
    return active(f"{name}_actif", w, h, day) + ambient(f"{name}_veille", w, h, night)


_n = [0]


def nothing():
    _n[0] += 1
    return f'<Group name="rien{_n[0]}" x="0" y="0" width="1" height="1" />'


def one(content, w, h):
    _n[0] += 1
    return group(f"g{_n[0]}", 0, 0, w, h, content) if content else nothing()


def when(cases, default="", w=S, h=S):
    """première condition vraie de [(expression, contenu)], sinon [default] ; conditions imbriquées, donc exclusives"""
    if not cases:
        return default or nothing()
    _n[0] += 1
    k, (expr, content), rest = f"c{_n[0]}", cases[0], when(cases[1:], default, w, h)
    return (f'<Condition><Expressions><Expression name="{k}">{expr}</Expression></Expressions><Compare expression="{k}">{one(content, w, h)}</Compare>'
            f'<Default>{one(rest, w, h)}</Default></Condition>')


def rect(x, y, w, h, color, inner=""):
    return f'<Rectangle x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}">{inner}<Fill color="{color}" /></Rectangle>'


def rrect(x, y, w, h, r, paint, inner=""):
    return f'<RoundRectangle x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" cornerRadiusX="{r:g}" cornerRadiusY="{r:g}">{inner}{paint}</RoundRectangle>'


def draw(w, h, content):
    return f'<PartDraw x="0" y="0" width="{w:g}" height="{h:g}">{content}</PartDraw>'


def image(name, cx, cy, size, tint=""):
    color = f' tintColor="{tint}"' if tint else ""
    return f'<PartImage x="{round(cx - size / 2)}" y="{round(cy - size / 2)}" width="{size:g}" height="{size:g}"{color}><Image resource="{name}" /></PartImage>'


def lower_when_minimal(name, w, h, dy, content):
    """[content], descendu de [dy] px au niveau Épuré. La zone de l'emplacement doit couvrir les deux positions : Wear OS 6 y
    rogne le dessin (Wear OS 5 non)."""
    return group(name, 0, 0, w, h, content, f'<Transform target="y" value="({IS_MINIMAL}) ? {dy} : 0" />')


# Aucune activité ne porte ce nom : le toucher n'ouvre rien. Sans lui, un emplacement caché ouvrait encore son appli.
NOWHERE = f"tech.bagaly.watchface.{SLUG}/tech.bagaly.watchface.{SLUG}.Nowhere"


def hidden_when(condition, w, h, content, tap=NOWHERE):
    """rien si [condition] (toucher la place vide ouvre [tap]), sinon [content].
    La place vide est dans la branche conditionnelle, jamais dans la branche par défaut : sur Wear OS 6, le toucher d'une
    branche par défaut inactive reste actif et remplace l'action de l'appli choisie (24/12)."""
    _n[0] += 1
    hidden = group(f"cache{_n[0]}", 0, 0, w, h, draw(w, h, rect(0, 0, w, h, "#00000000")), f'<Launch target="{tap}" /><ScreenReader stringId="sr_muet" />')
    return when([(condition, hidden)], content, w, h)


def lang_is(*codes):
    return " || ".join(f'subText([LANGUAGE_LOCALE_NAME], 0, 2) == &quot;{c}&quot;' for c in codes)


# ---------------------------------------------------------------- pastille de la prière
# Pastille de 310 × 66 px ; son emplacement descend plus bas, pour la pastille du niveau Épuré (48 px plus bas).
PX, PY, PW, PH, R = 70, 230, 310, 66, 33
PILL_DROP = 48
SX, SY, SW, SH = 66, 223, 318, 80           # zone de toucher de la pastille
SLOT_H = SH + PILL_DROP
LX, LY = PX - SX, PY - SY                        # pastille dans l'emplacement
MID = SW / 2
REMAINING = "([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_VALUE])"      # secondes, à la minute près
LAST_MINUTES = 15


def base_line(y):
    return y - SY


def cover():
    """rectangle noir qui ne s'efface jamais : cache le message dessiné sous l'emplacement"""
    return draw(SW, SH, rect(LX, LY, PW, PH, "#FF000000"))


def well(color=A[2]):
    return draw(SW, SH, rrect(LX, LY, PW, PH, R, f'<Fill color="{color}" />'))


def edge(color="#20FFFFFF", thickness=1.5):
    half = thickness / 2
    return draw(SW, SH, rrect(LX + half, LY + half, PW - thickness, PH - thickness, R - half, f'<Stroke color="{color}" thickness="{thickness}" />'))


def gauge(part, color):
    """remplissage de la pastille à la part [part] (0 à 1), couleur unie. Un rectangle, puis un cadre noir aux coins arrondis
    par-dessus : le bord gauche suit l'arrondi, même presque vide, et le bord droit aussi, presque plein. Le cadre a la taille
    de l'emplacement : à celle de la pastille, le bord lissé du rectangle se voyait autour des coins. En arabe et en ourdou, la
    jauge se remplit de droite à gauche, comme celles de l'appli Seli."""
    filled = f"({PW} * {FORCED or f'clamp({part}, 0, 1)'})"

    def side(rtl):
        left = f"({LX + PW} - {filled})"
        move = f'<Transform target="width" value="{filled}" />' + (f'<Transform target="x" value="{left}" />' if rtl else "")
        out = rect(LX, LY, 0.01, PH, color, move)
        # Deux petits traits marquent la limite, au-dessus et au-dessous du texte ; près des bouts, ils suivent l'arrondi.
        limit = left if rtl else f"({LX} + {filled})"
        at_limit = f'<Transform target="x" value="{limit} - 1.5" />'
        to_corner = f"clamp({R} - ({PW} - abs({PW} - 2 * {filled})) / 2, 0, {R})"          # 33 − distance au bout le plus proche
        inset = f"({R} - sqrt({R * R} - {to_corner} * {to_corner}))"
        for top, height, move_y in ((LY, 7, f"{LY} + {inset}"), (LY + PH - 6, 6, f"{LY + PH - 6} - {inset}")):
            out += rrect(LX, top, 3, height, 1.5, f'<Fill color="{CREAM}" />', at_limit + f'<Transform target="y" value="{move_y}" />')
        return draw(SW, SH, out)
    return when([(lang_is(*RTL), side(True))], side(False), SW, SH)


def rounded_corners():
    return f'<PartImage x="0" y="0" width="{SW}" height="{SH}"><Image resource="pastille_coins" /></PartImage>'


def by_language(line, w, h):
    """[line](langue, chiffres) dans la langue de la montre, avec les chiffres choisis dans Seli.
    À placer **au-dessus** des conditions sur l'état (dernières minutes, veille…), jamais dessous : quand la montre change de
    langue, une branche inactive ne relit pas ses conditions. Placée dessous, elle restait en anglais (Wear OS 6, 24/12)."""
    def written_in(digits):
        """l'heure de Seli finit-elle par un de ces chiffres (réglage « Chiffres » de Seli), avec ou sans AM / PM ?"""
        ends = [f"subText({T_}, {N_} - {i}, {N_} - {i - 1})" for i in (1, 4)]
        return " || ".join(f'{e} == &quot;{d}&quot;' for e in ends for d in digits)

    def own_digits_or_western(lang, digits):
        return when([(written_in(digits), line(lang, digits))], line(lang, WEST), w, h)
    return when([(lang_is("fr"), line("fr", WEST)), (lang_is("tr"), line("tr", WEST)),
                 (lang_is("ar"), own_digits_or_western("ar", ARABIC)),
                 (lang_is("ur"), own_digits_or_western("ur", URDU))], line("en", WEST), w, h)


def countdown(lang, digits, color, baseline, size, family=MED):
    """« dans 2 h 54 », calculé à partir de MAX − VALUE, les minutes pleines qui restent selon Seli. La durée attendue est
    celle qu'on calcule de tête (10:10 → 13:04 : 2 h 54), donc ces minutes, ou une de plus dès que la minute est entamée.
    Selon la montre et le mode (la veille redessine à la seconde 0, avant ou après la mise à jour de Seli : essais du 23/12),
    VALUE a donc 0 ou 1 minute d'écart, parfois une de retard : le dernier chiffre de l'heure de la prière tranche.
    Tout tient dans **un seul** texte par langue, sans aucune condition sur la durée : une branche qui devient active en veille
    est dessinée une minute entière avec ses propres conditions pas encore relues (« dans 37 min » pour 2 h 37, 192 dp, 23/12)."""
    left = f"round({REMAINING} / 60)"
    at = f"{N_} - 1 - 3 * (1 - [IS_24_HOUR_MODE])"                  # « 13:04 » ou « 1:04 PM »

    def pick(value, length="1"):
        """un chiffre pris dans la liste de la langue : jamais deux sortes de chiffres dans la pastille"""
        return f"subText(&quot;{digits}&quot;, {value}, {value} + {length})"

    def lands(extra):
        """heure affichée + reste + [extra] : même dernier chiffre que l'heure de la prière ?"""
        return f"subText({T_}, {at}, {at} + 1) == {pick(f'(([MINUTE] + {left} + {10 + extra}) % 10)')}"
    t = f"({left} + ({lands(0)} ? 0 : ({lands(-1)} ? -1 : 1)))"
    long = f"clamp(floor({t} / 60), 0, 1)"                      # 1 à partir d'une heure

    def unit(word, when_long):
        """mot écrit seulement pour les durées longues (ou courtes)"""
        return f"subText(&quot;{word}&quot;, 0, {len(word)} * {long if when_long else f'(1 - {long})'})"
    h10, h1, m10, m1 = f"floor({t} / 600)", f"(floor({t} / 60) % 10)", f"floor(({t} % 60) / 10)", f"({t} % 10)"
    full, short = COUNTDOWN[lang]
    start, rest = full.split("{h}")
    hours, after = rest.split("{m}")
    after_short = short.split("{m}")[1]
    assert short.startswith(start + "{m}")
    values = [pick(h10, f"clamp({h10}, 0, 1)"), pick(h1, long), unit(hours, True), pick(m10, f"clamp({m10} + {long}, 0, 1)"), pick(m1)]
    if after == after_short:
        end = after
    else:
        values += [unit(w, k) for w, k in ((after, True), (after_short, False)) if w]
        end = "%s" * (len(values) - 5)
    return text(MID, base_line(baseline), 284, size, family, color, tpl(f"{start}%s%s%s%s%s{end}", *values))


SETUP = f'{TITLE} == "Seli"'                     # Seli installée mais pas réglée : titre « Seli », texte « Régler »
OPEN_SELI = f'<Launch target="{C.APP}" /><ScreenReader stringId="sr_muet" />'


def message(name, string, sun=False):
    """texte fixe du cadran dans la pastille ; [sun] : notre soleil à côté (heure du soleil inconnue)"""
    def line(color, dx=0):
        return text(MID + dx, base_line(271), PW - (76 if sun else 30), 21, SEMI, color, f"@string/{string}")
    icon = image("ic_soleil", LX + 34, LY + PH / 2, 28) if sun else ""
    return both(name, well() + edge() + icon + line(CREAM, 18 if sun else 0), edge(EDGE_DIM) + line(GOLD_DIM), SW, SH)


def launch_zone(name, content):
    """toute la zone ouvre Seli, ou sa fiche Play si elle est absente"""
    return group(name, 0, 0, SW, SH, content, OPEN_SELI)


def digit_at(at, n):
    return "(" + " || ".join(f'subText({T_}, {at}, {at} + 1) == "{chr(base + n)}"' for base in (0x30, 0x660, 0x6F0)) + ")"


def is_digit(at):
    """le caractère à cette place est-il un chiffre (0-9, ٠-٩ ou ۰-۹) ?"""
    return "(" + " || ".join(digit_at(at, n)[1:-1] for n in range(10)) + ")"


def sun_branch():
    """sans Seli : l'heure du prochain lever ou coucher du soleil (fournisseur système), avec notre icône"""
    end, last = f"subText({T_}, {N_} - 2, {N_})", f"subText({T_}, {N_} - 1, {N_})"
    # Lever : une heure du matin (« AM », « ص », ou avant 12 h en 24 h), comme le cadran Seli.
    morning = (f'{end} == "AM" || {last} == "ص" || ({end} != "PM" &amp;&amp; {last} != "م" &amp;&amp; ({digit_at(0, 0)} || '
               f'subText({T_}, 1, 2) == ":" || ({digit_at(0, 1)} &amp;&amp; ({digit_at(1, 0)} || {digit_at(1, 1)}))))')
    # Icône de 36 px, écart de 7 px, puis le texte : l'ensemble est centré (chasse moyenne d'Outfit 600 en 26 px).
    left = f"(({SW} - 43 - ({N_} * 14 - 2)) / 2)"

    def content(color, tag):
        def icon(name):
            return image(name, 18, LY + PH / 2 - 2, 36)
        return group(f"soleil_{tag}", 60, 0, 230, SH, when([(morning, icon("ic_lever"))], icon("ic_coucher"), 60, SH)
                     + text(43, base_line(272), 180, 26, SEMI, color, tpl("%s", T_), "START"), f'<Transform target="x" value="{left}" />')
    no_time = f'{T_} == "--" || {T_} == "—" || {T_} == "-" || {N_} == 0'
    return when([(no_time, message("sans_soleil", "get_seli", sun=True))],
                both("soleil", well() + edge() + content(CREAM, "jour"), edge(EDGE_DIM) + content(DIM, "veille"), SW, SH), SW, SH)


def ranged(names=("VALUE", "MIN", "MAX")):
    v, lo, hi = (f"[COMPLICATION.RANGED_VALUE_{x}]" for x in names)
    return f"({v} - {lo}) / clamp({hi} - {lo}, 0.0001, 1000000000)"


def pill_slot():
    def colon(*back):
        """deux-points à l'une de ces places depuis la fin : « 13:04 », « 1:04PM », « 1:04 PM »"""
        return "(" + " || ".join(f'subText({T_}, {N_} - {b}, {N_} - {b - 1}) == ":"' for b in back) + ")"
    # Donnée de Seli : un nom, une heure et une durée en secondes. Une autre appli choisie par l'utilisateur n'a jamais
    # « dans … ».
    duration = "[COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN]"
    prayer = f"{duration} &gt;= 600 &amp;&amp; textLength({TITLE}) &gt; 0 &amp;&amp; {colon(3, 5, 6)}"
    # Numéro de la prière, envoyé dans la borne basse de la jauge. 0 : une version de Seli qui ne l'envoie pas encore.
    number = "floor([COMPLICATION.RANGED_VALUE_MIN] / 100000)"
    prayer_is = {n: f"{number} == {n}" for n in PRAYER_COLORS}

    def name_time(color, y, size=25, family=SEMI):
        return text(MID, base_line(y), 284, size, family, color, tpl("%s  %s", TITLE, T_))

    def filled(fill, background):
        return well(background) + gauge(ranged(), fill)
    tinted = when([(prayer_is[n], filled(*PRAYER_COLORS[n])) for n in PRAYER_COLORS], filled(A[1], A[2]), SW, SH) + rounded_corners()
    # Seli compte les minutes pleines : 14 quand la pastille affiche « 15 min ».
    last_minutes = f"round({REMAINING} / 60) &lt; {LAST_MINUTES}"
    borders = when([(last_minutes, edge(URGENT, 3))], edge(), SW, SH)
    # En veille : le contour seul, dans la teinte de la prière.
    outline = when([(prayer_is[n], edge(PRAYER_COLORS[n][0])) for n in PRAYER_COLORS], edge(EDGE_DIM), SW, SH)
    pill = both("priere", tinted + borders, outline, SW, SH)

    def texts(lang, digits):
        """la prière puis « dans 33 min » ; les 15 dernières minutes, l'inverse"""
        usual = name_time(CREAM, 259) + countdown(lang, digits, CREAM, 284, 22)
        urgent = countdown(lang, digits, "#FFFFFFFF", 261, 26, SEMI) + name_time(CREAM, 285, 20, MED)
        night = name_time(GOLD_DIM, 259) + countdown(lang, digits, DIM, 284, 22)
        day = when([(last_minutes, urgent)], usual, SW, SH)
        return when([(SETUP, ""), (prayer, both(f"textes_{lang}_{'latins' if digits == WEST else 'propres'}", day, night, SW, SH))], "", SW, SH)
    other_gauge = both("autre_jauge", filled(A[1], A[2]) + rounded_corners() + edge() + name_time(CREAM, 272), edge(EDGE_DIM) + name_time(GOLD_DIM, 272), SW, SH)

    def setup(tag):
        return launch_zone("zone_regler", message(f"a_regler_{tag}", "open_setup"))
    # Le fournisseur système du soleil n'a jamais de titre ; une heure avec un titre est une autre donnée.
    sun = f'textLength({TITLE}) == 0 &amp;&amp; ({colon(3, 4, 5, 6)} || {T_} == "--" || {T_} == "—" || {T_} == "-" || {N_} == 0)'

    def other(tag, size):
        def line(color):
            return text(MID, base_line(271), 280, size, SEMI, color, tpl("%s", T_) if tag == "long" else tpl("%s  %s", TITLE, T_))
        return both(f"autre_{tag}", well() + edge() + line(CREAM), edge(EDGE_DIM) + line(GOLD_DIM), SW, SH)

    # Le message « Régler » est dessiné en dernier : rien ne peut le recouvrir.
    ranged_value = (when([(SETUP, ""), (prayer, pill)], other_gauge, SW, SH) + by_language(texts, SW, SH)
                    + when([(SETUP, setup("jauge"))], "", SW, SH))

    def branch(kind, content):
        return f'<Complication type="{kind}">{lower_when_minimal(f"pastille_{kind.lower()}", SW, SLOT_H, PILL_DROP, cover() + content)}</Complication>'
    providers = (f'primaryProvider="{C.APP}/{C.APP}.complication.FacePrayerService" primaryProviderType="RANGED_VALUE" '
                 f'secondaryProvider="{C.APP}/{C.APP}.complication.NextPrayerService" secondaryProviderType="RANGED_VALUE"')
    return f'''<ComplicationSlot slotId="0" displayName="slot_next" x="{SX}" y="{SY}" width="{SW}" height="{SLOT_H}" supportedTypes="RANGED_VALUE SHORT_TEXT LONG_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy {providers} defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{SW}" height="{SLOT_H}" />
      {branch("RANGED_VALUE", ranged_value)}
      {branch("SHORT_TEXT", when([(SETUP, setup("court")), (sun, launch_zone("zone_soleil", sun_branch()))], other("court", 25), SW, SH))}
      {branch("LONG_TEXT", when([(SETUP, setup("long"))], other("long", 21), SW, SH))}
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- date, date hégirienne
# La date et la date hégirienne sont dessinées par le même emplacement : lui seul sait si Seli est là. Sans Seli, la date
# descend sur la ligne de la batterie et de la météo. Sous l'emplacement, la même date seule, pour quand il ne reçoit rien.
HX, HY, HW = 130, 68, 190
DATE_DROP = 37
HH = 58 + DATE_DROP
DATE_LINE, HIJRI_LINE, ALONE_LINE = 88, 112, 113
FULL_DATE_LENGTH = 18                            # au-delà, Seli envoie une forme courte du mois dans le titre


def day_and_month(baseline):
    """date du système, dans l'ordre et les mots de la langue (« Sam. 19 déc. », « Sat, Dec 19 »)"""
    day = "[DAY_OF_WEEK_S]"
    french = f"<Upper>{tpl('%s', f'subText({day}, 0, 1)')}</Upper>" + tpl("%s %s %s", f"subText({day}, 1, textLength({day}))", "[DAY]", "[MONTH_S]")

    def line(color):
        """en français, « sam. » prend une majuscule, à partir des mots du système (Wear OS 6 : textLength(icuBestText(…)) donne
        « parse error ») ; ailleurs, le texte reste entier (couper détache une lettre arabe)"""
        def at(content):
            return text(HW / 2, baseline - HY, HW, 20, MED, color, content)
        return when([(lang_is("fr"), at(french))], at(tpl("%s", "icuBestText(&quot;EEEdMMM&quot;)")), HW, HH)
    return both(f"date_{baseline}", line(CREAM), line(DIM), HW, HH)


def date_alone(name):
    # Au niveau Épuré, il n'y a plus de batterie à côté : la date seule descend entre les deux lignes du niveau complet.
    return lower_when_minimal(name, HW, HH, 24, day_and_month(ALONE_LINE))


def hijri_slot():
    # Cache la date seule, dessinée dessous, sans descendre sur l'heure : à peine plus bas que la ligne hégirienne.
    mask_height = HIJRI_LINE + 9 - HY
    mask = draw(HW, HH, rect(0, 0, HW, mask_height, "#FF000000", f'<Transform target="height" value="({IS_MINIMAL}) ? {HH} : {mask_height}" />'))

    def shown(tag, content):
        def line(color):
            return text(HW / 2, HIJRI_LINE - HY, HW, 20, MED, color, content)
        return lower_when_minimal(f"dates_{tag}", HW, HH, DATE_DROP, day_and_month(DATE_LINE) + both(f"hegirien_{tag}", line(A[0]), line(GOLD_DIM), HW, HH))
    alone = date_alone("date_seule")
    system_date = f"{TITLE} == [DAY_OF_WEEK_S]"
    long_month = f"{N_} &gt; {FULL_DATE_LENGTH} &amp;&amp; textLength({TITLE}) &gt; 0"
    long = when([(SETUP, alone), (long_month, shown("mois_court", tpl("%s", TITLE)))], shown(f"long_max{FULL_DATE_LENGTH}", tpl("%s", T_)), HW, HH)
    short = when([(f"{SETUP} || {system_date}", alone)], shown(f"court_max{FULL_DATE_LENGTH}", tpl("%s %s", T_, TITLE)), HW, HH)
    return group("date_dessous", HX, HY, HW, HH, date_alone("date_sans_donnee")) + f'''
    <ComplicationSlot slotId="1" displayName="slot_hijri" x="{HX}" y="{HY}" width="{HW}" height="{HH}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{C.APP}/{C.APP}.complication.HijriDateService" primaryProviderType="LONG_TEXT" defaultSystemProvider="DAY_AND_DATE" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{HW}" height="{HH}" />
      <Complication type="LONG_TEXT">{mask}{long}</Complication>
      <Complication type="SHORT_TEXT">{mask}{short}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- heure et secondes
def clock():
    """heure en texte (pas de DigitalClock : zone TalkBack non maîtrisable), secondes dans leur pastille, AM / PM dessous.
    L'heure est calée à droite, contre les secondes : « 9:05 » et « 14:30 » finissent au même endroit."""
    def hour(family, color, place):
        def at(fmt, value):
            return place(family, color, tpl(fmt, value, "[MINUTE]"))
        return when([("[IS_24_HOUR_MODE] == 1", at("%02d:%02d", "[HOUR_0_23]"))], at("%d:%02d", "[HOUR_1_12]"))

    def beside_seconds(family, color, content):
        return text(326, 208, 262, 90, family, color, content, "END")

    def alone(family, color, content):
        return text(225, 255, 330, 110, family, color, content)

    def ampm(x, baseline):
        def at(t):
            return text(x, baseline, 44, 20, MED, DIM, t)
        return when([("[IS_24_HOUR_MODE] == 1", ""), ("[AMPM_STATE] == 1", at("PM"))], at("AM"))
    seconds = draw(S, S, rrect(336, 146, 40, 28, 14, f'<Fill color="{A[3]}" />')) + text(356, 167, 40, 20, SEMI, A[0], tpl("%02d", "[SECOND]"))
    usual = both("heure", hour(SEMI, CREAM, beside_seconds) + seconds + ampm(356, 208), hour(LIGHT, DIM, beside_seconds) + ampm(356, 208), S, S)
    minimal = both("heure_seule", hour(SEMI, CREAM, alone) + ampm(400, 255), hour(LIGHT, DIM, alone) + ampm(400, 255), S, S)
    return when([(IS_MINIMAL, minimal)], usual)


def spoken_hour():
    """TalkBack : l'heure, une seule zone sans aucune branche (même calcul que le cadran Seli, BC101)"""
    hour = "[HOUR_0_23] * [IS_24_HOUR_MODE] + [HOUR_1_12] * (1 - [IS_24_HOUR_MODE])"
    ampm = ("subText(&quot; AM PM&quot;, (1 - [IS_24_HOUR_MODE]) * [AMPM_STATE] * 3, "
            "(1 - [IS_24_HOUR_MODE]) * ([AMPM_STATE] * 3 + 3))")
    return group("lecture_heure", 88, 136, 240, 84, draw(1, 1, rect(0, 0, 1, 1, "#00000000")),
                 f'<ScreenReader stringId="sr_heure">{params(hour, "[MINUTE_Z]", ampm)}</ScreenReader>')


# ---------------------------------------------------------------- batterie, météo, lune
TOP_Y, TOP_H = 68, 52
BX, BW, WX, WW = 50, 84, 312, 82                 # batterie (centre 94) ; météo (centre 354)
ICON_Y, VALUE_Y = 84 - TOP_Y, 113 - TOP_Y


def battery():
    cx = 94 - BX
    icon = draw(BW, TOP_H, rrect(cx - 10, ICON_Y - 5.5, 18, 11, 2.4, f'<Stroke color="{C.BATTERY}" thickness="1.6" />')
                + rrect(cx + 8.8, ICON_Y - 2.5, 2.2, 5, .8, f'<Fill color="{C.BATTERY}" />')
                + rect(cx - 7.7, ICON_Y - 3.2, 0.01, 6.4, C.BATTERY, '<Transform target="width" value="0.6 + 12.8 * clamp([BATTERY_PERCENT], 0, 100) / 100" />'))

    def value(fmt):
        return text(cx, VALUE_Y, BW, 20, MED, CREAM, tpl(fmt, "[BATTERY_PERCENT]"))
    level = icon + when([(lang_is("fr"), value("%s %%")), (lang_is("tr"), value("%%%d"))], value("%d%%"), BW, TOP_H)
    return group("batterie", BX, TOP_Y, BW, TOP_H, when([(IS_MINIMAL, "")], level, BW, TOP_H),
                 f'{HIDE}<ScreenReader stringId="sr_batterie">{params("[BATTERY_PERCENT]")}</ScreenReader>')


# Codes [WEATHER.CONDITION] → icône : 1 et 8 dégagé (soleil le jour, lune la nuit), 3 et 13 brume, 4 6 12 pluie,
# 5 7 11 neige, 10 pluie et neige, 9 orage ; le reste (nuages, éclaircies, vent, inconnu) : nuage.
def _codes(*codes):
    return "(" + " || ".join(f"[WEATHER.CONDITION] == {c}" for c in codes) + ")"


SKY = ((f"{_codes(1, 8)} &amp;&amp; [WEATHER.IS_DAY]", "ic_soleil_meteo"), (_codes(1, 8), "ic_lune"), (_codes(3, 13), "ic_brouillard"),
       (_codes(4, 6, 12), "ic_pluie"), (_codes(5, 7, 10, 11), "ic_neige"), (_codes(9), "ic_orage"))


def moon():
    """phase de la lune du jour (donnée de la montre) : la place n'est jamais vide, sans météo ou sans fournisseur"""
    def phase(k):
        return image(f"lune_{k}", 354 - WX, 94 - TOP_Y, 38)
    return when([(f"[MOON_PHASE_TYPE] == {k}", phase(k)) for k in range(7)], phase(7), WW, TOP_H)


def weather():
    cx = 354 - WX
    now = (when([(e, image(n, cx, ICON_Y, 26)) for e, n in SKY], image("ic_nuage", cx, ICON_Y, 26), WW, TOP_H)
           + text(cx + 3, VALUE_Y, 72, 20, MED, CREAM, tpl("%d°", FORCED_WEATHER or "[WEATHER.TEMPERATURE]")))
    spoken = params("[WEATHER.CONDITION_NAME]", "([WEATHER.IS_AVAILABLE] ? [WEATHER.TEMPERATURE] : &quot;&quot;)")
    known = "1 == 1" if FORCED_WEATHER else "[WEATHER.IS_AVAILABLE]"
    return group("meteo", WX, TOP_Y, WW, TOP_H, when([(IS_MINIMAL, ""), (known, now)], moon(), WW, TOP_H),
                 f'{HIDE}<ScreenReader stringId="sr_meteo">{spoken}</ScreenReader>')


# ---------------------------------------------------------------- jauges
RW, RH, RY = 92, 84, 299
RING_CENTER, RING_VALUE = 326, 373               # 8 et 9 px plus haut que la planche, pour laisser remonter la ligne du bas
GOAL_PART = "[COMPLICATION.GOAL_PROGRESS_VALUE] / clamp([COMPLICATION.GOAL_PROGRESS_TARGET_VALUE], 0.0001, 1000000000)"


def ring_slot(slot, name, cx, provider):
    """jauge ronde : arc si la donnée est une valeur avec maximum ou un objectif, piste grise seule sinon. Couleur et icône
    d'après la donnée reçue, jamais d'après la place : pas et cœur en couleur avec nos icônes, le reste avec l'icône de son
    fournisseur, en crème."""
    c, cy = RW / 2, RING_CENTER - RY
    policy = {"STEP_COUNT": C.fitbit("Steps"), "HEART_RATE": C.fitbit("HeartRate")}.get(provider, "")
    # Fitbit n'envoie pas de titre : son maximum dit la donnée (objectif de pas, ou pouls maximal, 184 sur la Pixel Watch 3).
    top = "[COMPLICATION.RANGED_VALUE_MAX]"
    many = f"textLength({TITLE}) == 0 &amp;&amp; {top} &gt;= 1000"
    pulse = f"textLength({TITLE}) == 0 &amp;&amp; {top} &gt;= 120 &amp;&amp; {top} &lt;= 240"

    def body(part, tag):
        def ring(color, icon, part=part):
            box = f'x="{c - 22:g}" y="{cy - 22}" width="44" height="44"'
            level = (f'<Arc centerX="{c:g}" centerY="{cy}" width="44" height="44" startAngle="0" endAngle="0">'
                     f'<Transform target="endAngle" value="359.9 * clamp({part}, 0, 1)" /><Stroke color="{color}" thickness="4" cap="ROUND" /></Arc>'
                     if part else "")
            return draw(RW, RH, f'<Ellipse {box}><Fill color="{WELL}" /><Stroke color="{TRACK}" thickness="4" /></Ellipse>{level}') + icon

        def titled(titles):
            return " || ".join(f'{TITLE} == "{t}"' for t in titles)
        dot = draw(RW, RH, f'<Ellipse x="{c - 3.5:g}" y="{cy - 3.5}" width="7" height="7"><Fill color="{CREAM}" /></Ellipse>')
        # Agenda vide en arabe (Wear OS 4) : texte « -- » et icône presque noire ; un point, sans deviner la donnée.
        dark = f'{lang_is("ar")} &amp;&amp; textLength({TITLE}) == 0 &amp;&amp; {N_} &lt;= 3 &amp;&amp; !{is_digit(0)}'
        neutral = ring(CREAM, when([(dark, dot), (f"{PICTURE} != null", image(PICTURE, c, cy, 22, CREAM))], dot, RW, RH))

        theirs = lambda ours: when([(f"{PICTURE} != null", image(PICTURE, c, cy, 22, CREAM))], ours, RW, RH)
        known = [(many, ring(C.STEPS, theirs(image("ic_empreintes", c, cy, 28)))), (pulse, ring(C.HEART, theirs(image("ic_coeur_trait", c, cy, 26)), ""))] if tag == "jauge" else []

        def value(size, most, content=tpl("%s", T_), kind=tag):
            return group(f"valeur_{kind}_max{most}", 0, 0, RW, RH, text(c, RING_VALUE - RY, RW, size, MED, CREAM, content))
        # Wear OS 4 envoie « 6214 » : le cadran sépare les milliers (« 6 214 »), si la montre ne l'a pas déjà fait.
        thousands = f"{N_} &gt;= 4 &amp;&amp; {N_} &lt;= 5 &amp;&amp; ({titled(STEPS_TITLES)}{f' || ({many})' if tag == 'jauge' else ''}) &amp;&amp; {is_digit(f'{N_} - 4')}"

        def split(sep):
            return value(24, 6, tpl(f"%s{sep}%s", f"subText({T_}, 0, {N_} - 3)", f"subText({T_}, {N_} - 3, {N_})"), f"milliers_{tag}")
        return (when([(titled(STEPS_TITLES), ring(C.STEPS, image("ic_empreintes", c, cy, 28))), (titled(HEART_TITLES), ring(C.HEART, image("ic_coeur_trait", c, cy, 26))),
                      (f"textLength({TITLE}) == 0 &amp;&amp; (" + " || ".join(f'{T_} == "{t}"' for t in NO_EVENT) + ")", ring(CREAM, image("ic_agenda", c, cy, 24))), *known],
                     neutral, RW, RH) + when([(thousands, when([(lang_is("fr"), split(" ")), (lang_is("tr"), split("."))], split(","), RW, RH)),
                                              (f"{N_} &gt; 6", value(20, 9))], value(24, 6), RW, RH))
    branches = [("SHORT_TEXT", body("", "court")), ("RANGED_VALUE", body(ranged(), "jauge")), ("GOAL_PROGRESS", body(GOAL_PART, "objectif"))]
    return f'''<ComplicationSlot slotId="{slot}" displayName="{name}" x="{cx - RW // 2}" y="{RY}" width="{RW}" height="{RH}" supportedTypes="{" ".join(t for t, _ in branches)} EMPTY" isCustomizable="TRUE">
      {HIDE}
      <DefaultProviderPolicy {policy}defaultSystemProvider="{provider}" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{RW}" height="{RH}" />
      ''' + "\n      ".join(f'<Complication type="{t}">{hidden_when(IS_MINIMAL, RW, RH, b, tap=C.APP)}</Complication>' for t, b in branches) + '''
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- côtés
# Une jauge au bord, de y 123 à y 327, une icône et la valeur qui suit le bord. L'emplacement est une bande de 66 px de large.
SIDE_W, SIDE_Y, SIDE_H = 66, 112, 226
SIDE_ARC = 28                                    # demi-ouverture de la jauge, en degrés, autour de l'horizontale
SIDE_EDGE_R, SIDE_TEXT_R = 217, 196
# Icône au-dessus de l'horizontale (y 169), texte au-dessous (centre y 251) : 15 px plus bas que sur la planche, demande de
# Daouda du 24/12, pour s'éloigner de « 100 % » et de la météo.
SIDE_ICON_ANGLE, SIDE_TEXT_ANGLE = 16.6, -7.6
UNIT_MAX = 4                                     # « kcal », « min » : un titre plus long n'est pas une unité, il est sauté
CALORIES_TITLES = ("Calories", "Cal", "kcal", "Kalori", "السعرات", "کیلوریز")


def side_slot(slot, name, left, color, own_icon):
    """complication le long du bord. [own_icon] : notre icône, quand la donnée est bien celle conseillée ici ; sinon l'icône du
    fournisseur choisi, dans la couleur du côté."""
    x0 = 0 if left else S - SIDE_W
    cx, cy = 225 - x0, 225 - SIDE_Y

    def point(angle, radius):
        """point du bord à [angle] degrés au-dessus de l'horizontale, de ce côté"""
        turn = math.radians(angle)
        return cx + (-1 if left else 1) * radius * math.cos(turn), cy - radius * math.sin(turn)

    def edge_arc(paint, part=""):
        """arc du bas vers le haut ; angles WFF : 0° en haut, sens des aiguilles d'une montre"""
        size = 2 * SIDE_EDGE_R
        bottom, top = (270 - SIDE_ARC, 270 + SIDE_ARC) if left else (90 + SIDE_ARC, 90 - SIDE_ARC)
        if not part:
            start, end, move = min(bottom, top), max(bottom, top), ""
        elif left:
            start, end = bottom, bottom + 0.1
            move = f'<Transform target="endAngle" value="{bottom} + {2 * SIDE_ARC} * clamp({part}, 0.002, 1)" />'
        else:
            start, end = bottom - 0.1, bottom
            move = f'<Transform target="startAngle" value="{bottom} - {2 * SIDE_ARC} * clamp({part}, 0.002, 1)" />'
        return (f'<Arc centerX="{cx}" centerY="{cy}" width="{size}" height="{size}" startAngle="{start}" endAngle="{end}">{move}'
                f'<Stroke color="{paint}" thickness="6" cap="ROUND" /></Arc>')

    def value():
        """la valeur puis son unité en gris (« 1 840 kcal »), de bas en haut à gauche, de haut en bas à droite, comme une
        inscription autour du cadran"""
        # L'espace est à la fin de la valeur : le moteur ne dessine pas celles du début d'un morceau.
        has_unit = f"(textLength({TITLE}) &gt; 0 ? 1 : 0) * (textLength({TITLE}) &lt;= {UNIT_MAX} ? 1 : 0)"
        number = tpl("%s%s", T_, f"subText(&quot; &quot;, 0, {has_unit})")
        unit = tpl("%s", f"subText({TITLE}, 0, textLength({TITLE}) * {has_unit})")
        middle = 270 + SIDE_TEXT_ANGLE if left else 90 - SIDE_TEXT_ANGLE
        size = 2 * (SIDE_TEXT_R + 7)
        return (f'<PartText x="0" y="0" width="{SIDE_W}" height="{SIDE_H}"><TextCircular centerX="{cx}" centerY="{cy}" width="{size}" height="{size}" '
                f'startAngle="{middle - 17}" endAngle="{middle + 17}" direction="CLOCKWISE" align="CENTER" ellipsis="TRUE">'
                f'<Font family="{MED}" size="20" color="{CREAM}">{number}</Font>'
                f'<Font family="{MED}" size="20" color="{DIM}">{unit}</Font></TextCircular></PartText>')

    def icon():
        x, y = point(SIDE_ICON_ANGLE, SIDE_TEXT_R)
        theirs = when([(f"{PICTURE} != null", image(PICTURE, x, y, 24, color))], image(own_icon, x, y, 26), SIDE_W, SIDE_H)
        titled = " || ".join(f'{TITLE} == "{t}"' for t in CALORIES_TITLES)
        return when([(titled, image(own_icon, x, y, 26))], theirs, SIDE_W, SIDE_H) if left else theirs

    def body(part):
        level = draw(SIDE_W, SIDE_H, edge_arc(TRACK) + edge_arc(color, part)) if part else ""
        return hidden_when(f"{LEVEL} != {FULL}", SIDE_W, SIDE_H, level + icon() + value())
    trial = ""
    if SIDE_TRIAL:
        service, kind = "TestCaloriesService" if left else "TestActiveMinutesService", "RANGED_VALUE" if SIDE_TRIAL == "jauge" else "SHORT_TEXT"
        trial = f'primaryProvider="{C.APP}/{C.APP}.debug.{service}" primaryProviderType="{kind}" '
    # Un rectangle, pas un BoundingArc : Wear OS 6 coupe le dessin à cette forme, et l'arc y perdait la jauge et la moitié
    # extérieure des chiffres (24/12).
    return f'''<ComplicationSlot slotId="{slot}" displayName="{name}" x="{x0}" y="{SIDE_Y}" width="{SIDE_W}" height="{SIDE_H}" supportedTypes="RANGED_VALUE GOAL_PROGRESS SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {HIDE}
      <DefaultProviderPolicy {trial}defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{SIDE_W}" height="{SIDE_H}" />
      <Complication type="RANGED_VALUE">{body(ranged())}</Complication>
      <Complication type="GOAL_PROGRESS">{body(GOAL_PART)}</Complication>
      <Complication type="SHORT_TEXT">{body("")}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- ligne du bas
# Seli (FaceLineService) envoie sa nature dans la valeur : 0 rien, 1 iqama, 2 « Iqama dans 8 min », 3 iftar, 4 imsak.
# Quand une notification attend, Wear OS dessine en bas un point blanc dans un disque noir, par-dessus le cadran. Mesuré le 24/12 :
# le disque commence 46 px au-dessus du bas de l'écran, soit y 395 sur le plus petit (384 px). La ligne est posée juste
# au-dessus ; à y 405, comme sur la planche, le bas de « Iqama » disparaissait.
BX0, BY0, BWIDTH, BHEIGHT = 85, 362, 280, 88
LINE_BASE, LINE_RISE = 396, -6                   # y 390 au niveau Épuré


def line_text(icon, icon_color, spans, size=22, icon_last=False):
    """une ligne centrée : l'icône, puis des morceaux de couleurs différentes [(police, couleur, contenu)]. Le moteur pose les
    morceaux de gauche à droite, même en arabe : [icon_last] les retourne pour une langue qui s'écrit de droite à gauche."""
    height = round(size * 1.26) + 2
    y = LINE_BASE - BY0 - 0.37 * size - height / 2
    icon_width = round(24 * PADDED_ICONS.get(icon.removeprefix("ic_"), 26) / 26)
    picture = f'<InlineImage resource="{icon}" width="{icon_width}" height="24" color="{icon_color}" />'
    if icon_last:
        spans = spans[::-1]
    with_icon = len(spans) - 1 if icon_last else 0
    fonts = ""
    for i, (family, color, content) in enumerate(spans):
        parts = [picture, content] if i == with_icon else [content]
        fonts += f'<Font family="{family}" size="{size}" color="{color}">{"".join(parts[::-1] if icon_last else parts)}</Font>'
    return f'<PartText x="0" y="{round(y)}" width="{BWIDTH}" height="{height}"><Text align="CENTER" ellipsis="TRUE">{fonts}</Text></PartText>'


def by_direction(line):
    """[line](True) dans une langue qui s'écrit de droite à gauche, [line](False) sinon. À placer au-dessus des autres
    conditions, comme by_language."""
    return when([(lang_is(*RTL), line(True))], line(False), BWIDTH, BHEIGHT)


def moon_line():
    """phase de la lune du jour, sous l'emplacement : visible tant que Seli n'a rien à y écrire"""
    def phase(k, rtl):
        size = 20 if k in (3, 5) else 22         # « Gibbeuse décroissante » : la ligne est courte si près du bord
        return line_text(f"ic_nom_lune_{k}", "#FFFFFFFF", [(MED, CREAM, f"@string/moon_{k}")], size, icon_last=rtl)

    def today(rtl):
        return when([(f"[MOON_PHASE_TYPE] == {k}", phase(k, rtl)) for k in range(7)], phase(7, rtl), BWIDTH, BHEIGHT)
    phases = by_direction(today)
    return group("lune_nom", BX0, BY0, BWIDTH, BHEIGHT, lower_when_minimal("lune_nom_place", BWIDTH, BHEIGHT, LINE_RISE, phases), HIDE)


def line_slot():
    kind = "[COMPLICATION.RANGED_VALUE_VALUE]"
    # Fond noir fixe, qui cache la lune : s'il s'effaçait avec la ligne, on verrait les deux textes mêlés pendant le passage en
    # veille (film sur Wear OS 6, 24/12).
    mask = draw(BWIDTH, BHEIGHT, rect(0, LINE_BASE - 24 - BY0, BWIDTH, 34, "#FF000000"))

    fasting = f"{kind} == 3 || {kind} == 4"

    def named(icon, rtl):
        """« Iqama 15:15 », « Iftar 18:47 »"""
        # L'heure est isolée (U+2067 à U+2069) pour que « PM » reste à sa gauche, comme dans la pastille ; U+200E la garde
        # à gauche du nom : sans lui, des chiffres arabes suivis d'un mot arabe se retournent.
        hour = tpl("\u2067%s\u2069\u200e " if rtl else "%s", T_)
        return line_text(icon, A[0], [(MED, A[0], tpl("%s" if rtl else "%s ", TITLE)), (SEMI, CREAM, hour)], icon_last=rtl)

    def today(rtl):
        soon = line_text("ic_minaret", A[0], [(MED, A[0], tpl("%s", T_))], icon_last=rtl)
        return when([(fasting, named("ic_couchant", rtl)), (f"{kind} == 2", soon)], named("ic_minaret", rtl), BWIDTH, BHEIGHT)
    day = by_direction(today)
    # En veille, seulement l'iftar et l'imsak, sans icône.
    night = when([(fasting, text(BWIDTH / 2, LINE_BASE - BY0, BWIDTH, 22, MED, GOLD_DIM, tpl("%s %s", TITLE, T_)))], "", BWIDTH, BHEIGHT)
    shown = lower_when_minimal("ligne_place", BWIDTH, BHEIGHT, LINE_RISE, mask + both("ligne", day, night, BWIDTH, BHEIGHT))
    zone = draw(BWIDTH, BHEIGHT, rect(0, 0, BWIDTH, BHEIGHT, "#00000000"))
    content = group("zone_ligne", 0, 0, BWIDTH, BHEIGHT, zone + when([(f"{kind} == 0", "")], shown, BWIDTH, BHEIGHT), OPEN_SELI)
    # Sans Seli, l'emplacement reçoit le jour de la semaine du système : rien n'en est dessiné (la lune, dessous, reste visible),
    # mais une branche active peut porter un toucher, qui ouvre alors la fiche de Seli. Un emplacement vide ne le peut pas.
    without_seli = group("zone_ligne_sans_seli", 0, 0, BWIDTH, BHEIGHT, zone, OPEN_SELI)
    return f'''<ComplicationSlot slotId="6" displayName="slot_line" x="{BX0}" y="{BY0}" width="{BWIDTH}" height="{BHEIGHT}" supportedTypes="RANGED_VALUE SHORT_TEXT EMPTY" isCustomizable="FALSE">
      <DefaultProviderPolicy primaryProvider="{C.APP}/{C.APP}.complication.FaceLineService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="DAY_OF_WEEK" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{BWIDTH}" height="{BHEIGHT}" />
      <Complication type="RANGED_VALUE">{content}</Complication>
      <Complication type="SHORT_TEXT">{without_seli}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- assemblage
def watchface():
    _n[0] = 0
    # Sous l'emplacement de la pastille : visible seulement quand il ne reçoit rien (Seli jamais ouverte, « Vide »).
    base = group("pastille_dessous", SX, SY, SW, SLOT_H, lower_when_minimal("sans_donnee_place", SW, SLOT_H, PILL_DROP, message("sans_donnee", "open_or_install")))
    rings = (("slot_left", 132, "STEP_COUNT"), ("slot_middle", 225, "HEART_RATE"), ("slot_right", 318, "UNREAD_NOTIFICATION_COUNT"))
    sides = [side_slot(7, "slot_side_left", True, "#FF" + C.CALORIES[1:], "ic_flamme"),
             side_slot(8, "slot_side_right", False, "#FF" + C.BATTERY[1:], "ic_coureur")]
    # L'heure est dessinée avant la pastille : au niveau Épuré, leurs zones se touchent.
    parts = [spoken_hour(), clock(), hijri_slot(), base, pill_slot(), moon_line(), line_slot(),
             *(ring_slot(3 + i, *ring) for i, ring in enumerate(rings)), *sides, battery(), weather()]
    options = "".join(f'\n      <ColorOption id="{k}" displayName="{n}" colors="{" ".join(ACCENTS[k])}" />'
                      for k, n in (("sarcelle", "color_teal"), ("or", "color_gold"), ("sable", "color_sand")))
    body = "\n    ".join(parts)
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Cadran « Galet », Watch Face Format 2. Généré par tools/cadrans/gen_galet.py : ne pas modifier à la main. -->
<WatchFace width="{S}" height="{S}">
  <Metadata key="CLOCK_TYPE" value="DIGITAL" />
  <Metadata key="PREVIEW_TIME" value="10:10:42" />
  <UserConfigurations>
    <ColorConfiguration id="accent" displayName="cfg_accent" defaultValue="{os.environ.get("GALET_ACCENT", "sarcelle")}">{options}
    </ColorConfiguration>
    <ListConfiguration id="affichage" displayName="cfg_affichage" defaultValue="{os.environ.get("GALET_AFFICHAGE", FULL)}">
      <ListOption id="{FULL}" displayName="level_full" />
      <ListOption id="{NO_SIDES}" displayName="level_no_sides" />
      <ListOption id="{MINIMAL}" displayName="level_minimal" />
    </ListConfiguration>
  </UserConfigurations>
  <Scene backgroundColor="#FF000000">
    {body}
  </Scene>
</WatchFace>
'''


# ---------------------------------------------------------------- images
MOON_LIT, MOON_DARK = "#F1E6C8", "#2A2A2A"


def moon_svg(k):
    """phase [MOON_PHASE_TYPE] 0 à 7 : nouvelle, croissant, quartier, gibbeuse, pleine… (croissante : éclairée à droite)"""
    ill, r = (0, .25, .5, .75, 1, .75, .5, .25)[k], 9.6
    lit = ""
    if ill == 1:
        lit = f'<circle cx="12" cy="12" r="{r}" fill="{MOON_LIT}"/>'
    elif ill:
        turn = "" if k < 4 else ' transform="rotate(180 12 12)"'
        lit = (f'<path d="M12 {12 - r} A{r} {r} 0 0 1 12 {12 + r} A{abs(1 - 2 * ill) * r:.2f} {r} 0 0 {0 if ill < .5 else 1} 12 {12 - r} Z" '
               f'fill="{MOON_LIT}"{turn}/>')
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><circle cx="12" cy="12" r="{r}" fill="{MOON_DARK}" stroke="#8A8472" '
            f'stroke-width="0.8"/>{lit}</svg>')


def launcher():
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96"><defs><clipPath id="p"><rect x="12" y="34" width="72" height="28" rx="14"/></clipPath>'
            '<linearGradient id="g" x1="0" x2="1"><stop offset="0" stop-color="#127A6C"/><stop offset="1" stop-color="#2FD3B4"/></linearGradient></defs>'
            '<circle cx="48" cy="48" r="48" fill="#000"/><g clip-path="url(#p)"><rect x="12" y="34" width="72" height="28" fill="#0E3B35"/>'
            '<rect x="12" y="34" width="46" height="28" fill="url(#g)"/></g></svg>')


def images():
    C.icons(SLUG, ["nuage", "lune", "pluie", "neige", "orage", "brouillard", "lever", "coucher", "agenda"], 72)
    d = f"{C.res(SLUG)}/drawable-nodpi"
    # Cadre noir de la pastille, dessiné par PIL : Chrome répétait une fois le haut de cette image large (23/12).
    k = 8
    hole = Image.new("L", (SW * k, SH * k), 255)
    ImageDraw.Draw(hole).rounded_rectangle((LX * k, LY * k, (LX + PW) * k - 1, (LY + PH) * k - 1), R * k, fill=0)
    frame = Image.new("RGBA", (SW * 2, SH * 2), (0, 0, 0, 255))
    frame.putalpha(hole.resize(frame.size, Image.LANCZOS))
    frame.save(f"{d}/pastille_coins.png")
    C.render([(C.svg("soleil", C.SUN), 72, 72, f"{d}/ic_soleil.png"), (C.svg("soleil"), 72, 72, f"{d}/ic_soleil_meteo.png"),
              (launcher(), 96, 96, f"{d}/ic_launcher.png")]
             + [(moon_svg(k), 96, 96, f"{d}/lune_{k}.png") for k in range(8)]
             + [(padded_moon_svg(k), 3 * PADDED_ICONS[f"nom_lune_{k}"], 78, f"{d}/ic_nom_lune_{k}.png") for k in range(8)]
             + [(outline_svg(name), 3 * PADDED_ICONS.get(name, 26), 78, f"{d}/ic_{name}.png") for name in OUTLINE_ICONS])
    if not os.path.exists(f"{d}/preview.png"):          # remplacé par une vraie capture (450 px)
        C.render([(launcher(), S, S, f"{d}/preview.png")])


def longest():
    """textes les plus longs de chaque emplacement, pour tools/wff/lint_faces.py"""
    return {
        "slot_next": {T_: ["≈ 12:59 PM", "≈ 23:59", "≈ ١٢:٥٩ PM", "≈ ۱۲:۵۹ PM"],
                      TITLE: ["Chourouq", "Joumou'a", "Jumu'ah", "Sunrise", "Maghrib", "Güneş", "İkindi", "الإمساك", "الشروق", "طلوع آفتاب", "Imsak"]},
        "slot_hijri": {T_: ["30 Dhou al-qi'da 1448", "30 Dhou al-hijja 1448", "30 Dhu al-Qi'dah 1448", "30 Cemaziyelevvel 1448",
                            "٣٠ جمادى الآخرة ١٤٤٨", "۳۰ جمادی الثانی ۱۴۴۸"], TITLE: [""]},
        "slot_left": {T_: ["12 345", "99 999", "99,999", "٩٩٬٩٩٩", "4:10 PM"]}, "slot_middle": {T_: ["188", "99+", "٩٩+"]},
        "slot_right": {T_: ["Aucun", "None", "4:10 PM", "16:11", "99+"]}, "slot_side_left": {T_: ["12 345", "4:10 PM"]}, "slot_side_right": {T_: ["1 234", "4:10 PM"]},
        "slot_line": {T_: ["≈ 12:59 PM", "≈ 23:59"], TITLE: ["Iqama", "Iftar", "Imsak", "İmsak", "الإقامة", "الإمساك", "اقامت"]},
    }


def main():
    C.project(SLUG, FONTS, "OFL-outfit-et-noto-sans-arabic.txt", 1, font_id=0x71, versions=(2,))
    C.strings(SLUG, STRINGS)
    if "--sans-images" not in sys.argv:
        images()
    C.watchface(SLUG, "format2", watchface())
    C.write(f"{C.face(SLUG)}/textes-longs.json", json.dumps(longest(), ensure_ascii=False, indent=1) + "\n")
    print(f"faces/{SLUG} généré")


if __name__ == "__main__":
    main()
