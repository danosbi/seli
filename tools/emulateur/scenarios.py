#!/usr/bin/env python3
"""Place l'émulateur de Seli à une date du calendrier pour tester le Ramadan et les jours spéciaux.

Usage :
  python3 tools/emulateur/scenarios.py liste                 les scénarios disponibles
  python3 tools/emulateur/scenarios.py cadran                remet le cadran Seli (après un redémarrage, voir plus bas)
  python3 tools/emulateur/scenarios.py tuile                 ajoute la tuile Seli et l'affiche
  python3 tools/emulateur/scenarios.py tuile retirer         retire du carrousel toutes les tuiles Seli
  python3 tools/emulateur/scenarios.py batterie 80           niveau de batterie simulé
  python3 tools/emulateur/scenarios.py cadran-sans-appli     désinstalle tout, installe seulement le cadran (replis)
  python3 tools/emulateur/scenarios.py appli-apres-cadran    désinstalle tout, installe le cadran, puis l'appli
  python3 tools/emulateur/scenarios.py veille-ramadan        règle la date et l'heure du scénario
  python3 tools/emulateur/scenarios.py veille-ramadan --capture dossier/
  python3 tools/emulateur/scenarios.py reel                  revient à l'heure réelle (automatique)

Règle commune aux sessions de ce Mac (CLAUDE.md) : Seli n'utilise QUE emulator-5554. Ne jamais viser un
autre émulateur ni changer son heure. Image API 33 (Wear OS 4) : l'image Wear OS 6 n'a pas d'accès root,
la date ne peut pas y être changée.
Heures : celles de la montre (fuseau de l'émulateur), pour Paris.

Redémarrage de l'émulateur : le moteur des cadrans de l'image Wear OS 4 (version 332010000) ne relit pas son cache
de complications (« Failed to read to complication cache », ClassCastException) et n'affiche plus AUCUNE
complication, pour tous les cadrans qui en ont (Seli, Bogolan… ; vérifié le 30/11). Ce n'est pas un bug de Seli :
lancer « cadran » (passe sur un autre cadran puis revient sur Seli) après chaque démarrage.
Plusieurs exemplaires du cadran Seli (ajouté deux fois depuis le sélecteur) : l'outil de debug du système
(DEBUG_SURFACE set-watchface) revient toujours sur le PREMIER exemplaire, même avec un « favoriteId » (essai du
03/12). « cadran » garde alors l'exemplaire actif sans y toucher et dit de supprimer l'ancien.
Les deux scénarios d'installation compilent d'abord avec « assembleDebug » (jamais installDebug) dans apps/seli et
faces/seli, et n'installent que sur emulator-5554.
"""
import os
import subprocess
import sys
import time
from datetime import datetime

SERIAL = "emulator-5554"
ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")

# nom : (date AAAA-MM-JJ, heure HH:MM, ce que l'on doit voir)
SCENARIOS = {
    # Événements de nuit (jours spéciaux « tous ») : « Ce soir : X » dans la journée, « X » dès le Maghrib.
    "veille-isra": ("2027-01-04", "12:00", "« Ce soir : Isra et Mi'raj » (jours spéciaux « tous »)"),
    "nuit-isra": ("2027-01-04", "18:00", "après le Maghrib : « Isra et Mi'raj » ; date hégirienne 27 Rajab"),
    "veille-mi-chaabane": ("2027-01-22", "12:00", "« Ce soir : Mi-Cha'bane » (jours spéciaux « tous »)"),
    # Événements de jour : « Demain : X » du Maghrib de la veille à minuit, puis « X ».
    "veille-achoura-soir": ("2027-06-14", "22:10", "après le Maghrib : « Demain : Achoura » ; date hégirienne 10 Mouharram"),
    "veille-badr-soir": ("2027-02-23", "18:40", "« Ramadan · jour 16 · demain : bataille de Badr » (« tous »)"),
    "jour-ordinaire": ("2026-12-01", "15:30", "Asr / Maghrib, pas de pastille"),
    "vendredi": ("2026-12-04", "10:00", "« Joumou'a » remplace « Dhohr »"),
    "rappel-ramadan": ("2027-01-27", "10:00", "pastille grise « Ramadan dans 12 jours »"),
    "veille-ramadan": ("2027-02-06", "20:30", "après l'Icha : « Le Ramadan commence-t-il demain chez vous ? », pastille « Ramadan demain ? »"),
    "veille-ramadan-maghrib": ("2027-02-06", "18:10", "après le Maghrib, avant l'Icha : pas encore de question, pastille « Ramadan demain ? »"),
    "ramadan-veille-jour1": ("2027-02-07", "20:00", "soir de la veille du 1er jour : « Ramadan demain » (plus « jour 1 », décision du 01/12)"),
    "ramadan-nuit-jour1": ("2027-02-08", "04:00", "avant le premier Fajr : « Ramadan », sans numéro ; « jour 1 » à partir du Fajr"),
    "ramadan-jour": ("2027-02-20", "12:00", "Iftar à gauche, Imsak à droite, « Ramadan · jour 13 », croissant"),
    "ramadan-soir": ("2027-02-20", "21:00", "Imsak à gauche, Iftar de demain à droite"),
    "ramadan-avant-imsak": ("2027-02-21", "06:10", "rappel d'imsak puis de Fajr (si les rappels sont actifs)"),
    "ramadan-26": ("2027-03-05", "12:00", "« Ramadan · jour 26 · ce soir : nuit impaire » sur deux lignes"),
    "veille-aid": ("2027-03-08", "20:50", "après l'Icha : « L'Aïd est-il demain chez vous ? », pastille « Aïd demain ? »"),
    "aid-al-fitr": ("2027-03-09", "10:00", "« Aïd al-Fitr », « Aïd moubarak » sur la tuile"),
    "veille-dhoul-hijja": ("2027-05-06", "23:45", "après l'Icha : « Dhou al-hijja commence-t-il demain chez vous ? »"),
    "veille-arafat": ("2027-05-14", "10:00", "« Demain : Jour d'Arafat »"),
    "aid-al-adha": ("2027-05-16", "10:00", "« Aïd al-Adha »"),
    "achoura": ("2027-06-15", "10:00", "pastille neutre « Achoura »"),
}


ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
APP_APK = os.path.join(ROOT, "apps/seli/app/build/outputs/apk/debug/app-debug.apk")
FACE_APK = os.path.join(ROOT, "faces/seli/app/build/outputs/apk/debug/app-debug.apk")
APP, FACE, OTHER_FACE = "tech.bagaly.seli", "tech.bagaly.watchface.seli", "com.google.android.wearable.watchface.rwf"


def adb(*args, check=True):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True, check=check).stdout


def ensure_device():
    out = subprocess.run([ADB, "devices"], capture_output=True, text=True).stdout
    if f"{SERIAL}\tdevice" not in out:
        sys.exit(f"{SERIAL} n'est pas lancé : emulator -avd Wear_OS_4 -port 5554")


def after_clock_change():
    """Après un changement d'heure, le cadran Seli est reposé (s'il est le cadran actif et seul de son espèce).

    Recette du 04/12, point 4, et essais du 05/12 : quand l'horloge de l'émulateur recule (retour d'un scénario de 2027
    à l'heure réelle, ou d'un scénario à un autre plus ancien), le moteur de cadrans garde des états périmés : batterie
    figée (100 % pour une montre à 80 %) et lune du jour du scénario, ou colonne de gauche restée dans sa position de
    veille si le recul a lieu pendant la veille. Une vraie montre ne recule pas ainsi ; reposer le cadran recrée le
    moteur et rétablit tout (essais du 05/12 sur emulator-5554).
    L'éditeur du cadran fait de même sur Wear OS 4 : après l'avoir seulement ouvert et refermé, le cadran garde la
    batterie (100 %), la lune et le mois hégirien natif de l'aperçu (lundi 28 décembre) ; « cadran » le repose.
    """
    if check_single_face():
        # Écran allumé d'abord : reposé pendant la veille, le cadran garde le même défaut (essai du 05/12).
        adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
        time.sleep(1)
        reapply_face()


def set_time(date, hhmm):
    y, m, d = date.split("-")
    h, mi = hhmm.split(":")
    adb("root")
    time.sleep(2)
    adb("shell", "settings", "put", "global", "auto_time", "0")
    adb("shell", "date", f"{m}{d}{h}{mi}{y}.00")
    adb("shell", "am", "broadcast", "-a", "android.intent.action.TIME_SET", check=False)
    # recalcul immédiat des complications, de la tuile et des rappels
    adb("shell", "am", "broadcast", "-n", "tech.bagaly.seli/.surfaces.RefreshReceiver",
        "-a", "tech.bagaly.seli.action.REFRESH_SURFACES", check=False)
    after_clock_change()


def set_face(face_id):
    adb("shell", "am", "broadcast", "-a", "com.google.android.wearable.app.DEBUG_SURFACE",
        "--es", "operation", "set-watchface", "--es", "watchFaceId", face_id, check=False)


def other_face():
    """Un autre cadran installé (le cadran Google « rwf » ne se sélectionne pas par ce moyen : essayé le 30/11)."""
    installed = adb("shell", "pm", "list", "packages", check=False)
    for line in installed.splitlines():
        pkg = line.replace("package:", "").strip()
        if pkg.startswith("tech.bagaly.watchface.") and pkg != FACE:
            return pkg
    return OTHER_FACE


FAVORITES_DB = "/data/user_de/0/com.google.wear.services/databases/favorites_db"
WEAR_PREFS = "/data/user_de/0/com.google.wear.services/shared_prefs/wear_services_prefs.xml"


def seli_favorites():
    """Exemplaires du cadran Seli (favoris du sélecteur), du plus ancien au plus récent. Lecture en root (API 33)."""
    adb("root", check=False)
    adb("wait-for-device", check=False)
    out = adb("shell", f"sqlite3 {FAVORITES_DB} \"select id from favorites where package_name='{FACE}' order by id\"",
              check=False)
    return [int(x) for x in out.split() if x.isdigit()]


def active_favorite():
    out = adb("shell", f"grep last_set_watch_face_favorite_id {WEAR_PREFS}", check=False)
    digits = out.split('value="')[-1].split('"')[0] if 'value="' in out else ""
    return int(digits) if digits.isdigit() else None


def check_single_face():
    """Faux si l'exemplaire actif de Seli n'est pas le premier : l'outil de debug ne saurait pas y revenir."""
    favs, active = seli_favorites(), active_favorite()
    if len(favs) > 1:
        print(f"Attention : {len(favs)} exemplaires du cadran Seli (favoris {', '.join(map(str, favs))}).")
        print(f"  L'outil de debug ne sait revenir que sur le premier ({favs[0]}).")
        if active in favs and active != favs[0]:
            print(f"  L'exemplaire actif ({active}) est gardé, sans y toucher. Supprimez l'ancien : appui long sur")
            print("  le cadran, balayer jusqu'à l'autre exemplaire Seli, le faire glisser vers le haut › Supprimer.")
            return False
        print("  Supprimez les exemplaires en trop (appui long sur le cadran, glisser vers le haut › Supprimer).")
    return True


def reapply_face():
    """Passe sur un autre cadran puis revient sur Seli : le moteur recrée le cadran et ses complications."""
    set_face(other_face())
    time.sleep(4)
    set_face(FACE)
    time.sleep(6)


def install(apk):
    if not os.path.exists(apk):
        sys.exit(f"APK absent : {apk} (compiler d'abord avec ./gradlew assembleDebug)")
    print(adb("install", "-r", apk).strip())


def capture(name):
    if "--capture" in sys.argv:
        folder = sys.argv[sys.argv.index("--capture") + 1]
        os.makedirs(folder, exist_ok=True)
        time.sleep(8)
        adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        time.sleep(1)
        png = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True).stdout
        path = os.path.join(folder, f"{name}.png")
        open(path, "wb").write(png)
        print("capture :", path)


def main():
    if len(sys.argv) < 2 or sys.argv[1] in ("-h", "--help"):
        print(__doc__)
        return
    name = sys.argv[1]
    if name == "liste":
        for k, (d, h, what) in SCENARIOS.items():
            print(f"{k:22s} {d} {h}  {what}")
        return
    ensure_device()
    if name == "cadran":
        if check_single_face():
            # Écran allumé d'abord, comme après un changement d'heure.
            adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
            time.sleep(1)
            reapply_face()
            print("cadran Seli remis")
        return
    if name == "tuile":
        # Ajoute la tuile Seli au carrousel puis l'affiche. L'ajout à la main (appui long sur une tuile › +) se
        # vérifie sur la vraie montre (recette.md). Un nouvel « add-tile » remplace la tuile ajoutée par le
        # précédent (pas de doublon), mais s'ajoute à une tuile Seli posée à la main ; « remove-tile » les retire
        # toutes (essai du 03/12).
        if len(sys.argv) > 2 and sys.argv[2] == "retirer":
            out = adb("shell", "am", "broadcast", "-a", "com.google.android.wearable.app.DEBUG_SURFACE",
                      "--es", "operation", "remove-tile", "--ecn", "component", f"{APP}/.tile.SeliTileService",
                      check=False)
            print(out.strip().splitlines()[-1] if out.strip() else "remove-tile : pas de réponse")
            return
        out = adb("shell", "am", "broadcast", "-a", "com.google.android.wearable.app.DEBUG_SURFACE",
                  "--es", "operation", "add-tile", "--ecn", "component", f"{APP}/.tile.SeliTileService", check=False)
        print(out.strip().splitlines()[-1] if out.strip() else "add-tile : pas de réponse")
        index = out.split("Index=[")[-1].split("]")[0] if "Index=[" in out else None
        if index is None or not index.isdigit():
            sys.exit("tuile non ajoutée (l'appli Seli est-elle installée ?)")
        time.sleep(2)
        adb("shell", "am", "broadcast", "-a", "com.google.android.wearable.app.DEBUG_SYSUI",
            "--es", "operation", "show-tile", "--ei", "index", index, check=False)
        print(f"tuile Seli affichée (position {index})")
        capture(name)
        return
    if name == "batterie":
        level = sys.argv[2] if len(sys.argv) > 2 else "80"
        adb("emu", "power", "capacity", level)
        print(f"batterie simulée : {level} %")
        return
    if name == "cadran-sans-appli":
        # Appli jamais installée : les emplacements prennent leurs replis (DefaultProviderPolicy). Si l'appli est
        # désinstallée après coup, le système envoie « pas de donnée » et WFF v1 n'a rien à dessiner (pas de type
        # NO_DATA) : restent l'heure, la date grégorienne, la lune, la batterie, les pas et « Ouvrez ou installez
        # Seli », dessiné hors des emplacements (décision du 04/12 ; même cas sur Wear OS 6 pour une appli jamais
        # ouverte).
        adb("uninstall", APP, check=False)
        adb("uninstall", FACE, check=False)
        install(FACE_APK)
        reapply_face()
        print("cadran sans l'appli : heure, date grégorienne · date hégirienne native (Umm al-Qura), lune, batterie,")
        print("pas, anneau du lever / coucher du soleil ; ni prières ni compte à rebours ni pastille.")
        capture(name)
        return
    if name == "appli-apres-cadran":
        adb("uninstall", APP, check=False)
        adb("uninstall", FACE, check=False)
        install(FACE_APK)
        reapply_face()
        install(APP_APK)
        print("appli installée après le cadran : les emplacements gardent leurs replis. Ouvrir Seli et faire")
        print("l'onboarding → carte « Ajoutez Seli à votre cadran » sur Aujourd'hui ; appui long sur le cadran ›")
        print("Personnaliser : Seli doit être proposé dans chaque emplacement.")
        capture(name)
        return
    if name == "reel":
        # La synchro automatique ne reprend pas toujours sur l'émulateur (essai du 01/12 : resté à 10:10 au lieu de
        # 12:57) : l'heure du Mac est d'abord recopiée, puis la synchro remise.
        adb("root", check=False)
        # adbd redémarre en root : sans cette attente, « date » pouvait échouer en silence (01/12, resté à 16:30).
        adb("wait-for-device", check=False)
        time.sleep(1)
        adb("shell", "date", datetime.now().strftime("%m%d%H%M%Y.%S"), check=False)
        adb("shell", "settings", "put", "global", "auto_time", "1")
        adb("shell", "am", "broadcast", "-a", "android.intent.action.TIME_SET", check=False)
        after_clock_change()
        print("heure réelle rétablie (cadran reposé)")
        return
    if name not in SCENARIOS:
        sys.exit(f"scénario inconnu : {name} (voir « liste »)")
    date, hhmm, what = SCENARIOS[name]
    set_time(date, hhmm)
    print(f"{name} : {date} {hhmm} — {what}")
    capture(name)


if __name__ == "__main__":
    main()
