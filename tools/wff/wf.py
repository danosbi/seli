"""Valider et construire un cadran WFF de ce dépôt (repris de cadrans-montres/tools/wf.py, version unique WFF 1).

Usage : python3 tools/wff/wf.py validate seli     (validateur officiel + expressions + ressources)
        python3 tools/wff/wf.py build seli        (APK de debug)
        Aiguilles et Galet : les trois paliers (WFF 1, 2 et 4) à chaque fois.
"""
import glob
import os
import re
import subprocess
import sys

import paths as _P


def xml_of(slug, version=1):
    return os.path.join(_P.face(slug), "app/src", _P.PALIERS[version], "res/raw/watchface.xml")


def official(xml, version=1):
    """Validateur officiel github.com/google/watchface : True si PASSED."""
    jar = _P.ensure_spec()
    r = subprocess.run([f"{_P.JAVA_HOME}/bin/java", "-jar", jar, str(version), xml], capture_output=True, text=True)
    out = (r.stdout + r.stderr).strip().splitlines()
    ok = any("PASSED" in l for l in out)
    if not ok:
        for l in out:
            if "WARNING: " in l and ("restricted" in l or "native" in l or "System::load" in l):
                continue
            print("   XSD ✗", l[:300])
    return ok


def validate(slug, version=1):
    xml = xml_of(slug, version)
    ok_xsd = official(xml, version)
    r = subprocess.run([sys.executable, os.path.join(os.path.dirname(__file__), "check_expr.py"), xml, str(version)],
                       capture_output=True, text=True)
    lines = r.stdout.strip().splitlines()
    print(f"   v{version} · validateur officiel : {'PASSED' if ok_xsd else 'ÉCHEC'} · " + (lines[0].split(" : ", 1)[-1] if lines else r.stderr[-300:]))
    for l in lines[1:]:
        print(l)
    res = os.path.join(_P.face(slug), "app/src/main/res")

    def has(sub, name, exts):
        return any(os.path.exists(f"{res}/{sub}/{name}.{e}") for e in exts)

    txt = open(xml).read()
    missing = []
    for name in set(re.findall(r'resource="([a-z0-9_]+)"', txt)):
        if not (has("drawable-nodpi", name, ("png", "webp")) or has("font", name, ("ttf",)) or has("drawable", name, ("png", "webp", "xml"))):
            missing.append(name)
    for fam in set(re.findall(r'family="([a-z0-9_]+)"', txt)):
        if fam != "SYNC_TO_DEVICE" and not has("font", fam, ("ttf",)):
            missing.append("police " + fam)
    strings = "".join(open(p).read() for p in glob.glob(f"{res}/values/*.xml"))
    for k in set(re.findall(r'displayName="([a-z0-9_]+)"', txt)) | set(re.findall(r'(?:screenReaderText|text)="@string/([a-z0-9_]+)"', txt)):
        if f'name="{k}"' not in strings:
            missing.append("texte " + k)
    print("   ressources manquantes :", missing or "aucune")
    return ok_xsd and r.returncode == 0 and not missing


def build(slug):
    d = _P.face(slug)
    r = subprocess.run(["./gradlew", "-q", "assembleDebug"], cwd=d, env=_P.env(), capture_output=True, text=True)
    if r.returncode:
        print(r.stdout[-1500:], r.stderr[-2500:])
        return False
    for apk in sorted(glob.glob(os.path.join(d, "app/build/outputs/apk/**/*-debug.apk"), recursive=True)):
        print(f"   APK : {apk} ({os.path.getsize(apk) // 1024} Ko)")
    return True


if __name__ == "__main__":
    cmd, slug = sys.argv[1], sys.argv[2]
    ok = all([validate(slug, v) for v in _P.paliers(slug)]) if cmd == "validate" else build(slug)
    sys.exit(0 if ok else 1)
