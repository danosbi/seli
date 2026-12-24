#!/usr/bin/env python3
"""Génère le cadran « Galet » (faces/galet), cahier docs/cadrans-payants/cahier.md, parties B, D, E et F.

Trois paliers (voir commun.py) : WFF 1 (Wear OS 4), 2 (Wear OS 5, météo et cœur) et 4 (Wear OS 6). hasCode="false", aucune
permission : tout ce qui touche à la prière vient de l'appli Seli par ses complications, tout ce qui touche à la santé des
fournisseurs du système.

Emplacements, dans l'ordre où TalkBack les lit (l'ordre de déclaration) :
  1  date hégirienne   Seli (HijriDateService)      sans Seli : rien à l'écran, la date système est lue par TalkBack
  0  pastille          Seli (NextPrayerService)     sans Seli : lever ou coucher du soleil
  3  jauge de gauche   pas
  4  jauge du milieu   cœur (WFF 2 et plus), notifications (WFF 1)
  5  jauge de droite   notifications (WFF 2 et plus), agenda (WFF 1)
  6  en haut à droite  WFF 1 seulement (WFF 2 et plus : météo native) : vide, la lune du cadran dessous
« dans 2 h 54 » est calculé par le cadran dans l'emplacement de la pastille (MAX − VALUE) : voir countdown().

Usage : python3 tools/cadrans/gen_galet.py     puis  python3 tools/wff/wf.py validate galet
                                                     python3 tools/wff/lint_faces.py galet
Captures de comparaison : GALET_LIMITE=sans|traits (limite du remplissage), GALET_JAUGE=0.4 (taux forcé), GALET_ACCENT=or|sable,
GALET_METEO=-12 (température forcée, nuage : l'émulateur n'a pas de météo). Regénérer sans elles avant de committer.
"""
import json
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
LIMIT = os.environ.get("GALET_LIMITE", "traits")
FORCED = os.environ.get("GALET_JAUGE")
FORCED_WEATHER = os.environ.get("GALET_METEO")

# Couleur d'accent, un seul réglage : [0] texte clair (date hégirienne, secondes), [1] remplissage de la pastille, au plus
# clair (bout de la jauge), [2] fond de la pastille, [3] fond des secondes, [4] « dans 2 h 54 » et traits de la limite.
# Remplissage : la maquette va de #127A6C à #2FD3B4, où le texte crème tombe à 1,6:1. La teinte est gardée, la clarté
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
    "slot_top": {"en": "Top right", "fr": "En haut à droite", "ar": "أعلى اليمين", "tr": "Sağ üst", "ur": "اوپر دائیں"},
    "sr_meteo": {"en": "Weather: %1$s %2$s", "fr": "Météo : %1$s %2$s", "ar": "الطقس: %1$s %2$s", "tr": "Hava durumu: %1$s %2$s", "ur": "موسم: %1$s %2$s"},
    "sr_muet": {k: "" for k in ALL},
})

# « dans 2 h 54 » : formes déjà traduites de Seli (cmp_moment_in et duration_*). {h} heures, {m} minutes.
COUNTDOWN = {"en": ("in {h} h {m} min", "in {m} min"), "fr": ("dans {h} h {m}", "dans {m} min"), "ar": ("بعد {h} س {m} د", "بعد {m} د"),
             "tr": ("{h} sa {m} dk sonra", "{m} dk sonra"), "ur": ("{h} گھ {m} م میں", "{m} منٹ میں")}
RTL = ("ar", "ur")
WEST, ARABIC, URDU = "0123456789", "٠١٢٣٤٥٦٧٨٩", "۰۱۲۳۴۵۶۷۸۹"
# Titre du fournisseur système des pas (il n'envoie pas d'icône), relevé sur Wear OS 4 et 6 ; cœur : « BPM » (Wear OS 6,
# même en arabe). Tout autre titre garde l'icône du fournisseur et une couleur neutre.
STEPS_TITLES, HEART_TITLES = ("Pas", "Steps", "الخطوات", "Adım", "قدم"), ("BPM", "bpm")
# Agenda sans événement (Wear OS 4, fr en tr ur ; en arabe « -- », voir ring_slot) : le fournisseur envoie une icône presque noire, le cadran dessine la sienne.
NO_EVENT = ("Aucun", "None", "Yok", "کوئی نہیں")
C.ICONS["agenda"] = (f'<g {C.STROKE}><rect x="4" y="5.4" width="16" height="14.6" rx="2.6"/><path d="M4 9.8 h16"/><path d="M8.4 3.4 v3.4"/><path d="M15.6 3.4 v3.4"/></g>'
                     '<rect x="13" y="13.2" width="3.8" height="3.8" rx="0.9" fill="{c}"/>')
C.COLORS["agenda"] = CREAM[:1] + CREAM[3:]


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


def lang_is(*codes):
    return " || ".join(f'subText([LANGUAGE_LOCALE_NAME], 0, 2) == &quot;{c}&quot;' for c in codes)


# ---------------------------------------------------------------- pastille de la prière
# Emplacement de 318 × 80 px (zone tactile), pastille de 310 × 66 px au milieu.
PX, PY, PW, PH, R = 70, 230, 310, 66, 33
SX, SY, SW, SH = 66, 223, 318, 80
LX, LY = PX - SX, PY - SY                        # pastille dans l'emplacement
MID = SW / 2


def base_line(y):
    return y - SY


def cover():
    """rectangle noir qui ne s'efface jamais : cache le message dessiné sous l'emplacement"""
    return draw(SW, SH, rect(LX, LY, PW, PH, "#FF000000"))


def well():
    return draw(SW, SH, rrect(LX, LY, PW, PH, R, f'<Fill color="{A[2]}" />'))


def edge(night=False):
    paint = f'<Stroke color="{EDGE_DIM if night else "#20FFFFFF"}" thickness="1.5" />'
    return draw(SW, SH, rrect(LX + .75, LY + .75, PW - 1.5, PH - 1.5, R - .75, paint))


def gauge(part):
    """remplissage de la pastille à la part [part] (0 à 1). Un rectangle, puis un cadre noir aux coins arrondis par-dessus :
    le bord gauche suit l'arrondi, même presque vide, et le bord droit aussi, presque plein. Le cadre a la taille de
    l'emplacement : à celle de la pastille, le bord lissé du rectangle se voyait autour des coins. En arabe et en ourdou, la
    jauge se remplit de droite à gauche, comme celles de l'appli Seli."""
    w = f"({PW} * {FORCED or f'clamp({part}, 0, 1)'})"

    def side(rtl):
        x = f"({LX + PW} - {w})"
        move = f'<Transform target="width" value="{w}" />' + (f'<Transform target="x" value="{x}" />' if rtl else "")
        a, b = (LX + PW, LX) if rtl else (LX, LX + PW)
        out = rect(LX, LY, 0.01, PH, A[1], move)
        out += (f'<Rectangle x="{LX}" y="{LY}" width="0.01" height="{PH}">{move}<Fill color="{SHADE}"><LinearGradient startX="{a}" startY="0" '
                f'endX="{b}" endY="0" colors="{SHADE} #00000000" positions="0 1" /></Fill></Rectangle>')
        if LIMIT == "traits":
            # Deux petits traits sur les bords, au-dessus et au-dessous du texte ; près des bouts, ils suivent l'arrondi.
            at = f'<Transform target="x" value="{x if rtl else f"({LX} + {w})"} - 1.5" />'
            k = f"clamp({R} - ({PW} - abs({PW} - 2 * {w})) / 2, 0, {R})"          # 33 − distance au bout le plus proche
            inset = f"({R} - sqrt({R * R} - {k} * {k}))"
            for y0, h, move_y in ((LY, 8, f"{LY} + {inset}"), (LY + PH - 7, 7, f"{LY + PH - 7} - {inset}")):
                out += rrect(LX, y0, 3, h, 1.5, f'<Fill color="{A[4]}" />', at + f'<Transform target="y" value="{move_y}" />')
        return draw(SW, SH, out)
    return (when([(lang_is(*RTL), side(True))], side(False), SW, SH)
            + f'<PartImage x="0" y="0" width="{SW}" height="{SH}"><Image resource="pastille_coins" /></PartImage>')


def countdown(color):
    """« dans 2 h 54 », calculé à partir de MAX − VALUE, les minutes pleines qui restent selon Seli. La durée attendue est
    celle qu'on calcule de tête (10:10 → 13:04 : 2 h 54), donc ces minutes, ou une de plus dès que la minute est entamée.
    Selon la montre et le mode (la veille redessine à la seconde 0, avant ou après la mise à jour de Seli : essais du 23/12),
    VALUE a donc 0 ou 1 minute d'écart, parfois une de retard : le dernier chiffre de l'heure de la prière tranche.
    Tout tient dans **un seul** texte par langue, sans aucune condition sur la durée : une branche qui devient active en veille
    est dessinée une minute entière avec ses propres conditions pas encore relues (« dans 37 min » pour 2 h 37, 192 dp, 23/12)."""
    left = "round(([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_VALUE]) / 60)"
    at = f"{N_} - 1 - 3 * (1 - [IS_24_HOUR_MODE])"                  # « 13:04 » ou « 1:04 PM »

    def line(lang, digits):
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
        return text(MID, base_line(284), 230, 20, MED, color, tpl(f"{start}%s%s%s%s%s{end}", *values))

    def written_in(digits):
        """l'heure de Seli finit-elle par un de ces chiffres (réglage « Chiffres » de Seli), avec ou sans AM / PM ?"""
        ends = [f"subText({T_}, {N_} - {i}, {N_} - {i - 1})" for i in (1, 4)]
        return " || ".join(f'{e} == &quot;{d}&quot;' for e in ends for d in digits)
    return when([(lang_is("fr"), line("fr", WEST)), (lang_is("tr"), line("tr", WEST)),
                 (lang_is("ar"), when([(written_in(ARABIC), line("ar", ARABIC))], line("ar", WEST), SW, SH)),
                 (lang_is("ur"), when([(written_in(URDU), line("ur", URDU))], line("ur", WEST), SW, SH))], line("en", WEST), SW, SH)


SETUP = f'{TITLE} == "Seli"'                     # Seli installée mais pas réglée : titre « Seli », texte « Régler »
OPEN_SELI = f'<Launch target="{C.APP}" /><ScreenReader stringId="sr_muet" />'


def message(name, string, sun=False):
    """texte fixe du cadran dans la pastille ; [sun] : notre soleil à côté (heure du soleil inconnue)"""
    def line(color, dx=0):
        return text(MID + dx, base_line(271), PW - (76 if sun else 30), 21, SEMI, color, f"@string/{string}")
    icon = image("ic_soleil", LX + 34, LY + PH / 2, 28) if sun else ""
    return both(name, well() + edge() + icon + line(CREAM, 18 if sun else 0), edge(True) + line(GOLD_DIM), SW, SH)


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
                both("soleil", well() + edge() + content(CREAM, "jour"), edge(True) + content(DIM, "veille"), SW, SH), SW, SH)


def ranged(names=("VALUE", "MIN", "MAX")):
    v, lo, hi = (f"[COMPLICATION.RANGED_VALUE_{x}]" for x in names)
    return f"({v} - {lo}) / clamp({hi} - {lo}, 0.0001, 1000000000)"


def pill_slot():
    def colon(*back):
        """deux-points à l'une de ces places depuis la fin : « 13:04 », « 1:04PM », « 1:04 PM »"""
        return "(" + " || ".join(f'subText({T_}, {N_} - {b}, {N_} - {b - 1}) == ":"' for b in back) + ")"
    # Donnée de Seli : un nom, une heure et une durée en secondes. Une autre appli choisie par l'utilisateur n'a jamais
    # « dans … ».
    prayer = f"[COMPLICATION.RANGED_VALUE_MAX] &gt;= 600 &amp;&amp; textLength({TITLE}) &gt; 0 &amp;&amp; {colon(3, 5, 6)}"

    def name_time(color, y):
        return text(MID, base_line(y), 284, 25, SEMI, color, tpl("%s  %s", TITLE, T_))
    seli = both("priere", well() + gauge(ranged()) + edge() + name_time(CREAM, 259) + countdown(A[4]),
                edge(True) + name_time(GOLD_DIM, 259) + countdown(DIM), SW, SH)
    other_gauge = both("autre_jauge", well() + gauge(ranged()) + edge() + name_time(CREAM, 272), edge(True) + name_time(GOLD_DIM, 272), SW, SH)

    def setup(tag):
        return launch_zone("zone_regler", message(f"a_regler_{tag}", "open_setup"))
    # Le fournisseur système du soleil n'a jamais de titre ; une heure avec un titre est une autre donnée.
    sun = f'textLength({TITLE}) == 0 &amp;&amp; ({colon(3, 4, 5, 6)} || {T_} == "--" || {T_} == "—" || {T_} == "-" || {N_} == 0)'

    def other(tag, size):
        def line(color):
            return text(MID, base_line(271), 280, size, SEMI, color, tpl("%s", T_) if tag == "long" else tpl("%s  %s", TITLE, T_))
        return both(f"autre_{tag}", well() + edge() + line(CREAM), edge(True) + line(GOLD_DIM), SW, SH)
    return f'''<ComplicationSlot slotId="0" displayName="slot_next" x="{SX}" y="{SY}" width="{SW}" height="{SH}" supportedTypes="RANGED_VALUE SHORT_TEXT LONG_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{C.APP}/{C.APP}.complication.NextPrayerService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingRoundBox x="0" y="3" width="{SW}" height="{SH - 6}" cornerRadius="37" />
      <Complication type="RANGED_VALUE">{cover()}{when([(SETUP, setup("jauge")), (prayer, seli)], other_gauge, SW, SH)}</Complication>
      <Complication type="SHORT_TEXT">{cover()}{when([(SETUP, setup("court")), (sun, launch_zone("zone_soleil", sun_branch()))], other("court", 25), SW, SH)}</Complication>
      <Complication type="LONG_TEXT">{cover()}{when([(SETUP, setup("long"))], other("long", 21), SW, SH)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- date, date hégirienne
def date():
    """date du système, dans l'ordre et les mots de la langue (« Sam. 19 déc. », « Sat, Dec 19 »)"""
    best = "icuBestText(&quot;EEEdMMM&quot;)"
    day = "[DAY_OF_WEEK_S]"
    french = f"<Upper>{tpl('%s', f'subText({day}, 0, 1)')}</Upper>" + tpl("%s %s %s", f"subText({day}, 1, textLength({day}))", "[DAY]", "[MONTH_S]")

    def line(color):
        """en français, « sam. » prend une majuscule, à partir des mots du système (Wear OS 6 : textLength(icuBestText(…)) donne
        « parse error ») ; ailleurs, le texte reste entier (couper détache une lettre arabe)"""
        return when([(lang_is("fr"), text(225, 88, 176, 20, MED, color, french))],
                    text(225, 88, 176, 20, MED, color, tpl("%s", best)))
    return both("date", line(CREAM), line(DIM), S, S)


HX, HY, HW, HH = 109, 94, 232, 32


def hijri_slot():
    def shown(tag, content):
        def line(color):
            return text(HW / 2, 113 - HY, HW, 20, MED, color, content)
        return both(f"hegirien_{tag}", line(A[0]), line(GOLD_DIM), HW, HH)
    # Sans Seli : le fournisseur système « jour et date » ; le cadran écrit déjà la date, il n'en dessine rien. TalkBack lit
    # sa description à la bonne place, avant la prière.
    system_date = f"{TITLE} == [DAY_OF_WEEK_S]"
    return f'''<ComplicationSlot slotId="1" displayName="slot_hijri" x="{HX}" y="{HY}" width="{HW}" height="{HH}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{C.APP}/{C.APP}.complication.HijriDateService" primaryProviderType="LONG_TEXT" defaultSystemProvider="DAY_AND_DATE" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{HW}" height="{HH}" />
      <Complication type="LONG_TEXT">{when([(SETUP, "")], shown("long", tpl("%s", T_)), HW, HH)}</Complication>
      <Complication type="SHORT_TEXT">{when([(f"{SETUP} || {system_date}", "")], shown("court", tpl("%s %s", T_, TITLE)), HW, HH)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- heure et secondes
def clock():
    """heure en texte (pas de DigitalClock : zone TalkBack non maîtrisable), secondes dans leur pastille, AM / PM dessous"""
    def digits(family, color):
        def at(fmt, hour):
            return text(208, 208, 262, 90, family, color, tpl(fmt, hour, "[MINUTE]"))
        return when([("[IS_24_HOUR_MODE] == 1", at("%02d:%02d", "[HOUR_0_23]"))], at("%d:%02d", "[HOUR_1_12]"))

    def ampm():
        def at(t):
            return text(356, 208, 44, 20, MED, DIM, t)
        return when([("[IS_24_HOUR_MODE] == 1", ""), ("[AMPM_STATE] == 1", at("PM"))], at("AM"))
    seconds = draw(S, S, rrect(336, 146, 40, 28, 14, f'<Fill color="{A[3]}" />')) + text(356, 167, 40, 20, SEMI, A[0], tpl("%02d", "[SECOND]"))
    return both("heure", digits(SEMI, CREAM) + seconds + ampm(), digits(LIGHT, DIM) + ampm(), S, S)


def spoken_hour():
    """TalkBack : l'heure, une seule zone sans aucune branche (même calcul que le cadran Seli, BC101)"""
    hour = "[HOUR_0_23] * [IS_24_HOUR_MODE] + [HOUR_1_12] * (1 - [IS_24_HOUR_MODE])"
    ampm = ("subText(&quot; AM PM&quot;, (1 - [IS_24_HOUR_MODE]) * [AMPM_STATE] * 3, "
            "(1 - [IS_24_HOUR_MODE]) * ([AMPM_STATE] * 3 + 3))")
    return group("lecture_heure", 88, 136, 240, 84, draw(1, 1, rect(0, 0, 1, 1, "#00000000")),
                 f'<ScreenReader stringId="sr_heure">{params(hour, "[MINUTE_Z]", ampm)}</ScreenReader>')


# ---------------------------------------------------------------- batterie, météo, lune
TOP_Y, TOP_H = 52, 52
BX, BW, WX, WW = 50, 84, 312, 82                 # batterie (centre 94) ; météo (centre 354)
ICON_Y, VALUE_Y = 67 - TOP_Y, 97 - TOP_Y


def battery():
    cx = 94 - BX
    icon = draw(BW, TOP_H, rrect(cx - 10, ICON_Y - 5.5, 18, 11, 2.4, f'<Stroke color="{C.BATTERY}" thickness="1.6" />')
                + rrect(cx + 8.8, ICON_Y - 2.5, 2.2, 5, .8, f'<Fill color="{C.BATTERY}" />')
                + rect(cx - 7.7, ICON_Y - 3.2, 0.01, 6.4, C.BATTERY, '<Transform target="width" value="0.6 + 12.8 * clamp([BATTERY_PERCENT], 0, 100) / 100" />'))

    def value(fmt):
        return text(cx, VALUE_Y, BW, 24, MED, CREAM, tpl(fmt, "[BATTERY_PERCENT]"))
    return group("batterie", BX, TOP_Y, BW, TOP_H,
                 icon + when([(lang_is("fr"), value("%s %%")), (lang_is("tr"), value("%%%d"))], value("%d%%"), BW, TOP_H),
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
        return image(f"lune_{k}", 354 - WX, 80 - TOP_Y, 38)
    return when([(f"[MOON_PHASE_TYPE] == {k}", phase(k)) for k in range(7)], phase(7), WW, TOP_H)


def weather():
    cx = 354 - WX
    now = (when([(e, image(n, cx, ICON_Y, 26)) for e, n in SKY], image("ic_nuage", cx, ICON_Y, 26), WW, TOP_H)
           + text(cx + 3, VALUE_Y, 72, 24, MED, CREAM, tpl("%d°", FORCED_WEATHER or "[WEATHER.TEMPERATURE]")))
    spoken = params("[WEATHER.CONDITION_NAME]", "([WEATHER.IS_AVAILABLE] ? [WEATHER.TEMPERATURE] : &quot;&quot;)")
    return group("meteo", WX, TOP_Y, WW, TOP_H, when([("1 == 1" if FORCED_WEATHER else "[WEATHER.IS_AVAILABLE]", now)], moon(), WW, TOP_H),
                 f'{HIDE}<ScreenReader stringId="sr_meteo">{spoken}</ScreenReader>')


def top_slot():
    """WFF 1 (pas de météo) : la lune du cadran, recouverte par la donnée d'une appli si l'utilisateur en choisit une"""
    cx = 354 - WX
    mask = draw(WW, TOP_H, rect(0, 0, WW, TOP_H, "#FF000000"))

    def data(size, most):
        return group(f"haut_max{most}", 0, 0, WW, TOP_H, when([(f"{PICTURE} != null", image(PICTURE, cx, ICON_Y, 22, CREAM))], "", WW, TOP_H)
                     + text(cx - (3 if most > 5 else 0), VALUE_Y, 76, size, MED, CREAM, tpl("%s", T_)))
    return group("lune", WX, TOP_Y, WW, TOP_H, moon(), HIDE) + f'''
    <ComplicationSlot slotId="6" displayName="slot_top" x="{WX}" y="{TOP_Y}" width="{WW}" height="{TOP_H}" supportedTypes="SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {HIDE}
      <DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{WW}" height="{TOP_H}" />
      <Complication type="SHORT_TEXT">{mask}{when([(f"{N_} &gt; 5", data(20, 9))], data(24, 5), WW, TOP_H)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- jauges
RW, RH, RY = 92, 86, 308


def ring_slot(slot, name, cx, provider, version):
    """jauge ronde : arc si la donnée est une valeur avec maximum ou un objectif, cercle plein sinon. Couleur et icône
    d'après la donnée reçue, jamais d'après la place : pas et cœur en couleur avec nos icônes, le reste avec l'icône de son
    fournisseur, en crème."""
    c, cy = RW / 2, 334 - RY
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
                     if part else f'<Ellipse {box}><Stroke color="{color}" thickness="4" /></Ellipse>')
            return draw(RW, RH, f'<Ellipse {box}><Fill color="{WELL}" /><Stroke color="{TRACK}" thickness="4" /></Ellipse>{level}') + icon

        def titled(titles):
            return " || ".join(f'{TITLE} == "{t}"' for t in titles)
        dot = draw(RW, RH, f'<Ellipse x="{c - 3.5:g}" y="{cy - 3.5}" width="7" height="7"><Fill color="{CREAM}" /></Ellipse>')
        # Agenda vide en arabe (Wear OS 4) : texte « -- » et icône presque noire ; un point, sans deviner la donnée.
        dark = f'{lang_is("ar")} &amp;&amp; textLength({TITLE}) == 0 &amp;&amp; {N_} &lt;= 3 &amp;&amp; !{is_digit(0)}'
        neutral = ring(CREAM, when([(dark, dot), (f"{PICTURE} != null", image(PICTURE, c, cy, 22, CREAM))], dot, RW, RH))

        theirs = lambda ours: when([(f"{PICTURE} != null", image(PICTURE, c, cy, 22, CREAM))], ours, RW, RH)
        known = [(many, ring(C.STEPS, theirs(image("ic_pas", c, cy, 28)))), (pulse, ring(C.HEART, theirs(image("ic_coeur", c, cy, 22)), ""))] if tag == "jauge" else []

        def value(size, most, content=tpl("%s", T_), kind=tag):
            return group(f"valeur_{kind}_max{most}", 0, 0, RW, RH, text(c, 384 - RY, RW, size, MED, CREAM, content))
        # Wear OS 4 envoie « 6214 » : le cadran sépare les milliers (« 6 214 »), si la montre ne l'a pas déjà fait.
        thousands = f"{N_} &gt;= 4 &amp;&amp; {N_} &lt;= 5 &amp;&amp; ({titled(STEPS_TITLES)}{f' || ({many})' if tag == 'jauge' else ''}) &amp;&amp; {is_digit(f'{N_} - 4')}"

        def split(sep):
            return value(24, 6, tpl(f"%s{sep}%s", f"subText({T_}, 0, {N_} - 3)", f"subText({T_}, {N_} - 3, {N_})"), f"milliers_{tag}")
        return (when([(titled(STEPS_TITLES), ring(C.STEPS, image("ic_pas", c, cy, 28))), (titled(HEART_TITLES), ring(C.HEART, image("ic_coeur", c, cy, 22))),
                      (f"textLength({TITLE}) == 0 &amp;&amp; (" + " || ".join(f'{T_} == "{t}"' for t in NO_EVENT) + ")", ring(CREAM, image("ic_agenda", c, cy, 24))), *known],
                     neutral, RW, RH) + when([(thousands, when([(lang_is("fr"), split(" ")), (lang_is("tr"), split("."))], split(","), RW, RH)),
                                              (f"{N_} &gt; 6", value(20, 9))], value(24, 6), RW, RH))
    goal = version > 1
    branches = [("SHORT_TEXT", body("", "court")), ("RANGED_VALUE", body(ranged(), "jauge"))]
    if goal:
        branches.append(("GOAL_PROGRESS", body("[COMPLICATION.GOAL_PROGRESS_VALUE] / clamp([COMPLICATION.GOAL_PROGRESS_TARGET_VALUE], 0.0001, 1000000000)", "objectif")))
    return f'''<ComplicationSlot slotId="{slot}" displayName="{name}" x="{cx - RW // 2}" y="{RY}" width="{RW}" height="{RH}" supportedTypes="{" ".join(t for t, _ in branches)} EMPTY" isCustomizable="TRUE">
      {HIDE}
      <DefaultProviderPolicy {policy}defaultSystemProvider="{provider}" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{RW}" height="{RH}" />
      ''' + "\n      ".join(f'<Complication type="{t}">{b}</Complication>' for t, b in branches) + '''
      <Complication type="EMPTY" />
    </ComplicationSlot>'''


# ---------------------------------------------------------------- assemblage
def watchface(version):
    _n[0] = 0
    # Sous l'emplacement de la pastille : visible seulement quand il ne reçoit rien (Seli jamais ouverte, « Vide »).
    base = group("pastille_dessous", SX, SY, SW, SH, message("sans_donnee", "open_or_install"))
    rings = (("slot_left", 132, "STEP_COUNT"), ("slot_middle", 225, "HEART_RATE" if version > 1 else "UNREAD_NOTIFICATION_COUNT"),
             ("slot_right", 318, "UNREAD_NOTIFICATION_COUNT" if version > 1 else "NEXT_EVENT"))
    parts = [hijri_slot(), base, pill_slot(), *(ring_slot(3 + i, *r, version) for i, r in enumerate(rings)), spoken_hour(), clock(), date(), battery(),
             weather() if version > 1 else top_slot()]
    options = "".join(f'\n      <ColorOption id="{k}" displayName="{n}" colors="{" ".join(ACCENTS[k])}" />'
                      for k, n in (("sarcelle", "color_teal"), ("or", "color_gold"), ("sable", "color_sand")))
    body = "\n    ".join(parts)
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Cadran « Galet », Watch Face Format {version}. Généré par tools/cadrans/gen_galet.py : ne pas modifier à la main. -->
<WatchFace width="{S}" height="{S}">
  <Metadata key="CLOCK_TYPE" value="DIGITAL" />
  <Metadata key="PREVIEW_TIME" value="10:10:42" />
  <UserConfigurations>
    <ColorConfiguration id="accent" displayName="cfg_accent" defaultValue="{os.environ.get("GALET_ACCENT", "sarcelle")}">{options}
    </ColorConfiguration>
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
    C.icons(SLUG, ["pas", "coeur", "nuage", "lune", "pluie", "neige", "orage", "brouillard", "lever", "coucher", "agenda"], 72)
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
             + [(moon_svg(k), 96, 96, f"{d}/lune_{k}.png") for k in range(8)])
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
        "slot_right": {T_: ["Aucun", "None", "4:10 PM", "16:11", "99+"]}, "slot_top": {T_: ["16:11", "4:10 PM", "12 345"]},
    }


def main():
    C.project(SLUG, FONTS, "OFL-outfit.txt", 1, font_id=0x71)
    C.strings(SLUG, STRINGS)
    if "--sans-images" not in sys.argv:
        images()
    for flavor, version in (("format1", 1), ("format2", 2), ("format4", 4)):
        C.watchface(SLUG, flavor, watchface(version))
    C.write(f"{C.face(SLUG)}/textes-longs.json", json.dumps(longest(), ensure_ascii=False, indent=1) + "\n")
    print(f"faces/{SLUG} généré (limite : {LIMIT})")


if __name__ == "__main__":
    main()
