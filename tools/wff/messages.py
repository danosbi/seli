"""Règle 9 de lint_faces : aucun message du cadran ne peut apparaître en morceaux (BC91, décision du 06/12 au soir).

Messages vérifiés : chaque PartText au texte fixe du cadran (« @string/… » : « Ouvrez Seli pour configurer »,
« Ouvrez ou installez Seli », « Lever du soleil »…) et chaque groupe dont le nom commence par « msg_ » (dessin à
garder entier, comme l'emblème de Seli).

Pourquoi un message apparaît en morceaux (essais du 05 et du 06/12 sur Wear OS 6) :
- un emplacement déclaré APRÈS le message dessine par-dessus, et en WFF v1 aucun emplacement ne connaît les données
  d'un autre : n'importe quelle appli peut s'y trouver, ou rien ;
- un cache qui ne recouvre qu'une partie du message en laisse voir le reste ;
- Wear OS 6 rogne le dessin d'un emplacement à sa zone (BoundingBox…) ;
- un texte trop long pour sa boîte est coupé par « … ».

Pour chaque message M, en mode actif puis en veille (où il est visible) :
  R1. M dessiné par un emplacement : M reste dans la zone de cet emplacement.
  R2. Tout élément d'un emplacement dessiné après M, qui peut être affiché en même temps que M et dont la boîte touche
      celle de M, doit être un cache opaque qui le recouvre en entier. Sinon, il faut qu'un tel cache soit dessiné avant
      lui chaque fois qu'il l'est (même branche ou branche englobante du même emplacement). Le contenu d'un emplacement
      est jugé au pire : boîte entière du texte, n'importe quel fournisseur. Les éléments fixes hors des emplacements
      (heure, batterie…) sont les mêmes dans tous les cas et se vérifient sur les captures.
  R3. Le texte tient dans sa boîte, dans chaque langue : coupure aux espaces (les espaces insécables tiennent
      ensemble), au plus maxLines lignes, hauteur des lignes comprise.

Le cas « anneau et colonne de gauche sur Vide » et les cas a, b, c de la planche (colonne de droite = Seli, une autre
appli, vide ou sans donnée) sont tous des combinaisons de branches : R2 les couvre toutes à la fois.
"""
import os
import xml.etree.ElementTree as ET

import polices

POS = {"PartText", "PartImage", "PartDraw", "PartAnimatedImage", "DigitalClock", "ComplicationSlot", "Group"}
DRAW = {"PartText", "PartImage", "PartDraw", "PartAnimatedImage", "DigitalClock"}
PASS = {"Condition", "Compare", "Default", "Complication", "BooleanConfiguration", "BooleanOption",
        "ListConfiguration", "ListOption"}
BRANCH = {"Compare", "Default", "Complication", "BooleanOption", "ListOption"}
MODES = ("actif", "veille")


def _num(v, d=0.0):
    try:
        return float(v)
    except (TypeError, ValueError):
        return d


def _alpha(el, mode):
    """alpha de l'élément lui-même dans ce mode (None : inconnu, piloté par une expression)"""
    a = _num(el.get("alpha"), 255)
    for v in el.findall("Variant"):
        if mode == "veille" and v.get("mode") == "AMBIENT" and v.get("target") == "alpha":
            a = _num(v.get("value"), 255)
    if any(t.get("target") == "alpha" for t in el.findall("Transform")):
        return None
    return a


def _shift(el, mode, key):
    val = _num(el.get(key))
    for v in el.findall("Variant"):
        if mode == "veille" and v.get("mode") == "AMBIENT" and v.get("target") == key:
            val = _num(v.get("value"), val)
    return val


class Node:
    def __init__(self, el, parents, order):
        self.el, self.parents, self.order = el, parents, order      # parents : de la scène au parent direct
        self.slot = next((p for p in reversed(parents) if p.tag == "ComplicationSlot"), None)
        if el.tag == "ComplicationSlot":
            self.slot = None

    def chain(self):
        return self.parents + [self.el]

    def rect(self, mode):
        """boîte absolue (x0, y0, x1, y1). Un élément que déplace une expression prend, dans ce sens-là seulement,
        l'étendue de son parent (x ou largeur → toute la largeur du parent ; y ou hauteur → toute sa hauteur)."""
        x = y = 0.0
        box = None
        for p in self.chain():
            if p.tag not in POS:
                continue
            px, py = x + _shift(p, mode, "x"), y + _shift(p, mode, "y")
            w, h = _num(p.get("width"), 450), _num(p.get("height"), 450)
            mine = (px, py, px + w, py + h)
            if p is self.el and box is not None:
                moved = {t.get("target") for t in p.findall("Transform")}
                if moved & {"x", "width"}:
                    mine = (box[0], mine[1], box[2], mine[3])
                if moved & {"y", "height"}:
                    mine = (mine[0], box[1], mine[2], box[3])
            x, y, box = px, py, mine
        return box

    def visible(self, mode):
        for p in self.chain():
            a = _alpha(p, mode)
            if a is not None and a <= 0:
                return False
        return True

    def bounding(self):
        """zone de l'emplacement qui dessine cet élément, en coordonnées absolues"""
        if self.slot is None:
            return None
        sx, sy = _num(self.slot.get("x")), _num(self.slot.get("y"))
        for tag in ("BoundingBox", "BoundingOval", "BoundingRoundBox"):
            b = self.slot.find(tag)
            if b is not None:
                x, y = sx + _num(b.get("x")), sy + _num(b.get("y"))
                return (x, y, x + _num(b.get("width")), y + _num(b.get("height")))
        return (sx, sy, sx + _num(self.slot.get("width")), sy + _num(self.slot.get("height")))


def _nodes(scene):
    out = []

    def walk(el, parents):
        for ch in el:
            if ch.tag in POS or ch.tag in PASS:
                out.append(Node(ch, parents, len(out)))
                walk(ch, parents + [ch])
    walk(scene, [scene])
    return out


def _inter(a, b):
    return min(a[2], b[2]) - max(a[0], b[0]) > 0.5 and min(a[3], b[3]) - max(a[1], b[1]) > 0.5


def _contains(outer, inner, tol=0.5):
    return (outer[0] <= inner[0] + tol and outer[1] <= inner[1] + tol
            and outer[2] >= inner[2] - tol and outer[3] >= inner[3] - tol)


def _opaque(color):
    c = (color or "").lstrip("#")
    return len(c) == 8 and c[:2].upper() == "FF"


def _transparent(color):
    c = (color or "").lstrip("#")
    return len(c) == 8 and c[:2] == "00"


def _shapes(node):
    return [s for s in node.el if s.tag in ("Rectangle", "RoundRectangle", "Ellipse", "Arc", "Line")]


def _is_transparent(node):
    if node.el.tag != "PartDraw":
        return False
    shapes = _shapes(node)
    return bool(shapes) and all(
        (s.find("Fill") is not None and _transparent(s.find("Fill").get("color")) and s.find("Stroke") is None)
        for s in shapes)


def _mask_rect(node, mode):
    """rectangle opaque peint par ce PartDraw (cache), en coordonnées absolues, ou None"""
    if node.el.tag != "PartDraw":
        return None
    r = node.rect(mode)
    for s in _shapes(node):
        f = s.find("Fill")
        if s.tag == "Rectangle" and f is not None and _opaque(f.get("color")) and not s.findall("Transform"):
            x, y = r[0] + _num(s.get("x")), r[1] + _num(s.get("y"))
            return (x, y, x + _num(s.get("width")), y + _num(s.get("height")))
    return None


# Encre d'une ligne de texte autour de sa ligne de base, en parts de la taille : majuscules au-dessus, virgule ou jambage
# au-dessous. Une boîte de texte est plus haute que cela (interligne) : deux lignes voisines s'y touchent sans se toucher.
INK_ABOVE, INK_BELOW, BASELINE = 0.78, 0.22, 0.37


def _shape_box(shape):
    """(gauche, haut, droite, bas) d'une forme dans son PartDraw ; None si une expression la déplace ou l'agrandit"""
    if {t.get("target") for t in shape.findall("Transform")} - {"startAngle", "endAngle"} or shape.tag == "Line":
        return None
    w, h = _num(shape.get("width")), _num(shape.get("height"))
    x, y = _num(shape.get("x")), _num(shape.get("y"))
    if shape.tag == "Arc":
        x, y = _num(shape.get("centerX")) - w / 2, _num(shape.get("centerY")) - h / 2
    return x, y, x + w, y + h


def _ink(node, rect):
    """partie de [rect] où l'élément peut laisser de l'encre : la ligne d'un texte droit d'une seule ligne, les formes fixes
    d'un PartDraw ; la boîte entière dans tous les autres cas"""
    if node.el.tag == "PartText":
        text = node.el.find("Text")
        sizes = [_num(f.get("size")) for f in node.el.iter("Font")]
        if text is None or not sizes or int(text.get("maxLines") or 1) > 1:
            return rect
        baseline = (rect[1] + rect[3]) / 2 + BASELINE * max(sizes)
        return (rect[0], max(rect[1], baseline - INK_ABOVE * max(sizes)), rect[2], min(rect[3], baseline + INK_BELOW * max(sizes)))
    boxes = [_shape_box(shape) for shape in _shapes(node)]
    if node.el.tag != "PartDraw" or not boxes or None in boxes:
        return rect
    lefts, tops, rights, bottoms = zip(*boxes)
    edge = max([_num(stroke.get("thickness"), 1) / 2 for stroke in node.el.iter("Stroke")], default=0)
    # Jamais plus grand que le PartDraw : un arc au bord de l'écran appartient à un cercle qui en sort largement.
    return (max(rect[0], rect[0] + min(lefts) - edge), max(rect[1], rect[1] + min(tops) - edge),
            min(rect[2], rect[0] + max(rights) + edge), min(rect[3], rect[1] + max(bottoms) + edge))


def _touches(node, message, mode):
    """l'encre de l'élément peut-elle toucher celle du message ? (un arc : seulement sa couronne)"""
    r = node.rect(mode)
    rm = _ink(message, message.rect(mode))
    if r is None or not _inter(_ink(node, r), rm):
        return False
    arcs = [s for s in _shapes(node) if s.tag == "Arc"]
    if node.el.tag == "PartDraw" and arcs and len(arcs) == len(_shapes(node)):
        for a in arcs:
            cx, cy = r[0] + _num(a.get("centerX")), r[1] + _num(a.get("centerY"))
            rad = _num(a.get("width")) / 2
            st = a.find("Stroke")
            t = _num(st.get("thickness"), 1) / 2 + 1 if st is not None else 1
            far = max(((px - cx) ** 2 + (py - cy) ** 2) ** 0.5 for px in (rm[0], rm[2]) for py in (rm[1], rm[3]))
            nx, ny = min(max(cx, rm[0]), rm[2]), min(max(cy, rm[1]), rm[3])
            near = ((nx - cx) ** 2 + (ny - cy) ** 2) ** 0.5
            if far >= rad - t and near <= rad + t:
                return True
        return False
    return True


def _exclusive(a, b):
    """deux éléments dans des branches différentes d'une même Condition, d'un même emplacement ou d'un même réglage"""
    ca, cb = a.chain(), b.chain()
    i = 0
    while i < min(len(ca), len(cb)) and ca[i] is cb[i]:
        i += 1
    if i >= len(ca) or i >= len(cb):
        return False
    return ca[i].tag in BRANCH and cb[i].tag in BRANCH


def _always_with(k, e):
    """K est dessiné chaque fois que E l'est : toutes les branches qui mènent à K mènent aussi à E"""
    ce = set(map(id, e.chain()))
    return all(id(p) in ce for p in k.parents if p.tag in BRANCH)


def _strings(res_dir):
    out = {}
    for lang, folder in (("en", "values"), ("fr", "values-fr"), ("ar", "values-ar"), ("tr", "values-tr"), ("ur", "values-ur")):
        p = os.path.join(res_dir, folder, "strings.xml")
        if os.path.exists(p):
            for s in ET.parse(p).getroot().findall("string"):
                out.setdefault(s.get("name"), {})[lang] = (s.text or "").replace("\\'", "'")
    return out


def _lines(font, text, width):
    lines, cur = [], ""
    for word in text.split(" "):
        cand = f"{cur} {word}" if cur else word
        if not cur or font.getlength(cand) <= width:
            cur = cand
        else:
            lines.append(cur)
            cur = word
    lines.append(cur)
    return lines


def _label(node):
    el = node.el
    name = el.get("name")
    if el.tag == "PartText":
        f = el.find(".//Font")
        return f"« {(f.text or '').strip()} »" + (f" ({name})" if name else "")
    return f"« {name} »"


def check(scene, fonts_dir, res_dir):
    issues = []
    nodes = _nodes(scene)
    strings = _strings(res_dir)

    def is_message(n):
        if n.el.tag == "Group" and (n.el.get("name") or "").startswith("msg_"):
            return True
        if n.el.tag == "PartText":
            f = n.el.find(".//Font")
            return f is not None and (f.text or "").strip().startswith("@string/")
        return False

    messages = [n for n in nodes if is_message(n)]
    for m in messages:
        inside = set(id(x) for x in m.el.iter())
        for mode in MODES:
            if not m.visible(mode):
                continue
            rm = m.rect(mode)
            # R1 : dans la zone de son emplacement
            b = m.bounding()
            if b is not None and not _contains(b, rm):
                issues.append(("BLOQUANT", f"message {_label(m)} ({mode}) dépasse la zone de son emplacement : "
                                           f"Wear OS 6 le coupe ({rm} hors de {b})"))
            # R2 : rien d'un emplacement ne le recouvre en partie
            for e in nodes:
                if (e.order <= m.order or id(e.el) in inside or e.el.tag not in DRAW or e.slot is None
                        or _exclusive(m, e) or not e.visible(mode) or _is_transparent(e)):
                    continue
                if not _touches(e, m, mode):
                    continue
                mr = _mask_rect(e, mode)
                if mr is not None and _contains(mr, rm):
                    continue
                hidden = any(
                    k.order > m.order and k.order < e.order and k.slot is e.slot and k.el.tag == "PartDraw"
                    and k.visible(mode) and _always_with(k, e) and not _exclusive(k, m)
                    and (_mask_rect(k, mode) is not None and _contains(_mask_rect(k, mode), rm))
                    for k in nodes)
                if hidden:
                    continue
                what = (e.el.get("name") or e.el.tag)
                slot = e.slot.get("displayName")
                issues.append(("BLOQUANT", f"message {_label(m)} ({mode}, {tuple(round(v) for v in rm)}) : "
                                           f"« {what} » de l'emplacement {slot} peut le recouvrir en partie"))
            # R3 : le texte tient dans sa boîte
            if m.el.tag == "PartText":
                f = m.el.find(".//Font")
                key = f.text.strip()[len("@string/"):]
                fp = os.path.join(fonts_dir, f.get("family") + ".ttf")
                txt = m.el.find("Text")
                max_lines = int(txt.get("maxLines") or 1) if txt is not None else 1
                if os.path.exists(fp) and key in strings:
                    font = polices.Police(fp, _num(f.get("size")))
                    asc, desc = font.getmetrics()
                    w, h = rm[2] - rm[0], rm[3] - rm[1]
                    for lang, t in strings[key].items():
                        ls = _lines(font, t, w)
                        widest = max(font.getlength(x) for x in ls)
                        if len(ls) > max_lines or widest > w + 0.5 or len(ls) * (asc + desc) > h + 2:
                            issues.append(("BLOQUANT", f"message « {t} » ({lang}, {mode}) ne tient pas dans sa boîte "
                                                       f"{w:.0f}×{h:.0f} : {len(ls)} ligne(s) pour {max_lines}, "
                                                       f"la plus large {widest:.0f} px"))
    return issues, len(messages)
