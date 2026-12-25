#!/usr/bin/env python3
"""Génère le second cadran « Seli · Anneau 24 h » (faces/seli24, décision du 17/12/2026).

Watch Face Format v1, sans code. L'anneau fait le tour des 24 heures, dans le sens des aiguilles, comme le soleil vu du
sud : minuit en bas, midi en haut. Prière en cours pleine, les autres en contour, un point « maintenant » ; un seul nom
affiché, celui de la prochaine prière. Les prières vont de leur début à la suivante, sauf le Fajr, qui finit au Chourouq
(rien entre le Chourouq et le Dhohr).

Les six heures arrivent dans un seul emplacement (DayRingService et core/day/DayRing.kt) : deux heures par nombre,
rang × 4194304 + première × 2048 + seconde ; min = Fajr, Chourouq ; valeur = Dhohr, Asr ; max = Maghrib, Icha.

Fond noir uni (pas de dégradé) : les caches sont noirs, rien ne se voit au passage entre actif et veille (BC93).

Usage : python3 tools/seli/gen_face24.py  puis  python3 tools/wff/wf.py validate seli24
                                                python3 tools/wff/lint_faces.py seli24
"""
import os
import shutil

from PIL import Image, ImageDraw

import gen_face as G

SLUG, PACKAGE = "seli24", "tech.bagaly.watchface.seli24"
BASE = G.FACE                                    # faces/seli : polices, gradlew, licence
FACE = os.path.join(G.REPO, "faces", SLUG)
RES = os.path.join(FACE, "app", "src", "main", "res")
S, C = G.S, G.S // 2
R, TH = 207, 16                                  # rayon et épaisseur de l'anneau (bord à 10 px de l'écran)
GAP = 0.5                                        # demi-écart entre deux prières, en degrés
OUTLINE, MARK, AMB = "#FF6F7F7B", "#FF93A09B", "#FFC9CFCB"

STRINGS = {k: G.STRINGS[k] for k in ("cfg_accent", "color_gold", "color_green", "color_white", "slot_next", "slot_special",
                                     "slot_hijri", "open_setup", "open_or_install", "sr_heure", "sr_muet")}
STRINGS |= {
    "app_name": ("Seli 24 h Ring", "Seli Anneau 24 h"),
    "slot_ring24": ("24 h ring", "Anneau 24 h"),
}


def project():
    """même projet Gradle que le premier cadran, avec son propre identifiant et ses propres numéros de polices"""
    G.FACE, G.RES = FACE, RES
    G.gradle()
    for rel in ("settings.gradle.kts", "app/build.gradle.kts", "app/stable-ids.txt", "app/src/main/AndroidManifest.xml"):
        p = f"{FACE}/{rel}"
        t = open(p).read().replace("tech.bagaly.watchface.seli", PACKAGE).replace('"seli-watchface"', '"seli24-watchface"')
        # Le moteur garde les polices par numéro, tous paquets confondus (J3) : des numéros différents du premier cadran.
        G.write(p, t.replace("0x7f02005", "0x7f022d5"))
    G.STRINGS = STRINGS
    G.strings(languages=())
    for rel in ("gradlew", "gradlew.bat", "LICENSE-font-OFL.txt", "gradle/wrapper/gradle-wrapper.jar",
                "gradle/wrapper/gradle-wrapper.properties"):
        os.makedirs(os.path.dirname(f"{FACE}/{rel}"), exist_ok=True)
        shutil.copy(f"{BASE}/{rel}", f"{FACE}/{rel}")
    os.makedirs(f"{RES}/font", exist_ok=True)
    for f in os.listdir(f"{BASE}/app/src/main/res/font"):
        shutil.copy(f"{BASE}/app/src/main/res/font/{f}", f"{RES}/font/{f}")


def images():
    d = f"{RES}/drawable-nodpi"
    os.makedirs(d, exist_ok=True)
    shutil.copy(f"{BASE}/app/src/main/res/drawable-nodpi/ic_launcher.png", f"{d}/ic_launcher.png")
    # Aperçus du sélecteur : captures de l'émulateur Wear OS 6 (15:30, 24 h, Paris), recadrées à 450 px, en anglais ici et
    # en français dans drawable-fr-nodpi. Image provisoire si aucune capture n'existe encore.
    if not os.path.exists(f"{d}/preview.png"):
        im = Image.new("RGBA", (S, S), (0, 0, 0, 255))
        ImageDraw.Draw(im).ellipse((10, 10, S - 10, S - 10), outline=(217, 164, 65, 255), width=TH)
        im.save(f"{d}/preview.png")


# ---------------------------------------------------------------- anneau
NOW = "([HOUR_0_23] * 60 + [MINUTE])"


def first(v): return f"floor((floor([COMPLICATION.RANGED_VALUE_{v}]) % 4194304) / 2048)"
def second(v): return f"(floor([COMPLICATION.RANGED_VALUE_{v}]) % 2048)"


FAJR, SUNRISE = first("MIN"), second("MIN")
DHUHR, ASR = first("VALUE"), second("VALUE")
MAGHRIB, ISHA = first("MAX"), second("MAX")
PRAYERS = (("fajr", FAJR, SUNRISE), ("dhohr", DHUHR, ASR), ("asr", ASR, MAGHRIB), ("maghrib", MAGHRIB, ISHA), ("icha", ISHA, FAJR))


def angle(m): return f"(({m} * 0.25 + 180) % 360)"
def length(a, b): return f"((({b}) - ({a}) + 1440) % 1440)"


def arc(start, sweep, color, thickness):
    return (f'<PartDraw x="0" y="0" width="{S}" height="{S}"><Arc centerX="{C}" centerY="{C}" width="{2 * R}" height="{2 * R}" startAngle="0" endAngle="0">'
            f'<Transform target="startAngle" value="{start}" /><Transform target="endAngle" value="{start} + {sweep}" />'
            f'<Stroke color="{color}" thickness="{thickness}" /></Arc></PartDraw>')


def ring():
    out = []
    for name, a, b in PRAYERS:
        st, sw = f"{angle(a)} + {GAP}", f"clamp({length(a, b)} * 0.25 - {2 * GAP}, 0, 359)"
        # Contour : un trait plein, puis un trait noir plus fin et plus court par-dessus (2 px de bord, 0,55° au rayon 207).
        inner = arc(f"{angle(a)} + {GAP + 0.55}", f"clamp({length(a, b)} * 0.25 - {2 * GAP + 1.1}, 0, 359)", "#FF000000", TH - 4)
        contour = f'<Group name="contour_{name}" x="0" y="0" width="{S}" height="{S}">{arc(st, sw, OUTLINE, TH)}{inner}</Group>'
        full = f'<Group name="pleine_{name}" x="0" y="0" width="{S}" height="{S}">{arc(st, sw, G.RING, TH)}</Group>'
        out.append(f'<Condition><Expressions><Expression name="en_cours_{name}">{length(a, NOW)} &lt; {length(a, b)}</Expression></Expressions>'
                   f'<Compare expression="en_cours_{name}">{full}</Compare><Default>{contour}</Default></Condition>')
    active = f'<Group name="anneau_actif" x="0" y="0" width="{S}" height="{S}">{G.AMB_HIDE}{"".join(out)}</Group>'
    # Veille : les limites seulement (début de chaque prière et Chourouq).
    limits = "".join(arc(f"{angle(m)} - 0.5", "1", AMB, TH) for m in (FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA))
    ambient = (f'<Group name="anneau_veille" x="0" y="0" width="{S}" height="{S}" alpha="0"><Variant mode="AMBIENT" target="alpha" value="255" />{limits}</Group>')
    return active + ambient


def watchface():
    parts = []
    add = parts.append
    seli = f"{G.APP_PACKAGE}/{G.APP_PACKAGE}.complication"
    open_seli = f'<Launch target="{G.APP_PACKAGE}" />'

    # --- message sans l'appli, sous tous les emplacements : la prochaine prière le recouvre d'un cache noir
    mx, my, mw, mh = 105, 260, 240, 84
    def message(name, key):
        return (f'<Group name="{name}" x="{mx}" y="{my}" width="{mw}" height="{mh}"><PartText x="10" y="8" width="{mw - 20}" height="64">'
                f'<Text align="CENTER" maxLines="2" ellipsis="TRUE"><Font {G.font(G.SEMI)} size="22" color="{G.ACCENT}">@string/{key}</Font></Text></PartText></Group>')
    add(message("msg_sans_donnee", "open_or_install"))

    # --- anneau, premier emplacement déclaré : il perd tous les chevauchements (éditeur et toucher)
    add(f'''<ComplicationSlot slotId="0" displayName="slot_ring24" x="0" y="0" width="{S}" height="{S}" supportedTypes="RANGED_VALUE EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{seli}.DayRingService" primaryProviderType="RANGED_VALUE" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingOval x="0" y="0" width="{S}" height="{S}" />
      <Complication type="RANGED_VALUE"><Condition><Expressions><Expression name="anneau_seli">[COMPLICATION.RANGED_VALUE_MAX] &gt;= 8388608</Expression></Expressions>
        <Compare expression="anneau_seli"><Group name="anneau" x="0" y="0" width="{S}" height="{S}">{ring()}</Group></Compare>
      </Condition></Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- repères de l'horloge de 24 h : midi en haut, minuit en bas
    marks = "".join(G.text(x, yy, 40, 22, G.SEMI, 16, MARK, h)
                    for h, x, yy in (("12", C - 20, 34), ("18", S - 34 - 40, C - 11), ("0", C - 20, S - 34 - 22), ("6", 34, C - 11)))
    add(f'<Group name="reperes" x="0" y="0" width="{S}" height="{S}">{G.AMB_HIDE}{marks}</Group>')

    # --- point « maintenant » : natif, il reste sans l'appli et en veille
    add(f'''<Group name="maintenant" x="0" y="0" width="{S}" height="{S}" pivotX="0.5" pivotY="0.5"><Transform target="angle" value="({NOW} * 0.25 + 180) % 360" />
      <PartDraw x="{C - 13}" y="{C - R - 13}" width="26" height="26"><Ellipse x="0" y="0" width="26" height="26"><Fill color="#FF000000" /></Ellipse><Ellipse x="4" y="4" width="18" height="18"><Fill color="{G.SAND}" /></Ellipse></PartDraw>
    </Group>''')

    # --- heure, au centre ; une seule zone TalkBack, sans branche (BC100, BC101)
    ty, th = 148, 112
    def clock(family, color, tag):
        def t(pattern, hour):
            return (f'<PartText x="60" y="{ty}" width="330" height="{th}"><Text align="CENTER"><Font {G.font(family)} size="104" color="{color}">'
                    f'{G.tpl(pattern, hour, "[MINUTE]")}</Font></Text></PartText>')
        return (f'<Condition><Expressions><Expression name="h24_{tag}">[IS_24_HOUR_MODE] == 1</Expression></Expressions>'
                f'<Compare expression="h24_{tag}"><Group name="horloge24_{tag}" x="0" y="0" width="{S}" height="{S}">{t("%02d:%02d", "[HOUR_0_23]")}</Group></Compare>'
                f'<Default><Group name="horloge12_{tag}" x="0" y="0" width="{S}" height="{S}">{t("%d:%02d", "[HOUR_1_12]")}</Group></Default></Condition>')
    add(f'''<Group name="heure" x="0" y="0" width="{S}" height="{S}">{G.AMB_HIDE}{clock(G.BOLD, G.SAND, "actif")}</Group>
    <Group name="heure_veille" x="0" y="0" width="{S}" height="{S}" alpha="0"><Variant mode="AMBIENT" target="alpha" value="255" />{clock(G.REG, AMB, "veille")}</Group>''')
    hour = "[HOUR_0_23] * [IS_24_HOUR_MODE] + [HOUR_1_12] * (1 - [IS_24_HOUR_MODE])"
    ampm = ("subText(&quot; AM PM&quot;, (1 - [IS_24_HOUR_MODE]) * [AMPM_STATE] * 3, "
            "(1 - [IS_24_HOUR_MODE]) * ([AMPM_STATE] * 3 + 3))")
    add(f'''<Group name="zone_heure" x="85" y="162" width="280" height="88">{open_seli}<ScreenReader stringId="sr_heure"><Parameter expression="{hour}" /><Parameter expression="[MINUTE_Z]" /><Parameter expression="{ampm}" /></ScreenReader>
      <PartDraw x="0" y="0" width="1" height="1"><Rectangle x="0" y="0" width="1" height="1"><Fill color="#00000000" /></Rectangle></PartDraw>
    </Group>''')

    # --- dates : le jour natif, puis la date hégirienne de Seli
    add(f'<Group name="date_gregorienne" x="0" y="0" width="{S}" height="{S}">' + G.text(C - 110, 92, 220, 26, G.REG, 20, G.SOFT,
        G.tpl("%s %s %s", "[DAY_OF_WEEK_S]", "[DAY]", "[MONTH_S]")) + '</Group>')
    def line(tag, w, h, size, color, fmt, *e):
        return f'<Group name="{tag}" x="0" y="0" width="{w}" height="{h}">{G.text(0, 0, w, h, G.REG, size, color, G.tpl(fmt, *e))}</Group>'
    add(f'''<ComplicationSlot slotId="1" displayName="slot_hijri" x="{C - 130}" y="120" width="260" height="28" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{seli}.HijriDateService" primaryProviderType="LONG_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="260" height="28" />
      <Complication type="LONG_TEXT">{G.unless_setup("date", line("date_longue", 260, 28, 20, G.SOFT, "%s", "[COMPLICATION.TEXT]"))}</Complication>
      <Complication type="SHORT_TEXT">{G.unless_setup("date_courte", line("date_court", 260, 28, 20, G.SOFT, "%s", "[COMPLICATION.TEXT]"))}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- prochaine prière : le seul nom du cadran, puis son heure
    mask = f'<PartDraw x="0" y="0" width="{mw}" height="{mh}"><Rectangle x="0" y="0" width="{mw}" height="{mh}"><Fill color="#FF000000" /></Rectangle></PartDraw>'
    nxt = (f'<Group name="prochaine" x="0" y="0" width="{mw}" height="{mh}">'
           + G.text(0, 0, mw, 34, G.SEMI, 25, G.ACCENT, G.tpl("%s", "[COMPLICATION.TITLE]"))
           + G.text(0, 34, mw, 46, G.BOLD, 36, G.ACCENT, G.tpl("%s", "[COMPLICATION.TEXT]")) + '</Group>')
    setup = message("msg_a_configurer", "open_setup").replace(f'x="{mx}" y="{my}"', 'x="0" y="0"', 1)
    add(f'''<ComplicationSlot slotId="2" displayName="slot_next" x="{mx}" y="{my}" width="{mw}" height="{mh}" supportedTypes="SHORT_TEXT EMPTY" isCustomizable="TRUE">
      <DefaultProviderPolicy primaryProvider="{seli}.NextPrayerService" primaryProviderType="SHORT_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{mw}" height="{mh}" />
      <Complication type="SHORT_TEXT">{mask}{G.unless_setup("prochaine", nxt, setup)}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    # --- jour spécial, sans pastille, sous la prière (deux lignes si besoin) ; rien les jours ordinaires
    sw_, sh_ = 220, 44
    def special(tag):
        return (f'<Group name="{tag}" x="0" y="0" width="{sw_}" height="{sh_}"><PartText x="0" y="0" width="{sw_}" height="{sh_}">'
                f'<Text align="CENTER" maxLines="2" ellipsis="TRUE"><Font {G.font(G.SEMI)} size="16" color="{G.SOFT}">{G.tpl("%s", "[COMPLICATION.TEXT]")}</Font></Text></PartText></Group>')
    add(f'''<ComplicationSlot slotId="3" displayName="slot_special" x="{C - sw_ // 2}" y="346" width="{sw_}" height="{sh_}" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" isCustomizable="TRUE">
      {G.AMB_HIDE}
      <DefaultProviderPolicy primaryProvider="{seli}.SpecialDayService" primaryProviderType="LONG_TEXT" defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" />
      <BoundingBox x="0" y="0" width="{sw_}" height="{sh_}" />
      <Complication type="LONG_TEXT">{G.unless_setup("special", special("special_long"))}</Complication>
      <Complication type="SHORT_TEXT">{G.unless_setup("special_court", special("special_c"))}</Complication>
      <Complication type="EMPTY" />
    </ComplicationSlot>''')

    body = "\n    ".join(parts)
    G.write(f"{RES}/raw/watchface.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Cadran « Seli · Anneau 24 h » — Watch Face Format v1. Généré par tools/seli/gen_face24.py : ne pas modifier à la main. -->
<WatchFace width="{S}" height="{S}">
  <Metadata key="CLOCK_TYPE" value="DIGITAL" />
  <Metadata key="PREVIEW_TIME" value="15:30:35" />
  <UserConfigurations>
    <ColorConfiguration id="accent" displayName="cfg_accent" defaultValue="or">
      <ColorOption id="or" displayName="color_gold" colors="#FFF3D48A #FFD9A441" />
      <ColorOption id="vert" displayName="color_green" colors="#FF8FD1B8 #FF3FA88A" />
      <ColorOption id="blanc" displayName="color_white" colors="#FFFFFFFF #FFE6E6E6" />
    </ColorConfiguration>
  </UserConfigurations>
  <Scene backgroundColor="#FF000000">
    {body}
  </Scene>
</WatchFace>
''')


if __name__ == "__main__":
    project()
    images()
    G.declare_font_weights(f"{RES}/font")
    watchface()
    print(f"faces/{SLUG} généré")
