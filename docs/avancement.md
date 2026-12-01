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
- [ ] Validation du widget pendant le test interne : une Pixel Watch montre la tuile (pas de widgets de hauteur
      partielle) ; l'affichage du widget ne se voit que sur une Galaxy Watch sous Wear OS 7

## Revues par experts (30/11/2026)
- [x] Wear OS, pratique musulmane, interface, conformité Play, QA des calculs : corrections faites
  (voir decisions.md, 30/11 nuit) — 135 tests verts, Lint sans remarque
- [x] 6 points à décider par Daouda (decisions.md) : tous tranchés le 30/11

## Avant publication (Daouda)
- [ ] Recette fonctionnelle complète
- [ ] Test interne Play avec des proches équipés
- [x] Page de confidentialité Seli publiée : https://danosbi.github.io/apps-privacy/seli/ (30/11/2026)
- [ ] Fiches FR/EN (propositions dans publication.md, à valider ; longueurs contrôlées par
      `tools/seli/check_play_listing.py`) et captures du Store
- [x] Prix : appli 1,99 € (référence Europe), cadran gratuit (01/12) ; [ ] prix locaux Afrique de l'Ouest et
      Maghreb à saisir par Daouda dans la Play Console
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
- [ ] BC32 ❓ — Après un voyage, **sans** position fraîche (GPS lent, téléphone loin) : l'appli garde le lieu d'avant
      et, selon le cahier (5 : « fuseau = fuseau de la montre »), l'affiche dans le nouveau fuseau, donc des horaires
      faux jusqu'à la prochaine position. Proposition : tant que la position n'est pas relue, garder le fuseau du
      lieu d'avant et afficher la note déjà existante « Horaires à l'heure de Paris (UTC+1) » (aucun texte nouveau).

## V1.1 — nouveautés et améliorations (pas codées en V1)
- Rappel X min avant la prière ; préréglages de mosquée ; langue arabe ; adhan (son) ; méthode Jafari
- Option « Sobh » pour le nom de la prière de l'aube ; noms d'usage par pays (Korité, Tabaski, noms bambara)
- Ajustements : afficher l'heure obtenue sous chaque valeur ; aperçu de l'Asr du jour dans le choix de l'école
- Calendrier du Ramadan ouvert sur le jour en cours, note de l'imsak en tête
- Réglages regroupés en sections ; « Hautes latitudes » masqué sous 45°
- Widget : lecture TalkBack du repère « › » (Remote Compose, alpha) ; tuile et texte agrandi vus en Ramadan
- Onboarding : points de progression ; écran final qui présente la tuile et le cadran
- Confirmation après une réponse depuis la notification ; question de la veille au-dessus de la prochaine prière
- Qibla : flèche masquée avant la 1re mesure, conseil de calibration seulement si la boussole est imprécise
- Cadran : zones tactiles ≥ 48 px, décor au-dessus des indicateurs Wear OS 6, `GOAL_PROGRESS` pour l'anneau,
  règle « dessin plus large que la zone » dans `lint_faces.py`, « Régler » dans un seul emplacement avant l'onboarding
- Précision de l'Asr en hiver au-delà de 55° (Oslo 2 min, Reykjavik 5 min)
- targetSdk 36 avant fin août 2027 (exigence Play Wear OS probable, à confirmer)
- Double toucher pendant les animations ; anneau « Prochaine prière » à la minute au lieu de la seconde

## Questions de la revue du 01/12 — réponses
Tranchées par Daouda le 01/12 (nuit) : 1 (après l'Icha, tuile et Aujourd'hui passent à demain, titre « Demain »),
2 (question de la veille après l'Icha), 5 (6 jours de Chawwal au niveau « tous »), 9 et 13 (« Makkah », « Battle of
Badr »), 14 (BC29). Détail dans `docs/decisions.md`.

Propositions de Claude pour les autres (à valider) :
3. Ordre des réponses de la veille : **garder** « Pas encore annoncé » en dernier (ordre du 30/11) ; posée après
   l'Icha, la question tombe plus souvent après l'annonce.
4. Saut du Fajr en 18° à Paris le 11-12 juin (≈ 2 h 45) : **garder en V1** (l'heure est marquée ≈ et le texte des
   hautes latitudes s'affiche ; les méthodes françaises par défaut, 12° et 15°, ne sont pas concernées) ; transition
   progressive en V1.1.
6. Mawlid : **garder** le 12 Rabi' al-awwal, événement de jour, niveau « tous », libellé du cahier ; noms d'usage
   (Gamou, Maouloud) avec les noms par pays de la V1.1.
7. Ajustement ±30 min : **suffisant en V1** : Seli donne le début de l'heure de la prière, pas l'heure de la prière
   en commun de la mosquée ; les préréglages de mosquée de la V1.1 répondront au Dhohr tardif du Sahel.
8. Texte du jeûne en haute latitude : **valider tel quel** (il est déjà dans l'appli et le glossaire).
10. Cadran sans l'appli : **pas de texte** « Prières : appli Seli » sur le cadran (la fiche Play le dit) ; langue :
    le cadran suit la langue de la montre, l'anglais n'est que le repli des autres langues : **garder**.
11. Arrondi du Maghrib : passer à la **minute supérieure** (l'iftar jamais avant le coucher, comme beaucoup de
    calendriers de mosquée) ; à confirmer par Daouda, non codé.
12. Play Console : **corrigé par Daouda** : le compte « DAOUDA BENGALY » a été créé avant 2023 (CLAUDE.md de
    cadrans-montres), la règle des 12 testeurs × 14 jours ne devrait pas s'appliquer ; Daouda vérifie dans la
    Console. Adresse publique : adresse professionnelle ou de domiciliation dans le profil vendeur. Guinée et
    Mauritanie : retirées des pays du cadran (`publication.md` 3).

Nouvelles questions (essais du 01/12 au soir) :
15. BC32 ci-dessus (voyage sans position fraîche).
16. BC26 : de minuit au Fajr du 1er jour, la pastille dit « Ramadan » sans numéro (« demain » serait faux après
    minuit) : d'accord ?
17. Q3 sur le widget Wear OS 7 aussi (après l'Icha, les horaires de demain) ? Il garde la journée en cours (heures
    passées atténuées), puisque la décision citait la tuile et Aujourd'hui.
18. BC28 : le calendrier des Habous avance aussi le Chourouq de 3 min (écart constant sur 155 jours) : ajouté avec
    le +5 ; d'accord ? Note : le Maroc est à GMT toute l'année depuis le 20/09/2026 (décret 2.26.530) ; une montre
    dont la base des fuseaux est plus ancienne afficherait l'heure du Maroc décalée d'une heure (réglage système,
    pas Seli).
19. BC30 : en texte agrandi, la tuile montre quatre moments (le prochain et les suivants) au lieu de six : d'accord ?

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
