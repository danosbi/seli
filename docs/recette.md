# Recette de Seli sur émulateur — de l'installation à l'utilisation

Pour Daouda, sur ce Mac. Seli utilise **uniquement `emulator-5554`** (règle commune aux sessions, CLAUDE.md) :
toujours `adb -s emulator-5554 …`, jamais `./gradlew installDebug`.

Raccourcis utilisés plus bas (à coller une fois dans le terminal, depuis le dossier `seli`) :

```sh
cd ~/Desktop/Projets/seli
alias adb5554='~/Library/Android/sdk/platform-tools/adb -s emulator-5554'
alias montre='python3 tools/emulateur/wear.py -s emulator-5554'      # shot / tap / texts / swipe
```

## 1. Compiler (une fois, puis après chaque changement)

```sh
(cd apps/seli && ./gradlew assembleDebug)     # appli   → apps/seli/app/build/outputs/apk/debug/app-debug.apk
(cd faces/seli && ./gradlew assembleDebug)    # cadran  → faces/seli/app/build/outputs/apk/debug/app-debug.apk
```

## 2. Lancer l'émulateur

```sh
~/Library/Android/sdk/emulator/emulator -avd Wear_OS_4 -port 5554 &
~/Library/Android/sdk/platform-tools/adb devices          # doit montrer « emulator-5554  device »
```

- `Wear_OS_4` (API 33) : la recette principale (on peut y changer la date).
- `Wear_OS_6` : à essayer à la fin, même port 5554 (l'autre arrêté) ; pas de changement de date possible.

**Après chaque démarrage de l'émulateur** : `python3 tools/emulateur/scenarios.py cadran` (le moteur des cadrans de
l'image Wear OS 4 n'affiche plus les complications après un redémarrage, pour tous les cadrans ; voir
docs/decisions.md). Batterie simulée : `python3 tools/emulateur/scenarios.py batterie 80`.
Si le cadran Seli a été ajouté deux fois (sélecteur › « + »), l'outil de debug du système ne sait revenir que sur le
**premier** exemplaire : `cadran` le signale, garde l'exemplaire actif et dit de supprimer l'ancien (appui long sur le
cadran, balayer jusqu'à l'autre exemplaire Seli, glisser vers le haut › Supprimer).

## 3. Installer — l'appli d'abord, puis le cadran

```sh
adb5554 install -r apps/seli/app/build/outputs/apk/debug/app-debug.apk
adb5554 install -r faces/seli/app/build/outputs/apk/debug/app-debug.apk
```

Repartir de zéro (comme un nouvel utilisateur) : `adb5554 uninstall tech.bagaly.seli` et
`adb5554 uninstall tech.bagaly.watchface.seli`, puis réinstaller.

- [ ] Les deux installations répondent « Success ».

## 4. Premier lancement de l'appli (onboarding)

Ouvrir Seli (liste des applis, ou `adb5554 shell am start -n tech.bagaly.seli/.MainActivity`).

- [ ] Accueil : « Utiliser ma position » / « Choisir une ville ».
- [ ] **Choisir une ville** → rechercher « Niort » (ou « Paris » pour les scénarios du § 9, réglés sur Paris) :
      « Clavier », taper avec les touches de la montre, envoyer.
- [ ] **Refuser la position** (« Utiliser ma position » → « Ne pas autoriser ») : l'appli propose la ville
      (« Sans la permission, choisissez une ville. ») et la recherche au clavier marche.
- [ ] Ou **Utiliser ma position** : d'abord donner une position à l'émulateur
      `adb5554 emu geo fix -0.4758 46.3221` (Niort : longitude puis latitude), puis accepter la permission.
      Si la position ne vient pas, l'appli propose la liste des villes.
- [ ] « Quelle méthode suit votre mosquée ? » : en France, 12° / 15° / 18° côte à côte avec l'heure du Fajr et de
      l'Icha du jour. Pour ta mosquée : **Musulmans de France (ex-UOIF)**.
- [ ] Asr : Standard (ou Hanafite).
- [ ] Rappels : interrupteur « Vibrer à l'heure de chaque prière » → accepter les notifications.
- [ ] « C'est prêt » → Terminé → écran **Aujourd'hui**.

**Horaires de ta mosquée** : Réglages › Ajustements → Fajr −4, Dhohr +5, Maghrib +3, Icha +5. Comparer avec
Mawaqit (mosquée ACMDS Niort) : même heure à la minute près (Asr à 2 minutes près).

## 5. Le cadran Seli

```sh
adb5554 shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE \
  --es operation set-watchface --es watchFaceId tech.bagaly.watchface.seli
```

(ou à la main : appui long sur le cadran → faire défiler → « Ajouter » → Seli.)

- [ ] Grande heure, prochaine prière (or) et la suivante, compte à rebours, anneau du temps restant.
- [ ] Ligne des dates : date grégorienne · date hégirienne (de Seli, avec ton décalage), centrée.
- [ ] Lune à 12 h ; batterie et pas en bas ; décor à 6 h (étoile, croissant en Ramadan), à 10 px de l'anneau comme la
      lune en haut, et bien séparé de la ligne batterie · pas (11 px).
- [ ] Appui long → Personnaliser : couleur d'accent (or, vert, blanc), secondes.
- [ ] Mode ambiant (paume sur l'écran, ou `adb5554 shell input keyevent KEYCODE_SLEEP`) : affichage sobre.
- [ ] Toucher la prochaine prière → ouvre l'appli.
- [ ] **Limite de Wear OS 4** (BC89, décision du 06/12 : limite gardée) : après un passage par l'éditeur (appui long ›
      crayon, même sans rien changer), le moteur de cadrans de l'image (332010000) laisse au cadran les valeurs de
      l'aperçu : batterie à 100 %, lune presque pleine (tous les cadrans WFF, Segment compris). La veille et le
      chargeur ne les rétablissent pas : reposer le cadran (`python3 tools/emulateur/scenarios.py cadran`, ou choisir
      un autre cadran puis revenir à Seli) ou redémarrer. Wear OS 6 (moteur 334500020) n'a pas ce défaut.

- [ ] `python3 tools/emulateur/scenarios.py cadran-sans-appli` : sans l'appli, heure, « sam. 5 déc. · 25 Joum. II
      1448 » (date du système, mois en lettres, centrée), « Ouvrez ou installez Seli » sur deux lignes à la place de
      la colonne de gauche (BC91, 06/12 au soir), et à droite « Lever du soleil » / « 8:28 AM » (l'après-midi :
      « Coucher du soleil »), comme une colonne ; le toucher du message ouvre Play Store ; lune, batterie, pas ; pas
      d'anneau. En veille : le message seul, au centre sous l'heure. Sur Wear OS 6 sans position, le lever du soleil
      envoie « -- » : la droite montre alors l'emblème « Seli » et son croissant.
      Avec une autre appli à droite (Batterie, Date…) : le message reste entier à gauche.
      **Position de l'émulateur** (07/12) : le lever / coucher vient du système. Si l'émulateur a sa position GPS par
      défaut (Mountain View) avec le fuseau de Paris, les heures sont celles de Mountain View écrites à l'heure de
      Paris, et l'étiquette paraît fausse (« Sunrise 1:50 AM » à 10:16 PM : c'est le coucher de Mountain View). Ce
      n'est pas le cadran. Pour un essai juste, donner une position réelle :
      `adb -s emulator-5554 emu geo fix -0.4645 46.3237` (Niort). Le système ne change l'heure affichée qu'après
      l'événement déjà calculé. Attendu à Niort, le 7/12 : « Sunset 5:15 PM » l'après-midi, « Sunrise 8:32 AM » le
      soir (captures : `captures-emulateur/2026-12-07/soleil-niort/`).
- [ ] Seli installé mais **pas encore réglé** (avant la fin de l'onboarding) : heure, date (« sam. 5 déc. ·
      25 Joum. II 1448 », date du système), « Ouvrez Seli / pour configurer » sur deux lignes à la place de la colonne
      de gauche, et à droite l'emblème « Seli » et son croissant (BC91, 06/12 au soir) ; en veille, le message seul au
      centre sous l'heure. Le toucher du message ouvre Seli (sans l'appli : Play Store) ; ni anneau, ni pastille, ni
      « Régler ». Sur **Wear OS 6** (port 5566), un cadran posé avant la toute première ouverture de Seli montre
      « Ouvrez ou installez Seli » à la même place (le système ne relie pas une appli jamais lancée), puis se remplit
      seul dès qu'on ouvre l'appli. Même message si l'appli est désinstallée après coup. Ce message-là ne réagit pas
      au toucher (un emplacement sans donnée garde le toucher : limite, décision du 05/12 au soir).
      Avec une autre appli dans la colonne de droite (Batterie, Date…) : elle s'affiche, le message reste entier.
- [ ] **Comportement normal (Wear OS 6)** : quand la montre n'est pas reliée à un téléphone (toujours le cas sur
      l'émulateur), le système dessine son indicateur « sans téléphone » en bas de l'écran, par-dessus le décor. Il
      apparaît sur tous les cadrans ; ce n'est pas un défaut de Seli.
- [ ] Toucher : l'heure et la lune ne font rien ; colonnes, compte à rebours, date, pastille, décor et anneau ouvrent
      Seli ; la batterie ouvre l'état de la batterie ; les pas, l'action de leur fournisseur. Une autre appli posée
      dans une colonne (ex. Batterie) garde son action : elle n'ouvre jamais Seli.
- [ ] Wear OS 6 : colonne de gauche « Vide » : ni message ni morceau de message, en actif comme en veille.
      **Limite acceptée** (07/12, cas rare vu une fois le 06/12 au soir) : si l'anneau et la colonne de gauche sont
      tous deux sur « Vide » et arrivent en NO_DATA, le cadran montre « Ouvrez ou installez Seli » (entier), alors
      que Seli est réglé. En WFF v1, aucun emplacement ne connaît les données d'un autre : le cadran ne peut pas le
      savoir.
- [ ] `python3 tools/emulateur/scenarios.py appli-apres-cadran` puis l'onboarding : carte « Ajoutez Seli à votre
      cadran » sur Aujourd'hui ; appui long sur le cadran › Modifier › page Complications : toucher chaque
      emplacement et y choisir l'élément Seli (Prochaine prière, Anneau, Prière d'après, Compte à rebours, Jour
      spécial, Date hégirienne, Décor).

## 6. La tuile

- [ ] `python3 tools/emulateur/scenarios.py tuile` : ajoute la tuile Seli au carrousel et l'affiche
      (`tuile retirer` les retire toutes). Un nouvel ajout remplace la tuile ajoutée par la commande, mais s'ajoute à
      une tuile posée à la main.
- [ ] **Sur la vraie montre** : depuis le cadran, balayer vers la gauche jusqu'au bout → « + » → **Seli** (l'ajout à
      la main ne se fait pas de façon fiable sur l'émulateur).
- [ ] Les six horaires du jour, « › » devant la prochaine prière, compte à rebours qui avance.

## 6 bis. Le widget (Wear OS 7 partagé, emulator-5562) — **pour la 1.1**

**Retiré de la 1.0 le 10/12/2026 : rien à vérifier ici pour l'instant.**

Table commune du 01/12 (CLAUDE.md) : le seul Wear OS 7, **partagé entre les projets**, tourne sur le port 5562, une
session à la fois. Vérifier d'abord qu'il n'est pas déjà utilisé (`adb devices`, puis
`adb -s emulator-5562 emu avd name`) ; après usage, heure automatique remise et `adb -s emulator-5562 emu kill`.

Seulement sur l'image `Wear_OS_7`, sur son port réservé (CLAUDE.md) :

```sh
~/Library/Android/sdk/emulator/emulator -avd Wear_OS_7 -port 5562 &
alias adb5562='~/Library/Android/sdk/platform-tools/adb -s emulator-5562'
adb5562 install -r apps/seli/app/build/outputs/apk/debug/app-debug.apk
# type 1 = grand, 2 = petit (0 = plein écran)
adb5562 shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile \
  --ecn component tech.bagaly.seli/.widget.SeliWidgetService --ei type 1
adb5562 shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0
```

- [ ] Grand : date hégirienne, les six horaires sur deux lignes, « › » et or devant la prochaine, passées atténuées.
- [ ] Petit : la prochaine prière et son heure.
- [ ] À l'heure d'une prière, le widget passe seul à la suivante (dans la minute).
- [ ] Toucher le widget → l'appli.
- Recherche de ville au clavier : taper avec les touches du clavier de la montre (à la souris dans la fenêtre de
  l'émulateur, ou `python3 tools/emulateur/wear.py -s emulator-5562 type "niort" envoyer`). Ne pas utiliser
  `adb shell input text` : le texte s'affiche mais le clavier envoie un texte vide et revient au choix voix /
  clavier (c'est ce qui avait fait croire à une boucle le 01/12 ; vérifié : avec les vraies touches, Niort est
  trouvée, y compris en refusant la position).
- L'heure ne se change pas sur cette image (pas de root) : le Ramadan du widget est vérifié par le test de l'année.
- La montre émulée n'affiche pas les widgets d'elle-même (pas de « hauteur partielle ») : sans la commande, le
  carrousel montre la tuile, comme prévu par Google pour ces montres.

## 7. Les complications sur un autre cadran

- [ ] Choisir un cadran du système, appui long → Personnaliser → un emplacement → Seli : essayer
      « Prochaine prière », « Prière d'après » (nom en titre, soleil le jour, croissant la nuit), « Compte à rebours »,
      « Jour spécial » (l'annonce, sinon la date hégirienne courte avec le croissant), « Date hégirienne » (« 25 » et
      « Joum. II » en titre ; « 5 Safar » quand il tient).
- [ ] Les aperçus de l'éditeur tiennent dans les emplacements ronds (Bogolan, Classica, Numérique). Utilita met titre
      et texte sur une ligne : une annonce longue y est coupée (« J-… RAMADAN »), mise en page du cadran.

## 8. L'appli au quotidien

- [ ] **Aujourd'hui** : prochaine prière en grand, « dans … », date hégirienne, les six horaires.
- [ ] **7 jours** : la semaine, vendredi = « Joumou'a ».
- [ ] **Qibla** : flèche et degrés. Sur émulateur, faire tourner la montre avec les contrôles étendus
      (« … » à côté de l'émulateur → Virtual sensors) ; vibration quand on est aligné.
- [ ] **Réglages** : changer la langue (Français / English), la méthode, le décalage hégirien… et revenir.
- [ ] Rappels : Réglages › Rappels → « Toutes les prières » ou seulement certaines ; « Autoriser l'heure
      exacte ». Pour voir un rappel sans attendre : régler la montre 1 minute avant une prière
      (§ 9, ou `adb5554 shell date MMJJhhmmAAAA.00` après `adb5554 root`) et attendre la vibration.

### Joumou'a (11/12)

1. Réglages › Joumou'a : « Comme le Dhohr » est coché. Sans y toucher, le vendredi garde l'heure du Dhohr.
2. « Heure de votre mosquée » : choisir 13:00, valider. Le vendredi : 13:00 sur le cadran, la tuile et Aujourd'hui (avec
   « Dhohr hh:mm » dessous). Les autres jours : rien ne change.
3. Rappel › 30 min avant : vibration à 12:30, « Joumou'a, À 13:00 », une seule fois.
4. Choisir une autre ville : l'heure du Dhohr revient seule, et le réglage le dit.
5. Revenir à « Comme le Dhohr » : tout est comme avant.

## 9. Le calendrier : Ramadan, Aïd, jours spéciaux

Les heures des scénarios sont celles de **Paris** (choisir Paris pour cette partie, ou attendre quelques
minutes de plus au Maghrib pour Niort, qui est plus à l'ouest).

```sh
python3 tools/emulateur/scenarios.py liste           # les dates et ce qu'on doit voir
python3 tools/emulateur/scenarios.py veille-ramadan  # place la montre à cette date et cette heure
python3 tools/emulateur/scenarios.py reel            # À LA FIN : remet l'heure réelle
```

- [ ] `rappel-ramadan` : pastille grise « Ramadan dans 12 jours ».
- [ ] `veille-ramadan-maghrib` : après le Maghrib, pas encore de question ; pastille « Ramadan demain ? » (plus « jour 1 »).
- [ ] `veille-ramadan` : après l'Icha (décision du 01/12), notification et carte « Le Ramadan commence-t-il demain chez vous ? ».
      Répondre, puis **corriger dans Réglages** (ligne « Début du Ramadan 1448 ») ; essayer « Revenir au calcul ».
- [ ] `ramadan-jour` / `ramadan-soir` : Iftar et Imsak sur le cadran, la tuile et l'appli ; croissant.
- [ ] `ramadan-avant-imsak` : rappel de l'imsak puis du Fajr (si rappels actifs).
- [ ] `ramadan-26` : « ce soir : nuit impaire » ; Aujourd'hui › Calendrier du Ramadan.
- [ ] `veille-aid` puis `aid-al-fitr` : question de l'Aïd, puis « Aïd al-Fitr », « Aïd moubarak » sur la tuile.
- [ ] `veille-dhoul-hijja` : « Date de l'Aïd al-Adha » — « Le mois de Dhou al-hijja commence-t-il demain chez
      vous ? » — « Si oui, l'Aïd al-Adha sera le dimanche 16 mai. »
- [ ] `veille-arafat`, `aid-al-adha`, `achoura`, `vendredi` : pastilles et « Joumou'a ».
- [ ] Événements de jour : `veille-achoura-soir` → « Demain : Achoura » après le Maghrib (la date hégirienne,
      elle, est déjà le 10 Mouharram) ; `veille-aid` → « Demain : Aïd al-Fitr ».
- [ ] Événements de nuit (Réglages › Jours spéciaux : « tous ») : `veille-isra` → « Ce soir : Isra et Mi'raj » ;
      `nuit-isra` → « Isra et Mi'raj » ; `veille-mi-chaabane` → « Ce soir : Mi-Cha'bane » ;
      `veille-badr-soir` → « Ramadan · jour 16 · demain : bataille de Badr ».
- [ ] Hautes latitudes : choisir Oslo, puis `achoura` (juin) → sur Aujourd'hui, le texte « Au-delà d'environ 48°
      de latitude… Suivez l'avis de votre mosquée. » sous les horaires marqués ≈.

## 9 bis. Ajouts de la revue du 01/12 (soir)

- [ ] **Recherche de ville** : après « Rechercher », le premier résultat arrive au centre ; « springfield » montre
      « Missouri · États-Unis », « Illinois · États-Unis »… (homonymes distingués par la région).
      Clavier de 5554 en AZERTY : `python3 tools/emulateur/wear.py -s emulator-5554 type "paris" azerty`, puis
      toucher la flèche d'envoi.
- [ ] **Réglages › Méthode** : la méthode en cours est cochée.
- [ ] **Notifications refusées** (`adb -s emulator-5554 shell pm revoke tech.bagaly.seli android.permission.POST_NOTIFICATIONS`) :
      Réglages › Rappels dit « Notifications refusées… » et propose « Autoriser les notifications ».
- [ ] **Voyage, ville choisie** : `adb -s emulator-5554 shell cmd alarm set-timezone Africa/Bamako` avec Paris choisie →
      « Horaires à l'heure de Paris (UTC+1) » sous le nom ; remettre `Europe/Paris` ensuite.
- [ ] **Voyage, position** : position Paris, puis `adb -s emulator-5554 emu geo fix -8.0029 12.6392` et fuseau
      `Africa/Bamako` ; revenir dans l'appli (sans la fermer) → Bamako, horaires de Bamako.
- [ ] **Texte agrandi** : `adb -s emulator-5554 shell settings put system font_scale 1.3` → rien de coupé ; remettre 1.0.
- [ ] **Tuile en texte agrandi** (1,3) : quatre lignes, le prochain moment et les suivants, rien de coupé (BC30).
- [ ] **12 h** : `adb -s emulator-5554 shell settings put system time_12_24 12` → cadran « 9:40 » sans zéro, petit
      AM/PM sous les secondes ; colonnes « 7:08 AM » avec AM plus petit ; tuile et widget pareil ; remettre 24.
- [ ] **Après l'Icha** : Aujourd'hui, la tuile et le grand widget montrent les horaires de demain, titre « Demain »
      (Q3, Q17).
- [ ] **Voyage sans position** (BC32) : position automatique, `adb -s emulator-5554 shell settings put secure
      location_mode 0`, fuseau changé → « Horaires à l'heure de Paris (UTC+1) » et bouton « Actualiser la position » ;
      remettre `location_mode 3`, toucher le bouton → nouvelle ville ; remettre le fuseau de Paris.
      Avant de toucher le bouton, la **tuile** : titre la ville (ou « Demain » après l'Icha), horaires en lignes et
      « Horaires de Paris (UTC+1) » en dernière ligne, en entier (décision du 03/12).
- [ ] **Arrondis** (Q11) : Fajr et imsak à la minute inférieure, Maghrib et iftar à la minute supérieure (comparer
      avec le calendrier de la mosquée : jamais un iftar avant le sien).
- [ ] **TalkBack** : une heure « ≈ » se lit « environ … » ; les boutons « − / + » se lisent « Diminuer / Augmenter ».
- [ ] **À propos** : attributions (Adhan © 2016 Batoul Apps, GeoNames extrait modifié CC BY 4.0, police OFL) et
      textes des licences en bas.
- [ ] **Aperçu du cadran** dans le sélecteur : en français sur une montre en français (plus de « Mon 30 Nov »).

## 10. Finir

```sh
python3 tools/emulateur/scenarios.py reel     # heure réelle
adb5554 emu kill                              # arrête SEULEMENT l'émulateur de Seli
```

Noter les retours (capture : `montre shot capture.png`) : écran, date du scénario, ce qui était attendu, ce qui
s'affiche. Les envoyer à Claude Code tels quels.

## 11. À vérifier sur la vraie montre

Ce que l'émulateur ne montre pas de façon fiable (test interne ou première montre disponible).

- [ ] **Batterie à 100 % sur un cadran tout juste ajouté** (recette du 03/12, point 7, fermé le 04/12 : sans doute la
      batterie de l'émulateur restée à 100 %) : poser le cadran Seli sur une montre qui n'est pas pleine ; la pile et
      le pourcentage suivent le niveau réel dès l'ajout.
- [ ] **Batterie après un passage par l'éditeur** (BC89, décision du 06/12 : limite gardée) : sur une montre Wear OS 4,
      ouvrir l'éditeur du cadran Seli, en sortir, puis vérifier que la pile et le pourcentage suivent le niveau réel
      (sur l'émulateur, le moteur de cadrans 332010000 les fige à 100 %, sur tous les cadrans WFF, Segment compris ;
      reposer le cadran ou redémarrer la montre les remet). Wear OS 6 n'a pas ce défaut.
- [ ] **Tuile ajoutée à la main** : voir la section 6.
- [ ] Le cadran garde ses complications après un redémarrage de la montre.

### Pixel Watch 3 de Daouda, 07/12/2026 au soir (Android 17, API 37 : Wear OS 7)

Seli 1.0.0 et son cadran (APK debug, versionCode 10000, branche `recette-1.0` à 2ee1c4a) installés par
`adb -s 192.168.1.35:45217 install -r`, sans changer l'heure, la position ni aucun réglage. Captures dans
`captures-montre/2026-12-07/`.

- [x] Onboarding fait par Daouda : position trouvée (Niort), méthode suggérée « Musulmans de France (ex-UOIF) ».
- [x] Aujourd'hui, 7 jours, Réglages, Qibla (113° depuis le nord, La Mecque à 4 559 km) : rien de coupé hors des
      bords ronds pendant le défilement (normal). Carte « Ajoutez Seli à votre cadran » et son aide présentes (cadran
      installé avant la première ouverture de l'appli : attendu).
- [x] Cadran Seli en actif : complications remplies (anneau, Fajr / Chourouq, compte à rebours, lune, pastille, pas
      du système), **batterie = niveau réel** (86 %, comme `dumpsys battery`), ligne des dates centrée à 0,0 px.
- [x] Cadran Seli en veille : date, heure, Fajr 07:19, rien d'autre ; ligne des dates à 0,5 px du centre. Une
      capture prise pendant l'entrée en veille montrait un mélange actif / veille (secondes, message sous les
      colonnes) : pas reproduit à +3 s ni après la minute, c'est une image de transition.
- [x] Comparaison avec emulator-5554 à la même heure (22:51) : même dessin. Écarts : Fajr 07:19 sur la montre,
      07:15 sur 5554 (5554 garde des ajustements des recettes : Fajr −4 min) ; icône et format des pas (fournisseurs
      système différents).
- [x] Aucune erreur de Seli ni du moteur des cadrans dans le journal depuis l'installation.
- [ ] Qibla : vérifier que la dernière phrase (« Tournez-vous… ») se lit entière en faisant défiler.
- [ ] Après « Ajouter » du cadran Seli, la carte « Ajoutez Seli à votre cadran » disparaît d'Aujourd'hui (non vu :
      l'appli passait en veille avant la lecture).
- [ ] **Tuile** : à ajouter à la main (glisser vers la gauche depuis le cadran, « + », Seli), puis capture.
- [ ] **Formes courtes sur un cadran Google** (Utilita si présent) : poser des éléments Seli dans ses emplacements.
- [ ] **Éditeur** (BC89) : appui long sur le cadran Seli, « Personnaliser », sortir sans rien changer, puis vérifier
      que batterie et lune suivent le réel (attendu juste sur Wear OS 6 et 7).
- [ ] Vibration à l'heure d'une prière ; Qibla en tournant sur soi ; TalkBack avec la voix ; lisibilité au poignet
      (dehors, en veille) ; batterie sur une journée entière avec le cadran Seli ; redémarrage de la montre
      (complications gardées).
- [ ] À la fin : remettre le cadran de son choix (le cadran actif est Seli depuis l'essai).

### Animations et écrans, 08/12/2026 (Pixel Watch 3 sur son chargeur, et émulateur Wear OS 6 sur 5566)

Films et captures : `captures-montre/2026-12-08/`. Sur le chargeur, l'écran de charge passe devant le cadran : le
bouton retour le ferme ; l'appli passe en veille au bout de 10 s, un toucher sur l'heure en haut la réveille.

- [x] Passage veille ↔ actif du cadran : rectangle autour des colonnes et message en transparence (BC93). Corrigé
      le 08/12, vérifié sur 5566 en filmant les deux sens (cas courant et Seli à régler). Revu sur la montre le 08/12
      à 19:02 (`apres-bc93/`) : plus de bloc noir ni de message en transparence ; un rectangle très pâle ne se devine
      qu'en triplant la luminosité.
- [x] Passage d'une prière à la suivante (5566, Fajr puis Chourouq → Dhohr à l'heure exacte) : changement net, anneau
      reparti de zéro, compte à rebours juste. Sur la montre : seulement en direct, à l'heure d'une prière.
- [x] Zones du cadran sur la montre : lune et heure sans action ; date, colonnes, compte à rebours, pastille, anneau et
      décor ouvrent Seli ; batterie → économiseur de batterie ; pas → Fitbit.
- [x] Ouvrir Seli depuis le cadran alors qu'elle est déjà ouverte : second écran Aujourd'hui (BC94). Corrigé le
      08/12, vérifié sur 5566 (un seul écran, un retour pour sortir).
- [x] Ouverture de Seli et retour au cadran : animations du système, cadran complet dès le retour.
- [x] Tous les écrans et sous-écrans de l'appli (Aujourd'hui, 7 jours, Qibla, Réglages et ses onze sous-écrans,
      À propos jusqu'à la dernière ligne) à la taille de texte de la montre : rien de coupé, sauf la note de
      « Autoriser l'heure exacte » (BC95, corrigé le 08/12 : note entière sur 5566 à 1,0 et à 1,24).
- [x] Plus grande taille de texte (5566, 1,24) : rien ne sort de l'écran ; « Standard · malékite, chafiite, hanba… » et
      « Question de la veille · …Dhou al… » finissent par « … » (complets à la taille normale).
- [x] Tuile (5566) : s'affiche sans animation ; juste à la taille normale et à 1,24 ; « 0 min » avant l'heure exacte
      (BC96).
- [x] **Heure exacte des rappels** : accordée depuis sur la montre de Daouda. Le 11/12, Asr de 14:58 : notification
      « Asr, 14:58 » à 14:58:01 (lu sur la montre), vibration sentie et notification vue par Daouda (vibration forte).
- [x] **Rappels perdus sans l'heure exacte (BC97)**, remarqué par Daouda au poignet le 08/12, puis lu sur la montre
      (`dumpsys alarm`, `batterystats`, `vibrator_manager`, sans rien changer) : la montre reste en veille profonde,
      les réveils de Seli attendent la fenêtre suivante. Fajr (07:19) et Dhohr (~12:55) arrivés avec plus de 20 min
      de retard, donc jetés ; Maghrib et Icha vibrés (motif de Seli) à 17:26 et 18:39, au moment où l'écran s'est
      allumé. Notifications autorisées, « Ne pas déranger » coupé.
      Corrigé le 08/12 (réveils relais livrés en veille profonde, étape « Rappels à l'heure » dans l'accueil, carte sur
      Aujourd'hui) ; sur 5566 en veille profonde forcée, le Fajr est arrivé avec 31 s de retard. Captures :
      `captures-emulateur/2026-12-08/bc97/`. Sur l'émulateur Wear OS 6, « Autoriser » ouvre la liste « Alarmes et
      rappels » : il faut toucher Seli, puis l'interrupteur (deux gestes, le texte de l'étape le dit).
- [x] **Sur la montre sans l'heure exacte (BC97, 09/12)**, lu sur la Pixel Watch 3 sans rien changer : Fajr 07:20 →
      notification à 07:20:45 ; Dhohr 12:55 → notification à 12:55:45, vibration à 12:56:01 (Daouda : « moins de
      2 minutes de retard »). Fajr sans vibration : la montre était sur son chargeur jusqu'à 09:55 (réglage du
      système `ignoreVibrationsOnWirelessCharger`, pas Seli). Coût : 3 réveils relais pour le Dhohr ; Seli a
      consommé 0,045 mAh de 09:55 à 12:57 (`batterystats`).
- [ ] **À revoir sur la montre (BC97)** : la carte « Autoriser l'heure exacte » de l'écran Aujourd'hui (au test
      interne : l'heure exacte est déjà accordée sur cette montre) ; un jour entier avec l'heure exacte (Asr bon le 11/12).
- [ ] **Vibration forte et notification jusqu'à la prière suivante (BC98, 09/12)** : sur la montre, activer « Vibration
      forte » (Réglages › Rappels), sentir la vibration d'essai, puis un rappel ; le Fajr encore affiché au réveil.
      Sur le chargeur, aucune vibration (Wear OS).
- [ ] **TalkBack sur le cadran Seli (BC100, 09/12)** : sur la montre, glisser d'élément en élément (ordre du 10/12,
      BC102) : anneau, les deux dates d'un seul cadre, prochaine prière (« … à …, dans … h … min, puis … à … »), prière
      d'après, compte à rebours, pas, heure, batterie (anneau et dates confirmés par Daouda le 10/12) ;
      aucun cadre vert sur la lune, le motif, la pastille vide ni en haut à gauche ; toucher deux fois l'heure ouvre Seli.
      Plus aucun « Sans libellé » (étoile à 6 h, BC101) ; dans « 7 jours », chaque prière se lit avec son heure.
- [ ] **TalkBack dans l'appli et la tuile (BC103, 10/12)** : sur la montre, écran Aujourd'hui (nom, heure et durée d'un
      seul cadre), « 7 jours » (jour et date d'un seul cadre), Qibla (« Face à la Qibla » dit en tournant), un réglage
      « + / − » (la nouvelle valeur est dite), tuile (Fajr, Chourouq, Dhohr, Asr, Maghrib, Icha dans cet ordre).
- [ ] **Réglages des rappels en haut (09/12)** : Réglages › Rappels montre « Vibration forte » juste sous l'interrupteur
      (et « Autoriser l'heure exacte » au-dessus tant qu'elle manque) ; l'accueil, à refaire au test interne, propose
      « Vibration forte » sur l'étape « Rappels ».
- Méthode d'essai à éviter : `am force-stop tech.bagaly.seli` annule les actions de toucher du cadran (« Pending
  intent was canceled ») jusqu'à la prochaine ouverture de Seli. Ce que ferait aussi « Forcer l'arrêt » dans les
  réglages de la montre.

## 12. À vérifier au test interne

Avec les proches équipés (Galaxy Watch 4+, Pixel Watch), sur des installations faites depuis Play.

- [ ] **Cadran choisi avant la première ouverture de Seli** (décision du 04/12) : installer Seli et son cadran depuis
      Play, poser le cadran Seli **sans ouvrir l'appli**. Attendu : l'heure, la date et un message, jamais un cadran
      vide. Wear OS 4 / 5 : « Ouvrez Seli pour configurer ». Wear OS 6 : « Ouvrez ou installez Seli » (l'appli jamais
      ouverte n'est pas reliée). Puis ouvrir Seli : « Ouvrez Seli pour configurer » jusqu'à la fin de l'onboarding,
      puis les horaires, **sans reposer le cadran**.
- [ ] Horaires comparés au calendrier d'une mosquée proche des testeurs.

## 13. Nouveautés de la 1.1, sur la Pixel Watch 3

- [ ] **Montre verrouillée** (au poignet, puis retirée et verrouillée) : le cadran Seli et la complication montrent-ils encore
      les horaires ? Le rappel arrive-t-il ? Pas encore essayé (la montre n'a pas de code) : à voir en test interne.
- [x] **Rappel avant la prière** : deux rappels, l'un X minutes avant, l'autre à l'heure (20/12, heure avancée sur la
      montre : 12 h 50 « Dhohr — À 13:05 · Iqama 13:10 », puis 13 h 05 « Dhohr — 13:05 · Iqama 13:10 »).
- [x] **Iqama** : heure juste sous la prière (Aujourd'hui) et dans le rappel ; absente le vendredi au Dhohr (20/12 :
      vendredi 25/12, 12 h 45 « Joumou'a — À 13:00 », sans iqama).
- [x] **Réglages depuis le téléphone** : iqama et rappel avant arrivent sur la montre (20/12 : Dhohr +5 et rappel
      15 min réglés sur le téléphone, vus sur la montre).
- [x] **Cadran, tailles agrandies** (retours du 19/12) : pas jusqu'à 100 000, batterie 5 et 100 %, date la plus longue
      en français et en anglais, 12 et 24 h, veille : rien ne déborde (Pixel Watch 3, émulateurs Wear OS 4 et 6, 19-20/12).
- [ ] **Boussole** (1.1.1) : ∞ rempli, l'écran dit que la boussole se recale, ou de bouger ; vibration nette à « Boussole calibrée ».
      Si elle reste longtemps à « faible » : noter l'heure, brancher la montre, puis lire le journal :
      `adb -s <montre> pull /sdcard/Android/data/tech.bagaly.seli/files/boussole.txt`.
- [ ] **Cadran Anneau 24 h** : lisible au soleil et en veille, point à la bonne place, bonne police (celle de Seli) après un
      changement de cadran, TalkBack. Mis de côté le 19/12 (second cadran pas dans cette version).
