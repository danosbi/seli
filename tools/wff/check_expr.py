"""Vérifie les expressions WFF d'un watchface.xml contre la liste OFFICIELLE (validateur Google, VersionRegistry.kt) :
fonctions autorisées + arité + version, sources de données (météo comprise) et version ≤ celle du cadran.
Usage : python3 check_expr.py <watchface.xml> <version WFF>"""
import paths as _P   # chemins (voir tools/wff/paths.py)
import re, sys
import xml.etree.ElementTree as ET
REG = _P.REGISTRY
src = open(REG).read()
funcs = {}            # nom{arité} → version minimale
for m in re.finditer(r'"(\w+)\{(\d+)\}" to VersionRange\((\d+)', src): funcs[(m.group(1), int(m.group(2)))] = int(m.group(3))
names = {n for n, _ in funcs}
sources = {m.group(1): int(m.group(2)) for m in re.finditer(r'"([A-Z0-9_.{}a-z]+)" to VersionRange\((\d+)', src) if m.group(1).isupper() or "{index}" in m.group(1)}
# données disponibles dans une <Complication> (doc officielle : reference/wear-os/wff/complication/complication)
COMPLICATION = {"TEXT", "TITLE", "MONOCHROMATIC_IMAGE", "MONOCHROMATIC_IMAGE_AMBIENT", "SMALL_IMAGE", "SMALL_IMAGE_AMBIENT", "IMAGE_STYLE",
                "PHOTO_IMAGE", "RANGED_VALUE_VALUE", "RANGED_VALUE_MIN", "RANGED_VALUE_MAX", "RANGED_VALUE_COLORS", "RANGED_VALUE_COLORS_INTERPOLATE",
                "GOAL_PROGRESS_VALUE", "GOAL_PROGRESS_TARGET_VALUE", "GOAL_PROGRESS_COLORS", "GOAL_PROGRESS_COLORS_INTERPOLATE",
                "WEIGHTED_ELEMENTS_COLORS", "WEIGHTED_ELEMENTS_WEIGHTS", "WEIGHTED_ELEMENTS_BACKGROUND_COLOR"}
VERSION = int(sys.argv[2]) if len(sys.argv) > 2 else 1
doc = ET.parse(sys.argv[1])
exprs = []
for el in doc.iter():
    if el.tag == "Expression": exprs.append(("Expression", el.text or ""))
    for att in ("value", "expression"):
        v = el.get(att)
        if v and el.tag in ("Transform", "Parameter", "Compare", "Gyro"): exprs.append((el.tag, v))
    for att in ("color", "tintColor", "colors"):          # v4 : couleurs calculées (colorRgb…)
        v = el.get(att)
        if v and "(" in v: exprs.append((el.tag + "@" + att, v))


def args_count(e, start):
    """nombre d'arguments de l'appel dont la parenthèse ouvrante est en e[start]"""
    depth, n, empty = 0, 1, True
    for ch in e[start:]:
        if ch == "(": depth += 1
        elif ch == ")":
            depth -= 1
            if depth == 0: return 0 if empty else n
        elif ch == "," and depth == 1: n += 1
        elif depth >= 1 and not ch.isspace(): empty = False
    return n


errors = set()
for tag, e in exprs:
    for m in re.finditer(r'\b([a-zA-Z]\w*)\s*\(', e):
        name = m.group(1)
        if name not in names: errors.add(f"fonction inconnue : {name}()"); continue
        k = (name, args_count(e, m.end() - 1))
        if k not in funcs: errors.add(f"{name}() avec {k[1]} argument(s) : arité inconnue")
        elif funcs[k] > VERSION: errors.add(f"{name}() demande la version {funcs[k]} (cadran en v{VERSION})")
    for s in re.findall(r'\[([A-Z0-9_.]+)\]', e):
        if s.startswith("COMPLICATION."):
            if s.split(".", 1)[1] not in COMPLICATION: errors.add(f"donnée de complication inconnue : [{s}]")
            continue
        if s.startswith(("CONFIGURATION.", "STATE.", "REFERENCE.")): continue
        key = re.sub(r"\.\d+", ".{index}", s)
        if key not in sources: errors.add(f"source inconnue : [{s}]")
        elif sources[key] > VERSION: errors.add(f"[{s}] demande la version {sources[key]} (cadran en v{VERSION})")
label = sys.argv[1].split("/faces/")[-1] if "/faces/" in sys.argv[1] else sys.argv[1]
print(f"{label} : {len(exprs)} expressions vérifiées, {len(errors)} erreur(s)")
for e in sorted(errors): print("   ✗", e)
# rappels
for tag, e in exprs:
    # numéro du jour servant d'indice (subText d'une liste de noms, ligne des dates de Seli) : pas d'avertissement
    if "[DAY_OF_WEEK]" in e and tag == "Parameter" and "subText(" not in e: print("   ⚠ [DAY_OF_WEEK] affiché comme texte : c'est un NUMÉRO (1–7) → utiliser [DAY_OF_WEEK_F] ou _S")
txt = open(sys.argv[1]).read()
if "[WEATHER." in txt and "[WEATHER.IS_AVAILABLE]" not in txt:
    print("   ✗ la météo est lue sans tester [WEATHER.IS_AVAILABLE]"); sys.exit(1)
sys.exit(1 if errors else 0)
