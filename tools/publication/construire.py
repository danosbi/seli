#!/usr/bin/env python3
"""Construit et contrôle les trois bundles à envoyer sur la Play Console (rien n'est publié).

  python3 tools/publication/construire.py               tests, Lint, bundles, contrôles
  python3 tools/publication/construire.py --sans-tests  bundles et contrôles seulement
  python3 tools/publication/construire.py --production  comme le premier, mais refuse un réglage de test interne

Sortie : out/publication/seli-montre-<version>-<code>.aab, seli-telephone-<version>-<code>.aab et
seli-cadran-<version>-<code>.aab (ignorés par git). Codes (règle du 12/12, publication.md 5 ter) : montre = base × 10 + 1,
téléphone = base × 10, cadran = base (base = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF).
Signature : ~/.seli/signing.properties (créé par creer_cle.sh) ; sans lui, les bundles sortent non signés et le script
le dit (code de retour 2). Code 1 : un contrôle a échoué, ne pas envoyer.
"""
import os
import re
import shutil
import subprocess
import sys
import zipfile

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(REPO, "out", "publication")
JAVA_HOME = subprocess.run(["/usr/libexec/java_home", "-v", "25"], capture_output=True, text=True, check=True).stdout.strip()
ENV = {**os.environ, "JAVA_HOME": JAVA_HOME}
FORBIDDEN = ("INTERNET", "ACCESS_BACKGROUND_LOCATION", "ACCESS_FINE_LOCATION", "USE_EXACT_ALARM",
             "ACTIVITY_RECOGNITION", "BODY_SENSORS")


def run(args, cwd):
    print("→", " ".join(args), f"({os.path.relpath(cwd, REPO)})", flush=True)
    subprocess.run(args, cwd=cwd, env=ENV, check=True)


def version():
    text = open(os.path.join(REPO, "apps/seli/app/build.gradle.kts")).read()
    name = re.search(r'SELI_VERSION = "(\d+\.\d+\.\d+)"', text).group(1)
    a, b, c = map(int, name.split("."))
    return name, a * 10_000 + b * 100 + c


def signer(aab):
    """Propriétaire du certificat de signature du bundle, ou None s'il n'est pas signé.

    Lu dans META-INF avec openssl : « keytool -printcert » du JDK 25 plante sur un Mac en français.
    """
    with zipfile.ZipFile(aab) as z:
        block = next((n for n in z.namelist() if re.fullmatch(r"META-INF/[^/]+\.(RSA|EC|DSA)", n)), None)
        if block is None:
            return None
        der = z.read(block)
    subprocess.run([f"{JAVA_HOME}/bin/jarsigner", "-verify", aab], capture_output=True, check=True)
    r = subprocess.run(["openssl", "pkcs7", "-inform", "DER", "-print_certs", "-noout"], input=der,
                       capture_output=True, check=True)
    m = re.search(r"subject\s*=\s*(.+)", r.stdout.decode())
    return m.group(1).strip() if m else "certificat illisible"


def compass_journal():
    """Journal de la boussole (COMPASS_JOURNAL) : seulement pour le test interne."""
    return "val COMPASS_JOURNAL = true" in open(os.path.join(REPO, "apps/seli/app/build.gradle.kts")).read()


def main():
    if compass_journal() and "--production" in sys.argv:
        sys.exit("ÉCHEC : journal de la boussole actif. Mettre COMPASS_JOURNAL = false dans apps/seli/app/build.gradle.kts.")
    app, face = os.path.join(REPO, "apps/seli"), os.path.join(REPO, "faces/seli")
    if "--sans-tests" not in sys.argv:
        run(["./gradlew", "--console=plain", "-q", "test", "lintRelease"], app)
        run(["./gradlew", "--console=plain", "-q", "lintRelease"], face)
        run([sys.executable, "tools/wff/wf.py", "validate", "seli"], REPO)
        run([sys.executable, "tools/wff/lint_faces.py", "seli"], REPO)
        run([sys.executable, "tools/wff/test_messages.py"], REPO)
        run([sys.executable, "tools/seli/check_play_listing.py"], REPO)
    run(["./gradlew", "--console=plain", "-q", "bundleRelease"], app)
    run(["./gradlew", "--console=plain", "-q", "bundleRelease"], face)

    name, base = version()
    os.makedirs(OUT, exist_ok=True)
    failed, unsigned = [], False
    bundles = (
        ("montre", os.path.join(app, "app/build/outputs/bundle/release/app-release.aab"), "tech.bagaly.seli", base * 10 + 1),
        ("telephone", os.path.join(app, "phone/build/outputs/bundle/release/phone-release.aab"), "tech.bagaly.seli", base * 10),
        ("cadran", os.path.join(face, "app/build/outputs/bundle/release/app-release.aab"), "tech.bagaly.watchface.seli", base),
    )
    for slug, built, package, code in bundles:
        aab = os.path.join(OUT, f"seli-{slug}-{name}-{code}.aab")
        shutil.copy(built, aab)
        with zipfile.ZipFile(aab) as z:
            names = z.namelist()
            manifest = z.read("base/manifest/AndroidManifest.xml")
            resources = z.read("base/resources.pb")
        bad = [p for p in FORBIDDEN if f"android.permission.{p}".encode() in manifest]
        dex = [n for n in names if n.endswith(".dex")]
        who = signer(aab)
        checks = {
            f"paquet {package}": package.encode() in manifest,
            f"version {name} ({code})": name.encode() in manifest and str(code).encode() in manifest,
            "aucune permission interdite": not bad,
            "non débogable": b"debuggable" not in manifest,
            "sans code (.dex)" if slug == "cadran" else "avec code": bool(dex) == (slug != "cadran"),
        }
        if slug != "cadran":
            libs = {n.split("/")[2] for n in names if n.startswith("base/lib/")}
            checks["64 bits (arm64-v8a)"] = not libs or "arm64-v8a" in libs
            # Lue seulement par les services Google : sans elle (réduction des ressources), la montre et le téléphone
            # ne se trouvent plus en release (res/raw/keep.xml, 13/12 ; relevé de Temps visible du 15/12).
            checks["capacité Wear gardée (android_wear_capabilities)"] = b"android_wear_capabilities" in resources
        if slug == "telephone":
            # Écran tactile exigé : sans lui, le Play Store proposait Seli à des box TV (1.0.4).
            checks["écran tactile exigé"] = b"android.hardware.touchscreen" in manifest
        print(f"\n{os.path.relpath(aab, REPO)} · {os.path.getsize(aab) / 1e6:.1f} Mo")
        for label, ok in checks.items():
            print("  ok " if ok else "  ✗  ", label)
            if not ok:
                failed.append(f"{slug} : {label}")
        if who is None:
            unsigned = True
            print("  ✗   NON SIGNÉ : lancer d'abord bash tools/publication/creer_cle.sh")
        elif not re.search(r"CN\s*=\s*Seli\b", who, re.I) or "Bagaly Tech" not in who:
            failed.append(f"{slug} : signé avec une autre clé que celle de Seli ({who})")
            print("  ✗   mauvaise clé :", who)
        else:
            print("  ok  signé :", who)
    symbols = os.path.join(app, "phone/build/outputs/native-debug-symbols/release/native-debug-symbols.zip")
    if os.path.exists(symbols):
        target = os.path.join(OUT, f"seli-telephone-{name}-native-debug-symbols.zip")
        shutil.copy(symbols, target)
        print("\nSymboles de débogage à importer avec le bundle du téléphone :", os.path.relpath(target, REPO))
    else:
        print("\nSymboles de débogage natifs : aucun (bibliothèques de Google livrées sans, docs/mep-1.0.md, section 3)")
    if compass_journal():
        print("\nTEST INTERNE SEULEMENT : journal de la boussole actif (COMPASS_JOURNAL).")
    if failed:
        sys.exit("\nÉCHEC, ne pas envoyer : " + " ; ".join(failed))
    if unsigned:
        print("\nTout est bon, sauf la signature.")
        sys.exit(2)
    print("\nPrêt à envoyer sur la Play Console :", os.path.relpath(OUT, REPO))


if __name__ == "__main__":
    main()
