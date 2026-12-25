"""Test de la règle 9 de lint_faces (messages jamais en morceaux, BC91) : elle passe sur le cadran actuel et échoue sur
le cadran d'avant BC91 et sur des cadrans exprès cassés.

Usage : python3 tools/wff/test_messages.py
"""
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import messages  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(REPO, "faces", "seli", "app", "src", "main", "res")
FONTS = os.path.join(RES, "font")
XML = os.path.join(RES, "raw", "watchface.xml")
# Dernier cadran avant BC91 (commit a4136a5 du 06/12) : message centré, coupé par la colonne de droite (captures du
# 06/12, « Open / to se », « Open or / Se »).
AVANT_BC91 = "a4136a5"


def issues(xml_text, res=RES):
    scene = ET.fromstring(xml_text).find("Scene")
    return messages.check(scene, FONTS, res)[0]


def main():
    ok = True
    current = open(XML).read()

    def expect(name, found, want_fail, needle=""):
        nonlocal ok
        hit = [m for _, m in found if needle in m]
        good = bool(hit) if want_fail else not found
        ok &= good
        print(f"{'ok ' if good else 'ÉCHEC'}  {name} : {len(found)} remarque(s)" + (f", ex. {hit[0]}" if hit else ""))

    expect("cadran actuel", issues(current), False)

    old = subprocess.run(["git", "-C", REPO, "show", f"{AVANT_BC91}:faces/seli/app/src/main/res/raw/watchface.xml"],
                         capture_output=True, text=True, check=True).stdout
    # le cadran d'avant BC91 avec ses propres textes (« install_app » a disparu depuis)
    with tempfile.TemporaryDirectory(prefix="seli-messages-") as old_res:
        for folder in ("values", "values-fr"):
            os.makedirs(os.path.join(old_res, folder), exist_ok=True)
            txt = subprocess.run(["git", "-C", REPO, "show", f"{AVANT_BC91}:faces/seli/app/src/main/res/{folder}/strings.xml"],
                                 capture_output=True, text=True, check=True).stdout
            open(os.path.join(old_res, folder, "strings.xml"), "w").write(txt)
        old_issues = issues(old, old_res)
    expect("cadran d'avant BC91 : la colonne de droite coupe « Ouvrez Seli pour configurer »",
           old_issues, True, "open_setup » (actif")
    expect("cadran d'avant BC91 : la colonne de droite coupe « Ouvrez ou installez Seli »",
           old_issues, True, "open_or_install » (actif")

    # colonne de droite sans son cache : son texte passe sur l'emblème
    no_mask = re.sub(r'(<Group name="droite" [^>]*>)<Group name="cache_droite1" .*?</PartDraw></Group></Group></Group></Group>', r"\1", current, count=1, flags=re.S)
    assert no_mask != current
    expect("colonne de droite sans cache", issues(no_mask), True, "msg_embleme")

    # caches de l'anneau trop étroits (fond noir et dégradé, BC93) : ils laissent voir un bout du message « sans donnée »
    narrow = re.sub(r'<Group name="cache_noir" .*?<Group name="cache_actif" .*?</Group>',
                    lambda m: m.group(0).replace('width="278"', 'width="100"').replace('width="280"', 'width="100"'), current, count=1, flags=re.S)
    assert narrow != current
    expect("cache de l'anneau trop étroit", issues(narrow), True, "slot_ring")

    # message en police plus grande : il ne tient plus en deux lignes de la colonne
    big = current.replace('<Font family="hanken_grotesk_semibold" weight="SEMI_BOLD" size="18"', '<Font family="hanken_grotesk_semibold" weight="SEMI_BOLD" size="24"')
    assert big != current
    expect("message trop grand pour la colonne", issues(big), True, "ne tient pas")

    # message de la colonne de gauche descendu sur la ligne du compte à rebours
    low = re.sub(r'(<Group name="a_configurer" [^>]*>.*?<PartText x="0" y=")3(")', r"\g<1>30\2", current, count=1, flags=re.S)
    assert low != current
    expect("message sur la ligne du compte à rebours", issues(low), True, "slot_countdown")

    print("\nRÈGLE 9 :", "OK" if ok else "ÉCHEC")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
