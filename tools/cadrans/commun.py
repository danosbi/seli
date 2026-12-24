"""Base commune des cadrans payants (Aiguilles, Galet) : projet Gradle à trois paliers, textes, polices, icônes.

Utilisée par tools/cadrans/gen_aiguilles.py et tools/cadrans/gen_galet.py. Paliers (flavors Gradle, une seule fiche Play) :
  format1  WFF 1, Wear OS 4+, minSdk 33, versionCode 10000 + n   src/main
  format2  WFF 2, Wear OS 5+, minSdk 34, versionCode 20000 + n   src/format2 (météo, cœur du système)
  format4  WFF 4, Wear OS 6+, minSdk 36, versionCode 40000 + n   src/format4
Aiguilles a les trois ; Galet, seulement format2 (décision du 24/12/2026).
Aucune ligne de code dans les cadrans (hasCode="false"), aucune permission.
"""
import os
import shutil

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
APP = "tech.bagaly.seli"
S = 450
LANGS = (("values", "en"), ("values-fr", "fr"), ("values-ar", "ar"), ("values-tr", "tr"), ("values-ur", "ur"))
FLAVORS = {"format1": "main", "format2": "format2", "format4": "format4"}

# Couleurs d'icônes communes à tous nos cadrans (cahier, B)
STEPS, HEART, CALORIES, BATTERY, WEATHER, SUN = "#4FE0C0", "#FF6F86", "#FFA24C", "#C6F07A", "#7FC9FF", "#FFC36B"


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


def face(slug):
    return os.path.join(REPO, "faces", slug)


def res(slug, source="main"):
    return os.path.join(face(slug), "app", "src", source, "res")


# Un palier par version du Watch Face Format : version → plus ancien Android accepté, Android visé (None : celui du projet)
LEVELS = {1: (33, None), 2: (34, None), 4: (36, 36)}


def flavor(version):
    """le palier Gradle d'une version WFF"""
    min_sdk, target_sdk = LEVELS[version]
    target = f"            targetSdk = {target_sdk}\n" if target_sdk else ""
    return f'''        create("format{version}") {{
            dimension = "wff"
            minSdk = {min_sdk}
{target}            versionCode = {version}0000 + baseVersionCode
            versionNameSuffix = "-wff{version}"
            manifestPlaceholders["wffVersion"] = "{version}"
        }}
'''


def project(slug, fonts, licence, base_code, name="1.0", font_id=0x61, versions=(1, 2, 4)):
    """Gradle, manifeste, polices. [font_id] : premier identifiant de police, différent pour chaque cadran (le moteur de
    Wear OS garde les polices par identifiant, tous paquets confondus) : Seli 0x51, Aiguilles 0x61, Galet 0x71.
    [versions] : versions du Watch Face Format construites, un palier Gradle chacune."""
    pkg, dst, seli = f"tech.bagaly.watchface.{slug}", face(slug), face("seli")
    for f in ("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
              "build.gradle.kts", "gradle.properties"):
        os.makedirs(os.path.dirname(f"{dst}/{f}"), exist_ok=True)
        shutil.copy(f"{seli}/{f}", f"{dst}/{f}")
    write(f"{dst}/settings.gradle.kts", open(f"{seli}/settings.gradle.kts").read().replace("seli-watchface", f"{slug}-watchface"))
    write(f"{dst}/app/build.gradle.kts", f'''import java.util.Properties

// Numéro de version : +1 à chaque envoi, commun aux trois paliers.
val baseVersionCode = {base_code}

plugins {{
    id("com.android.application")
}}

// Clé d'envoi hors du dépôt : ~/.seli/signing-{slug}.properties (storeFile, storePassword, keyAlias, keyPassword). Sans ce
// fichier, les bundles sortent non signés.
val signingFile = file("${{System.getProperty("user.home")}}/.seli/signing-{slug}.properties")
val signingProps = Properties().apply {{ if (signingFile.exists()) signingFile.inputStream().use(::load) }}

android {{
    namespace = "{pkg}"
    compileSdk {{
        version = release(36)
    }}

    defaultConfig {{
        applicationId = "{pkg}"
        minSdk = {LEVELS[versions[0]][0]}
        targetSdk = 35
        versionCode = baseVersionCode
        versionName = "{name}"
    }}

    flavorDimensions += "wff"
    productFlavors {{
{"".join(flavor(v) for v in versions)}    }}

    androidResources {{
        // Identifiants de polices fixes et propres à ce cadran (voir faces/seli/app/build.gradle.kts).
        additionalParameters += listOf("--stable-ids", file("stable-ids.txt").absolutePath)
    }}

    signingConfigs {{
        if (signingFile.exists()) {{
            create("release") {{
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }}
        }}
    }}

    buildTypes {{
        release {{
            signingConfig = signingConfigs.findByName("release")
            // Pas de code : R8 retire les classes R → aucun .dex (exigé par Play pour un cadran WFF).
            isMinifyEnabled = true
            isShrinkResources = false
        }}
    }}
}}
''')
    write(f"{dst}/app/stable-ids.txt", "".join(f"{pkg}:font/{n} = 0x7f02{font_id + i:04x}\n" for i, n in enumerate(sorted(fonts))))
    write(f"{dst}/app/src/main/AndroidManifest.xml", open(f"{seli}/app/src/main/AndroidManifest.xml", encoding="utf-8").read()
          .replace('version"\n            android:value="1"', 'version"\n            android:value="${wffVersion}"'))
    write(f"{res(slug)}/xml/watch_face_info.xml", open(f"{res('seli')}/xml/watch_face_info.xml").read())
    for n in fonts:
        os.makedirs(f"{res(slug)}/font", exist_ok=True)
        shutil.copy(f"{HERE}/polices/{n}.ttf", f"{res(slug)}/font/{n}.ttf")
    shutil.copy(f"{HERE}/polices/{licence}", f"{dst}/LICENSE-font-OFL.txt")


def esc(t):
    return t.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'")


def strings(slug, table):
    """[table] : {clé : {"en", "fr", "ar", "tr", "ur"}} ; refuse une langue manquante"""
    for folder, lang in LANGS:
        missing = [k for k, v in table.items() if lang not in v]
        if missing:
            raise SystemExit(f"{slug}, {lang} : textes manquants {missing}")
        body = "".join(f'    <string name="{k}">{esc(v[lang])}</string>\n' for k, v in table.items())
        write(f"{res(slug)}/{folder}/strings.xml", f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{body}</resources>\n')


def watchface(slug, flavor, xml):
    write(f"{res(slug, FLAVORS[flavor])}/raw/watchface.xml", xml)


# ---------------------------------------------------------------- icônes (dessinées par nous, reprises des maquettes)
# Carré de 24 unités ; {c} : couleur. Batterie sans niveau : le cadran dessine la barre (x 5 à 17, y 9 à 15, sur 24).
HEART_PATH = "M7 13 C2 9.5 0 7 0 4.2 C0 1.8 1.8 0 4 0 C5.3 0 6.4 0.7 7 1.8 C7.6 0.7 8.7 0 10 0 C12.2 0 14 1.8 14 4.2 C14 7 12 9.5 7 13 Z"
CLOUD = "h18 a4.5 4.5 0 0 0 0-9 a6 6 0 0 0 -11.5 -1.5 a4.5 4.5 0 0 0 -6.5 10.5 z"
FLAME = ("M317.0 323.0 C324.0 328.0 326.5 334.0 325.5 338.0 C324.5 342.5 321.5 344.5 318.0 344.5 C313.5 344.5 310.5 341.5 310.5 337.0 "
         "C310.5 333.0 313.5 331.0 314.5 327.5 C316.0 330.5 317.5 331.5 318.5 331.5 C319.5 328.5 318.5 325.5 317.0 323.0 Z")
RAYS = "".join(f'<line x1="12" y1="2.6" x2="12" y2="5" transform="rotate({a} 12 12)"/>' for a in range(0, 360, 45))
STROKE = 'fill="none" stroke="{c}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"'
_CLOUD = f'<path transform="translate(3 {{y}}) scale(0.84)" d="M0 0 {CLOUD}" {STROKE.replace("1.6", "1.9")}/>'
_HORIZON = (f'<g {STROKE}><path d="M7 15 a5 5 0 0 1 10 0"/><line x1="2.5" y1="15" x2="21.5" y2="15"/><line x1="12" y1="4.6" x2="12" y2="6.8"/>'
            '<line x1="5.2" y1="7.6" x2="6.7" y2="9.2"/><line x1="18.8" y1="7.6" x2="17.3" y2="9.2"/>{arrow}</g>')
ICONS = {
    "pas": '<g transform="translate(-120.25 -204.5) translate(14 11.5)"><ellipse cx="114" cy="207.5" rx="3.6" ry="6" transform="rotate(-12 114 207.5)" fill="{c}"/>'
           '<ellipse cx="122.5" cy="202.5" rx="3.6" ry="6" transform="rotate(12 122.5 202.5)" fill="{c}"/></g>',
    "coeur": f'<path transform="translate(3.6 4.2) scale(1.2)" d="{HEART_PATH}" fill="{{c}}"/>',
    "calories": f'<path transform="translate(-306 -321.75)" d="{FLAME}" {STROKE}/><path transform="translate(-306 -321.75)" d="M318.0 335.5 C321.2 338.5 321.2 342.0 318.0 342.0 C314.8 342.0 314.8 338.5 318.0 335.5 Z" fill="{{c}}"/>',
    "batterie": '<rect x="2.5" y="6.5" width="17" height="11" rx="2.4" fill="none" stroke="{c}" stroke-width="1.6"/><rect x="20.2" y="9.6" width="2" height="4.8" rx="0.9" fill="{c}"/>',
    "nuage": _CLOUD.replace("{y}", "18"),
    "soleil": f'<g {STROKE}><circle cx="12" cy="12" r="4.4"/>{RAYS}</g>',
    "lune": f'<path d="M18.5 14.6 A7.4 7.4 0 1 1 10.4 4.8 A6 6 0 0 0 18.5 14.6 Z" {STROKE}/>',
    "pluie": _CLOUD.replace("{y}", "15") + f'<g {STROKE}><line x1="8.5" y1="17.4" x2="7.4" y2="20.6"/><line x1="12.7" y1="17.4" x2="11.6" y2="20.6"/><line x1="16.9" y1="17.4" x2="15.8" y2="20.6"/></g>',
    "neige": _CLOUD.replace("{y}", "15") + '<g fill="{c}"><circle cx="8" cy="19" r="1.3"/><circle cx="12.2" cy="19" r="1.3"/><circle cx="16.4" cy="19" r="1.3"/></g>',
    "orage": _CLOUD.replace("{y}", "15") + f'<path d="M12.8 15.6 l-2.6 3.6 h3.2 l-2 3" {STROKE}/>',
    "brouillard": f'<g {STROKE}><line x1="4" y1="8" x2="20" y2="8"/><line x1="6" y1="12" x2="22" y2="12"/><line x1="2" y1="16" x2="18" y2="16"/></g>',
    "cloche": f'<path d="M6 16.5 V11 a6 6 0 0 1 12 0 V16.5 L19.8 18 H4.2 Z" {STROKE}/><path d="M10.2 20.6 h3.6" {STROKE}/>',
    "lever": _HORIZON.replace("{arrow}", '<path d="M9.8 20.4 L12 18.2 L14.2 20.4"/>'),
    "coucher": _HORIZON.replace("{arrow}", '<path d="M9.8 18.4 L12 20.6 L14.2 18.4"/>'),
}
COLORS = {"pas": STEPS, "coeur": HEART, "calories": CALORIES, "batterie": BATTERY, "lever": SUN, "coucher": SUN, "cloche": "#FFFFFF"}


def svg(name, color=None):
    c = color or COLORS.get(name, WEATHER)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24">{ICONS[name].replace("{c}", c)}</svg>'


# Pixel Watch : le fournisseur système des pas et du cœur est Fitbit, qui n'envoie alors ni titre ni objectif. Demandé
# directement, il donne une jauge (pas et objectif de la personne). Sans Fitbit, la montre prend le fournisseur système.
# Demander une jauge au fournisseur système ne va pas : sur l'émulateur, qui n'en a pas, l'emplacement reste vide
# (essais du 24/12 : Pixel Watch 3, Wear OS 4 et 6).
_FITBIT = "com.fitbit.FitbitMobile/com.fitbit.complications."


# Titre du fournisseur système des pas, dans nos langues (il n'envoie pas d'icône). L'anglais du Royaume-Uni et d'Irlande
# écrit « Steps: » (Wear OS 5, 24/12).
STEPS_TITLES = ("Pas", "Steps", "Steps:", "الخطوات", "Adım", "قدم")


def fitbit(kind):
    """attributs de DefaultProviderPolicy : jauge Fitbit d'abord. [kind] : Steps ou HeartRate"""
    low = kind.lower()
    return (f'primaryProvider="{_FITBIT}offloadable.{low}.Offloadable{kind}ComplicationDataSourceService" primaryProviderType="RANGED_VALUE" '
            f'secondaryProvider="{_FITBIT}{low}.{kind}ComplicationDataSourceService" secondaryProviderType="RANGED_VALUE" ')


def render(jobs):
    """[(svg, largeur, hauteur, chemin.png)] : dessinés par Chrome, fond transparent"""
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        b = p.chromium.launch(channel="chrome")
        page = b.new_page()
        for code, w, h, path in jobs:
            os.makedirs(os.path.dirname(path), exist_ok=True)
            # Fenêtre jamais plus petite que 600 px : dans une très petite fenêtre, Chrome recopiait des bandes de l'image (23/12)
            page.set_viewport_size({"width": max(w, 600), "height": max(h, 600)})
            page.set_content(f'<style>*{{margin:0}}svg{{display:block;width:{w}px;height:{h}px}}</style>{code}')
            page.screenshot(path=path, omit_background=True, clip={"x": 0, "y": 0, "width": w, "height": h})
        b.close()


def icons(slug, names, size=48):
    """drawable-nodpi/ic_<nom>.png, couleurs du cahier ; afficher en 24 px environ"""
    render([(svg(n), size, size, f"{res(slug)}/drawable-nodpi/ic_{n}.png") for n in names])


if __name__ == "__main__":     # planche des icônes : python3 tools/cadrans/commun.py sortie.png
    import sys
    n = len(ICONS)
    cells = "".join(f'<g transform="translate({i * 24} 0)">{ICONS[k].replace("{c}", COLORS.get(k, WEATHER))}</g>' for i, k in enumerate(ICONS))
    render([(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {24 * n} 24"><rect width="100%" height="100%" fill="#111"/>{cells}</svg>', 96 * n, 96, sys.argv[1])])
