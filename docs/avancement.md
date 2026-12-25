# Avancement — Seli

Claude Code coche au fur et à mesure et ajoute une ligne de compte rendu par jalon.

## J1 — Socle
- [x] Projet Android `apps/seli/` (Kotlin, Compose for Wear OS, minSdk 33, targetSdk 35, FR + EN)
- [x] `core/` : calcul Adhan, méthodes (section 4.2), suggestion par pays, hautes latitudes, ajustements
- [x] `core/` : date hégirienne + décalage + bascule au Maghrib, jours spéciaux, règle de la pastille
- [x] Tests unitaires avec tables de référence sourcées (Paris, Bamako, Dakar, La Mecque, Oslo)
- [x] Réglages (DataStore) + onboarding (lieu, méthode, Asr, rappels)
- [x] Compte rendu J1 → accord de Daouda (29/11/2026)

> **Compte rendu J1 (29/11/2026)** — 86 tests verts (82 `core`, 4 réglages), Android Lint sans remarque.
> Essai complet sur émulateur Wear OS 4 (API 33) en français, anglais et pseudo-langue : onboarding par
> position (Paris) et par ville (Bamako, Londres), refus de la permission, Ramadan jour 26, veille et soir
> de l'Aïd, vendredi (Joumou'a). Émulateur Wear OS 7 (API 37) installé mais il plante au démarrage
> (voir decisions.md). En attente de l'accord de Daouda pour J2.

## J2 — Surfaces
- [x] Complications : principale, prière suivante, compte à rebours, jour spécial, hégirien, décor
- [x] Tuile
- [x] Écrans Aujourd'hui, 7 jours, Qibla, Réglages, À propos
- [x] Compte rendu J2 → accord de Daouda (29/11/2026)

> **Compte rendu J2 (29/11/2026)** — 113 tests verts (108 `core`, 5 réglages), Android Lint sans remarque,
> construction release minifiée correcte. Six complications avec timeline de 36 h (aucun réveil à chaque
> prière), tuile avec timeline et compte à rebours dynamique, écrans Aujourd'hui, 7 jours, Qibla (boussole
> corrigée de la déclinaison), Réglages complets (rappels prière par prière), À propos. Essais sur
> émulateur Wear OS 4 : complication sur le cadran Segment, tuile en français, en anglais (12 h) et en
> Ramadan, boussole simulée alignée, changement de langue. Méthodes Maroc / Algérie / Tunisie : angles
> confirmés par trois sources tierces, aucune source officielle lisible (voir decisions.md). En attente de
> l'accord de Daouda pour J3.

## J3 — Cadran
- [x] Outils WFF copiés depuis cadrans-montres (`tools/wff/` : `wf.py`, `check_expr.py`, `lint_faces.py`)
- [x] Cadran `faces/seli/` proposition D, `lint_faces.py` à 0
- [x] Captures émulateur (normal, Ramadan, jour spécial, veille), centrage vérifié
- [x] Compte rendu J3 → accord de Daouda (30/11 : « fais tous les jalons que tu peux »)

> **Compte rendu J3 (30/11/2026)** — Cadran WFF v1 généré par `tools/seli/gen_face.py` : validateur officiel
> PASSED (101 expressions), `lint_faces.py` à 0. Essais Wear OS 4 (API 33) : jour ordinaire, Ramadan jour et
> soir, 26 Ramadan, Achoura, veille d'Arafat, rappel du Ramadan, veille du Mawlid (« Tous »), mode veille.
> Essais Wear OS 6 (API 36) : sans l'appli, appli installée après le cadran, avec l'appli. Trois défauts propres
> à Wear OS 6 trouvés et corrigés (rognage à la zone, arc de 360°, branche EMPTY), plus un défaut de langue
> de l'appli (complications démarrées par le système). En attente de l'accord de Daouda pour J4.

## J4 — Ramadan et rappels
- [x] Mode Ramadan, question de la veille, Aïd (débuts de mois observés, Ramadan de 30 jours possible)
- [x] Rappels vibrants (alarmes exactes ou fenêtre de 10 min, veille profonde, reprogrammation)
- [x] Tests de dates simulées (unitaires et émulateur : veille du Ramadan, veille de l'Aïd, 30 Ramadan, Aïd)
- [x] Compte rendu J4 → décisions et validations de Daouda (30/11 : question de la veille corrigeable, Dhou al-hijja,
  hautes latitudes, pastilles du jour et de la nuit, « Ramadan demain ? » / « Aïd demain ? »)

> **Compte rendu J4 (30/11/2026)** — 127 tests verts (122 `core`, 5 réglages), Lint sans remarque. Essais
> émulateur Wear OS 4 : rappel du Dhohr à 12:40:02, rappel de l'Asr en veille profonde (Doze) à 14:37:02,
> alarme inexacte sans autorisation (fenêtre 10 min) ; question de la veille au Maghrib du 6 février 2027,
> « Oui, demain » → Ramadan dès le 7 ; question de l'Aïd le 7 mars, « Non, après-demain » → 30 Ramadan le 8,
> Aïd al-Fitr le 9.

## J5 — Widget
- [x] Premier essai : émulateur Wear OS 7 qui plante au démarrage (code 139, 30/11) → widget pas commencé
- [x] Nouvel essai le 01/12 sur `Wear_OS_7`, port **5564** : **démarre** (API 37, Android 17)
- [x] Widget Glance Wear (`SeliWidgetService`, alpha23) relié à la tuile par `group` : petit = prochaine prière,
      grand = la journée ; en Ramadan imsak et iftar, « Ramadan · jour N » ; toucher → l'appli
- [x] Essayé sur 5564 : petit et grand en français et en anglais, actualisation seule au changement de prière
      (12:40:17), version R8 (release) affichée et touchable ; sur Wear OS 4 (5554) aucun effet ni plantage
- [x] Test de l'année 1448 : contenu des deux tailles à chaque créneau, FR et EN ; aucune permission ajoutée
- [ ] Rendu du Ramadan vu à l'écran : impossible sur l'image Wear OS 7 (pas de changement de date sans root) ;
      contenu vérifié par le test de l'année
- [x] Compte rendu J5 → widget gardé en V1 **sous condition** (test interne) ; retrait prêt sur la branche
      `retrait-widget` (publication.md, 5 bis)
- [x] **Widget retiré de la 1.0, reporté en 1.1** (décision de Daouda, 10/12) : personne n'a de Galaxy Watch sous
      Wear OS 7 pour le valider ; une Pixel Watch affiche la tuile. Commit `b9da13e` ; 297 tests, Lint sans remarque,
      version de publication construite, permissions inchangées ; installé sur la Pixel Watch 3

## Revues par experts (30/11/2026)
- [x] Wear OS, pratique musulmane, interface, conformité Play, QA des calculs : corrections faites
  (voir decisions.md, 30/11 nuit) — 135 tests verts, Lint sans remarque
- [x] 6 points à décider par Daouda (decisions.md) : tous tranchés le 30/11

## Avant publication (Daouda)
- [ ] Recette fonctionnelle complète
- [ ] Test interne Play avec des proches équipés
- [x] BC141 — Proposer l'appli du téléphone selon la règle commune du 14/12 (`PhoneAppRule` dans `core`, testée ;
      page unique `PhoneAppScreen` aux trois endroits) ; émulateur seul (5554) : rien à la fin de l'accueil, sur
      l'écran du jour ni dans Réglages (piège : `PhoneTypeHelper` y répond « Android », d'où la condition d'un téléphone
      relié)
- [x] Essai réel du 14/12 (Pixel Watch 3 + Honor, versions de débogage) : sans l'appli du téléphone, page « Aussi sur
      votre téléphone » après « Terminé », ligne sur l'écran du jour et dans Réglages ; « Ouvrir sur le téléphone » ouvre
      la fiche dans Play sur le Honor ; « Ne plus proposer » retire la ligne de l'écran du jour, Réglages la garde ;
      l'appli du téléphone réinstallée, « Installée sur le téléphone » dans Réglages au bout de 5 s
- [ ] ❓ Play Console : sur le Honor, la fiche dit « Cette appli n'est disponible que pour vos autres appareils » :
      l'appli du téléphone doit être dans la même version de test interne que celle de la montre
      Relevé de la Play Console du 15/12 (lecture seule, session seli-a6, rapport
      `~/Desktop/Projets/play-console/etat-2026-12-15.md`) : seule la piste de test interne **Wear OS** a une version
      (1.0.2, 10002) ; **aucun bundle du téléphone** en test interne, cause probable du message sur le Honor. Le
      prochain bundle du téléphone doit être construit depuis `recette-1.0` (capacité gardée en release depuis le 13/12,
      vérifiée le 15/12 avec `aapt2 dump resources`)
- [ ] ❓ Play Console : **Android XR** actif sur les deux fiches (appli et cadran) en plus de Wear OS ; à décocher sans
      doute (Daouda)
- [ ] Play Console : 11 modifications prêtes mais non envoyées à l'examen sur chaque fiche (fiches FR/EN, contenu de
      l'appli, statut de professionnel, facteur de forme Wear OS, catégorie) ; statut de commerçant UE à envoyer avant
      le 01/02/2027 (Daouda)
- [ ] Testeurs : la liste « Proches Seli » ne contient que Daouda ; y ajouter les proches équipés (Daouda)
- [ ] Fluidité vérifiée sur la version du test interne Play (sans débogage) : défilements, retours, démarrage,
      sur la montre et le téléphone (décision du 14/12 ; les versions de débogage saccadent, voir BC140)
- [x] Page de confidentialité Seli publiée : https://danosbi.github.io/apps-privacy/seli/ (30/11/2026)
- [ ] Fiches FR/EN (propositions dans publication.md, à valider ; longueurs contrôlées par
      `tools/seli/check_play_listing.py`) et captures du Store
- [x] Prix : **appli et cadran gratuits, sans publicité** (décision du 23/12, remplace 1,99 €) ; [ ] passer la fiche de l'appli en
      « Gratuite » dans la Play Console (Daouda, choix définitif) ; [ ] recocher Guinée et Mauritanie pour le cadran
- [x] Page de confidentialité : « aucun achat dans l'appli » / « no in-app purchases », republiée le 01/12
- [x] Recherche de ville sans la position vérifiée sur Wear OS 7 (5564) + test `CitySearchInputTest`
- [x] Adresse de contact dans « À propos » : support.apps@bagalytech.com (30/11/2026)
- [ ] Fiche Play avec support.apps@bagalytech.com (la page de confidentialité l'a déjà)

## Recette sur émulateur (30/11/2026, fin de soirée)
- [x] Cadran vide sur 5554 diagnostiqué : défaut du moteur des cadrans de l'image **Wear OS 4** (cache illisible au
      redémarrage, tous les cadrans à complications) ; **pas reproduit sur Wear OS 5** (moteur 332917000 : Seli et
      Bogolan complets après redémarrage, aucune erreur de cache) **ni sur Wear OS 6** (Seli complet après un
      démarrage à froid ; Bogolan non essayé : adb « offline » sur cet émulateur). Contournement : `scenarios.py cadran`.
- [x] Éditeur : Seli choisi dans les 7 emplacements (l'anneau déclaré en premier)
- [x] Date grégorienne native toujours dessinée ; date centrée ; pastille sur deux lignes à 7 px de la date
- [x] Question Dhou al-hijja, hautes latitudes (Oslo, juin), pastilles du soir et de la nuit vérifiées à l'écran
- [x] 149 tests verts (dont l'année 1448 jour par jour), Lint sans remarque, cadran : validateur PASSED, linter à 0

## Recette sur la vraie montre (Pixel Watch 3, Wear OS 7, 07/12/2026 au soir)
- [x] Appli et cadran installés (1.0.0, versionCode 10000), onboarding fait par Daouda (Niort)
- [x] Captures : Aujourd'hui, 7 jours, Réglages, Qibla, cadran en actif et en veille ; rien de coupé, ligne des dates
      centrée (0,0 et 0,5 px), batterie = niveau réel, complications remplies ; aucune erreur au journal
- [ ] Gestes de Daouda restants (tuile, cadran Google, éditeur, vibration, Qibla en tournant, TalkBack, journée de
      batterie, redémarrage) : liste dans `recette.md`, section 11. Aucun nouveau bug.

## Retours du test interne sur Pixel Watch 3 et Honor (version 1.0.4, 16/12/2026)

Douze points demandés par Daouda, détail des choix dans `decisions.md` (16/12).

- [x] 1. Écran allumé pendant l'accueil, reprise à la même étape
- [x] 2. Coche de validation et « Enregistré » (composant commun)
- [x] 3. Configuration de la montre depuis le téléphone
- [x] 4. Recherche de position : raison de l'échec, ville au choix
- [x] 5. TV et box écartées (écran tactile exigé)
- [x] 6. Cadran ajouté avant l'appli : message et bouton vers la liste des cadrans
- [x] 7. Images de la fiche du cadran (bandeau, sans l'appli)
- [x] 8. Symboles de débogage : aucun à importer (`mep-1.0.md`, section 3)
- [x] 9. Calage sur la mosquée sans date passée, deuxième date facultative avec rappel
- [x] 10. Calibration de la boussole, montre et téléphone
- [x] 11. Audit de la mise en veille (tableaux ci-dessous)
- [x] 12. Téléphone au même niveau que la montre (tableau ci-dessous)
- [x] Essai sur la Pixel Watch 3 (Wear OS 7) et le Honor reliés, version optimisée, 16/12 après-midi : accueil depuis le
  téléphone, position (3 s sur la montre, environ 20 s sur le téléphone), cadran ajouté avant l'appli, réglage et calage
  envoyés du téléphone, mise en veille réelle à 10 s. Aucun plantage. Deux défauts trouvés et corrigés :
  - la montre se rendormait après « Enregistré » et « Ouvert sur le téléphone » (ces messages de Wear Compose effacent
    FLAG_KEEP_SCREEN_ON en se fermant) : l'écran est gardé allumé par la vue, `ScreenOnTest` ;
  - demande de notifications laissée sans réponse (la montre s'endort dessus) : les rappels étaient coupés sans le dire ;
    l'accueil reste sur les rappels et redemande, `NotificationAnswerTest`.
- [ ] Au poignet (Daouda) : bras qui bouge, durée d'une vraie calibration de la boussole, montre et téléphone

### Audit de la mise en veille, montre

Émulateur Wear OS 4, veille réglée à 15 s, chaque écran laissé 20 s sans y toucher. « Limite » : durée sans aucun
toucher après laquelle la montre se rendort quand même.

| Écran | Veille gênante ? | Ce qui a été fait |
|---|---|---|
| Accueil (toutes les étapes), recherche de position | Oui | Reste allumé, limite 10 min ; reprise à la même étape |
| Qibla, calibration et boussole | Oui | Reste allumé, limite 10 min |
| Caler sur ma mosquée : saisie, date, heure, résultat | Oui | Reste allumé, limite 10 min |
| Appli du téléphone (attente de l'installation) | Oui | Reste allumé, limite 10 min ; non essayé (l'appli était déjà sur le téléphone) |
| Lieu, Méthode, Asr, Hautes latitudes, Ajustements, Joumou'a | Oui | Reste allumé, limite 2 min |
| Décalage hégirien, Imsak, Jours spéciaux, Rappels, Langue | Oui | Reste allumé, limite 2 min |
| Question de la veille (Ramadan, Aïd), début de mois | Oui | Reste allumé, limite 2 min |
| À propos, aide du cadran | Oui (on lit) | Reste allumé, limite 2 min |
| Aujourd'hui, 7 jours, calendrier du Ramadan, liste des Réglages | Non, coup d'œil | Veille normale |

### Audit de la mise en veille, téléphone

Émulateur Android 16, même essai, sans montre reliée.

| Écran | Veille gênante ? | Ce qui a été fait |
|---|---|---|
| Configurer Seli pour votre montre | Oui | Reste allumé, limite 10 min |
| Mosquée (une journée, calendrier) | Oui | Reste allumé, limite 10 min |
| Qibla | Oui | Reste allumé, limite 10 min |
| Réglages, Aide | Oui | Reste allumé, limite 2 min |
| Accueil (horaires du jour) | Non, coup d'œil | Veille normale |

### Montre et téléphone, écran par écran

| Écran | Changé sur la montre | Changé sur le téléphone |
|---|---|---|
| Accueil, configuration | Écran allumé, reprise, « Configurer sur le téléphone » | Page « Configurer Seli pour votre montre » |
| Position | Raison de l'échec, ville au choix | Même explication |
| Réglages | Coche, « Enregistré », vibration | « Valider » et « Annuler », « Enregistré », vibration |
| Qibla | ∞ couché, précision en direct, passage automatique | Identique |
| Caler sur ma mosquée | Date au choix, deuxième date facultative, rappel | Identique ; le rappel est envoyé par la montre |
| Rappels | Interrupteur du rappel de la mosquée | Identique |
| Aide du cadran | Cadran ajouté avant l'appli : message et bouton | Sans objet : la liste des cadrans s'ouvre sur la montre |

### Après l'essai de la 1.0.4 par Daouda (16/12 au soir), dans la 1.0.5

- [x] Deuxième date du calage : le pourquoi, et l'année passée ou la prochaine au choix (montre et téléphone). Tests
      verts ; écran de la montre vu sur 5554, celui du téléphone pas encore revu à l'écran.
- [x] 1.0.6 : calibration (consigne, ∞ qui se remplit, chargeur, refaite au retour) et retour à l'accueil après 15 min. Tests
      verts ; écrans de la montre vus sur 5554 (et la consigne sur 5568). Pas encore vus : le message du chargeur sur la vraie
      montre, les écrans du téléphone.

## Bugs connus — règle de Daouda : on ne publie qu'avec cette liste vide
Revue complète du 01/12/2026 (6 experts + Claude) : détail et sources dans `docs/revue-2026-12-01.md`.
Une ligne se coche quand le correctif est fait **avec son test** et que la chaîne complète repasse (tests, Lint,
cadran, essai sur 5554) sans régression. ❓ = attend une décision de Daouda (voir « Questions » plus bas).

Calcul et données
- [x] BC1 — Icha fausse (6 à 24 min, sans « ≈ ») les premières nuits où l'angle redevient atteignable après l'été
      au-delà de ≈ 48° (Paris 18° fin juin, Oslo mi-août) ; parfois trop tôt
- [x] BC2 — Asr incohérent près de la nuit polaire (Tromsø : Asr après le Maghrib en janvier, avant le Chourouq en novembre)
- [x] BC3 — Timeline des surfaces avec des trous près du pôle (créneaux sans horaires supprimés)
- [x] BC4 — Plantage possible si les débuts de mois observés sont tous illisibles (`HijriCalendar`, `starts.last()`)
- [x] BC5 — Fuseau illisible remplacé en silence par celui de la montre (réglages, base de villes) → horaires décalés
- [x] BC6 — Homonymes d'un même pays indiscernables dans la recherche de ville (726 couples, ex. Springfield US)

Rappels, question de la veille, mises à jour des surfaces
- [x] BC7 — « Pas encore annoncé » touché entre le Chourouq et le Maghrib : la question de la veille ne revient plus jamais
- [x] BC8 — Rappel dû mais pas encore livré (fenêtre inexacte, Doze) sauté par un recalcul (ouverture de l'appli…)
- [x] BC9 — Réveils de minuit et des rappels programmés après le widget : une erreur du widget les annule
- [x] BC10 — Échec du rendu du widget ignoré en silence : le widget garde une prière passée
- [x] BC11 — Écran Aujourd'hui dans l'ancien fuseau après un voyage si l'appli est restée ouverte ; position pas relue au retour
- [x] BC12 — Dernière position connue acceptée sans limite d'âge
- [x] BC13 — Calcul des 6 complications et de la tuile sur le fil principal (saccades à l'ouverture)
- [x] BC14 — Notifications refusées : rappels et question de la veille coupés sans rien dire

Écrans et accessibilité
- [x] BC15 — Recherche de ville : le premier résultat est caché en bas de l'écran
- [x] BC16 — Réglages › Méthode : la méthode en cours n'est pas signalée
- [x] BC17 — Contrastes sous 4,5:1 (date hégirienne sur la carte verte ; horaires passés du widget)
- [x] BC18 — TalkBack : boutons « − / + » sans description ; « ≈ » et « › » lus tels quels
- [x] BC19 — Complication courte « Jour spécial » tronquée sur les autres cadrans (« Demain… »)

Cadran
- [x] BC20 — Date, pastille et compte à rebours dessinés plus larges que leur zone : rognés sur Wear OS 6
- [x] BC21 — Anneau : division par zéro si un autre fournisseur envoie min = max ; `AvailableInRetail=true`
- [x] BC22 — Aperçu du cadran : langues mélangées (« Mon 30 Nov » + « Dhohr dans… ») et exemples incohérents

Textes, licences, fiches
- [x] BC23 — Fiches Play FR/EN : la question n'est pas posée « la veille de l'Aïd al-Adha » mais au début de Dhou al-hijja
- [x] BC24 — Licences : GeoNames CC BY 4.0 (attribution, lien, « modifié »), Adhan MIT, police OFL non citées
- [x] BC25 — Typographie française (espaces insécables) et coquilles FR/EN relevées par la relecture

Les 25 premières lignes sont corrigées le 01/12 au soir, chacune avec son test, chaîne complète repassée (189 tests,
Lint 0, cadran PASSED et linter 0, 9 scénarios sur 5554 sans plantage) : détail dans `docs/revue-2026-12-01.md`.

Décisions de Daouda du 01/12 (nuit), corrigées le jour même sur la branche `recette-1.0`, chacune avec son test
- [x] BC26 — Le numéro du jour change au Fajr ; « Ramadan demain » le soir de la veille, « jour 1 » une seule journée
      (`BadgeRuleTest`, `ShortBadgeTest`, scénarios `ramadan-veille-jour1` et `ramadan-nuit-jour1` sur 5554)
- [x] BC27 — 12 h : AM/PM gardé partout ; cadran « 9:00 » + petit AM/PM sous les secondes ; colonnes, tuile, widget
      « 5:53 AM » avec AM/PM plus petit (`TwelveHourTest`, validateur et linter du cadran, captures au pire cas
      « 12:07 PM | 12:34 PM » à Arkhangelsk)
- [x] BC28 — Maroc : comparé au calendrier officiel des Habous (Casablanca, 155 jours de 2022 à 2026) : écart
      confirmé, Chourouq −3, Dhohr +5, Maghrib +5 ajoutés à la méthode (`HabousCasablancaTest`, à 1 min près)
- [x] BC29 — (a) Asr estimé « ≈ » près de la nuit polaire, avec le texte des hautes latitudes (`PrayerCalculatorTest`) ;
      (b) « Pas encore annoncé » après le Chourouq : validé tel quel

Trouvés pendant les essais du 01/12 au soir (recette-1.0)
- [x] BC30 — Tuile coupée en texte agrandi (1,3) : 3e rangée invisible → quatre lignes à partir du prochain moment
      (`TileAfterIshaTest`, captures FR 24 h et EN 12 h)
- [x] BC31 — Voyage en position automatique : rien n'était relu si l'appli était restée sur un autre écran
      qu'Aujourd'hui ; après un vol, la position de la ville de départ (jusqu'à 6 h) était reprise →
      relecture depuis tous les écrans, position fraîche demandée d'abord, 30 min au plus après un changement de
      fuseau (`LocationAfterTravelTest`, essai sur 5554 : demandes fused puis GPS à chaque changement de fuseau)
- [x] BC32 — Après un voyage, sans position fraîche, le lieu d'avant était affiché dans le nouveau fuseau (horaires
      faux) → décision de Daouda : le lieu d'avant garde son fuseau, note « Horaires à l'heure de Paris (UTC+1) » et
      bouton « Actualiser la position » (`ForegroundZoneTest` ; essai sur 5554 : localisation coupée, fuseau de
      Bamako → Paris à l'heure de Paris, note et bouton ; localisation rallumée, bouton → Bamako)
- [x] BC33 — Écran Aujourd'hui ouvert pendant un changement d'heure ou de fuseau : jusqu'à 1 min sur l'ancienne
      heure → recalcul immédiat, **avec son test** (`TodayRefreshTest` : `ACTION_TIME_CHANGED` et
      `ACTION_TIMEZONE_CHANGED`, prochaine prière, heure, compte à rebours et date hégirienne lus à l'écran ; échoue
      si l'on retire le correctif, vérifié le 01/12 ; essai sur 5554 : écran à jour en 3 s)

Décisions du 01/12 (nuit, suite), appliquées : Q11 arrondis prudents (`PrudentRoundingTest` ; Niort et Habous :
Maghrib jamais avant la référence, Fajr jamais après), Q17 widget « Demain » après l'Icha (`WidgetAfterIshaTest`).

Revue du 02/12/2026 (5 relecteurs, tests de propriétés, captures, monkey ; détail dans `docs/revue-2026-12-02.md`)
- [x] BC34 — Fajr faux jusqu'à 1 h le jour où l'angle de l'aube redevient atteignable (hautes latitudes) → recalcul
      précis (`PrayerCalculatorTest`, calcul NOAA indépendant)
- [x] BC35 — Asr à la même minute que le Dhohr (Tromsø, fin novembre) ; horaires dans le désordre la veille du soleil
      de minuit (méthode Turquie) → Asr estimé ≈, journée sans horaires plutôt que dans le désordre (`PrayerCalculatorTest`,
      `InvariantsTest`)
- [x] BC36 — Deux rappels à une minute : le premier jamais rappelé, le second deux fois (`ReminderPlanTest`)
- [x] BC37 — Rappel en double après un ajustement ou une nouvelle position ; rappel d'une prière déjà passée en
      réactivant les rappels (`ReminderPlanTest`)
- [x] BC38 — Soirs de veille : question et rappel de l'Icha au même instant, double vibration → réveils séparés,
      question reposée sans vibrer (revue du code ; pas de test d'intégration)
- [x] BC39 — Pastille « … demain ? » malgré la réponse à la question de la veille (`EveAnswerBadgeTest`)
- [x] BC40 — Cadran en français : compte à rebours arrondi à l'heure supérieure (« Imsak dans 3 h » pour 2 h 50)
      (`CountdownStyleTest`, captures)
- [x] BC41 — AM/PM selon la langue de la montre, 12/24 h différent entre appli et cadran, dates étrangères dans des
      phrases françaises (`TwelveHourTest`)
- [x] BC42 — Coupure 12 h du cadran appliquée à « 72 BPM » d'un autre fournisseur (validateur, capture 5554)
- [x] BC43 — Veille de nuit polaire : « pas d'horaires » toute la journée ; Icha après minuit : liste du jour suivant
      sans repère (`DaySnapshotTest`, `InvariantsTest`)
- [x] BC44 — Position : ville choisie écrasée par une lecture en cours, absence de position notée « vérifiée » 6 h,
      fuseau changé appli ouverte sans relecture, bouton « Actualiser » inerte sans autorisation (`ForegroundZoneTest`)
- [x] BC45 — Complication revenue sur une prière passée au-delà des 36 h sans recalcul (`CountdownStyleTest`)
- [x] BC46 — Robustesse : réglages illisibles = réveils annulés, clé de mois abîmée (plantage), écran système absent,
      recherche de ville sur le fil principal, stockage plein (plantage) (`EveQuestionTest` pour la clé)
- [x] BC47 — Textes : « Imsak » affiché à 0 min, mois abrégé dans l'appli, licences en français dans l'appli anglaise,
      aide du cadran (« Anneau »), durées anglaises, « pas de rappel pour le Chourouq », retard des rappels
      (`RamadanCalendarFajrTest`, `LicencesTest`)
- [x] BC48 — Écrans : « Autres méthodes » invisible, aperçu des méthodes coupé, recherche de position sans issue,
      « ChourouqJoumou'a », 7 jours coupé en texte agrandi, note de voyage qui cachait la prière, page Lieu sans le
      réglage en cours, Qibla (nord non légendé, pas de repère), valeurs de réglage coupées, jargon « heure exacte »
      (captures 5554)
- [x] BC49 — Tuile et widget : en-tête du Ramadan coupé (forme abrégée du 30/11), deux « › », TalkBack (Imsak, Iftar,
      complications), widget 12 h en 8 à 11 sp (`ShortBadgeTest`, `TileAfterIshaTest`)
- [x] BC50 — Fiches Play : méthode chiite non proposée (cahier 4.2), « France 12° », « Wear OS », typographie
- [x] BC51 — Aperçu du grand widget en français pour tous (aperçu anglais ajouté, Wear OS 7 sur 5562)
- [x] BC52 — Captures Play après l'Icha (liste vide) → reprises en pleine journée
- [x] BC53 — Complication courte « Jour spécial » : formes courtes décidées par Daouda le 02/12 (`ShortBadgeTest` ;
      vérifiées sur les cadrans système Classica et Numérique : rien de tronqué)
- [x] BC54 — Complication courte « Date hégirienne » : mois courts (Mouh., Joum. II, Dhul-hij.…) (`ShortBadgeTest`,
      mêmes cadrans)
- [x] BC55 — Au-delà de 60° l'été, date hégirienne, pastille et jeûne basculaient avant un Maghrib d'après minuit
      (`DaySnapshotTest`, Fairbanks, 20 Ramadan 1438)
- [x] BC56 — Double vibration des soirs de veille : test avec l'heure injectée (`EveEveningTest`, échoue sans le
      correctif)
- [x] BC57 — Tuile sur petit écran (192 dp) : 3e rangée coupée → quatre lignes (essai sur l'AVD `Wear_OS_Small_Round`,
      `TileAfterIshaTest`)
- [x] BC58 — Ordre des prières : un réglage ne vide plus jamais la journée (Q8) ; Icha d'Umm al-Qura depuis le Maghrib
      affiché (Q7) (`PrayerCalculatorTest`)
- [x] BC59 — Questions du 02/12 appliquées : « Prière d'après » (Q2), minuscule après « : » (Q4), « Iftar » dans la
      notification (Q5), décalage « sans effet ce mois-ci » (Q9), tuile « Horaires de <ville> » en voyage (Q10),
      « Jour N » avec « Aucun » (Q11), heure exacte proposée en fin d'accueil (Q12) (tests dans `ShortBadgeTest`,
      `EveEveningTest`, `HijriOffsetNoteTest`, `TileAfterIshaTest`, `BadgeRuleTest`, `DoneExactAlarmTest`)

- [x] BC60 — Décisions du 03/12 : « 10 j. » / « 10 d. », « Tassoua » / « Tasu'a », « Mon. » / « Thu. »
      (`ShortBadgeTest`) ; tuile en voyage : « Demain » / la ville restent en titre, « Horaires de <ville> (UTC±x) » en
      dernière ligne (`TileAfterIshaTest`, dont « voyage la veille d'un jour spécial »)
- [x] BC61 — Trouvés à l'essai de BC60 sur emulator-5554 et l'AVD 192 dp : la note de voyage sortait de l'écran sous
      la grille (227 dp), puis sa 2e ligne était coupée sur le petit écran → en voyage, liste en lignes (quatre, trois
      sur petit écran ou texte agrandi), date hégirienne retirée hors Ramadan, note sur deux lignes au plus ; vérifié
      avec « Paris » et « Ouagadougou » (captures `captures-emulateur/2026-12-03/tuile-voyage/`)

- [x] BC62 — Retours de recette du 03/12 (point 1) : la pile de la batterie ne suivait pas le texte → texte aligné
      contre le séparateur, pile à 6 px pour 1, 2 ou 3 chiffres (captures 5 / 80 / 100 %, Wear OS 4 et 6)
- [x] BC63 — Point 2 : aucune icône des pas (le fournisseur `STEP_COUNT` n'en envoie pas, Wear OS 4 et 6) → empreintes
      dessinées par le cadran quand le titre est « Pas » / « Steps » (proposition à valider)
- [x] BC64 — Point 3 : toucher l'heure ouvrait Seli (zone de l'anneau) → zones neutres sur l'heure et la lune,
      batterie vers l'état de la batterie, pastille / compte à rebours / date ramenés à leur zone ; vérifié sur Wear OS
      4 et 6
- [x] BC65 — Point 4 : anneau vu à 3/4 à 22:00 → valeur vérifiée pour chaque réglage (`RingProgressTest`), aucun
      écart ; emplacement renommé « Anneau · progression vers la prière » ; cause probable : une autre jauge choisie
      dans l'anneau
- [x] BC66 — Point 5 : date native longue et décentrée, « Vide » et cadran sans l'appli peu clairs → forme courte
      centrée, grégorien seul pour « Vide », lever du soleil centré avec étiquette et message d'installation, anneau
      masqué sans l'appli
- [x] BC67 — Point 6 : AM/PM trop gros et mal placé, « 8:28AM » collé → 19 px crème atténuée sur le bas des chiffres,
      « 8:28 AM » avec AM plus petit
- [x] BC68 — Point 8 : `scenarios.py cadran` revenait sur le premier exemplaire du cadran → avertit, garde l'actif
- [x] BC69 — Point 9 : pas de commande pour la tuile → `scenarios.py tuile` (et `tuile retirer`) ; ajout à la main
      à vérifier sur la vraie montre (`recette.md`)

- [x] BC70 — Wear OS 6 : cadran posé avant la première ouverture de Seli tout vide (ni prières, ni date hégirienne,
      ni message) → cause : appli jamais lancée non reliée par Wear OS 6 (NO_DATA dans les sept emplacements Seli) ;
      message « Ouvrez ou installez Seli » dessiné hors des emplacements, caché dès qu'une donnée arrive ; vérifié sur
      Wear OS 6 (jamais ouverte, ouverte, réglée, désinstallée après coup, colonne « Vide »)
- [x] BC71 — Avant l'onboarding, le cadran montrait « Régler » dans chaque emplacement (Wear OS 4, et Wear OS 6 une fois
      l'appli ouverte) → l'heure, la date et « Ouvrez Seli pour configurer » seulement
- [x] BC72 — Décor du bas presque collé à la ligne batterie · pas (3 px) et plus loin de l'anneau que la lune en haut
      (15 px contre 10) → 11 px et 10 px, étoile et croissant, Wear OS 4 et 6

Recette de Daouda du 04/12 au soir (détail dans `decisions.md`, 05/12/2026)
- [x] BC73 — Voyage : en position automatique, une relecture sans déplacement copiait le fuseau de la montre dans le
      lieu (Niort à l'heure de Bamako) ; l'étiquette du fuseau tardait → fuseau de la ville la plus proche, décision A
- [x] BC74 — Pas de proposition de mettre à jour la ville après un changement de fuseau → carte « Vous avez changé de
      fuseau horaire » ; localisation coupée, retour après « position introuvable », recherche bornée à 25 s
- [x] BC75 — Prière affichée avant l'heure officielle (arrondi au plus proche) → Dhohr, Asr, Maghrib, Icha à la minute
      supérieure, Fajr et Imsak à l'inférieure ; Maroc : Asr +1 (Habous)
- [x] BC76 — Batterie du cadran figée à 100 % → limite du moteur de Wear OS 4 (éditeur, recul de l'horloge), pas de
      Wear OS 6 ; l'outil de scénarios repose le cadran ; `recette.md` dit comment le rétablir
- [x] BC77 — Ligne des dates décentrée (15 à 23 px) avec la date du système → centrée (0 à 2 px), mois hégirien en
      chiffres
- [x] BC78 — Messages d'avant l'appli petits, sur la ligne du compte à rebours, sans toucher → au centre sous l'heure,
      deux lignes, 23 px ; le toucher ouvre Seli (Play Store si absente)
- [x] BC79 — Complication « Prière d'après » sans nom ni icône du moment → nom en titre, soleil le jour, croissant
      la nuit
- [x] BC80 — « Date hégirienne » courte sans croissant ni mois → croissant, « 5 Safar » quand il tient, mois en titre
- [x] BC81 — « Jour spécial » vide les jours ordinaires → date hégirienne courte (décision C) ; pas de pastille sur
      le cadran Seli
- [x] BC82 — Aperçus de l'éditeur trop longs (« Jours blancs » coupé sur Bogolan) → formes courtes, test de longueur
- [x] BC83 — Écran « 7 jours » sur trois colonnes, noms coupés → deux colonnes
- [x] BC84 — Mois hégirien écrit de deux façons (« Joumada ath-thania » dans l'appli) → forme courte partout
- [x] BC85 — Réglages › Ajustements coupé par « … » (« min » répété, ordre non garanti) → « Fajr −4, Dhohr +5,
      Maghrib +3, Icha +5 », dans l'ordre de la journée, sur autant de lignes qu'il faut

- [x] BC86 — Wear OS 6, colonne de gauche « Vide » : moitié du message « Ouvrez ou installez Seli » visible → l'anneau
      peint le cache (zone ovale de tout l'écran)
- [x] BC87 — Une autre appli posée dans une colonne ouvrait Seli au toucher (zone « toucher_seli » permanente) →
      l'action est dans les branches qui dessinent un message
- [x] BC88 — Cadran sans l'appli : un coucher l'après-midi (« 4:08PM ») étiqueté « Lever du soleil » → « PM »
      l'emporte
- [x] BC89 — Wear OS 4 : la batterie native du cadran reste à 100 % après un passage par l'éditeur (moteur de
      cadrans 332010000, tous les cadrans WFF ; Wear OS 6 juste) → option (b) de Daouda (06/12) : limite gardée,
      notée dans `recette.md` (section 11) et `publication.md` (limite connue)
- [x] BC90 — Wear OS 6 : un emplacement où l'on vient de choisir Seli dans l'éditeur restait « sans donnée » jusqu'à
      l'ouverture de l'appli → Seli demande la donnée à l'activation (`ActivationUpdateTest`)
- [x] BC91 — Cadran : avec une autre appli dans la colonne de droite, elle coupait le message centré (« Open / to
      se » : Seli pas encore réglé ; aussi Seli désinstallée et cadran sans l'appli) → option (1) de Daouda (06/12 au
      soir) : messages à la place de la colonne de gauche, emblème ou lever du soleil à droite, règle 9 de
      `lint_faces` ; planche validée le 07/12
- [x] BC92 — Cadran, Wear OS 4 petit écran (5568) : une fois, la ligne des dates du repli s'est affichée en double
      (ligne complète et date hégirienne seule superposées), jusqu'à la réinstallation du cadran → option (1) de
      Daouda (07/12) : une seule ligne, sans transparence calculée, gardée par la règle 8 de `lint_faces`
- [x] BC93 — Cadran, Wear OS 6 et 7 (émulateur 5566 et Pixel Watch 3, 08/12) : au passage veille ↔ actif, pendant
      environ 0,3 s, un rectangle apparaissait autour de chaque colonne et de la date, et « Ouvrez ou installez Seli »
      ainsi que l'emblème transparaissaient dessous (le « petit carré » vu par Daouda). Cause : les caches et les
      messages qu'ils cachent s'effaçaient ensemble → accord de Daouda (08/12) : fond noir qui ne s'efface jamais sous
      les caches de l'anneau et de la colonne de gauche ; bords et cache de l'emblème qui s'effacent plus vite
      (groupes imbriqués). Mesuré sur 5566 : partout à ±10 % du fond pendant le passage (avant : rectangles à
      +50 % et messages lisibles). Revu sur la Pixel Watch 3 le 08/12 à 19:02 (réveil et entrée en veille filmés) :
      plus de bloc noir ni de message en transparence ; un rectangle très pâle ne se devine qu'en triplant la
      luminosité des images
- [x] BC94 — Appli : toucher le cadran (ou une notification, ou le widget) alors que Seli est déjà ouverte en
      arrière-plan empilait un second écran Aujourd'hui → accord de Daouda (08/12) : `android:launchMode="singleTask"`.
      Vérifié sur 5566 : un seul écran, un seul retour pour sortir. Seli revient là où on l'avait laissée
- [x] BC95 — Appli, Réglages › Rappels et fin de l'accueil : la note sous « Autoriser l'heure exacte » était coupée
      à deux lignes (« …un rappel peut arriver en ret… ») → la note s'écrit sur autant de lignes qu'il faut, texte
      inchangé (08/12). Entière sur 5566 à la taille normale et à 1,24
- [x] BC96 — Tuile : « Dhohr dans 0 min » de 12:43:00 à 12:43:21 (5566), à l'heure exacte, le temps que la montre
      passe au moment suivant → « Dhohr maintenant » (accord de Daouda, 10/12). Vu sur 5554 : « Fajr dans 1 min »,
      « Fajr maintenant », puis « Chourouq dans 1 h 18 » vers 07:17:25. Test dans `TileAfterIshaTest`.
- [x] BC97 — Rappels sur la Pixel Watch 3 (08/12, remarqué par Daouda) : sans l'autorisation « heure exacte »,
      les rappels arrivent en retard et, au-delà de 20 min, Seli les jette. La montre au poignet reste en veille
      profonde presque tout le temps (fenêtres de réveil toutes les ~28 min, aucune de 04:13 à 08:22 la nuit) et
      `setWindow` attend ces fenêtres. Le 08/12 : Fajr 07:19 → réveil vers 08:22, rien ; Dhohr ~12:55 → réveil
      vers 13:20, rien ; Maghrib et Icha montrés et vibrés à 17:26 et 18:39, quand Daouda a allumé l'écran (≈ 10 min
      de retard). Notifications autorisées, « Ne pas déranger » coupé. → accord de Daouda (08/12, « le go pour le point 1 et pour tout le reste ») :
      (1) sans heure exacte, réveils relais `setAndAllowWhileIdle` livrés même en veille profonde (`WakeRelay`,
      dernier relais 10 min avant, limite d'Android d'un réveil toutes les 9 min) ; (2) étape « Rappels à l'heure »
      dans l'accueil, juste après les notifications ; (3) carte « Autoriser l'heure exacte » sur Aujourd'hui.
      Vérifié sur 5566 en veille profonde forcée : Fajr 07:14:00 livré à 07:14:31 (avant : rappel perdu). Étape et
      carte vérifiées sur 5566 (FR, EN) ; un plantage au retour des réglages trouvé et corrigé pendant l'essai
      (navigation pendant la reprise). À revoir sur la Pixel Watch 3 (heure exacte non accordée, puis accordée)

- [x] BC98 — Rappel du Fajr manqué pendant le sommeil (09/12, Daouda) : notification effacée au bout de 30 min, et
      vibration jugée trop discrète → choix de Daouda (09/12) : notification jusqu'à la prière suivante, réglage
      « Vibration forte » (trois impulsions de 0,7 s). Vérifié sur 5554 : Asr 14:58 sur le canal fort, affiché jusqu'au
      Maghrib 17:19 ; vibration d'essai de 2,6 s. Wear OS 4 ignore le motif de l'appli (vibration du système). À
      revoir sur la Pixel Watch 3
- [x] BC100 — Revue TalkBack du cadran Seli (09/12, Daouda) : zones mal placées (cadre vert en haut), pastille
      vide lue (« 1 Rajab 1448 »), « BATTERY_STATUS », motif et lune sélectionnables, prochaine prière lue trois fois,
      date grégorienne jamais lue, compte à rebours lu « 11:28 ». Choix de Daouda (09/12 au soir) appliqués : heure en
      textes (rendu identique, écart max 1/255), une zone d'heure, date et batterie lues, lune et décor muets, pastille
      vide les jours ordinaires, descriptions « Fajr à 07:17, dans 11 h 28 min » (calculées par la montre à la
      minute, sans rechargement chaque seconde). Vu sur 5554 (Wear OS 4, FR) et 5564 (Wear OS 5, EN) : 11 zones,
      toutes justes. Règle 10 du linter. Cartes avant / après : `captures-emulateur/2026-12-09/talkback/`.
      À revoir sur la Pixel Watch 3. Reste : appli, tuile
- [x] BC101 — TalkBack sur la Pixel Watch 3 (09/12 au soir, Daouda) : l'étoile à 6 h lue « Sans libellé » (décor
      sans description mais avec une action au toucher) ; « 7 jours » lu ligne par ligne (« Fajr », « Chourouq », puis
      les heures). Choix de Daouda : étoile muette sans toucher ; une prière = nom + heure. Sur 5554, Wear OS 4 exposait
      aussi des branches inactives après une mise à jour (« 11 h 53 PM », « Ouvrez ou installez Seli » en haut à
      gauche) : zone de l'heure sans aucune branche (heure calculée, `[MINUTE_Z]`, AM / PM par `subText`), messages de
      repli muets, règle 10 du linter étendue (8 défauts sur l'ancien cadran, 0 sur le nouveau). Vu sur 5554 : 10 zones,
      aucune parasite, même après réinstallation de l'appli ; 12 h et 24 h, minutes < 10. Installé sur la montre.
      Ordre de lecture : voir BC102
- [x] BC102 — TalkBack, ordre et cadres du cadran Seli (10/12, Daouda, Pixel Watch 3) : date du jour lue à la fin,
      grand cadre des deux prières qui n'en lisait qu'une, cadre de la batterie sur Fajr et le compte à rebours. Choix
      de Daouda : un seul cadre lit « jeudi 10 décembre, 2 Rajab 1448 » ; « Fajr à 07:21, dans …, puis Chourouq à
      08:35 » ; l'heure reste après les pas ; zone de la batterie sous le compte à rebours. Vu sur 5554 (Wear OS 4) ;
      299 tests, linter à 0 ; installé sur la montre : anneau et dates confirmés par Daouda. Chourouq garde son propre
      cadre, donc lu deux fois : accepté. Reste de la revue TalkBack : appli, tuile
- [x] BC103 — TalkBack, appli et tuile (10/12, revue de tous les écrans) : la prochaine prière en une annonce
      (« Fajr, 07:17, dans 7 h 17 ») ; dans « 7 jours », le jour et sa date hégirienne en une annonce, en titre ;
      une annonce par jour dans le calendrier du Ramadan ; « ≈ » lu « environ » partout ; la nouvelle valeur annoncée
      après « Augmenter » / « Diminuer », comme l'échec de la recherche de position ; Qibla : direction dite une seule
      fois, « Face à la Qibla » annoncé ; tuile bâtie en colonnes, lue dans l'ordre de la journée (avant : Fajr, Asr,
      Chourouq…). Affichage inchangé, vu sur 5554 ; 304 tests, Lint propre ; installé sur la montre. À écouter par Daouda
- [x] BC99 — TalkBack relit l'heure à chaque seconde (09/12, Daouda, Pixel Watch 3, cadran Seli avec secondes).
      Essai sur 5566 (Wear OS 6, TalkBack) : le cadran Seli recharge ses deux complications « Prochaine prière »
      **chaque seconde** (journal `DWF … CanvasComplication loadData`), à cause de l'anneau dynamique précis à la seconde
      (`platformTimeWithSecondsPrecision`) ; le cadran Segment (secondes, sans complication Seli) ne le fait pas. Juste
      après le focus sur l'heure, TalkBack a relancé sa lecture 4 fois à 1 s d'écart, puis s'est tu ; pas de
      répétition continue reproduite (cadran, appli). Sur la montre de Daouda (19:33) : TalkBack relance sa lecture toutes
      les 1,6 s, sans fin, cadran Seli rechargé chaque seconde. Corrigé : valeur de l'anneau arrondie à la minute
      (l'anneau avance toujours seul). 5566 : 42 rechargements en 20 s avant, un par minute après ; montre : 0 en 40 s,
      puis un à la minute (19:43)
- [x] Réglages des rappels plus en évidence (09/12, Daouda) : « Autoriser l'heure exacte » et « Vibration forte » en
      haut de Réglages › Rappels, avant la liste des prières ; « Vibration forte » aussi dans l'étape « Rappels » de
      l'accueil. Tests d'ordre à l'écran (Robolectric) ; installé sur la Pixel Watch 3 à 13:24. Vu sur 5554 : ordre
      bon, mais le détail de « Vibration forte » coupé à deux lignes → détail d'un interrupteur affiché en entier
      (pas encore sur la montre : déconnectée pendant l'installation). Captures : `captures-emulateur/2026-12-09/reglages-rappels/`

Revue avant mise en production du 11/12/2026 (quatre relecteurs : code Wear OS, calculs et calendrier, cadran et règles de
Google Play, interface et textes) : **aucun défaut bloquant dans le code** ; corrigé le jour même.
- [x] BC104 — Qibla : montre portée à l'autre poignet avec l'écran retourné, la flèche montrait l'opposé → cap lu dans le
      sens de l'écran (`QiblaScreenAxesTest` ; vu sur 5554, écran retourné). À revoir sur la Pixel Watch 3
- [x] BC105 — Robustesse : stockage plein (choix d'un lieu, réponse de la veille : plantage), notification refusée par le
      système (suite des rappels interrompue), double toucher sur une réponse (écran noir) (`SettingsStorageFullTest`)
- [x] BC106 — Questions de la veille coupées sur la carte d'Aujourd'hui et dans l'écran des réponses → en entier ; deux
      textes anglais (« One-seventh of the night », soleil qui ne se lève ou ne se couche pas)
- [x] BC107 — Règles de Google Play : icône du cadran (un croissant au lieu du cadran, refusée depuis le 15/07/2026),
      aperçu de la tuile (dessin provisoire), aperçus du cadran (du 01/12), icône complète au démarrage, visuels des deux
      fiches (`play/`) ; signature et construction contrôlée (`tools/publication/`)
- [x] **Heure de la Joumou'a** (demande de Daouda du 11/12, ajoutée à la 1.0) : facultative, « comme le Dhohr » par défaut.
      Réglée, elle remplace le Dhohr du vendredi (cadran, complications, tuile, Aujourd'hui avec l'heure du Dhohr dessous,
      7 jours, rappel) ; rappel possible 15, 30 ou 45 min avant. Proposée à la fin de l'accueil et dans les Réglages.
      Repli seul sur le Dhohr dans une autre ville (plus de 25 km) ou hors de l'intervalle Chourouq – Asr. Relecture :
      rappel en avance perdu quand le réglage changeait le vendredi même, corrigé. Vu sur 5554 ; 332 tests, Lint propre

Tours de relecture avant production (11/12/2026 au soir, demande de Daouda : « reboucler sur tes reviews » ; un relecteur
neuf à chaque tour). Corrigé, avec un test quand c'est possible :
- [x] BC108 — Rappels : une prière qui a sonné au départ d'un voyage sonne aussi à l'arrivée (Istanbul → Paris) ; un réglage
      changé juste après ne la refait pas sonner (écart d'une heure) ; l'imsak ne revient pas après le Fajr ; notifications
      rétablies dans les paramètres : les rappels repartent sans rouvrir Seli ; notification jusqu'à l'Icha en juin en Islande.
      Simulation de 155 000 journées sur le vrai code : aucune perte ni double vibration hors cas rares listés en 1.1
- [x] BC109 — Accueil : double toucher sur « Continuer » = rappels coupés sans le dire (`DoubleTapTest`) ; « C'est prêt »
      marque l'accueil comme fini
- [x] BC110 — Cadran : une heure choisie à gauche prise pour « Seli absente » ; compte à rebours arrondi à l'heure quand Seli
      et la montre n'ont pas la même langue (`CountdownStyleTest`)
- [x] BC111 — Écrans laissés ouverts la nuit (`LeftOpenTest`) ; montre dans une autre langue que le français et l'anglais
      (dates, chiffres, sens de lecture, 12/24 h) ; textes coupés ; recherche de ville (nom exact d'abord, lettres turques)
- [x] BC112 — Calcul : l'Icha toujours avant le Fajr suivant (Kazan) ; Asr estimé près du pôle

Recette finale du 11/12/2026 (soir), faite par Claude sur emulator-5554 (version de publication, Niort, Musulmans de France,
ajustements −4/+5/+3/+5) puis vérifiée sur la Pixel Watch 3 ; captures dans `captures-emulateur/2026-12-11/recette-finale/`
(planche `00-planche.png`) et `captures-montre/2026-12-11/apres-recette/`. Corrigé avec l'accord de Daouda :
- [x] BC113 — Heure du haut de l'appli : relue au retour dans l'appli (gardait l'ancien format 12/24 h jusqu'à la relance)
- [x] BC114 — Carte « Vous avez changé de fuseau horaire » : plus affichée quand la montre a de nouveau l'heure du lieu
      (« Garder Niort » à Bamako puis retour à Paris) (`ZoneChangedTest`)
- [x] BC115 — Tuile du Ramadan : Imsak et Iftar passés atténués comme les prières (`TileAfterIshaTest`)
- [x] BC116 — Réglage d'un ajustement et du décalage hégirien : vrai signe moins « −4 min », comme le résumé (`AdjustSummaryTest`)

Test interne du 12/12/2026 (version 1.0.0 installée depuis Play sur la Pixel Watch 3 de Daouda) ; corrigé en 1.0.1 :
- [x] BC117 — « Autoriser » (heure exacte) ne faisait rien : les Paramètres de la montre plantaient sur l'adresse
      `package:tech.bagaly.seli` (« This isn't a hierarchical URI ») ; la liste « Alarmes et rappels » s'ouvre sans adresse
      (vu sur la montre et sur Wear OS 4) (`ExactAlarmStepTest`)
- [x] BC118 — Accueil : « Position trouvée », la ville et son pays, puis « Continuer » ou « Choisir une autre ville »
      (demande de Daouda) (`LocationFoundTest`)
- [x] BC119 — Qibla : écran « Calibrer la boussole » (un 8 animé, la consigne) à chaque ouverture, comme Mawaqit ;
      précision de la montre en direct, « Boussole calibrée » et boussole ouverte seule à « bonne », « C'est fait »
      pour passer ; retour si la boussole devient imprécise (demande de Daouda) (`QiblaCalibrationTest`)
- [x] BC120 — Qibla : direction qui change d'une pièce à l'autre (montre de Daouda) : champ magnétique perturbé repéré
      (force mesurée à plus de 25 % du champ terrestre attendu), « Champ magnétique perturbé » sous la boussole et
      plus de « Face à la Qibla » tant qu'il dure (`QiblaCalibrationTest`, essai sur Wear OS 4 avec
      `emu sensor set magnetic-field`) ; la précision en direct ne se voit que sur une vraie montre (l'émulateur se
      dit toujours précis)
- [x] BC121 — « Caler sur ma mosquée » (Réglages › Ajustements, décision du 12/12) : saisie des six heures d'adhan
      d'un jour (pré-remplies avec celles de Seli), calcul hors du fil de l'interface, méthode la plus proche,
      Asr, intervalles fixes, ajustements, écart restant et doutes (Chourouq d'une autre ville, iqama, heures fixes),
      « Appliquer » ou « Ajouter le 21 juin » ; intervalles fixes visibles et réglables dans Ajustements
      (`MosqueFitTest`, `MosqueFlowTest`, `SettingsMappingTest` ; vu sur Wear OS 4) ; étude :
      `docs/etude-calage-mosquee.md`
- [x] BC122 — Cadran sans l'appli : « Prières : appli Seli » à la place des prières (repli système), le toucher ouvre
      la fiche Play ; date, date hégirienne, heure, coucher du soleil, batterie et pas restent (vu sur Wear OS 4 et 6)
- [x] BC123 — Calendrier de la mosquée sur la montre : horaires suivis à la date près, au lieu du calendrier (25 km),
      un jour incomplet ou dans le désordre reste calculé, retour au calcul après la dernière date
      (`MosqueTimetableTest`, `SettingsMappingTest`)
- [x] BC124 — Synchronisation montre ↔ téléphone (Wearable Data Layer, Bluetooth) : la montre publie ses réglages,
      reçoit les changements et le calendrier ; sans téléphone, rien ne change (`SettingsCodecTest`, `WatchSyncTest`)
- [x] BC125 — Appli compagnon du téléphone (module `apps/seli/phone`) : accueil (montre reliée, prochaine prière,
      horaires du jour), « Caler sur ma mosquée » (une journée ; calendrier de l'année lu par photo, PDF ou CSV avec
      ML Kit sur le téléphone, vérifié mois par mois), tous les réglages, aide ; chaînes communes identiques à la
      montre (`PhoneStringsTest`, `PhoneScreensTest`, `GuessMonthTest`, `TimetableReaderTest`) ; vu sur émulateur de
      téléphone sans montre ; essai de bout en bout montre ↔ téléphone **à faire** sur la Pixel Watch 3
- [x] BC126 — 1er tour de revue de l'appli compagnon (12/12) : envois confirmés par la montre, capacité gardée en
      release, lecture du calendrier (deux mois, colonne du jour, Icha après minuit, iqama), intervalles du calage,
      codec borné, plantages du téléphone (calendrier vide, Android 8, PDF et photos), confidentialité, API 36,
      interface (onglets, dialogues, contraste, liens) (`PhoneViewModelTest`, `WatchSyncTest`, `TimetableReaderTest`,
      `MosqueFitTest`, `SettingsCodecTest`, `PageReaderDeviceTest`)
- [x] BC127 — 2e tour de revue de l'appli compagnon (12/12) : refus de la montre signalé, envois en file, pages du
      calendrier gardées, CSV d'Excel, dates confirmées par les lignes voisines (erreur de lecture sans décalage ni mois
      fantôme), mois lu deux fois fusionné jour par jour, ajustement illisible ignoré, confidentialité (calendrier)
      (`WatchSyncTest`, `PhoneViewModelTest`, `PagesFileTest`, `TimetableReaderTest`, `MosqueTimetableTest`,
      `SettingsCodecTest`, `PageReaderDeviceTest`)
- [x] BC128 — 3e tour de revue de l'appli compagnon (12/12) : valeur illisible → envoi refusé, résultats des 8 dernières
      demandes publiés, relecture avant délai dépassé, fusion prière par prière, lecteur (photo penchée, dates sur les
      repères indépendants de la méthode, mois voisins, jours de la semaine, année, 24 h, iqamas en bloc, doutes sur la
      suite de l'affiche) (`WatchSyncTest`, `PhoneViewModelTest`, `PagesFileTest`, `TimetableReaderTest`,
      `SettingsCodecTest`, `PageReaderDeviceTest`)
- [x] BC129 — 4e tour de revue de l'appli compagnon (12/12) : demande non confirmée jamais crue faite, état affiché
      recalculé, « non enregistré », pages gardées avec leur lieu, dernière lecture complète par jour, lecteur (dates
      sur les repères seuls, mois quitté à vérifier, jour hégirien écarté, « 1 mars », page haute penchée, imsak ou
      iqama possibles → Fajr à vérifier, notes, année sans l'année) (`PhoneViewModelTest`, `WatchSyncTest`,
      `PagesFileTest`, `TimetableReaderTest`, `PageReaderDeviceTest`)
- [x] BC130 — 5e tour de revue de l'appli compagnon (12/12) : pages écrites en quittant l'appli, 32 résultats publiés,
      délai sans abandon d'une demande en route, lecteur (mois confirmé seulement près du calcul, Asr en double, en-têtes
      sur deux niveaux, Ichraq, chiffre mal lu, perspective, CSV avec secondes et dates ISO) (`ScanViewModelTest`,
      `SyncQueueTest`, `TimetableReaderTest`, `PageReaderDeviceTest`)
- [x] BC131 — 6e tour de revue (12/12) : envoi annulé = échec, pas d'écriture après fermeture, blocs nommés, colonne
      hégirienne jj/mm, colonnes de dates par leur place, note au-dessus des en-têtes, perspective
      (`SyncQueueTest`, `ScanViewModelTest`, `TimetableReaderTest`)
- [x] BC132 — Vraies photos du calendrier ACMDS de Niort (12/12) : pente variable, rang des lignes par l'écart,
      lignes formées sur les heures, mois au-dessus du tableau ; toutes les cases lues justes, aucune à vérifier
      (`RealPostersTest`, outil `PosterDumpTool`)
- [x] BC133 — 7e tour de revue (12/12) : pente sur toute la ligne, mot entre deux lignes, colonnes de dates étroites,
      lignes illisibles alternées, lignes vides d'un tableur, mois à égalité (`TimetableReaderTest`, `RealPostersTest`) ;
      fin des revues sur affiches simulées, la suite sur de vraies photos
- [x] BC134 — Essai de bout en bout sur la Pixel Watch 3 et le téléphone de Daouda (13/12, versions de test) : montre
      reliée, réglages dans les deux sens (ville, Asr), calendrier de janvier lu par photo, envoyé (31 jours identiques)
      puis retiré ; « Autoriser l'heure exacte » ouvre la liste « Alarmes et rappels » (rappel du Fajr à l'heure pile) ;
      ML Kit du téléphone : mêmes mots que l'émulateur, `RealPostersTest` vert avec sa lecture
- [x] BC135 — Revue de design sur les captures du téléphone (texte agrandi, 13/12) : cadres Fichier / Photo de même
      hauteur, puces alignées, note des ajustements avant la liste, sous-titre des rappels répété retiré, point vert au
      lieu de « Synchronisé », attente pendant le chargement des villes (lues une fois) ; Lint de publication du
      téléphone sans erreur (10 erreurs `LocalContext…` d'avant corrigées)
- [x] BC136 — Faire connaître l'appli téléphone (décision du 13/12, A + B + C) : bouton « Appli Seli pour téléphone »
      sur la montre, qui ouvre la fiche Play sur le téléphone, à la fin de l'accueil (juste avant « Terminé »), en bas
      des Réglages et sur « Caler sur ma mosquée » ; montré seulement si l'appli du téléphone manque (capacité
      `seli_phone`) et pas avec un iPhone ; appli installée : « Caler sur ma mosquée » dit où importer le calendrier.
      Paragraphe ajouté aux fiches Play FR et EN. Vu sur 5554 (sans téléphone : « Téléphone injoignable »)
- [x] BC137 — Ville du calendrier importé (décision du 13/12) : affichée avant la lecture (ville réglée par défaut,
      « Changer » pour une autre) et avant l'envoi ; heures vérifiées avec le calcul de cette ville ; autre ville que la
      montre : la montre ne le suit que là-bas, c'est dit ; la carte « Sur la montre » dit « Pour Poitiers ».
      Essayé sur le téléphone de Daouda (13/12) : calendrier de Niort lu, confirmé avant de changer de ville, envoyé ;
      la montre (Poitiers) garde son calcul. Corrigé : mise en garde affichée deux fois après l'envoi
- [x] BC138 — Qibla sur le téléphone (décision du 13/12) : onglet « Qibla » (boussole de la montre sur grand écran,
      ville de la montre, carte de calibration, téléphone à plat), écran allumé pendant ce temps ; règles du champ
      perturbé et du lissage passées dans `core` (communes aux deux). Vu sur le téléphone de Daouda (13/12) ; corrigé :
      « Face à la Qibla » affiché avec une précision « peu fiable », onglet « Ma mosquée » sur deux lignes (→ « Mosquée »)
- [x] BC139 — Attente de la position (question de Daouda du 14/12) : liste des 31 793 villes chargée près de 4 fois
      plus vite (expressions régulières compilées une fois ; 1,4 s → 0,4 s sur l'émulateur Wear OS 4) et en avance (dès
      l'accueil, le choix d'une ville et pendant la recherche) ; écran allumé pendant « Recherche de la position… »
      seulement (vérifié sur 5554 : indicateur posé pendant la recherche, retiré après) ; sur le téléphone, même chose
      pendant « Position du téléphone », et recherche de ville hors du fil principal
- [x] BC140 — Saccades (question de Daouda du 14/12) : dues à la version de débogage. Mesures sur la Pixel Watch 3,
      défilement de l'écran du jour (`dumpsys gfxinfo`) : débogage 15 à 18 % d'images en retard (p90 ~100 ms,
      ouverture à froid 5,9 s) ; version optimisée (R8, non débogable) juste installée 0,6 à 5 % (ouverture 0,45 s) ;
      compilée comme par Play (`cmd package compile -m speed-profile -f`) 0,2 à 0,8 % (p99 ~20 ms) ; Réglages 0,6 %.
      Rien de lourd trouvé dans le code des écrans. Nouvelle version « mesure » (`assembleMesure`, appli montre et
      téléphone) : optimisée comme la production, signée avec la clé de débogage, s'installe par-dessus la version de
      débogage ; jamais sur Play. Installée sur la montre de Daouda (remise à zéro) le 14/12
- [ ] Fluidité vérifiée sur la version du test interne Play (montre et téléphone) : défilements, retours, démarrage.
      Les essais courants restent en version de débogage, où les saccades sont normales (BC140)
- [x] Essai réel du 14/12 : écran gardé allumé pendant « Recherche de la position… » sur la montre (position trouvée
      en 1 s) et sur le téléphone (15 s), relâché après ; recherche de ville du téléphone instantanée
- [x] BC144 — Calendrier du Ramadan et calage sur un calendrier importé (décisions du 14/12) : onglet « Calendrier »,
      textes « de l'année ou du Ramadan » ; bloc « Les autres jours » à l'envoi (calcul le plus proche, Ramadan écarté,
      juin et décembre demandés, imsak de l'affiche) ; `TimetableFit` et imsak du lecteur testés (calendrier réel de
      l'ACMDS de Niort : janvier seul retrouve France 12° et l'année à 2 min près à 95 %)
- [x] Essai réel du 15/12 (Pixel Watch 3 + Honor) : janvier 2027 importé (CSV) → « Les autres jours » (Personnalisée
      12,5° / 13°, Dhohr +5, Maghrib +3, 2 min au plus, « ajoutez aussi juin »), envoyé : la montre a les 31 jours et le
      calcul ; « Retirer de la montre » ; calendrier du Ramadan seul (8 février – 9 mars) → note du Ramadan, « juin et
      décembre », « Reprendre l'imsak de l'affiche » (15 min), envoyé : montre à 15 min et calendrier reçu
- [ ] Cases décochées à l'envoi ; une vraie affiche du Ramadan si Daouda en a une photo
- [x] BC143 — « Caler sur ma mosquée » sans l'appli du téléphone : une phrase sans bouton sur l'import du calendrier de
      l'année, qui renvoie à Réglages, « Appli du téléphone » (décision du 14/12) ; `PhoneAppRule.Place.MOSQUE`, testé
- [x] Vérifié sur la Pixel Watch 3 reliée au Honor (15/12) : la phrase de BC143 sans l'appli du téléphone, puis la
      phrase « Importez-le avec l'appli Seli de votre téléphone » une fois l'appli installée
- [x] BC145 — Téléphone, « Une journée » : après un calage envoyé depuis le calendrier, la page gardait les anciens
      horaires sous « Pré-rempli avec les horaires de Seli » (essai réel du 15/12) ; un envoi les aurait remis. Le
      pré-remplissage suit désormais le calcul tant que rien n'a été recopié (`MosqueDayViewModelTest`) ; vérifié sur le
      Honor (Asr changé dans Réglages → 15:33 dans « Une journée »)
- [x] BC146 — Montre, « Aussi sur votre téléphone » : « le calendrier de l'année ou du Ramadan » (oubli de BC144)
- [x] BC142 — Téléphone : pendant « Utiliser la position du téléphone », une roue seule, muette pour TalkBack, pendant
      15 s (essai réel du 14/12) → « Recherche de la position… » à côté de la roue, annoncé ; vérifié sur le Honor
- [ ] À essayer par Daouda : calibration (le 8) et direction de la Qibla sur son téléphone, comparée à la montre
- [ ] À essayer sur la montre et le téléphone de Daouda : BC136 (ouverture de la fiche Play sur le téléphone, bouton
      qui disparaît une fois l'appli installée) et BC137
- [ ] Rendu des cadres Fichier / Photo à revoir sur le téléphone de Daouda (l'émulateur sans montre ne montre pas cet
      écran)
- [ ] ❓ D'autres vraies photos d'affiches (autres mosquées, autres pays, affiches anglaises en deux blocs, colonne
      Ramadan), idéalement les fichiers originaux du téléphone (Daouda)
- [ ] ❓ Nuit polaire avec un calendrier de mosquée : suivre la mosquée les jours où le calcul ne donne rien ? (Daouda)
- [x] Essais sur émulateur du 14/12 (5554, Wear OS 4) : 22 scénarios de dates (appli et cadran), tuile, rappels à
      l'heure (Maghrib, Icha en Doze profond) et Joumou'a 30 min avant, questions de la veille (Ramadan, Aïd, Dhou
      al-hijja) puis corrigées dans Réglages, notifications refusées puis réautorisées, voyage (Bamako par la position,
      Paris choisie depuis le fuseau de Bamako), Oslo en juin (≈), 12 h, texte agrandi, anglais, calage sur la montre,
      complications sur un autre cadran, À propos : conformes
- [ ] ❓ Joumou'a d'été : une heure de mosquée réglée en hiver (13:01) reste acceptée en mai alors que le Dhohr est à
      13:47 (heure d'été) ; Seli ne vérifie que « entre le Chourouq et l'Asr ». Garder, ou repasser au Dhohr quand
      l'heure réglée tombe avant ? (Daouda)
- [ ] Attente après le choix de l'heure de la Joumou'a (montre) : pas reproduite sur Wear OS 4 (écran suivant en moins de
      0,1 s après ✓) ; à préciser par Daouda

**Liste vide le 05/12/2026 : plus aucun bug connu ni ❓.** Le 05/12 au soir : BC86 à BC88 corrigés. Le 06/12 : BC89
réglé (limite gardée), BC90 corrigé. **Liste de nouveau vide le 07/12/2026** : BC91 validé sur la planche, BC92
corrigé. Le 08/12 (essais sur la Pixel Watch 3 et sur 5566) : BC93 à BC96 en question ; BC93 à BC95 corrigés le
08/12 au soir (BC93 revu sur la montre) ; BC96 attend la formulation de Daouda ; BC97 (rappels en retard ou
perdus sur la montre sans l'heure exacte) corrigé le 08/12 au soir, à revoir sur la montre.

## V1.1 — nouveautés et améliorations (pas codées en V1)

Codé le 17/12/2026 sur la branche locale `nouveautes-1.1` (non poussée, non publiée), tests verts, essayé sur émulateur :
- [x] Rappel avant la prière, iqama par prière : montre et téléphone, désactivés par défaut (adhan retiré le 17/12)
- [x] Second cadran « Seli Anneau 24 h » (`faces/seli24`, nom et identifiant provisoires)
- [x] Fiche Play de l'appli réécrite (`publication.md`, 4) et message aux testeurs (`consignes-testeurs.md`)
- [x] Essais sur la Pixel Watch 3 et le téléphone (`recette.md`, 13), 20/12 ; reste la montre verrouillée
- [x] Cadran : pas, batterie et date agrandis (retours du 19/12), aperçus du sélecteur refaits
- [x] Version 1.1.0 (montre 101001, téléphone 101000, cadran 10100), bundles construits le 20/12 pour le test interne
- [x] **Chantier 1 (23/12) : version de production 1.1.2** : sans journal de la boussole, textes « gratuite », fiches FR et EN,
      veille et petite police vérifiées sur émulateur (`captures-emulateur/2026-12-23/veille-et-petite-police/`)
- [ ] Prochaine livraison unique (décision du 24/12 : pas de 1.1.2 seule) : tout réunir une fois validé, nouveau numéro de version,
      test interne, essai de Daouda, puis production (Daouda)
- [x] **Chantier 2 (23/12) : arabe, turc, ourdou** (branche `langues-ar-tr-ur`) : montre, téléphone, tuile, complications, cadran,
      réglage des chiffres, lecture de droite à gauche, fiches Play, un dossier de relecture par langue (`docs/langues/<langue>/`)
- [x] Pages web de relecture (24/12) : une par langue, réponses par WhatsApp ou copie (`tools/seli/relecture_web.py`), privées
      jusqu'au partage par Daouda : [arabe](https://claude.ai/artifact/WCcRrV2ad6t4Mo7RrjzQDC),
      [turc](https://claude.ai/artifact/6wo3qBu7fA2osmpEAp5wTF), [ourdou](https://claude.ai/artifact/Rqm2AUyrKLc6fLPTkMA4Ke)
- [ ] Arabe, turc, ourdou : relecture par une personne de chaque langue, puis corrections (`docs/langues/questions-<langue>.md`)
- [ ] Arabe, turc, ourdou : une séance d'une heure sur la Pixel Watch 3 (Daouda)
- [x] **Chantier 3 (23/12) : cadrans payants Aiguilles et Galet** (branche `cadrans-payants`), construits et essayés sur émulateur :
      planches, mesures, fiches Play en brouillon, comptes rendus (`docs/cadrans-payants/<cadran>/`)
- [x] Suite du chantier 3 (24/12) : complications de Seli pour les cadrans payants, Galet refait selon la planche, Aiguilles « IFTAR » et mois court
- [ ] Suite du chantier 3 : accord de Daouda sur le compte rendu ; nouveaux textes de Galet (lune, niveaux d'affichage) relus en arabe, turc et ourdou
- [ ] Aiguilles et Galet : accord de Daouda (paquets définitifs, questions des comptes rendus)
- [ ] Aiguilles et Galet : refaire les captures des fiches et des planches, avant toute fiche Play
- [ ] Aiguilles et Galet : séance courte sur la Pixel Watch 3 (Daouda) ; textes arabes, turcs et ourdous relus
- [x] Cadrans externes (24/12, branche `cadrans-externes`) : contrat `docs/contrat-cadrans.md` et ses tests, liste unique de nos cadrans,
      aide qui nomme le bon cadran, APK de test (`docs/compte-rendu-cadrans-externes.md`)
- [x] Cadrans externes : les 13 prototypes essayés avec Seli sur Wear OS 5 (24/12)
- [x] Cadrans externes : les 15 identifiants de `OurFace` sont définitifs (Daouda, 25/12). Règle du Ramadan réglée le 25/12 : « Maghrib (Iftar) »
- [x] Nos quatre cadrans : un `weight` par police (25/12), contre le mélange de polices entre cadrans (Wear OS 6)
- [x] **Seli 1.2.0 (25/12)** : écran « Cadrans » sur la montre et le téléphone (lien Google Play seulement), `FacePrayerService` et
      `FaceLineService` au contrat, « Maghrib (Iftar) » sur nos cadrans ; tests : 374 + 267 + 64, 0 échec
- [x] Aiguilles et Galet essayés en français, anglais, turc, arabe et ourdou (émulateurs Wear OS 4, 5 et 7, 25/12)
- [x] Un soir de Ramadan simulé sur Wear OS 4 (20/02/2027, 17 h 36) : cadran Seli 1.2.0 juste ; Aiguilles écrit « Maghrib (Iftar) »
      en français et en arabe, sans déborder
- [x] Les 13 cadrans réalistes et Galet avec Seli 1.2.0, Ramadan simulé sur Wear OS 5 (25/12), en français : « Maghrib (Iftar) » juste sur
      les 14 ; ligne « Iqama et iftar » juste sur les six à aiguilles (iftar, puis « Iqama dans … », puis l'iqama du Maghrib) et sur Galet
- [x] Les 30 paquets des 15 cadrans payants relus : mêmes identifiants que `OurFace`, bons codes, aucune permission, services de Seli existants
- [x] Ces 30 paquets signés (26/12), recontrôlés : une seule empreinte, celle des cadrans déjà en vente ; prompt final des cadrans relu
- [ ] Aiguilles et Galet : fusion de la branche de transfert dans `cadrans-montres`, puis les retirer d'ici
- [x] Message pour l'appli Claude (test interne) : `python3 tools/publication/prompt_appli_claude.py`
- [x] Bundles 1.2.0 signés le 25/12 avec la clé d'envoi de Seli (accord de Daouda) : montre 102001, téléphone 102000, cadran 10200
- [ ] 1.2.0 en test interne (Daouda, avec l'appli Claude)
- [ ] Avant l'envoi du second cadran : identifiant définitif, fiche Play, ajout à `tools/publication/construire.py`

Reste :
- Préréglages de mosquée ; méthode Jafari
- Option « Sobh » pour le nom de la prière de l'aube ; noms d'usage par pays (Korité, Tabaski, noms bambara)
- Ajustements : afficher l'heure obtenue sous chaque valeur ; aperçu de l'Asr du jour dans le choix de l'école
- Calendrier du Ramadan ouvert sur le jour en cours, note de l'imsak en tête
- Réglages regroupés en sections ; « Hautes latitudes » masqué sous 45°
- Widget Wear OS 7 à remettre (publication.md, 5 bis), validé sur une Galaxy Watch sous Wear OS 7
- Widget : lecture TalkBack du repère « › » (Remote Compose, alpha) ; tuile et texte agrandi vus en Ramadan
- Jours spéciaux, proposition du 11/12 (à confirmer avec le calendrier de la mosquée de Daouda) : début de Rajab et
  de Dhou al-qi'da (mois sacrés) au niveau « tous », couleur neutre, aucune mention de jeûne ; libellé à valider.
  Premier vendredi de Rajab écarté : pas d'accord général (règle du 29/11)
- Gestes d'une main (Wear OS 7), proposition du 11/12 (à confirmer) : double pincement pour faire défiler Aujourd'hui
- Onboarding : points de progression ; écran final qui présente la tuile et le cadran
- Confirmation après une réponse depuis la notification ; question de la veille au-dessus de la prochaine prière
- Qibla : flèche masquée avant la 1re mesure, conseil de calibration seulement si la boussole est imprécise
- Cadran : zones tactiles ≥ 48 px, `GOAL_PROGRESS` pour l'anneau,
  règle « dessin plus large que la zone » dans `lint_faces.py`, « Régler » dans un seul emplacement avant l'onboarding
- Précision de l'Asr : jusqu'à 1 min trop tôt en automne (Paris 59 s, Bamako 37 s), 2 à 5 min en hiver au-delà de 55°
  (Oslo, Reykjavik) → calcul par `SolarPosition`
- Fuseau du Maroc sur une montre non mise à jour (UTC+0 depuis le 20/09/2026), revue du 11/12
- Localisation rallumée après « Localisation désactivée » : relancer la recherche toute seule (revue du 11/12)
- targetSdk 36 avant fin août 2027 (exigence Play Wear OS probable, à confirmer)
- Rappels, cas rares vus en simulation le 11/12 : montre éteinte sur plusieurs prières (une prière passée depuis moins de
  20 min n'est rattrapée que si c'est elle qui était programmée), question de la veille reposée si l'on change l'heure de
  l'Icha ou du Chourouq avant d'avoir répondu ; un seul rappel traité à la fois (`Mutex`)
- Compte à rebours du cadran : « 15 m » écrit par Wear OS (format court du système), « 15 min » serait plus clair
- Double toucher pendant les animations ; anneau « Prochaine prière » à la minute au lieu de la seconde
- Revue du 02/12 : « Prochaine prière » dans l'emplacement du compte à rebours coupée ; zones tactiles du cadran qui se chevauchent
  (10 px) ; interrupteurs sans explication, texte des hautes latitudes trop long, licences derrière un bouton,
  « Principaux » à expliquer, heure obtenue sous l'imsak ; repère du prochain moment identique partout ; petit widget
  sans compte à rebours ; état polaire plus visible ; « +1 d » en anglais ; canal de notification coupé non signalé

## Questions de la revue du 01/12 — réponses
Tranchées par Daouda le 01/12 (nuit) : 1 (après l'Icha, tuile et Aujourd'hui passent à demain, titre « Demain »),
2 (question de la veille après l'Icha), 5 (6 jours de Chawwal au niveau « tous »), 9 et 13 (« Makkah », « Battle of
Badr »), 14 (BC29). Détail dans `docs/decisions.md`.

Tranchées par Daouda le 01/12 (nuit, suite) : 3, 4, 6, 7, 8, 10 (propositions de Claude validées telles quelles) ;
11 (arrondis prudents : Maghrib à la minute supérieure, Fajr à la minute inférieure) ; 12 (compte Play créé avant
2023, règle des 12 testeurs à vérifier dans la Console) ; 15 (BC32) ; 16, 18, 19 (validés) ; 17 (widget « Demain »).
Plus aucune question ouverte.

## Questions de la revue du 02/12 — réponses
Toutes tranchées par Daouda le 02/12 (voir `decisions.md`) et appliquées le 03/12.

Questions du 03/12 : tranchées par Daouda le 03/12 (voir `decisions.md`) et appliquées le jour même.

Nouvelle question (03/12, soir) :
1. Cadran système **Utilita**, au-delà du titre tronqué (accepté) : la veille d'un jour spécial, « Demain » + un nom
   de 6 ou 7 lettres perd aussi sa **dernière lettre**, coupée net par le bord de l'emplacement (sans « … ») :
   « DE… RAMADA », « DE… TASSOU. », « DE… MAWLID » (le D à moitié), et toute l'année « JOUR BLANC » (le C à moitié),
   « NO… AN 144(9) », « CH… 6 JOUR(S) ». « 10 J. », « J-2 TASSOUA », « TASSOUA », « DE… ARAFAT », « DE… AN 1449 »
   tiennent. Captures : `captures-emulateur/2026-12-03/cadrans-systeme-0312/` et `cadrans-systeme/`. Classica et
   Numérique : tout tient. Accepter (limite d'Utilita, comme le titre), ou raccourcir ces textes (formes à choisir
   par Daouda) ?

Questions du 04/12 (retours de recette du 03/12) : 2 à 5 tranchées par Daouda le 04/12 (voir `decisions.md`) et
appliquées le jour même.

Questions du 04/12 (soir) : 6 et 7 tranchées par Daouda le 04/12 au soir (voir `decisions.md`) et appliquées le
jour même.

6. **Message « aucune donnée »** : sur Wear OS 6, le cadran ne distingue pas « appli jamais ouverte » de « appli
   désinstallée après coup » (les deux arrivent « sans source ») ; texte choisi pour couvrir les deux : « Ouvrez ou
   installez Seli » / « Open or install Seli ». Le garder ?
7. **Cadran posé avant l'installation de l'appli** (`scenarios.py appli-apres-cadran`) : le système garde les replis
   choisis à la pose du cadran ; même une fois Seli installé, le cadran dit « Installez l'appli Seli pour les horaires
   de prière » jusqu'à ce qu'on remette les éléments Seli (la carte « Ajoutez Seli à votre cadran » de l'appli
   l'explique). Garder ce texte validé, ou passer à « Ouvrez ou installez l'appli Seli pour les horaires de prière » ?

## Questions de la recette du 04/12 au soir — réponses
Tranchées par Daouda le 05/12 au soir (détail dans `decisions.md`) et appliquées le jour même : 1 (Asr à 0), 2 (carte
dans les deux modes, plus de relecture automatique), 3 (mois hégirien en lettres, ligne centrée), 4 (toucher limité
aux messages, colonnes libres), 5 et 6 (gardés), 7 (point 3 corrigé : BC86).

Batterie native figée par l'éditeur sur Wear OS 4 (BC89) : option (b) choisie le 06/12, limite gardée. Question 4 :
message « Ouvrez ou installez Seli » sans toucher, accepté le 06/12.

BC91 (message coupé par une autre appli dans la colonne de droite) : option (1) retenue le 06/12 au soir, planche
validée le 07/12 (`captures-emulateur/2026-12-06/bc91-planche/planche-bc91.png`). BC92 (ligne des dates en double) :
option (1) le 07/12, une seule ligne. Cas rare (anneau et colonne de gauche sur « Vide ») : limite acceptée.
« Sunrise 1:50 AM » de la planche : position par défaut de l'émulateur (Mountain View), pas le cadran. Détail dans
`decisions.md` (07/12).

## Reste à faire avant publication — ordre proposé
1. **Recette de Daouda** sur emulator-5554 avec `docs/recette.md` (une soirée), puis corrections.
2. ~~**Widget (J5)**~~ : fait le 01/12 (Wear OS 7 sur 5564) ; revu le 01/12 au soir sur le Wear OS 7 partagé
   (emulator-5562) : petit et grand, FR 24 h et EN 12 h ; relance après échec testée (`WidgetRetryTest`).
3. **Construction de la version de publication** (Daouda) : clé d'envoi propre à Seli, hors du dépôt, jamais
   `~/migo-keys/` ; signature d'application par Play ; bundles de l'appli et du cadran ; vérifications refaites
   (cadran sans `.dex`, manifeste sans INTERNET ni USE_EXACT_ALARM).
4. **Captures du Store** (Claude, sur l'émulateur) : rondes 1:1, en français et en anglais : cadran normal, Ramadan,
   veille d'un jour spécial, tuile, complication sur un autre cadran, écrans Aujourd'hui, Qibla, question de la veille.
5. **Fiches Play FR/EN** : valider les propositions de `docs/publication.md`, sécurité des données (aucune donnée),
   classification, catégorie, URL de confidentialité.
6. **Test interne** avec des proches équipés (Galaxy Watch 4+, Pixel Watch), au moins une semaine ; vérifier aussi
   sur une vraie montre que le cadran garde ses complications après un redémarrage.
7. **Production** (Daouda), au plus tard mi-janvier (cahier 18).
Les étapes 3 à 5 peuvent avancer en parallèle de l'étape 2.
