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

## Reste à faire avant publication — ordre proposé
1. **Recette de Daouda** sur emulator-5554 avec `docs/recette.md` (une soirée), puis corrections.
2. ~~**Widget (J5)**~~ : fait le 01/12 (Wear OS 7 sur 5564), à valider par Daouda.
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
