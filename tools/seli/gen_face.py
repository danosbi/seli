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

from PIL import Image, ImageDraw

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FACE = os.path.join(REPO, "faces", "seli")
RES = os.path.join(FACE, "app", "src", "main", "res")
APP_PACKAGE = "tech.bagaly.seli"

# Palette du cahier (docs/cahier-des-charges.html)
NIGHT, NIGHT_LIGHT = "#FF0F2A2E", "#FF1D4A4F"
SAND, GRAY, SOFT = "#FFF3EAD8", "#FFB9C3BD", "#FFD9DFDB"
GREEN = "#FF8FD19E"
REG, SEMI, BOLD = "hanken_grotesk_regular", "hanken_grotesk_semibold", "hanken_grotesk_bold"

# Positions de la proposition D, en % de la hauteur (centre des éléments), écran de référence 450 px
S = 450
def y(pct): return round(S * pct / 100)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(text)


# ---------------------------------------------------------------- projet Gradle et manifeste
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
    write(f"{FACE}/app/build.gradle.kts", """/** Version publiée, commune à l'appli et au cadran (à changer dans les deux build.gradle.kts). */
val SELI_VERSION = "1.0.0"

plugins {
    id("com.android.application")
}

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

    buildTypes {
        release {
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
    "slot_ring": ("Ring", "Anneau"),
    "slot_steps": ("Bottom right", "En bas à droite"),
    "cfg_accent": ("Accent colour", "Couleur d\\'accent"),
    "color_gold": ("Gold", "Or"),
    "color_green": ("Green", "Vert"),
    "color_white": ("White", "Blanc"),
    "cfg_seconds": ("Seconds", "Secondes"),
}


def strings():
    for folder, i in (("values", 0), ("values-fr", 1)):
        body = "".join(f'    <string name="{k}">{v[i]}</string>\n' for k, v in STRINGS.items())
        write(f"{RES}/{folder}/strings.xml", f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{body}</resources>\n')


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
            f'<Font family="{family}" size="{size}" color="{color}">{content}</Font></Text></PartText>')


def tpl(fmt, *exprs):
    return "<Template>" + fmt + "".join(f'<Parameter expression="{e}" />' for e in exprs) + "</Template>"


AMB_HIDE = '<Variant mode="AMBIENT" target="alpha" value="0" />'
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
MAIN_N = f"({N_} - 3)"
MAIN_W = f"(15 * {MAIN_N} - 9 - clamp({MAIN_N} - 5, 0, 1) * 8)"
AMPM_W, AMPM_GAP = 22, 3
AMPM_LEFT = f"(({COL_W} - {MAIN_W} - {AMPM_GAP + AMPM_W}) / 2)"
_time_ids = [0]


def column_time(x, color):
    """heure d'une colonne : « 12:53 » + « PM » plus petit en 12 h, sinon le texte tel quel (y = 28, h = 38)"""
    _time_ids[0] += 1
    k = _time_ids[0]
    plain = text(x, 28, COL_W, 38, BOLD, 26, color, tpl("%s", T_))
    main = (f'<PartText x="{x}" y="28" width="{COL_W}" height="38">'
            f'<Transform target="x" value="{x} + {AMPM_LEFT}" /><Transform target="width" value="{COL_W} - {AMPM_LEFT}" />'
            f'<Text align="START" ellipsis="TRUE"><Font family="{BOLD}" size="26" color="{color}">'
            f'{tpl("%s", f"subText({T_}, 0, {MAIN_N})")}</Font></Text></PartText>')
    suffix = (f'<PartText x="{x}" y="{AMPM_Y}" width="{AMPM_W + 8}" height="20">'
              f'<Transform target="x" value="{x} + {AMPM_LEFT} + {MAIN_W} + {AMPM_GAP}" />'
              f'<Text align="START"><Font family="{SEMI}" size="15" color="{color}">'
              f'{tpl("%s", f"subText({T_}, {N_} - 2, {N_})")}</Font></Text></PartText>')
    return (f'<Condition><Expressions><Expression name="ampm{k}">'
            f'[IS_24_HOUR_MODE] == 0 &amp;&amp; {N_} &gt;= 6 &amp;&amp; '
            f'(subText({T_}, {N_} - 2, {N_}) == "AM" || subText({T_}, {N_} - 2, {N_}) == "PM") &amp;&amp; '
            f'subText({T_}, {N_} - 6, {N_} - 5) == ":"</Expression></Expressions>'
            f'<Compare expression="ampm{k}"><Group name="heure_ampm{k}" x="0" y="0" width="{COL_W}" height="{COL_H}">{main}{suffix}</Group></Compare>'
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

    # --- anneau : piste (la part écoulée est dessinée par la complication principale)
    add(f'''<Group name="piste" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}
      <PartDraw x="0" y="0" width="{S}" height="{S}"><Arc centerX="{cx}" centerY="{cx}" width="{2 * ring_r}" height="{2 * ring_r}" startAngle="0" endAngle="360"><Stroke color="#1AFFFFFF" thickness="7" /></Arc></PartDraw>
    </Group>''')

    # L'anneau est le PREMIER emplacement déclaré : l'éditeur de Wear OS 4 teste le rectangle entier de l'anneau
    # (400 × 400) et donne le toucher au dernier emplacement déclaré ; déclaré après la pastille, la date et le
    # décor, il les rendait impossibles à personnaliser (essai du 30/11).
    # --- anneau : part écoulée depuis le moment précédent (RANGED_VALUE de la complication principale).
    #     Emplacement à part : Wear OS 6 rogne le dessin d'un emplacement à la FORME de sa zone (essayé), donc
    #     l'anneau (zone en arc) et la colonne de gauche (zone rectangulaire) ne peuvent pas partager un emplacement.
    arc = (f'<PartDraw x="0" y="0" width="{S}" height="{S}"><Arc centerX="{cx}" centerY="{cx}" width="{2 * ring_r}" height="{2 * ring_r}" startAngle="0" endAngle="0">'
           f'<Transform target="endAngle" value="360 * clamp(([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / clamp([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN], 0.0001, 1000000000), 0, 1)" />'
           f'<Stroke color="{RING}" thickness="7" cap="ROUND" /></Arc></PartDraw>')
    add(f'''<ComplicationSlot slotId="7" displayName="slot_ring" x="0" y="0" width="{S}" height="{S}" supportedTypes="RANGED_VALUE EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.NextPrayerService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <!-- 359,9° et non 360° : Wear OS 6 lit 360° comme 0° et réduit la zone à un point (essayé). -->
      <BoundingArc centerX="{cx}" centerY="{cx}" width="{2 * ring_r}" height="{2 * ring_r}" thickness="36" startAngle="0" endAngle="359.9" />
      <Complication type="RANGED_VALUE">{arc}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- décor de l'appli : petit emblème à 6 h (étoile à huit branches, croissant en Ramadan)
    dsz = 26
    add(f'''<ComplicationSlot slotId="5" displayName="slot_decor" x="{cx - dsz // 2}" y="{y(88.2) - dsz // 2}" width="{dsz}" height="{dsz}" supportedTypes="SMALL_IMAGE EMPTY" isCustomizable="TRUE">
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

    def pill(fill, border, color, tag):
        def one_line(per_char, pad, size, h, name):
            w = f"clamp({n} * {per_char} + {pad}, 64, 262)"
            top = (pz_h - h) // 2
            return (f'<Group name="{name}" x="0" y="0" width="{S}" height="{pz_h}">'
                    f'<PartDraw x="0" y="0" width="{S}" height="{pz_h}">'
                    f'<RoundRectangle x="{cx}" y="{top}" width="0" height="{h}" cornerRadiusX="{h // 2}" cornerRadiusY="{h // 2}">'
                    f'<Transform target="width" value="{w}" /><Transform target="x" value="{cx} - ({w}) / 2" />'
                    f'<Fill color="{fill}" /><Stroke color="{border}" thickness="1.5" /></RoundRectangle></PartDraw>'
                    + text(cx - 118, top, 236, h, SEMI, size, color, tpl("%s", "[COMPLICATION.TEXT]")) + '</Group>')
        two_w = 248
        two = (f'<Group name="pill_{tag}_long" x="0" y="0" width="{S}" height="{pz_h}">'
               f'<PartDraw x="0" y="0" width="{S}" height="{pz_h}">'
               # 2 px de moins en haut et en bas : la pastille sur deux lignes laissait 5 px seulement au-dessus de la date
               f'<RoundRectangle x="{cx - two_w // 2}" y="2" width="{two_w}" height="{pz_h - 4}" cornerRadiusX="19" cornerRadiusY="19">'
               f'<Fill color="{fill}" /><Stroke color="{border}" thickness="1.5" /></RoundRectangle></PartDraw>'
               f'<PartText x="{cx - 114}" y="3" width="228" height="{pz_h - 6}"><Text align="CENTER" maxLines="2" ellipsis="TRUE">'
               f'<Font family="{SEMI}" size="17" color="{color}">{tpl("%s", "[COMPLICATION.TEXT]")}</Font></Text></PartText></Group>')
        # Texte vide (jour ordinaire, avant un jour spécial dans la timeline) : pas de pastille.
        return (f'<Condition><Expressions><Expression name="vide_{tag}">{n} == 0</Expression>'
                f'<Expression name="deux_{tag}">{n} &gt;= 28</Expression>'
                f'<Expression name="moyen_{tag}">{n} &gt;= 23 &amp;&amp; {n} &lt; 28</Expression></Expressions>'
                f'<Compare expression="vide_{tag}"><Group name="pill_{tag}_vide" x="0" y="0" width="1" height="1" /></Compare>'
                f'<Compare expression="deux_{tag}">{two}</Compare>'
                f'<Compare expression="moyen_{tag}">{one_line(8.6, 28, 17, 34, f"pill_{tag}_max27")}</Compare>'
                f'<Default>{one_line(10.6, 28, 19, 36, f"pill_{tag}_max22")}</Default></Condition>')

    add(f'''<ComplicationSlot slotId="3" displayName="slot_special" x="0" y="{pz_y}" width="{S}" height="{pz_h}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.SpecialDayService" primaryProviderType="LONG_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="{cx - 132}" y="0" width="264" height="{pz_h}" />
      <Complication type="LONG_TEXT">
        <Condition><Expressions><Expression name="or">textLength([COMPLICATION.TITLE]) == 1</Expression><Expression name="gris">textLength([COMPLICATION.TITLE]) == 3</Expression></Expressions>
          <Compare expression="or"><Group name="pill_or" x="0" y="0" width="{S}" height="{pz_h}">{pill("#2ED9A441", "#73D9A441", "#FFF3D48A", "or")}</Group></Compare>
          <Compare expression="gris"><Group name="pill_gris" x="0" y="0" width="{S}" height="{pz_h}">{pill("#14F3EAD8", "#40F3EAD8", SOFT, "gris")}</Group></Compare>
          <Default><Group name="pill_neutre" x="0" y="0" width="{S}" height="{pz_h}">{pill("#1FF3EAD8", "#66F3EAD8", "#FFEFE7D6", "neutre")}</Group></Default>
        </Condition>
      </Complication>
      <Complication type="SHORT_TEXT"><Group name="pill_court" x="0" y="0" width="{S}" height="{pz_h}">{pill("#1FF3EAD8", "#66F3EAD8", "#FFEFE7D6", "court")}</Group></Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- ligne des dates : « dim. 29 nov. · 18 Joumada II 1448 » (date grégorienne native + complication)
    dy, dh = 147 - 14, 28                      # sous la zone de la pastille (80 à 132 px)
    greg = ("%s %s %s", "[DAY_OF_WEEK_S]", "[DAY]", "[MONTH_S]")
    # Sans l'appli, Wear OS 6 ne dessine pas la branche EMPTY (essayé) : le repli est le fournisseur système
    # DATE (SHORT_TEXT), dont on n'affiche pas le texte ; la branche SHORT_TEXT montre la date grégorienne et
    # la date hégirienne native (Umm al-Qura, sans décalage ni bascule au Maghrib, cahier 18.1).
    # Date grégorienne native TOUJOURS dessinée (demande de Daouda, 30/11), centrée seule, hors de l'emplacement :
    # elle reste si l'emplacement n'a rien (appli désinstallée après coup → « pas de donnée », branche EMPTY non
    # dessinée par Wear OS 6, moteur Wear OS 4 après un redémarrage). Quand l'emplacement a une donnée, il pose
    # dessus un cache peint comme le fond (même dégradé, recalé sur la ligne ; noir en veille) et dessine la ligne
    # complète centrée « lun. 30 nov. · 21 Joumada II 1448 » (une ligne coupée au centre était décalée de 23 px).
    add(f'<Group name="date_gregorienne" x="0" y="{dy}" width="{S}" height="{dh}">'
        + text(22, 0, 406, dh, REG, 19, SOFT, tpl(*greg)) + '</Group>')
    # Le cache ne couvre que la date grégorienne seule (± 120 px autour du centre) : plus large, il masquait l'anneau.
    # Le rectangle noir (veille) est rentré de 2 px : sinon l'anticrénelage du dégradé laissait un liseré sombre.
    mw = 240
    mask = (f'<PartDraw x="{cx - mw // 2}" y="0" width="{mw}" height="{dh}"><Rectangle x="2" y="2" width="{mw - 4}" height="{dh - 4}"><Fill color="#FF000000" /></Rectangle></PartDraw>'
            f'<PartDraw x="{cx - mw // 2}" y="0" width="{mw}" height="{dh}">{AMB_HIDE}<Rectangle x="0" y="0" width="{mw}" height="{dh}"><Fill color="{NIGHT}">'
            f'<RadialGradient centerX="{mw // 2}" centerY="{y(30) - dy}" radius="{round(S * 0.7)}" colors="{NIGHT_LIGHT} {NIGHT}" positions="0 1" /></Fill></Rectangle></PartDraw>')
    # Sans l'appli (repli DATE) : ligne coupée au point, WFF ne mélange pas deux calendriers dans un même texte.
    native = mask + (text(48, 0, cx - 56, dh, REG, 19, SOFT, tpl(greg[0] + " ·", *greg[1:]), align="END")
              + f'<PartText x="{cx - 4}" y="0" width="{S - 48 - (cx - 4)}" height="{dh}"><Localization calendar="ISLAMIC_UMALQURA" /><Text align="START" ellipsis="TRUE">'
              f'<Font family="{REG}" size="19" color="{SOFT}">{tpl("%s %s", "[DAY]", "[MONTH_F]")}</Font></Text></PartText>')
    # (repli sans l'appli : jour et mois seulement ; en français « 20 joumada ath-thania 1448 » ne tenait pas)
    # Texte long d'un autre fournisseur (essai du 01/12) : la ligne est coupée par la fin (« … »), la date
    # grégorienne au début reste lisible. Zone et dessin de 48 à 402 px (revue du 01/12, BC20 : Wear OS 6 rogne
    # le dessin à la zone de l'emplacement ; à cette hauteur, l'intérieur de l'anneau va de 45 à 405 px).
    add(f'''<ComplicationSlot slotId="4" displayName="slot_hijri" x="0" y="{dy}" width="{S}" height="{dh}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.HijriDateService" primaryProviderType="LONG_TEXT" defaultSystemProvider="DATE" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="48" y="0" width="{S - 96}" height="{dh}" />
      <Complication type="LONG_TEXT">{mask}{text(48, 0, S - 96, dh, REG, 19, SOFT, tpl(greg[0] + " · %s", *greg[1:], "[COMPLICATION.TEXT]"))}</Complication>
      <Complication type="SHORT_TEXT">{native}</Complication>
      <Complication type="EMPTY">{native}</Complication>
    </ComplicationSlot>''')

    # --- heure HH:MM centrée seule (chiffres à chasse fixe) ; secondes à droite, alignées sur le haut.
    #     12 h (décision du 01/12, BC27) : heure sans zéro initial (« 9:00 »), petit AM / PM sous les secondes ; les
    #     secondes et l'AM / PM se rapprochent quand l'heure n'a qu'un chiffre (192 px au lieu de 248).
    ty, th = y(47) - 52, 104
    SHORT_HOUR = "[IS_24_HOUR_MODE] == 0 &amp;&amp; [HOUR_1_12] &lt; 10"

    def clock(family, color, tag):
        def tt(fmt, hf):
            return (f'<DigitalClock x="0" y="{ty}" width="{S}" height="{th}"><TimeText format="{fmt}" hourFormat="{hf}" align="CENTER" '
                    f'x="0" y="0" width="{S}" height="{th}"><Font family="{family}" size="100" color="{color}" /></TimeText></DigitalClock>')
        return (f'<Condition><Expressions><Expression name="h24_{tag}">[IS_24_HOUR_MODE] == 1</Expression></Expressions>'
                f'<Compare expression="h24_{tag}"><Group name="horloge24_{tag}" x="0" y="0" width="{S}" height="{S}">{tt("hh:mm", "24")}</Group></Compare>'
                f'<Default><Group name="horloge12_{tag}" x="0" y="0" width="{S}" height="{S}">{tt("h:mm", "12")}</Group></Default></Condition>')

    def seconds(x):
        return (f'<DigitalClock x="{x}" y="{ty + 14}" width="44" height="36"><TimeText format="ss" align="START" x="0" y="0" width="44" height="36">'
                f'<Font family="{SEMI}" size="32" color="{ACCENT}" /></TimeText></DigitalClock>')

    def ampm(color, tag):
        def at(x, label):
            return text(x, ty + 54, 44, 26, SEMI, 20, color, label, align="START")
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
      {ampm(ACCENT, "actif")}
    </Group>
    <Group name="heure_veille" x="0" y="0" width="{S}" height="{S}" alpha="0"><Variant mode="AMBIENT" target="alpha" value="255" />
      {clock(REG, "#FFC9CFCB", "veille")}
      {ampm("#FFC9CFCB", "veille")}
    </Group>''')

    # --- colonne de gauche : la prochaine prière (nom, heure) ; en veille, l'emplacement entier glisse au centre
    add(f'''<ComplicationSlot slotId="0" displayName="slot_next" x="{LEFT_X}" y="{COL_Y}" width="{COL_W}" height="{COL_H}" supportedTypes="RANGED_VALUE SHORT_TEXT LONG_TEXT EMPTY" isCustomizable="TRUE">
      <Variant mode="AMBIENT" target="x" value="{cx - COL_W // 2}" />
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.NextPrayerService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="{COL_W}" height="{COL_H}" />
      <Complication type="RANGED_VALUE">{column(0, ACCENT, ACCENT, local=True)}</Complication>
      <Complication type="SHORT_TEXT">
        <PartImage x="{COL_W // 2 - 11}" y="3" width="22" height="22" tintColor="{ACCENT}"><Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" /></PartImage>
        {column_time(0, ACCENT)}
      </Complication>
      <Complication type="LONG_TEXT">{text(0, 16, COL_W, 40, SEMI, 15, ACCENT, tpl("%s", "[COMPLICATION.TEXT]"))}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- colonne de droite : la prière d'après (en Ramadan, l'autre de Imsak / Iftar)
    add(f'''<ComplicationSlot slotId="1" displayName="slot_following" x="{RIGHT_X}" y="{COL_Y}" width="{COL_W}" height="{COL_H}" supportedTypes="SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.FollowingPrayerService" primaryProviderType="SHORT_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{COL_W}" height="{COL_H}" />
      <Complication type="SHORT_TEXT">{column(0, GRAY, GRAY)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- compte à rebours : « Maghrib dans 1 h 20 » (TimeDifference, actualisé par le système)
    cy_, ch_ = y(72.5) - 15, 30
    add(f'''<ComplicationSlot slotId="2" displayName="slot_countdown" x="45" y="{cy_}" width="360" height="{ch_}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy primaryProvider="{APP_PACKAGE}/{APP_PACKAGE}.complication.CountdownService" primaryProviderType="LONG_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="25" y="0" width="310" height="{ch_}" />
      <Complication type="LONG_TEXT">{text(25, 0, 310, ch_, REG, 22, SAND, tpl("%s", "[COMPLICATION.TEXT]"))}</Complication>
      <Complication type="SHORT_TEXT">{text(25, 0, 310, ch_, REG, 22, SAND, tpl("%s %s", "[COMPLICATION.TITLE]", "[COMPLICATION.TEXT]"))}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- ligne du bas : batterie (native) · pas (fournisseur système STEP_COUNT, jamais [STEP_COUNT])
    by, bh = y(83) - 14, 28
    add(f'''<Group name="batterie" x="0" y="0" width="{S}" height="{S}">{AMB_HIDE}
      <PartDraw x="{cx - 1}" y="{by + 4}" width="2" height="{bh - 8}"><Rectangle x="0" y="0" width="1.5" height="{bh - 8}"><Fill color="#4DF3EAD8" /></Rectangle></PartDraw>
      {text(cx - 118, by, 106, bh, REG, 20, SAND, tpl("%d %%", "clamp([BATTERY_PERCENT], 0, 100)"), align="END")}
      <PartDraw x="{cx - 112}" y="{by + 6}" width="28" height="14">
        <RoundRectangle x="1" y="1" width="22" height="12" cornerRadiusX="2.5" cornerRadiusY="2.5"><Stroke color="{SAND}" thickness="1.5" /></RoundRectangle>
        <Rectangle x="23.5" y="4.5" width="2" height="5"><Fill color="{SAND}" /></Rectangle>
        <Rectangle x="3" y="3" width="0" height="8"><Transform target="width" value="18 * clamp([BATTERY_PERCENT], 0, 100) / 100" /><Fill color="{GREEN}" /></Rectangle>
      </PartDraw>
    </Group>''')
    add(f'''<ComplicationSlot slotId="6" displayName="slot_steps" x="{cx + 10}" y="{by}" width="120" height="{bh}" supportedTypes="SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {AMB_HIDE}
      <DefaultProviderPolicy defaultSystemProvider="STEP_COUNT" defaultSystemProviderType="SHORT_TEXT" />
      <BoundingBox x="0" y="0" width="120" height="{bh}" />
      <Complication type="SHORT_TEXT">
        <PartImage x="2" y="4" width="18" height="18" tintColor="{GREEN}"><Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" /></PartImage>
        {text(24, 0, 96, bh, REG, 20, SAND, tpl("%s", "[COMPLICATION.TEXT]"), align="START")}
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
    watchface()
    print("faces/seli généré")
