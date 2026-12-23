# -*- coding: utf-8 -*-
"""Dossier de relecture d'une langue : captures numérotées, page HTML autonome (images dedans), Markdown et archive .zip.

Usage : python3 tools/seli/relecture.py <ar|tr|ur> <dossier des captures de la montre> <dossier des captures du téléphone>
Écrit docs/langues/<langue>/ : captures/, relecture-<langue>.html, relecture-<langue>.md, relecture-seli-<langue>.zip
"""
import base64
import html
import io
import json
import pathlib
import re
import shutil
import sys
import zipfile

from PIL import Image

import check_play_listing as play
from questions_relecteur import ASK
from sens import PARAM, Sens, clean, load

ROOT = pathlib.Path(__file__).resolve().parents[2]
DOCS = ROOT / "docs/langues"
NAMES = {"ar": ("arabe", "العربية"), "tr": ("turc", "Türkçe"), "ur": ("ourdou", "اردو")}

# (début du nom de la capture, titre) dans l'ordre d'utilisation ; une liste par partie.
PARTS = [
    ("first", "Montre : premier lancement", [
        ("a-bienvenue", "Bienvenue"), ("a-position-trouvee", "Position trouvée"), ("a-ville", "Choisir une ville"), ("a-methode", "Méthode de calcul"),
        ("a-asr", "Asr"), ("a-rappels", "Rappels"), ("a-heure-exacte", "Autorisation des rappels à l'heure"), ("a-cest-pret", "C'est prêt"),
        ("a-aussi-sur-le-telephone", "Aussi sur votre téléphone"), ("a-configurer-sur-le-telephone", "Configurer sur le téléphone")]),
    ("daily", "Montre : tous les jours", [
        ("e-cadran", "Cadran Seli, normal"), ("e-cadran-veille", "Cadran Seli, en veille"), ("b-aujourdhui", "Accueil : aujourd'hui, prochaine prière"),
        ("b-7-jours", "7 jours"), ("f-rappel-arrivee", "Rappel de prière (Asr)"), ("b-qibla-calibrer", "Qibla : calibrer la boussole"),
        ("b-qibla-difficile", "Qibla : calibration difficile"), ("b-qibla-calibree", "Qibla : boussole calibrée"),
        ("b-qibla-avec-calibration", "Qibla, boussole calibrée"), ("b-qibla-sans-calibration", "Qibla, boussole mal calibrée"),
        ("b-aide-cadran", "Ajouter Seli à son cadran"), ("e-tuile", "Tuile"),
        ("e-complications-jour-ordinaire", "Seli sur un autre cadran, jour ordinaire")]),
    ("mosque", "Montre : caler sur ma mosquée", [
        ("b-mosquee", "Horaires de la mosquée"), ("b-mosquee-date", "Choisir la date"), ("b-mosquee-heure", "Choisir l'heure"), ("b-mosquee-resultat", "Résultat")]),
    ("settings", "Montre : réglages", [
        ("c-reglages", "Réglages"), ("c-lieu", "Lieu"), ("c-methode", "Méthode"), ("c-asr", "Asr"), ("c-latitudes", "Hautes latitudes"),
        ("c-ajustements", "Ajustements"), ("c-ajuster-fajr", "Ajuster le Fajr"), ("c-angle-fajr", "Angle du Fajr"), ("c-angle-icha", "Angle de l'Icha"),
        ("c-intervalle-fajr", "Fajr à intervalle fixe"), ("c-intervalle-icha", "Icha à intervalle fixe"), ("c-decalage-hegirien", "Décalage hégirien"),
        ("c-imsak", "Imsak"), ("c-jours-speciaux", "Jours spéciaux"), ("c-rappels", "Rappels"), ("c-rappel-avant", "Rappel avant la prière"),
        ("c-iqama", "Iqama"), ("c-iqama-asr", "Iqama de l'Asr"), ("c-joumoua", "Joumou'a"), ("c-joumoua-heure", "Heure de la Joumou'a"),
        ("c-joumoua-rappel", "Rappel de la Joumou'a"), ("c-langue", "Langue"), ("c-chiffres", "Chiffres"), ("c-appli-telephone", "Appli téléphone"), ("c-a-propos", "À propos")]),
    ("ramadan", "Montre : Ramadan et Aïd", [
        ("d-rappel-ramadan-cadran", "Cadran, 12 jours avant le Ramadan"), ("d-veille-ramadan-cadran", "Cadran, veille du Ramadan"),
        ("f-question-ramadan", "Notification de la veille du Ramadan"), ("d-veille-ramadan-question", "Question de la veille du Ramadan"),
        ("d-ramadan-jour-cadran", "Cadran, Ramadan, le jour"), ("d-ramadan-jour-appli", "Accueil, Ramadan, le jour"), ("d-ramadan-jour-tuile", "Tuile, Ramadan, le jour"),
        ("d-ramadan-jour-calendrier", "Calendrier du Ramadan"), ("f-rappel-iftar-arrivee", "Rappel de l'iftar"),
        ("d-ramadan-soir-cadran", "Cadran, Ramadan, le soir"), ("d-ramadan-soir-cadran-veille", "Cadran en veille, Ramadan, le soir"),
        ("d-ramadan-soir-appli", "Accueil, Ramadan, le soir"),
        ("e-complications-ramadan-soir", "Seli sur un autre cadran, Ramadan"), ("d-veille-aid-cadran", "Cadran, veille de l'Aïd"),
        ("d-veille-aid-question", "Question de la veille de l'Aïd"), ("d-aid-al-fitr-cadran", "Cadran, jour de l'Aïd"),
        ("d-aid-al-fitr-appli", "Accueil, jour de l'Aïd"), ("d-aid-al-fitr-tuile", "Tuile, jour de l'Aïd"),
        ("e-complications-aid-al-fitr", "Seli sur un autre cadran, jour de l'Aïd"), ("d-veille-dhoul-hijja-cadran", "Cadran, veille de Dhou al-hijja"),
        ("d-veille-dhoul-hijja-question", "Question de la veille de Dhou al-hijja"), ("d-achoura-cadran", "Cadran, jour d'Achoura")]),
    ("phone", "Téléphone", [
        ("t1-accueil", "Accueil"), ("t1-accueil-montre-aucune", "Accueil sans montre"), ("t1-accueil-montre-sans-seli", "Accueil, Seli absent de la montre"),
        ("t1-accueil-montre-loin", "Accueil, montre hors de portée"), ("t2-configurer", "Configurer la montre"), ("t2-configurer-ville", "Choisir une ville"),
        ("t2-configurer-ville-cherchee", "Ville cherchée"), ("t2-configurer-methode", "Choisir la méthode"), ("t2-configurer-ville-choisie", "Ville choisie"),
        ("t3-mosquee", "Caler sur ma mosquée"), ("t3-mosquee-resultat", "Résultat"), ("t4-calendrier", "Calendrier de la mosquée : importer"),
        ("t4-calendrier-lu", "Calendrier lu, à vérifier"), ("t4-calendrier-verifie", "Calendrier vérifié"), ("t4-calendrier-envoye", "Calendrier envoyé à la montre"),
        ("t5-qibla", "Qibla"), ("t6-reglages", "Réglages"), ("t6-reglages-city", "Ville"), ("t6-reglages-method", "Méthode"), ("t6-reglages-asr", "Asr"),
        ("t6-reglages-high-lat", "Hautes latitudes"), ("t6-reglages-prayer-jumuah", "Joumou'a"), ("t6-reglages-hijri-offset", "Décalage hégirien"),
        ("t6-reglages-imsak", "Imsak"), ("t6-reglages-special", "Jours spéciaux"), ("t6-reglages-digits", "Chiffres"), ("t7-aide", "Aide")]),
]

T = {
    "ar": {
        "dir": "rtl", "yes": "نعم", "no": "لا", "note": "ملاحظتك", "copy": "نسخ إجاباتي", "copied": "تم النسخ. ألصق الإجابات في رسالة وأرسلها.",
        "q": ["هل الكلمة صحيحة؟", "هل العبارة طبيعية؟", "هل هناك شيء مقطوع أو في غير مكانه؟"],
        "parts": {"first": "الساعة: أول تشغيل", "daily": "الساعة: كل يوم", "mosque": "الساعة: المطابقة مع مسجدي", "settings": "الساعة: الإعدادات",
                  "ramadan": "الساعة: رمضان والعيد", "phone": "الهاتف", "ask": "أسئلة نتردد فيها", "play": "صفحة Google Play"},
        "title": "مراجعة تطبيق Seli بالعربية",
        "how": ["Seli تطبيق لمواقيت الصلاة على الساعة والهاتف. الترجمة جديدة ونحتاج إلى من يقرؤها بعين ناطق باللغة.",
                "انظر إلى كل صورة، واقرأ النصوص، ثم أجب عن الأسئلة الثلاثة. إذا كان كل شيء جيدًا فاترك الأسئلة فارغة.",
                "إذا كانت الكلمة خاطئة أو غير طبيعية، فاكتب الكلمة التي تستعملها أنت في الملاحظة.",
                "انتبه خصوصًا إلى الكلمات الدينية: نريد ما يقوله المصلون فعلًا. وإن لم تكن متأكدًا فقل ذلك.",
                "أسماء المدن مكتوبة بالحروف اللاتينية عن قصد.",
                "تُحفظ إجاباتك على هاتفك. في النهاية اضغط «نسخ إجاباتي» وأرسلها إلى من أرسل إليك هذا الملف."]},
    "tr": {
        "dir": "ltr", "yes": "Evet", "no": "Hayır", "note": "Notunuz", "copy": "Cevaplarımı kopyala", "copied": "Kopyalandı. Bir mesaja yapıştırıp gönderin.",
        "q": ["Kelime doğru mu?", "Doğal mı?", "Kesilen veya yanlış yerde duran bir şey var mı?"],
        "parts": {"first": "Saat: ilk açılış", "daily": "Saat: her gün", "mosque": "Saat: camime göre ayarla", "settings": "Saat: ayarlar",
                  "ramadan": "Saat: Ramazan ve bayram", "phone": "Telefon", "ask": "Emin olamadığımız sorular", "play": "Google Play sayfası"},
        "title": "Seli'nin Türkçe çevirisini okuma",
        "how": ["Seli, saat ve telefon için bir namaz vakitleri uygulamasıdır. Çeviri yeni; ana dili Türkçe olan birinin okumasına ihtiyacımız var.",
                "Her görüntüye bakın, metinleri okuyun, sonra üç soruyu yanıtlayın. Her şey iyiyse soruları boş bırakın.",
                "Bir kelime yanlışsa veya doğal değilse, sizin kullandığınız kelimeyi not olarak yazın.",
                "Özellikle dini kelimelere dikkat edin: cemaatin gerçekten kullandığı kelimeleri istiyoruz. Emin değilseniz bunu yazın.",
                "Şehir adları bilerek Seli'nin listesindeki gibi bırakıldı.",
                "Cevaplarınız telefonunuzda saklanır. Sonunda “Cevaplarımı kopyala”ya dokunun ve bu dosyayı size gönderen kişiye iletin."]},
    "ur": {
        "dir": "rtl", "yes": "ہاں", "no": "نہیں", "note": "آپ کا نوٹ", "copy": "میرے جوابات کاپی کریں", "copied": "کاپی ہو گیا۔ پیغام میں چسپاں کر کے بھیج دیں۔",
        "q": ["کیا لفظ درست ہے؟", "کیا یہ فطری لگتا ہے؟", "کیا کچھ کٹا ہوا ہے یا غلط جگہ پر ہے؟"],
        "parts": {"first": "گھڑی: پہلی بار کھولنا", "daily": "گھڑی: روزانہ", "mosque": "گھڑی: میری مسجد سے ملائیں", "settings": "گھڑی: سیٹنگز",
                  "ramadan": "گھڑی: رمضان اور عید", "phone": "فون", "ask": "وہ سوال جن میں ہمیں شک ہے", "play": "Google Play کا صفحہ"},
        "title": "Seli کے اردو ترجمے کی جانچ",
        "how": ["Seli گھڑی اور فون کے لیے نماز کے اوقات کی ایپ ہے۔ ترجمہ نیا ہے اور ہمیں ایسے شخص کی ضرورت ہے جس کی زبان اردو ہو۔",
                "ہر تصویر دیکھیں، عبارتیں پڑھیں، پھر تین سوالوں کے جواب دیں۔ اگر سب ٹھیک ہو تو سوال خالی چھوڑ دیں۔",
                "اگر کوئی لفظ غلط یا غیر فطری ہو تو نوٹ میں وہ لفظ لکھیں جو آپ خود استعمال کرتے ہیں۔",
                "دینی الفاظ پر خاص توجہ دیں: ہمیں وہی لفظ چاہییں جو نمازی واقعی بولتے ہیں۔ یقین نہ ہو تو یہ بھی لکھ دیں۔",
                "شہروں کے نام جان بوجھ کر لاطینی حروف میں ہیں۔",
                "آپ کے جواب آپ کے فون پر محفوظ رہتے ہیں۔ آخر میں «میرے جوابات کاپی کریں» دبائیں اور اسے بھیج دیں جس نے آپ کو یہ فائل بھیجی ہے۔"]},
}
Q_FR = ["Le mot est-il juste ?", "Est-ce naturel ?", "Quelque chose est-il coupé ou mal placé ?"]
HOW_FR = ["Seli est une appli d'horaires de prière pour la montre et le téléphone. La traduction est neuve : il faut l'œil de quelqu'un dont c'est la langue.",
          "Regardez chaque image, lisez les textes, puis répondez aux trois questions. Si tout va bien, laissez les questions vides.",
          "Si un mot est faux ou pas naturel, écrivez en note celui que vous emploieriez.",
          "Attention surtout aux mots religieux : nous voulons ceux que les fidèles emploient vraiment. Si vous n'êtes pas sûr, dites-le.",
          "Les noms de villes viennent d'une liste en lettres latines, c'est voulu.",
          "Vos réponses restent sur votre téléphone. À la fin, touchez « Copier mes réponses » et envoyez-les à la personne qui vous a donné ce dossier."]
ASK_FR, PLAY_FR = "Questions où nous hésitons", "Fiche Google Play"

# Textes dessinés par le cadran et par les complications, que l'on ne sait pas relire dans l'image : clé d'une chaîne, ou
# (clé, paramètres…) où un paramètre est une clé ou un nombre. Vérifiés à l'œil sur les captures.
P, M = "prayer_", "hijri_months_short#"
IN = lambda k: ("cmp_moment_in", k)
DAY = ("ramadan_day", 13)
TINY = "hijri_months_tiny#"
NEXT = lambda k, at: ("cmp_next_long", k, "=" + at)      # « =16:57 » : écrit tel quel
FACE = {
    "e-cadran": ["special_white_days", M + "6", P + "asr", P + "maghrib", IN(P + "asr")],
    "e-cadran-veille": ["special_white_days", M + "6", P + "asr"],
    "d-rappel-ramadan-cadran": [("badge_in_days#many", "special_ramadan", 12), M + "7", P + "dhuhr", P + "asr", IN(P + "dhuhr")],
    "d-veille-ramadan-cadran": ["badge_ramadan_tomorrow_q", M + "7", P + "fajr", P + "sunrise", IN(P + "fajr")],
    "d-ramadan-jour-cadran": [DAY, M + "8", "iftar", "imsak_short", IN("iftar")],
    "d-ramadan-soir-cadran": [DAY, M + "8", "imsak_short", "iftar", IN("imsak_short")],
    "d-ramadan-soir-cadran-veille": [DAY, M + "8", "imsak_short"],
    "d-veille-aid-cadran": ["ramadan_note_eid_question", M + "9", P + "fajr", P + "sunrise", IN(P + "fajr")],
    "d-aid-al-fitr-cadran": ["special_eid_fitr", M + "9", P + "dhuhr", P + "asr", IN(P + "dhuhr")],
    "d-aid-al-fitr-cadran-veille": ["special_eid_fitr", M + "9", P + "dhuhr"],
    "d-veille-dhoul-hijja-cadran": [("badge_tomorrow", "special_dhul_hijja_ten"), M + "11", P + "fajr", P + "sunrise", IN(P + "fajr")],
    "d-achoura-cadran": ["special_ashura", M + "0", P + "dhuhr", P + "asr", IN(P + "dhuhr")],
    # Complications sur un autre cadran : mois, prières, forme courte du jour (texte puis titre), ligne longue, jour en entier.
    "e-complications-jour-ordinaire": [M + "5", P + "maghrib", P + "isha", TINY + "5", NEXT(P + "maghrib", "16:57")],
    "e-complications-ramadan-soir": [M + "8", "imsak_short", "iftar", TINY + "8", ("short_ramadan_day", 13), NEXT("imsak_short", "06:11"), DAY],
    "e-complications-aid-al-fitr": [M + "9", P + "dhuhr", P + "asr", TINY + "9", "short_eid_title", "short_eid_fitr", NEXT(P + "dhuhr", "13:02"), "special_eid_fitr"],
}


def captures(folder, prefix, others):
    """fichiers de cette capture : « nom.png » ou « nom-1.png », « nom-2.png »… sans ceux d'un nom plus long"""
    out = []
    for p in sorted(folder.glob(prefix + "*.png"), key=lambda p: [int(x) if x.isdigit() else x for x in re.split(r"(\d+)", p.stem)]):
        if re.fullmatch(re.escape(prefix) + r"(-\d+)?", p.stem) and p.stem not in others:
            out.append(p)
    return out


def letters(t):
    return re.search(r"[^\W\d_]", t)


def rows(path, sens, local, french, seen):
    """[(texte affiché, sens)] ; seuls les textes de Seli pas encore listés pour cet écran"""
    found = []
    items = json.loads(path.with_suffix(".json").read_text(encoding="utf-8") or "[]")
    shown = [i["texte"] for i in items if not i["lu"]]
    for text in shown:
        mean = sens(text)
        if mean is None or not letters(clean(text)) or clean(text) in ("Seli", "Paris", "Paris, FR", "FR", "US", "HT") or text in seen:
            continue
        seen.add(text)
        found.append((text, mean))
    return found


def jpeg(path):
    img = Image.open(path).convert("RGB")
    if img.width > 540:
        img = img.resize((540, img.height * 540 // img.width), Image.LANCZOS)
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=82, optimize=True)
    return buf.getvalue()


# Suite de mots arabes ou ourdous dans une phrase française : isolée, sinon guillemets et chiffres changent de côté.
RTL = "\u0600-\u065f\u066a-\u06ef\u06fa-\u06ff\ufdfa"
RUN = re.compile(rf"(?:\d+ ?)?[{RTL}](?:(?:[{RTL}\d\s/…]|\([{RTL}\d\s]+\))*(?:[{RTL}\d…]|\([{RTL}\d\s]+\)))?")


def mixed(text):
    """texte français d'une question en HTML : mots de droite à gauche isolés, **gras**"""
    out = RUN.sub(lambda m: f"<bdi>{m[0]}</bdi>", html.escape(text))
    return re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", out)


def questions(code):
    """[(titre, [(numéro, lignes)])] de docs/langues/questions-<langue>.md, sans les limites connues"""
    text = (DOCS / f"questions-{code}.md").read_text(encoding="utf-8").split("## Limites connues")[0]
    out = []
    for block in text.split("\n## ")[1:]:
        title, _, body = block.partition("\n")
        items = []
        for line in body.splitlines():
            cells = [c.strip() for c in line.strip().strip("|").split("|")]
            if line.startswith("|") and cells[0].isdigit():
                items.append((cells[0], [f"{cells[1]} : {cells[2]}", f"Sens : {cells[3]}", cells[4]]))
            m = re.match(r"(\d+)\. (.+)", line)
            if m:
                items.append((m[1], [m[2]]))
            elif items and line.startswith("   "):
                items[-1][1][-1] += " " + line.strip()
        if items:
            out.append((title.strip(), items))
    return out


CSS = """
:root{--bg:#f6f4ef;--card:#fff;--ink:#1d2a2d;--soft:#5b6a6d;--line:#dcd8cd;--gold:#8a5a00;--green:#1f6f5c}
@media(prefers-color-scheme:dark){:root{--bg:#0f1c1f;--card:#172a2e;--ink:#f3ecdc;--soft:#a9b8b9;--line:#2b4146;--gold:#f0c56a;--green:#6fd0b0}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:17px/1.5 system-ui,-apple-system,"Noto Naskh Arabic",sans-serif}
main{max-width:640px;margin:0 auto;padding:16px 16px 120px}h1{font-size:26px;line-height:1.25;margin:20px 0 8px}h2{font-size:21px;margin:44px 0 12px;border-bottom:2px solid var(--gold);padding-bottom:6px}
h3{font-size:18px;margin:0 0 12px}.l{display:block}.fr{color:var(--soft);font-size:15px}.card{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:16px;margin:0 0 18px}
img{display:block;margin:0 auto 14px;max-width:100%;border-radius:12px}img.w{width:300px;border-radius:50%;background:#000}img.p{width:min(300px,100%)}
dl{margin:0 0 14px}dt{font-size:18px;font-weight:600;padding-top:10px;border-top:1px solid var(--line);white-space:pre-line}dd{margin:2px 0 10px;color:var(--soft);font-size:15px;white-space:pre-line}
fieldset{border:0;padding:10px 0 0;margin:0;border-top:1px solid var(--line)}legend{float:left;width:100%;padding:0 0 6px}.a{clear:both;display:flex;gap:10px;margin-bottom:10px}
.a label{flex:1;min-height:46px;display:flex;align-items:center;justify-content:center;gap:8px;border:1px solid var(--line);border-radius:10px}
.a input{width:20px;height:20px;accent-color:var(--green)}textarea{width:100%;min-height:52px;border:1px solid var(--line);border-radius:10px;padding:10px;font:inherit;background:var(--bg);color:inherit}
nav a{display:block;padding:12px 0;border-bottom:1px solid var(--line);color:var(--gold);text-decoration:none}li{margin-bottom:8px}
#bar{position:fixed;inset:auto 0 0 0;padding:12px 16px calc(12px + env(safe-area-inset-bottom));background:var(--card);border-top:1px solid var(--line);text-align:center}
#bar button{font:600 17px system-ui;min-height:50px;width:100%;max-width:608px;border:0;border-radius:12px;background:var(--green);color:var(--card)}#said{font-size:15px}
.big{white-space:pre-line}
"""
JS = """
const K='seli-relecture-'+document.documentElement.lang,S=JSON.parse(localStorage.getItem(K)||'{}');
document.querySelectorAll('[data-k]').forEach(e=>{const k=e.dataset.k;
 if(e.type==='radio'){e.checked=S[k]===e.value;e.addEventListener('click',()=>{if(S[k]===e.value){delete S[k];e.checked=false}else S[k]=e.value;save()})}
 else{e.value=S[k]||'';e.addEventListener('input',()=>{if(e.value)S[k]=e.value;else delete S[k];save()})}});
function save(){try{localStorage.setItem(K,JSON.stringify(S))}catch(e){}}
document.getElementById('copy').onclick=async()=>{const out=['Relecture Seli · '+document.documentElement.lang];
 document.querySelectorAll('[data-item]').forEach(c=>{const l=[...c.querySelectorAll('[data-k]')].filter(e=>S[e.dataset.k]&&(e.type!=='radio'||e.checked)).map(e=>e.dataset.q+' '+S[e.dataset.k]);if(l.length)out.push('['+c.dataset.item+'] '+l.join(' | '))});
 const t=out.join('\\n');let ok=true;try{await navigator.clipboard.writeText(t)}catch(e){const a=document.createElement('textarea');a.value=t;document.body.append(a);a.select();ok=document.execCommand('copy');a.remove()}
 document.getElementById('said').textContent=ok?document.getElementById('copy').dataset.done:t};
"""


def main(code, watch, phone):
    t, sens = T[code], Sens(code)
    local, french = load("values-" + code), {**load("values-fr"), **load("values"), **OWN_SENSE.get(code, {})}
    out = DOCS / code
    shutil.rmtree(out / "captures", ignore_errors=True)
    (out / "captures").mkdir(parents=True)
    name, native = NAMES[code]
    e = lambda s: html.escape(s, quote=True)
    H, M, nav = [], [], []
    here = f'lang="{code}" dir="{t["dir"]}"'

    def ask(item, first=True):
        block = []
        for i, (q, fr) in enumerate(zip(t["q"], Q_FR), 1):
            k = f"{item}-{i}"
            # Coché en vert ou non : « oui » est la bonne réponse aux deux premières, « non » à la dernière.
            block.append(f'<fieldset><legend><span class="l" {here}>{e(q)}</span><span class="fr">{e(fr)}</span></legend><div class="a" {here}>'
                         + "".join(f'<label><input type="radio" name="{k}" value="{v}" data-k="{k}" data-q="{i}:">{e(lab)}</label>' for v, lab in (("oui", t["yes"]), ("non", t["no"])))
                         + "</div></fieldset>")
        return "".join(block) + note(item)

    def note(item):
        return f'<textarea dir="auto" data-k="{item}-n" data-q="note :" aria-label="{e(t["note"])}" placeholder="{e(t["note"])} · Votre note"></textarea>'

    md_ask = "".join(f"- {q} / {fr}  ☐ {t['yes']} ☐ {t['no']}\n" for q, fr in zip(t["q"], Q_FR)) + f"- {t['note']} / Votre note : \n\n"

    def part(key, fr):
        nav.append(f'<a href="#{key}"><span class="l" {here}>{e(t["parts"][key])}</span><span class="fr">{e(fr)}</span></a>')
        H.append(f'<h2 id="{key}"><span class="l" {here}>{e(t["parts"][key])}</span><span class="fr">{e(fr)}</span></h2>')
        M.append(f"## {t['parts'][key]} · {fr}\n\n")

    part("ask", ASK_FR)
    for title, items in questions(code):
        for n, lines in items:
            H.append(f'<div class="card" data-item="Q{n}"><h3>Q{n}</h3>' + "".join(f'<p dir="ltr">{mixed(x)}</p>' for x in lines) + f'<p class="l" {here}>{e(ASK[code][int(n)])}</p>' + note(f"Q{n}") + "</div>")
            M.append(f"**Q{n}** · {title}\n\n" + "\n\n".join(lines) + f"\n\n{ASK[code][int(n)]}" + "\n\n- Réponse : \n\n")

    number, missing, untold = 0, [], []
    for key, fr, screens in PARTS:
        part(key, fr)
        folder = phone if key == "phone" else watch
        names = {s for s, _ in screens}
        for prefix, title in screens:
            files = captures(folder, prefix, names - {prefix})
            if not files:
                missing.append(prefix)
            seen, kept = set(), 0
            for p in files:
                pairs = rows(p, sens, local, french, seen)
                if prefix in FACE:
                    pairs = face_texts(prefix, local, french)
                if not pairs and kept:
                    continue            # suite du défilement sans texte nouveau
                if not pairs:
                    untold.append(p.stem)
                kept += 1
                number += 1
                file = f"{number:03d}-{p.stem}.jpg"
                data = jpeg(p)
                (out / "captures" / file).write_bytes(data)
                head = title + (f" ({kept})" if kept > 1 else "")
                H.append(f'<div class="card" data-item="{number}"><h3>{number}. {e(head)}</h3><img class="{"p" if key == "phone" else "w"}" loading="lazy" alt="{e(head)}" src="data:image/jpeg;base64,{base64.b64encode(data).decode()}">'
                         + ("<dl>" + "".join(f"<dt {here}>{e(a)}</dt><dd>{e(b)}</dd>" for a, b in pairs) + "</dl>" if pairs else "") + ask(str(number)) + "</div>")
                cell = lambda s: s.replace("\n", " / ").replace("|", "\\|")
                M.append(f"### {number}. {head}\n\n![{head}](captures/{file})\n\n"
                         + (f"| {native} | Français |\n|---|---|\n" + "".join(f"| {cell(a)} | {cell(b)} |\n" for a, b in pairs) + "\n" if pairs else "") + md_ask)

    part("play", PLAY_FR)
    mine = play.parse((DOCS / "fiches-play.md").read_text(encoding="utf-8"))
    ref = play.parse((ROOT / "docs/publication.md").read_text(encoding="utf-8"))
    for i, (pack, label) in enumerate((("Appli", "Appli Seli"), ("Cadran", "Cadran Seli")), 1):
        for j, (field, what) in enumerate((("title", "Titre"), ("short", "Description courte"), ("long", "Description longue")), 1):
            a, b = mine[f"{pack} — {code.upper()}"][field].strip(), ref[f"{pack} — FR"][field].strip()
            size = f"{len(a)} caractères sur {play.LIMITS[field]}"
            item = f"P{(i - 1) * 3 + j}"
            H.append(f'<div class="card" data-item="{item}"><h3>{item}. {label} : {what.lower()}</h3><p class="fr">{size}</p><p class="big" {here}>{e(a)}</p><details><summary>Français</summary><p class="big fr">{e(b)}</p></details>' + ask(item) + "</div>")
            M.append(f"### {item}. {label} : {what.lower()} ({size})\n\n{a}\n\n> " + b.replace("\n", "\n> ") + "\n\n" + md_ask)

    how = lambda items, attr="": f"<ol {attr}>" + "".join(f"<li>{e(x)}</li>" for x in items) + "</ol>"
    page = (f'<!DOCTYPE html><html lang="{code}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Relecture Seli · {name}</title><style>{CSS}</style></head><body><main lang="fr">'
            f'<h1 {here}>{e(t["title"])}</h1><p class="fr">Relecture de Seli en {name}</p><div class="card">{how(t["how"], here)}</div><details class="card" open><summary>Consignes en français</summary>{how(HOW_FR)}</details>'
            f'<nav>{"".join(nav)}</nav>{"".join(H)}</main><div id="bar"><button id="copy" lang="{code}" data-done="{e(t["copied"])}">{e(t["copy"])} · Copier mes réponses</button><div id="said" dir="auto" role="status"></div></div><script>{JS}</script></body></html>')
    (out / f"relecture-{code}.html").write_text(page, encoding="utf-8")
    num = lambda items: "".join(f"{i}. {x}\n" for i, x in enumerate(items, 1)) + "\n"
    (out / f"relecture-{code}.md").write_text(f"# {t['title']}\n\nRelecture de Seli en {name}\n\n{num(t['how'])}Consignes en français :\n\n{num(HOW_FR)}" + "".join(M), encoding="utf-8")
    archive = out / f"relecture-seli-{code}.zip"
    with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted([out / f"relecture-{code}.html", out / f"relecture-{code}.md", *(out / "captures").glob("*.jpg")]):
            z.write(p, f"relecture-seli-{code}/{p.relative_to(out)}")
    print(f"{code} : {number} captures, {archive.stat().st_size // 1024} Ko ; absentes : {missing} ; sans texte : {untold}")


# Sens différent du français pour la même clé : en turc, « Bugün / Bayram » plutôt que « Bayram / Ramazan », qui se lit à l'envers.
OWN_SENSE = {"tr": {"short_eid_title": "Aujourd'hui", "short_eid_fitr": "Aïd", "short_eid_adha": "Aïd al-Adha"}}


def face_texts(prefix, local, french):
    """textes dessinés par le cadran : (texte affiché, sens)"""
    def write(item, table):
        if isinstance(item, tuple):
            text = table.get(item[0]) or table[item[0].split("#")[0] + "#other"]
            values = [str(v) if isinstance(v, int) else v[1:] if v[0] == "=" else write(v, table) for v in item[1:]]
            auto = iter(values)
            text = PARAM.sub(lambda m: values[int(re.search(r"\d", m[0])[0]) - 1] if "$" in m[0] else "…" if m[0][0] == "^" else next(auto), text)
        else:
            text = table[item]
        return text.replace("\u00a0", " ").strip()
    return [(write(k, local), write(k, french)) for k in FACE[prefix]]


if __name__ == "__main__":
    if len(sys.argv) != 4 or sys.argv[1] not in T:
        sys.exit(__doc__)
    main(sys.argv[1], pathlib.Path(sys.argv[2]).resolve(), pathlib.Path(sys.argv[3]).resolve())
