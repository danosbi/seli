#!/usr/bin/env python3
"""Mesures d'un cadran.

  python3 tools/cadrans/mesures.py veille <maximum %> capture.png…   part des pixels allumés dans le rond de l'écran
  python3 tools/cadrans/mesures.py memoire <cadran>                  test de mémoire officiel de Google Play, chaque palier
  python3 tools/cadrans/mesures.py dex <cadran>                      0 .dex dans les trois bundles de publication (non signés)

Pixel allumé : une des trois couleurs dépasse 10 sur 255 (le noir d'un écran AMOLED est éteint).
"""
import glob
import os
import re
import subprocess
import sys
import zipfile

from PIL import Image

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "wff"))
import paths as P  # noqa: E402


def lit(path):
    im = Image.open(path).convert("RGB")
    w, h = im.size
    r, px, on, n = w / 2, im.load(), 0, 0
    for y in range(h):
        for x in range(w):
            if (x + .5 - r) ** 2 + (y + .5 - r) ** 2 <= r * r:
                n += 1
                on += max(px[x, y]) > 10
    return 100 * on / n


def gradle(slug, *tasks):
    subprocess.run(["./gradlew", "-q", *tasks], cwd=P.face(slug), env=P.env(), check=True)


def memory(slug):
    jar = f"{P.SPEC}/play-validations/memory-footprint/build/libs/memory-footprint.jar"
    ok = True
    gradle(slug, "assembleDebug")
    with open(f"{P.face(slug)}/app/build.gradle.kts", encoding="utf-8") as build:
        formats = re.findall(r'create\("format(\d)"\)', build.read())
    for v in formats:
        apk = f"{P.face(slug)}/app/build/outputs/apk/format{v}/debug/app-format{v}-debug.apk"
        r = subprocess.run([f"{P.JAVA_HOME}/bin/java", "-jar", jar, "--watch-face", apk, "--schema-version", str(v), "--ambient-limit-mb", "10",
                            "--active-limit-mb", "100", "--apply-v1-offload-limitations", "--estimate-optimization"], capture_output=True, text=True)
        out = (r.stdout + r.stderr).strip()
        good = r.returncode == 0 and "FAIL" not in out
        ok &= good
        print(f"format{v} : {'PASSÉ' if good else 'ÉCHEC'}\n   " + "\n   ".join(out.splitlines()[-4:]))
    return ok


def dex(slug):
    gradle(slug, "bundleRelease")
    ok = True
    for aab in sorted(glob.glob(f"{P.face(slug)}/app/build/outputs/bundle/*Release/*.aab")):
        n = sum(x.endswith(".dex") for x in zipfile.ZipFile(aab).namelist())
        ok &= n == 0
        print(f"{os.path.basename(aab)} : {n} .dex, {os.path.getsize(aab) // 1024} Ko")
    return ok


if __name__ == "__main__":
    kind, *args = sys.argv[1:]
    if kind == "veille":
        top, good = float(args[0]), True
        for p in args[1:]:
            v = lit(p)
            good &= v < top
            print(f"{'ok ' if v < top else 'NON'} {v:5.1f} %  {p}")
    else:
        good = {"memoire": memory, "dex": dex}[kind](args[0])
    sys.exit(0 if good else 1)
