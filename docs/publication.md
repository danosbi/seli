# Publication de Seli — à préparer par Daouda

Rien n'est publié par Claude Code (CLAUDE.md). Ce document rassemble ce qu'il faut pour la Play Console, d'après
la revue de conformité du 30/11/2026. À relire et adapter avant usage.

## 1. Page de confidentialité : publiée le 30/11/2026

**https://danosbi.github.io/apps-privacy/seli/** (dépôt `apps-privacy`, à côté de Léon ; anglais puis français),
pour l'appli **et** le cadran Seli. « À propos » affiche `danosbi.github.io/apps-privacy/seli`. Ne pas utiliser
la page des cadrans (`cadrans-privacy`) : elle dit que le produit « n'accède pas à votre position ».

Texte de départ (repris et détaillé sur la page) :

> **Seli — Horaires de prière & Ramadan (appli et cadran Seli)**
> Seli calcule les horaires de prière sur la montre, sans connexion à Internet : l'appli ne demande pas l'accès
> à Internet et n'envoie aucune donnée.
> - **Position** : si vous choisissez « Utiliser ma position », Seli lit votre position approximative, seulement
>   quand l'appli est ouverte, pour calculer les horaires. Elle reste sur la montre et n'est jamais transmise.
>   Vous pouvez aussi choisir une ville dans une liste, sans aucune permission.
> - **Réglages** : enregistrés uniquement sur la montre ; la sauvegarde Android est désactivée.
> - **Notifications et alarmes** : utilisées seulement pour les rappels de prière et la question de la veille du
>   Ramadan et de l'Aïd, si vous les activez.
> - Aucune donnée collectée, partagée ou vendue ; aucune publicité ; aucun compte.
> - Le cadran Seli n'utilise aucune permission ; les pas viennent du fournisseur de la montre, au choix de
>   l'utilisateur.
> Contact : support.apps@bagalytech.com

English:

> **Seli — Prayer times & Ramadan (app and Seli watch face)**
> Seli computes prayer times on the watch, offline: the app has no Internet access and sends no data.
> - **Location**: if you choose "Use my location", Seli reads your approximate location, only while the app is
>   open, to compute prayer times. It stays on the watch and is never transmitted. You can also pick a city from
>   a list, with no permission.
> - **Settings**: stored on the watch only; Android backup is disabled.
> - **Notifications and alarms**: used only for prayer reminders and the Ramadan / Eid eve question, if enabled.
> - No data collected, shared or sold; no ads; no account.
> - The Seli watch face uses no permission; steps come from the watch's own provider, if the user chooses it.
> Contact: support.apps@bagalytech.com

## 2. Play Console — appli `tech.bagaly.seli`

- Sécurité des données : **aucune donnée collectée ni partagée** (pas d'INTERNET, position sur la montre,
  sauvegarde désactivée).
- Politique de confidentialité : https://danosbi.github.io/apps-privacy/seli/ ; contact `support.apps@bagalytech.com`.
- Public cible : 13 ans et plus (hors programme Familles) ; questionnaire de classification.
- Annonces : non. Accès : aucune connexion requise. Catégorie : Style de vie.
- Permissions : aucune déclaration spéciale. `SCHEDULE_EXACT_ALARM` est accordée par l'utilisateur (pas
  `USE_EXACT_ALARM`) ; position au premier plan seulement ; pas de santé.
- Visuels prêts (11/12/2026) dans `play/appli/` : `icone-512.png`, `presentation-1024x500-fr.png` / `-en.png`, et par
  langue (`fr/`, `en/`) six captures Wear OS (`montre-1…6`, 454 × 454 px) et quatre captures « téléphone »
  (`telephone-1…4`, 1080 × 1920 px : la fiche en exige 2 à 8). Refaits par `tools/seli/play_assets.py` à partir de
  `play/captures/`. Pas de complication sur un autre cadran : Google n'admet que l'interface de l'appli (WO-G5).
- Autres déclarations à remplir (obligatoires même sans rien) : **fonctions financières : aucune** ; **santé : aucune** ;
  ID publicitaire : non ; appli d'actualités : non ; appli gouvernementale : non.
- Fiches FR et EN. Licences citées dans l'appli : Adhan (MIT), GeoNames (CC BY 4.0).
- Vérifié le 30/11 : manifeste release = position approximative, notifications, démarrage, alarme exacte,
  vibration ; aucun INTERNET, aucun USE_EXACT_ALARM.

## 3. Play Console — cadran `tech.bagaly.watchface.seli`

- Sécurité des données : aucune donnée. Même politique et même contact.
- Icône de la fiche : `play/cadran/icone-512.png`, **le cadran lui-même**, rond, jusqu'aux bords (règle WO-G4 de Google,
  en vigueur depuis le 15/07/2026 : le croissant préparé le 01/12 aurait été refusé). Même jeu de visuels que l'appli
  dans `play/cadran/` (six captures de montre : jour, Ramadan, jour spécial, vert, blanc sans secondes, **sans
  l'appli** ; cinq images « téléphone »). Depuis le 16/12 : bandeau « Horaires de prière avec l'appli Seli » /
  « Prayer times with the Seli app » sur l'image téléphone 1, et une image « Sans l'appli : soleil et dates »
  (téléphone 5, montre 6) qui montre ce que voit quelqu'un qui n'a pas encore l'appli. Le bandeau n'est que sur les images
  téléphone : Google n'admet aucun texte ajouté sur une capture de montre (WO-G5). **À envoyer par Daouda** : remplacer
  `telephone-1`, ajouter `telephone-5` et `montre-6-sans-appli`, en français et en anglais.
- Accès à l'appli : « toutes les fonctions sont disponibles sans accès spécial », en précisant que les horaires viennent
  de l'appli Seli. Même jeu de déclarations que l'appli.
- **Pays et régions** (décision de Daouda du 01/12/2026) : tous les pays de l'appli **sauf la Guinée et la
  Mauritanie**, où l'achat de l'appli Seli payante est impossible (le cadran gratuit y renverrait vers une appli
  introuvable). Play Console › cadran › Production › Pays et régions : décocher Guinée et Mauritanie (à faire par
  Daouda, rien n'est publié depuis le dépôt).
- Description bilingue qui dit clairement : **les horaires de prière viennent de l'appli Seli** (à installer
  d'abord) ; sans elle, le cadran montre le lever et le coucher du soleil, la date et la date hégirienne.
  Si le cadran a été installé avant l'appli : « Ajouter un cadran » → Seli (l'appli l'explique, avec un bouton qui ouvre
  la liste des cadrans depuis la 1.0.4).
- Police Hanken Grotesk (OFL) : licence dans `faces/seli/LICENSE-font-OFL.txt`.
- Vérifié le 30/11 : bundle release sans aucun `.dex` (exigé pour un cadran WFF).

## 4. Fiches (propositions, à relire)

Texte exact à coller dans la Play Console : le titre et la description courte après « : », la description longue
dans son bloc (sans mise en forme : la Play Console n'interprète pas le Markdown). Limites de Google Play : titre
**30** caractères, description courte **80**, description longue **4000**. Contrôle automatique des quatre fiches :

```sh
python3 tools/seli/check_play_listing.py      # échoue si une fiche dépasse une limite ou s'il en manque une
```

Fiche de l'appli réécrite le 17/12/2026 (mosquée d'abord, puis Ramadan ; ne jamais écrire « exact partout »). À recoller dans
la Play Console. Les nouveautés de la 1.1 (iqama, rappel avant la prière) n'y entrent qu'à leur sortie.

**Appli — FR**
Titre : Seli : prière & Ramadan
Courte : Les horaires de votre mosquée sur la montre, sans réseau. Ramadan automatique.
Longue :
```text
Les horaires de votre mosquée, à votre poignet.

Importez le calendrier de l'année de votre mosquée depuis l'appli Seli pour téléphone Android, incluse : une photo ou un fichier suffit, et la montre suit ses horaires tels quels. Le calendrier est lu sur le téléphone, rien n'est envoyé sur Internet.

Pas de calendrier ? Seli calcule les horaires sur la montre, avec une méthode proposée selon votre pays (Ligue islamique mondiale, Umm al-Qura, Égypte, Maroc, Turquie…). En France, où les mosquées ne suivent pas toutes la même, vous choisissez entre 12°, 15° et 18°. Asr standard ou hanafite, et chaque prière s'ajuste à la minute pour suivre votre mosquée. Méthodes de calcul sunnites ; la méthode chiite (Jafari) n'est pas proposée.

Ramadan automatique : imsak et iftar, numéro du jour, calendrier du mois. La veille du Ramadan, de l'Aïd al-Fitr (Korité) et du mois de Dhou al-hijja (qui fixe l'Aïd al-Adha, ou Tabaski), l'appli vous demande si le mois commence chez vous, et vous pouvez corriger la date dans les réglages.

Sur la montre Wear OS : complication pour votre cadran, tuile du jour, la journée et les 7 prochains jours, direction de la Qibla (aussi sur le téléphone, en grand écran), rappels vibrants au choix, prière par prière, et jours spéciaux du calendrier hégirien.

Sans réseau, sans publicité, sans compte : aucune donnée collectée.
```

**Appli — EN**
Title: Seli — Prayer times & Ramadan
Short: Your mosque's prayer times on your watch, offline. Automatic Ramadan mode.
Long:
```text
Your mosque's prayer times, on your wrist.

Import your mosque's yearly timetable with the Seli app for Android phones, included: a photo or a file is enough, and the watch follows its exact times. The timetable is read on the phone; nothing is sent over the Internet.

No timetable? Seli computes the times on the watch, with a method suggested for your country (Muslim World League, Umm al-Qura, Egypt, Morocco, Turkey…). In France, where mosques do not all follow the same one, you choose between 12°, 15° and 18°. Standard or Hanafi Asr, and each prayer can be adjusted by the minute to match your mosque. Sunni calculation methods; the Shia (Jafari) method is not included.

Automatic Ramadan mode: imsak and iftar, day number, the month's calendar. On the eve of Ramadan, Eid al-Fitr and the month of Dhu al-Hijjah (which sets Eid al-Adha), the app asks whether the month starts where you are, and you can correct the date in Settings.

On your Wear OS watch: a complication for your watch face, a tile for the day, today and the next 7 days, the Qibla direction (also on the phone, on a big screen), optional vibrating reminders, prayer by prayer, and special days of the Hijri calendar.

No network, no ads, no account: no data collected.
```

**Cadran — FR**
Titre : Seli — Cadran Prière
Courte : Heure, prochaine prière, date hégirienne. Nécessite l'appli Seli (payante).
Longue :
```text
Le cadran Wear OS de l'appli Seli : grande heure, prochaine prière et la suivante, anneau de progression vers la prière, compte à rebours, date grégorienne et hégirienne, phase de la lune, batterie et pas. En Ramadan : imsak et iftar, croissant.

Nécessite l'appli Seli (payante) pour les horaires de prière. Installez d'abord l'appli et ouvrez-la une fois, puis ajoutez le cadran. Sans l'appli, le cadran affiche le lever et le coucher du soleil, la date et la date hégirienne.

Couleur d'accent au choix (or, vert, blanc), secondes affichables.
```

**Cadran — EN**
Title: Seli — Prayer watch face
Short: Time, next prayer and Hijri date. Requires the Seli app (paid).
Long:
```text
The Seli app's Wear OS watch face: large time, next prayer and the one after, ring showing progress to the next prayer, countdown, Gregorian and Hijri date, moon phase, battery and steps. During Ramadan: imsak and iftar, crescent.

Requires the Seli app (paid) for prayer times. Install the app first and open it once, then add the watch face. Without the app, the watch face shows sunrise and sunset, the date and the Hijri date.

Accent colour (gold, green, white), optional seconds.
```

## 5. Prix (décisions de Daouda du 01/12/2026)

- **Appli `tech.bagaly.seli` : 1,99 € TTC en France** (prix de référence 1,66 € hors taxe, décision du 12/12) (Play Console › Monétisation › Prix
  de l'appli).
- **Prix locaux réduits en Afrique de l'Ouest et au Maghreb** : montants **à fixer par Daouda** dans la Play
  Console, pays par pays (par défaut, Google convertit le prix de référence au taux de change).
- **Cadran `tech.bagaly.watchface.seli` : gratuit.** Ses fiches disent que les horaires viennent de l'appli
  Seli payante, pour qu'aucun utilisateur ne soit surpris.
- Avant le premier envoi : profil de paiement Google (marchand) relié au compte de développeur, sinon la Play
  Console ne propose pas de prix.
- Une appli publiée gratuite ne peut plus devenir payante (l'inverse est possible) : régler le prix **avant** la
  première publication, test interne compris par prudence.
- Page de confidentialité : « aucun achat dans l'appli » / « no in-app purchases » (republiée le 01/12).

## 5 bis. Widget Wear OS 7 : retiré de la 1.0 (décision de Daouda du 10/12/2026)

Retiré sur `recette-1.0` par le commit `b9da13e` ; prévu en 1.1. Une Pixel Watch affiche la tuile à la place du
widget, et personne dans l'entourage n'a de Galaxy Watch sous Wear OS 7 pour le valider. Pour le remettre :
`git revert b9da13e`, puis mettre à jour les bibliothèques Glance Wear / Remote Compose (alpha) et le valider sur une
vraie montre à widgets. La branche `retrait-widget` (01/12) ne sert plus ; on n'y touche pas (CLAUDE.md).

## 5 ter. Numéro de version (règle du 01/12/2026)

- Première publication : **1.0.0** (`versionCode` 10000), pour l'appli **et** le cadran.
- Format `MAJEUR.MINEUR.CORRECTIF`, **le même pour les deux paquets** : `val SELI_VERSION` en tête de
  `apps/seli/app/build.gradle.kts` et dans `tools/seli/gen_face.py`, qui génère `faces/seli/app/build.gradle.kts`
  (le test `VersionRuleTest` échoue si les deux diffèrent).
- `versionCode = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF`, calculé par Gradle : 1.0.0 → 10000, 1.0.1 → 10001,
  1.1.0 → 10100. Il ne redescend jamais (Play refuse un `versionCode` déjà envoyé ou plus petit).
- **Depuis l'appli compagnon (règle du 12/12/2026)** : la montre et le téléphone partagent la fiche
  `tech.bagaly.seli`, chaque fichier envoyé doit avoir son propre numéro. Montre = base × 10 + 1, téléphone =
  base × 10 (1.0.2 → 100021 et 100020 ; 1.1.0 → 101001 et 101000) ; le cadran garde base. `val SELI_VERSION` est aussi en tête de
  `apps/seli/phone/build.gradle.kts` ; `VersionRuleTest` vérifie les trois. Bundle du téléphone :
  `./gradlew :phone:bundleRelease`, même clé d'envoi que la montre (Google l'exige pour qu'elles se parlent).
- CORRECTIF : correction sans nouveauté visible ; MINEUR : nouveauté (V1.1 = 1.1.0) ; MAJEUR : changement profond.
- Un paquet qui ne change pas peut ne pas être renvoyé, mais le numéro reste commun : on monte les deux.
- Réglages : `SettingsMapping.SCHEMA` (schéma des réglages, 1 en V1) est indépendant du numéro de version ; il ne
  monte que si une clé change de forme, avec une étape de conversion et un test (`SettingsUpgradeTest`).

## 5 quater. Limite connue (décision de Daouda du 06/12/2026)

- **Wear OS 4, batterie du cadran figée après l'éditeur** (BC89) : le moteur de cadrans de Wear OS 4
  (`com.google.wear.watchface.runtime` 332010000) fige la batterie native de tous les cadrans WFF (Seli, Segment…) à
  la valeur de l'aperçu, 100 %, après un passage par l'éditeur. Reposer le cadran ou redémarrer la montre la remet.
  Wear OS 6 n'a pas ce défaut ; le moteur se met à jour par Play Store sur une vraie montre. On garde la batterie
  native (option b) ; à vérifier sur une vraie montre Wear OS 4 (`recette.md`, section 11). Réponse type si un
  utilisateur le signale : « Reposez le cadran (appui long › choisir Seli) ou redémarrez la montre. »

## 6. Avant d'envoyer

- [ ] Clé d'envoi propre à Seli, hors du dépôt (jamais `~/migo-keys/`), signature d'application par Play.
- [x] Page de confidentialité Seli publiée (https://danosbi.github.io/apps-privacy/seli/), adresse dans « À propos ».
- [ ] Test interne avec des proches équipés (Galaxy Watch 4+, Pixel Watch). D'après le CLAUDE.md de
      cadrans-montres, le compte « DAOUDA BENGALY » a été créé **avant 2023** : la règle du test fermé de
      12 testeurs pendant 14 jours (comptes personnels créés après le 13/11/2023) ne devrait pas s'appliquer ;
      Daouda le vérifie dans la Play Console (décision du 01/12/2026, Q12).
- [ ] **Test interne : les deux bundles de `tech.bagaly.seli`**, celui de la montre (100021 en 1.0.2) **et** celui du
      téléphone (100020), chacun dans une version de test interne, et **les mêmes testeurs inscrits sur les deux
      pistes** (piste dédiée Wear OS pour la montre, piste principale pour le téléphone). Symptôme sinon (essai réel
      du 14/12/2026) : la fiche ouverte depuis la montre dit sur le téléphone « Cette appli n'est disponible que pour
      vos autres appareils ». Même piège pour Temps visible, Stade et Focus.
- [x] Visuels des deux fiches prêts dans `play/` (11/12/2026, sections 2 et 3).
- [x] Construction signée et contrôlée : `bash tools/publication/creer_cle.sh` (une fois, par Daouda), puis
      `python3 tools/publication/construire.py` → `out/publication/` (11/12/2026). Depuis le 15/12 : **trois**
      bundles (montre, téléphone, cadran) avec leurs codes, et contrôle de la capacité Wear gardée en release.
- [x] 1.0.3 construite le 15/12 pour le test interne de la montre et du téléphone : `docs/test-interne-1.0.3.md`.
- [x] 1.0.4 construite le 16/12 (montre 100041, téléphone 100040, cadran 10004) ; mêmes gestes que pour la 1.0.3.
- [x] 1.0.4 en **test interne** le 16/12 (15 h 17 à 15 h 27), liste « Proches Seli », les trois pistes. Écran tactile exigé :
  39 appareils en moins sur le téléphone (TV, box, ordinateurs, un casque, deux BrailleSense), aucun vrai téléphone,
  accepté par Daouda. Symboles natifs absents : avertissement attendu. Les modifications en attente des deux fiches ne
  sont pas envoyées à l'examen.
- [x] 1.0.5 construite le 16/12 à 20 h 16 (montre 100051, téléphone 100050) : deuxième date du calage au choix. Le cadran n'a
  pas changé : il reste en 1.0.4 sur Play (10005 construit, non envoyé).
- [ ] 1.0.5 en test interne, montre et téléphone.
- [x] 1.0.6 construite le 16/12 au soir (montre 100061, téléphone 100060) : calibration de la boussole, retour à l'accueil. Elle contient
  la 1.0.5 ; cadran inchangé, toujours 1.0.4 sur Play.
- [ ] 1.0.6 en test interne, montre et téléphone.
- [x] **1.1.0** construite le 20/12 à 0 h 44 (montre 101001, téléphone 101000, cadran 10100) : rappel avant la prière, iqama,
  cadran aux pas, batterie et date agrandis, nouveaux aperçus. Les **trois** bundles sont à envoyer (le cadran a changé).
  Seli désinstallé de la montre et du téléphone le 20/12 pour l'installer depuis Play.
- 1.1.0 remplacée par la 1.1.1 avant envoi (boussole, 20/12).
- [ ] **1.1.1** en test interne (montre 101011, téléphone 101010, cadran 10101) : la 1.1.0, plus l'écran de calibration qui dit que la
  boussole se recale, la vibration nette et le **journal de la boussole** (fichier sur la montre, jamais envoyé).
- [ ] **Avant la production** : `COMPASS_JOURNAL = false` dans `apps/seli/app/build.gradle.kts`, puis
  `python3 tools/publication/construire.py --production` (échoue si le journal est resté actif).
  La 1.1.1 n'est jamais promue en production : marche à suivre en tête de `docs/mep-1.0.md`.
- Déroulé complet, étape par étape : **`docs/mep-1.0.md`**.
