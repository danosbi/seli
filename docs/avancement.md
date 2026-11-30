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
- [ ] Compte rendu J4 → recette de Daouda

> **Compte rendu J4 (30/11/2026)** — 127 tests verts (122 `core`, 5 réglages), Lint sans remarque. Essais
> émulateur Wear OS 4 : rappel du Dhohr à 12:40:02, rappel de l'Asr en veille profonde (Doze) à 14:37:02,
> alarme inexacte sans autorisation (fenêtre 10 min) ; question de la veille au Maghrib du 6 février 2027,
> « Oui, demain » → Ramadan dès le 7 ; question de l'Aïd le 7 mars, « Non, après-demain » → 30 Ramadan le 8,
> Aïd al-Fitr le 9.

## J5 — Widget
- [x] Widget Wear OS 7 : non testable (émulateur Wear OS 7 qui plante, 30/11) → **reporté en V1.1**
- [ ] Compte rendu J5 → accord de Daouda

## Revues par experts (30/11/2026)
- [x] Wear OS, pratique musulmane, interface, conformité Play, QA des calculs : corrections faites
  (voir decisions.md, 30/11 nuit) — 135 tests verts, Lint sans remarque
- [ ] 6 points à décider par Daouda (decisions.md)

## Avant publication (Daouda)
- [ ] Recette fonctionnelle complète
- [ ] Test interne Play avec des proches équipés
- [ ] Fiches FR/EN, captures, page de confidentialité (section Seli à ajouter sur danosbi.github.io/cadrans-privacy)
- [x] Adresse de contact dans « À propos » : support.apps@bagalytech.com (30/11/2026)
- [ ] Fiche Play et section Seli de la page de confidentialité avec support.apps@bagalytech.com
