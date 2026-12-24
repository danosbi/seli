# Seli — contexte pour Claude Code

Projet de **Daouda Bengaly** (Bagaly Tech, compte Google Play personnel « DAOUDA BENGALY »).
**Seli** (« la prière » en bambara) : appli Wear OS d'horaires de prière avec mode Ramadan automatique,
jours spéciaux du calendrier hégirien, complications, tuile et cadran WFF
(widget Wear OS 7 retiré de la 1.0 le 10/12/2026, prévu en 1.1).
Langue de travail avec Daouda : **français**. Il préfère les documents vivants / interactifs.

## Source de vérité

- `docs/cahier-des-charges.md` : le cahier des charges complet. **La section 18 fait foi** en cas de contradiction.
- `docs/cahier-des-charges.html` : la même chose en version interactive (maquettes du cadran, propositions A–D).
- `docs/decisions.md` : journal des décisions de Daouda. Toute nouvelle décision y est ajoutée (date + décision).
- `docs/glossaire.md` : termes religieux FR/EN à utiliser tels quels dans les chaînes.
- Avant chaque jalon produit (cahier des charges, fiche Play, sortie), relire `docs/veille-concurrence.md` et le
  dossier `veille/` du Projet claude.ai Montres.

Ne réinvente pas une règle métier : si le cahier des charges ne tranche pas, **demande à Daouda** avant d'implémenter.

## Ce qu'on construit

| Paquet | Dossier | Contenu |
|---|---|---|
| `tech.bagaly.seli` | `apps/seli/` | Appli Kotlin + Compose for Wear OS : calcul (Adhan Kotlin), réglages, complications, tuile, écrans |
| `tech.bagaly.watchface.seli` | `faces/seli/` | Cadran **Watch Face Format v1**, `hasCode="false"`, aucune ligne de Kotlin, proposition **D** (sections 12.1 et 18.1) |

- minSdk 33 (Wear OS 4), targetSdk 35.
- Langues V1 : **français (défaut) et anglais**. Noms des prières **arabes** (Fajr, Chourouq, Dhohr/Joumou'a, Asr, Maghrib, Icha ; en anglais Fajr, Sunrise, Dhuhr/Jumu'ah, Asr, Maghrib, Isha).
- Aucun réseau : **pas de permission INTERNET**, aucune donnée collectée.
- Les identifiants de paquet sont **définitifs** une fois publiés : ne pas les changer.

## Méthode de travail (imposée)

1. Avance **jalon par jalon** (section 15 du cahier : J1 Socle → J2 Surfaces → J3 Cadran → J4 Ramadan → J5 Widget).
   À la fin de chaque jalon : tests verts, essai sur émulateur, **compte rendu à Daouda** (ce qui est fait, captures,
   écarts avec le cahier, questions) et **attends son accord** avant le jalon suivant.
2. `core/` d'abord, en Kotlin pur, **testé** (horaires, hégirien, Ramadan, jours spéciaux, pastille). Valeurs de
   référence issues de **tables publiées** dont tu cites la source dans le test.
3. Daouda relit le code fonctionnalité par fonctionnalité puis teste en local : garde des commits petits, un sujet
   par commit, messages en français.
4. Tester sur émulateur après chaque changement visible (API 33 rond + image Wear OS 7 si disponible).
5. Mets à jour `docs/decisions.md` et coche l'avancement dans `docs/avancement.md`.

### Branches (règle du 01/12/2026)

- Tout le travail de la recette se fait sur la branche **`recette-1.0`** (créée depuis `main`), et on pousse
  seulement sur cette branche.
- **État au 24/12/2026** : la branche locale `recette-1.0` n'existe plus, son contenu est dans `cadrans-payants`, qui réunit toute la prochaine
  livraison. Restent `cadrans-externes` (à y fusionner), `langues-ar-tr-ur` (déjà contenue, ouverte dans le dossier principal) et `retrait-widget`.
- **Ne plus pousser sur `main`.** `main` n'est mis à jour qu'après la validation de Daouda.
- **Ne pas toucher à la branche `retrait-widget`** : pas de commit, de rebase, de fusion ni de suppression.

## Interdits

- **Ne rien publier** sur Google Play, ne rien envoyer en production, ne pas créer de release.
- Ne jamais committer de clé (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`).
- Ne jamais signer avec une clé d'un autre projet (notamment `~/migo-keys/`).
- Ne pas ajouter `INTERNET`, `ACCESS_BACKGROUND_LOCATION`, `USE_EXACT_ALARM`, `ACTIVITY_RECOGNITION` ni `BODY_SENSORS`.
- Le cadran ne doit **jamais** utiliser les expressions `[STEP_COUNT]` ou `[HEART_RATE]` (les pas passent par un
  emplacement de complication avec le fournisseur système `STEP_COUNT`).
- Pas de texte religieux inventé : libellés, jours spéciaux et formulations viennent du cahier (section 6.3) et du glossaire.

## Règles WFF v1 apprises à la dure (projet cadrans-montres)

- **Ne jamais dupliquer un id de configuration** (List/Boolean) dans plusieurs branches ou ListOption.
- Une `ListOption` n'a **qu'un seul enfant**.
- Coordonnées des enfants **relatives** au Group parent ; une zone `Launch` prend les bornes du Group parent.
- Angles d'Arc animés via `<Transform target="startAngle|endAngle">`, pas d'expression directe dans `startAngle`.
- `Compare` ne peut pas contenir directement un `PartAnimatedImage` (l'envelopper dans un Group).
- TimeText : seulement h/m/s (pas de « HH ») ; `hourFormat="24"` ou `SYNC_TO_DEVICE`.
- Pas de valeur `CONFIGURATION` dans les expressions en v1 ; la météo n'existe qu'en v2.
- Apostrophes à échapper dans `strings.xml` (`\'`).
- Emplacements de complication de l'appli : `isCustomizable="TRUE"`, `primaryProvider` = nom de composant complet
  (`tech.bagaly.seli/tech.bagaly.seli.complication.NextPrayerService`).
- **Wear OS 6** (essayé sur émulateur API 36, J3) :
  - le dessin d'un emplacement est **rogné à la forme de sa zone** (`BoundingBox`, `BoundingArc`…) : un anneau
    plein écran et un texte ne peuvent pas partager un emplacement → un emplacement par zone ;
  - un `BoundingArc` de 0° à **360°** est lu comme 0° (zone réduite à un point) : écrire 359,9° ;
  - la branche `EMPTY` d'un emplacement sans fournisseur n'est **pas dessinée** : prévoir un fournisseur système de
    repli (ex. `DATE`) et dessiner le repli dans sa branche ;
  - l'image Wear OS 6 n'a pas d'accès root : `adb shell date` impossible ; mais `settings put global auto_time 0` puis
    `cmd alarm set-time <millisecondes>` change la date sans root (essai du 04/12) ; remettre `auto_time 1` après ;
  - une appli **jamais lancée** (`stopped=true notLaunched=true`, toute appli fraîchement installée) n'est pas reliée :
    un cadran posé avant sa première ouverture reçoit NO_DATA dans ses emplacements, sans même les replis système ;
    il se rétablit seul à l'ouverture. Une appli désinstallée après coup et un emplacement « Vide » donnent aussi
    NO_DATA (Wear OS 4 relie l'appli jamais lancée). Un emplacement « Vide » qui a un repli système peut aussi
    recevoir EMPTY (06/12 : colonne de gauche ; 05/12 : NO_DATA) : ne compter sur aucun des deux ;
  - un fournisseur d'appli tout juste choisi dans l'éditeur ne reçoit **aucune demande** de donnée
    (`UPDATE_PERIOD_SECONDS` = 0) : NO_DATA jusqu'à ce que l'appli pousse ; Seli fait `requestUpdate(id)` dans
    `onComplicationActivated` (BC90, 06/12) ;
  - un emplacement déclaré après un autre dessine par-dessus, et aucun ne connaît les données d'un autre : un
    message centré sur les deux colonnes est coupé dès que la colonne de droite montre une autre appli (BC91).
  - langue de la montre sans root (l'écran « Langue » renvoie au téléphone) : `adb -s emulator-5566 shell cmd locale
    set-device-locale fr-FR` (remettre `en-US` après) ; une fois, l'appui long n'ouvrait plus le sélecteur après ce
    changement, jusqu'au redémarrage de l'émulateur (06/12).
- **Passage actif ↔ veille sur Wear OS 6 et 7 (BC93, 08/12)** : la transparence (alpha) des Variant AMBIENT s'anime
  (~0,3 s), ainsi que `x` et `width` ; Wear OS 4 bascule d'un coup. Un cache qui s'efface en même temps que ce qu'il
  cache le laisse voir à mi-chemin : poser dessous un fond noir **sans** Variant. Des groupes imbriqués qui
  s'effacent chacun multiplient leurs transparences (a⁴) : utile pour qu'un élément disparaisse presque tout de suite.
  Un groupe de largeur 0 en actif, agrandi en veille, est dessiné au mauvais endroit pendant le passage. Filmer avec
  `screenrecord` et mesurer image par image (`ffmpeg -fps_mode passthrough`).
- **Captures en veille** : en veille, le cadran n'est redessiné qu'à chaque minute ; une capture prise avant la minute
  suivante montre le fondu figé (mélange actif / veille). Attendre la minute suivante (Wear OS 6, 06/12).
- **Messages du cadran (BC91)** : un message ne doit jamais pouvoir être recouvert en partie par un emplacement dessiné
  après lui. Règle 9 de `lint_faces.py` (`tools/wff/messages.py`, test : `tools/wff/test_messages.py`) ; nommer
  `msg_…` tout dessin à garder entier.
- **TalkBack sur un cadran (essais du 09/12 sur Wear OS 4 et 5)** : relever les zones avec TalkBack actif
  (`uiautomator dump`, `content-desc` + `bounds`) et les dessiner sur une capture.
  - Une `DigitalClock` devient une zone qui lit l'heure (Wear OS 5 et 6), même celle des secondes, et dans une branche
    conditionnelle elle perd son décalage (zone collée en haut à gauche). Elle n'accepte pas de `ScreenReader`.
  - Un `ScreenReader` sur un Group marche (paramètres : `[HOUR_0_23]`, `[MINUTE]`, `[DAY_OF_WEEK_F]`, `[DAY]`,
    `[MONTH_F]`, `[BATTERY_PERCENT]`), mais ne fait pas taire ses enfants ; sur un groupe plein écran, zone plein écran.
  - Une chaîne vide sur la zone `Launch` d'un Group la retire de TalkBack ; une `PartText` seule n'est pas lue.
  - Le `ScreenReader` d'un `ComplicationSlot` est **ignoré** (Wear OS 4 et 5) : TalkBack lit la description de la
    donnée, ou à défaut son texte et son titre (une description vide ne la fait pas taire).
  - Paramètres d'un `ScreenReader` passés **en texte** : `%1$s` seulement (`%02d` → « Error »), et **tous** utilisés
    (un paramètre sauté → « Error »). Un paramètre peut être un **calcul** ou un `subText` : `[MINUTE_Z]` (« 05 »),
    `[HOUR_0_23] * [IS_24_HOUR_MODE] + [HOUR_1_12] * (1 - [IS_24_HOUR_MODE])` donne l'heure 12 / 24 h sans virgule,
    `subText(&quot; AM PM&quot;, a, b)` le suffixe (vide en 24 h) ; essais du 09/12 sur Wear OS 4 en 12 et 24 h.
  - **Aucune zone lue dans une branche** (Default, Compare, branche d'emplacement) : Wear OS 4 l'expose même inactive,
    collée en haut à gauche, d'abord dans un Default, puis dans des Compare et des branches d'emplacement après une
    mise à jour de l'appli ou du cadran (BC101). Une zone sans branche, ou muette (chaîne vide). Règle 10 de `lint_faces.py`.
  - Un emplacement avec une **action au toucher** et une description vide est lu « Sans libellé » (Pixel Watch 3,
    BC101) : pas d'action pour un emplacement qui doit se taire (le décor de Seli).
  - Ordre de lecture sur la Pixel Watch 3 (écoutes de Daouda, BC102) : les emplacements dans leur ordre de déclaration,
    puis les zones du cadran (Group), puis le système ; aucun réglage d'ordre, et l'ordre d'`uiautomator dump` n'est
    pas celui de TalkBack. Le cadre d'un emplacement suit sa `BoundingBox` (Wear OS 6).
  - Après un saut d'heure en arrière (`cmd alarm set-time`), les descriptions du cadran restent figées jusqu'au
    redémarrage de l'émulateur (Wear OS 5) ; et le tutoriel de TalkBack revient : vérifier sans toucher à l'heure.
- **Chiffres orientaux (23/12, Wear OS 4, montre en arabe d'Égypte)** : un `%d` rempli par une **fonction** (`clamp(…)`,
  `floor(…)`) fait planter le moteur (« NumberFormatException: ٠ ») et la montre n'affiche plus que son horloge nue. Écrire
  `%s` ; `%d` reste bon pour une source simple (`[DAY]`), et `%s` avec une source simple donne des chiffres 0-9. Règle 11 de
  `lint_faces.py`. Attention aux faux coupables : après un changement de langue, la montre recalcule l'aperçu de **tous** les
  cadrans installés (même désactivés) ; lire dans le journal le dernier `WatchFaceDocument: package` avant `FATAL`.
- **Arabe et ourdou, texte sur deux lignes (23/12, Wear OS 4)** : avec `maxLines="2"`, deux morceaux séparés par une espace
  simple et posés sur la **même** ligne se suivent de gauche à droite, donc dans le désordre et collés. Lier tout le texte par des
  espaces insécables s'il tient sur une ligne (règle 12 de `lint_faces.py` ; pastille : `Labels.badgeForFace`). Une seule ligne
  (`maxLines` absent ou 1) n'a pas ce défaut.
- **Cadrans payants, WFF 2 (24/12, Wear OS 5 et 6)** :
  - `[CONFIGURATION.x]` d'une liste se lit dans une expression (pas en v1) : un réglage peut déplacer ou cacher sans dupliquer d'emplacement.
  - Un `Launch` dans une branche `Default` d'emplacement reste actif même caché et remplace l'action de l'appli choisie : le mettre
    dans une branche `Compare` (règle 13 de `lint_faces.py`). Un emplacement caché garde son toucher : `Launch` vers une activité inexistante.
  - Une branche inactive ne relit pas ses conditions quand la langue change : décider la langue **au-dessus** des autres conditions.
  - Wear OS 6 rogne au `BoundingArc` et y perd l'extérieur de l'arc : préférer une `BoundingBox`.
  - Ne plus changer l'**ordre des emplacements** après publication : la montre mélange les choix de l'utilisateur.
  - Un cadran déjà posé garde ses réglages : pour essayer une valeur par défaut, le désinstaller puis le reposer.
  - Une espace en **début** de morceau de texte n'est pas dessinée (la mettre à la fin du précédent) ; plusieurs `Font` se posent de gauche à
    droite, même en arabe. La montre garde l'ancienne police en mémoire jusqu'à son redémarrage.
  - Notification en attente : point blanc dans un disque noir, 46 px au-dessus du bas de l'écran ; rien d'utile en dessous.
  - « Retour » depuis le cadran ouvre la liste des applis (Wear OS 6) : ne pas l'envoyer avant un essai de toucher.
- Langue de la montre sur Wear OS 4 (root) : `settings put system system_locales ar-EG`, `setprop persist.sys.locale ar-EG`,
  puis `stop` et `start` (`cmd locale set-device-locale` n'existe pas avant Wear OS 5).
- `textLength()` et `subText()` existent en v1 : largeur d'une pastille adaptée à son texte, taille de police par palier.
- Comparer du texte marche (`subText(…) == "PM"`, `== ":"`), mais **pas une espace** (`== " "`, même insécable) :
  la comparaison échoue toujours (essai du 02/12 sur 5554). Repérer une autre marque (ex. les deux-points).
- `<Localization calendar="ISLAMIC_UMALQURA" />` ne vaut que dans une **PartText** (paramètres du modèle et ses propres
  Transform) ; un Group ou une Condition lisent toujours le calendrier grégorien (Wear OS 4 et 6, 05/12).
  `subText(&quot;…&quot;, a, b)` sur une chaîne littérale marche (choisir un nom dans une liste).
- Un emplacement **sans donnée** (NO_DATA, « Vide » sur Wear OS 6) garde le toucher de son rectangle : une zone posée
  dessous ne reçoit rien. Un `Launch` dans une branche d'emplacement remplace l'action du fournisseur (Wear OS 4 et 6).
- Rectangle de l'emplacement = zone tactile du cadran ; `BoundingBox`/`BoundingOval` = zone de dessin (Wear OS 6) et
  zone de choix dans l'éditeur de Wear OS 6 (le dernier emplacement déclaré l'emporte).
- Wear OS 4 (moteur de cadrans 332010000) : ouvrir l'éditeur fige batterie et lune du cadran actif aux valeurs de
  l'aperçu (BC89) ; reposer le cadran. Wear OS 6 n'a pas ce défaut.
- Tests de l'appli : lancer Gradle avec le **JDK 25** (`temurin-25`, tzdata 2026e : Maroc à UTC+0) ; le JDK 21 fait
  échouer `HabousCasablancaTest`.

## Outils réutilisables (dépôt voisin `cadrans-montres`)

Daouda a un autre dépôt, `~/Desktop/Projets/cadrans-montres`, avec une chaîne d'outils WFF éprouvée :
`tools/wf.py` (scaffold, validate XSD + expressions, build), `tools/lint_faces.py` (débordements, zones tactiles,
ids dupliqués, largeurs de texte), `tools/emulateur/*.sh`. **Copie** ce qui sert dans `tools/` de ce dépôt
(en adaptant les chemins, qui étaient en dur `/home/claude/...`) plutôt que de dépendre de l'autre dépôt.
Le cadran Seli doit passer `lint_faces.py` à **0 problème**.

## Émulateur (commandes utiles)

**Règle commune aux sessions Claude Code de ce Mac** : d'autres sessions utilisent des émulateurs en même temps.
Un émulateur Wear OS 4 et un port par projet :

| Projet | AVD | Port → série adb |
|---|---|---|
| Seli | `Wear_OS_4` (Wear OS 4) | 5554 → `emulator-5554` |
| Temps visible | `TV_Wear_OS_4` (Wear OS 4) | 5556 → `emulator-5556` |
| Léon Compagnon | `Leon_Wear_OS_4` (Wear OS 4) | 5558 → `emulator-5558` |
| Stade | `Stade_Wear_OS_4` (Wear OS 4) | 5560 → `emulator-5560` |
| **Wear OS 7, partagé** (widgets, Live Update, essais Wear OS 7 de tous les projets) | `Wear_OS_7` (le seul Wear OS 7) | **5562 → `emulator-5562`** |
| Essais Wear OS 5 / 6 (cadrans, Seli) | `Wear_OS_5`, `Wear_OS_6` | 5564 / 5566 |
| Seli — petit écran rond 192 dp (tuile ; recréé le 04/12 dans Android Studio) | `Wear_OS_Small_Round` (Wear OS 4) | 5568 → `emulator-5568` |

Table commune du 01/12/2026, **identique dans tous les dépôts** (Seli, Temps visible, Léon Compagnon, Stade, cadrans).
`emulator` n'est pas dans le PATH du Mac : le lancer par `~/Library/Android/sdk/emulator/emulator -avd <AVD> -port <port>`
(sinon il prend le premier port libre). Noms exacts : `~/Library/Android/sdk/emulator/emulator -list-avds`.
- **Wear OS 4 : un par projet.** On ne lance, n'installe, ne règle (heure, Doze…) et ne ferme que le sien.
- **Wear OS 7 : un seul, partagé, une session à la fois.** Avant de le lancer, vérifier qu'il ne tourne pas déjà
  (`adb devices`, puis `adb -s emulator-5562 emu avd name`). S'il sert à une autre session : attendre ou demander à
  Daouda. Remettre l'heure automatique et la veille normale après usage, et le fermer dès qu'on a fini
  (`adb -s emulator-5562 emu kill`).
- Toujours `adb -s <série>` ; jamais `adb` sans cible, `adb -e`, `adb kill-server`, ni `./gradlew installDebug`.

Vérifier : `for d in $(adb devices | awk 'NR>1 && /emulator/ {print $1}'); do echo "$d → $(adb -s $d emu avd name | head -1)"; done`

### Émulateurs de Seli (table commune du 01/12/2026)

- Seli utilise **uniquement** `emulator-5554` avec l'image **`Wear_OS_4`** pour tous ses essais, et, pour les
  widgets (J5), le **Wear OS 7 partagé** sur le port **5562** (`emulator -avd Wear_OS_7 -port 5562`), une
  session à la fois (voir la table), puis le fermer.
- Si `emulator-5554` est occupé par une autre appli (une autre session l'a lancé), **réinstaller Seli et son
  cadran dessus** avant les essais (`adb -s emulator-5554 install -r …`), sans toucher aux émulateurs des autres
  projets (5556 Temps visible, 5558 Léon, 5560 Stade, 5562 Wear OS 7 partagé) ni à leurs applis.

- Petit écran (192 dp, Pixel Watch 41 mm) : `emulator -avd Wear_OS_Small_Round -port 5568`, ponctuellement pour la
  tuile, puis le fermer (`adb -s emulator-5568 emu kill`). Ce port est propre à Seli (hors de la table commune).
- Cadrans payants : `Seli_Wear_OS_5_Small` (384 px, accès root) et `Seli_Wear_OS_6` (454 px), un à la fois, aussi sur le port 5568.
- **Toujours lancer un émulateur en ligne de commande avec `-port`** (`~/Library/Android/sdk/emulator/emulator -avd
  <AVD> -port <port>`), jamais par le bouton ▶ d'Android Studio : il prend le premier port libre (le 04/12, il avait
  pris 5556, le port de Temps visible). Seli : `Wear_OS_4` sur 5554, `Wear_OS_Small_Round` sur 5568, Wear OS 7
  partagé sur 5562.
- Lancer l'émulateur de Seli sur son port : `emulator -avd Wear_OS_4 -port 5554` (avec fenêtre) ; `Wear_OS_5` et
  `Wear_OS_6` seulement ponctuellement, sur 5564 et 5566.
- Toujours viser son émulateur avec `adb -s emulator-5554` : **jamais** `adb` sans `-s`, jamais `adb -e`,
  jamais `adb kill-server`.
- **Jamais `./gradlew installDebug`** (ni aucune tâche `install*` de Gradle) quand plusieurs émulateurs tournent :
  elle installe sur tous. Compiler avec `assembleDebug`, puis installer sur le seul émulateur de Seli :
  `adb -s emulator-5554 install -r apps/seli/app/build/outputs/apk/debug/app-debug.apk`
  (cadran : `faces/seli/app/build/outputs/apk/debug/app-debug.apk`).
- Ne jamais changer l'heure d'un autre émulateur, ni le fermer.
- Vérifier avec `adb devices` que l'émulateur de Seli est bien sur 5554 ; sinon le signaler à Daouda.

```sh
adb -s emulator-5554 shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-watchface --es watchFaceId tech.bagaly.watchface.seli
adb -s emulator-5554 root; adb -s emulator-5554 shell settings put global auto_time 0; adb -s emulator-5554 shell date MMDDhhmmYYYY.ss   # simuler Ramadan, Aïd, jours spéciaux
adb -s emulator-5554 shell dumpsys deviceidle force-idle                                                # Doze
adb -s emulator-5554 exec-out screencap -p > capture.png
python3 tools/emulateur/wear.py -s emulator-5554 shot capture.png                                       # outil du dépôt
```

Daouda n'a **pas de montre Wear OS** : la recette se fait sur émulateur, puis en test interne Play avec des proches.

## Habitudes

- Commits au nom de Daouda Bengaly.
- Si tu prends le contrôle de l'ordinateur, le **libérer** dès que ce n'est plus nécessaire.
