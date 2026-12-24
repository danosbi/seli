#!/usr/bin/env python3
"""Génère le cadran « Aiguilles » (faces/aiguilles, tech.bagaly.watchface.aiguilles) : cahier docs/cadrans-payants, partie C.

Trois paliers (WFF 1, 2 et 4) d'après une seule description ; seules changent les données : cœur et météo à partir de WFF 2.

Choix de construction (le détail est dans docs/cadrans-payants/aiguilles/compte-rendu.md) :
- Coloris : un seul réglage de couleurs, cinq couleurs par coloris (limite du format). Les autres s'en déduisent sans perte :
  les lames sombres sont le fond clair assombri de 36 %, le métal est l'accent assombri de 25 % (vrai pour les trois coloris,
  à un niveau sur 255 près). Le fond soleillé est donc UNE image noire plus ou moins transparente, posée sur la couleur du
  coloris : trois fonds pour la mémoire d'un seul, et rien à dupliquer.
- Aiguilles : groupes tournés par une expression, pas d'AnalogClock (chaque horloge devient une zone lue par TalkBack). L'ombre
  est la même image, noire, dans un groupe décalé de (3, 4) : elle reste en bas à droite à toute heure.
- Perle : heure actuelle + temps restant (MAX - VALUE de FacePrayerService), des nombres seulement. Le reste affiché vient du
  même calcul. Pendant le Ramadan, Seli appelle le Maghrib « Iftar » : le cadran ne fait que recopier ce nom.
- Sous l'emplacement de la prière, une petite heure en chiffres : visible seulement si l'emplacement n'a rien à montrer.

Usage : python3 tools/cadrans/gen_aiguilles.py [--sans-signature]
        puis tools/wff/wf.py validate aiguilles, tools/wff/lint_faces.py aiguilles, tools/contrastes.py aiguilles
"""
import json
import math
import os
import random
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.join(os.path.dirname(HERE), "seli"), os.path.join(os.path.dirname(HERE), "wff")]
import commun as K  # noqa: E402

SLUG, S, C, APP = "aiguilles", 450, 225, K.APP
MED, REG, SEMI = "barlow_condensed_medium", "barlow_condensed_regular", "barlow_condensed_semibold"
SIGNATURE = "--sans-signature" not in sys.argv

# ---------------------------------------------------------------- couleurs
# fond clair, crème, accent, trotteuse, texte secondaire. Texte secondaire de Terre éclairci au plus juste : #8F8273 du cahier
# ne donne que 4,28:1 sur la lame la plus claire. L'accent en premier : c'est la pastille montrée par l'éditeur.
COLORIS = {
    "terre": ("#E3A54C", "#F3E7D3", "#2B1F18", "#E2673F", "#938677"),
    "nuit": ("#EBCB8B", "#F1ECE2", "#1A295A", "#FF7A6B", "#8E95AD"),
    "sauge": ("#D9B95E", "#EEF0E6", "#1D2B22", "#F0784E", "#89978C"),
}
ACC, CREAM, BG, SEC, GREY = (f"[CONFIGURATION.coloris.{i}]" for i in range(5))
AMB_METAL, AMB_TEXT, AMB_CREAM = "#FFA88A4E", "#FF9C988F", "#F3E7D3"
DARKEST = 0.36                                  # lames sombres : fond clair × 0,64

CONTRASTES = []
for _n, (_a, _c, _b, _t, _s) in COLORIS.items():
    CONTRASTES += [(f"{_n} : heure, date, valeurs (crème)", _c, _b, 4.5), (f"{_n} : nom de la prière, hégirien (accent)", _a, _b, 4.5),
                   (f"{_n} : « dans 2 h 54 » (secondaire)", _s, _b, 4.5), (f"{_n} : trotteuse (trait)", _t, _b, 3.0),
                   (f"{_n} : icône des pas", K.STEPS, _b, 3.0), (f"{_n} : icône du cœur", K.HEART, _b, 3.0),
                   (f"{_n} : icône de la batterie", K.BATTERY, _b, 3.0), (f"{_n} : icône de la météo", K.WEATHER, _b, 3.0)]
CONTRASTES += [("veille : nom, hégirien", AMB_METAL, "#000000", 4.5), ("veille : heure, reste, date", AMB_TEXT, "#000000", 4.5),
               ("veille : index (Terre)", COLORIS["terre"][4], "#000000", 3.0)]

# ---------------------------------------------------------------- textes
STR = {
    "app_name": ("Hands", "Aiguilles", "عقارب الساعة", "Akrep ile Yelkovan", "گھڑی کی سوئیاں"),
    "cfg_coloris": ("Colours", "Coloris", "الألوان", "Renkler", "رنگ"),
    "col_terre": ("Earth", "Terre", "ترابي", "Toprak", "مٹیالا"),
    "col_nuit": ("Night", "Nuit", "ليلي", "Gece", "رات"),
    "col_sauge": ("Sage", "Sauge", "أخضر مريمية", "Adaçayı", "سیج سبز"),
    "slot_perle": ("Pearl · prayer time", "Perle · heure de la prière", "اللؤلؤة · وقت الصلاة", "İnci · namaz vakti", "موتی · نماز کا وقت"),
    "slot_next": ("Next prayer", "Prochaine prière", "الصلاة القادمة", "Sonraki namaz", "اگلی نماز"),
    "slot_hijri": ("Hijri date", "Date hégirienne", "التاريخ الهجري", "Hicri tarih", "ہجری تاریخ"),
    "slot_gauche": ("Left", "À gauche", "اليسار", "Sol", "بائیں"),
    "slot_droite": ("Right", "À droite", "اليمين", "Sağ", "دائیں"),
    "slot_bas": ("Bottom right", "En bas à droite", "أسفل اليمين", "Sağ alt", "نیچے دائیں"),
    "sr_heure": ("%1$s:%2$s%3$s", "%1$s h %2$s%3$s", "%1$s:%2$s%3$s", "%1$s:%2$s%3$s", "%1$s:%2$s%3$s"),
    "sr_batterie": ("Battery %1$s percent", "Batterie %1$s pour cent", "البطارية %1$s بالمئة", "Pil yüzde %1$s", "بیٹری %1$s فیصد"),
    "sr_meteo": ("%1$s %2$s",) * 5,
    "sr_muet": ("",) * 5,
}
STRINGS = {k: dict(zip(("en", "fr", "ar", "tr", "ur"), v)) for k, v in STR.items()}

# Temps restant : formes de l'appli Seli (in_time, duration_hours_minutes, duration_minutes de ses strings.xml).
RESTE = {"fr": ("dans %s h %s%s", "dans %s min"), "en": ("in %s h %s%s min", "in %s min"), "ar": ("بعد %s س %s%s د", "بعد %s د"),
         "tr": ("%s sa %s%s dk sonra", "%s dk sonra"), "ur": ("\u200f%s گھ %s%s م میں", "\u200f%s منٹ میں")}

_PRIERES = ["Chourouq", "Iftar", "İftar", "Joumou'a", "Maghrib", "Jumu'ah", "Sunrise", "İkindi", "الإفطار", "المغرب", "طلوع آفتاب"]
_HEURES = ["≈ 12:59 PM", "≈ 23:59"]
LONGS = {
    "slot_perle": {},
    "slot_next": {"[COMPLICATION.TITLE]": _PRIERES, "[COMPLICATION.TEXT]": _HEURES},
    "slot_hijri": {"[COMPLICATION.TEXT]": ["30 Dhou al-qi'da 1448", "30 Dhu al-Qi'dah 1448", "30 Mouharram 1449", "30 Cemaziyelevvel 1448",
                                           "30 جمادى الأولى 1448", "٣٠ جمادى الأولى ١٤٤٨", "30 جمادی الثانی 1448"],
                   "[COMPLICATION.TITLE]": ["30 Dhul-hij. 1448", "30 R.evvel 1448", "30 جمادى 2 1448", "30 ذی الحجہ 1448"]},
    "slot_gauche": {"[COMPLICATION.TEXT]": ["12 345", "12,345", "99999", "١٢٬٣٤٥"]},
    "slot_droite": {"[COMPLICATION.TEXT]": ["188", "99+", "2 345"]},
    "slot_bas": {"[COMPLICATION.TEXT]": ["-12°", "100 %", "17:24"]},
}


# ---------------------------------------------------------------- images
def polar(r, deg, c=C):
    a = math.radians(deg)
    return c + r * math.sin(a), c - r * math.cos(a)


def blade(deg):
    """luminosité d'une lame, de 0,64 à 1 : les deux reflets de la maquette (30° et 210°)"""
    return 1 - DARKEST * (0.5 - 0.5 * math.cos(math.radians(2 * (deg - 30))))


def shade_svg(x=0, y=0, w=S, h=S):
    """Fond soleillé : noir plus ou moins transparent. 120 lames de 3° comme la maquette, plus un fin brossage (0 à 4 %)."""
    rnd = random.Random(7)
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x} {y} {w} {h}"><defs><radialGradient id="v" gradientUnits="userSpaceOnUse" cx="{C}" cy="{C}" r="{C}">'
           '<stop offset="0.55" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity="0.75"/></radialGradient></defs>']
    n = 480
    for i in range(n):
        a = 360 * i / n
        dark = 1 - blade(3 * (i * 120 // n) + 1.5) * (1 - 0.04 * rnd.random())
        (x0, y0), (x1, y1) = polar(320, a), polar(320, a + 360 / n)
        out.append(f'<path shape-rendering="crispEdges" d="M{C} {C} L{x0:.2f} {y0:.2f} L{x1:.2f} {y1:.2f} Z" fill="#000" fill-opacity="{dark:.4f}"/>')
    return "".join(out) + f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="url(#v)"/></svg>'


# Aiguilles en feuille : (demi-largeur, distance au centre) du talon à la pointe
def leaf(tail, w_tail, belly_r, belly, neck_r, neck, tip):
    return (f"M{-w_tail} {tail} C{-belly} {tail - 12} {-belly} {-belly_r * .5} {-belly} {-belly_r} L{-neck} {-neck_r} "
            f"Q{-neck * .8} {-tip} 0 {-tip} Q{neck * .8} {-tip} {neck} {-neck_r} L{belly} {-belly_r} "
            f"C{belly} {-belly_r * .5} {belly} {tail - 12} {w_tail} {tail} Q0 {tail + 2} {-w_tail} {tail} Z")


HANDS = {  # nom : (tracé, demi-largeur de l'image, haut, bas, début et fin de la ligne d'accent)
    "heures": (leaf(10, 4.4, 40, 6.0, 108, 3.2, 115.5), 10, 119, 15, 28, 104),
    "minutes": (leaf(9, 3.4, 58, 4.7, 171, 2.4, 178.6), 9, 182, 14, 44, 166),
}


def images():
    d = f"{K.res(SLUG)}/drawable-nodpi"
    jobs = [(shade_svg(), S, S, f"{d}/soleil.png")]
    for name, (path, hw, top, bottom, _, _) in HANDS.items():
        box = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{-hw} {-top} {2 * hw} {top + bottom}">'
        jobs.append((f'{box}<path d="{path}" fill="#fff"/></svg>', 4 * hw, 2 * (top + bottom), f"{d}/aiguille_{name}.png"))
        jobs.append((f'{box}<path d="{path}" fill="#000" stroke="{AMB_CREAM}" stroke-width="1.6" stroke-linejoin="round"/></svg>',
                     4 * hw, 2 * (top + bottom), f"{d}/aiguille_{name}_veille.png"))
    for n in ("lever", "coucher"):
        jobs.append((K.svg(n, "#FFFFFF"), 80, 80, f"{d}/ic_{n}.png"))
    a, c, b, t, _ = COLORIS["terre"]
    index = "".join(f'<line x1="{polar(184, h * 30)[0]:.1f}" y1="{polar(184, h * 30)[1]:.1f}" x2="{polar(207, h * 30)[0]:.1f}" y2="{polar(207, h * 30)[1]:.1f}" stroke="{c}" stroke-width="13" stroke-linecap="round"/>'
                    for h in range(0, 12, 3))
    px, py = polar(196, 32)
    jobs.append((f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 450 450"><circle cx="225" cy="225" r="225" fill="{b}"/>{index}'
                 f'<g transform="translate(225 225) rotate(305)"><path d="{HANDS["heures"][0]}" fill="{c}" stroke="{c}" stroke-width="12" stroke-linejoin="round"/></g>'
                 f'<g transform="translate(225 225) rotate(60)"><path d="{HANDS["minutes"][0]}" fill="{c}" stroke="{c}" stroke-width="10" stroke-linejoin="round"/></g>'
                 f'<circle cx="{px:.1f}" cy="{py:.1f}" r="22" fill="{a}"/><circle cx="225" cy="225" r="20" fill="{t}"/></svg>', 96, 96, f"{d}/ic_launcher.png"))
    K.render(jobs)
    K.icons(SLUG, ("pas", "coeur", "batterie", "nuage", "soleil", "lune", "pluie", "neige", "orage", "brouillard"))
    K.render([(K.svg("cloche", "#FFFFFF"), 48, 48, f"{d}/ic_cloche.png")])
    patches(d)
    import gen_face
    for p in range(8):
        gen_face.moon(p).save(f"{d}/lune_{p}.png")
    # Aperçus du sélecteur : captures d'émulateur, anglais ici et français dans drawable-fr-nodpi. La maquette seulement s'il n'y en a pas.
    if not os.path.exists(f"{d}/preview.png"):
        svg = open(f"{K.REPO}/docs/cadrans-payants/maquettes/Aiguilles-1.svg", encoding="utf-8").read()
        K.render([(svg, S, S, f"{d}/preview.png")])


# Cache de l'heure en chiffres : le fond redessiné sur ce rectangle, bords fondus sur 8 px (aucun liseré, quelle que soit
# l'échelle de l'écran). Une couche de la couleur du coloris, puis les lames.
PX, PY, PW, PH, FADE = 146, 104, 158, 60, 8


def patches(d):
    from PIL import Image, ImageChops
    full = Image.open(f"{d}/soleil.png").convert("RGBA").getchannel("A").crop((PX, PY, PX + PW, PY + PH))
    f = Image.new("L", (PW, PH))
    f.putdata([round(255 * min(1, (min(x, y, PW - 1 - x, PH - 1 - y) + .5) / FADE)) for y in range(PH) for x in range(PW)])
    zero = Image.new("L", (PW, PH), 0)
    Image.new("RGB", (PW - 2 * FADE - 2, PH - 2 * FADE - 2), 0).save(f"{d}/cache_noir.png")
    white = Image.new("L", (PW, PH), 255)
    Image.merge("RGBA", (white, white, white, f)).save(f"{d}/cache_fond.png")
    Image.merge("RGBA", (zero, zero, zero, ImageChops.multiply(full, f))).save(f"{d}/cache_lames.png")


# ---------------------------------------------------------------- petites briques WFF
HIDE = '<Variant mode="AMBIENT" target="alpha" value="0" />'
SHOW = '<Variant mode="AMBIENT" target="alpha" value="255" />'
# Décalage anti-marquage de la veille : neuf positions, une par minute, 2 px au plus du centre.
DX, DY = "(([MINUTE] % 3) - 1) * 2", "((floor([MINUTE] / 3) % 3) - 1) * 2"
_ids = [0]


def uid(p="g"):
    _ids[0] += 1
    return f"{p}_{_ids[0]}"


def group(content, x=0, y=0, w=S, h=S, extra="", name=None):
    return f'<Group name="{name or uid()}" x="{x}" y="{y}" width="{w}" height="{h}">{extra}{content}</Group>'


def active(content, w=S, h=S, name=None):
    return group(content, 0, 0, w, h, HIDE, name)


def ambient(content, w=S, h=S, name=None):
    return (f'<Group name="{name or uid("veille")}" x="0" y="0" width="{w}" height="{h}" alpha="0">{SHOW}<Transform target="x" value="{DX}" />'
            f'<Transform target="y" value="{DY}" />{content}</Group>')


def rot(angle, content):
    return (f'<Group name="{uid("tourne")}" x="0" y="0" width="{S}" height="{S}" pivotX="0.5" pivotY="0.5"><Transform target="angle" value="{angle}" />'
            f'{content}</Group>')


def tpl(fmt, *exprs):
    return "<Template>" + fmt + "".join(f'<Parameter expression="{q(e)}" />' for e in exprs) + "</Template>"


def q(e):
    """expression dans un attribut"""
    return e.replace('"', "&quot;")


def text(x, base, w, family, size, color, content, align="CENTER", extra=""):
    """texte dont la ligne de base est à [base] (Barlow Condensed : 1 au-dessus, 0,2 au-dessous ; centré en hauteur)"""
    h = round(size * 1.2) + 4
    y = round(base - size - (h - 1.2 * size) / 2)
    return (f'<PartText x="{x}" y="{y}" width="{w}" height="{h}">{extra}<Text align="{align}" ellipsis="TRUE">'
            f'<Font family="{family}" size="{size}" color="{color}">{content}</Font></Text></PartText>')


def image(res, x, y, w, h, tint=None, alpha=None):
    t = (f' tintColor="{tint}"' if tint else "") + (f' alpha="{alpha}"' if alpha else "")
    return f'<PartImage x="{x}" y="{y}" width="{w}" height="{h}"{t}><Image resource="{res}" /></PartImage>'


def draw(shapes, x=0, y=0, w=S, h=S):
    return f'<PartDraw x="{x}" y="{y}" width="{w}" height="{h}">{shapes}</PartDraw>'


def line(x0, y0, x1, y1, color, w):
    return f'<Line startX="{x0:.2f}" startY="{y0:.2f}" endX="{x1:.2f}" endY="{y1:.2f}"><Stroke color="{color}" thickness="{w}" cap="ROUND" /></Line>'


def disc(cx, cy, r, fill=None, stroke=None, w=1.6):
    inner = (f'<Stroke color="{stroke}" thickness="{w}" />' if stroke else "") + (f'<Fill color="{fill}" />' if fill else "")
    return f'<Ellipse x="{cx - r:.2f}" y="{cy - r:.2f}" width="{2 * r}" height="{2 * r}">{inner}</Ellipse>'


def cond(cases, default=""):
    """[(expression, contenu)…] : au plus une vraie"""
    names = [uid("c") for _ in cases]
    empty = lambda: f'<Group name="{uid("rien")}" x="0" y="0" width="1" height="1" />'
    return ("<Condition><Expressions>" + "".join(f'<Expression name="{n}">{e}</Expression>' for n, (e, _) in zip(names, cases)) + "</Expressions>"
            + "".join(f'<Compare expression="{n}">{c or empty()}</Compare>' for n, (_, c) in zip(names, cases))
            + f"<Default>{default or empty()}</Default></Condition>")


# ---------------------------------------------------------------- expressions sur les données de complication
T_, TI = "[COMPLICATION.TEXT]", "[COMPLICATION.TITLE]"
N_, NT = f"textLength({T_})", f"textLength({TI})"
SETUP = f'{TI} == "Seli"'                                                  # Seli installée, pas encore réglée
ENDS = f'(subText({T_}, {N_} - 2, {N_}) == "AM" || subText({T_}, {N_} - 2, {N_}) == "PM")'
SPACE = f'({N_} &gt;= 6 &amp;&amp; {ENDS} &amp;&amp; subText({T_}, {N_} - 6, {N_} - 5) == ":")'          # « 1:04 PM »
TIGHT = f'({N_} &gt;= 5 &amp;&amp; {ENDS} &amp;&amp; subText({T_}, {N_} - 5, {N_} - 4) == ":")'          # « 5:24PM »
TIME = f'(subText({T_}, {N_} - 3, {N_} - 2) == ":" || {SPACE} || {TIGHT})'
NO_SUN = f'({T_} == "--" || {T_} == "—" || {N_} == 0)'
# La plage de Seli est en secondes : une plage courte vient d'un autre fournisseur (batterie, 0 à 100) ou de l'aperçu.
VAL, MAX, MIN = "[COMPLICATION.RANGED_VALUE_VALUE]", "[COMPLICATION.RANGED_VALUE_MAX]", "[COMPLICATION.RANGED_VALUE_MIN]"
PRAYER = f"({MAX} &gt;= 600 &amp;&amp; {TIME})"
# Minutes restantes : celles qu'on calcule de tête (10:10 → 13:04 : 2 h 54). VALUE a 0 ou 1 minute d'écart selon que Seli vient
# d'envoyer sa donnée ou que la minute est entamée, parfois une de retard en veille (« 1 h 52 » pour 1 h 51 à la prière suivante,
# Wear OS 4, 23/12) : le dernier chiffre de l'heure de la prière tranche, comme sur le cadran Galet.
LEFT = f"round(({MAX} - {VAL}) / 60)"
_LAST = f"{N_} - 1 - 3 * (1 - [IS_24_HOUR_MODE])"                          # « 13:04 » ou « 1:04 PM »


def _lands(extra):
    """heure de la montre + LEFT + [extra] : même dernier chiffre que l'heure de la prière ?"""
    x = f"(([MINUTE] + {LEFT} + {10 + extra}) % 10)"
    return "(" + " || ".join(f"subText({T_}, {_LAST}, {_LAST} + 1) == subText(&quot;{d}&quot;, {x}, {x} + 1)"
                             for d in ("0123456789", "٠١٢٣٤٥٦٧٨٩", "۰۱۲۳۴۵۶۷۸۹")) + ")"


REST = f"clamp({LEFT} + ({_lands(0)} ? 0 : ({_lands(-1)} ? -1 : 1)), 0, 2880)"
NOW = "([HOUR_0_23] * 60 + [MINUTE])"
PEARL = f"(({NOW} + {REST}) % 720) / 2"
LANG = "subText([LANGUAGE_LOCALE_NAME], 0, 2)"


def digit(at, n):
    return "(" + " || ".join(f'subText({T_}, {at}, {at + 1}) == "{chr(b + n)}"' for b in (0x30, 0x660, 0x6F0)) + ")"


MORNING = (f'(subText({T_}, {N_} - 2, {N_}) == "AM" || (subText({T_}, {N_} - 2, {N_}) != "PM" &amp;&amp; '
           f'({digit(0, 0)} || subText({T_}, 1, 2) == ":" || ({digit(0, 1)} &amp;&amp; ({digit(1, 0)} || {digit(1, 1)})))))')
# Noms de prière en arabe ou en ourdou : première lettre. Ni capitales ni lettres espacées (les lettres liées se casseraient).
ARABIC = "(" + " || ".join(f'subText({TI}, 0, 1) == "{c}"' for c in "افطظجعم") + ")"


def spaced_name(x, base, w, color):
    """nom de prière : capitales espacées (WFF 1 n'a pas d'espacement : une espace ordinaire entre deux lettres, 4 px à 20 px ;
    les espaces insécables ou fines y sont retirées à l'affichage, essai du 23/12 sur Wear OS 6)"""
    def letters(n):
        return text(x, base, w, SEMI, 20, color, "<Upper>" + tpl(" ".join(["%s"] * n), *(f"subText({TI}, {i}, {i + 1})" for i in range(n))) + "</Upper>")
    plain = text(x, base, w, SEMI, 20, color, tpl("%s", TI))
    return cond([(ARABIC, plain)], cond([(f"{NT} == {n}", letters(n)) for n in range(2, 10)], plain))


DIGIT, COLON, APPROX, SP = 0.457, 0.234, 0.471, 0.2      # chasses de Barlow Condensed Medium


def clock_text(x, base, w, size, color, lead=0):
    """heure d'une donnée ; « 1:04 PM » : « PM » en 20 px après l'heure, le tout centré. [lead] : place d'une icône à gauche."""
    sm, gap = 20, 4
    sw = round((0.451 + 0.53) * sm)
    d, col, corr = round(DIGIT * size, 2), round(COLON * size, 2), round((2 * DIGIT - APPROX - SP) * size, 2)

    def width(n):
        return f"({d} * ({n} - 1) + {col} - clamp({n} - 5, 0, 1) * {corr})"

    def main(n, tail):
        left = f"{x} + ({w} - {width(n)} - {lead + tail}) / 2 + {lead}"
        return left, text(x, base, w, MED, size, color, tpl("%s", f"subText({T_}, 0, {n})"), align="START",
                          extra=f'<Transform target="x" value="{left}" />')

    def split(n):
        left, m = main(n, gap + sw)
        return m + text(x, base, sw + 10, MED, sm, color, tpl("%s", f"subText({T_}, {N_} - 2, {N_})"), align="START",
                        extra=f'<Transform target="x" value="{left} + {width(n)} + {gap}" />')
    whole = main(N_, 0)[1] if lead else text(x, base, w, MED, size, color, tpl("%s", T_))
    return cond([(e, group(split(n), 0, 0, x + w, 92)) for e, n in ((SPACE, f"({N_} - 3)"), (TIGHT, f"({N_} - 2)"))], whole)


def rest_text(x, base, w, color):
    """« dans 2 h 54 », dans la langue de la montre (formes de Seli). Un seul texte, sans aucune condition : une branche qui devient
    active en veille est dessinée une minute entière avec ses conditions intérieures pas encore relues (vu sur le cadran Galet,
    Wear OS 4, 23/12). Les cinq langues ont le même ordre ; chaque morceau qui ne sert pas est vide."""
    q_ = lambda t: f"&quot;{t}&quot;"
    long, m = f"({REST} &gt;= 60)", f"({REST} % 60)"

    def per_lang(value):
        out = value("en")
        for lg in ("ur", "tr", "ar", "fr"):
            out = f"({LANG} == {q_(lg)} ? {value(lg)} : {out})"
        return out

    def parts(lang):
        full, short = RESTE[lang]
        start, unit, end = re.fullmatch("(.*)%s(.*)%s%s(.*)", full).groups()
        assert short.startswith(start + "%s")
        return start, unit, end, short[len(start) + 2:]
    start = per_lang(lambda lg: q_(parts(lg)[0]))
    unit = per_lang(lambda lg: q_(parts(lg)[1]))
    end = per_lang(lambda lg: q_(parts(lg)[2]) if parts(lg)[2] == parts(lg)[3] else f"({long} ? {q_(parts(lg)[2])} : {q_(parts(lg)[3])})")
    none = q_("")
    return text(x, base, w, MED, 20, color, tpl("%s%s%s%s%s%s", start, f"({long} ? floor({REST} / 60) : {none})", f"({long} ? {unit} : {none})",
                                                f"(({long} || {m} &gt;= 10) ? floor({m} / 10) : {none})", f"({m} % 10)", end))


# ---------------------------------------------------------------- scène
R = 37                                            # petits cadrans : 31 dans la maquette, « 12 345 » n'y tient pas en 24 px
# Un peu plus haut que la maquette (225 et 314) pour agrandir la date en dessous (demande de Daouda, 24/12).
STEPS_AT, HEART_AT, BATT_AT, WX_AT = (118, 212), (332, 212), (160, 296), (290, 296)
DATE_BASE, HIJRI_BASE = 357, 383                  # lignes de base des deux dates
DATE_SIZE, LONG_HIJRI_SIZE = 24, 20
# Au-delà, la date hégirienne (« 30 Dhou al-qi'da 1448 ») toucherait les index de 5 h et 7 h.
HIJRI_MAX_LENGTH = 18
VALUE_DY, ICON_DY, ICON = 14, -16, 24
STEPS_TITLE = " || ".join(f'{TI} == "{t}"' for t in K.STEPS_TITLES)


def dial(cx, cy, icon, value, color=CREAM, size=24, shapes="", ring=""):
    """petit cadran : fond, icône, valeur. (cx, cy) : son centre dans le repère où il est dessiné."""
    return (draw(disc(R, R, R, BG) + shapes, cx - R, cy - R, 2 * R, 2 * R) + ring + icon
            + (text(cx - R + 2, cy + VALUE_DY, 2 * R - 4, MED, size, color, value) if value else ""))


RANGE_PART = f"clamp(({VAL} - {MIN}) / clamp({MAX} - {MIN}, 0.0001, 1000000000), 0, 1)"


def arc(color, part=RANGE_PART):
    """piste et part faite, 3 px, dans le bord du petit cadran"""
    a = f'<Arc centerX="{R}" centerY="{R}" width="{2 * R - 3}" height="{2 * R - 3}" startAngle="0" endAngle="'
    # à zéro, rien : le bout rond laisserait un point en haut de la piste
    box = lambda c, extra="": f'<PartDraw x="{40 - R}" y="{40 - R}" width="{2 * R}" height="{2 * R}">{extra}{c}</PartDraw>'
    return (box(f'{a}359.9"><Stroke color="#1AFFFFFF" thickness="3" /></Arc>')
            + box(f'{a}0.1"><Transform target="endAngle" value="0.1 + 359.8 * {q(part)}" /><Stroke color="{color}" thickness="3" cap="ROUND" /></Arc>',
                  f'<Transform target="alpha" value="{q(part)} &gt; 0 ? 255 : 0" />'))


def figure(at):
    """chiffre (0 à 9) au rang [at] du texte, 0 si ce n'en est pas un ; WFF ne convertit pas un texte en nombre"""
    return "(" + " + ".join(f"({digit(at, n)} ? {n} : 0)" for n in range(1, 10)) + ")"


STEPS_GOAL = 10000                                # sans Fitbit (qui donne l'objectif) : le fournisseur de la montre n'envoie qu'un texte
# Part faite, d'après les deux premiers chiffres : « 7214 », « 7 214 », « 7,214 » ; 10 000 et plus : cercle fermé.
_FULL = f"({figure(1)} &gt; 0 || {digit(1, 0)})"  # deux chiffres de suite au début
STEPS_PART = (f"({_FULL} ? ({N_} &gt;= 5 ? 1 : ({N_} == 4 ? {figure(0)} * 0.1 + {figure(1)} * 0.01 : ({N_} == 3 ? {figure(0)} * 0.01 : 0)))"
              f" : ({N_} &gt;= 4 ? {figure(0)} * 0.1 + {figure(2)} * 0.01 : 0))")


def dial_slot(sid, name, at, own_icon, color, provider, ptype, own_when=None, part=None):
    """emplacement d'un petit cadran, 80 × 80. Notre icône pour le fournisseur prévu, sinon celle que l'appli envoie."""
    cx, cy, h = at[0], at[1], 40
    ours = image(own_icon, h - ICON // 2, h + ICON_DY - ICON // 2, ICON, ICON, CREAM if own_icon == "ic_cloche" else None)
    theirs = image("[COMPLICATION.MONOCHROMATIC_IMAGE]", h - 11, h + ICON_DY - 11, 22, 22, color)
    icon = cond([(own_when, ours)], theirs) if own_when else ours
    value = lambda ring: cond([(f"{N_} &lt;= 6", group(dial(h, h, icon, tpl("%s", T_), ring=ring), 0, 0, 80, 80))],
                                group(dial(h, h, icon, tpl("%s", T_), size=20, ring=ring), 0, 0, 80, 80))
    picture = lambda src, tint: dial(h, h, image(src, h - 18, h - 18, 36, 36, tint), None)
    return f'''<ComplicationSlot slotId="{sid}" displayName="{name}" x="{cx - h}" y="{cy - h}" width="80" height="80" supportedTypes="RANGED_VALUE SHORT_TEXT MONOCHROMATIC_IMAGE SMALL_IMAGE EMPTY" isCustomizable="TRUE">
      {HIDE}
      <DefaultProviderPolicy {K.fitbit("Steps") if provider == "STEP_COUNT" else ""}defaultSystemProvider="{provider}" defaultSystemProviderType="{ptype}" />
      <BoundingOval x="{h - R}" y="{h - R}" width="{2 * R}" height="{2 * R}" />
      <Complication type="RANGED_VALUE">{value(arc(color))}</Complication>
      <Complication type="SHORT_TEXT">{cond([(own_when, value(arc(color, part)))], value("")) if part else value("")}</Complication>
      <Complication type="MONOCHROMATIC_IMAGE">{picture("[COMPLICATION.MONOCHROMATIC_IMAGE]", color)}</Complication>
      <Complication type="SMALL_IMAGE">{picture("[COMPLICATION.SMALL_IMAGE]", None)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


def index_lines():
    """[(angle, décalage latéral)] : douze bâtonnets, deux à 12 h"""
    out = []
    for h in range(12):
        a = math.radians(h * 30)
        for off in ((-9, 9) if h == 0 else (0,)):
            r0, r1 = 184, 207
            k = 1.05 if off else 1        # les deux de 12 h s'écartent à peine vers le bord, comme sur la maquette
            out.append((C + r0 * math.sin(a) + off, C - r0 * math.cos(a), C + r1 * math.sin(a) + off * (1.12 if off else 1), C - r1 * math.cos(a)))
    return out


def scene(version):
    parts = []
    add = parts.append
    full = f'x="0" y="0" width="{S}" height="{S}"'

    # --- fond : couleur du coloris, puis les lames et le vignettage ; minutes ; index
    dots = "".join(disc(*polar(203, m * 6), 1.2, GREY) for m in range(60) if m % 5)
    idx = "".join(line(*p, ACC, 6.5) for p in index_lines()) + "".join(line(*p, "#40000000", 6.5) for p in index_lines())
    idx += "".join(line(*p, CREAM, 3.2) for p in index_lines())
    sign = text(C - 60, 74, 120, SEMI, 12, ACC, "S  E  L  I") if SIGNATURE else ""
    add(active(draw(disc(C, C, C, BG)) + image("soleil", 0, 0, S, S) + draw(dots) + draw(idx) + sign, name="fond"))
    amb_idx = "".join(line(*polar(184, h * 30), *polar(207, h * 30), GREY, 2) for h in range(12))
    add(ambient(draw(amb_idx), name="fond_veille"))

    # --- date du jour (format du système), toujours là ; la date hégirienne vient de l'emplacement en dessous
    date = "icuBestText(EEEdMMM)"          # sans guillemets : avec, « parse error » dès qu'on l'imbrique
    # Majuscule au début (« Sam. 19 déc. ») ; sans effet en arabe et en ourdou.
    day = f'<Upper>{tpl("%s", f"subText({date}, 0, 1)")}</Upper>' + tpl("%s", f"subText({date}, 1, 40)")
    for wrap, col in ((active, CREAM), (ambient, AMB_TEXT)):
        add(wrap(cond([(f'{LANG} == &quot;ar&quot; || {LANG} == &quot;ur&quot;', text(105, DATE_BASE, 240, REG, DATE_SIZE, col, tpl("%s", date)))],
                      text(105, DATE_BASE, 240, REG, DATE_SIZE, col, day))))

    # --- petits cadrans dessinés par le cadran : batterie, météo (ou lune), et le fond des deux autres (jamais de trou)
    bx, by = BATT_AT
    # Le niveau remplit l'intérieur du dessin « batterie » (commun.py), avec 1,5 px de vide tout autour quand elle est pleine.
    # Icône de 24 unités dessinée sur 28 px : l'intérieur du contour va de 3,3 à 18,7 en largeur et de 7,3 à 16,7 en hauteur.
    level_left, level_full_width, level_height = R - 8.65, 14.95, 8
    level = (f'<RoundRectangle x="{level_left}" y="{R + ICON_DY - level_height / 2}" width="{level_full_width}" height="{level_height}" cornerRadiusX="1.2" cornerRadiusY="1.2">'
             f'<Transform target="width" value="1 + {level_full_width - 1:.2f} * clamp([BATTERY_PERCENT], 0, 100) / 100" /><Fill color="{K.BATTERY}" /></RoundRectangle>')
    batt = dial(bx, by, image("ic_batterie", bx - 14, by + ICON_DY - 14, 28, 28), tpl("%s %%", "clamp([BATTERY_PERCENT], 0, 100)"), shapes=level)
    wx, wy = WX_AT
    moon = cond([(f"[MOON_PHASE_TYPE] == {p}", image(f"lune_{p}", wx - 21, wy - 21, 42, 42)) for p in range(8)])
    moon = dial(wx, wy, moon, None)
    if version > 1:
        w = "[WEATHER.CONDITION]"
        kinds = {"soleil": f"(({w} == 1 || {w} == 8) &amp;&amp; [WEATHER.IS_DAY])", "lune": f"(({w} == 1 || {w} == 8) &amp;&amp; ![WEATHER.IS_DAY])",
                 "pluie": f"({w} == 4 || {w} == 6 || {w} == 10 || {w} == 12)", "neige": f"({w} == 5 || {w} == 7 || {w} == 11)", "orage": f"{w} == 9",
                 "brouillard": f"({w} == 3 || {w} == 13 || {w} == 15)"}
        pic = lambda n: image(f"ic_{n}", wx - ICON // 2, wy + ICON_DY - ICON // 2, ICON, ICON)
        weather = dial(wx, wy, cond([(e, pic(n)) for n, e in kinds.items()], pic("nuage")), tpl("%d°", "[WEATHER.TEMPERATURE]"))
        moon = cond([("[WEATHER.IS_AVAILABLE]", group(weather))], group(moon))
    blank = "".join(dial(x, y, image(n, x - 13, y - 13, 26, 26, t, 130), None)
                    for (x, y), n, t in ((STEPS_AT, "ic_pas", None), (HEART_AT, "ic_coeur" if version > 1 else "ic_cloche", None if version > 1 else CREAM)))
    add(active(blank + batt + moon, name="petits_cadrans"))

    # --- sous l'emplacement de la prière : l'heure en chiffres, cachée dès qu'il a quelque chose à montrer
    hhmm = lambda col: cond([("[IS_24_HOUR_MODE] == 1", text(PX, 149, PW, MED, 40, col, tpl("%02d:%02d", "[HOUR_0_23]", "[MINUTE]")))],
                            text(PX, 149, PW, MED, 40, col, tpl("%d:%02d", "[HOUR_1_12]", "[MINUTE]")))
    add(active(hhmm(CREAM), name="heure_repli") + ambient(hhmm(AMB_TEXT), name="heure_repli_veille"))

    # --- perle : premier emplacement, tout l'écran. Son toucher est couvert par les zones neutres, comme l'anneau de Seli.
    pearl = lambda shapes: rot(PEARL, draw(shapes))
    P = 215
    halo = disc(C, C - P, 7, ACC)
    pearl_on = f'<Group name="halo" x="0" y="0" width="{S}" height="{S}" alpha="64">{draw(halo)}</Group>' + draw(disc(C, C - P, 4.6, ACC))
    pearl_xml = (active(rot(PEARL, pearl_on)) + ambient(pearl(disc(C, C - P, 4.5, None, AMB_METAL))))
    seli = f'primaryProvider="{APP}/{APP}.complication.{{}}" primaryProviderType="{{}}"'
    # Une version de Seli d'avant FacePrayerService a quand même « Prochaine prière ».
    seli_prayer = (seli.format("FacePrayerService", "RANGED_VALUE")
                   + f' secondaryProvider="{APP}/{APP}.complication.NextPrayerService" secondaryProviderType="RANGED_VALUE"')
    add(f'''<ComplicationSlot slotId="0" displayName="slot_perle" {full} supportedTypes="RANGED_VALUE EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy {seli_prayer} defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingArc centerX="{C}" centerY="{C}" width="{S}" height="{S}" thickness="24" startAngle="0" endAngle="359.9" />
      <Complication type="RANGED_VALUE">{cond([(PRAYER, group(pearl_xml))])}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- zones neutres (sans action : « Launch » vers ce paquet, qui n'a pas d'activité), voir tools/seli/gen_face.py. Elles
    #     couvrent tout sauf la prière et la batterie ; les emplacements déclarés après gardent leur toucher. Celle du centre lit l'heure.
    ghost = '<PartDraw x="0" y="0" width="1" height="1"><Rectangle x="0" y="0" width="1" height="1"><Fill color="#00000000" /></Rectangle></PartDraw>'
    none = f'<Launch target="tech.bagaly.watchface.{SLUG}" />'
    hour = "[HOUR_0_23] * [IS_24_HOUR_MODE] + [HOUR_1_12] * (1 - [IS_24_HOUR_MODE])"
    ampm = ("subText(&quot; AM PM&quot;, (1 - [IS_24_HOUR_MODE]) * [AMPM_STATE] * 3, (1 - [IS_24_HOUR_MODE]) * ([AMPM_STATE] * 3 + 3))")
    say = f'<ScreenReader stringId="sr_heure"><Parameter expression="{hour}" /><Parameter expression="[MINUTE_Z]" /><Parameter expression="{ampm}" /></ScreenReader>'
    mute = '<ScreenReader stringId="sr_muet" />'
    # Zones de 80 px au moins, pour le doigt, et sans chevauchement : celle de la batterie commence donc 6 px plus bas que son dessin.
    middle_top, middle_height = 182, 80                                # sous la prière, qui s'arrête à 182
    battery_left, battery_top = BATT_AT[0] - 40, middle_top + middle_height
    battery_right, battery_bottom = battery_left + 80, battery_top + 80
    tiles = [(0, 0, 225, 90), (225, 0, 225, 90), (0, 90, 100, 92), (350, 90, 100, 92), (0, middle_top, 158, middle_height), (292, middle_top, 158, middle_height),
             (0, battery_top, battery_left, 80), (battery_right, battery_top, S - battery_right, 80),
             (0, battery_bottom, 225, S - battery_bottom), (225, battery_bottom, 225, S - battery_bottom)]
    for i, (x, y, w, h) in enumerate(tiles):
        add(group(ghost, x, y, w, h, none + mute, f"neutre_{i}"))
    add(group(ghost, 158, middle_top, 134, middle_height, none + say, "heure_lue"))
    add(group(ghost, battery_left, battery_top, 80, 80, '<Launch target="BATTERY_STATUS" /><ScreenReader stringId="sr_batterie"><Parameter expression="[BATTERY_PERCENT]" /></ScreenReader>', "batterie_lue"))
    if version > 1:
        ok = lambda e: f"([WEATHER.IS_AVAILABLE] ? {e} : &quot;&quot;)"
        add(group(ghost, wx - 40, wy - 40, 80, 80, f'<ScreenReader stringId="sr_meteo"><Parameter expression="{ok("[WEATHER.CONDITION_NAME]")}" />'
                  f'<Parameter expression="{ok("[WEATHER.TEMPERATURE]")}" /></ScreenReader>', "meteo_lue"))

    # --- date hégirienne. Sans Seli : rien d'écrit, la date du système ne sert qu'à TalkBack.
    hx, hy, hw, hh = 125, battery_bottom, 200, 80

    def hijri_text(color, size, content=T_):
        return text(0, HIJRI_BASE - hy, hw, REG, size, color, tpl("%s", content))

    def hij(color):
        """la date entière si elle tient ; sinon la forme courte que Seli met dans le titre (« 30 Dhul-qi. 1448 ») ; sinon,
        avec une version de Seli qui ne l'envoie pas, la date entière en plus petit"""
        fits, has_short_form = f"{N_} &lt;= {HIJRI_MAX_LENGTH}", f"{N_} &gt; {HIJRI_MAX_LENGTH} &amp;&amp; {NT} &gt; 0"
        return cond([(fits, hijri_text(color, DATE_SIZE)), (has_short_form, hijri_text(color, DATE_SIZE, TI))], hijri_text(color, LONG_HIJRI_SIZE))
    hijri = active(hij(ACC), hw, hh) + ambient(hij(AMB_METAL), hw, hh)
    add(f'''<ComplicationSlot slotId="1" displayName="slot_hijri" x="{hx}" y="{hy}" width="{hw}" height="{hh}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy {seli.format("HijriDateService", "LONG_TEXT")} defaultSystemProvider="DATE" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{hw}" height="{hh}" />
      <Complication type="LONG_TEXT">{cond([(SETUP, "")], group(hijri, 0, 0, hw, hh))}</Complication>
      <Complication type="SHORT_TEXT" />
      <Complication type="EMPTY" />
    </ComplicationSlot>'''.replace('<Complication type="SHORT_TEXT" />', f'<Complication type="SHORT_TEXT">{group(ghost, 0, 0, 1, 1)}</Complication>'))

    # --- prochaine prière : nom (y 112), heure (y 149), reste (y 172). Sans Seli : lever ou coucher du soleil.
    ox, oy, ow, oh = 100, 90, 250, 92
    # Des images, pas un dessin : pendant l'instant où la montre attend une nouvelle donnée (Wear OS 6), elle retire textes et
    # images de l'emplacement mais garde les dessins ; un rectangle noir restait seul au milieu du cadran (vu le 23/12).
    cover = group(image("cache_noir", FADE + 1, FADE + 1, PW - 2 * FADE - 2, PH - 2 * FADE - 2) + group(image("cache_fond", 0, 0, PW, PH, BG) + image("cache_lames", 0, 0, PW, PH), 0, 0, PW, PH, HIDE),
                  PX - ox, PY - oy, PW, PH)
    y = lambda base: base - oy

    def block(name_c, time_c, rest_c):
        """données de Seli (ou d'une autre appli à plage : nom et valeur, sans reste)"""
        nm = spaced_name(0, y(112), ow, name_c)
        return nm + clock_text(0, y(149), ow, 40, time_c) + cond([(PRAYER, rest_text(0, y(172), ow, rest_c))])

    def sun(icon_c, time_c):
        lead, sz = 40, 34
        n = f"({N_} - clamp(({SPACE}) ? 3 : (({TIGHT}) ? 2 : 0), 0, 3))"
        tail = f"(({SPACE} || {TIGHT}) ? 24 : 0)"
        wid = f"({DIGIT * sz:.2f} * ({n} - 1) + {COLON * sz:.2f})"
        at = q(f"({ow} - {wid} - {tail} - {lead}) / 2")
        pic = lambda r: (f'<PartImage x="0" y="{y(136) - 18}" width="36" height="36" tintColor="{icon_c}"><Transform target="x" value="{at}" />'
                         f'<Image resource="{r}" /></PartImage>')
        return cond([(MORNING, pic("ic_lever"))], pic("ic_coucher")) + clock_text(0, y(148), ow, sz, time_c, lead)

    def other(name_c, time_c):
        """autre appli : titre (ou son icône), puis son texte"""
        ic = image("[COMPLICATION.MONOCHROMATIC_IMAGE]", ow // 2 - 13, y(112) - 21, 26, 26, name_c)
        return cond([(f"{NT} == 0", ic)], spaced_name(0, y(112), ow, name_c)) + clock_text(0, y(149), ow, 40, time_c)

    def setup(name_c, time_c):
        return spaced_name(0, y(112), ow, name_c) + text(0, y(146), ow, MED, 28, time_c, tpl("%s", T_))

    both = lambda f, a, b, extra="": group(cover + group(active(f(*a), ow, oh) + ambient(f(*b), ow, oh), 0, 0, ow, oh, extra), 0, 0, ow, oh)
    day2, night2 = (ACC, CREAM), (AMB_METAL, AMB_TEXT)
    # Sans Seli, toucher la zone ouvre la fiche Play de Seli (une action dans une branche remplace celle du fournisseur).
    to_seli = f'<Launch target="{APP}" />{mute}'
    add(f'''<ComplicationSlot slotId="2" displayName="slot_next" x="{ox}" y="{oy}" width="{ow}" height="{oh}" supportedTypes="RANGED_VALUE SHORT_TEXT LONG_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy {seli_prayer} defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{ow}" height="{oh}" />
      <Complication type="RANGED_VALUE">{cond([(SETUP, both(setup, day2, night2))], both(block, day2 + (GREY,), night2 + (AMB_TEXT,)))}</Complication>
      <Complication type="SHORT_TEXT">{cond([(SETUP, both(setup, day2, night2)), (f"{NT} == 0 &amp;&amp; {NO_SUN}", group("", 0, 0, ow, oh, to_seli)),
                                             (f"{NT} == 0 &amp;&amp; {TIME}", both(sun, day2, night2, to_seli))], both(other, day2, night2))}</Complication>
      <Complication type="LONG_TEXT">{both(lambda c1, c2: text(0, y(144), ow, MED, 24, c2, tpl("%s", T_)), day2, night2)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- pas (gauche), cœur (droite ; notifications en WFF 1), et un emplacement libre sur la météo
    add(dial_slot(3, "slot_gauche", STEPS_AT, "ic_pas", K.STEPS, "STEP_COUNT", "SHORT_TEXT", STEPS_TITLE, STEPS_PART))
    if version > 1:
        add(dial_slot(4, "slot_droite", HEART_AT, "ic_coeur", K.HEART, "HEART_RATE", "SHORT_TEXT", f'{TI} == "BPM" || {TI} == "bpm"'))
    else:
        add(dial_slot(4, "slot_droite", HEART_AT, "ic_cloche", K.CALORIES, "UNREAD_NOTIFICATION_COUNT", "SHORT_TEXT"))
    add(dial_slot(5, "slot_bas", WX_AT, "ic_nuage", K.WEATHER, "EMPTY", "EMPTY", "1 == 0"))

    # --- aiguilles, au-dessus de tout. L'ombre, un groupe décalé de (3, 4) : toujours en bas à droite.
    h_angle, m_angle = "([HOUR_0_11] * 60 + [MINUTE]) / 2", "[MINUTE] * 6"
    m_live = "([MINUTE] * 60 + [SECOND]) / 10"

    def hand(name, res="", tint=None, alpha=None):
        _, hw, top, bottom, _, _ = HANDS[name]
        return image(f"aiguille_{name}{res}", C - hw, C - top, 2 * hw, top + bottom, tint, alpha)

    def vein(name):
        a, b = HANDS[name][4:]
        return draw(line(C, C - a, C, C - b, ACC, 1.6))
    shadow = rot(h_angle, hand("heures", "", "#FF000000", 102)) + rot(m_live, hand("minutes", "", "#FF000000", 102))
    second = rot("[SECOND] * 6", draw(line(C, C + 34, C, C - 196, SEC, 2) + disc(C, C + 26, 6, SEC)))
    add(active(group(shadow, 3, 4, name="ombre") + rot(h_angle, hand("heures", "", CREAM) + vein("heures")) + rot(m_live, hand("minutes", "", CREAM) + vein("minutes"))
               + second + draw(disc(C, C, 8, SEC) + disc(C, C, 3, BG)), name="aiguilles"))
    add(ambient(rot(h_angle, hand("heures", "_veille")) + rot(m_angle, hand("minutes", "_veille"))
                + draw(disc(C, C, 6, "#FF000000", "#FF" + AMB_CREAM[1:])), name="aiguilles_veille"))
    return "\n    ".join(parts)


def watchface(version):
    _ids[0] = 0
    options = "\n".join(f'      <ColorOption id="{k}" displayName="col_{k}" colors="{" ".join("#FF" + c[1:] for c in v)}" />' for k, v in COLORIS.items())
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Cadran « Aiguilles », Watch Face Format {version}. Généré par tools/cadrans/gen_aiguilles.py : ne pas modifier à la main. -->
<WatchFace width="{S}" height="{S}">
  <Metadata key="CLOCK_TYPE" value="ANALOG" />
  <Metadata key="PREVIEW_TIME" value="10:10:42" />
  <UserConfigurations>
    <ColorConfiguration id="coloris" displayName="cfg_coloris" defaultValue="terre">
{options}
    </ColorConfiguration>
  </UserConfigurations>
  <Scene backgroundColor="#FF000000">
    {scene(version)}
  </Scene>
</WatchFace>
'''


if __name__ == "__main__":
    K.project(SLUG, (MED, REG, SEMI), "OFL-barlow-condensed.txt", base_code=1, font_id=0x61)
    K.strings(SLUG, STRINGS)
    images()
    for flavor, v in (("format1", 1), ("format2", 2), ("format4", 4)):
        K.watchface(SLUG, flavor, watchface(v))
    K.write(f"{K.face(SLUG)}/textes-longs.json", json.dumps(LONGS, ensure_ascii=False, indent=1) + "\n")
    print("faces/aiguilles généré" + ("" if SIGNATURE else " (essai sans la signature)"))
