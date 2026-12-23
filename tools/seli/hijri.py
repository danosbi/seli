"""Données hégiriennes du cadran Seli, lues à la source et jamais recopiées à la main (décision du 05/12 au soir).

- Calendrier Umm al-Qura : java.time.chrono.HijrahDate, identique à l'ICU d'Android (ISLAMIC_UMALQURA, que le cadran
  lit) sur les 852 débuts de mois de 1440 à 1510, vérifié le 05/12 sur Wear OS 4 (emulator-5554) et Wear OS 6
  (emulator-5566).
- Noms courts des mois : la ligne « Mois en titre d'un emplacement court » de docs/glossaire.md.

Utilisé par tools/seli/gen_face.py (table des débuts d'année) et tools/wff/lint_faces.py (contrôle jour par jour).
"""
import functools
import os
import re
import shutil
import subprocess
import tempfile

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
GLOSSARY = os.path.join(REPO, "docs", "glossaire.md")

# Années couvertes par la ligne des dates du cadran (2018 à 2088) : vérifiées contre l'ICU des deux émulateurs.
FIRST_YEAR, LAST_YEAR = 1440, 1510

_JAVA_SRC = """
import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;
public class Umm {
  public static void main(String[] a) {
    int y0 = Integer.parseInt(a[0]), y1 = Integer.parseInt(a[1]);
    long from = LocalDate.from(HijrahDate.of(y0, 1, 1)).toEpochDay();
    long to = LocalDate.from(HijrahDate.of(y1 + 1, 1, 1)).toEpochDay();
    StringBuilder out = new StringBuilder();
    for (long e = from; e < to; e++) {
      HijrahDate h = HijrahDate.from(LocalDate.ofEpochDay(e));
      out.append(e).append(' ').append(h.get(ChronoField.YEAR)).append(' ').append(h.get(ChronoField.MONTH_OF_YEAR))
         .append(' ').append(h.get(ChronoField.DAY_OF_MONTH)).append(' ').append(h.get(ChronoField.DAY_OF_YEAR)).append('\\n');
    }
    System.out.print(out);
  }
}
"""


def _java():
    for home in (os.environ.get("JAVA_HOME"), "/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"):
        if home and os.path.exists(os.path.join(home, "bin", "java")):
            return os.path.join(home, "bin", "java")
    found = shutil.which("java")
    if not found:
        raise SystemExit("java introuvable : il faut un JDK 11 ou plus (JAVA_HOME) pour le calendrier Umm al-Qura")
    return found


@functools.lru_cache(maxsize=None)
def days(first=FIRST_YEAR, last=LAST_YEAR):
    """[(jour depuis le 1970-01-01, année, mois, jour, jour de l'année hégiriens)] du 1er Mouharram [first] à la fin de [last]"""
    with tempfile.TemporaryDirectory() as d:
        src = os.path.join(d, "Umm.java")
        with open(src, "w") as f:
            f.write(_JAVA_SRC)
        out = subprocess.run([_java(), src, str(first), str(last)], capture_output=True, text=True, check=True).stdout
    return [tuple(int(v) for v in line.split()) for line in out.splitlines()]


def year_starts(first=FIRST_YEAR, last=LAST_YEAR):
    """{année hégirienne : jour depuis le 1970-01-01 de son 1er Mouharram}, de [first] à [last] + 1"""
    starts = {y: e for e, y, m, d, _ in days(first, last) if m == 1 and d == 1}
    end = days(first, last)[-1][0] + 1
    starts[last + 1] = end
    return starts


@functools.lru_cache(maxsize=None)
def short_months():
    """(12 noms français, 12 noms anglais) : « Mois en titre d'un emplacement court » du glossaire"""
    text = open(GLOSSARY, encoding="utf-8").read()
    m = re.search(r"Mois en titre d'un emplacement court : (.*?)\n\n", text, re.S)
    if not m:
        raise SystemExit("glossaire : ligne « Mois en titre d'un emplacement court » introuvable")
    items = [i.strip() for i in m.group(1).replace("\n", " ").strip().split(", ")]   # « Dhul-H. » : le point est celui de l'abréviation
    if len(items) != 12:
        raise SystemExit(f"glossaire : 12 mois attendus, {len(items)} lus")
    fr, en = [], []
    for i in items:
        a, _, b = i.partition(" / ")
        fr.append(a.strip())
        en.append((b or a).strip())
    return fr, en


def months(lang):
    """12 noms courts des mois hégiriens : glossaire en français et en anglais, tools/seli/langues/*.txt ailleurs"""
    if lang in ("fr", "en"):
        return short_months()[0 if lang == "fr" else 1]
    import langues
    return langues.source(lang)["hijri_months_tiny"].split("|")
