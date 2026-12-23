# -*- coding: utf-8 -*-
"""Sens en français d'un texte affiché par Seli en arabe, turc ou ourdou : retrouve la chaîne par sa forme, puis reprend la
chaîne française de la même clé avec les mêmes valeurs (« ١٠ د » → « 10 min »). Sert au dossier de relecture.

    from sens import Sens ; Sens("ar")("الصلاة القادمة") → "Prochaine prière"   (None : inconnu)
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[2]
SOURCES = ("apps/seli/app/src/main/res", "apps/seli/phone/src/main/res", "faces/seli/app/src/main/res")
DIGITS = str.maketrans("٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹٫٬", "01234567890123456789,\u202f")
MARKS = re.compile("[\u200b-\u200f\u202a-\u202e\u2066-\u2069]")
PARAM = re.compile(r"%(?:\d+\$)?0?\d*[ds]|\^\d|%%")

FR_MONTHS = "janvier février mars avril mai juin juillet août septembre octobre novembre décembre".split()
FR_DAYS = "lundi mardi mercredi jeudi vendredi samedi dimanche".split()
MONTHS = {
    "ar": ["يناير فبراير مارس أبريل مايو يونيو يوليو أغسطس سبتمبر أكتوبر نوفمبر ديسمبر"],
    "tr": ["Ocak Şubat Mart Nisan Mayıs Haziran Temmuz Ağustos Eylül Ekim Kasım Aralık", "Oca Şub Mar Nis May Haz Tem Ağu Eyl Eki Kas Ara"],
    "ur": ["جنوری فروری مارچ اپریل مئی جون جولائی اگست ستمبر اکتوبر نومبر دسمبر"],
}
DAYS = {
    "ar": ["الاثنين الثلاثاء الأربعاء الخميس الجمعة السبت الأحد"],
    "tr": ["Pazartesi Salı Çarşamba Perşembe Cuma Cumartesi Pazar", "Pzt Sal Çar Per Cum Cmt Paz"],
    "ur": ["پیر منگل بدھ جمعرات جمعہ ہفتہ اتوار"],
}


def clean(t):
    return re.sub(r"\s+", " ", MARKS.sub("", t).replace("\u00a0", " ").replace("\u202f", " ")).strip().translate(DIGITS)


def unescape(t):
    t = t.strip()
    if len(t) > 1 and t[0] == t[-1] == '"':
        t = t[1:-1]
    return t.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")


def load(folder):
    """{clé ou clé#élément : texte}"""
    out = {}
    for src in SOURCES:
        p = ROOT / src / folder / "strings.xml"
        if not p.exists():
            continue
        xml = re.sub(r"<!--.*?-->", "", p.read_text(encoding="utf-8"), flags=re.S)
        for kind, name, _, body in re.findall(r'<(string|string-array|plurals) name="([a-z_0-9]+)"([^>]*)>(.*?)</\1>', xml, re.S):
            if kind == "string":
                out.setdefault(name, unescape(body))
            else:
                for i, (q, item) in enumerate(re.findall(r'<item(?: quantity="([a-z]+)")?>(.*?)</item>', body, re.S)):
                    out.setdefault(f"{name}#{q or i}", unescape(item))
    return out


class Sens:
    def __init__(self, code):
        self.code = code
        fr = load("values")
        fr_face = load("values-fr")          # le cadran a l'anglais par défaut
        fr = {**fr_face, **fr}
        fr.update({k: v for k, v in fr_face.items() if k in ("sun_rise", "sun_set", "open_setup", "open_or_install", "get_seli")})
        self.exact, self.shapes = {}, []
        for key, text in load("values-" + code).items():
            mean = fr.get(key)
            if mean is None and "#" in key and key.split("#")[0] + "#other" in fr:
                mean = fr[key.split("#")[0] + "#other"]
            if mean is None or not text:
                continue
            t = clean(text)
            if not PARAM.search(t):
                m = clean(mean)
                known = self.exact.setdefault(t, [])
                if m.lower() not in [k.lower() for k in known]:
                    known.append(m)
                continue
            names, pattern, last = [], "", 0
            for m in PARAM.finditer(t):
                pattern += re.escape(t[last:m.start()])
                last = m.end()
                if m[0] == "%%":
                    pattern += "%"
                    continue
                pattern += "(.+?)"
                n = re.search(r"%(\d+)\$|\^(\d)", m[0])
                names.append(int(n[1] or n[2]) if n else len(names) + 1)
            literal = len(re.sub(r"\W", "", PARAM.sub("", t)))
            self.shapes.append((literal, re.compile(pattern + re.escape(t[last:]) + r"\Z"), names, clean(mean), key))
        self.shapes.sort(key=lambda s: -s[0])
        self.words = {clean(c): "France" for c in ("فرنسا", "Fransa", "فرانس")}
        for table, french in ((MONTHS, FR_MONTHS), (DAYS, FR_DAYS)):
            for names in table[code]:
                self.words.update({clean(w): f for w, f in zip(names.split(), french)})
        for name, table in (("hijri_months", self.words),):
            loc, f = load("values-" + code), fr
            for i in range(12):
                for suffix in ("", "_short", "_tiny"):
                    a, b = loc.get(f"{name}{suffix}#{i}"), f.get(f"{name}{suffix}#{i}")
                    if a and b:
                        table.setdefault(clean(a), clean(b))

    def date(self, t):
        """« الخميس، ٢٤ ديسمبر · 15 رجب 1448 » : mots connus et nombres seulement"""
        out, rest = [], t
        for word in sorted(self.words, key=len, reverse=True):
            rest = re.sub(rf"(?<!\w){re.escape(word)}(?!\w)", lambda m, w=word: f"\0{self.words[w]}\0", rest) if word in rest else rest
        out = "".join(p if i % 2 else p.replace("،", ",") for i, p in enumerate(rest.split("\0")))
        left = "".join(p for i, p in enumerate(rest.split("\0")) if i % 2 == 0)
        return out if "\0" in rest and not re.search(r"[^\W\d_]", left) else None

    def __call__(self, text, depth=0):
        if "\n" in text and depth == 0:
            parts = [self(p) for p in text.split("\n") if p.strip()]
            return "\n".join(parts) if all(parts) else None
        t = clean(text)
        if not t:
            return ""
        if t in KNOWN:
            return t                         # ville, sigle : écrit pareil
        if t in self.exact:
            return self.exact[t][0] if depth else " / ".join(self.exact[t][:3])
        if not re.search(r"[^\W\d_]", t):
            return t                         # heure, nombre, signe
        d = self.date(t)
        if d:
            return d
        if depth > 3:
            return None
        bullet = re.match(r"([•›\-+*]|\d+\.) (.+)", t)
        if bullet:
            inner = self(bullet[2], depth + 1)
            if inner:
                return f"{bullet[1]} {inner}"
        for literal, shape, names, mean, _ in self.shapes:
            m = shape.match(t)
            if not m:
                continue
            values = [self(v, depth + 1) for v in m.groups()]
            if any(v is None for v in values):
                values = [v if v is not None else (g if re.fullmatch(r"[\x20-\u024f°]+", g) else None) for v, g in zip(values, m.groups())]
            if any(v is None for v in values) or (literal == 0 and not any(re.search(r"[^\W\d_]", v or "") for v in values)):
                continue
            by = dict(zip(names, values))
            auto = iter(range(1, 9))

            def put(p):
                if p[0] == "%%":
                    return "%"
                n = re.search(r"%(\d+)\$|\^(\d)", p[0])
                return by.get(int(n[1] or n[2]) if n else next(auto), "")
            return PARAM.sub(put, mean)
        for sep in (" · ", ". ", " : ", ": ", ", ", "، ", " "):
            if sep in t and sep != " ":
                parts = [self(p, depth + 1) for p in t.split(sep)]
                if all(p is not None for p in parts):
                    return sep.replace("،", ",").join(parts)
                head, tail = (self(p, depth + 1) for p in t.split(sep, 1))      # la fin peut être une seule chaîne
                if head is not None and tail is not None:
                    return head + sep.replace("،", ",") + tail
        if self.code != "tr" and re.fullmatch(r"[\x20-\u024f°∞©]+", t):
            return t                         # ville, sigle, adresse : écrit pareil
        return None


KNOWN = {"Seli", "Paris", "OK", "Paris, FR", "FR", "US", "HT", "UOIF", "+", "Moonsighting Committee"}

if __name__ == "__main__":
    import json
    import sys
    s = Sens(sys.argv[1])
    unknown = {}
    total = 0
    for f in sorted(p for d in sys.argv[2:] for p in pathlib.Path(d).glob("*.json")):
        for e in json.loads(f.read_text(encoding="utf-8") or "[]"):
            total += 1
            if s(e["texte"]) is None:
                unknown.setdefault(e["texte"], []).append(f.stem)
    print(total, "textes,", len(unknown), "sans traduction")
    for t, where in unknown.items():
        print("·", t.replace("\n", " ⏎ ")[:150], "|", where[0])
