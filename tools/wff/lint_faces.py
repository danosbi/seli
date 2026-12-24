"""Testeur statique des cadrans WFF v1 (copié de cadrans-montres/tools/lint_faces.py et adapté à Seli :
textes au pire cas propres à chaque emplacement de complication, interdits [STEP_COUNT] / [HEART_RATE]).
Usage : python3 tools/wff/lint_faces.py [seli] [--captures DOSSIER]
 — cherche les familles de bugs rencontrées :
 1. éléments (en partie) hors de leur groupe parent → coupés / invisibles (bug de la ligne d'infos de Léon)
 2. zones tactiles (Launch) trop grandes ou qui se chevauchent (bug Segment/Encre)
 3. réglages (Configuration) présents plusieurs fois dans la scène (bug du vert d'Atelier)
 4. conditions : pour chaque <Condition>, au plus une branche vraie, sur une grille d'états (heure, minute, batterie, pas, cœur, jour…)
 5. textes : largeur dans le pire cas (valeurs extrêmes, jours/mois les plus longs FR/EN/DE) vs largeur de la boîte et bord rond de l'écran
 6. éléments hors de l'écran rond (coins), images déformées (ratio image ≠ ratio de la boîte)
 8. Seli, ligne des dates du repli (calendrier hégirien, décision du 05/12 au soir) : texte attendu pour chaque jour de
    la table (FR et EN), centrage de la boîte (≤ 2 px), largeur ; avec --captures DOSSIER, centre de l'encre de la ligne
    mesuré sur chaque capture PNG du dossier (échec au-delà de 2 px)
 9. messages du cadran jamais en morceaux (BC91, 06/12 au soir) : voir tools/wff/messages.py
10. TalkBack (BC100, 09/12) : aucune DigitalClock (chaque horloge devient une zone lue, parfois mal placée, sans
    ScreenReader possible) ; chaque zone de toucher (Group avec Launch) a son ScreenReader (sinon « Raccourci vers
    l'appli » ou « BATTERY_STATUS ») ; chaque chaîne d'un ScreenReader utilise tous ses paramètres, en « %n$s »
    (un paramètre sauté ou un « %d » donne « Error ») ; aucun ScreenReader parlant dans une branche (Default,
    Compare, branche d'emplacement : Wear OS 4 l'expose même inactive, collé en haut à gauche ; BC101)
11. nombres : jamais de « %d » rempli par une fonction (clamp, floor…) : le moteur de Wear OS 4 plante quand la montre écrit
    ses nombres en chiffres orientaux (« NumberFormatException: ٠ », 23/12) ; écrire « %s »
12. arabe et ourdou, texte sur deux lignes (maxLines="2") : si tout tient sur une ligne, le moteur pose les mots de gauche à
    droite, donc dans le désordre (essai du 23/12, Wear OS 4) : tout lier par des espaces insécables.
13. emplacement de complication : pas de zone de toucher (Launch) directement dans une branche Default. Même inactive, elle
    remplace l'action de l'appli choisie (Galet, Wear OS 6, 24/12) ; dans une branche Compare, non.
"""
import paths as _P   # chemins (voir tools/wff/paths.py)
import messages as _M  # règle 9 (voir tools/wff/messages.py)
import polices
import re, sys, math, itertools, json, os
import xml.etree.ElementTree as ET
from PIL import Image, ImageFont
ARGS = sys.argv[1:]
CAPTURES = None
if "--captures" in ARGS:
    i = ARGS.index("--captures"); CAPTURES = ARGS[i + 1]; del ARGS[i:i + 2]
FACES = ARGS or _P.FACES
S, C = 450, 225
PART = {"PartText", "PartImage", "PartDraw", "PartAnimatedImage", "DigitalClock", "AnalogClock", "ComplicationSlot", "Group"}
CFG = {"ListConfiguration", "BooleanConfiguration", "ColorConfiguration"}

def f(v, default=0.0):
    try: return float(v)
    except (TypeError, ValueError): return default

# ---------- évaluation des expressions WFF (sous-ensemble utilisé par nos cadrans)
FUN = {"textLength": lambda s: len(str(s)), "subText": lambda s, a, b: str(s)[int(a):int(b)], "clamp": lambda x, a, b: max(a, min(b, x)), "floor": math.floor, "ceil": math.ceil, "round": round, "abs": abs, "pow": pow}
def to_py(expr, env):
    e = expr.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    e = re.sub(r"\[([A-Z0-9_.]+)\]", lambda m: repr(env.get(m.group(1), 0)), e)
    e = e.replace("&&", " and ").replace("||", " or ")
    e = re.sub(r"!(?!=)", " not ", e)
    return e
def ev(expr, env):
    return eval(to_py(expr, env), {"__builtins__": {}}, FUN)

WEATHER_KEYS = ("WEATHER.IS_AVAILABLE", "WEATHER.IS_ERROR", "WEATHER.CONDITION", "WEATHER.IS_DAY", "WEATHER.TEMPERATURE", "WEATHER.CHANCE_OF_PRECIPITATION")
def weather_states():
    """grille réduite pour les conditions qui lisent la météo (v2+) : toutes les conditions météo × quelques heures"""
    for avail, err, cond, day, temp, h in itertools.product((0, 1), (0, 1), range(0, 16), (0, 1), (-12, 0, 24, 41), (0, 7, 13, 19, 23)):
        st = next(states_at(h, 30, 80, 50, 72, 4))
        st.update({"WEATHER.IS_AVAILABLE": avail, "WEATHER.IS_ERROR": err, "WEATHER.CONDITION": cond, "WEATHER.IS_DAY": day,
                   "WEATHER.TEMPERATURE": temp, "WEATHER.CHANCE_OF_PRECIPITATION": 40})
        yield st
def states_at(h, m, batt, steps_pct, hr, dow):
    yield {"HOUR_0_23": h, "HOUR_0_11": h % 12, "HOUR_1_12": (h % 12) or 12, "MINUTE": m, "SECOND": 30, "BATTERY_PERCENT": batt,
           "STEP_PERCENT": steps_pct, "STEP_COUNT": steps_pct * 100, "STEP_GOAL": 10000, "HEART_RATE": hr, "DAY_OF_WEEK": dow, "DAY": 28,
           "HOUR_0_23_MINUTE": h * 60 + m, "HOUR_0_11_MINUTE": (h % 12) * 60 + m, "UNREAD_NOTIFICATION_COUNT": 3, "DAY_OF_YEAR": 332,
           "MOON_PHASE_POSITION": 10, "MOON_PHASE_TYPE": 2, "WEATHER.IS_AVAILABLE": 0}
def states():
    for h, m, batt, steps_pct, hr, dow in itertools.product(range(24), (0, 1, 4, 5, 29, 30, 34, 35, 59), (0, 5, 15, 16, 20, 21, 100), (0, 50, 99, 100, 150), (0, 72), (1, 2, 4, 6, 7)):
        yield {"HOUR_0_23": h, "HOUR_0_11": h % 12, "HOUR_1_12": (h % 12) or 12, "MINUTE": m, "SECOND": 30, "BATTERY_PERCENT": batt,
               "STEP_PERCENT": steps_pct, "STEP_COUNT": steps_pct * 100, "HEART_RATE": hr, "DAY_OF_WEEK": dow, "DAY": 28,
               "HOUR_0_23_MINUTE": h * 60 + m, "HOUR_0_11_MINUTE": (h % 12) * 60 + m, "UNREAD_NOTIFICATION_COUNT": 3, "DAY_OF_YEAR": 332,
               "MOON_PHASE_POSITION": 10, "WEATHER.IS_AVAILABLE": 0}

def lint(face, flavor=None):
    """flavor None = V1 (src/main) ; "format2" / "format4" = XML du palier (src/<flavor>/res/raw)"""
    path = f"{_P.face(face)}/app/src/{flavor or 'main'}/res/raw/watchface.xml"
    tree = ET.parse(path); root = tree.getroot(); scene = root.find("Scene")
    issues = []
    # 0. interdits du projet Seli (CLAUDE.md) : ni pas ni cœur lus directement (permissions santé)
    raw = open(path).read()
    for banned in ("[STEP_COUNT]", "[STEP_PERCENT]", "[HEART_RATE]"):
        if banned in raw: issues.append(("BLOQUANT", f"expression interdite {banned} (passer par un emplacement de complication)"))
    # 3. configurations dupliquées dans la scène (même id utilisé par plusieurs éléments de config)
    cfg_count = {}
    for el in scene.iter():
        if el.tag in CFG: cfg_count[el.get("id")] = cfg_count.get(el.get("id"), 0) + 1
    for k, n in cfg_count.items():
        if n > 1: issues.append(("BLOQUANT", f"réglage « {k} » présent {n} fois dans la scène"))
    # parcours géométrique
    taps = []
    def walk(el, ox, oy, pw, ph, ancestors):
        for ch in el:
            if ch.tag in PART:
                x, y, w, h = f(ch.get("x")), f(ch.get("y")), f(ch.get("width"), pw), f(ch.get("height"), ph)
                ax, ay = ox + x, oy + y
                name = ch.get("name") or ch.tag
                # 1. dépasse du parent ?
                if ch.tag != "Group" or True:
                    over = (x < -0.5 and ch.tag not in ("PartImage",)) or y < -0.5 or x + w > pw + 0.5 or y + h > ph + 0.5
                    if over and not (ch.tag == "PartImage" and ancestors and ancestors[-1] == "Group" and pw == S):
                        out_area = max(0, x + w - pw) * h + max(0, y + h - ph) * w + max(0, -x) * h + max(0, -y) * w
                        if out_area > 0.15 * w * h:
                            issues.append(("BLOQUANT" if out_area > 0.6 * w * h else "IMPORTANT",
                                           f"{ch.tag} « {name} » ({x:.0f},{y:.0f} {w:.0f}×{h:.0f}) dépasse son parent {pw:.0f}×{ph:.0f} → coupé à {100 * out_area / (w * h):.0f} %"))
                # 2. zones tactiles
                # « cache… » : place d'un emplacement caché par un réglage ; son toucher est neutralisé, il peut en chevaucher un autre
                if ch.find("Launch") is not None and not name.startswith("cache"):
                    taps.append((name, ax, ay, w, h))
                    if w * h > 0.2 * S * S: issues.append(("BLOQUANT", f"zone tactile « {name} » couvre {100 * w * h / (S * S):.0f} % de l'écran"))
                    # revue d'experts : au moins ~40 dp de côté (80 px sur un écran 450) pour viser au doigt
                    if min(w, h) < 80: issues.append(("IMPORTANT", f"zone tactile « {name} » trop petite ({w:.0f}×{h:.0f} px, minimum 80 px de côté)"))
                # 6. hors de l'écran rond (texte uniquement, coins de la boîte de texte réelle évalués en 5)
                walk(ch, ax, ay, w, h, ancestors + [ch.tag])
            elif ch.tag in ("Condition", "Compare", "Default", "ListOption", "BooleanOption", "Complication") or ch.tag in CFG:
                walk(ch, ox, oy, pw, ph, ancestors + [ch.tag])
    walk(scene, 0, 0, S, S, [])
    for (n1, x1, y1, w1, h1), (n2, x2, y2, w2, h2) in itertools.combinations(taps, 2):
        ix = max(0, min(x1 + w1, x2 + w2) - max(x1, x2)); iy = max(0, min(y1 + h1, y2 + h2) - max(y1, y2))
        # même rectangle : une seule zone, répétée dans des branches qui s'excluent (toucher des messages de Seli,
        # décision du 05/12 au soir)
        same = max(abs(x1 - x2), abs(y1 - y2), abs(w1 - w2), abs(h1 - h2)) < 0.5
        if ix * iy > 0 and not same and not (n1 == n2 or n1.rsplit("_", 1)[0] == n2.rsplit("_", 1)[0] and n1[:4] in ("tapb", "taph") and n1[:4] == n2[:4]):
            issues.append(("IMPORTANT", f"zones tactiles « {n1} » et « {n2} » se chevauchent"))
    # 4. exclusivité des conditions
    nconds, bad = 0, 0
    for cond in scene.iter("Condition"):
        exprs = {e.get("name"): e.text for e in cond.find("Expressions")}
        comps = [c.get("expression") for c in cond.findall("Compare")]
        if len(comps) < 2: continue
        nconds += 1; seen = set()
        grid = weather_states() if any("WEATHER." in (exprs[c] or "") for c in comps) else states()
        for st in grid:
            try: hits = [c for c in comps if ev(exprs[c], st)]
            except Exception as ex: issues.append(("IMPORTANT", f"expression non évaluable : {exprs} ({ex})")); break
            if len(hits) > 1:
                key = tuple(hits)
                if key not in seen and len(seen) < 3:
                    seen.add(key); issues.append(("IMPORTANT", f"conditions simultanément vraies {hits} (ex. {st['HOUR_0_23']}h{st['MINUTE']:02d}, batt {st['BATTERY_PERCENT']} %, pas {st['STEP_PERCENT']} %, jour {st['DAY_OF_WEEK']})"))
                bad += 1
    # 5. textes au pire cas
    fonts_dir = f"{_P.face(face)}/app/src/main/res/font/"
    WORST = {"[DAY_OF_WEEK_F]": ["Wednesday", "mercredi", "Donnerstag"], "[DAY_OF_WEEK_S]": ["Wed", "mer.", "Do."], "[MONTH_S]": ["Sep", "sept.", "Sept."],
             "[MONTH_F]": ["September", "septembre"], "[DAY]": ["28"], "[STEP_COUNT]": ["99999"], "[HEART_RATE]": ["188"], "[BATTERY_PERCENT]": ["100"],
             "[COMPLICATION.TEXT]": ["18:42"], "[UNREAD_NOTIFICATION_COUNT]": ["9"],
             # heure écrite en textes (cadran Seli, BC100 : plus de DigitalClock)
             "[SECOND]": ["58"], "[MINUTE]": ["58"], "[HOUR_0_23]": ["20"], "[HOUR_1_12]": ["10"]}
    # textes les plus longs que l'appli Seli envoie à chaque emplacement (displayName du ComplicationSlot)
    SLOT_WORST = {
        "slot_next": {"[COMPLICATION.TEXT]": ["≈ 12:59 PM", "≈ 23:59"], "[COMPLICATION.TITLE]": ["Joumou\'a", "Chourouq", "Jumu'ah"]},
        "slot_following": {"[COMPLICATION.TEXT]": ["≈ 12:59 PM", "≈ 23:59"], "[COMPLICATION.TITLE]": ["Joumou'a", "Chourouq", "Jumu'ah"]},
        "slot_countdown": {"[COMPLICATION.TEXT]": ["Chourouq dans 10 h 59", "Joumou'a dans 10 h 59", "Sunrise in 10h 59m"]},
        "slot_special": {"[COMPLICATION.TEXT]": ["Ramadan · jour 26 · ce soir : nuit impaire", "10 premiers jours de Dhou al-hijja",
                                                "Demain : Mawlid (naissance du Prophète ﷺ)", "First ten days of Dhu al-Hijjah",
                                                "Ramadan · J29 · Aïd demain ?", "Demain : Jour d'Arafat", "Achoura dans 7 jours",
                                                "Ramadan · jour 29 · Aïd demain ?", "Demain : 10 premiers jours de Dhou al-hijja",
                                                "Tomorrow: Mawlid (birth of the Prophet ﷺ)", "Ramadan dans 14 jours", "Ramadan · jour 13"]},
        "slot_hijri": {"[COMPLICATION.TEXT]": ["30 Dhou al-qi'da 1448", "30 Mouharram 1449", "30 Dhu al-Qi'dah 1448"]},
        "slot_steps": {"[COMPLICATION.TEXT]": ["99999"]},
    }
    # cadrans payants : leurs textes les plus longs, {displayName : {"[COMPLICATION.TEXT]": [...]}}
    extra = f"{_P.face(face)}/textes-longs.json"
    if os.path.exists(extra): SLOT_WORST = dict(SLOT_WORST, **json.load(open(extra, encoding="utf-8")))
    def walk_text(el, ox, oy, pw, ph, slot=None, maxlen=None):
        for ch in el:
            if ch.tag == "ComplicationSlot": slot = ch.get("displayName")
            mm = re.search(r"_max(\d+)$", ch.get("name") or "")
            if mm: maxlen = int(mm.group(1))     # groupe réservé aux textes courts (choisi par textLength)
            if ch.tag in PART:
                x, y, w, h = f(ch.get("x")), f(ch.get("y")), f(ch.get("width"), pw), f(ch.get("height"), ph)
                curved = ch.find("TextCircular")
                if curved is not None:
                    # Texte courbe : comparer sa longueur à celle de son arc, à mi-hauteur des lettres
                    size = f(curved.find("Font").get("size"))
                    fnt = polices.Police(fonts_dir + curved.find("Font").get("family") + ".ttf", int(size))
                    arc = math.radians(f(curved.get("endAngle")) - f(curved.get("startAngle"))) * (f(curved.get("width")) / 2 - size / 2)
                    for t in SLOT_WORST.get(slot, {}).get("[COMPLICATION.TEXT]", []):
                        if fnt.getlength(t) > arc: issues.append(("IMPORTANT", f"texte courbe « {t} » ({fnt.getlength(t):.0f} px) plus long que son arc ({arc:.0f} px)"))
                elif ch.tag == "PartText":
                    font_el = ch.find(".//Font")
                    fam, size = font_el.get("family"), f(font_el.get("size"))
                    fp = fonts_dir + fam + ".ttf"
                    if os.path.exists(fp):
                        fnt = polices.Police(fp, int(size))
                        tpl = font_el.find(".//Template")
                        cands = []
                        if tpl is None:
                            raw = (font_el.text or "").strip()
                            # @string/… : le vrai texte, dans les cinq langues
                            cands = sorted(set(_M._strings(os.path.dirname(os.path.dirname(fp))).get(raw[8:], {}).values())) if raw.startswith("@string/") else [raw]
                        else:
                            params = [p.get("expression") for p in tpl.findall("Parameter")]
                            base = (tpl.text or "")
                            worst = dict(WORST, **SLOT_WORST.get(slot, {}))
                            vals = [worst.get(p, ["188"]) if p.startswith("[") and p.endswith("]") and p.count("[") == 1 else ["23"] for p in params]
                            for combo in itertools.product(*vals):
                                t = base
                                for v in combo: t = re.sub(r"%(0?\d*)[sd]", v, t, count=1)
                                cands.append(t.replace("%%", "%"))
                        if ch.find(".//Upper") is not None or font_el.find("Upper") is not None: cands = [c.upper() for c in cands]
                        if maxlen: cands = [c for c in cands if len(c) <= maxlen] or cands[:0]
                        txt_el = ch.find(".//Text")
                        if txt_el is not None and txt_el.get("isAutoSize") == "TRUE":
                            cands = []          # v3+ : la montre réduit le texte pour qu'il tienne dans sa boîte
                        lines = int(txt_el.get("maxLines") or 1) if txt_el is not None else 1
                        if lines > 1:
                            # texte sur plusieurs lignes : chaque ligne doit tenir (marge de 10 % pour la coupure aux mots)
                            for t in cands:
                                tw = fnt.getlength(t)
                                if re.search("[\u0620-\u06ff]", t) and " " in t and tw <= w * 1.12:
                                    # règle 12 : le moteur pose les mots de gauche à droite sur une même ligne. Marge de 12 % :
                                    # la montre dessine l'arabe et l'ourdou environ 8 % moins large que cette mesure (ourdou, veille, 23/12)
                                    issues.append(("BLOQUANT", f"texte « {t} » : tient sur une ligne ({tw:.0f} px sur {w:.0f}) d'un texte à {lines} lignes, ses mots seraient dans le désordre : lier par des espaces insécables")); break
                                long = max(t.split(" "), key=fnt.getlength)
                                if fnt.getlength(long) > w:
                                    issues.append(("IMPORTANT", f"morceau « {long} » ({fnt.getlength(long):.0f} px) plus large que la ligne ({w:.0f} px)")); break
                                if tw > w * lines * 0.9:
                                    issues.append(("IMPORTANT", f"texte « {t} » ({tw:.0f} px) trop long pour {lines} lignes de {w:.0f} px à ({ox + x:.0f},{oy + y:.0f})")); break
                            cands = []
                        for t in cands:
                            tw = fnt.getlength(t)
                            if tw > w + 1: issues.append(("IMPORTANT", f"texte « {t} » ({tw:.0f} px) plus large que sa boîte ({w:.0f} px) à ({ox + x:.0f},{oy + y:.0f})")); break
                            align = (ch.find(".//Text").get("align") or "START")
                            x0 = ox + x + (0 if align == "START" else (w - tw) / 2 if align == "CENTER" else w - tw)
                            for cx_, cy_ in ((x0, oy + y + h * 0.25), (x0 + tw, oy + y + h * 0.25), (x0, oy + y + h * 0.8), (x0 + tw, oy + y + h * 0.8)):
                                if math.hypot(cx_ - C, cy_ - C) > 218:
                                    issues.append(("IMPORTANT", f"texte « {t} » sort de l'écran rond près de ({cx_:.0f},{cy_:.0f})")); break
                            else: continue
                            break
                walk_text(ch, ox + x, oy + y, w, h, slot, maxlen)
            elif ch.tag in ("Condition", "Compare", "Default", "ListOption", "BooleanOption", "Complication") or ch.tag in CFG:
                walk_text(ch, ox, oy, pw, ph, slot, maxlen)
    walk_text(scene, 0, 0, S, S)
    # 6b. images déformées
    dr = f"{_P.face(face)}/app/src/main/res/drawable-nodpi/"
    drf = None
    for el in scene.iter("PartImage"):
        img = el.find("Image"); res = img.get("resource") if img is not None else None
        src_png = next((d + res + ".png" for d in (drf, dr) if d and res and os.path.exists(d + res + ".png")), None)
        if res and not res.startswith("[") and src_png:
            iw, ih = Image.open(src_png).size; w, h = f(el.get("width")), f(el.get("height"))
            if w and h and abs(iw / ih - w / h) > 0.05: issues.append(("MINEUR", f"image « {res} » {iw}×{ih} affichée en {w:.0f}×{h:.0f} (déformée)"))
    # 8. ligne des dates en calendrier hégirien (Seli)
    issues += date_line(scene, fonts_dir)
    # 10. TalkBack (BC100)
    issues += numbers(scene)
    issues += default_launches(scene)
    issues += talkback(scene, f"{_P.face(face)}/app/src/main/res")
    # 9. messages jamais en morceaux (BC91)
    msg_issues, n_msg = _M.check(scene, fonts_dir, f"{_P.face(face)}/app/src/main/res")
    print(f"   messages : {n_msg} vérifiés (actif et veille)")
    issues += msg_issues
    # 7. animations présentes dans le projet mais absentes du cadran (bug d'injection)
    xml_txt = open(path).read()
    for fn in os.listdir(dr) + (os.listdir(drf) if drf and os.path.isdir(drf) else []):
        if fn.endswith(".webp") and f'resource="{fn[:-5]}"' not in xml_txt:
            issues.append(("IMPORTANT", f"animation « {fn} » présente mais jamais utilisée dans le cadran"))
    return issues, nconds

def numbers(scene):
    """Règle 11 : « %d » et fonction dans le même paramètre (voir l'en-tête)."""
    out = set()
    for t in scene.iter("Template"):
        for spec, prm in zip(re.findall(r"%(?!%)[0-9$]*([a-z])", (t.text or "").replace("%%", "")), t.findall("Parameter")):
            if spec == "d" and re.search(r"[a-zA-Z]+\(", prm.get("expression")):
                out.add(f"« {t.text.strip()} » : « %d » rempli par « {prm.get('expression')[:60]} » plante en chiffres orientaux, écrire « %s »")
    return [("BLOQUANT", m) for m in sorted(out)]


def default_launches(scene):
    """Règle 13 : zones de toucher dans la branche par défaut d'un emplacement (voir l'en-tête)."""
    found = []

    def search(element, slot, branch):
        for child in element:
            if child.tag == "Launch" and slot and branch == "Default":
                found.append((slot, element.get("name")))
            inner_slot = child.get("displayName") if child.tag == "ComplicationSlot" else slot
            search(child, inner_slot, child.tag if child.tag in ("Compare", "Default") else branch)
    search(scene, None, None)
    return [("BLOQUANT", f"emplacement {slot} : la zone de toucher « {zone} » est dans une branche Default, elle remplace l'action "
                         "de l'appli choisie même quand elle est cachée ; la mettre dans une branche Compare") for slot, zone in found]


def talkback(scene, res):
    """Règle 10 : zones lues par TalkBack (voir l'en-tête)."""
    import re
    issues = []
    for _ in scene.iter("DigitalClock"):
        issues.append(("IMPORTANT", "DigitalClock : zone TalkBack non maîtrisable, écrire l'heure en PartText (BC100)")); break
    strings = {}
    for folder in ("values", "values-fr", "values-ar", "values-tr", "values-ur"):
        p = f"{res}/{folder}/strings.xml"
        if os.path.exists(p):
            for el in ET.parse(p).getroot().iter("string"):
                strings.setdefault(el.get("name"), []).append((folder, el.text or ""))
    for g in scene.iter("Group"):
        if g.find("Launch") is not None and g.find("ScreenReader") is None:
            issues.append(("IMPORTANT", f"zone de toucher « {g.get('name')} » sans ScreenReader (TalkBack)"))
    # Wear OS 4 expose une zone lue placée dans une branche même inactive, collée en haut à gauche : d'abord vu dans une
    # branche Default, puis dans des Compare et des branches d'emplacement après une mise à jour (BC101, 09/12 sur
    # 5554). Dans une branche, seule une chaîne vide (zone muette, retirée de TalkBack) est sûre.
    def branch_readers(el, inside):
        for ch in el:
            here = inside or ch.tag in ("Condition", "Compare", "Default", "Complication", "ListOption", "BooleanOption")
            if ch.tag == "ScreenReader" and inside and any((t or "").strip() for _, t in strings.get(ch.get("stringId"), [])):
                yield ch.get("stringId")
            yield from branch_readers(ch, here)
    for sid in sorted(set(branch_readers(scene, False))):
        issues.append(("IMPORTANT", f"ScreenReader « {sid} » dans une branche : Wear OS 4 la lit même inactive, en haut à gauche (chaîne vide seulement)"))
    for sr in scene.iter("ScreenReader"):
        n = len(sr.findall("Parameter")); sid = sr.get("stringId")
        if sid not in strings:
            issues.append(("BLOQUANT", f"ScreenReader : chaîne « {sid} » absente")); continue
        for folder, text in strings[sid]:
            used = sorted({int(i) for i in re.findall(r"%(\d+)\$s", text)})
            bad = re.findall(r"%(?!\d+\$s)(?!%)", text)
            if bad or used != list(range(1, n + 1)):
                issues.append(("IMPORTANT", f"ScreenReader « {sid} » ({folder}) : « {text} » doit utiliser %1$s à %{n}$s"))
    return issues


DATE_BAND = (133, 161)          # ligne des dates du cadran Seli, en px d'un écran de 450
GAP_MAX = 2.0


def date_line(scene, fonts_dir):
    """8. Lignes en calendrier hégirien : chaque jour de la table Umm al-Qura (java.time, identique à l'ICU de la montre),
    texte attendu (date grégorienne de Python, noms courts du glossaire), boîte centrée, texte qui tient."""
    found = []
    def walk(el, ox, oy):
        for ch in el:
            if ch.tag in PART:
                x, y, w, h = f(ch.get("x")), f(ch.get("y")), f(ch.get("width")), f(ch.get("height"))
                loc = ch.find("Localization")
                if ch.tag == "PartText" and loc is not None and loc.get("calendar") == "ISLAMIC_UMALQURA" and (ch.get("name") or "").startswith(("ligne_dates_", "hegirien_seul_")):
                    found.append((ch, ox + x, oy + y, w, h))
                walk(ch, ox + x, oy + y)
            elif ch.tag in ("Condition", "Compare", "Default", "ListOption", "BooleanOption", "Complication") or ch.tag in CFG:
                walk(ch, ox, oy)
    walk(scene, 0, 0)
    if not found: return []
    sys.path.insert(0, os.path.join(_P.REPO, "tools", "seli"))
    import datetime, hijri, gen_face
    out = []
    langs, done = {}, set()
    for el, ax, ay, w, h in found:
        name = el.get("name"); lang = name.rsplit("_", 1)[1]; full = name.startswith("ligne_dates_")
        langs.setdefault(lang, set()).add(full)
        key = (name, ET.tostring(el), ax, ay)
        if key in done: continue           # même ligne dans plusieurs branches de l'emplacement
        done.add(key)
        txt = el.find("Text"); font_el = el.find(".//Font"); tpl_el = font_el.find("Template")
        if (txt.get("align") or "START") != "CENTER": out.append(("IMPORTANT", f"ligne des dates « {name} » : alignement {txt.get('align')} au lieu de CENTER")); continue
        gap = ax + w / 2 - C
        if abs(gap) > GAP_MAX: out.append(("IMPORTANT", f"ligne des dates « {name} » : boîte décentrée de {gap:+.1f} px"))
        fnt = polices.Police(fonts_dir + font_el.get("family") + ".ttf", f(font_el.get("size")))
        params = [p_.get("expression") for p_ in tpl_el.findall("Parameter")]
        # BC92 (07/12) : une seule ligne, jamais rendue invisible par une transparence calculée (deux lignes qui
        # s'excluaient par transparence se sont affichées superposées sur Wear OS 4)
        if not full: out.append(("IMPORTANT", f"« {name} » : seconde ligne des dates (une seule ligne depuis BC92)")); continue
        if el.findall("Transform"): out.append(("IMPORTANT", f"« {name} » : transparence ou position calculée sur la ligne des dates (BC92)"))
        days_, months = gen_face.GREG_NAMES[lang]
        hm = hijri.months(lang)
        widest, bad = (0, ""), None
        table = hijri.days()                 # chaque jour de la table (2018 à 2088)
        for e, hy, hmo, hd, hdoy in table:
            g = datetime.date(1970, 1, 1) + datetime.timedelta(e)
            env = {"YEAR": hy, "MONTH": hmo, "DAY": hd, "DAY_OF_YEAR": hdoy, "DAY_OF_WEEK": (e + 4) % 7 + 1}
            vals = [ev(p_, env) for p_ in params]
            it = iter(vals)
            got = re.sub(r"%[sd]", lambda m: (str(int(next(it))) if m.group(0) == "%d" else str(next(it))), tpl_el.text or "")
            got = got.replace(gen_face.ZWSP, "")
            want = f"{days_[env['DAY_OF_WEEK'] - 1]} {g.day} {months[g.month - 1]} · {hd} {hm[hmo - 1]} {hy}"
            if got != want and bad is None: bad = (g, got, want)
            tw = fnt.getlength(got)
            if tw > widest[0]: widest = (tw, got)
        if bad: out.append(("IMPORTANT", f"« {name} » le {bad[0]} : « {bad[1]} » au lieu de « {bad[2]} »"))
        tw, t = widest
        if tw > w: out.append(("IMPORTANT", f"« {name} » : « {t} » ({tw:.0f} px) plus large que sa boîte ({w:.0f} px)"))
        half, yy = tw / 2, ay + h * 0.8
        if math.hypot(half, yy - C) > 218 or math.hypot(half, ay + h * 0.25 - C) > 218:
            out.append(("IMPORTANT", f"« {name} » : « {t} » sort de l'écran rond"))
        print(f"   ligne des dates « {name} » : {len(table)} jours vérifiés, boîte centrée à {gap:+.1f} px, "
              f"plus longue « {t} » {tw:.0f}/{w:.0f} px")
    for lang, kinds in langs.items():
        if True not in kinds: out.append(("IMPORTANT", f"ligne des dates {lang} : il manque la ligne complète"))
    if CAPTURES:
        out += captured_gaps(CAPTURES)
    return out


def captured_gaps(folder):
    """centre de l'encre de la ligne des dates sur chaque capture : écart au centre de l'écran ≤ 2 px"""
    out, n = [], 0
    for fn in sorted(os.listdir(folder)):
        if not fn.endswith(".png"): continue
        im = Image.open(os.path.join(folder, fn)).convert("RGB"); W, H = im.size
        if W != H: continue
        sc = W / S; y0, y1 = int(DATE_BAND[0] * sc), int(DATE_BAND[1] * sc)
        px = im.load()
        xs = [x for x in range(int(52 * sc), int(398 * sc)) if any(sum(px[x, yy]) / 3 > 120 for yy in range(y0, y1))]
        if not xs: out.append(("IMPORTANT", f"capture {fn} : aucune ligne des dates")); continue
        n += 1
        gap = ((xs[0] + xs[-1] + 1) / 2 - W / 2) / sc
        if abs(gap) > GAP_MAX: out.append(("IMPORTANT", f"capture {fn} : ligne des dates décentrée de {gap:+.1f} px"))
    print(f"   captures : {n} lignes des dates mesurées dans {folder}")
    return out


total = 0
TARGETS = [(face, None if v == 1 else _P.PALIERS[v]) for face in FACES for v in _P.paliers(face)]
for face, flavor in TARGETS:
    iss, nc = lint(face, flavor)
    uniq = []
    for i in iss:
        if i not in uniq: uniq.append(i)
    total += sum(1 for s_, _ in uniq if s_ != "MINEUR")
    print(f"\n=== {face} {flavor or 'format1'} — {nc} conditions vérifiées sur {len(list(states()))} états · {len(uniq)} remarque(s)")
    for s_, m in uniq[:25]: print(f"  [{s_}] {m}")
print("\nTOTAL bloquants + importants :", total)
sys.exit(1 if total else 0)
