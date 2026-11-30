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
- Fiches FR et EN. Licences citées dans l'appli : Adhan (MIT), GeoNames (CC BY 4.0).
- Vérifié le 30/11 : manifeste release = position approximative, notifications, démarrage, alarme exacte,
  vibration ; aucun INTERNET, aucun USE_EXACT_ALARM.

## 3. Play Console — cadran `tech.bagaly.watchface.seli`

- Sécurité des données : aucune donnée. Même politique et même contact.
- Description bilingue qui dit clairement : **les horaires de prière viennent de l'appli Seli** (à installer
  d'abord) ; sans elle, le cadran montre le lever et le coucher du soleil, la date et la date hégirienne.
  Si le cadran a été installé avant l'appli : « Ajouter un cadran » → Seli (l'appli l'explique aussi).
- Police Hanken Grotesk (OFL) : licence dans `faces/seli/LICENSE-font-OFL.txt`.
- Vérifié le 30/11 : bundle release sans aucun `.dex` (exigé pour un cadran WFF).

## 4. Fiches (propositions, à relire)

**Appli — FR**
Titre : Seli — Horaires de prière & Ramadan
Courte : Horaires de prière sur votre montre, calculés sans réseau, et mode Ramadan automatique.
Longue : Seli affiche les horaires des cinq prières sur votre montre Wear OS : complication pour votre cadran,
tuile du jour, appli avec la journée, 7 jours et la direction de la Qibla. Les horaires sont calculés sur la
montre, sans Internet, selon la méthode suivie par votre mosquée (France 12°, 15°, 18°, Ligue islamique mondiale,
Umm al-Qura, Égypte…), avec l'Asr standard ou hanafite. Pendant le Ramadan, Seli passe tout seul en mode Ramadan :
imsak et iftar, numéro du jour, calendrier du mois ; la veille, l'appli vous demande si le mois commence chez vous.
Rappels vibrants au choix, prière par prière. Jours spéciaux du calendrier hégirien. Aucune donnée collectée.

**Appli — EN**
Title: Seli — Prayer times & Ramadan
Short: Prayer times on your watch, computed offline, with automatic Ramadan mode.
Long: Seli shows the five daily prayer times on your Wear OS watch: a complication for your watch face, a tile
for the day, and an app with today, 7 days and the Qibla direction. Times are computed on the watch, offline,
with the method your mosque follows (France 12°, 15°, 18°, Muslim World League, Umm al-Qura, Egypt…), and Standard
or Hanafi Asr. During Ramadan, Seli switches to Ramadan mode by itself: imsak and iftar, day number, the month's
calendar; on the eve, the app asks whether the month starts where you are. Optional vibrating reminders, prayer by
prayer. Special days of the Hijri calendar. No data collected.

**Cadran — FR**
Titre : Seli — Cadran Prière
Courte : L'heure, la prochaine prière et la date hégirienne ; avec l'appli Seli.
Longue : Le cadran de l'appli Seli : grande heure, prochaine prière et la suivante, anneau du temps restant,
compte à rebours, date grégorienne et hégirienne, phase de la lune, batterie et pas. En Ramadan : imsak et
iftar, croissant. **Nécessite l'appli Seli pour les horaires de prière** ; sans elle, lever et coucher du soleil.
Couleur d'accent au choix (or, vert, blanc), secondes affichables.

**Cadran — EN**
Title: Seli — Prayer watch face
Short: Time, next prayer and Hijri date; with the Seli app.
Long: The Seli app's watch face: large time, next and following prayer, ring of the time left, countdown,
Gregorian and Hijri date, moon phase, battery and steps. During Ramadan: imsak and iftar, crescent. **Requires the
Seli app for prayer times**; without it, sunrise and sunset. Accent colour (gold, green, white), optional seconds.

## 5. Avant d'envoyer

- [ ] Clé d'envoi propre à Seli, hors du dépôt (jamais `~/migo-keys/`), signature d'application par Play.
- [x] Page de confidentialité Seli publiée (https://danosbi.github.io/apps-privacy/seli/), adresse dans « À propos ».
- [ ] Test interne avec des proches équipés (Galaxy Watch 4+, Pixel Watch). D'après le CLAUDE.md de
      cadrans-montres, le compte a été créé avant 2023 : pas de test fermé obligatoire à 12 testeurs
      (à confirmer dans la Play Console).
- [ ] Captures Play : écrans réels de l'émulateur (dossier `captures-emulateur/`).
