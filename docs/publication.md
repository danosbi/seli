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
- Wear OS : captures rondes 1:1 sans cadre (mode normal, Ramadan, tuile, complication sur un autre cadran).
  Prêtes (01/12/2026, emulator-5554, 454 × 454 px) : `play/appli/capture-aujourdhui-fr.png` et
  `play/appli/capture-today-en.png` (écran Aujourd'hui, Paris, après l'Icha : liste « Demain »).
- Fiches FR et EN. Licences citées dans l'appli : Adhan (MIT), GeoNames (CC BY 4.0).
- Vérifié le 30/11 : manifeste release = position approximative, notifications, démarrage, alarme exacte,
  vibration ; aucun INTERNET, aucun USE_EXACT_ALARM.

## 3. Play Console — cadran `tech.bagaly.watchface.seli`

- Sécurité des données : aucune donnée. Même politique et même contact.
- Icône de la fiche : `play/cadran/icone-ronde-512.png` (512 × 512 px, ronde, coins transparents ; même dessin que
  l'icône du cadran, générée par `tools/seli/play_assets.py`).
- **Pays et régions** (décision de Daouda du 01/12/2026) : tous les pays de l'appli **sauf la Guinée et la
  Mauritanie**, où l'achat de l'appli Seli payante est impossible (le cadran gratuit y renverrait vers une appli
  introuvable). Play Console › cadran › Production › Pays et régions : décocher Guinée et Mauritanie (à faire par
  Daouda, rien n'est publié depuis le dépôt).
- Description bilingue qui dit clairement : **les horaires de prière viennent de l'appli Seli** (à installer
  d'abord) ; sans elle, le cadran montre le lever et le coucher du soleil, la date et la date hégirienne.
  Si le cadran a été installé avant l'appli : « Ajouter un cadran » → Seli (l'appli l'explique aussi).
- Police Hanken Grotesk (OFL) : licence dans `faces/seli/LICENSE-font-OFL.txt`.
- Vérifié le 30/11 : bundle release sans aucun `.dex` (exigé pour un cadran WFF).

## 4. Fiches (propositions, à relire)

Texte exact à coller dans la Play Console : le titre et la description courte après « : », la description longue
dans son bloc (sans mise en forme : la Play Console n'interprète pas le Markdown). Limites de Google Play : titre
**30** caractères, description courte **80**, description longue **4000**. Contrôle automatique des quatre fiches :

```sh
python3 tools/seli/check_play_listing.py      # échoue si une fiche dépasse une limite ou s'il en manque une
```

**Appli — FR**
Titre : Seli : prière & Ramadan
Courte : Horaires de prière sur la montre, sans réseau, et mode Ramadan automatique.
Longue :
```text
Seli affiche les horaires des cinq prières sur votre montre Wear OS : complication pour votre cadran, tuile du jour, appli avec la journée, 7 jours et la direction de la Qibla.

Les horaires sont calculés sur la montre, sans Internet, selon la méthode suivie par votre mosquée (Musulmans de France 12°, France 15°, 18°, Ligue islamique mondiale, Umm al-Qura, Égypte…), avec l'Asr standard ou hanafite. Méthodes de calcul sunnites ; la méthode chiite (Jafari) n'est pas proposée.

Pendant le Ramadan, Seli passe tout seul en mode Ramadan : imsak et iftar, numéro du jour, calendrier du mois. La veille du Ramadan, de l'Aïd al-Fitr (Korité) et du mois de Dhou al-hijja (qui fixe l'Aïd al-Adha, ou Tabaski), l'appli vous demande si le mois commence chez vous, et vous pouvez corriger la date dans les réglages.

Rappels vibrants au choix, prière par prière. Jours spéciaux du calendrier hégirien. Aucune donnée collectée.
```

**Appli — EN**
Title: Seli — Prayer times & Ramadan
Short: Prayer times on your watch, computed offline, with automatic Ramadan mode.
Long:
```text
Seli shows the five daily prayer times on your Wear OS watch: a complication for your watch face, a tile for the day, and an app with today, 7 days and the Qibla direction.

Times are computed on the watch, offline, with the method your mosque follows (Musulmans de France 12°, France 15°, 18°, Muslim World League, Umm al-Qura, Egypt…), and Standard or Hanafi Asr. Sunni calculation methods; the Shia (Jafari) method is not included.

During Ramadan, Seli switches to Ramadan mode by itself: imsak and iftar, day number, the month's calendar. On the eve of Ramadan, Eid al-Fitr and the month of Dhu al-Hijjah (which sets Eid al-Adha), the app asks whether the month starts where you are, and you can correct the date in Settings.

Optional vibrating reminders, prayer by prayer. Special days of the Hijri calendar. No data collected.
```

**Cadran — FR**
Titre : Seli — Cadran Prière
Courte : Cadran Wear OS : l'heure, la prochaine prière et la date hégirienne, avec Seli.
Longue :
```text
Le cadran Wear OS de l'appli Seli : grande heure, prochaine prière et la suivante, anneau du temps restant, compte à rebours, date grégorienne et hégirienne, phase de la lune, batterie et pas. En Ramadan : imsak et iftar, croissant.

Nécessite l'appli Seli (payante) pour les horaires de prière. Sans elle, le cadran affiche le lever et le coucher du soleil, la date et la date hégirienne.

Couleur d'accent au choix (or, vert, blanc), secondes affichables.
```

**Cadran — EN**
Title: Seli — Prayer watch face
Short: Wear OS watch face: time, next prayer and Hijri date, with the Seli app.
Long:
```text
The Seli app's Wear OS watch face: large time, next prayer and the one after, ring of the time left, countdown, Gregorian and Hijri date, moon phase, battery and steps. During Ramadan: imsak and iftar, crescent.

Requires the Seli app (paid) for prayer times. Without it, the watch face shows sunrise and sunset, the date and the Hijri date.

Accent colour (gold, green, white), optional seconds.
```

## 5. Prix (décisions de Daouda du 01/12/2026)

- **Appli `tech.bagaly.seli` : 1,99 €** en Europe, **prix de référence** (Play Console › Monétisation › Prix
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

## 5 bis. Retrait du widget, si besoin (décision de Daouda du 01/12/2026)

Le widget Wear OS 7 est **gardé en V1 sous condition** : validé pendant le test interne ; s'il plante ou affiche mal
le Ramadan, il est retiré **avant la production**. Le retrait est prêt, en **un seul commit**, sur la branche
`retrait-widget` (poussée sur GitHub) :

```sh
git switch main && git pull
git cherry-pick retrait-widget        # applique le commit de retrait sur main
(cd apps/seli && ./gradlew test lintDebug assembleRelease)
git push
```

Ce que fait ce commit : supprime `widget/` (service, rendu, réveil), le service du manifeste, `seli_widget_info.xml`,
les deux images d'aperçu, la chaîne `widget_description`, les bibliothèques Glance Wear / Remote Compose, l'appel
dans `SurfaceUpdater` et la partie widget du test de l'année. La tuile, les complications et le cadran ne changent
pas. Les montres qui affichaient le widget reviennent à la tuile (même `group`).

Si `main` a beaucoup changé et que le cherry-pick bute sur un conflit : `git cherry-pick --abort`, puis demander à
Claude Code de refaire le retrait (la liste ci-dessus suffit).

Attention, montre de validation : d'après le guide de migration de Google, une **Pixel Watch** sous Wear OS 7 n'a
pas de widgets de hauteur partielle et **affiche la tuile à la place du widget** (montage « tuile + widget » de
Seli). Elle valide que l'appli ne plante pas sous Wear OS 7 (le code de mise à jour du widget y tourne), pas
l'affichage du widget, qui ne se voit que sur une montre à widgets (Galaxy Watch sous Wear OS 7).

## 5 ter. Numéro de version (règle du 01/12/2026)

- Première publication : **1.0.0** (`versionCode` 10000), pour l'appli **et** le cadran.
- Format `MAJEUR.MINEUR.CORRECTIF`, **le même pour les deux paquets** : `val SELI_VERSION` en tête de
  `apps/seli/app/build.gradle.kts` et dans `tools/seli/gen_face.py`, qui génère `faces/seli/app/build.gradle.kts`
  (le test `VersionRuleTest` échoue si les deux diffèrent).
- `versionCode = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF`, calculé par Gradle : 1.0.0 → 10000, 1.0.1 → 10001,
  1.1.0 → 10100. Il ne redescend jamais (Play refuse un `versionCode` déjà envoyé ou plus petit).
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
- [ ] Captures Play prêtes dans `play/` (icône ronde du cadran, captures carrées de l'appli FR et EN).
- [ ] Captures Play : écrans réels de l'émulateur (dossier `captures-emulateur/`).
