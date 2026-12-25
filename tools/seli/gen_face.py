#!/usr/bin/env python3
"""Génère le cadran « Seli · Prière » (faces/seli) : proposition D du cahier des charges (12.1, 18.1).

Watch Face Format v1, hasCode="false" : aucune ligne de code, tout le contenu de prière vient des
complications de l'appli tech.bagaly.seli (six emplacements personnalisables). Sans l'appli : lever et
coucher du soleil, date hégirienne native (Umm al-Qura), le reste vide.

Écrit : Gradle (même AGP / Gradle que apps/seli), manifeste, textes FR/EN, images (lune en 8 phases,
icône), watchface.xml. Les polices Hanken Grotesk (OFL) sont déjà dans res/font (chiffres à chasse fixe).

Usage : python3 tools/seli/gen_face.py   puis   python3 tools/wff/wf.py validate seli
                                              python3 tools/wff/lint_faces.py seli
"""
import math
import os
import sys

from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import hijri  # noqa: E402  (tools/seli/hijri.py)
import langues  # noqa: E402  (arabe, turc, ourdou : tools/seli/langues/*.txt)

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FACE = os.path.join(REPO, "faces", "seli")
RES = os.path.join(FACE, "app", "src", "main", "res")
APP_PACKAGE = "tech.bagaly.seli"

# Palette du cahier (docs/cahier-des-charges.html)
NIGHT, NIGHT_LIGHT = "#FF0F2A2E", "#FF1D4A4F"
SAND, GRAY, SOFT = "#FFF3EAD8", "#FFB9C3BD", "#FFD9DFDB"
GREEN = "#FF8FD19E"
REG, SEMI, BOLD = "hanken_grotesk_regular", "hanken_grotesk_semibold", "hanken_grotesk_bold"
# Graisse déclarée de chaque police (nom WFF, valeur dans le fichier) : une par police, jamais NORMAL. Sans elle, Wear OS 6 peut
# afficher la police du cadran montré juste avant (reproduit le 24/12). REG prend donc LIGHT ; son dessin ne change pas.
FONT_WEIGHTS = {REG: ("LIGHT", 300), SEMI: ("SEMI_BOLD", 600), BOLD: ("BOLD", 700)}
DATE_SIZE = 21                                 # 19 avant le 19/12 ; 22 couperait « mer. 30 sept. · 29 Dhou al-hijja 1448 »

# Positions de la proposition D, en % de la hauteur (centre des éléments), écran de référence 450 px
S = 450
def y(pct): return round(S * pct / 100)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(text)


# ---------------------------------------------------------------- projet Gradle et manifeste
def font(family):
    """Attributs « family » et « weight » d'une balise Font."""
    return f'family="{family}" weight="{FONT_WEIGHTS[family][0]}"'


def declare_font_weights(font_folder):
    """Écrit dans chaque police la graisse déclarée au cadran : si elles diffèrent, Android épaissit les lettres."""
    for family, (_, weight_class) in FONT_WEIGHTS.items():
        path = f"{font_folder}/{family}.ttf"
        file = TTFont(path, recalcTimestamp=False)
        if file["OS/2"].usWeightClass != weight_class:
            file["OS/2"].usWeightClass = weight_class
            file.save(path)


def gradle():
    write(f"{FACE}/settings.gradle.kts", """pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "seli-watchface"
include(":app")
""")
    write(f"{FACE}/build.gradle.kts", """plugins {
    id("com.android.application") version "9.5.3" apply false
}
""")
    write(f"{FACE}/gradle.properties", "org.gradle.jvmargs=-Xmx2048m\nandroid.useAndroidX=true\n")
    write(f"{FACE}/app/build.gradle.kts", """import java.util.Properties

/** Version publiée, commune à l'appli et au cadran (à changer dans les deux build.gradle.kts). */
val SELI_VERSION = "1.2.0"

plugins {
    id("com.android.application")
}

// Signature de publication : clé d'envoi propre à Seli, hors du dépôt (docs/publication.md, section 6). Le fichier
// ~/.seli/signing.properties (storeFile, storePassword, keyAlias, keyPassword) est créé par
// tools/publication/creer_cle.sh ; sans lui, les bundles sortent non signés. SELI_SIGNING : autre fichier (essais).
val signingFile = file(System.getenv("SELI_SIGNING") ?: "${System.getProperty("user.home")}/.seli/signing.properties")
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

// Cadran Watch Face Format v1 : aucune ligne de code (hasCode="false"). Identifiant définitif une fois publié.
android {
    namespace = "tech.bagaly.watchface.seli"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "tech.bagaly.watchface.seli"
        minSdk = 33
        targetSdk = 35
        // Version (règle du 01/12/2026, docs/publication.md) : MAJEUR.MINEUR.CORRECTIF, la même pour l'appli et le
        // cadran ; versionCode = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF (1.0.0 → 10000, 1.1.0 → 10100).
        versionName = SELI_VERSION
        versionCode = SELI_VERSION.split(".").map(String::toInt).let { (a, b, c) -> a * 10_000 + b * 100 + c }
    }

    androidResources {
        // Identifiants de polices inhabituels : le moteur de cadrans de Wear OS garde les polices des
        // complications par identifiant de ressource, tous paquets confondus (essayé au J3 : la police
        // 0x7f020001 de Bogolan remplaçait celle de Seli). Voir stable-ids.txt.
        additionalParameters += listOf("--stable-ids", file("stable-ids.txt").absolutePath)
    }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            // Pas de code : R8 retire les classes R → aucun .dex (exigé par Play pour un cadran WFF).
            isMinifyEnabled = true
            isShrinkResources = false
        }
    }
}
""")
    write(f"{FACE}/app/stable-ids.txt", "".join(
        f"tech.bagaly.watchface.seli:font/{name} = 0x7f02{0x51 + i:04x}\n"
        for i, name in enumerate(("hanken_grotesk_bold", "hanken_grotesk_regular", "hanken_grotesk_semibold"))))
    write(f"{FACE}/app/src/main/AndroidManifest.xml", """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-feature android:name="android.hardware.type.watch" />

    <!-- Un cadran Watch Face Format ne contient AUCUN code exécutable. Aucune permission. -->
    <application
        android:label="@string/app_name"
        android:icon="@drawable/ic_launcher"
        android:hasCode="false">

        <meta-data
            android:name="com.google.android.wearable.standalone"
            android:value="true" />

        <property
            android:name="com.google.wear.watchface.format.version"
            android:value="1" />
        <property
            android:name="com.google.wear.watchface.format.publisher"
            android:value="Bagaly Tech" />
    </application>
</manifest>
""")
    write(f"{RES}/xml/watch_face_info.xml", """<?xml version="1.0" encoding="utf-8"?>
<WatchFaceInfo>
    <Preview value="@drawable/preview" />
    <Category value="CATEGORY_EMPTY" />
    <AvailableInRetail value="false" />
    <MultipleInstancesAllowed value="true" />
    <Editable value="true" />
</WatchFaceInfo>
""")


# ---------------------------------------------------------------- textes
STRINGS = {
    # clé : (anglais, français)
    "app_name": ("Seli Prayer", "Seli Prière"),
    "slot_next": ("Next prayer", "Prochaine prière"),
    "slot_following": ("Prayer after next", "Prière d\\'après"),  # décision du 02/12 (Q2)
    "slot_countdown": ("Countdown", "Compte à rebours"),
    "slot_special": ("Special day", "Jour spécial"),
    "slot_hijri": ("Hijri date", "Date hégirienne"),
    "slot_decor": ("Decoration", "Décor"),
    # Nom clair dans l'éditeur (retours de recette du 03/12, point 4b)
    "slot_ring": ("Ring · progress to the prayer", "Anneau · progression vers la prière"),
    "slot_steps": ("Bottom right", "En bas à droite"),
    "cfg_accent": ("Accent colour", "Couleur d\\'accent"),
    "color_gold": ("Gold", "Or"),
    "color_green": ("Green", "Vert"),
    "color_white": ("White", "Blanc"),
    "cfg_seconds": ("Seconds", "Secondes"),
    # Cadran sans l'appli (retours de recette du 03/12, point 5) : étiquette du repli lever / coucher du soleil, dans
    # la colonne de droite depuis BC91 (06/12 au soir).
    "sun_rise": ("Sunrise", "Lever du soleil"),
    "sun_set": ("Sunset", "Coucher du soleil"),
    # Décision du 04/12 : appli installée mais pas encore réglée (onboarding pas fait)
    # Sur deux lignes : à la place de la colonne de gauche en mode actif, au centre sous l'heure en veille (BC91, 06/12
    # au soir). WFF ne coupe pas sur « \\n » (il dessine une case) : la coupure se fait par la largeur, et des espaces
    # insécables gardent ensemble la fin du texte.
    "open_setup": ("Open Seli to\u00a0set\u00a0up", "Ouvrez Seli pour\u00a0configurer"),
    # Aucune donnée de Seli (Wear OS 6 : appli jamais ouverte, ou désinstallée après coup ; le cadran ne distingue pas
    # les deux cas, essai du 04/12), et cadran sans l'appli (BC91 : le texte long « Ouvrez ou installez l'appli Seli
    # pour les horaires de prière » ne tient pas dans une colonne ; décision du 04/12 au soir, Q7 : le texte couvre
    # « absente » et « installée »).
    "open_or_install": ("Open or install\u00a0Seli", "Ouvrez ou installez\u00a0Seli"),
    # Cadran sans l'appli (repli lever / coucher du soleil) : ce que l'appli apporte et où l'obtenir (décision du 12/12 :
    # le cadran gratuit invite à l'appli). « Horaires de prière : appli Seli » ne tient pas en deux lignes de 134 px.
    # Le toucher ouvre Seli, ou sa page du Play Store si elle est absente. Le cas « aucune donnée » garde « Ouvrez ou
    # installez Seli » : l'appli y est souvent installée mais jamais ouverte.
    "get_seli": ("Prayers: Seli\u00a0app", "Prières\u00a0: appli\u00a0Seli"),
    # TalkBack (BC100, décision du 09/12 au soir) : l'heure (une seule zone, qui ouvre Seli), la date et la batterie.
    # Paramètres de l'heure : 1 = l'heure (calculée : 0-23 en 24 h, 1-12 en 12 h), 2 = [MINUTE_Z] (« 05 »), 3 = « AM »
    # ou « PM » précédé d'une espace, vide en 24 h (BC101). Passés en texte (« %02d » donne « Error ») et tous utilisés
    # (un paramètre sauté donne aussi « Error », essais du 09/12 sur Wear OS 4 et 5).
    "sr_heure": ("%1$s:%2$s%3$s", "%1$s h %2$s%3$s"),
    "sr_batterie": ("Battery %1$s percent", "Batterie %1$s pour cent"),
    # Chaîne vide : une zone de toucher qui la porte n'est pas lue (la lune est un décor).
    "sr_muet": ("", ""),
}


def strings(languages=langues.CODES):
    """Textes en anglais et en français, puis dans [languages] ; l'Anneau 24 h, pas publié, n'est pas traduit au-delà."""
    for folder, i in (("values", 0), ("values-fr", 1)):
        body = "".join(f'    <string name="{k}">{v[i]}</string>\n' for k, v in STRINGS.items())
        write(f"{RES}/{folder}/strings.xml", f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{body}</resources>\n')
    for code in languages:
        src = langues.face(code)
        if set(src) != set(STRINGS) - {"sr_muet"}:
            raise SystemExit(f"cadran, {code} : textes à revoir {sorted(set(src) ^ (set(STRINGS) - {'sr_muet'}))}")
        body = "".join(f'    <string name="{k}">{langues.esc(src.get(k, ""))}</string>\n' for k in STRINGS)
        write(f"{RES}/values-{code}/strings.xml", f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{body}</resources>\n')


# ---------------------------------------------------------------- images
def hexrgb(c, a=255):
    c = c.lstrip("#")[-6:]
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def moon(phase, size=68, ss=6):
    """Phase WFF [MOON_PHASE_TYPE] 0–7 (nouvelle, croissant, 1er quartier, gibbeuse, pleine, …).
    Contour de la partie sombre, léger halo, quelques cratères (maquette D)."""
    ill = [0.0, 0.25, 0.5, 0.75, 1.0, 0.75, 0.5, 0.25][phase]
    waxing = phase <= 4
    N = size * ss
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    px = img.load()
    c = N / 2
    r_halo, r = N * 0.48, N * 0.42
    dark, lit, halo, edge = hexrgb("#24474B"), hexrgb("#F1E6C8"), hexrgb("#F1E6C8", 46), hexrgb("#F1E6C8", 115)
    craters = [(-0.25, -0.33, 0.13), (0.21, 0.17, 0.17), (-0.29, 0.25, 0.09), (0.25, -0.38, 0.08)]
    k = abs(1 - 2 * ill)
    for j in range(N):
        for i in range(N):
            dx, dy = (i + 0.5 - c) / r, (j + 0.5 - c) / r
            d = math.hypot(dx, dy)
            if d > 1:
                if d * r <= r_halo and d * r >= r_halo - N * 0.035:
                    px[i, j] = halo
                continue
            t = k * math.sqrt(max(0.0, 1 - dy * dy))   # demi-largeur de l'ellipse du terminateur
            x = dx if waxing else -dx                       # croissant : éclairé à droite (hémisphère nord)
            on = (x > t) if ill < 0.5 else (x > -t)
            if ill == 0: on = False
            if ill == 1: on = True
            col = lit if on else dark
            if on and any(math.hypot(dx - cx, dy - cy) < cr for cx, cy, cr in craters):
                col = (215, 202, 168, 255)
            if d > 1 - 0.06 and not on:
                col = edge
            px[i, j] = col
    return img.resize((size, size), Image.LANCZOS)


def images():
    d = f"{RES}/drawable-nodpi"
    os.makedirs(d, exist_ok=True)
    for p in range(8):
        moon(p).save(f"{d}/moon_{p}.png")
    # icône : croissant doré sur fond de nuit
    n, ss = 96, 6
    big = Image.new("RGBA", (n * ss, n * ss), (0, 0, 0, 0))
    g = ImageDraw.Draw(big)
    g.ellipse((0, 0, n * ss - 1, n * ss - 1), fill=hexrgb(NIGHT))
    R = n * ss * 0.30
    cx, cy = n * ss * 0.47, n * ss * 0.5
    g.ellipse((cx - R, cy - R, cx + R, cy + R), fill=hexrgb("#D9A441"))
    R2 = R * 0.84
    g.ellipse((cx - R2 + R * 0.42, cy - R2 - R * 0.18, cx + R2 + R * 0.42, cy + R2 - R * 0.18), fill=hexrgb(NIGHT))
    big.resize((n, n), Image.LANCZOS).save(f"{d}/ic_launcher.png")
    # Emblème de Seli (BC91) : le croissant de l'icône, blanc sur fond transparent, teinté de la couleur d'accent par le
    # cadran ; centré sur son encre.
    n2 = 68
    big = Image.new("RGBA", (n2 * ss, n2 * ss), (0, 0, 0, 0))
    g = ImageDraw.Draw(big)
    R = n2 * ss * 0.44
    cx, cy = n2 * ss * 0.40, n2 * ss * 0.5
    g.ellipse((cx - R, cy - R, cx + R, cy + R), fill=(255, 255, 255, 255))
    R2 = R * 0.84
    g.ellipse((cx - R2 + R * 0.42, cy - R2 - R * 0.18, cx + R2 + R * 0.42, cy + R2 - R * 0.18), fill=(0, 0, 0, 0))
    bb = big.getbbox()
    ink = big.crop(bb)
    sq = Image.new("RGBA", (n2 * ss, n2 * ss), (0, 0, 0, 0))
    sq.paste(ink, ((n2 * ss - ink.width) // 2, (n2 * ss - ink.height) // 2))
    sq.resize((n2, n2), Image.LANCZOS).save(f"{d}/seli_croissant.png")
    # Aperçus du sélecteur, un par langue (revue du 01/12, BC22 : l'aperçu mélangeait « Mon 30 Nov » et « Dhohr
    # dans… ») : drawable-nodpi/preview.png en anglais, drawable-fr-nodpi/preview.png en français, captures de
    # l'émulateur (scénario « jour-ordinaire », montre et appli dans la même langue, format 24 h), recadrées à 450 px.
    # aperçu provisoire si aucune capture n'existe encore
    if not os.path.exists(f"{d}/preview.png"):
        prev = Image.new("RGBA", (S, S), (0, 0, 0, 255))
        ImageDraw.Draw(prev).ellipse((0, 0, S - 1, S - 1), fill=hexrgb(NIGHT))
        prev.paste(moon(1, 68), (191, 22), moon(1, 68))
        prev.save(f"{d}/preview.png")


# ---------------------------------------------------------------- watchface.xml
def text(x, yy, w, h, family, size, color, content, align="CENTER", extra=""):
    return (f'<PartText x="{x}" y="{yy}" width="{w}" height="{h}"{extra}><Text align="{align}" ellipsis="TRUE">'
            f'<Font {font(family)} size="{size}" color="{color}">{content}</Font></Text></PartText>')


# Jours (dimanche d'abord, comme [DAY_OF_WEEK]) et mois abrégés de la date système, relevés sur l'émulateur le 05/12
# (« sam. 5 déc. », « Sat 5 Dec ») : la ligne des dates du repli les écrit elle-même (voir watchface()).
GREG_NAMES = {
    "fr": (["dim.", "lun.", "mar.", "mer.", "jeu.", "ven.", "sam."],
           ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."]),
    "en": (["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"],
           ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]),
    # Formes abrégées d'Android (CLDR) : l'arabe et l'ourdou n'abrègent ni les jours ni les mois.
    "ar": (["الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"],
           ["يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"]),
    "tr": (["Paz", "Pzt", "Sal", "Çar", "Per", "Cum", "Cmt"],
           ["Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara"]),
    "ur": (["اتوار", "پیر", "منگل", "بدھ", "جمعرات", "جمعہ", "ہفتہ"],
           ["جنوری", "فروری", "مارچ", "اپریل", "مئی", "جون", "جولائی", "اگست", "ستمبر", "اکتوبر", "نومبر", "دسمبر"]),
}


# Ligne des dates du repli (date système) : jour, date grégorienne, puis date hégirienne (voir watchface()).
# « %s » pour un nombre calculé par une fonction (floor, clamp) : avec « %d », le moteur de Wear OS 4 plante quand la montre
# écrit ses nombres en chiffres orientaux (arabe d'Égypte… : « NumberFormatException: ٠ », 23/12 ; règle 11 du linter).
DATE_LINE_FMT = "%s %s %s · %d %s %d"
ZWSP = "\u200b"


def tpl(fmt, *exprs):
    return "<Template>" + fmt + "".join(f'<Parameter expression="{e}" />' for e in exprs) + "</Template>"


AMB_HIDE = '<Variant mode="AMBIENT" target="alpha" value="0" />'
# Seli pas encore réglé (onboarding pas fait) : chaque fournisseur de l'appli envoie « Régler » avec le titre « Seli »
# (SeliComplicationService.setup) ; aucune donnée réglée n'a ce titre (noms de prière, lieu, marques de la pastille).
# Le cadran ne montre alors que l'heure, la date et « Ouvrez Seli pour configurer » (décision du 04/12).
SETUP = '[COMPLICATION.TITLE] == "Seli"'


def unless_setup(tag, content, setup=""):
    """[content] d'ordinaire ; [setup] (rien par défaut) quand Seli n'est pas encore réglé."""
    when = setup or f'<Group name="a_regler_{tag}" x="0" y="0" width="1" height="1" />'
    return (f'<Condition><Expressions><Expression name="a_regler_{tag}">{SETUP}</Expression></Expressions>'
            f'<Compare expression="a_regler_{tag}">{when}</Compare><Default>{content}</Default></Condition>')
ACCENT, RING = "[CONFIGURATION.accent.0]", "[CONFIGURATION.accent.1]"

# Colonnes (proposition D) : deux colonnes de même largeur, centrées sur l'axe
COL_W, COL_GAP = 134, 10
LEFT_X = S // 2 - COL_GAP // 2 - COL_W     # 89
RIGHT_X = S // 2 + COL_GAP // 2            # 231
COL_Y, COL_H = y(62) - 30, 72              # bloc nom + heure autour de 62 %, sous les chiffres


# Heure d'une colonne en 12 h (décision du 01/12, BC27) : « 12:53 » en 26 px puis « PM » en 15 px juste après,
# centrés ensemble. L'appli écrit « 12:53 PM » (un seul caractère entre les deux) ; une heure qui ne finit pas par
# « M » (autre fournisseur, format 24 h) est écrite telle quelle. Chasses de Hanken Grotesk (chiffres à chasse
# fixe) : 15 px par chiffre en Bold 26, deux-points 6, « ≈ » 15 et espace 7 ; « AM » / « PM » ≈ 22 en SemiBold 15.
# Seulement « h:mm AM » / « h:mm PM » : « AM » ou « PM » à la fin et les deux-points 6 caractères avant la fin (revue
# du 02/12 : « 72 BPM » d'un autre fournisseur était coupé ; une espace ne se compare pas dans une expression WFF).
T_ = "[COMPLICATION.TEXT]"
N_ = f"textLength({T_})"
AMPM_W, AMPM_GAP = 22, 3
_time_ids = [0]
ENDS_AMPM = f'(subText({T_}, {N_} - 2, {N_}) == "AM" || subText({T_}, {N_} - 2, {N_}) == "PM")'
# « 7:15 AM » (appli : un caractère entre l'heure et AM / PM) ou « 8:28AM » (fournisseur système du lever du soleil,
# retours de recette du 03/12, point 6) : les deux-points 6 ou 5 caractères avant la fin.
AMPM_SPACE = f'[IS_24_HOUR_MODE] == 0 &amp;&amp; {N_} &gt;= 6 &amp;&amp; {ENDS_AMPM} &amp;&amp; subText({T_}, {N_} - 6, {N_} - 5) == ":"'
AMPM_TIGHT = f'{N_} &gt;= 5 &amp;&amp; {ENDS_AMPM} &amp;&amp; subText({T_}, {N_} - 5, {N_} - 4) == ":"'


def column_time(x, color):
    """heure d'une colonne : « 12:53 » + « PM » plus petit en 12 h, sinon le texte tel quel (y = 28, h = 38)"""
    _time_ids[0] += 1
    k = _time_ids[0]
    plain = text(x, 28, COL_W, 38, BOLD, 26, color, tpl("%s", T_))

    def split(main_n, tag):
        main_w = f"(15 * {main_n} - 9 - clamp({main_n} - 5, 0, 1) * 8)"
        left = f"(({COL_W} - {main_w} - {AMPM_GAP + AMPM_W}) / 2)"
        main = (f'<PartText x="{x}" y="28" width="{COL_W}" height="38">'
                f'<Transform target="x" value="{x} + {left}" /><Transform target="width" value="{COL_W} - {left}" />'
                f'<Text align="START" ellipsis="TRUE"><Font {font(BOLD)} size="26" color="{color}">'
                f'{tpl("%s", f"subText({T_}, 0, {main_n})")}</Font></Text></PartText>')
        suffix = (f'<PartText x="{x}" y="{AMPM_Y}" width="{AMPM_W + 8}" height="20">'
                  f'<Transform target="x" value="{x} + {left} + {main_w} + {AMPM_GAP}" />'
                  f'<Text align="START"><Font {font(SEMI)} size="15" color="{color}">'
                  f'{tpl("%s", f"subText({T_}, {N_} - 2, {N_})")}</Font></Text></PartText>')
        return f'<Group name="heure_{tag}{k}" x="0" y="0" width="{x + COL_W}" height="{COL_H}">{main}{suffix}</Group>'
    return (f'<Condition><Expressions><Expression name="ampm{k}">{AMPM_SPACE}</Expression>'
            f'<Expression name="ampmserre{k}">{AMPM_TIGHT}</Expression></Expressions>'
            f'<Compare expression="ampm{k}">{split(f"({N_} - 3)", "ampm")}</Compare>'
            f'<Compare expression="ampmserre{k}">{split(f"({N_} - 2)", "ampmserre")}</Compare>'
            f'<Default>{plain}</Default></Condition>')


AMPM_Y = 41


def column(x, title_color, time_color, title_expr="[COMPLICATION.TITLE]", local=True):
    """nom au-dessus, heure dessous, dans les coordonnées de l'emplacement de la colonne"""
    return (text(x, 0, COL_W, 26, SEMI, 19, title_color, tpl("%s", title_expr))
            + column_time(x, time_color))


def watchface():
    cx = S // 2
    ring_r = 200
    parts = []
    add = parts.append

    # --- fond : dégradé de nuit (noir en veille)
    add(f'''<Group name="fond" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}
      <PartDraw x="0" y="0" width="{S}" height="{S}"><Ellipse x="0" y="0" width="{S}" height="{S}"><Fill color="{NIGHT}"><RadialGradient centerX="{cx}" centerY="{y(30)}" radius="{round(S * 0.7)}" colors="{NIGHT_LIGHT} {NIGHT}" positions="0 1" /></Fill></Ellipse></PartDraw>
    </Group>''')

    # Messages d'avant l'appli (« Ouvrez Seli pour configurer », « Ouvrez ou installez Seli ») : BC91, décision du 06/12
    # au soir. En mode actif, ils prennent la place de la colonne de gauche (86 à 220 px), sur deux lignes, comme une
    # colonne : la colonne de droite, déclarée après et dessinée par-dessus, ne peut plus les couper, quelle que soit
    # l'appli qu'elle montre (en WFF v1, un emplacement ne sait rien des données d'un autre). Ils finissent à 310 px,
    # au-dessus du compte à rebours (311 px), qui peut montrer une autre appli. En veille, la colonne de droite est
    # masquée : ils restent au centre, sous l'heure (point 6 du 04/12 au soir), en 23 px.
    msg_x, msg_y, msg_w, msg_h = cx - 130, 252, 260, 64      # veille : deux lignes de 23 px au centre
    cm_y, cm_h = 252, 58                                      # actif : deux lignes de 18 px dans la colonne de gauche
    # Zone des caches : la place des deux colonnes, de 86 à 364 px et de 249 à 319 px. Elle englobe le message actif
    # (colonne de gauche), le message de veille (au centre, 91 à 359 px) et l'emblème de Seli (colonne de droite).
    mk = (LEFT_X, COL_Y, RIGHT_X + COL_W - LEFT_X, 70)

    def gradient(w, h, x0, y0):
        """rectangle peint du dégradé du fond, pour une boîte d'origine absolue (x0, y0)"""
        return (f'<PartDraw x="0" y="0" width="{w}" height="{h}"><Rectangle x="0" y="0" width="{w}" height="{h}"><Fill color="{NIGHT}">'
                f'<RadialGradient centerX="{cx - x0}" centerY="{y(30) - y0}" radius="{round(S * 0.7)}" colors="{NIGHT_LIGHT} {NIGHT}" positions="0 1" /></Fill></Rectangle></PartDraw>')

    def fading(name, x, y_, w, h, content, depth=4):
        """[content] dans [depth] groupes imbriqués qui s'effacent chacun en veille. Wear OS 6 et 7 animent la
        transparence au passage entre actif et veille, et celle de groupes imbriqués se multiplie : à mi-chemin, quand
        le fond est à a, ce contenu est à a⁴ (a⁵ dans un emplacement qui s'efface aussi). Presque transparent pendant le
        passage, opaque en mode actif (BC93, essais du 08/12 sur 5566)."""
        return (f'<Group name="{name}1" x="{x}" y="{y_}" width="{w}" height="{h}">{AMB_HIDE}'
                + ''.join(f'<Group name="{name}{i}" x="0" y="0" width="{w}" height="{h}">{AMB_HIDE}' for i in range(2, depth + 1))
                + content + '</Group>' * depth)

    def masks(ox, oy):
        """caches des messages, dans un emplacement d'origine (ox, oy) : un fond noir qui ne s'efface jamais, puis le
        dégradé du fond en mode actif seulement (BC93, 08/12). Wear OS 6 et 7 animent le passage entre actif et veille :
        le dégradé s'efface au même rythme que le fond, et le noir dessous ne laisse jamais voir les messages. Avant,
        deux caches s'effaçaient ensemble (dégradé en actif, noir en veille) et laissaient voir à mi-chemin un rectangle
        et les messages dessous (vidéo du 08/12 sur la Pixel Watch 3).
        Sous le dégradé, un bord du dégradé plus grand d'1 px cache en mode actif le bord lissé du noir (sinon, liseré
        sombre) ; il s'efface plus vite que le reste (voir fading), sinon il éclaircissait ce bord pendant le passage.
        Un noir de largeur nulle en mode actif (largeur de veille par une Variant) a été essayé : la largeur s'anime
        aussi, et le runtime dessinait un bloc noir à droite de l'écran pendant le passage."""
        mx, my, mw, mh = mk
        gx, gy, gw, gh = mx - 1, my - 1, mw + 2, mh + 2
        return (f'<Group name="cache_noir" x="{mx - ox}" y="{my - oy}" width="{mw}" height="{mh}">'
                f'<PartDraw x="0" y="0" width="{mw}" height="{mh}"><Rectangle x="0" y="0" width="{mw}" height="{mh}"><Fill color="#FF000000" /></Rectangle></PartDraw></Group>'
                + fading("cache_bord", gx - ox, gy - oy, gw, gh, gradient(gw, gh, gx, gy))
                + f'<Group name="cache_actif" x="{mx - ox}" y="{my - oy}" width="{mw}" height="{mh}">{AMB_HIDE}{gradient(mw, mh, mx, my)}</Group>')

    # Passage entre actif et veille (Wear OS 6 et 7) : le message actif s'efface et celui de veille apparaît en même
    # temps ; à mi-chemin, les deux se superposaient (« Open SeOpen Seli », essai du 08/12 sur 5566). Chacun est dans
    # trois groupes de plus qui s'effacent (ou apparaissent) aussi : leurs transparences se multiplient, le premier a
    # presque disparu avant que le second se montre (BC93).
    def nested(w, h, content, hidden_in_ambient):
        var = AMB_HIDE if hidden_in_ambient else '<Variant mode="AMBIENT" target="alpha" value="255" />'
        alpha = "" if hidden_in_ambient else ' alpha="0"'
        return (''.join(f'<Group name="fondu{i}" x="0" y="0" width="{w}" height="{h}"{alpha}>{var}' for i in range(1, 4))
                + content + '</Group>' * 3)

    def col_msg(name, content, ox=0, oy=0, launch=""):
        """message en mode actif, à la place de la colonne de gauche ; zone tactile de 80 px de haut (linter)"""
        return (f'<Group name="{name}" x="{LEFT_X - ox}" y="{COL_Y - oy}" width="{COL_W}" height="80">{AMB_HIDE}{launch}'
                + nested(COL_W, 80, f'<PartText x="0" y="{cm_y - COL_Y}" width="{COL_W}" height="{cm_h}"><Text align="CENTER" maxLines="2" ellipsis="TRUE">'
                         f'<Font {font(SEMI)} size="18" color="{ACCENT}">{content}</Font></Text></PartText>', True)
                + '</Group>')

    def amb_msg(name, content, ox=0, oy=0):
        """le même message en veille, au centre sous l'heure"""
        return (f'<Group name="{name}" x="{msg_x - ox}" y="{msg_y - oy}" width="{msg_w}" height="{msg_h}" alpha="0">'
                f'<Variant mode="AMBIENT" target="alpha" value="255" />'
                + nested(msg_w, msg_h, f'<PartText x="{(msg_w - 180) // 2}" y="0" width="180" height="{msg_h}"><Text align="CENTER" maxLines="2" ellipsis="TRUE">'
                         f'<Font {font(SEMI)} size="23" color="{ACCENT}">{content}</Font></Text></PartText>', False)
                + '</Group>')

    def both_msg(name, content, ox=0, oy=0, launch=""):
        return col_msg(name, content, ox, oy, launch) + amb_msg(name + "_veille", content, ox, oy)

    # Message « Ouvrez ou installez Seli » (aucune donnée : NO_DATA, aucune branche dessinée) dessiné juste sur le fond,
    # SOUS tous les emplacements : l'anneau et la colonne de gauche le recouvrent de leurs caches dès qu'ils ont une
    # donnée ou reçoivent « Vide » (EMPTY). Sans toucher (question 4 du 05/12, acceptée le 06/12).
    add(both_msg("sans_donnee", "@string/open_or_install"))
    # Emblème de Seli à la place de la colonne de droite (BC91, cas a : la colonne de droite est Seli, sans donnée ou
    # pas encore réglé, et ne dessine rien) : le message seul à gauche laissait un trou à droite. Dessiné sous tous les
    # emplacements, en mode actif seulement ; la colonne de droite le recouvre en entier dès qu'elle dessine quelque
    # chose ou reçoit « Vide ». Même structure qu'une colonne : un titre, puis le croissant à la place de l'heure.
    # Il finit à 310 px, au-dessus du compte à rebours (311 px).
    # Depuis BC93 (08/12), les caches de l'anneau et de la colonne de gauche couvrent aussi la place de l'emblème : il
    # ne reste visible que si aucun des deux ne dessine (Seli jamais ouverte : NO_DATA partout). Quand Seli n'est pas
    # encore réglé, ou que le repli du soleil n'a pas d'heure, c'est la colonne de droite qui le redessine.
    def emblem(name, x, y_, hide=True):
        return (f'<Group name="{name}" x="{x}" y="{y_}" width="{COL_W}" height="{cm_y + cm_h - COL_Y}">{AMB_HIDE if hide else ""}'
                + text(0, 0, COL_W, 26, SEMI, 19, GRAY, "Seli")
                + f'<PartImage x="{COL_W // 2 - 16}" y="29" width="32" height="32" tintColor="{ACCENT}"><Image resource="seli_croissant" /></PartImage></Group>')
    add(emblem("msg_embleme", RIGHT_X, COL_Y))

    # L'anneau est le PREMIER emplacement déclaré : l'éditeur de Wear OS 4 teste le rectangle entier de l'anneau
    # (400 × 400) et donne le toucher au dernier emplacement déclaré ; déclaré après la pastille, la date et le
    # décor, il les rendait impossibles à personnaliser (essai du 30/11).
    # --- anneau : part écoulée depuis le moment précédent (RANGED_VALUE de la complication principale).
    #     Emplacement à part : Wear OS 6 rogne le dessin d'un emplacement à la FORME de sa zone (essayé), donc
    #     l'anneau (zone en arc) et la colonne de gauche (zone rectangulaire) ne peuvent pas partager un emplacement.
    # Piste et part écoulée dessinées par l'emplacement (retours de recette du 03/12, point 5) : sans l'appli, ou avec
    # « Vide », l'anneau disparaît au lieu de rester une piste vide.
    track = (f'<PartDraw x="0" y="0" width="{S}" height="{S}"><Arc centerX="{cx}" centerY="{cx}" width="{2 * ring_r}" height="{2 * ring_r}" startAngle="0" endAngle="359.9">'
             f'<Stroke color="#1AFFFFFF" thickness="7" /></Arc></PartDraw>')
    arc = (f'<PartDraw x="0" y="0" width="{S}" height="{S}"><Arc centerX="{cx}" centerY="{cx}" width="{2 * ring_r}" height="{2 * ring_r}" startAngle="0" endAngle="0">'
           f'<Transform target="endAngle" value="360 * clamp(([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / clamp([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN], 0.0001, 1000000000), 0, 1)" />'
           f'<Stroke color="{RING}" thickness="7" cap="ROUND" /></Arc></PartDraw>')
    # Zone ovale de tout l'écran (et non plus l'arc de l'anneau) : Wear OS 6 rogne le dessin d'un emplacement à sa
    # zone, et l'anneau doit aussi peindre le cache du message. Dans l'éditeur de Wear OS 6, le contour de l'anneau est
    # le bord de l'écran ; l'anneau, déclaré le premier, y perd tous les chevauchements (essai du 05/12).
    # La veille masque la piste et l'arc, pas le cache. « Vide » (EMPTY) peint aussi le cache (BC91, cas rare « anneau
    # et colonne de gauche sur Vide » : quand la colonne de gauche reçoit NO_DATA, c'est l'anneau qui cache le message).
    ring_draw = f'<Group name="anneau_dessin" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}{track}{arc}</Group>'
    add(f'''<ComplicationSlot slotId="7" displayName="slot_ring" x="0" y="0" width="{S}" height="{S}" supportedTypes="RANGED_VALUE EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.NextPrayerService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingOval x="0" y="0" width="{S}" height="{S}" />
      <Complication type="RANGED_VALUE">{masks(0, 0)}{unless_setup("anneau", ring_draw)}</Complication>
      <Complication type="EMPTY">{masks(0, 0)}</Complication>
    </ComplicationSlot>''')

    # --- zones neutres (retours de recette du 03/12, point 3). Sur Wear OS 4, toucher l'heure ou la lune ouvrait Seli :
    #     la zone tactile de l'anneau est le carré entier de sa BoundingArc. WFF v1 limite la scène à huit emplacements
    #     (Seli en a huit) ; ces zones sont donc des groupes tactiles sans action : « Launch » vers le paquet du cadran,
    #     qui n'a aucune activité (le moteur écrit « there is no intent to launch » et ne fait rien, essai du 03/12).
    #     Déclarées juste après l'anneau, elles passent devant lui ; les emplacements déclarés ensuite (date, pastille,
    #     colonnes…) gardent leur action. Deux tuiles sans chevauchement, ≥ 80 px de côté, < 20 % de l'écran (linter) :
    #     la ligne de l'heure, et la lune avec la pastille ; coins à moins de 190 px du centre (bande de l'anneau :
    #     182 à 218 px).
    #     TalkBack (BC100) : la zone de l'heure lit l'heure, celle de la lune se tait (chaîne vide).
    invisible = ('<PartDraw x="0" y="0" width="1" height="1"><Rectangle x="0" y="0" width="1" height="1">'
                 '<Fill color="#00000000" /></Rectangle></PartDraw>')
    launch = '<Launch target="tech.bagaly.watchface.seli" />'
    hx0, hy0, hx1, hy1 = 55, 161, 395, 249

    # Une seule zone, sans aucune branche (BC101) : Wear OS 4 expose aussi une branche Compare inactive après une
    # mise à jour de l'appli (« 11 h 53 PM » collé en haut à gauche, en 24 h, essai du 09/12 sur 5554). L'heure 12 / 24 h
    # se calcule, les minutes viennent avec leur zéro ([MINUTE_Z]) et le suffixe « AM » / « PM » (vide en 24 h) est
    # découpé dans un texte : tout est passé en texte au ScreenReader (essai du 09/12 sur 5554 en 12 et 24 h).
    hour = "[HOUR_0_23] * [IS_24_HOUR_MODE] + [HOUR_1_12] * (1 - [IS_24_HOUR_MODE])"
    ampm = ("subText(&quot; AM PM&quot;, (1 - [IS_24_HOUR_MODE]) * [AMPM_STATE] * 3, "
            "(1 - [IS_24_HOUR_MODE]) * ([AMPM_STATE] * 3 + 3))")
    add(f'''<Group name="neutre_heure" x="{hx0}" y="{hy0}" width="{hx1 - hx0}" height="{hy1 - hy0}">{launch}<ScreenReader stringId="sr_heure"><Parameter expression="{hour}" /><Parameter expression="[MINUTE_Z]" /><Parameter expression="{ampm}" /></ScreenReader>
      {invisible}
    </Group>''')
    add(f'''<Group name="neutre_lune" x="165" y="47" width="120" height="88">{launch}<ScreenReader stringId="sr_muet" />
      {invisible}
    </Group>''')

    # Toucher des messages d'avant l'appli (décision du 05/12 au soir, question 4) : ouvre Seli (Play Store si elle est
    # absente), seulement quand un message est affiché ; jamais à la place d'une autre appli posée dans une colonne.
    # L'action est dans les branches de la colonne de gauche qui dessinent un message (« Ouvrez Seli pour configurer »,
    # repli lever / coucher du soleil), sur le message en mode actif (à la place de la colonne de gauche depuis BC91) :
    # un Launch dans une branche remplace l'action du fournisseur (essai du 05/12).
    # Le message « Ouvrez ou installez Seli » (aucune donnée) n'a pas d'action : un emplacement sans donnée garde le
    # toucher de son rectangle (Wear OS 6, essais du 05/12 au soir : appli jamais lancée, colonne « Vide »), et seule
    # une zone posée au-dessus des colonnes, en permanence, l'ouvrirait (refusé par Daouda).

    # --- décor de l'appli : petit emblème à 6 h (étoile à huit branches, croissant en Ramadan)
    #     Symétrie haut / bas (décision du 04/12, mesurée sur capture 454 px) : 10 px entre l'anneau et le haut du halo
    #     de la lune, 10 px entre le bas de l'étoile et l'anneau (15 avant) ; le décor descend de 5 px (centre à 402)
    #     et la ligne batterie · pas monte de 3 px : 12 px entre le séparateur et l'étoile (4 avant).
    dsz, dcy = 26, 402
    add(f'''<ComplicationSlot slotId="5" displayName="slot_decor" x="{cx - dsz // 2}" y="{dcy - dsz // 2}" width="{dsz}" height="{dsz}" supportedTypes="SMALL_IMAGE EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.DecorService" primaryProviderType="SMALL_IMAGE" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{dsz}" height="{dsz}" />
      <Complication type="SMALL_IMAGE"><PartImage x="0" y="0" width="{dsz}" height="{dsz}"><Image resource="[COMPLICATION.SMALL_IMAGE]" /></PartImage></Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- lune : phase réelle du jour (donnée native, aucune donnée de l'appli)
    m = 34
    conds = "".join(f'<Compare expression="p{k}"><PartImage x="{cx - m // 2}" y="{y(12.5) - m // 2}" width="{m}" height="{m}"><Image resource="moon_{k}" /></PartImage></Compare>' for k in range(8))
    exprs = "".join(f'<Expression name="p{k}">[MOON_PHASE_TYPE] == {k}</Expression>' for k in range(8))
    add(f'''<Group name="lune" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}
      <Condition><Expressions>{exprs}</Expressions>{conds}</Condition>
    </Group>''')

    # --- pastille (jour spécial) : rien les jours ordinaires ; largeur adaptée au texte ; couleur selon
    #     le nombre d'espaces sans chasse du titre (1 or, 2 neutre, 3 gris : voir SpecialDayService)
    # Pastille : zone de 80 à 132 px (sous la lune, au-dessus des dates), toujours à l'intérieur de l'anneau
    # (au moins 12 px d'écart). Trois formats selon la longueur (demande de Daouda, 30/11 : texte plus grand) :
    #   ≤ 22 caractères : une ligne en 19 px ; 23 à 27 : une ligne en 17 px ; ≥ 28 : deux lignes en 17 px,
    #   coupées là où l'appli a laissé la seule espace sécable (Labels.badgeForFace).
    #   Les groupes « _maxNN » indiquent au linter la longueur des textes qu'ils reçoivent.
    pz_y, pz_h = 80, 52
    n = "textLength([COMPLICATION.TEXT])"

    px0, pw = cx - 132, 264                      # emplacement à la taille de sa zone (point 3 du 03/12)
    pc = cx - px0                                # centre de l'écran dans l'emplacement

    def pill(fill, border, color, tag):
        def one_line(per_char, pad, size, h, name):
            w = f"clamp({n} * {per_char} + {pad}, 64, 262)"
            top = (pz_h - h) // 2
            return (f'<Group name="{name}" x="0" y="0" width="{pw}" height="{pz_h}">'
                    f'<PartDraw x="0" y="0" width="{pw}" height="{pz_h}">'
                    f'<RoundRectangle x="{pc}" y="{top}" width="0" height="{h}" cornerRadiusX="{h // 2}" cornerRadiusY="{h // 2}">'
                    f'<Transform target="width" value="{w}" /><Transform target="x" value="{pc} - ({w}) / 2" />'
                    f'<Fill color="{fill}" /><Stroke color="{border}" thickness="1.5" /></RoundRectangle></PartDraw>'
                    + text(pc - 118, top, 236, h, SEMI, size, color, tpl("%s", "[COMPLICATION.TEXT]")) + '</Group>')
        two_w = 248
        two = (f'<Group name="pill_{tag}_long" x="0" y="0" width="{pw}" height="{pz_h}">'
               f'<PartDraw x="0" y="0" width="{pw}" height="{pz_h}">'
               # 2 px de moins en haut et en bas : la pastille sur deux lignes laissait 5 px seulement au-dessus de la date
               f'<RoundRectangle x="{pc - two_w // 2}" y="2" width="{two_w}" height="{pz_h - 4}" cornerRadiusX="19" cornerRadiusY="19">'
               f'<Fill color="{fill}" /><Stroke color="{border}" thickness="1.5" /></RoundRectangle></PartDraw>'
               f'<PartText x="{pc - 114}" y="3" width="228" height="{pz_h - 6}"><Text align="CENTER" maxLines="2" ellipsis="TRUE">'
               f'<Font {font(SEMI)} size="17" color="{color}">{tpl("%s", "[COMPLICATION.TEXT]")}</Font></Text></PartText></Group>')
        # Texte vide (jour ordinaire, avant un jour spécial dans la timeline) : pas de pastille.
        return (f'<Condition><Expressions><Expression name="vide_{tag}">{n} == 0</Expression>'
                f'<Expression name="deux_{tag}">{n} &gt;= 28</Expression>'
                f'<Expression name="moyen_{tag}">{n} &gt;= 23 &amp;&amp; {n} &lt; 28</Expression></Expressions>'
                f'<Compare expression="vide_{tag}"><Group name="pill_{tag}_vide" x="0" y="0" width="1" height="1" /></Compare>'
                f'<Compare expression="deux_{tag}">{two}</Compare>'
                f'<Compare expression="moyen_{tag}">{one_line(8.6, 28, 17, 34, f"pill_{tag}_max27")}</Compare>'
                f'<Default>{one_line(10.6, 28, 19, 36, f"pill_{tag}_max22")}</Default></Condition>')

    # Emplacement à la taille de sa zone (point 3 du 03/12 : sur Wear OS 4, la zone tactile est le rectangle de
    # l'emplacement, pas sa BoundingBox ; à 450 px de large, la pastille prenait les touchers de l'anneau).
    # Jour ordinaire (recette du 04/12 au soir, point 9) : « Jour spécial » envoie la date hégirienne pour les autres
    # cadrans, avec un titre de quatre espaces sans chasse ; le cadran Seli n'en dessine pas de pastille.
    pill_long = f'''
        <Condition><Expressions><Expression name="ordinaire">textLength([COMPLICATION.TITLE]) == 4</Expression><Expression name="or">textLength([COMPLICATION.TITLE]) == 1</Expression><Expression name="gris">textLength([COMPLICATION.TITLE]) == 3</Expression></Expressions>
          <Compare expression="ordinaire"><Group name="pill_ordinaire" x="0" y="0" width="1" height="1" /></Compare>
          <Compare expression="or"><Group name="pill_or" x="0" y="0" width="{pw}" height="{pz_h}">{pill("#2ED9A441", "#73D9A441", "#FFF3D48A", "or")}</Group></Compare>
          <Compare expression="gris"><Group name="pill_gris" x="0" y="0" width="{pw}" height="{pz_h}">{pill("#14F3EAD8", "#40F3EAD8", SOFT, "gris")}</Group></Compare>
          <Default><Group name="pill_neutre" x="0" y="0" width="{pw}" height="{pz_h}">{pill("#1FF3EAD8", "#66F3EAD8", "#FFEFE7D6", "neutre")}</Group></Default>
        </Condition>'''
    add(f'''<ComplicationSlot slotId="3" displayName="slot_special" x="{px0}" y="{pz_y}" width="{pw}" height="{pz_h}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.SpecialDayService" primaryProviderType="LONG_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{pw}" height="{pz_h}" />
      <Complication type="LONG_TEXT"><Group name="pastille_longue" x="0" y="0" width="{pw}" height="{pz_h}">{unless_setup("pastille", pill_long)}
      </Group></Complication>
      <Complication type="SHORT_TEXT"><Group name="pill_court" x="0" y="0" width="{pw}" height="{pz_h}">{unless_setup("pastille_courte", pill("#1FF3EAD8", "#66F3EAD8", "#FFEFE7D6", "court"))}</Group></Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- ligne des dates : « dim. 29 nov. · 18 Joumada II 1448 » (date grégorienne native + complication)
    dy, dh = 147 - 14, 28                      # sous la zone de la pastille (80 à 132 px)
    greg = ("%s %d %s", "[DAY_OF_WEEK_S]", "[DAY]", "[MONTH_S]")
    # Sans l'appli, Wear OS 6 ne dessine pas la branche EMPTY (essayé) : le repli est le fournisseur système
    # DATE (SHORT_TEXT), dont on n'affiche pas le texte ; la branche SHORT_TEXT montre la date grégorienne et
    # la date hégirienne native (Umm al-Qura, sans décalage ni bascule au Maghrib, cahier 18.1).
    # Date grégorienne native TOUJOURS dessinée (demande de Daouda, 30/11), centrée seule, hors de l'emplacement :
    # elle reste si l'emplacement n'a rien (appli désinstallée après coup → « pas de donnée », branche EMPTY non
    # dessinée par Wear OS 6, moteur Wear OS 4 après un redémarrage). Quand l'emplacement a une donnée, il pose
    # dessus un cache peint comme le fond (même dégradé, recalé sur la ligne ; noir en veille) et dessine la ligne
    # complète centrée « lun. 30 nov. · 21 Joumada II 1448 » (une ligne coupée au centre était décalée de 23 px).
    # TalkBack (BC102, décision du 10/12) : plus de zone ici. La montre lit les emplacements avant les zones du cadran :
    # la date du jour venait après les pas. L'emplacement de la date hégirienne lit toute la ligne d'un seul cadre,
    # juste après l'anneau : « jeudi 10 décembre, 2 Rajab 1448 » (description de HijriDateService).
    add(f'<Group name="date_gregorienne" x="0" y="{dy}" width="{S}" height="{dh}">'
        + text(22, 0, 406, dh, REG, DATE_SIZE, SOFT, tpl(*greg)) + '</Group>')
    # Le cache ne couvre que la date grégorienne seule (± 120 px autour du centre) : plus large, il masquait l'anneau.
    # Le rectangle noir (veille) est rentré de 2 px : sinon l'anticrénelage du dégradé laissait un liseré sombre.
    # Le dégradé est en deux morceaux (BC93, 08/12) : sur le noir, il s'efface comme le fond ; sa bordure de 2 px,
    # posée sur le fond, s'efface plus vite (voir fading) : sinon elle éclaircissait un cadre autour de la date
    # pendant le passage entre actif et veille (Wear OS 6 et 7).
    mw, dx0 = 240, 48                          # emplacement de 48 à 402 px, coordonnées locales
    mx0 = cx - mw // 2                         # bord gauche du cache, en coordonnées de l'écran
    mask = (f'<PartDraw x="{mx0 - dx0}" y="0" width="{mw}" height="{dh}"><Rectangle x="2" y="2" width="{mw - 4}" height="{dh - 4}"><Fill color="#FF000000" /></Rectangle></PartDraw>'
            + fading("cache_date_bord", mx0 - dx0, 0, mw, dh, gradient(mw, dh, mx0, dy))
            + f'<Group name="cache_date" x="{mx0 + 2 - dx0}" y="2" width="{mw - 4}" height="{dh - 4}">{AMB_HIDE}{gradient(mw - 4, dh - 4, mx0 + 2, dy + 2)}</Group>')
    # Repli sans l'appli ou date système (SHORT_TEXT) : « sam. 5 déc. · 25 Joum. II 1448 » / « Sat 5 Dec · 25 Jum. II
    # 1448 », centrée (décision du 05/12 au soir ; avant : mois hégirien en chiffres, « 25/06/1448 »).
    # Une seule PartText en calendrier hégirien (Umm al-Qura), alignée au centre sur toute la largeur de l'emplacement :
    # le moteur centre lui-même la ligne entière, dans la police du cadran, sans table de décalages. WFF v1 ne lit le
    # calendrier hégirien que dans une PartText (paramètres du modèle et ses propres Transform ; ni les groupes ni les
    # conditions, essais du 05/12 sur Wear OS 4 et 6) : la date grégorienne y est donc recalculée depuis l'année et le
    # jour de l'année hégiriens (table des débuts d'année tirée de java.time, identique à l'ICU de la montre, puis
    # algorithme civil grégorien, valable de 2000 à 2099). Noms des mois hégiriens : formes courtes du glossaire ; jours
    # et mois grégoriens : GREG_NAMES (autres langues que le français : anglais). Les noms sont tirés par subText d'une
    # chaîne où chacun est complété à la même longueur par des espaces sans chasse (U+200B, invisibles).
    # Une seule ligne, sans transparence calculée (BC92, décision du 07/12) : une seconde ligne « date hégirienne
    # seule » prenait le relais hors de la table (après 2088) par une transparence sur l'année ; une fois, sur Wear OS 4
    # (petit écran, 06/12), les deux se sont affichées superposées. Après 2088, la partie grégorienne serait fausse.
    starts = hijri.year_starts()
    y0, y1 = hijri.FIRST_YEAR, hijri.LAST_YEAR
    leaps = [yr for yr in range(y0, y1 + 1) if starts[yr + 1] - starts[yr] == 355]
    epoch_day = (f"({starts[y0]} + 354 * ([YEAR] - {y0}) + " + " + ".join(f"clamp([YEAR] - {k}, 0, 1)" for k in leaps)
                 + " + [DAY_OF_YEAR] - 1)")
    # jour du « an » commençant le 1er mars (11017 = 2000-03-01), puis mois (0 = mars) et jour du mois grégoriens
    t2 = f"(5 * floor(((4 * ({epoch_day} - 11017) + 3) % 1461) / 4) + 2)"
    greg_month0, greg_day = f"floor({t2} / 153)", f"(floor(({t2} % 153) / 5) + 1)"

    def pick(names, index):
        n = max(len(v) for v in names)
        lit = "".join(v + ZWSP * (n - len(v)) for v in names)
        return f"subText(&quot;{lit}&quot;, ({index}) * {n}, ({index}) * {n} + {n})"

    def fallback_line(lang):
        days, months = GREG_NAMES[lang]
        hijri_month = pick(hijri.months(lang), "[MONTH] - 1")
        full = tpl(DATE_LINE_FMT, pick(days, "[DAY_OF_WEEK] - 1"), greg_day, pick(months[2:] + months[:2], greg_month0),
                   "[DAY]", hijri_month, "[YEAR]")

        return (f'<Group name="date_repli_{lang}" x="0" y="0" width="{S - 96}" height="{dh}">'
                f'<PartText name="ligne_dates_{lang}" x="0" y="0" width="{S - 96}" height="{dh}"><Localization calendar="ISLAMIC_UMALQURA" />'
                f'<Text align="CENTER" ellipsis="TRUE"><Font {font(REG)} size="{DATE_SIZE}" color="{SOFT}">{full}</Font></Text></PartText>'
                '</Group>')

    own = [lang for lang in GREG_NAMES if lang != "en"]
    native = mask + ('<Condition><Expressions>'
                     + "".join(f'<Expression name="lang_{lang}">subText([LANGUAGE_LOCALE_NAME], 0, 2) == &quot;{lang}&quot;</Expression>' for lang in own)
                     + '</Expressions>'
                     + "".join(f'<Compare expression="lang_{lang}">{fallback_line(lang)}</Compare>' for lang in own)
                     + f'<Default>{fallback_line("en")}</Default></Condition>')
    # Texte long d'un autre fournisseur (essai du 01/12) : la ligne est coupée par la fin (« … »), la date
    # grégorienne au début reste lisible. Zone de 48 à 402 px (revue du 01/12, BC20 : Wear OS 6 rogne le dessin à la
    # zone de l'emplacement ; à cette hauteur, l'intérieur de l'anneau va de 45 à 405 px). Emplacement à la taille de
    # sa zone (point 3 du 03/12), dessin en coordonnées locales.
    # « Vide » (EMPTY) : rien, la date grégorienne seule reste centrée (point 5) ; sans l'appli, le repli est la date
    # système (SHORT_TEXT), donc « Vide » et « appli absente » se distinguent.
    add(f'''<ComplicationSlot slotId="4" displayName="slot_hijri" x="48" y="{dy}" width="{S - 96}" height="{dh}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.HijriDateService" primaryProviderType="LONG_TEXT" defaultSystemProvider="DATE" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{S - 96}" height="{dh}" />
      <Complication type="LONG_TEXT">{unless_setup("date", mask + text(0, 0, S - 96, dh, REG, DATE_SIZE, SOFT, tpl(greg[0] + " · %s", *greg[1:], "[COMPLICATION.TEXT]")), native)}</Complication>
      <Complication type="SHORT_TEXT">{native}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- heure HH:MM centrée seule (chiffres à chasse fixe) ; secondes à droite, alignées sur le haut.
    #     12 h (décision du 01/12, BC27) : heure sans zéro initial (« 9:00 »), petit AM / PM sous les secondes ; les
    #     secondes et l'AM / PM se rapprochent quand l'heure n'a qu'un chiffre (192 px au lieu de 248).
    ty, th = y(47) - 52, 104
    SHORT_HOUR = "[IS_24_HOUR_MODE] == 0 &amp;&amp; [HOUR_1_12] &lt; 10"

    # Textes et non DigitalClock (BC100) : chaque DigitalClock devenait une zone TalkBack lisant l'heure, parfois collée
    # en haut à gauche (Wear OS 5 et 6) ; elle n'accepte pas de ScreenReader. Un PartText n'est pas lu.
    def clock(family, color, tag):
        def tt(fmt, hf):
            hour = "[HOUR_0_23]" if hf == "24" else "[HOUR_1_12]"
            pattern = "%02d:%02d" if fmt == "hh:mm" else "%d:%02d"
            return (f'<PartText x="0" y="{ty}" width="{S}" height="{th}"><Text align="CENTER"><Font {font(family)} size="100" color="{color}">'
                    f'{tpl(pattern, hour, "[MINUTE]")}</Font></Text></PartText>')
        return (f'<Condition><Expressions><Expression name="h24_{tag}">[IS_24_HOUR_MODE] == 1</Expression></Expressions>'
                f'<Compare expression="h24_{tag}"><Group name="horloge24_{tag}" x="0" y="0" width="{S}" height="{S}">{tt("hh:mm", "24")}</Group></Compare>'
                f'<Default><Group name="horloge12_{tag}" x="0" y="0" width="{S}" height="{S}">{tt("h:mm", "12")}</Group></Default></Condition>')

    def seconds(x):
        return (f'<PartText x="{x}" y="{ty + 14}" width="44" height="36"><Text align="START"><Font {font(SEMI)} size="32" color="{ACCENT}">'
                f'{tpl("%02d", "[SECOND]")}</Font></Text></PartText>')

    # AM / PM (retours de recette du 03/12, point 6) : 19 px (≈ 60 % des secondes), crème atténuée, posé sur la ligne
    # de base des grands chiffres (bas des chiffres à 248 px ; en SemiBold 19, la ligne de base est à 20,5 px sous le
    # haut de la boîte), à la même place que les secondes soient affichées ou non.
    def ampm(color, tag):
        def at(x, label):
            return text(x, 227, 44, 26, SEMI, 19, color, label, align="START")
        def both(x, t):
            return (f'<Condition><Expressions><Expression name="pm_{t}">[AMPM_STATE] == 1</Expression></Expressions>'
                    f'<Compare expression="pm_{t}"><Group name="pm_{t}" x="0" y="0" width="{S}" height="{S}">{at(x, "PM")}</Group></Compare>'
                    f'<Default><Group name="am_{t}" x="0" y="0" width="{S}" height="{S}">{at(x, "AM")}</Group></Default></Condition>')
        return (f'<Condition><Expressions><Expression name="h12court_{tag}">{SHORT_HOUR}</Expression>'
                f'<Expression name="h12_{tag}">[IS_24_HOUR_MODE] == 0 &amp;&amp; [HOUR_1_12] &gt;= 10</Expression></Expressions>'
                f'<Compare expression="h12court_{tag}"><Group name="ampm_h1_{tag}" x="0" y="0" width="{S}" height="{S}">{both(cx + 100, tag + "1")}</Group></Compare>'
                f'<Compare expression="h12_{tag}"><Group name="ampm_h2_{tag}" x="0" y="0" width="{S}" height="{S}">{both(cx + 128, tag + "2")}</Group></Compare>'
                f'<Default><Group name="sans_ampm_{tag}" x="0" y="0" width="1" height="1" /></Default></Condition>')

    add(f'''<Group name="heure" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}
      {clock(BOLD, SAND, "actif")}
      <BooleanConfiguration id="seconds">
        <BooleanOption id="TRUE"><Group name="secondes" x="0" y="0" width="{S}" height="{S}">
          <Condition><Expressions><Expression name="h_court">{SHORT_HOUR}</Expression></Expressions>
            <Compare expression="h_court"><Group name="secondes_h1" x="0" y="0" width="{S}" height="{S}">{seconds(cx + 100)}</Group></Compare>
            <Default>{seconds(cx + 128)}</Default>
          </Condition>
        </Group></BooleanOption>
        <BooleanOption id="FALSE"><Group name="sans_secondes" x="0" y="0" width="1" height="1" /></BooleanOption>
      </BooleanConfiguration>
      {ampm("#A6F3EAD8", "actif")}
    </Group>
    <Group name="heure_veille" x="0" y="0" width="{S}" height="{S}" alpha="0"><Variant mode="AMBIENT" target="alpha" value="255" />
      {clock(REG, "#FFC9CFCB", "veille")}
      {ampm("#A6C9CFCB", "veille")}
    </Group>''')

    # --- colonne de gauche : la prochaine prière (nom, heure) ; en veille, la colonne glisse au centre.
    #     L'emplacement couvre les deux colonnes et la ligne du compte à rebours : en veille, il dessine au centre (Wear
    #     OS 6 rogne le dessin à la zone de l'emplacement). La colonne de droite et le compte à rebours, déclarés après
    #     lui, gardent leur toucher. La veille déplace le contenu (et non l'emplacement).
    w0, h0 = RIGHT_X + COL_W - LEFT_X, 112
    shift = cx - COL_W // 2 - LEFT_X            # déplacement de la colonne vers le centre, en veille

    def left_column(name, content):
        return (f'<Group name="{name}" x="0" y="0" width="{w0}" height="{h0}">'
                f'<Variant mode="AMBIENT" target="x" value="{shift}" />{content}</Group>')
    # Lever ou coucher : le fournisseur système n'envoie que l'heure (« 8:28AM », « 08:28 ») ; une heure du matin est
    # un lever. Une heure (deux-points 3, 5 ou 6 caractères avant la fin) distingue ce repli d'un autre élément court.
    time_like = (f'subText({T_}, {N_} - 3, {N_} - 2) == ":" || (({AMPM_TIGHT}) || ({AMPM_SPACE}))')
    # « PM » l'emporte sur la forme de l'heure (essai du 05/12 au soir : « 4:08PM », un coucher, était lu comme un lever
    # parce que son deuxième caractère est « : ») ; sans AM / PM (24 h) : avant 12 h.
    # Chiffres orientaux compris (٠, ١ en arabe ; ۰, ۱ en ourdou) : une montre en arabe d'Égypte reçoit « ٠٨:٢٨ » (23/12).
    def digit(at, n):
        return "(" + " || ".join(f'subText({T_}, {at}, {at + 1}) == "{chr(base + n)}"' for base in (0x30, 0x660, 0x6F0)) + ")"
    morning = (f'subText({T_}, {N_} - 2, {N_}) == "AM" || (subText({T_}, {N_} - 2, {N_}) != "PM" &amp;&amp; '
               f'({digit(0, 0)} || subText({T_}, 1, 2) == ":" || ({digit(0, 1)} &amp;&amp; ({digit(1, 0)} || {digit(1, 1)}))))')
    # Le repli n'a jamais de titre : une heure avec un titre (« Prière d'après » de Seli, une alarme) est un vrai choix de
    # l'utilisateur, à afficher (revue du 11/12).
    no_sun = f'{T_} == "--" || {T_} == "—"'
    # Seli installé mais pas réglé (décision du 04/12) : l'heure, la date et « Ouvrez Seli pour configurer ».
    # Cause trouvée le 04/12 sur Wear OS 6 : tant que Seli n'a jamais été lancé (paquet « arrêté », état de toute appli
    # fraîchement installée), le système ne relie pas ses fournisseurs ; un exemplaire du cadran créé alors a ses
    # emplacements « sans source » (NO_DATA : aucune branche dessinée, pas même les replis système) et se rétablit seul
    # à la première ouverture de l'appli : c'est le message « Ouvrez ou installez Seli » dessiné hors des emplacements.
    # Wear OS 4 relie l'appli jamais lancée (ce qui la sort de cet état) : ses fournisseurs répondent « Régler », titre
    # « Seli » (voir SETUP) : la colonne de gauche écrit alors « Ouvrez Seli pour configurer » à sa place (BC91) ; les
    # autres emplacements n'en dessinent rien (à droite, l'emblème reste visible).
    # Cadran sans l'appli (repli lever / coucher du soleil, BC91) : la colonne de gauche écrit « Ouvrez ou installez
    # Seli » à sa place ; la colonne de droite, dont le repli est aussi le lever / coucher du soleil, en montre l'heure.
    # Toucher des messages (décision du 05/12 au soir, question 4) : ouvre Seli (Play Store si elle est absente), en
    # mode actif, sur le message seulement.
    open_seli = f'<Launch target="{APP_PACKAGE}" />'
    m_lc = masks(LEFT_X, COL_Y)

    def setup_msg(tag):
        return m_lc + both_msg(f"a_configurer{tag}", "@string/open_setup", LEFT_X, COL_Y,
                               launch=open_seli + '<ScreenReader stringId="sr_muet" />')
    # TalkBack : zones muettes (BC101). Lues (BC100), Wear OS 4 les exposait aussi quand le message est caché, collées en
    # haut à gauche (« Ouvrez ou installez Seli » alors que Seli est installée, 09/12 sur 5554, après une mise à jour).
    install_msg = m_lc + both_msg("installer", "@string/get_seli", LEFT_X, COL_Y,
                                  launch=open_seli + '<ScreenReader stringId="sr_muet" />')
    other_short = left_column("court", f'<PartImage x="{COL_W // 2 - 11}" y="3" width="22" height="22" tintColor="{ACCENT}"><Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" /></PartImage>'
                              + column_time(0, ACCENT))
    add(f'''<ComplicationSlot slotId="0" displayName="slot_next" x="{LEFT_X}" y="{COL_Y}" width="{w0}" height="{h0}" supportedTypes="RANGED_VALUE SHORT_TEXT LONG_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.NextPrayerService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{w0}" height="{h0}" />
      <Complication type="RANGED_VALUE">{unless_setup("gauche", m_lc + left_column("prochaine", column(0, ACCENT, ACCENT, local=True)), setup_msg(""))}</Complication>
      <Complication type="SHORT_TEXT">
        <Condition><Expressions><Expression name="gauche_a_regler">{SETUP}</Expression><Expression name="repli_soleil">textLength([COMPLICATION.TITLE]) == 0 &amp;&amp; ({time_like} || {no_sun})</Expression></Expressions>
          <Compare expression="gauche_a_regler"><Group name="a_regler_court" x="0" y="0" width="{w0}" height="{h0}">{setup_msg("_court")}</Group></Compare>
          <Compare expression="repli_soleil"><Group name="repli_soleil" x="0" y="0" width="{w0}" height="{h0}">{install_msg}</Group></Compare>
          <Default><Group name="court_cache" x="0" y="0" width="{w0}" height="{h0}">{m_lc}{other_short}</Group></Default>
        </Condition>
      </Complication>
      <Complication type="LONG_TEXT">{unless_setup("gauche_long", m_lc + left_column("long", text(0, 16, COL_W, 40, SEMI, 15, ACCENT, tpl("%s", "[COMPLICATION.TEXT]"))), setup_msg("_long"))}</Complication>
      <Complication type="EMPTY">{m_lc}</Complication>
    </ComplicationSlot>''')

    # --- colonne de droite : la prière d'après (en Ramadan, l'autre de Imsak / Iftar). Masquée entière en veille.
    #     Elle recouvre l'emblème de Seli (dessiné dessous, voir plus haut) d'un cache de toute sa zone dès qu'elle
    #     dessine quelque chose, et aussi pour « Vide » (EMPTY). Seli pas encore réglé, sans donnée (NO_DATA) ou repli du
    #     soleil sans heure (« -- ») : elle ne dessine rien et l'emblème reste visible (BC91, cas a).
    #     Repli sans l'appli (BC91, cas c) : le lever / coucher du soleil du système, comme la colonne de gauche ; sans
    #     titre (le fournisseur système n'envoie que l'heure), la colonne écrit « Lever du soleil » ou « Coucher du
    #     soleil » en 16 px (« Coucher du soleil » fait 150 px en 19 px, pour 134).
    # Cache de l'emblème : il s'efface plus vite que la colonne (voir fading ; dans un emplacement qui s'efface aussi).
    # S'il s'effaçait comme elle, il l'éclaircissait à mi-chemin (dégradé sur dégradé, BC93, essais du 08/12 sur
    # 5566). Dans le cas courant, l'emblème est déjà caché par l'anneau et la colonne de gauche.
    right_mask = fading("cache_droite", 0, 0, COL_W, COL_H, gradient(COL_W, COL_H, RIGHT_X, COL_Y))
    sun_right = (f'<Group name="soleil_droite" x="0" y="0" width="{COL_W}" height="{COL_H}">{right_mask}'
                 f'<Condition><Expressions><Expression name="matin_droite">{morning}</Expression></Expressions>'
                 f'<Compare expression="matin_droite">{text(0, 0, COL_W, 26, SEMI, 16, GRAY, "@string/sun_rise")}</Compare>'
                 f'<Default>{text(0, 0, COL_W, 26, SEMI, 16, GRAY, "@string/sun_set")}</Default></Condition>'
                 f'{column_time(0, GRAY)}</Group>')
    add(f'''<ComplicationSlot slotId="1" displayName="slot_following" x="{RIGHT_X}" y="{COL_Y}" width="{COL_W}" height="{COL_H}" supportedTypes="SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.FollowingPrayerService" primaryProviderType="SHORT_TEXT" defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{COL_W}" height="{COL_H}" />
      <Complication type="SHORT_TEXT">
        <Condition><Expressions><Expression name="droite_a_regler">{SETUP}</Expression>
            <Expression name="droite_soleil">textLength([COMPLICATION.TITLE]) == 0 &amp;&amp; ({time_like})</Expression>
            <Expression name="droite_sans_heure">{no_sun}</Expression></Expressions>
          <Compare expression="droite_a_regler">{right_mask}{emblem("msg_embleme_a_regler", 0, 0, hide=False)}</Compare>
          <Compare expression="droite_soleil">{sun_right}</Compare>
          <Compare expression="droite_sans_heure">{right_mask}{emblem("msg_embleme_sans_heure", 0, 0, hide=False)}</Compare>
          <Default><Group name="droite" x="0" y="0" width="{COL_W}" height="{COL_H}">{right_mask}{column(0, GRAY, GRAY)}</Group></Default>
        </Condition>
      </Complication>
      <Complication type="EMPTY">{right_mask}</Complication>
    </ComplicationSlot>''')

    # --- compte à rebours : « Maghrib dans 1 h 20 » (TimeDifference, actualisé par le système)
    cy_, ch_ = y(72.5) - 15, 30
    # La veille masque les textes du compte à rebours et non l'emplacement entier. Plus de cache depuis que le message
    # « sans donnée » est monté au-dessus de sa ligne (point 6 du 04/12 au soir).
    def cd_text(tag, content):
        return f'<Group name="rebours_{tag}" x="0" y="0" width="310" height="{ch_}">{AMB_HIDE}{content}</Group>'
    add(f'''<ComplicationSlot slotId="2" displayName="slot_countdown" x="70" y="{cy_}" width="310" height="{ch_}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.CountdownService" primaryProviderType="LONG_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="310" height="{ch_}" />
      <Complication type="LONG_TEXT">{unless_setup("rebours", cd_text("long", text(0, 0, 310, ch_, REG, 22, SAND, tpl("%s", "[COMPLICATION.TEXT]"))))}</Complication>
      <Complication type="SHORT_TEXT">{unless_setup("rebours_court", cd_text("court", text(0, 0, 310, ch_, REG, 22, SAND, tpl("%s %s", "[COMPLICATION.TITLE]", "[COMPLICATION.TEXT]"))))}</Complication>
      <!-- « Vide » : pas de cache (sur Wear OS 4, sans l'appli, il couperait le message d'installation du repli). -->
      <Complication type="EMPTY" />
    </ComplicationSlot>''')


    # --- ligne du bas : batterie (native) · pas (fournisseur système STEP_COUNT, jamais [STEP_COUNT])
    # Pas et batterie en 24 px, date en 21 px (retours de Daouda du 19/12 sur la Pixel Watch 3 : trop petits en 20 et
    # 19 px). La ligne grandit de 4 px, centrée au même endroit.
    by, bh = y(83) - 19, 32                    # centre de la ligne inchangé (décision du 04/12, voir le décor)
    # Batterie (retours de recette du 03/12, point 1) : texte aligné à droite contre le séparateur, la pile le suit à
    # 6 px quel que soit le nombre de chiffres (« 5 % », « 80 % », « 100 % »). Chasses de Hanken Grotesk Regular 24 :
    # chiffre 13 px, espace 6, « % » 18 → texte de 13 × n + 24 px. Toucher la batterie ouvre l'état de la batterie
    # (point 3 : elle ouvrait Seli par la zone de l'anneau).
    # Zone tactile ≥ 80 px de côté (linter) : de 120 à 212 px, 80 px de haut ; le texte finit à 12 px du centre.
    # La zone part de 2 px sous le compte à rebours et descend (BC102, 10/12) : centrée sur la ligne, son cadre TalkBack
    # montait sur la colonne Fajr et le compte à rebours.
    bx, bw, bz = 120, cx - 12 - 120, 80
    bt = by - (311 + 30 + 2)                   # haut de la ligne dans la zone (compte à rebours : y 311, 30 px)
    digits = "(1 + clamp([BATTERY_PERCENT] - 9, 0, 1) + clamp([BATTERY_PERCENT] - 99, 0, 1))"
    icon_x = f"({bw} - (13 * {digits} + 24) - 6 - 30)"
    add(f'''<Group name="separateur_bas" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}
      <PartDraw x="{cx - 1}" y="{by + 4}" width="2" height="{bh - 8}"><Rectangle x="0" y="0" width="1.5" height="{bh - 8}"><Fill color="#4DF3EAD8" /></Rectangle></PartDraw>
    </Group>''')
    # TalkBack (BC100) : « Batterie 100 pour cent » et non « BATTERY_STATUS ».
    add(f'''<Group name="batterie" x="{bx}" y="{by - bt}" width="{bw}" height="{bz}">{AMB_HIDE}<Launch target="BATTERY_STATUS" /><ScreenReader stringId="sr_batterie"><Parameter expression="[BATTERY_PERCENT]" /></ScreenReader>
      {text(0, bt, bw, bh, REG, 24, SAND, tpl("%s %%", "clamp([BATTERY_PERCENT], 0, 100)"), align="END")}
      <PartDraw x="0" y="{bt + 8}" width="32" height="16"><Transform target="x" value="{icon_x}" />
        <RoundRectangle x="1" y="1" width="26" height="14" cornerRadiusX="3" cornerRadiusY="3"><Stroke color="{SAND}" thickness="1.75" /></RoundRectangle>
        <Rectangle x="27.5" y="5" width="2.5" height="6"><Fill color="{SAND}" /></Rectangle>
        <Rectangle x="3.5" y="3.5" width="0" height="9"><Transform target="width" value="21 * clamp([BATTERY_PERCENT], 0, 100) / 100" /><Fill color="{GREEN}" /></Rectangle>
      </PartDraw>
    </Group>''')
    # Icône des pas (retours de recette du 03/12, point 2) : le fournisseur système STEP_COUNT n'envoie pas d'icône
    # (Wear OS 4 et 6, essai du 03/12 : posé dans la colonne de gauche, qui dessine l'icône des autres fournisseurs,
    # il n'en montre aucune). Le cadran dessine ses propres empreintes quand le titre est celui du fournisseur des pas
    # (« Pas » / « Steps », titres vus dans le journal du moteur) ; tout autre fournisseur garde son icône.
    # Arabe, turc, ourdou : titres lus dans l'appli système de Wear OS 4 (23/12).
    STEPS_TITLE = " || ".join(f'[COMPLICATION.TITLE] == "{t}"' for t in ("Pas", "Steps", "Steps:", "الخطوات", "Adım", "قدم"))
    FOOTPRINTS = (f'<PartDraw x="2" y="5" width="21" height="21">'
                  f'<Ellipse x="1.2" y="0" width="7" height="10"><Fill color="{GREEN}" /></Ellipse>'
                  f'<Ellipse x="2.3" y="11" width="5.2" height="5.2"><Fill color="{GREEN}" /></Ellipse>'
                  f'<Ellipse x="12.2" y="4.6" width="7" height="10"><Fill color="{GREEN}" /></Ellipse>'
                  f'<Ellipse x="13.4" y="15.7" width="5.2" height="5.2"><Fill color="{GREEN}" /></Ellipse></PartDraw>')
    add(f'''<ComplicationSlot slotId="6" displayName="slot_steps" x="{cx + 10}" y="{by}" width="120" height="{bh}" supportedTypes="SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy defaultSystemProvider="STEP_COUNT" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="120" height="{bh}" />
      <Complication type="SHORT_TEXT">
        <Condition><Expressions><Expression name="fournisseur_pas">{STEPS_TITLE}</Expression></Expressions>
          <Compare expression="fournisseur_pas">{FOOTPRINTS}</Compare>
          <Default><PartImage x="2" y="5" width="21" height="21" tintColor="{GREEN}"><Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" /></PartImage></Default>
        </Condition>
        {text(28, 0, 92, bh, REG, 24, SAND, tpl("%s", "[COMPLICATION.TEXT]"), align="START")}
      </Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    body = "\n    ".join(parts)
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Cadran « Seli · Prière » — Watch Face Format v1, proposition D (cahier 12.1 et 18.1).
     Généré par tools/seli/gen_face.py : ne pas modifier à la main. -->
<WatchFace width="{S}" height="{S}">
  <Metadata key="CLOCK_TYPE" value="DIGITAL" />
  <Metadata key="PREVIEW_TIME" value="15:30:35" />
  <UserConfigurations>
    <ColorConfiguration id="accent" displayName="cfg_accent" defaultValue="or">
      <ColorOption id="or" displayName="color_gold" colors="#FFF3D48A #FFD9A441" />
      <ColorOption id="vert" displayName="color_green" colors="#FF8FD1B8 #FF3FA88A" />
      <ColorOption id="blanc" displayName="color_white" colors="#FFFFFFFF #FFE6E6E6" />
    </ColorConfiguration>
    <BooleanConfiguration id="seconds" displayName="cfg_seconds" defaultValue="TRUE" />
  </UserConfigurations>
  <Scene backgroundColor="#FF000000">
    {body}
  </Scene>
</WatchFace>
'''
    write(f"{RES}/raw/watchface.xml", xml)


if __name__ == "__main__":
    gradle()
    strings()
    images()
    declare_font_weights(f"{RES}/font")
    watchface()
    print("faces/seli généré")
