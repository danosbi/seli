# Avancement — Seli

Claude Code coche au fur et à mesure et ajoute une ligne de compte rendu par jalon.

## J1 — Socle
- [x] Projet Android `apps/seli/` (Kotlin, Compose for Wear OS, minSdk 33, targetSdk 35, FR + EN)
- [x] `core/` : calcul Adhan, méthodes (section 4.2), suggestion par pays, hautes latitudes, ajustements
- [x] `core/` : date hégirienne + décalage + bascule au Maghrib, jours spéciaux, règle de la pastille
- [x] Tests unitaires avec tables de référence sourcées (Paris, Bamako, Dakar, La Mecque, Oslo)
- [x] Réglages (DataStore) + onboarding (lieu, méthode, Asr, rappels)
- [ ] Compte rendu J1 → accord de Daouda

> **Compte rendu J1 (29/11/2026)** — 86 tests verts (82 `core`, 4 réglages), Android Lint sans remarque.
> Essai complet sur émulateur Wear OS 4 (API 33) en français, anglais et pseudo-langue : onboarding par
> position (Paris) et par ville (Bamako, Londres), refus de la permission, Ramadan jour 26, veille et soir
> de l'Aïd, vendredi (Joumou'a). Émulateur Wear OS 7 (API 37) installé mais il plante au démarrage
> (voir decisions.md). En attente de l'accord de Daouda pour J2.

## J2 — Surfaces
- [ ] Complications : principale, prière suivante, compte à rebours, jour spécial, hégirien, décor
- [ ] Tuile
- [ ] Écrans Aujourd'hui, 7 jours, Qibla, Réglages, À propos
- [ ] Compte rendu J2 → accord de Daouda

## J3 — Cadran
- [ ] Outils WFF copiés depuis cadrans-montres (`wf.py`, `lint_faces.py`, scripts émulateur)
- [ ] Cadran `faces/seli/` proposition D, `lint_faces.py` à 0
- [ ] Captures émulateur (normal, Ramadan, jour spécial, veille), centrage vérifié
- [ ] Compte rendu J3 → accord de Daouda

## J4 — Ramadan et rappels
- [ ] Mode Ramadan, question de la veille, Aïd
- [ ] Rappels vibrants (alarmes, reprogrammation)
- [ ] Tests de dates simulées
- [ ] Compte rendu J4 → accord de Daouda

## J5 — Widget
- [ ] Widget Wear OS 7 (si testable), sinon noté pour V1.1
- [ ] Compte rendu J5 → accord de Daouda

## Avant publication (Daouda)
- [ ] Recette fonctionnelle complète
- [ ] Test interne Play avec des proches équipés
- [ ] Fiches FR/EN, captures, page de confidentialité
