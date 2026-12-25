# -*- coding: utf-8 -*-
"""Génère les chaînes de l'appli du téléphone (apps/seli/phone/src/main/res/values*/strings.xml) : ses chaînes
propres (FR/EN, ci-dessous) et les chaînes communes copiées telles quelles de l'appli de la montre (toutes celles que
le code du téléphone cite et que la montre a déjà).

Usage : python3 tools/seli/gen_phone_strings.py
"""
import re, sys, pathlib, subprocess
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import langues  # noqa: E402  (arabe, turc, ourdou : tools/seli/langues/*.txt)
root = str(pathlib.Path(__file__).resolve().parents[2] / "apps/seli")
NEW = {
 # nom: (fr, en)
 "ok": ("OK", "OK"),
 "cancel": ("Annuler", "Cancel"),
 "close": ("Fermer", "Close"),
 "tab_home": ("Accueil", "Home"),
 # « Mosquée » (13/12) : avec l'onglet Qibla, « Ma mosquée » passait sur deux lignes.
 "tab_mosque": ("Mosquée", "Mosque"),
 "help_title": ("Aide", "Help"),
 "error_not_sent": ("La montre n'a pas reçu le changement : rapprochez-la du téléphone, puis réessayez.", "The watch did not receive the change: bring it closer to the phone, then try again."),
 "error_not_saved": ("La montre n'a pas pu enregistrer ce changement : réessayez.", "The watch could not save this change: try again."),
 "error_refused": ("La montre n'a pas pu prendre ce changement : mettez à jour Seli et la montre, puis réessayez.", "The watch could not apply this change: update Seli and the watch, then try again."),
 "error_not_confirmed": ("La montre n'a pas confirmé le changement : ses réglages actuels sont affichés. Réessayez près du téléphone.", "The watch did not confirm the change: its current settings are shown. Try again near the phone."),
 "look_at_watch": ("Regardez votre montre.", "Check your watch."),
 # Configuration depuis l'accueil de la montre (16/12)
 "setup_title": ("Configurer Seli pour votre montre", "Set up Seli for your watch"),
 "setup_intro": ("Chaque choix part tout de suite sur la montre. Vous pourrez tout changer ensuite dans Réglages.", "Each choice goes straight to the watch. You can change everything later in Settings."),
 "setup_required": ("Pour calculer vos horaires", "To calculate your times"),
 "setup_optional": ("Facultatif", "Optional"),
 "setup_to_choose": ("À choisir", "To choose"),
 "setup_timetable": ("Importer le calendrier de ma mosquée", "Import my mosque's timetable"),
 "setup_timetable_note": ("Vous avez l'affiche ou le fichier de votre mosquée ? La montre suivra exactement ses horaires.", "Do you have your mosque's poster or file? The watch will follow its exact times."),
 "setup_back": ("Revenir à la configuration", "Back to setup"),
 "setup_finish": ("Terminer", "Finish"),
 "setup_leave": ("Continuer sur la montre", "Continue on the watch"),
 "setup_done_title": ("C'est prêt", "All set"),
 "setup_done_detail": ("Il reste les rappels, à régler sur la montre.", "Only reminders are left, to set on the watch."),
 "setup_done_close": ("Ouvrir Seli", "Open Seli"),
 # Accueil
 "home_next": ("Prochaine prière", "Next prayer"),
 "home_in": ("dans %1$s", "in %1$s"),
 "home_in_at": ("dans %1$s · %2$s", "in %1$s · %2$s"),
 "home_next_spoken": ("Prochaine prière : %1$s à %2$s, dans %3$s", "Next prayer: %1$s at %2$s, in %3$s"),
 "home_today": ("Aujourd'hui", "Today"),
 "home_from_timetable": ("Calendrier : %1$s", "Timetable: %1$s"),
 "home_same_as_watch": ("Les mêmes horaires que sur la montre.", "The same times as on the watch."),
 "home_no_place": ("Choisissez d'abord votre lieu, sur la montre ou dans Réglages.", "First choose your location, on the watch or in Settings."),
 "timetable_default_name": ("Calendrier de la mosquée", "Mosque timetable"),
 # Montre
 "watch_looking": ("Recherche de la montre…", "Looking for the watch…"),
 "watch_connected": ("Montre reliée", "Watch connected"),
 "watch_waiting": ("En attente de Seli sur la montre…", "Waiting for Seli on the watch…"),
 "watch_version": ("Seli %1$s · réglages à jour", "Seli %1$s · settings up to date"),
 "watch_no_seli": ("Seli n'est pas sur la montre", "Seli is not on the watch"),
 "watch_no_seli_detail": ("Installez Seli sur la montre, ou mettez-la à jour.", "Install Seli on the watch, or update it."),
 "watch_install": ("Installer sur la montre", "Install on the watch"),
 "watch_away": ("Montre hors de portée", "Watch out of range"),
 "watch_away_detail": ("Réglages affichés : les derniers reçus. Rapprochez la montre pour les changer.", "Showing the last settings received. Bring the watch closer to change them."),
 "watch_none": ("Aucune montre associée", "No paired watch"),
 "watch_none_detail": ("Associez votre montre Wear OS à ce téléphone (appli de la montre), puis ouvrez Seli sur la montre.", "Pair your Wear OS watch with this phone (watch companion app), then open Seli on the watch."),
 "watch_needed": ("Il faut la montre à portée, avec Seli, pour envoyer.", "To send, the watch must be in range with Seli installed."),
 "send_to_watch": ("Envoyer à la montre", "Send to the watch"),
 "sent_to_watch": ("Envoyé à la montre.", "Sent to the watch."),
 # Ma mosquée
 "mosque_tab_day": ("Une journée", "One day"),
 "mosque_tab_year": ("Calendrier", "Timetable"),
 "mosque_no_place": ("Choisissez d'abord votre lieu (Réglages), avec la montre à portée.", "First choose your location (Settings), with the watch in range."),
 "mosque_change_time": ("changer l'heure", "change the time"),
 "mosque_remove_day": ("Retirer ce jour", "Remove this day"),
 "mosque_second_title": ("Plus juste avec une deuxième date", "More accurate with a second date"),
 "mosque_special_note": ("Le vendredi et pendant le Ramadan, certaines mosquées décalent l'adhan : réglez la Joumou'a dans Réglages.", "On Fridays and during Ramadan, some mosques shift the adhan: set Jumu'ah in Settings."),
 "mosque_timetable_first": ("Le calendrier de la mosquée, sur la montre, passe avant ce calcul jusqu'au %1$s.", "The mosque timetable on the watch takes precedence over this calculation until %1$s."),
 # Calendrier
 "timetable_intro": ("Votre mosquée publie un calendrier de l'année ou du Ramadan ? Seli le lit sur le téléphone, vous le vérifiez mois par mois, puis la montre suit exactement ces horaires.", "Does your mosque publish a yearly or Ramadan timetable? Seli reads it on the phone, you check it month by month, then the watch follows these exact times."),
 "timetable_file": ("Un fichier", "A file"),
 "timetable_file_detail": ("PDF, image, CSV", "PDF, image, CSV"),
 "timetable_photo": ("Une photo", "A photo"),
 "timetable_photo_detail": ("de l'affiche, mois par mois", "of the poster, month by month"),
 "timetable_rule_local": ("Lu sur le téléphone : rien n'est envoyé sur Internet.", "Read on the phone: nothing is sent over the Internet."),
 "timetable_rule_nothing_invented": ("Aucun horaire n'est inventé : une case illisible reste vide, et la montre calcule ce jour-là.", "No time is made up: an unreadable cell stays empty, and the watch calculates that day."),
 "timetable_rule_after": ("Après la dernière date du calendrier, la montre revient au calcul.", "After the timetable's last date, the watch goes back to the calculation."),
 "timetable_rule_digits": ("Chiffres arabes orientaux (٠١٢…) non lus : recopiez alors une journée (onglet « Une journée »).", "Eastern Arabic digits (٠١٢…) cannot be read: copy one day instead (\"One day\" tab)."),
 "timetable_reading": ("Lecture en cours…", "Reading…"),
 "timetable_add_file": ("Ajouter un fichier", "Add a file"),
 "timetable_add_photo": ("Ajouter une photo", "Add a photo"),
 "timetable_previous": ("Mois précédent", "Previous month"),
 "timetable_next": ("Mois suivant", "Next month"),
 "timetable_change_month": ("Changer de mois", "Change month"),
 "timetable_check": ("Comparez avec l'affiche. Touchez un horaire pour le corriger ; les cases en or sont à vérifier.", "Compare with the poster. Tap a time to correct it; gold cells need checking."),
 "timetable_day": ("Jour", "Day"),
 "col_sunrise": ("Chour.", "Sunr."),
 "col_maghrib": ("Magh.", "Magh."),
 "timetable_prayer_day": ("%1$s du %2$d", "%1$s, day %2$d"),
 "timetable_empty": ("vide", "empty"),
 "timetable_doubt_short": ("à vérifier", "to check"),
 "timetable_doubt": ("%1$s du %2$d : %3$s lu, loin des jours voisins. À vérifier sur l'affiche.", "%1$s, day %2$d: read as %3$s, far from the days around it. Check it on the poster."),
 "timetable_correct": ("Corriger", "Correct"),
 "timetable_clear": ("Vider", "Clear"),
 "timetable_keep": ("C'est juste", "Keep this time"),
 "timetable_remove_month_confirm": ("Retirer %1$s ? Les heures lues pour ce mois seront oubliées.", "Remove %1$s? The times read for this month will be discarded."),
 "timetable_remove_month": ("Retirer ce mois", "Remove this month"),
 "timetable_verify": ("Mois vérifié", "Month checked"),
 "timetable_month_verified": ("Vérifié", "Checked"),
 "timetable_name": ("Nom de la mosquée (facultatif)", "Mosque name (optional)"),
 "timetable_progress": ("Mois vérifiés : %1$d sur %2$d", "Months checked: %1$d of %2$d"),
 "scan_photo_failed": ("La photo n'a pas été enregistrée par l'appli Appareil photo. Réessayez, ou choisissez la photo comme un fichier.", "The camera app did not save the photo. Try again, or pick the photo as a file."),
 "scan_no_camera": ("Aucune appli Appareil photo sur ce téléphone : prenez la photo autrement, puis choisissez-la comme un fichier.", "No camera app on this phone: take the photo another way, then pick it as a file."),
 "home_state_next": ("prochaine", "next"),
 "home_state_past": ("passée", "past"),
 "timetable_no_days": ("Aucun jour à envoyer : ajoutez ou relisez une page.", "No days to send: add or check a page."),
 "timetable_on_watch": ("Sur la montre", "On the watch"),
 "timetable_range": ("Du %1$s au %2$s", "From %1$s to %2$s"),
 "timetable_remove": ("Retirer de la montre", "Remove from the watch"),
 "timetable_remove_confirm": ("Retirer le calendrier ? La montre reviendra au calcul.", "Remove the timetable? The watch will go back to the calculation."),
 # Qibla sur le téléphone (décision de Daouda du 13/12) ; les autres textes sont ceux de la montre.
 "phone_qibla_place": ("Pour %1$s, la ville réglée sur la montre.", "For %1$s, the city set on the watch."),
 "phone_qibla_flat": ("Tenez le téléphone à plat, écran vers le haut, loin d'un objet en métal.", "Hold the phone flat, screen facing up, away from metal objects."),
 "phone_qibla_tilted": ("Tenez le téléphone à plat", "Hold the phone flat"),
 "phone_qibla_calibrate_how": ("Dessinez un grand ∞ avec le téléphone en le penchant dans tous les sens, pas seulement à plat.", "Draw a large ∞ with the phone while tilting it in every direction, not just flat."),
 "phone_qibla_no_sensor": ("Pas de boussole sur ce téléphone : direction indiquée en degrés depuis le nord.", "No compass on this phone: direction shown in degrees from north."),
 # Ville du calendrier (décision de Daouda du 13/12) : la ville réglée par défaut, une autre au choix.
 "timetable_city": ("Ville du calendrier", "Timetable city"),
 "timetable_city_change": ("Changer", "Change"),
 "timetable_city_unnamed": ("Position choisie", "Chosen location"),
 "timetable_city_note": ("La montre ne suivra ce calendrier que dans cette ville et ses environs.", "The watch will only follow this timetable in or near this city."),
 "timetable_city_other": ("La montre est réglée sur %1$s : elle ne suivra ce calendrier qu'à %2$s et dans les environs.", "The watch is set to %1$s: it will only follow this timetable in or near %2$s."),
 "timetable_city_confirm": ("Changer de ville efface les mois déjà lus : leurs heures sont vérifiées avec le calcul de la ville.", "Changing the city clears the months already read: their times are checked against the city's calculation."),
 "timetable_for": ("Pour %1$s", "For %1$s"),
 "scan_unsupported": ("Ce type de fichier n'est pas lu. Utilisez un PDF, une image ou un CSV (un tableur peut s'enregistrer en CSV).", "This file type cannot be read. Use a PDF, an image or a CSV (a spreadsheet can be saved as CSV)."),
 "scan_failed": ("Le fichier n'a pas pu être lu.", "The file could not be read."),
 "scan_nothing": ("Aucun tableau d'horaires trouvé. Essayez une photo plus nette, bien droite, d'un seul mois.", "No timetable found. Try a sharper, straight photo of a single month."),

 # Réglages
 "settings_intro": ("Un changement fait ici part tout de suite sur la montre, et inversement.", "A change made here goes straight to the watch, and the other way round."),
 "settings_offline": ("Montre hors de portée : réglages en lecture seule.", "Watch out of range: settings are read-only."),
 "settings_city": ("Ville", "City"),
 "settings_calc": ("Calcul", "Calculation"),
 "settings_hijri": ("Calendrier hégirien et Ramadan", "Hijri calendar and Ramadan"),
 "settings_reminders": ("Rappels sur la montre", "Reminders on the watch"),
 "settings_watch_only": ("La langue, la Qibla et les réponses à la question de la veille se règlent sur la montre.", "Language, Qibla and answers to the evening question are set on the watch."),
 "settings_phone_position": ("Utiliser la position du téléphone", "Use the phone's location"),
 "settings_or_search": ("Ou cherchez une autre ville ci-dessous.", "Or search for another city below."),
 "settings_position_disabled": ("La localisation est désactivée sur le téléphone. Cherchez votre ville, ou activez-la dans les paramètres puis réessayez.", "Location is turned off on the phone. Search for your city, or turn it on in the phone settings and try again."),
 "settings_position_denied": ("Sans l'autorisation, cherchez votre ville au clavier.", "Without location permission, search for your city instead."),
 "settings_position_failed": ("Position introuvable : cherchez votre ville au clavier.", "Location not found: search for your city instead."),
 "timetable_fit_title": ("Les autres jours", "The other days"),
 "timetable_fit_intro": ("Pour les jours que ce calendrier ne couvre pas, le calcul de Seli le plus proche de votre mosquée :", "For the days this timetable does not cover, Seli's calculation closest to your mosque:"),
 "timetable_fit_apply": ("Caler aussi le calcul sur ce calendrier", "Also match the calculation to this timetable"),
 "timetable_fit_apply_detail": ("Sinon, la montre garde son calcul actuel en dehors des dates du calendrier.", "Otherwise, the watch keeps its current calculation outside the timetable's dates."),
 "timetable_fit_missing": ("Pour un Fajr et un Icha justes toute l'année, ajoutez aussi %1$s, de l'affiche de l'année ou d'un autre calendrier.", "For accurate Fajr and Isha all year round, also add %1$s, from the yearly poster or another timetable."),
 "timetable_fit_and": ("%1$s et %2$s", "%1$s and %2$s"),
 "timetable_fit_ramadan": ("Calendrier du Ramadan seul : certaines mosquées y décalent leurs horaires (Icha des tarawih, Fajr avancé). Un autre mois rend le calage plus sûr.", "Ramadan timetable only: some mosques shift their times during Ramadan (Isha for tarawih, earlier Fajr). Another month makes the match safer."),
 "timetable_fit_computing": ("Recherche du calcul le plus proche…", "Finding the closest calculation…"),
 "timetable_imsak_apply": ("Reprendre l'imsak de l'affiche", "Use the poster's imsak"),
 "timetable_imsak_detail": ("%1$d min avant le Fajr (aujourd'hui sur la montre : %2$s)", "%1$d min before Fajr (currently on the watch: %2$s)"),
 "settings_display": ("Affichage", "Display"),
 "settings_locating": ("Recherche de la position…", "Finding your location…"),
 "settings_position_note": ("Position approximative, lue une fois et envoyée à la montre, qui la garde dans ses réglages.", "Approximate location, read once and sent to the watch, which keeps it in its settings."),
 # Aide
 "help_face_title": ("Poser le cadran Seli", "Set the Seli watch face"),
 "help_face_1": ("Appui long sur le cadran de la montre.", "Touch and hold the watch face."),
 "help_face_2": ("Faites défiler jusqu'à « Seli Prière », puis touchez-le.", "Scroll to \"Seli Prayer\", then tap it."),
 "help_face_install": ("Installer le cadran sur la montre", "Install the face on the watch"),
 "help_tile_title": ("Ajouter la tuile", "Add the tile"),
 "help_tile_1": ("Depuis le cadran, balayez vers la gauche jusqu'au bout.", "From the watch face, swipe left to the end."),
 "help_tile_2": ("Touchez « + », puis choisissez Seli.", "Tap \"+\", then choose Seli."),
 "help_slot_title": ("Seli sur un autre cadran", "Seli on another watch face"),
 "help_slot_1": ("Appui long sur le cadran, puis « Personnaliser ».", "Touch and hold the watch face, then \"Customize\"."),
 "help_slot_2": ("Touchez un emplacement et choisissez « Prochaine prière ».", "Tap a slot and choose \"Next prayer\"."),
 "help_qibla_title": ("Une Qibla juste", "An accurate Qibla"),
 "help_standalone": ("Seli fonctionne sans le téléphone : cette appli sert seulement à régler plus facilement.", "Seli works without the phone: this app only makes settings easier."),
 "phone_privacy_text": ("Rien n'est envoyé au développeur ni à des tiers. La montre et le téléphone s'échangent les réglages, lieu et calendrier de la mosquée compris, par les services Google pour montres ; les photos et les fichiers sont lus sur le téléphone, sans réseau.", "Nothing is sent to the developer or to third parties. The watch and the phone exchange settings, location and mosque timetable included, through Google's watch services; photos and files are read on the phone, offline."),
 # Nos cadrans (décision du 25/12/2026) ; leurs noms sont ceux de la montre.
 "faces_paid_section": ("Payants, à utiliser avec ou sans Seli", "Paid, to use with or without Seli"),
 "face_needs_wear_os_5": ("Wear OS 5 ou plus récent", "Wear OS 5 or later"),
 "faces_see_all": ("Voir nos cadrans", "See our watch faces"),
 "about_mlkit": ("Lecture du texte des photos : ML Kit de Google, sur le téléphone", "Reading text in photos: Google ML Kit, on the phone"),
}
PLURALS = {"timetable_ready": ({"one": "%1$d jour, le %2$s.", "other": "%1$d jours, du %2$s au %3$s."},
                               {"one": "%1$d day, on %2$s.", "other": "%1$d days, from %2$s to %3$s."}),
           "scan_skipped_pages": ({"one": "%d page sans tableau d'horaires a été laissée de côté.", "other": "%d pages sans tableau d'horaires ont été laissées de côté."},
                                  {"one": "%d page without a timetable was skipped.", "other": "%d pages without a timetable were skipped."})}


def esc(t):
    t = t.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'").replace('"', '\\"')
    return t
def fr_typo(t):
    t = re.sub(r" ([:;!?])", " \\1", t)
    return t.replace("« ", "« ").replace(" »", " »")

# Chaînes citées par le code du téléphone.
code = "".join(p.read_text(encoding="utf-8") for p in pathlib.Path(root, "phone/src/main/kotlin").rglob("*.kt"))
names = sorted(set(re.findall(r"R\.string\.([a-z_0-9]+)", code)))
def shared(path):
    xml = open(path, encoding="utf-8").read()
    out = {}
    for m in re.finditer(r'(    <(string|string-array|plurals) name="([a-z_0-9]+)"[^>]*>.*?</\2>)', xml, re.S):
        out[m.group(3)] = m.group(1)
    return out
for lang, folder, idx in (("fr", "values", 0), ("en", "values-en", 1)):
    sh = shared(f"{root}/app/src/main/res/{folder}/strings.xml")
    shfr = shared(f"{root}/app/src/main/res/values/strings.xml")
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             '<!-- Généré par tools/seli/gen_phone_strings.py ; les chaînes du bas sont copiées telles quelles de l\'appli de la montre',
             '     (PhoneStringsTest vérifie qu\'elles restent identiques). -->',
             '<resources>']
    lines.append('    <!-- Appli compagnon -->')
    for k, v in NEW.items():
        t = v[idx]
        if lang == "fr": t = fr_typo(t)
        lines.append(f'    <string name="{k}">{esc(t)}</string>')
    for k, v in PLURALS.items():
        lines.append(f'    <plurals name="{k}">')
        for q, t in v[idx].items():
            if lang == "fr": t = fr_typo(t)
            lines.append(f'        <item quantity="{q}">{esc(t)}</item>')
        lines.append('    </plurals>')
    lines.append('    <!-- Communes avec la montre -->')
    for n in names:
        if n in NEW: continue
        if n in sh:
            lines.append(sh[n])
        elif n in shfr and lang == "en":
            pass  # non traduisible : seulement dans values/
        else:
            raise SystemExit(f"manque {n} ({lang})")
    lines.append('</resources>')
    open(f"{root}/phone/src/main/res/{folder}/strings.xml", "w", encoding="utf-8").write("\n".join(lines) + "\n")

# Arabe, turc, ourdou : même ordre que l'anglais ; textes propres au téléphone et communs, d'une seule source.
english = langues.entries(f"{root}/phone/src/main/res/values-en/strings.xml")
for code in langues.CODES:
    src = langues.source(code)
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             f"<!-- Généré par tools/seli/gen_phone_strings.py depuis tools/seli/langues/{code}.txt : ne pas modifier ici. -->",
             "<resources>"]
    for kind, name, body in english:
        if (f"{name}#other" if kind == "plurals" else name) not in src:
            raise SystemExit(f"{code} : manque {name}")
        lines += langues.render(code, kind, name, langues.model(kind, body), src)
    lines.append("</resources>")
    folder = pathlib.Path(root, "phone/src/main/res", f"values-{code}")
    folder.mkdir(exist_ok=True)
    (folder / "strings.xml").write_text("\n".join(lines) + "\n", encoding="utf-8")
# Rien d'inutile dans les sources : chaque clé sert à la montre, au téléphone ou au cadran.
watch = {n for _, n, _ in langues.entries(f"{root}/app/src/main/res/values-en/strings.xml")}
for code in langues.CODES:
    extra = {k.split("#")[0] for k in langues.source(code) if not k.startswith("face.")} - watch - {n for _, n, _ in english}
    if extra:
        raise SystemExit(f"{code} : textes inutilisés {sorted(extra)}")
print("ok")
