# Cadrans Aiguilles et Galet : cahier de Daouda (23/12/2026)

Texte de Daouda, tel quel. Maquettes : `maquettes/` (une image par état). Accord sur le plan : 23/12/2026.

Accord pour le chantier 3 (cadrans Aiguilles et Galet), en parallèle du chantier 2. Priorités : le chantier 2 passe
d'abord (ne le ralentis pas, n'utilise pas ses émulateurs pendant ses captures) ; le chantier 1 (1.1.2) reste en
attente, pas de « GO PRODUCTION ». Chantiers 4 et 5 : toujours en attente.

Tu organises toi-même l'orchestration (agents en parallèle, worktrees, ordre), en respectant les règles ci-dessous.

A. CADRE
- Branche « cadrans-payants » (une sous-branche par cadran si tu travailles en parallèle, fusionnées dans
  « cadrans-payants » seulement, jamais dans main). Dossiers faces/aiguilles et faces/galet.
- Paquets proposés : tech.bagaly.watchface.aiguilles et tech.bagaly.watchface.galet. Ils sont définitifs une fois
  publiés : utilise-les, mais mets-les en tête du compte rendu pour que je les valide avant toute fiche Play.
- WFF, hasCode="false", 0 .dex, paliers WFF 1 / 2 / 4 dans une seule fiche (flavors comme cadrans-montres :
  minSdk 33/34/36, versionCode 10000/20000/40000 + n). Météo seulement en WFF 2 et plus.
- Règles WFF du CLAUDE.md (ids de configuration uniques, une ListOption = un enfant, Transform pour les angles,
  branche EMPTY non dessinée sur Wear OS 6 donc fournisseur système de repli, un emplacement par zone, BoundingArc
  359,9°, TalkBack : aucune zone lue dans une branche, ordre de lecture logique). lint_faces.py à 0 problème,
  test mémoire officiel passé.
- Santé : pas, cœur, calories par emplacements de complication avec fournisseurs système (STEP_COUNT, HEART_RATE,
  calories), jamais par les expressions [STEP_COUNT] / [HEART_RATE] : aucune permission santé à déclarer.
  Mention « n'est pas un dispositif médical » dans la fiche.
- Données de Seli par les complications de l'appli Seli, comme le cadran Seli (faces/seli) : prochaine prière (nom,
  heure, « dans 2 h 54 »), date hégirienne. Aiguilles a besoin de l'heure de la prochaine prière en valeur
  numérique (pour placer la perle) et Galet de la part de temps écoulée entre deux prières (pour remplir la
  pastille) : si les complications actuelles ne les donnent pas (RANGED_VALUE ou GOAL_PROGRESS), propose-moi
  l'ajout côté appli Seli avant de le coder (c'est une modification de l'appli, donc une version de Seli).
- Sans l'appli Seli : jamais de zone vide ni de texte d'erreur (« Sans Seli : rien ne manque »).
- Émulateurs : 5554 (Wear OS 4) et 5566 (Wear OS 6) pour Seli, 5568 pour le petit écran rond 192 dp. Deux agents
  ne testent jamais sur le même émulateur en même temps. Pas d'installation sur ma montre sans me demander.
- Ne publie rien, ne crée aucune fiche, n'envoie rien à l'examen. Aucune clé dans le dépôt.
- Avant de commencer : 5 lignes sur ton plan d'orchestration, et attends mon accord.

B. RÈGLES COMMUNES AUX DEUX CADRANS
- Maquettes sur 450 × 450 px (coordonnées ci-dessous dans ce repère, centre 225,225), cadran rond, fond noir.
- Lisibilité : aucun texte sous 20 px ; valeurs (nombres des données) à 24 px au moins (mes essais du 19/12 sur la
  Pixel Watch 3). Les maquettes ont des textes à 18 px : remonte-les à 20 px et ajuste les positions pour que rien ne
  se touche.
- Contraste fort (crème et or sur noir), vérifié avec tools/contrastes.py : 4,5:1 au moins (3:1 pour les très grands
  chiffres).
- Pas, cœur, calories, batterie, météo se distinguent par l'icône ET le mot ou la valeur, jamais par la seule couleur.
- Couleurs d'icônes communes aux deux cadrans (et à tous nos cadrans) : pas #4FE0C0, cœur #FF6F86, calories #FFA24C,
  batterie #C6F07A, météo #7FC9FF. Icônes dessinées par nous (batterie à corps arrondi et pointe, nuage au trait,
  cœur, flamme).
- 12 h et 24 h selon la montre ; textes FR et EN les plus longs vérifiés (« Dhuhr », « Sunrise », « Jumu'ah »,
  dates longues comme « Mer. 31 déc. » / « Wed, Dec 31 ») ; petit écran 192 dp sans rien de coupé.
- Veille (écran toujours allumé) : fond noir, rien de plein, pas de dégradé, moins de 15 % de pixels allumés
  (Galet : moins de 10 %), décalage anti-marquage. La prochaine prière RESTE visible en veille.
- Police sous licence libre (OFL) incluse dans le cadran : Barlow Condensed pour Aiguilles, Outfit pour Galet
  (vérifie la licence et les glyphes arabes/turcs/ourdous ; s'il manque des glyphes, propose une police de repli OFL
  pour ces langues, par exemple Noto Sans Arabic).
- Toucher : la zone de la prière ouvre Seli (sans Seli : la fiche Play de Seli) ; zones ≥ 80 px, sans chevauchement.
- Réglage « Animations » (id anims) si tu ajoutes une animation ; aucune animation n'est prévue sur ces maquettes.

C. AIGUILLES — « la prière sur le cadran », simple et chaleureux
Coloris (réglage « Coloris », Terre par défaut) :
| Coloris | Fond soleillé (lames sombres → claires) | Crème (index, aiguilles, textes) | Métal (bord des index, prière, hégirien, perle) | Trotteuse | Texte secondaire |
| Terre | #1C140F → #2B1F18 | #F3E7D3 | or #AA7B39, accent #E3A54C | terre cuite #E2673F | #8F8273 |
| Nuit | bleu nuit #111A39 → #1A295A | #F1ECE2 | champagne #B09868, accent #EBCB8B | corail #FF7A6B | #8E95AD |
| Sauge | vert sombre #121C15 → #1D2B22 | #EEF0E6 | laiton #A28A46, accent #D9B95E | orangée #F0784E | #89978C |
- Fond : cadran « soleillé » (fines lames rayonnantes qui accrochent la lumière, une image par coloris) + vignettage
  radial vers le noir sur le bord (0 → 75 % d'opacité de 55 % à 100 % du rayon).
- Minutes : 48 petits points r 1,2 à 203 px du centre (couleur texte secondaire), sauf aux heures.
- Index des heures : bâtonnets de 23 px (de 184 à 207 px du centre), crème 3,2 px bordé de métal 6,5 px, bouts ronds ;
  à 12 h, deux bâtonnets côte à côte (écart 18 px).
- Signature « SELI » sous 12 h : Barlow Condensed 600, petite, accent, espacement des lettres large (12 px dans la
  maquette : c'est une signature, pas une information ; garde-la à cette taille ou retire-la si tu dois tout mettre à
  20 px — demande-moi).
- Prière en haut (avec Seli) : nom en capitales « DHOHR » (600, accent, espacement 3) à y 112 ; heure « 13:04 »
  (500, crème, 40 px) à y 149 ; « dans 2 h 54 » (500, texte secondaire) à y 172.
- Perle : un point d'accent r 4,6 avec halo r 7 à 25 %, posé sur le bord (vers 203 px du centre) à l'angle de
  l'heure de la prochaine prière sur le cadran 12 h : quand l'aiguille des heures l'atteint, c'est l'heure. Plus
  d'arc ni de triangle.
- Date : deux lignes courtes entre 5 h et 7 h : « Sam. 19 déc. » (400, crème) à y 370 et « 11 Rajab 1448 » (400,
  accent) à y 392.
- Quatre petits cadrans ronds r 31, fond #2C2119 (Terre ; adapte aux autres coloris), valeur 500 crème : pas à
  gauche (118, 225) avec un arc de progression vert d'eau 3 px sur l'objectif ; cœur à droite (332, 225) ; batterie
  en bas à gauche (160, 314) ; météo en bas à droite (290, 314). Icône au-dessus de la valeur.
- Aiguilles : heures et minutes en feuille effilée crème pleine avec une fine ligne d'accent au milieu (1,6 px) et
  une ombre portée noire décalée (3, 4) ; trotteuse fine terre cuite 2 px avec contrepoids rond r 6 ; moyeu r 8
  trotteuse, centre r 3 couleur du fond.
- Sans Seli : pas de perle, pas d'hégirien ; en haut, le prochain lever ou coucher du soleil (fournisseur système
  SUNRISE_SUNSET) à la place de la prière.
- Veille : même noir pour les trois coloris ; index au trait 2 px texte secondaire (12 h simple) ; aiguilles au trait
  crème 1,6 px remplies de noir ; centre au trait ; pas de trotteuse, pas de petits cadrans, pas de signature ;
  prière (nom et hégirien en métal atténué #A88A4E, heure et reste en #9C988F) ; perle au trait (r 4,5, 1,6 px).

D. GALET — « lisible en une seconde », famille visuelle de Wear OS 6 (formes arrondies, pastilles, jauges)
Référence : la planche « Galet, plus vif ». Couleur d'accent au choix dans les réglages (sarcelle par défaut, or,
sable) : elle change la pastille, le hégirien et la pastille des secondes ; les icônes gardent leurs couleurs.
- Haut : date « Sam. 19 déc. » (Outfit 500, 19 → 20 px, #F2ECE0) à y 88 ; dessous, « 11 Rajab 1448 » (500, accent
  clair #7DF0D6) à y 112. Batterie à gauche (icône à x 86-106, y 78 ; « 64 % » à x 96, y 113) et météo à droite
  (nuage à x 345, « 12° » à x 354, y 113).
- Heure : « 10:10 » Outfit 600, 90 px, #F2ECE0, centrée à x 208, y 208. Secondes dans une petite pastille arrondie à
  droite (336, 146, 40 × 28, rayon 14, fond #0E3B35, chiffres 600 #7DF0D6).
- Pastille de la prière (la plus grande zone tactile) : 70, 230, 310 × 66, rayon 33, fond #0C1F1C, bord #2C3A38 ;
  elle se remplit de gauche à droite comme une jauge vers la prochaine prière, dégradé sarcelle #127A6C → #2FD3B4.
  Texte « Dhohr  13:04 » (600, 25 px, #F2ECE0) à y 259 et « dans 2 h 54 » (500, #BFF7EA, 20 px) à y 284.
- CORRECTION OBLIGATOIRE : dans la maquette, le fil vert d'eau (#C9FFF2, 3 px) qui marque la limite du remplissage
  traverse le texte « Dhohr 13:04 ». Le texte ne doit jamais être coupé : soit le fil s'arrête au-dessus et
  au-dessous du texte (deux petits traits sur les bords de la pastille), soit pas de fil et le texte reste lisible
  sur les deux couleurs (vérifie le contraste sur le sarcelle clair et sur le fond sombre). Montre-moi les deux en
  capture et choisis par défaut celle qui garde le meilleur contraste.
- Bas : trois jauges rondes r 22, trait 4 px, fond #0E0E0E, piste #262626 : pas (132, 334, vert d'eau), cœur
  (225, 334, rose, cercle plein), calories (318, 334, corail) ; icône au centre de chaque jauge ; nombre sous la jauge
  (Outfit 500, 20 → 24 px, #F2ECE0) à y 382.
- Sans Seli : la pastille montre le prochain lever ou coucher du soleil (icône soleil levant/couchant #FFC36B et
  l'heure, 600, 26 px) ; pas de ligne hégirienne ; elle ne semble jamais vide.
- Veille : heure en trait fin (Outfit 300, #9C988F), pastille au trait (#2C3A38, 1,5 px) sans remplissage, date
  #9C988F, hégirien et prière en #A88A4E, « dans 2 h 54 » #9C988F ; pas de jauges, pas de secondes, pas de batterie
  ni de météo ; moins de 10 % de pixels allumés.

E. VÉRIFICATIONS ET CAPTURES
- Pour chaque cadran : avec Seli, sans Seli, veille, chaque coloris ou accent, 12 h et 24 h, Wear OS 4 et 6, petit
  écran 192 dp, FR et EN, une prière longue (« Dhuhr », « Jumu'ah » le vendredi), Ramadan si Seli affiche autre chose.
- Mesure : pourcentage de pixels allumés en veille, contrastes, aucune superposition (lint_faces.py), TalkBack
  (ordre : heure, date, prière, données).
- Planche de comparaison maquette ↔ capture côte à côte (HTML lisible sur téléphone + Markdown), avec les écarts
  et les questions.

F. TRADUCTIONS ET FICHES
- Textes propres aux cadrans (réglages : « Coloris », « Terre / Nuit / Sauge », « Couleur d'accent », textes de
  repli, descriptions TalkBack, noms des cadrans) en fr et en, puis ar, tr, ur avec la même méthode que la branche
  « langues-ar-tr-ur » (glossaire, mots réellement employés, docs/langues/questions-<langue>.md), droite à gauche
  pour ar et ur vérifié sur l'écran rond, chiffres selon le réglage de Seli quand il existe.
- Les noms des prières, « dans 2 h 54 » et la date hégirienne viennent de l'appli Seli : ne les retraduis pas dans
  le cadran ; vérifie seulement qu'ils tiennent dans la place (les plus longs de chaque langue).
- Dates : formats du système, rien d'écrit en dur.
- Fiches Play FR et EN (titre ≤ 30, courte ≤ 80, longue, longueurs comptées par programme) : dire que le cadran
  affiche la prière avec l'appli Seli (gratuite) et reste complet sans elle ; prix prévu 1,99 € ; mention non
  médicale. Fiches ar, tr, ur en brouillon dans les dossiers de relecture, sans publication.
- Captures de fiche Play (≥ 384 px, 1:1, cadran seul) : avec Seli, sans Seli, veille, coloris / accents, plus une
  capture « sur la montre » par cadran.

G. COMPTE RENDU (puis attends mon accord)
- Paquets à valider ; ce qui manque côté appli Seli (complications) ; captures et planches ; mesures ; écarts avec
  les maquettes et pourquoi ; questions ; chemins des fiches et des dossiers de relecture ; ce que je dois vérifier
  moi-même sur la Pixel Watch (une séance courte). Coche docs/avancement.md et ajoute les décisions dans
  docs/decisions.md.
