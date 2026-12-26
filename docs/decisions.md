# Journal des décisions — Seli

Ajouter chaque nouvelle décision en bas, datée. Les décisions plus récentes remplacent les anciennes.

## 29/11/2026 (Daouda, avec Claude)

- **Produit** : une seule appli Wear OS qui regroupe horaires, mode Ramadan, jours spéciaux, complications, tuile, widget Wear OS 7 ; plus un cadran WFF dédié. Une seule sortie, tout inclus (le widget seul peut passer en V1.1 s'il n'est pas testable).
- **Nom** : Seli (« la prière » en bambara). Fiche : « Seli — Horaires de prière & Ramadan ». Paquets `tech.bagaly.seli` et `tech.bagaly.watchface.seli`.
- **Calcul** : sur la montre (Adhan Kotlin), sans réseau, aucune donnée collectée.
- **Méthode** : choisie automatiquement selon le pays, comme les grandes applis (type Muslim Pro), affichée et modifiable, avec ajustements ± minutes. Exception France : 12° / 15° / 18° présentés côte à côte, sans présélection. Afrique de l'Ouest : Ligue islamique mondiale.
- **Ramadan** : détection automatique par la date hégirienne + décalage −2…+2 jours + question de la veille (après le Maghrib). Imsak = marge de précaution réglable (0–20 min, défaut 10) ; le jeûne commence au Fajr. « Jour N », jamais « N/30 ».
- **Jours spéciaux** : niveaux « principaux » (défaut) / « tous » / « aucun » ; une seule pastille à la fois ; annonce garantie la veille (« Demain : … », « ce soir : … » pour les nuits) ; rappel 14 jours avant le Ramadan, 7 jours avant les autres ; Achoura en couleur neutre, sans vœu.
- **Cadran** : proposition **D** (lune réelle en haut, pastille entre la lune et les dates, dates grégorienne + hégirienne complète, heure + secondes alignées en haut des chiffres, deux colonnes de prières de même largeur centrées, compte à rebours, batterie · pas). Secondes masquées en veille (impossible techniquement de les animer).
- **Infos classiques** : batterie toujours visible ; pas via le fournisseur système (aucune permission santé) ; emplacement libre facultatif.
- **Voir tous les horaires** : toucher les colonnes ouvre l'écran « Aujourd'hui » de l'appli ; la tuile montre aussi la journée.
- **Rappels vibrants** : dès la V1, proposés à l'onboarding, désactivables globalement ou prière par prière ; pas de rappel pour le Chourouq.
- **Langues** : français et anglais ; noms arabes des prières ; pas de langues africaines en V1 ; arabe possible plus tard (mise en page RTL préparée).
- **Prix (proposé, à confirmer)** : appli payante 1,99–2,99 € avec tout inclus, cadran gratuit.
- **Planning** : développement lancé le 29/11 ; sortie dès la recette validée, au plus tard mi-janvier 2027 (Ramadan vers le 8 février 2027).
- **Recette** : émulateurs (API 33 + Wear OS 7) puis test interne Play avec des proches équipés (Daouda n'a pas de montre Wear OS).
- **Revues expertes** (pratique musulmane, technique Wear OS/Play) intégrées : section 18 du cahier des charges.

## 29/11/2026 (Daouda) — démarrage de J1

- Installer l'image Wear OS 7 sur le Mac : accord donné.
- Émulateurs lancés **avec fenêtre visible**, et seulement quand c'est nécessaire.
- Tables de référence et liste GeoNames : selon les propositions de Claude (ci-dessous).

## 29/11/2026 (Claude, jalon J1) — choix techniques et propositions **à valider par Daouda**

Choix techniques (sans effet sur le métier) :
- Versions : Kotlin 2.4.21, AGP 9.5.3, Gradle 9.6.1, Adhan Kotlin 0.0.7, Wear Compose Material3 1.7.2.
  `compileSdk` 37.1 imposé par Wear Compose 1.7 ; minSdk 33 et targetSdk 35 inchangés.
- Position : `LocationManager` d'Android (sans Play Services), au premier plan seulement ; une position
  système de moins de 30 min est réutilisée.
- Sauvegarde Android **désactivée** (sinon les réglages, dont la position, partiraient dans la sauvegarde Google).
- Tables de référence : tables officielles reprises par Adhan (Umm al-Qura, Moonsighting, Diyanet, Golfe,
  Singapour) + Aladhan pour Paris, Bamako, Dakar, La Mecque, Oslo. Tolérance ±2 min ; ±3 min sur l'**Asr**
  face à Aladhan seulement, car Aladhan s'écarte du calcul astronomique NOAA alors qu'Adhan reste à 1 min
  (`tools/seli/asr_noaa.py`, `AsrPrecisionTest`).
- `HighLatitudeRule.recommended()` n'existe pas : Adhan a `recommendedFor()`, qui oublie l'hémisphère sud.
  Règle réécrite dans `core/` (septième de la nuit au-delà de 48°, nord et sud).

Propositions métier (implémentées ainsi, faciles à changer) :
1. **Hautes latitudes « Automatique »** : on garde l'heure de l'angle tant que le soleil descend assez bas ;
   sinon (ex. Paris en juin à 18°) on prend le septième de la nuit (au-delà de 48°) ou le milieu de la nuit,
   heure marquée « ≈ ». Ainsi 12° et 15° ne sont jamais bornés à Paris l'été. Les règles explicites
   (milieu, septième, angle) bornent toujours, comme Adhan.
2. **Veille garantie** : une période en cours (jours blancs, 10 premiers jours de Dhou al-hijja, Tachriq,
   6 jours de Chawwal) laisse la place à « Demain : … » d'un jour unique (ex. le 14 Cha'bane affiche
   « Demain : Mi-Cha'bane » au lieu de « Jours blancs »).
3. **Nuits du Ramadan** : « ce soir : nuit impaire » pendant la journée qui précède, puis « nuit impaire »
   pendant la nuit elle-même (du Maghrib au Fajr). Le numéro du jour suit la journée civile ; le premier
   soir du Ramadan affiche « jour 1 ». Le 30 Ramadan : « Aïd demain » (sans point d'interrogation).
4. **Umm al-Qura + 120 min** : appliqué aux Icha des nuits de Ramadan, du soir du dernier jour de Cha'bane
   au soir du 28/29 Ramadan (pas la nuit de l'Aïd).
5. **Onboarding** : la phrase de bienvenue est sur l'écran du lieu, pour tenir en 4 écrans (lieu, méthode,
   Asr, rappels) + l'écran « Terminé ».
6. **Afrique de l'Ouest** : même suggestion (MWL, puis 15° et Égypte) pour le Mali, le Sénégal, la Côte
   d'Ivoire, et aussi le Burkina Faso, la Guinée et le Niger (le « … » du cahier).
7. **Villes** : en plus des 5 champs de la section 18.7, le **nom français** quand il diffère (« Le Caire »,
   « La Mecque », « Tombouctou »), sinon la recherche en français échoue ; quartiers et arrondissements
   numérotés retirés (« Paris 05 Panthéon » → « Paris »). 31 791 villes, 598 Kio.

Questions posées à Daouda : voir ses réponses ci-dessous (29/11/2026, réponses aux questions de J1).
- **Wear OS 7** : l'image `android-37.0` plante au démarrage de l'émulateur (3 essais, émulateur mis à jour
  en 37.3.10 ; Wear OS 4 marche toujours). À réessayer avant J5 ; sinon widget en V1.1 comme prévu.

## 29/11/2026 (Daouda) — réponses aux questions de J1

- **Calendrier hégirien** : le réglage « Source du calendrier » (Calcul / Suivre l'Arabie saoudite /
  Observation locale) est **supprimé** (hors ligne, suivre l'Arabie saoudite = le calcul). Par défaut,
  **observation locale** : date calculée Umm al-Qura, corrigée par la question de la veille (« Le Ramadan
  commence-t-il demain chez vous ? », même question pour l'Aïd), **activée par défaut** (J4), et par le
  décalage manuel −2…+2. Remplace la section 4.4 du cahier sur ce point.
- **Jours spéciaux** : seulement ceux reconnus par tous ou très majoritairement, **pas de particularités
  locales** → **Magal de Touba retiré** (remplace la ligne 18 Safar de la section 6.3 et le glossaire).
- **Jeûne du lundi et du jeudi** : à ajouter si les savants ne soulèvent pas de difficulté. Recherche faite :
  sunna recommandée (mustahabb), hadiths authentiques (Tirmidhi 745 et 747 ; Abou Dawoud 2436 ; Nawawi,
  Riyad as-Salihin), sans divergence. Ajouté comme **option désactivée par défaut**, libellés « Jeûne du
  lundi » / « Jeûne du jeudi » (« Monday fast » / « Thursday fast ») : « Demain : … » la veille, le jour même
  jusqu'au Maghrib, après toutes les autres pastilles ; **jamais** pendant le Ramadan, le jour de l'Aïd
  al-Fitr, ni du 10 au 13 Dhou al-hijja (jeûne interdit). Sources : islamqa.info/fr/answers/107124,
  sunnah.com/tirmidhi:747, sunnah.com/tirmidhi:745, islamqa.info/fr/answers/42106.
- **Méthodes sans calendrier de mosquée** : recommandations acceptées. Maroc, Algérie, Tunisie : Claude
  vérifie en J2 sur des sources publiques (sites officiels, méthodes nationales connues) et montre les
  écarts. Mali, Sénégal : Ligue islamique mondiale + ajustements ± minutes ; comparaison avec les mosquées
  des testeurs lors du test interne Play.
- Restent à confirmer par Daouda : les propositions 1 à 7 de J1 ci-dessus (hautes latitudes, veille
  garantie, nuits du Ramadan, onboarding, villes, Afrique de l'Ouest).

## 29/11/2026 (Daouda) — fin de J1, début de J2

- **J1 validé**, y compris les propositions 1 à 7 ci-dessus. Accord pour lancer J2.
- **Vibrations** : soit pour toutes les prières, soit pour certaines seulement, avec la possibilité d'en
  désactiver une à une. Réglages → Rappels : un interrupteur général « Vibrer à l'heure des prières », puis
  un interrupteur par prière (Fajr, Chourouq, Dhohr, Asr, Maghrib, Icha ; Chourouq désactivé par défaut).
  L'onboarding garde un seul interrupteur (toutes les prières). L'écran de réglage est fait en J2 ; la
  programmation des vibrations reste en J4.

## 29/11/2026 — J2 (propositions de Claude, à valider par Daouda)

Choix et écarts par rapport au cahier :
1. **Colonnes du cadran en Ramadan** (12.1 D) : la colonne de gauche (complication principale) montre
   toujours le **prochain** des deux moments, la colonne de droite l'autre. Le jour : « Iftar 18:19 » puis
   « Imsak » du lendemain ; le soir : « Imsak » puis « Iftar » du lendemain. Le cahier prévoyait Imsak
   toujours à gauche et Iftar à droite ; un cadran WFF ne sait pas lequel est le prochain, d'où ce choix.
   Le dernier jour du Ramadan, après l'iftar, la colonne de droite montre l'Icha (pas d'imsak le jour de l'Aïd).
2. **Complication principale** : *title* = nom (« Asr »), *text* = heure, anneau = part écoulée (12.1 D) ;
   le compte à rebours est la complication « Compte à rebours » (SHORT_TEXT et LONG_TEXT « Asr dans 1 h 12 »).
3. **Jour spécial** : LONG_TEXT = pastille complète ; SHORT_TEXT = « J26 » avec la note en titre
   (« ce soir : nuit impaire »), car une pastille longue défile et devient illisible sur un emplacement
   court. Le cadran Seli (J3) utilisera le LONG_TEXT.
4. **Date hégirienne** : « 18 Joumada II 1448 » ; seuls les deux Joumada sont abrégés (glossaire).
   Question : abréger aussi « Rabi' al-awwal » / « Rabi' ath-thani » en « Rabi' I » / « Rabi' II » ?
5. **Décor** : croissant et étoile en Ramadan ; le reste de l'année, étoile à huit branches (motif
   géométrique) en or. À remplacer si Daouda a un motif préféré.
6. **Tuile** : six heures en grille 2 × 3 (nom au-dessus, heure dessous), pour que « Chourouq » et le format
   12 h tiennent ; « Fajr dans 7 h 39 » remplace « Prochaine : … ». En Ramadan, la ville passe en petite ligne
   pour laisser la place au bloc Imsak / Iftar. « Aïd moubarak » en tête le jour des deux Aïd.
7. **Recalcul des surfaces** : à minuit (réveil inexact, aucune permission d'alarme), au démarrage, au
   changement d'heure, de fuseau ou de langue, à la mise à jour de l'appli et après chaque réglage.
   Permission `RECEIVE_BOOT_COMPLETED` ajoutée (prévue par 18.4).
8. **Langue** : choix dans l'appli (langue de la montre / Français / English), par le réglage de langue
   par appli d'Android 13 ; les complications et la tuile suivent.
9. **À propos** : page de confidentialité `danosbi.github.io/cadrans-privacy` (celle des cadrans, à
   compléter d'une section Seli, cahier 13) et contact `daoudabengaly@gmail.com` (remplacé le 30/11, voir plus bas ; déjà publié sur cette
   page). **À confirmer par Daouda.**
10. **Écran Aujourd'hui en Ramadan** : « Fin du suhoor : Fajr 05:40 », « Imsak (précaution) : 05:30 »
    (masqué si la marge est à 0), « Iftar : 18:40 » et, en France, la ligne sur la méthode (6.2).
11. **Lieu automatique** (cahier 5) : fuseau de la montre ; position relue à l'ouverture de l'appli au plus
    toutes les 6 h, remplacée seulement au-delà de 25 km.

**Méthodes Maroc, Algérie, Tunisie** (vérification promise en J1) : les angles de l'appli sont ceux
qu'indiquent trois sources tierces concordantes (Maroc 19° / 17°, Algérie 18° / 17°, Tunisie 18° / 18°) :
bladi.net (calendriers « Maroc — Ministère des Habous »), salahtimes.com (réglages Algérie et Tunisie),
esalah.com. **Aucune source officielle lisible** : habous.gov.ma charge ses horaires dynamiquement,
marw.gov.dz et affaires-religieuses.tn refusent la connexion. Écart possible au Maroc : bladi.net applique
Chourouq −3 min, Dhohr +5 min et Maghrib +5 min, sans dire si c'est la pratique du ministère. Les trois
méthodes restent marquées « À vérifier sur le calendrier officiel » ; à comparer avec un calendrier de
mosquée lors du test interne.

## 29/11/2026 (Daouda) — réponse sur « À propos »

- Page de confidentialité `danosbi.github.io/cadrans-privacy` : **validée** ; il faudra y ajouter la section Seli.
- Adresse de contact : **à changer**. Daouda a créé une adresse dédiée sur le domaine Bagaly Tech
  (« support-cadran » ou proche, à confirmer) ; l'adresse Gmail ne doit pas rester. Mise à jour plus tard,
  dans l'appli (`about_contact_email`) et sur la page de confidentialité.

## 29/11/2026 (Daouda) — réponses aux questions de J2

- Choix laissés à Claude : **Rabi' abrégés** en « Rabi' I » / « Rabi' II » dans la forme courte (comme les
  Joumada), pour que la ligne des dates du cadran D tienne. Les propositions 1 à 11 de J2 sont acceptées.
- **Maroc** : Daouda ne connaît pas la pratique locale. Pas d'ajustement +5 min (aucune source fiable) ;
  méthode laissée « À vérifier », à comparer avec un calendrier de mosquée lors du test interne.
- **J3 lancé.**

## 30/11/2026 — J3 (cadran), choix et écarts à valider par Daouda

1. **Police** : Hanken Grotesk (OFL), celle de la maquette, car ses chiffres sont à chasse fixe (aucune police des
   cadrans existants ne l'est) : HH:MM reste centré quels que soient les chiffres (vérifié sur capture).
2. **Sept emplacements au lieu de six** : Wear OS 6 rogne le dessin d'un emplacement à la forme de sa zone. L'anneau
   (« Anneau », zone en arc) et la colonne de gauche (« Prochaine prière ») sont donc deux emplacements, tous deux
   alimentés par défaut par la complication principale de l'appli. Écart avec 12.2 (« ne pas créer deux emplacements
   pour la même donnée ») imposé par Wear OS 6 ; bonus : l'utilisateur peut mettre une autre jauge dans l'anneau.
   Toucher l'anneau ou la colonne de droite ouvre l'appli.
3. **Décor** : petit emblème doré à 6 h (étoile à huit branches, croissant en Ramadan). Essayé en filigrane derrière
   l'heure : illisible, abandonné.
4. **Pastille** : largeur adaptée au texte (`textLength`), trois tailles de police selon la longueur, centre à
   110 px et 270 px au plus pour ne pas toucher l'anneau (demande de Daouda). Couleur (or / neutre / gris)
   transmise par 1 à 3 espaces sans chasse dans le titre de la complication (WFF v1 ne compare pas les textes).
5. **Sans l'appli** : lever / coucher du soleil dans la colonne de gauche, date grégorienne + date hégirienne native
   Umm al-Qura (fournisseur de repli « DATE », car Wear OS 6 ne dessine pas la branche EMPTY), pas, batterie, lune.
6. **Appli installée après le cadran** : les emplacements ne passent pas tout seuls sur Seli (essayé). Il faut
   ajouter le cadran de nouveau ou choisir les éléments Seli dans Personnaliser ; l'écran « Terminé » l'explique.
   À dire aussi dans la fiche du cadran.
7. **Veille** : heure en trait fin, dates, pastille, prochaine prière glissée au centre ; ni anneau, ni secondes,
   ni pas, ni batterie, ni lune.
8. **Pas de réglage « Animations »** : le cadran n'a aucune animation (écart avec 12.2, sans objet).
9. **Couleurs d'accent** or (défaut), vert, blanc : validées par le XSD, pas vues à l'écran (la couronne de
   l'émulateur ne se pilote pas en ligne de commande) ; à essayer à la main.
10. **Langue** : défaut trouvé à l'essai et corrigé dans l'appli — quand le système démarrait l'appli pour une
    complication ou la tuile, les textes sortaient dans la langue de la montre et non celle choisie dans Seli.
    Les deux langues sont désormais livrées ensemble (pas de découpage par langue dans le bundle Play).
11. Wear OS 6 : pas de simulation de date possible (image sans root) ; les dates se testent sur l'API 33.

## 30/11/2026 (Daouda) — adresse de contact

- **Contact de l'appli : `support.apps@bagalytech.com`**, adresse commune à toutes les applis de Daouda (pas aux
  cadrans). Remplace `daoudabengaly@gmail.com` dans « À propos » (`about_contact_email`, non traduite).
- La même adresse sur la **fiche Play** de Seli et dans la section Seli de la **page de confidentialité**.

## 30/11/2026 (nuit) — Daouda : « fais tous les jalons que tu peux », puis revue par des experts

Fin de J3 :
- **Pastille plus lisible** (demande de Daouda) : 19 px sur une ligne jusqu'à 22 caractères, 17 px jusqu'à 27,
  au-delà deux lignes en 17 px. L'appli ne laisse qu'une espace sécable pour couper au bon endroit
  (« Ramadan · jour 26 · » / « ce soir : nuit impaire » ; « Demain : Mawlid » / « (naissance du Prophète ﷺ) »).
- **Cadran installé avant l'appli** : l'appli le repère (cadran installé, aucune complication Seli active, grâce
  aux appels d'activation des complications) et affiche « Relier le cadran Seli » dans l'écran Aujourd'hui et
  sur l'écran « Terminé ». Vérifié : « Ajouter un cadran » → Seli crée un cadran qui se relie tout seul. L'appli
  ne peut pas reconfigurer un cadran elle-même (limite de Wear OS). Piste V1.1 : « Watch Face Push » (Wear OS 6,
  l'appli installe elle-même son cadran) — change la façon de publier, à décider plus tard.
- **Polices mélangées entre cadrans** (trouvé à l'essai) : le moteur de cadrans gardait en mémoire les polices
  des complications par identifiant de ressource ; la police 0x7f020001 de Bogolan remplaçait celle de Seli.
  Polices de Seli passées à des identifiants inhabituels (0x7f020051…53, `stable-ids.txt`). **À signaler pour
  cadrans-montres** : les six cadrans utilisent tous 0x7f020000…02 et peuvent se mélanger entre eux (non corrigé
  là-bas, dépôt non modifié).
- **Couleurs vert et blanc** vues à l'écran (variantes temporaires) : anneau, secondes et colonne de gauche ; la
  colonne de droite reste grise.

J4 (Ramadan et rappels) :
1. **Question de la veille** activée par défaut : notification avec boutons au Maghrib du 29 Cha'bane et du
   29 Ramadan (« Oui, demain » / « Non, après-demain » / « Il a commencé aujourd'hui » pour le Ramadan seulement
   / « Pas encore annoncé »), et la même question dans l'écran Aujourd'hui. « Pas encore annoncé » : reposée après
   l'Icha, puis au Chourouq du lendemain ; plus posée après le Maghrib du lendemain.
2. **Débuts de mois observés** : la réponse note le jour du 1 Ramadan / 1 Chawwal ; entre deux débuts observés,
   le jour se compte directement (un Ramadan de 30 jours devient possible même si Umm al-Qura en donne 29), et le
   décalage s'aligne sur le dernier mois observé pour la suite. Réglage « Question de la veille » dans Réglages.
3. **Rappels** : un seul réveil à la fois ; heure exacte si la montre l'autorise (essayé : 12:40:02 pour un Dhohr
   à 12:40, et 14:37:02 en veille profonde), sinon fenêtre de 10 minutes (minimum d'Android) et la page Rappels
   propose « Autoriser l'heure exacte ». Notification : nom de la prière et heure, vibration (canal « Rappels des
   prières »), disparaît après 30 minutes. Rappel d'**Imsak** les jours de jeûne (désactivable ; pas de doublon si
   la marge est à 0). Pas d'adhan audio (cahier 11).
4. **Calendrier du Ramadan** (cahier 2) : dans le menu pendant le mois et les deux semaines avant ; jour, date,
   imsak et iftar.
5. Permissions ajoutées : `SCHEDULE_EXACT_ALARM` (demandée à l'utilisateur, jamais `USE_EXACT_ALARM`), `VIBRATE`.

J5 (widget Wear OS 7) :
- L'émulateur Wear OS 7 (image android-37.0 arm64) plante toujours au démarrage (code 139), même en démarrage
  complet et avec un autre rendu graphique (essais du 30/11). Comme prévu par le cahier (9 et 18.9) : **widget
  reporté en V1.1**, sans bloquer la sortie. La tuile reste la surface « journée » sur toutes les montres.

## 30/11/2026 (nuit) — revues par cinq experts et corrections

Cinq relecteurs indépendants (Wear OS, pratique musulmane, interface, conformité Play, QA des calculs). Corrigé :
- **Plantage** si le cadran Seli demande une complication avant la fin de l'onboarding (type de donnée) ;
  **rappel du Fajr** jamais envoyé en Ramadan (l'imsak repartait à la place).
- **Question de la veille** : les réponses suivent le jour où l'on répond ; la notification du soir expire à minuit
  et la question est reposée au Chourouq (« … commence-t-il aujourd'hui ? »). Pour le Ramadan, les réponses parlent
  du jour de jeûne (« Oui, jeûne demain » / « Non, jeûne après-demain » / « Jeûne commencé aujourd'hui » ; le matin :
  « Oui, jeûne aujourd'hui » / « Non, jeûne demain » / « Jeûne commencé hier »). **Formulations nouvelles, à valider
  par Daouda** (et un imam, cahier 18.10).
- **De l'imsak au Fajr**, les surfaces montrent le Fajr (on peut encore manger), plus « Iftar dans … ».
- « Demain : Ramadan » le 29 Cha'bane devient **« Ramadan demain ? »** (comme « Aïd demain ? »).
- Cercle polaire : « Seli ne peut pas calculer les horaires ; suivez votre mosquée » (et non « aucun horaire »).
- **Isra et Mi'raj (date traditionnelle)** comme le demande le cahier ; sur la pastille du cadran, les noms sans
  parenthèse (« Mawlid » : « ﷺ » y était illisible).
- Méthode suggérée selon le pays : Égypte, Turquie, Émirats, Qatar, Koweït, Singapour, Pakistan, États-Unis et
  Canada reçoivent leur méthode nationale.
- Calculs : Apia et Tonga (UTC+13) — plantage la nuit et horaires du mauvais jour ; Icha après le Fajr suivant
  (« milieu de la nuit » à Oslo l'été) ; début de mois observé quand le décalage sortirait de −2…+2 ; imsak à 0
  sans rappel du Fajr ; jours autour du soleil de minuit (Tromsø).
- Appli : reprogrammation à chaque ouverture et sans risque d'être interrompue ; capteurs de la Qibla coupés en
  arrière-plan ; écran « heure exacte » protégé ; réglages corrompus sans plantage ; recalculs groupés ;
  écran Aujourd'hui (prochaine prière en grand, « demain » quand c'est le lendemain, question en une carte) ;
  tuile du Ramadan en 3 rangées ; textes du cadran agrandis ; accessibilité (TalkBack, vibration Qibla).
- Play : bundle du cadran sans `.dex` (vérifié), manifeste release sans INTERNET ni USE_EXACT_ALARM (vérifié) ;
  `docs/publication.md` prépare la Play Console et la page de confidentialité.

Restent **à décider par Daouda** :
1. Nom « Grande Mosquée de Paris » pour 18° / 18° : à vérifier sur son calendrier (certaines sources : Icha 17°) ;
   sinon afficher « France 18° ».
2. Question de la veille aussi pour **Dhou al-hijja** (Arafat, Aïd al-Adha / Tabaski) : formulation à valider.
3. Texte sur le **jeûne en très haute latitude** (cahier 4.4 : informer des avis sans trancher) : à faire rédiger.
4. « Badr » seul (glossaire) ou « bataille de Badr ».
5. Achoura, Arafat… s'affichent « aujourd'hui » dès le Maghrib de la veille (règle du cahier : le jour hégirien
   commence au Maghrib) ; la revue propose « Demain : … » jusqu'à minuit pour les jours de jeûne.
6. **Page de confidentialité** : ajouter la section Seli (elle dit encore « n'accède pas à votre position »).

Non corrigé (rare, noté) : Maghrib après minuit (Reykjavik fin juin) ; après l'Icha, la tuile montre encore la
grille du jour ; icône des pas fournie par le fournisseur choisi (vide sur l'émulateur).

## 30/11/2026 (Daouda) — réponses aux points à décider

1. **Réponses de la question de la veille** : validées. Daouda demande qu'on puisse **corriger une réponse donnée
   par erreur** → Réglages : une ligne par début de mois noté (« Début du Ramadan 1448 », « Aïd al-Fitr 1448 »,
   « Début de Dhou al-hijja 1448 ») avec la date ; on choisit la veille, le jour noté ou le lendemain (le Ramadan
   garde 29 ou 30 jours quand l'Aïd est noté), ou « Revenir au calcul » (efface la réponse, le décalage revient
   sur la dernière réponse restante ou à 0, la question est reposée si la veille n'est pas passée). L'écran de la
   question dit « Vous pourrez corriger votre réponse dans les réglages. »
   Détail corrigé au passage : après une réponse, le début du mois précédent (Cha'bane, Dhou al-qi'da) est noté
   aussi, pour que le soir de la veille affiche « 30 » et non « 29 » quand le mois a 30 jours.
2. **18° / 18°** : Daouda ne peut pas vérifier le calendrier de la Grande Mosquée de Paris (absente de Mawaqit,
   aucune source officielle trouvée) → le libellé devient **« France 18° »** (identifiant `gmp18` inchangé). Le
   calendrier de **sa mosquée (ACMDS Niort, Mawaqit)** a été comparé à toutes les méthodes : c'est
   **« Musulmans de France » 12° / 12°** avec les ajustements de la mosquée **Fajr −4 min, Dhohr +5, Maghrib +3,
   Icha +5** — identique à 1 minute près toute l'année 2026 (Asr à 2 minutes, écart saisonnier du calendrier de
   la mosquée). Test de référence `NiortMawaqitTest`. Les réglages actuels (méthode + ajustements prière par
   prière) suffisent pour reproduire ses horaires.
3. **Dhou al-hijja** : Daouda laisse proposer. Recherche : en France (Grande Mosquée de Paris, nuit du doute)
   comme au Mali (commission nationale d'observation du croissant), le début de Dhou al-hijja est annoncé après
   l'observation du 29 Dhou al-qi'da, et l'Aïd al-Adha / Tabaski tombe le 10. → **même question que pour le
   Ramadan**, posée au Maghrib du 29 Dhou al-qi'da : « Dhou al-hijja commence-t-il demain chez vous ? » (sous-titre
   « Pour la date de l'Aïd al-Adha »), réponses « Oui, demain » / « Non, après-demain » / « Pas encore annoncé »
   (le matin : « aujourd'hui » / « demain »). Elle fixe l'Aïd al-Adha local ; le Jour d'Arafat suit toujours La
   Mecque si le réglage est actif. Un seul interrupteur « Question de la veille » (Ramadan, Aïd al-Fitr, Dhou
   al-hijja). Formulation à relire par Daouda.
4. **« bataille de Badr »** (en minuscules comme les autres notes du Ramadan ; anglais « battle of Badr »).
5. **Page de confidentialité** : accord de Daouda → page Seli publiée dans le dépôt `apps-privacy` (celui des
   applis, comme Léon), https://danosbi.github.io/apps-privacy/seli/ , couvrant l'appli et le cadran ; lien
   ajouté à l'index ; « À propos » pointe dessus. La page des cadrans (`cadrans-privacy`) n'a pas été modifiée.

Trouvé pendant l'essai (corrigé) : la veille d'un jour spécial, la complication « Jour spécial » faisait
**planter l'appli** (timeline : donnée par défaut « vide » et entrée avec pastille, refusé par la bibliothèque) ;
Wear OS coupait alors le fournisseur et le cadran passait sur ses replis. La donnée par défaut est maintenant un
texte vide du même type, et le cadran ne dessine pas de pastille pour un texte vide.

Restent ouverts : texte sur le jeûne en très haute latitude ; Achoura, Arafat… « aujourd'hui » dès le Maghrib de
la veille ou « Demain : … » jusqu'à minuit (point 5 de la revue).

## 30/11/2026 (Daouda) — Dhou al-hijja, hautes latitudes, pastilles du jour et de la nuit, test de l'année

1. **Question Dhou al-hijja** : titre « Date de l'Aïd al-Adha » ; question « Le mois de Dhou al-hijja commence-t-il
   demain chez vous ? » (le matin : « … aujourd'hui … ») ; sous-titre dynamique « Si oui, l'Aïd al-Adha sera le
   dimanche 16 mai. » (veille + 10 jours) ; **mêmes réponses que pour le Ramadan**, interprétées sans le mot
   « jeûne » : « Oui, demain » / « Non, après-demain » / « Il a commencé aujourd'hui » / « Pas encore annoncé »
   (le matin : « Oui, aujourd'hui » / « Non, demain » / « Il a commencé hier »). Anglais équivalent. La
   notification prend le titre et met la question et le sous-titre dans son texte ; la carte d'Aujourd'hui montre
   le titre et la question.
2. **Texte haute latitude** (« Au-delà d'environ 48° de latitude… Suivez l'avis de votre mosquée. ») : sur
   Aujourd'hui dès qu'une heure du jour est marquée ≈ (à la place de « ≈ heure estimée »), et dans Réglages ›
   Hautes latitudes (sous l'explication existante). Anglais équivalent.
3. **Pastille, événements de jour et de nuit** (`Timing` dans `core/special/SpecialDay.kt`) :
   - de nuit : Isra et Mi'raj, Mi-Cha'bane (et, dans la pastille du Ramadan, nuits impaires et nuit du 27, déjà
     ainsi) → « Ce soir : X » pendant la journée qui précède (de minuit au Maghrib), puis « X » du Maghrib au
     Fajr ;
   - de jour : tous les autres (Achoura, Tassou'a, Arafat, les deux Aïd, Tachriq, jours blancs, Mawlid, Nouvel an,
     6 jours de Chawwal, 10 premiers jours de Dhou al-hijja, lundi et jeudi ; bataille de Badr dans le Ramadan)
     → « Demain : X » du Maghrib de la veille à minuit, puis « X » de minuit à minuit. Le soir, l'annonce de
     demain passe avant l'événement du jour (soir de Tassou'a : « Demain : Achoura »).
   - Choix de Claude, à valider : « Demain : X » est aussi affiché **dans la journée de la veille** (comme avant :
     annonce garantie), seul le soir était tranché par la décision. Le Ramadan, lui, reste au Maghrib (ses nuits
     commencent au Maghrib).
   - La date hégirienne affichée change toujours au Maghrib (vérifié par le test de l'année).
4. **Test de l'année 1448** (`app/src/test/…/year/HijriYearTest.kt`, Robolectric 4.18.1, SDK 35) : les 355 jours,
   au Maghrib et à minuit, en français et en anglais : timelines de 36 h des six complications dans tous leurs
   types déclarés (8 520), contrôlées comme le fait Wear OS (validation + format système), créneaux de la tuile
   (8 893), textes de la pastille (appli, cadran, complication courte) ; chaque jour spécial apparaît au moins une
   fois. Un test vérifie que ce contrôle refuse bien la timeline qui faisait planter l'appli.

Incident d'outillage : un doublon iCloud (`output-events 2.bin`, dans `build/`) bloquait Gradle indéfiniment ;
les trois doublons « … 2.* » des dossiers `build/` ont été supprimés. Si un test semble « figé » sans processus
de test, chercher des fichiers « * 2.* » dans `build/` (le Bureau est synchronisé par iCloud).

## 30/11/2026 (Daouda) — validations, émulateurs réservés, cadran vide sur 5554

Validé par Daouda :
- réponses de la question Dhou al-hijja sans le mot « jeûne » ;
- « Demain : X » dès le matin de la veille, puis « X » à minuit ;
- « Ramadan · jour 16 · demain : bataille de Badr » : **vérifié à l'écran, ne déborde pas** (deux lignes dans la
  pastille, à l'intérieur de l'anneau) → pas d'abréviation. Règle générale si une pastille débordait un jour :
  « J16 · demain : Badr » (jour du Ramadan abrégé, nom court).
- Émulateurs réservés (CLAUDE.md) : Seli = `Wear_OS_4` sur emulator-5554 ; widgets = `Wear_OS_7` sur 5564 ; si 5554
  est occupé par une autre appli, y réinstaller Seli et son cadran. Nouveau tableau des ports : Temps visible
  5556 (et 5560), Léon 5558, Stade 5562.

**Cadran vide sur 5554** (heure et secondes seulement, lune en contour, batterie 0 %) — diagnostic, dans l'ordre :
1. Appli installée, services de complication **qui répondent** (journal WearServices : texte long, texte court,
   valeur de plage, image envoyés au cadran).
2. Cause : **défaut du moteur des cadrans de l'image Wear OS 4** (runtime 332010000, 2023). Au démarrage de la
   montre, il relit son cache de complications et échoue (`Failed to read to complication cache`,
   `ClassCastException … ComplicationData$d`) ; il ne dessine ensuite plus aucune complication, et garde la batterie
   et la lune de la première image. Reproduit avec **Bogolan** (cadrans-montres : ses 3 complications disparaissent
   aussi) ; Encre, sans complication, n'est pas touché. Supprimer ce cache (root) ou recréer le cadran (passer sur un
   autre cadran puis revenir) répare. `DO_NOT_PERSIST` sur les données de Seli n'y change rien (le moteur écrit
   quand même une entrée par emplacement) : essayé puis retiré. Ce n'est pas un bug de Seli ; sur une vraie
   montre, ce moteur est mis à jour par Google Play. Outil : `scenarios.py cadran` après chaque démarrage.
3. **Vrai défaut trouvé et corrigé** : dans l'éditeur du cadran (Personnaliser), la **pastille, la date hégirienne
   et le décor étaient impossibles à choisir** : l'éditeur de Wear OS 4 teste le rectangle entier de l'anneau
   (400 × 400) et donne le toucher au dernier emplacement déclaré. L'anneau est maintenant déclaré en premier ;
   vérifié : Seli choisi dans les 7 emplacements (prochaine prière, anneau, prière suivante, compte à rebours, jour
   spécial, date hégirienne, décor).
4. Écran « Ajoutez Seli à votre cadran » (cahier 18.1) : c'est l'écran d'aide existant, renommé (il s'appelait
   « Relier le cadran Seli ») ; carte sur Aujourd'hui quand le cadran est installé sans complication Seli active.
5. Date : la date grégorienne avait été sortie de l'emplacement pour être toujours dessinée, mais la ligne était
   alors décalée de 23 px vers la droite (remarque de Daouda : « la date n'est pas centrée ») → **retour à une seule
   ligne centrée** avec l'appli (mesuré : centre à 226 px pour 227). Sans l'appli, le repli DATE dessine la date
   grégorienne et la date hégirienne native (`ISLAMIC_UMALQURA`), coupées au point (WFF ne mélange pas deux
   calendriers dans un texte), avec jour et mois seulement (« 20 joumada ath-thania 1448 » ne tenait pas).
   Autres éléments mesurés : HH:MM, colonnes, compte à rebours, pastille, lune et décor centrés ; les secondes
   dépassent à droite (voulu, cahier 18.1) ; en bas, l'icône des pas vient du fournisseur de la montre (absente
   sur l'émulateur, d'où un côté droit plus court).
   Date grégorienne **toujours native** (demande du 30/11) : dessinée seule, centrée, hors de l'emplacement ; quand
   l'emplacement a une donnée, il la recouvre d'un cache peint comme le fond (même dégradé, invisible : écart ≤ 1/255
   aux bords ; noir en veille) et dessine la ligne complète centrée. Vérifié : avec l'appli, en veille, et après un
   redémarrage Wear OS 4 (complications vides) où seule « lun. 30 nov. » reste. Seule la date hégirienne peut alors
   disparaître.
6. Lune : `[MOON_PHASE_TYPE]` (0–7) gardé plutôt que `MOON_PHASE_POSITION` (0–27) : c'est le classement en 8 phases
   du système, une image par valeur, sans découpage maison. Les 8 images vérifiées (nouvelle → dernier croissant,
   hémisphère nord) et la phase à l'écran vérifiée à plusieurs dates (nouvelle lune le 6 février et le 8 mars 2027,
   pleine le 14 Cha'bane, dernier quartier le 30 novembre 2026).
7. Batterie : `adb emu power capacity 80` → le cadran affiche 80 %, une fois recréé. Après l'éditeur, le moteur de
   l'émulateur garde la batterie et la lune de l'aperçu (28 novembre, 100 %) jusqu'à la recréation du cadran.

Trouvé à l'écran et corrigé : le soir du 29 Cha'bane, la pastille disait « Ramadan dans 2 jours » (calcul : 30
jours) pendant que la question « Le Ramadan commence-t-il demain ? » était posée → **« Ramadan demain ? »** ; de
même le soir du 29 Ramadan → **« Aïd demain ? »** (au lieu de « Demain : Aïd al-Fitr » ou de rien).

## 30/11/2026 (nuit) — confirmation du diagnostic et validations

Validé par Daouda : `MOON_PHASE_TYPE`, « Ramadan demain ? » / « Aïd demain ? » pendant la question, pastille de Badr
sur deux lignes, écran « Ajoutez Seli à votre cadran », date native sans l'année.

Confirmation du défaut du moteur des cadrans **Wear OS 4** (même redémarrage, captures avant / après) :
- Wear OS 4 (API 33, moteur 332010000, emulator-5554) : Seli et Bogolan perdent leurs complications, « Failed to
  read to complication cache » ; la date grégorienne native de Seli reste affichée.
- Wear OS 5 (API 34, moteur 332917000, emulator-5566) : Seli et Bogolan complets après redémarrage, aucune erreur.
- Wear OS 6 (emulator-5566) : Seli complet après un démarrage à froid (instantané refusé, « starting from
  scratch ») ; adb resté « offline » sur cet émulateur : Bogolan non essayé, rien installé.
Port 5566 noté dans CLAUDE.md pour ces essais (libre, une image à la fois).

Pastille sur deux lignes : les plus longues de l'année (test de l'année) sont « 10 premiers jours de Dhou al-hijja
dans 7 jours » (47 caractères) et « Ramadan · day 16 · tomorrow: battle of Badr » (43) ; à l'écran, aucun chevauchement
avec la date ; pastille amincie de 2 px en haut et en bas : 7 px d'écart au lieu de 5.

## 01/12/2026 — fiches Play, prix, cache de la date, widget (J5)

Validé par Daouda : diagnostic du moteur des cadrans Wear OS 4, ordre de fin proposé, date grégorienne native.

Fiches Play (docs/publication.md, section 4) :
- Titre FR de l'appli : **« Seli : prière & Ramadan »** (le titre Play est limité à 30 caractères ; l'ancien en
  faisait 35). Description courte FR : « Horaires de prière sur la montre, sans réseau, et mode Ramadan
  automatique. » (75 / 80).
- Description longue FR : noms d'usage ajoutés, « Aïd al-Fitr (Korité) et Aïd al-Adha (Tabaski) ».
- Descriptions longues en texte brut, dans un bloc à copier (la Play Console n'interprète pas le Markdown ; les
  `**…**` d'avant se seraient affichés tels quels).
- Contrôle automatique : `python3 tools/seli/check_play_listing.py` (titre 30, courte 80, longue 4000, pour les
  quatre fiches ; échoue aussi s'il manque une fiche ou s'il reste du Markdown).

Prix (décision de Daouda) : **appli payante, cadran gratuit**. Le montant était laissé en blanc dans le message
(« <PRIX> € ») : **à fixer par Daouda**. Conséquences notées dans publication.md (section 5) : profil de paiement
Google avant le premier envoi ; une appli publiée gratuite ne peut plus devenir payante ; fiches du cadran qui
disent « appli Seli (payante) » ; « aucun achat » de la page de confidentialité à préciser en « aucun achat dans
l'appli » (proposition, page non modifiée).

Cache de la date (demande du 01/12 : un autre fournisseur dans l'emplacement de la date, et la veille) — essais
sur emulator-5554, captures `captures-emulateur/2026-12-01/7-date-autre-fournisseur.png` :
- Seli « Prochaine prière » : « mar. 1 déc. · Asr 14:37 · dans 2 h » ; « Prochain événement » (système) :
  « mar. 1 déc. · Aucun événement à venir » ; « Batterie » : « ven. 30 avr. · Niveau de la batterie : 80 » ;
  « Vide » : date grégorienne · date hégirienne native (« 23 dhou al qi`da »). Date grégorienne lisible partout,
  en mode normal comme en veille (aucun reste du cache).
- Texte le plus long de l'année dans cet emplacement (« Jour spécial », 47 caractères) : la ligne est coupée par la
  fin (« … ») et la date grégorienne, au début, reste lisible ; mais la ligne touchait l'anneau des deux côtés →
  **zone ramenée à 366 px**, à l'intérieur de l'anneau. Les lignes courtes (cas normal) restent centrées.

J5 — widget Wear OS 7 (01/12) : l'émulateur `Wear_OS_7` démarre enfin sur 5564 (API 37). Widget développé et essayé
dans la journée :
- Bibliothèques Google **encore en alpha** : Glance Wear 1.0.0-alpha23, Remote Compose 1.0.0-alpha24, Wear Remote
  Material3 1.0.0-alpha16 ; minSdk 28–29 : l'appli reste installable dès Wear OS 4 (vérifié sur 5554, aucun effet).
  compileSdk 37.1 déjà en place ; targetSdk inchangé (35). Aucune permission ajoutée (manifeste release vérifié).
- `SeliWidgetService` relié à la tuile par `group` (guide de migration Google) : sur une montre Wear OS 7 à widgets
  (Galaxy Watch), le widget prend la place de la tuile ; ailleurs, la tuile reste (vu sur l'émulateur, montre sans
  « hauteur partielle »).
- Contenu (cahier 2) : petit = prochaine prière (en Ramadan, l'iftar ou l'imsak) ; grand = date hégirienne et les
  six horaires, la prochaine en or avec « › », les passées atténuées ; en Ramadan « Ramadan · jour N », imsak et
  iftar ; « Aïd moubarak » le jour de l'Aïd. Toucher → l'appli.
- Pas de timeline pour les widgets : un réveil **non réveillant** à la fin de chaque créneau demande un nouveau rendu
  (vu : 12:40:17, Asr devient la prochaine sans intervention). La liste des widgets actifs est vide pour un widget
  ajouté sur l'émulateur : le réveil est donc toujours programmé sur Wear OS 7 (quelques réveils par jour, sans
  réveiller la montre), jamais sur Wear OS 4 à 6.
- Version release (R8) essayée : widgets affichés, toucher → l'appli.
- Non vu à l'écran : le Ramadan (l'image Wear OS 7 ne permet pas de changer la date) ; contenu vérifié par le test
  de l'année 1448 (8 893 créneaux, deux tailles, FR et EN).
- Risque : bibliothèques alpha ; si Google change l'API d'ici la sortie, le widget peut être retiré sans toucher au
  reste (un dossier `widget/`, un service, un réveil). À décider par Daouda : garder le widget en V1 ou le passer en
  V1.1.

## 01/12/2026 (après-midi) — compléments de Daouda

- **Prix** : appli **1,99 €** en Europe (prix de référence), cadran gratuit ; prix locaux réduits en Afrique de
  l'Ouest et au Maghreb, montants à fixer par Daouda dans la Play Console.
- **Page de confidentialité** : « aucun achat dans l'appli » / « no in-app purchases », nom français de l'appli
  « Seli : prière & Ramadan » ; republiée (dépôt apps-privacy).
- **Widget** : gardé en V1 sous condition (validé pendant le test interne ; retiré avant la production s'il plante
  ou affiche mal le Ramadan). Retrait prêt en un seul commit sur la branche `retrait-widget` (publication.md, 5 bis).
  Constat à trancher : d'après le guide de migration de Google, une Pixel Watch sous Wear OS 7 affiche la **tuile**
  à la place du widget (pas de hauteur partielle) ; la Pixel Watch 3 de Daouda validera l'absence de plantage sous
  Wear OS 7, pas l'affichage du widget (il faut une Galaxy Watch sous Wear OS 7).
- **Recherche de ville sur Wear OS 7** (signalée comme bloquante) : **pas reproduite avec les vraies touches du
  clavier**. La « boucle » venait de l'outil d'essai : `adb shell input text` écrit dans le champ sans passer par le
  clavier, qui envoie alors un texte vide, et le système revient au choix voix / clavier. Vérifié sur emulator-5564
  avec les touches : nouvel utilisateur qui **refuse la position** → « niort » → Niort (France) → méthode → écran
  Aujourd'hui à Niort ; aussi « paris », « bamako », depuis Réglages › Lieu. Ajouté : test Robolectric du retour de
  la saisie (`CitySearchInputTest` : texte du clavier → ville trouvée ; espaces, accents ; saisie vide ou annulée →
  aucune recherche) et commande `wear.py type` qui tape avec les vraies touches.

## 01/12/2026 (soir) — revue complète avant publication

Demande de Daouda : revue par des experts (UX, religion, astronomie, Android, cadran, publication), vérification de
Claude, listes « Bugs connus » (on ne publie qu'avec la liste vide) et « V1.1 », 10 points précis. Constats et
statuts : `docs/revue-2026-12-01.md` ; listes : `docs/avancement.md`.

Règles ajoutées (techniques, pas de règle métier) :
1. **Réglages versionnés** : clé `schema_version` (= 1 en V1). On ne renomme ni ne réutilise jamais une clé ; une
   clé qui change de forme = schéma + 1, étape de conversion, test dans `SettingsUpgradeTest` (qui part des réglages
   bruts de la V1 dans un vrai fichier DataStore).
2. **Numéro de version** : 1.0.0 (versionCode 10000) pour l'appli et le cadran, `MAJEUR × 10000 + MINEUR × 100 +
   CORRECTIF` ; détail dans `publication.md` 5 ter ; `VersionRuleTest`.
3. **Jamais un horaire faux en silence** : plus de fuseau de repli (ville sans fuseau sûr → « Régler »), rendu du
   widget retenté et journalisé, recalcul des surfaces étape par étape (les réveils d'abord).
4. **Typographie française** : espace insécable U+00A0 avant « : ; ! ? » et dans « » (pas U+202F, absente de la
   police du cadran) ; `FrenchTypographyTest`.
5. **Permissions** : `tools/seli/check_permissions.py` contrôle le manifeste fusionné de publication (5 permissions du
   cahier + la permission interne d'androidx.core) ; à lancer avant chaque envoi.
6. **Voyage** : en position automatique, la position est relue dès que le fuseau de la montre a changé ; avec une
   ville choisie dans un autre fuseau, l'écran Aujourd'hui dit « Horaires à l'heure de Paris (UTC+1) ».

Choix faits pendant les correctifs, **à confirmer par Daouda** (BC29) : jour polaire dont l'Asr tombe hors de la
journée traité comme un jour sans horaires ; « Pas encore annoncé » après le Chourouq = plus de question pour cette
veille.

## 01/12/2026 (nuit) — décisions de Daouda sur la revue

Organisation : le travail de la recette se fait sur la branche **`recette-1.0`** ; `main` n'est mis à jour qu'après
la validation de Daouda ; la branche `retrait-widget` n'est pas touchée (règle notée dans `CLAUDE.md`).

1. **BC26 — numéro du jour de Ramadan** : il change **au Fajr**. Le soir de la veille du 1er jour, la pastille dit
   « Ramadan demain » (« Ramadan demain ? » le 29 Cha'bane, tant que le mois n'est pas confirmé), plus « jour 1 ».
   « Jour 1 » n'apparaît qu'une journée (du Fajr du 1er jour au Fajr du 2e).
   *Détail choisi par Claude, à confirmer* : de minuit au Fajr du 1er jour, la pastille dit « Ramadan » sans numéro
   (« demain » serait faux après minuit, et le jeûne n'a pas commencé).
2. **BC27 — 12 h** : AM/PM gardé partout. Cadran : heure sans zéro initial (« 9:00 ») et un petit AM/PM sous les
   secondes. Colonnes, tuile, widget et complications : « 5:53 AM » avec AM/PM plus petit juste après l'heure, pour
   que « 12:53 PM » tienne dans la colonne sans toucher l'autre ni l'anneau ; vérifié au pire cas (« 12:53 PM » dans
   les deux colonnes, en anglais) avec une capture.
3. **BC28 — Maroc** : pas de +5 min de mémoire. Comparer avec le calendrier officiel du ministère des Habous (comme
   pour Niort) ; si l'écart se confirme, l'ajouter aux ajustements par défaut de la méthode Maroc, source citée
   dans le test.
4. **BC29** : (a) jour polaire dont la formule de l'Asr sort de la journée → **Asr estimé (≈)** avec le texte des
   hautes latitudes, plutôt qu'aucun horaire ; (b) « Pas encore annoncé » après le Chourouq : **validé tel quel**.
5. **Question de la veille** (Q1) : posée **après l'Icha** (plus au Maghrib) ; si « Pas encore annoncé », relancée le
   lendemain matin.
6. **Anglais** (Q2) : « Battle of Badr » (majuscule) et « Makkah » partout ; glossaire mis à jour.
7. **Après l'Icha** (Q3) : la tuile et l'écran Aujourd'hui passent au lendemain, avec un titre « Demain » visible.
8. **6 jours de Chawwal** (Q4) : restent au niveau « tous » seulement.
9. **Play** : retirer la Guinée et la Mauritanie de la liste des pays du cadran (achat de l'appli impossible) ;
   préparer la capture carrée de l'appli et l'icône ronde du cadran.

Mise en œuvre (01/12/2026, nuit, branche `recette-1.0`) :
- **BC28** : calendrier officiel des Habous pour Casablanca (code 58) récupéré sur habous.gov.ma (octobre et
  novembre 2026, en ligne) et sur les copies de la Wayback Machine des pages officielles (2022, 2024, 2025) : 155
  jours. Avec 19° / 17° seuls, écarts constants : Dhohr +5 (5 à 6), Maghrib +5 (4 à 5), Chourouq −3 (−3 à −4) ;
  Fajr, Asr, Icha à 1 min. Ajoutés à la méthode « Maroc » (Chourouq −3, Dhohr +5, Maghrib +5), qui passe
  « vérifiée » ; `HabousCasablancaTest` (source dans le test, table dans `reference/casablanca-habous.json`).
- **BC29 (a)** : l'Asr estimé garde la même place dans l'après-midi (entre Dhohr et Maghrib) qu'à la latitude la
  plus proche, vers l'équateur, où la formule de l'ombre donne une heure valable.
- **BC27** : les complications restent du texte simple « 5:53 PM » (c'est le cadran qui les affiche qui choisit la
  police) ; le cadran Seli écrit lui-même l'AM/PM plus petit.
- **Essais demandés** : widget sur emulator-5562 (fermé après usage) ; voyage en position automatique (deux défauts
  trouvés et corrigés, BC31 ; un choix à faire, BC32) ; ordre des réveils avec une erreur de l'affichage simulée
  (`SurfaceRefreshTest`) ; tuile à 1,3 (coupée, corrigée : BC30).

## 01/12/2026 (nuit, suite) — décisions de Daouda sur les questions restantes

1. **BC32 — voyage sans position fraîche** : proposition validée. Tant que la position n'est pas relue après un
   changement de fuseau, l'appli garde le fuseau du lieu d'avant et affiche la note existante « Horaires à l'heure
   de <ville> (UTC±x) », avec à côté un bouton « Actualiser la position » qui relance la lecture. La règle du cahier
   (5 : « fuseau = fuseau de la montre ») s'applique dès que la position a été relue.
2. **Q3, 4, 6, 7, 8, 10** : propositions de Claude validées telles quelles (voir `avancement.md`).
3. **Q11 — arrondis prudents** : Maghrib (donc iftar) à la minute **supérieure** ; Fajr (donc imsak) à la minute
   **inférieure** ; les autres prières inchangées (minute la plus proche). Tests de référence relancés ensuite
   (Niort / Mawaqit, Casablanca / Habous) ; ajustements par défaut réajustés s'ils dérivent, et documentés.
4. **Q12** : le compte Play « DAOUDA BENGALY » a été créé avant 2023 ; la règle des 12 testeurs / 14 jours ne
   devrait pas s'appliquer (vérification par Daouda dans la Console).
5. **Q16** : validé : « Ramadan » sans numéro de minuit au Fajr du 1er jour.
6. **Q17** : le widget passe lui aussi au lendemain après l'Icha, avec le titre « Demain ».
7. **Q18** : validé : Chourouq −3 min au Maroc.
8. **Q19** : validé : 4 lignes sur la tuile en texte agrandi.

Mise en œuvre (01/12/2026, nuit, suite) :
- **BC32** : le fuseau enregistré fait foi (plus de « fuseau de la montre » imposé à l'affichage) ; il passe à celui
  de la montre quand la position est relue (déplacement ou non). Bouton « Actualiser la position » sous la note.
- **Q11** : Adhan calcule à la seconde (`Rounding.NONE`), Seli arrondit : Fajr à la minute inférieure, Maghrib à la
  minute supérieure, Icha à intervalle (Umm al-Qura, Qatar) à la minute supérieure pour rester à 90 (120) min du
  Maghrib affiché, les autres comme la méthode. Références : Niort, Maghrib égal ou +1 min (176 jours sur 365), Fajr
  égal ou −1 min (186) ; Casablanca, Maghrib égal ou +1 (109 sur 155), Fajr égal ou −1 (40). Dérive d'une
  demi-minute en moyenne : **ajustements par défaut inchangés** (Maroc +5 au Maghrib gardé : à +4, l'iftar
  tomberait 1 min avant l'heure officielle sur 46 jours). Les tests vérifient : Maghrib jamais avant la référence,
  Fajr jamais après.
- **Trouvé pendant les essais (BC33)** : écran Aujourd'hui ouvert pendant un changement d'heure ou de fuseau : mis à
  jour tout de suite (au lieu d'attendre la minute suivante).


## 02/12/2026 — décisions de Daouda sur la revue du 02/12

1. **BC53 — formes courtes de la complication « Jour spécial »** (SHORT_TEXT : texte ≤ 7 caractères + titre) :
   Nouvel an : « An 1449 » / « Yr 1449 », titre « Nouvel » / « New » ; 10 premiers jours de Dhou al-hijja :
   « 10 jours » / « 10 days », titre « Dhul-hij. » ; 6 jours de Chawwal : « 6 jours » / « 6 days », titre
   « Chawwal » / « Shawwal » ; Mi-Cha'bane : « ½ Chab. » / « ½ Shab. » ; Jours blancs : « Blanc » / « White », titre
   « Jour » / « Day » ; Aïd al-Fitr / al-Adha : « Fitr » / « Adha », titre « Aïd » / « Eid » ; Ramadan jour N :
   « Ram. N » ; nuits impaires et nuit du 27 : « Nuit 27 » / « Night 27 », titre « Ce soir » / « Tonight » ;
   « Demain : X » → forme courte de X, titre « Demain » / « Tmrw » ; rappel « X dans N jours » → forme courte de X,
   titre « J-N » / « D-N » ; Achoura, Arafat, Badr, Mawlid, Isra, Magal, Tachriq : tels quels.
2. **BC54 — mois courts** : Mouh. / Muh., Safar, Rabi' I, Rabi' II, Joum. I / Jum. I, Joum. II / Jum. II, Rajab,
   Chab. / Sha'b., Ramadan, Chaw. / Shaw., Dhul-qi. / Dhul-Q., Dhul-hij. / Dhul-H.
   Toutes ces formes courtes vont au glossaire (section « formes courtes »), avec « nuit 27 », « J16 », « Badr » (Q3).
   Chaque forme est vérifiée sur au moins deux cadrans système (rien de tronqué).
3. **Q2** : « Prière d'après » / « Prayer after next » (au lieu de « Prière suivante »).
4. **Q4** : minuscule après « : », sauf nom propre (« Demain : jeûne du lundi »).
5. **Q5** : notification du Maghrib en Ramadan titrée « Iftar ».
6. **Q6** : garder « 14 Ramadan » à côté de « jour 13 » le soir.
7. **Q7** : Umm al-Qura : Icha calculée depuis le Maghrib affiché (ajusté).
8. **Q8** : borner les ajustements pour garder l'ordre des prières : jamais de journée vide à cause d'un réglage.
9. **Q9** : voulu ; dans Réglages, à côté du décalage : « Sans effet ce mois-ci : réponse du <date> ».
10. **Q10** : pas de notification ; la tuile affiche « Horaires de <ville> (UTC±x) » tant que la position n'est pas relue.
11. **Q11** : garder « Jour N » en Ramadan même avec « Jours spéciaux : Aucun ».
12. **Q12** : proposer l'heure exacte en fin d'accueil si les rappels sont actifs.
13. **Règle « pas de bug en V1 »** : à corriger, pas à reporter : la date hégirienne qui bascule trop tôt quand le
    Maghrib tombe après minuit (au-delà de 60°) ; la double vibration des soirs de veille, avec une heure injectable
    (`Clock`) et un test.
14. **Tuile sur petit écran** : créer un AVD « Wear OS Small Round » (192 dp) sur un port libre noté dans `CLAUDE.md`,
    y essayer la tuile (pas le widget), puis le fermer.

Mise en œuvre (03/12/2026, branche `recette-1.0`) :
- **BC53 / BC54** : formes courtes dans les ressources (`short_*`, `hijri_months_tiny`) et au glossaire ; vérifiées sur
  les cadrans système Classica et Numérique d'emulator-5554 (22 dates, tous les jours spéciaux et les 12 mois : rien de
  tronqué). Utilita, qui met titre et texte sur une ligne, en tronque cinq : question posée (`avancement.md`).
  Choix de Claude, à valider : jeûne du lundi / du jeudi « Lundi » / « Jeudi », titre « Jeûne » ; Tassou'a tel quel.
- **Q9** : la date affichée est celle du début du mois noté (« réponse du lundi 8 février »).
- **Q10** : en voyage, « Horaires de Paris (UTC+1) » remplace le nom de la ville (et « Demain ») en titre de la tuile.
- **Q8** : une prière placée par les ajustements avant la précédente est repoussée d'une minute après elle ; la
  journée n'est sans horaires que si l'Icha passe alors le Fajr du lendemain (bord du soleil de minuit).
- **Maghrib après minuit** : jusqu'à ce Maghrib, date hégirienne, pastille et jeûne restent ceux de la veille ; les
  listes gardent la date civile.
- **Double vibration** : `Reminders.clock` (heure injectable) et `EveEveningTest`.
- **Petit écran** : AVD `Wear_OS_Small_Round` (384 px, 320 dpi = 192 dp) sur le port 5568 ; la tuile y passe en quatre
  lignes quand la hauteur utile (hauteur ÷ taille du texte) est sous 210 dp.

## 03/12/2026 — décisions de Daouda sur les questions du 03/12

1. **Utilita** (titre et texte sur une ligne) : pas d'icône dans les complications courtes (elle cacherait « Demain » /
   « J-N » et ferait lire la veille comme le jour même). On accepte la troncature du titre, mais : 10 premiers jours de
   Dhou al-hijja « 10 j. » / « 10 d. », titre « Dhul-hij. » ; Tassou'a : forme courte « Tassoua » / « Tasu'a »
   (glossaire). Ces deux formes sont revérifiées sur Classica, Numérique et Utilita.
2. **Jeûne du lundi / du jeudi** : « Lundi » / « Jeudi » validés en français ; en anglais « Mon. » / « Thu. », titre
   « Fast ».
3. **Note du décalage hégirien** avec la date du début du mois noté : validée.
4. **Tuile en voyage** : « Demain : X » reste prioritaire ; « Horaires de <ville> (UTC±x) » passe sur la dernière
   ligne, visible aussi sur le petit écran (192 dp). Test « voyage la veille d'un jour spécial ».

Mise en œuvre (03/12/2026, branche `recette-1.0`) :
- Formes courtes : `short_dhul_hijja_ten`, `short_tasua`, `short_monday`, `short_thursday` ; tests dans
  `ShortBadgeTest` (« formes courtes du 03-12 »).
- Tuile : le titre reste la ville ou « Demain » (et l'en-tête de Ramadan « J16 · demain : Badr ») ; la note de voyage
  est la dernière ligne, en taille normale, en texte agrandi et sur petit écran. Hors Ramadan, la tuile ne montre pas
  la pastille : « Demain » y est le titre seul. Tests dans `TileAfterIshaTest` (« voyage - Horaires de la ville sur la
  dernière ligne », « voyage la veille d'un jour spécial - Demain reste prioritaire » : veille du Ramadan après l'Icha,
  veille de Badr au Maghrib du 16 Ramadan ; 227 et 192 dp).
- Essais sur emulator-5554 (227 dp) et l'AVD 192 dp : sous la grille, la note sortait de l'écran ; sur petit écran, sa
  2e ligne était coupée. En voyage, la liste passe donc en lignes à partir du prochain moment (quatre, trois sur petit
  écran ou texte agrandi), la date hégirienne laisse sa place hors Ramadan, la note tient sur deux lignes au plus
  (vérifié avec « Paris » et « Ouagadougou »). La journée complète reste dans l'appli.
- Revérification sur Classica, Numérique et Utilita : « 10 j. », « J-2 Tassoua », « Tassoua » complets partout ; sur
  Utilita, la veille (« Demain » + nom de 6-7 lettres) coupe la dernière lettre du texte : question posée
  (`avancement.md`).

## 03/12/2026 (soir) — retours de recette de Daouda sur le cadran et les outils

Décisions de Daouda :
1. **Batterie** : la pile suit le texte, au même écart (≈ 6 px) pour 1, 2 ou 3 chiffres.
2. **Icône des pas** : si le fournisseur système `STEP_COUNT` n'en donne pas, proposer la nôtre, sans casser le cas
   d'un autre élément dans l'emplacement.
3. **Toucher** : seuls les colonnes, la pastille et l'anneau ouvrent Seli ; l'heure ne fait rien ; chaque
   emplacement garde sa propre action.
4. **Anneau** : nom clair dans l'éditeur, « Anneau · progression vers la prière » (« Ring · progress to the prayer »).
5. **Ligne des dates** : date native en forme courte, centrée, loin de l'anneau ; emplacement « Vide » → date
   grégorienne seule, centrée. Sans l'appli : lever du soleil centré avec son étiquette, « Installez l'appli Seli pour
   les horaires de prière », anneau masqué ou utile.
6. **AM/PM du cadran** : plus petit (≈ 60 % des secondes), crème atténuée, aligné sur le bas des grands chiffres, à la
   même place avec ou sans secondes ; repli du lever du soleil « 8:28 AM » avec AM plus petit.
7. **`scenarios.py cadran`** : garder l'exemplaire actif du cadran, ou au moins avertir et dire de supprimer l'ancien.
8. **Tuile** : commande `scenarios.py tuile` ; l'ajout à la main se vérifie sur la vraie montre ; texte agrandi en
   quatre lignes validé.

Mise en œuvre (03-04/12/2026, branche `recette-1.0`) :
- **Batterie** : texte aligné à droite contre le séparateur, pile placée par une expression sur le nombre de chiffres
  (chasses de Hanken Grotesk Regular 20 : chiffre 11 px, espace 5, « % » 15). Captures à 5, 80 et 100 % sur Wear OS 4
  et 6, avec et sans l'appli.
- **Pas** : le fournisseur `STEP_COUNT` n'envoie pas d'icône (Wear OS 4 et 6 : posé dans la colonne de gauche, qui
  dessine l'icône des autres fournisseurs, il n'en montre aucune). Proposition, à valider : le cadran dessine des
  empreintes vertes quand le titre est « Pas » / « Steps » ; un autre élément garde son icône.
- **Toucher** : deux zones neutres sans action (heure, lune ; un 9e emplacement est refusé par WFF v1, 8 au plus) ;
  la batterie ouvre l'état de la batterie (choix de Claude, à valider : avant, elle ouvrait Seli par la zone de
  l'anneau) ; pastille, compte à rebours et date ramenés à leur zone (leur rectangle de 450 px prenait les touchers de
  l'anneau sur Wear OS 4). Vérifié sur Wear OS 4 et 6 (13 points touchés). L'espace de 8 px entre les colonnes ouvre
  Seli (colonne de gauche).
- **Anneau** : aucun écart trouvé. `RingProgressTest` rejoue chaque réglage de l'appli un par un (méthodes, Asr,
  hautes latitudes, ajustements, décalage hégirien, Arafat, mode Ramadan, imsak, jours spéciaux, jeûne lundi/jeudi,
  rappels, question de la veille) à 22:00 et dans la journée, hors Ramadan et en Ramadan : la part envoyée au cadran
  est celle attendue (à Niort le 03/12 à 22:00, environ 27 %). Le cadran n'a qu'un réglage (secondes), sans effet sur
  l'anneau ; capture de 23:13 juste (37 %). Cause la plus probable des « 3/4 » : une autre jauge dans l'emplacement de
  l'anneau (possible depuis les sept emplacements), par exemple la batterie à 80 % (≈ 290°). Nom de l'emplacement
  changé.
- **Anneau, signalement dans l'appli** : pas fait, proposition à valider (`avancement.md`, questions du 04/12).
- **Ligne des dates** : forme courte native « jeu. 3 déc. · 23 joum. tha. 1448 » (hégirien natif Umm al-Qura, point
  fixe au centre) ; « Vide » → « jeu. 3 déc. » seul, centré. Wear OS distingue « Vide » de « appli absente » : sans
  l'appli, l'emplacement prend le repli système `DATE` (forme native) ; « Vide » n'envoie rien.
- **Sans l'appli** : « Lever du soleil » / « Coucher du soleil » au-dessus de l'heure, centrés (choix de Claude : sur
  deux lignes plutôt qu'une), message « Installez l'appli Seli pour les horaires de prière » / « Install the Seli app
  for prayer times » (texte anglais de Claude, à valider), anneau masqué (piste comprise).
- **AM/PM** : 19 px, crème à 65 %, bas des lettres à 248 px (bas des chiffres 249 px), même place avec ou sans
  secondes ; heure d'un emplacement « 8:28AM » (fournisseur système) lue comme « 8:28 AM ».
- **`scenarios.py cadran`** : `set-watchface` revient toujours sur le premier exemplaire, même avec un `favoriteId`
  (essai du 03/12). Le script lit les exemplaires (base des favoris, root) et l'actif ; si l'actif n'est pas le
  premier, il n'y touche pas et dit comment supprimer l'ancien.
- **`scenarios.py tuile`** : `add-tile` puis `show-tile` ; `tuile retirer` retire toutes les tuiles Seli.
- **Non-régression** (04/12) : cadran à 0 au linter, validateur officiel PASSED (184 expressions) ; 261 tests et Lint
  de l'appli verts ; les 22 scénarios datés de `scenarios.py` capturés sur emulator-5554
  (`captures-emulateur/2026-12-03/recette/non-regression/`), sans écart.

## 04/12/2026 — réponses de Daouda aux questions du 04/12 (retours de recette du 03/12)

1. **Anneau, signalement dans l'appli (4c)** : non. Pas d'élément Seli dédié à l'anneau ni d'alerte dans l'appli ; le
   nom « Anneau · progression vers la prière » suffit (choix de l'utilisateur, pas un bug). Point fermé.
2. **Batterie à 100 % sur un nouveau cadran (7)** : fermé. Probablement la batterie de l'émulateur restée à 100 %
   (la commande « batterie 80 » n'avait pas été lancée). À revérifier sur la vraie montre (`recette.md`, section 11).
3. **Wear OS 6, cadran neuf vide jusqu'à l'ouverture de l'appli** : à ne pas laisser. Chercher la cause ; dans tous les
   cas, entre l'installation et le premier lancement de l'appli (ou tant que l'onboarding n'est pas fait), le cadran
   montre au moins l'heure, la date et « Ouvrez Seli pour configurer » / « Open Seli to set up ». À vérifier aussi au
   test interne.
4. **Décor du bas** (soleil / étoile, croissant ; emplacement `slot_decor`) : même marge avec l'anneau que la lune en
   haut (mesurée en px) et un espace net avec la ligne batterie · pas ; vérifié en Ramadan et hors Ramadan, batterie à
   100 %, sur Wear OS 4 et 6 ; planche avant / après.
5. **Choix de Claude validés** : empreintes des pas ; toucher la batterie ouvre l'état de la batterie ; étiquette
   « Lever du soleil » ; « Install the Seli app for prayer times ».

Mise en œuvre (04/12/2026, branche `recette-1.0`) :
- **Cause du cadran vide (Wear OS 6)** : une appli fraîchement installée est « arrêtée » (`stopped=true
  notLaunched=true`) jusqu'à sa première ouverture. Wear OS 6 ne relie pas les fournisseurs d'une appli dans cet état :
  un exemplaire du cadran créé alors reçoit « sans source » (NO_DATA) dans ses sept emplacements Seli, **sans même les
  replis système** (date, lever du soleil), et WFF ne dessine rien pour NO_DATA. Il se rétablit seul à la première
  ouverture de l'appli, sans reposer le cadran. Un arrêt forcé d'une appli déjà ouverte ne le reproduit pas. Wear OS 4
  relie l'appli jamais lancée (ce qui la sort de cet état). Ce n'est donc pas l'outil de debug : une appli installée
  depuis Play est dans le même état, d'où la vérification au test interne. Sur Wear OS 6, une appli désinstallée après
  coup et une colonne réglée sur « Vide » donnent aussi NO_DATA (essais du 04/12).
- **Seli pas encore réglé** : les fournisseurs envoient déjà « Régler », titre « Seli » ; le cadran le reconnaît au
  titre et n'affiche plus « Régler » partout. Il montre l'heure, la date (repli natif « ven. 4 déc. · 24 joum. tha.
  1448 ») et « Ouvrez Seli pour configurer » sur la ligne du compte à rebours ; ni anneau, ni colonnes, ni pastille.
  Vu sur Wear OS 4 (appli jamais lancée, puis onboarding pas fait) et sur Wear OS 6 (après la première ouverture).
- **Aucune donnée (NO_DATA)** : le message est dessiné hors des emplacements, sous la colonne de gauche et le compte
  à rebours ; chacun des deux le recouvre d'un cache peint comme le fond dès qu'il a une donnée (même principe que la
  date). Le cadran ne distingue pas « appli jamais ouverte » de « appli désinstallée après coup » : le texte couvre les
  deux, « Ouvrez ou installez Seli » / « Open or install Seli » (choix de Claude, à valider). Colonne de gauche
  « Vide » : le compte à rebours cache le message, et inversement.
- **Décor** : mesuré sur capture (454 px), anneau → halo de la lune 10 px ; décor → anneau 15 px avant, 10 px après
  (le décor descend de 5 px) ; ligne batterie · pas → décor 3 px avant, 11 px après (la ligne monte de 3 px). Le
  croissant du Ramadan, au bas arrondi, finissait 1 px plus bas que la pointe de l'étoile : son dessin remonte de 1 px
  (`decor_ramadan.xml`), 10 px aussi. Sur Wear OS 6 émulé, l'indicateur système (montre sans téléphone) recouvre le
  bas du décor (comportement normal, voir l'entrée du 04/12 au soir).
- **Non-régression** (04/12) : cadran à 0 au linter, validateur officiel PASSED (212 expressions) ; 261 tests et Lint
  de l'appli verts ; les 22 scénarios datés capturés sur emulator-5554 (`captures-emulateur/2026-12-04/non-regression/`)
  identiques à ceux du 03/12, hors décor et ligne du bas ; cadran sans l'appli (Wear OS 4) inchangé.

## 04/12/2026 (soir) — réponses de Daouda aux questions 6 et 7

1. **Message « aucune donnée » (Q6)** : on garde « Ouvrez ou installez Seli » / « Open or install Seli ».
2. **Cadran posé avant l'appli (Q7)** : le repli dit désormais « Ouvrez ou installez l'appli Seli pour les horaires de
   prière » / « Open or install the Seli app for prayer times » (il reste affiché une fois Seli installé, tant qu'on n'a
   pas remis les éléments Seli).
3. **Indicateur système « sans téléphone » sur le décor (Wear OS 6)** : accepté. Le système le dessine sur tous les
   cadrans ; retiré de la liste V1.1, noté dans `recette.md` comme comportement normal.

Mise en œuvre (04/12/2026, soir) :
- Texte du repli (`install_app`, Hanken 15, zone de 230 px) : deux lignes, coupées après « Seli » (FR, 198 px au plus)
  et après « for » (EN, 204 px au plus) ; la seconde finit à 6 px de la ligne batterie · pas. Vu sur Wear OS 6 en
  anglais (variante « -- » sans position, actif et veille) et sur Wear OS 4 en français (variante avec le lever du
  soleil, actif ; en veille le message est masqué, comme avant). La langue de ces émulateurs suit celle du téléphone
  et ne se change pas : le français sur Wear OS 6 et l'anglais sur Wear OS 4 sont vérifiés par la mesure des polices.
- Contrôles : cadran à 0 au linter, validateur officiel PASSED ; non-régression rapide sur emulator-5554.

## 05/12/2026 — recette du 04/12 au soir (sections 4 à 9)

Décisions de Daouda (message du 04/12 au soir) et mise en œuvre :

1. **Voyage, décision A (BC32)** : les horaires sont ceux de la **ville**, à son heure, et l'étiquette donne le décalage
   de la ville (« UTC+1 » pour Niort, « UTC+0 » pour Bamako, jamais « UTC » seul). Même règle partout : appli, tuile,
   cadran, complications, rappels. Cause du défaut : en position automatique, une relecture sans déplacement copiait le
   fuseau de la montre dans le lieu (Niort à l'heure de Bamako). Le fuseau d'un lieu est désormais celui de la ville la
   plus proche de l'index (300 km au plus), jamais celui de la montre. L'étiquette tardait : à l'annonce d'un changement
   de fuseau, le fuseau du processus est encore l'ancien ; celui de l'annonce est appliqué tout de suite. Le réveil de
   minuit vise le premier des deux minuits (montre, ville).
2. **Carte « Vous avez changé de fuseau horaire (UTC±x). Mettre à jour votre ville ? »** en haut d'Aujourd'hui, pour
   une ville par position ou choisie, avec [Utiliser ma position] [Choisir une ville] [Garder <ville>] ; « Garder »
   la masque jusqu'au prochain changement de fuseau (fuseau accepté gardé dans les réglages). Choix de Claude, à
   valider : en position automatique, la relecture automatique à l'ouverture est gardée ; la carte disparaît d'elle-même
   si le lieu trouvé a l'heure de la montre, et reste si l'on est au même endroit avec un autre fuseau.
   Aussi : localisation coupée → « Localisation désactivée : activez-la ou choisissez une ville. » avec l'accès à la
   liste des villes ; toucher une ville après « position introuvable » ramène à Aujourd'hui ; « Recherche de la
   position… » aboutit ou échoue en 25 s au plus (temps partagé entre les fournisseurs).
3. **Arrondis** : une prière n'est jamais affichée avant l'heure officielle. Dhohr, Asr, Maghrib et Icha à la minute
   supérieure, Fajr (et Imsak) à la minute inférieure ; le Chourouq garde l'arrondi de la méthode. Méthode Maroc :
   Asr +1 (comme les Habous). Vérifié sur six mois des Habous (Casablanca, dont décembre 2026 ajouté à la référence) et
   sur un an de Mawaqit ACMDS (Niort, ajustements Fajr −4, Dhohr +5, Maghrib +3, Icha +5).
   **Question pour Daouda** : à Niort, l'Asr de la mosquée s'écarte du calcul selon la saison (+3 min en février-mars,
   −2 min de septembre à novembre) ; un ajustement Asr +2 le mettrait 4 à 5 min en retard l'hiver. On le laisse à 0 ?
4. **Batterie du cadran figée à 100 %** : deux causes, toutes deux du moteur de cadrans de Wear OS 4, aucune dans le
   cadran : (a) un **recul de l'horloge** (retour d'un scénario daté à l'heure réelle) fige batterie, lune et parfois la
   colonne de gauche ; (b) le **simple passage par l'éditeur** du cadran (appui long › crayon, puis retour, sans rien
   changer) laisse au cadran les valeurs de l'aperçu de l'éditeur (lundi 28 décembre) : batterie 100 %, lune presque
   pleine et mois hégirien natif 07 au lieu de 06. Ni la veille, ni le chargeur, ni un changement de niveau ne les
   rétablissent ; reposer le cadran (écran allumé) les rétablit. L'outil de scénarios repose le cadran après chaque
   changement d'heure et dans « cadran » (écran réveillé d'abord). Essais du 05/12 sur emulator-5554. **Wear OS 6
   (emulator-5566) n'a pas ce défaut** : batterie juste à 100, 80 et 5 %, et juste après un passage par l'éditeur.
   Limite de Wear OS 4, notée dans `recette.md` (comment reposer le cadran).
5. **Ligne des dates avec la date du système** : « sam. 5 déc. · 25/06/1448 », centrée (écart mesuré 0 à 2 px sur
   quatre dates, contre 15 à 23 px avant). WFF v1 ne sait ni mélanger deux calendriers dans un texte ni mesurer un texte
   hors de son PartText : une forme « Joum. II » (lisible par subText, essai du 05/12) aurait une largeur inconnue de
   l'autre moitié de la ligne. Le mois en chiffres, jour sur deux chiffres, donne à la date hégirienne une largeur
   constante ; la largeur de la date grégorienne est calculée d'après les chasses de la police (FR et EN ; autres
   langues : 9,5 px par caractère). « Vide » = date grégorienne seule, inchangé. Vu en anglais sur Wear OS 6 (écart
   0,5 px) et sur le petit écran (« Sat 5 Dec · 25/06/1448 »).
6. **Écrans d'avant l'appli** : le message monte au centre, sous l'heure, à la place des deux colonnes, sur deux lignes
   en 23 px (« Ouvrez Seli / pour configurer », « Ouvrez ou / installez Seli » ; EN « Open Seli / to set up », « Open or
   install / Seli ») ; le repli « sans l'appli » passe de 15 à 17 px. WFF ne coupe pas sur « \n » (il dessine une
   case) : la coupure se fait par la largeur du texte (180 px) et des espaces insécables. Le toucher ouvre Seli (cible
   = nom du paquet ; avec « paquet/activité », Play Store s'ouvrait) ; Seli absente, Play Store. Un emplacement sans
   donnée garde le toucher des éléments dessinés sous lui : la zone tactile est déclarée après les emplacements.
   **Choix de Claude, à valider** : cette zone couvre les deux colonnes (80 px sous l'heure) en permanence ; avec les
   fournisseurs de Seli c'est la même action, mais un autre fournisseur posé dans une colonne ouvre Seli au toucher.
   Vérifié : 3 états × actif / veille en français (emulator-5554) et en anglais (petit écran 192 dp, emulator-5568),
   et sur Wear OS 6 ; rien de coupé. Limites : (a) sur Wear OS 6, une colonne de gauche « Vide » arrive comme NO_DATA
   et laisse voir la moitié gauche du message « sans donnée » (la colonne de droite cache sa part) ; (b) appli
   désinstallée après coup (Wear OS 4, petit écran) : le toucher du message ne fait rien (le cadran posé sans l'appli,
   lui, ouvre Play Store).
7. **Prière d'après** (emplacement court) : nom en titre, icône soleil le jour (Chourouq, Dhohr, Asr), croissant le
   reste du temps (Fajr, Maghrib, Icha, Imsak, Iftar). Choix de Claude pour la répartition jour / nuit, à valider.
8. **Date hégirienne courte** : croissant ; « 5 Safar » quand jour et mois tiennent en 7 caractères, sinon le jour
   seul ; le mois toujours en titre (« Joum. II »).
9. **Jour spécial, décision C, jamais vide** : pendant la fenêtre d'annonce (7 jours, 14 pour le Ramadan) et le jour
   même, l'annonce avec les formes courtes validées le 02/12 ; le reste du temps, la date hégirienne courte avec le
   croissant (emplacement long : « 25 Joumada II 1448 »). Le cadran Seli n'en dessine pas de pastille (titre de quatre
   espaces sans chasse, comme les marques de couleur).
10. **Aperçus de l'éditeur** : formes courtes dans les emplacements courts (« Blanc », titre « Jour » au lieu de
    « Jours blancs », coupé sur Bogolan) ; un test vérifie que chaque aperçu court tient en 7 caractères.
    Points 7 à 10 vus sur Bogolan, Classica, Numérique et Utilita en français (emulator-5554) et sur Classica, Numérique
    et Utilita en anglais (petit écran ; Bogolan n'y est pas installé), le 5 décembre et le 27 janvier 2027 (« J-12 /
    Ramadan »). Rien de coupé sur Bogolan, Classica et Numérique. **Questions pour Daouda** : (a) **Utilita** met titre
    et texte sur une seule ligne d'environ 9 caractères : « J-12 Ramadan » devient « J-… RAMADAN », coupé au bord, et
    l'aperçu « JOUR BLANC » déborde de 3 px ; c'est la mise en page du cadran, Seli ne peut pas la connaître. Une icône
    réglerait la place (Utilita montre alors icône + texte) mais ferait perdre « J-12 » / « Demain » sur Utilita ;
    on garde ainsi ? (b) **Bogolan** ne montre que le texte des emplacements courts : « Ramadan » sans « J-12 » ;
    à revoir dans le dépôt des cadrans si besoin. (c) En anglais, l'aperçu se lit « DAY / WHITE » (titre au-dessus du
    texte), forme courte validée le 02/12 : la garder ?
11. **Écran « 7 jours »** : les six heures sur deux colonnes (Fajr · Chourouq, Dhohr · Asr, Maghrib · Icha) ; une
    prière par ligne en texte agrandi (inchangé). Vu en français (grand écran) et en anglais (petit écran, heures en
    12 h), texte 1.0 et 1.3 : rien de coupé.
12. **Nom du mois hégirien** : la forme courte du glossaire partout, appli comprise (« 25 Joumada II 1448 » ; l'appli
    écrivait « Joumada ath-thania »). Glossaire mis à jour.
13. **Réglages › Ajustements** : résumé « Fajr −4, Dhohr +5, Maghrib +3, Icha +5 », dans l'ordre de la journée, sans
    « min », avec le vrai signe moins (U+2212), sur autant de lignes qu'il faut (jamais de « … »).
14. **Émulateurs** : toujours lancés en ligne de commande avec `-port` (le bouton ▶ d'Android Studio avait pris 5556) ;
    `Wear_OS_Small_Round` recréé le 04/12. CLAUDE.md mis à jour.

Contrôles de fin (05/12/2026) : 272 tests et Lint de l'appli verts ; cadran à 0 au linter, validateur officiel PASSED
(252 expressions) ; les 22 scénarios datés capturés sur emulator-5554 (`captures-emulateur/2026-12-05/non-regression/`)
identiques à ceux du 04/12, hors écarts attendus : Dhohr, Asr, Maghrib et Icha d'une minute plus tard quand l'arrondi
le demande (point 3), batterie réelle (73 %) au lieu de 100 % figé (point 4), heures en 24 h (réglage de l'émulateur).

## 05/12/2026 (soir) — réponses de Daouda aux questions de la recette du 04/12 au soir

1. **Asr de Niort** : ajustement Asr laissé à 0 (d'accord).
2. **Carte « Vous avez changé de fuseau horaire »** : non au choix de Claude. La carte paraît dans les deux modes
   (position automatique et ville choisie), avec [Utiliser ma position] [Choisir une ville] [Garder <ville>], et
   **aucune relecture automatique** : l'utilisateur décide. Mis en œuvre : après un changement de fuseau, rien n'est
   relu, et la relecture des 6 h attend aussi la réponse ; « Utiliser ma position » demande une position fraîche
   (celle de la ville de départ pourrait encore être en mémoire). Après « Garder », la relecture des 6 h reprend.
3. **Ligne des dates avec la date du système** : non au mois en chiffres (« 25/06/1448 »). Mois **en lettres**, formes
   courtes du glossaire écrites par le cadran lui-même : « sam. 5 déc. · 25 Joum. II 1448 », « Sat 5 Dec · 25 Jum. II
   1448 », ligne centrée, police du cadran. Mise en œuvre (pas de table de décalages : inutile) : WFF v1 ne lit le
   calendrier hégirien que dans une PartText (ni groupe ni condition) ; la ligne est donc **une seule PartText** en
   calendrier Umm al-Qura, alignée au centre sur tout l'emplacement, et c'est le moteur qui la centre. La date
   grégorienne y est recalculée depuis l'année et le jour de l'année hégiriens : table des débuts d'année tirée par
   script de `java.time` (identique à l'ICU de la montre, vérifié sur 852 débuts de mois sur Wear OS 4 et 6), puis
   algorithme civil grégorien. Noms tirés du glossaire par `tools/seli/hijri.py`. Années couvertes : 1440 à 1510
   (2018 à 2088) ; au-delà, la date hégirienne seule. Autres langues que le français : anglais. Contrôles : le linter
   vérifie les 25 160 jours en français et en anglais (texte attendu, boîte centrée, largeur) et mesure le centre de
   l'encre sur des captures (`--captures`, échec au-delà de 2 px). Mesuré sur émulateur : 24 dates (12 mois, jour à 1
   et 2 chiffres), écart de 0 à 1 px en français (Wear OS 4), 0 px en anglais (Wear OS 6).
4. **Toucher des messages d'avant l'appli** : non à la zone permanente. Elle ne couvre plus les colonnes ; l'action
   « ouvrir Seli » (Play Store si absente) est dans les branches de la colonne de gauche qui dessinent un message
   (« Ouvrez Seli pour configurer », repli lever / coucher du soleil). Vérifié sur Wear OS 4 et 6 avec la complication
   Batterie dans chaque colonne : le toucher ouvre l'état de la batterie (avant : Seli). **Limite** : le message
   « Ouvrez ou installez Seli » (aucune donnée : appli jamais ouverte sur Wear OS 6, appli désinstallée après coup) ne
   réagit plus au toucher. Un emplacement sans donnée garde le toucher de son rectangle (essais du 05/12 au soir) :
   une zone posée dessous ne reçoit rien, seule une zone au-dessus des colonnes, en permanence, l'ouvrirait.
5. **Prière d'après** : soleil pour Chourouq, Dhohr, Asr ; croissant pour les autres (d'accord).
6. **Cadrans système** : on garde (Utilita, Bogolan sans titre, « DAY / WHITE »).
7. **Limites** : points 1 et 2 d'accord. Point 3 corrigé (la montre de test de Daouda est sous Wear OS 6) : l'anneau
   peint le cache du message « sans donnée » (zone ovale de tout l'écran au lieu de l'arc, le dessin de Wear OS 6
   étant rogné à la zone de l'emplacement) ; colonne de gauche « Vide » : plus de demi-message, en actif comme en
   veille. Restent deux cas rares, inchangés : anneau **et** colonne de gauche « Vide » ensemble (le message reparaît
   en partie) ; Seli pas encore réglé avec une autre appli dans la colonne de droite (elle coupe « Ouvrez Seli pour
   configurer »).

**Batterie figée (reprise depuis le début)**. Cause exacte : le moteur de cadrans de l'image Wear OS 4
(`com.google.wear.watchface.runtime` 332010000). À l'ouverture de l'éditeur, il crée un rendu d'aperçu sans écran
(journal : « createWatchFaceFuture: headless(true) ») qui injecte les valeurs de l'aperçu dans le cadran actif :
batterie 100 %, pas 3457, cœur 89, lune ; ensuite, ces sources ne sont plus mises à jour (le récepteur de la batterie
reçoit bien les annonces, rien n'arrive au dessin). L'heure et la date continuent. Même défaut sur un autre cadran de
Daouda (Segment) : ce n'est pas le cadran Seli. Le recul de l'horloge, mis en cause le matin, ne fige rien à lui seul
(essai refait le soir). Mesures (captures dans le compte rendu) :
- Wear OS 4 (5554) : cadran reposé, 100, 80 et 5 % justes ; après un aller-retour dans l'éditeur sans rien changer,
  le cadran reste à 100 % pour 80 et 30 % réels ; après un redémarrage, 80 et 30 % justes (emplacements vides tant
  qu'on ne repose pas le cadran, défaut connu du même moteur), puis justes après `scenarios.py cadran`.
- Wear OS 6 (5566, moteur 334500020) : 100, 80 et 5 % justes, justes après l'éditeur, justes après un redémarrage.
Aucune correction n'est possible dans le cadran avec la batterie native (toutes les sources de la batterie passent
par le même modèle) ; le cadran a déjà ses huit emplacements (maximum du format). **Question pour Daouda** : (a)
remplacer la batterie native par la complication système « Batterie » (juste même après l'éditeur, vérifié dans les
colonnes) à la place de l'emplacement du décor, l'anneau dessinant alors l'étoile ou le croissant (changement de
l'appli ; le décor ne se choisit plus à part) ; ou (b) garder la batterie native et la limite de Wear OS 4, réglée en
reposant le cadran ou en redémarrant (le moteur des cadrans se met à jour par Play Store sur une vraie montre ; Wear
OS 6 n'a pas le défaut). Proposition de Claude : (b), vérifié en test interne sur une montre Wear OS 4.

Aussi, trouvé pendant les essais : sans l'appli, un coucher de soleil l'après-midi (« 4:08PM ») était étiqueté
« Lever du soleil » (le deuxième caractère « : » passait pour une heure du matin) : corrigé, « PM » l'emporte.
Les deux tests de Casablanca de `ForegroundZoneTest` dépendaient de la base des fuseaux du JDK (UTC+0 seulement à
partir de tzdata 2026e) : remplacés par Dakar. Les tests se lancent avec le JDK 25 (tzdata 2026e), comme
`HabousCasablancaTest` l'exige.

Contrôles de fin (05/12/2026, soir) : 273 tests et Lint de l'appli verts (JDK 25) ; cadran à 0 au linter (dont les
25 160 jours de la ligne des dates en français et en anglais), validateur officiel PASSED (250 expressions) ; les 22
scénarios datés recapturés sur emulator-5554 (`captures-emulateur/2026-12-05/non-regression-soir/`) identiques à ceux
du matin, hors batterie, pas et secondes ; la question de la veille (notification de Seli) recouvre maintenant le
cadran dans trois scénarios (comportement attendu, captures « -notification » gardées). Captures du compte rendu :
`captures-emulateur/2026-12-05/recette-soir/`.

## 06/12/2026 — réponses de Daouda (batterie, toucher, deux cas rares du point 7)

1. **BC89, batterie figée par l'éditeur sur Wear OS 4 : option (b).** On garde la batterie native. C'est une limite du
   moteur de cadrans de Wear OS 4 (`com.google.wear.watchface.runtime` 332010000), présente aussi sur le cadran
   Segment. Elle est notée dans `recette.md` (« À vérifier sur la vraie montre » : passer par l'éditeur, puis vérifier
   que la batterie suit) et dans `publication.md` (limite connue). BC89 est coché.
2. **Question 4 : accepté.** Le message « Ouvrez ou installez Seli » n'a pas de toucher.
3. **Point 7, les deux cas rares : ce qu'on voit (captures du 06/12 sur Wear OS 6, emulator-5566).**
   - **Anneau et colonne de gauche « Vide » : propre le 06/12, pas toujours.** Le 06/12, choisir « Vide » dans
     l'éditeur envoie EMPTY à la colonne de gauche (essai refait deux fois). Sa branche EMPTY peint le cache, donc
     aucun message n'apparaît, ni entier ni coupé ; restent l'heure, la date, la colonne de droite, le compte à rebours
     et la ligne batterie · pas. L'anneau reçoit NO_DATA et ne dessine rien.
     Mais le 05/12, le même choix arrivait en NO_DATA (BC86). Dans ce cas, avec l'anneau « Vide » aussi, rien ne cache
     le message et la colonne de droite en recouvre la moitié droite, comme ci-dessous.
   - **Seli pas encore réglé avec une autre appli à droite : défaut.** On lit « Open / to se » : la colonne de droite
     (ici « Day and date ») recouvre la moitié droite de « Open Seli to set up ».
   - **Même cause, deux autres cas trouvés pendant l'essai** (dès qu'une autre appli est posée à droite) :
     - Seli désinstallée après coup : « Open or / Se » ;
     - cadran installé sans l'appli : « Open or instal / for praye ». C'est le cas le moins rare : la colonne de
       droite est vide sans l'appli, et y poser une autre appli est naturel.
   - **Pourquoi la mise en page actuelle ne peut pas être corrigée.**
     - La colonne de droite est déclarée après la colonne de gauche, donc dessinée par-dessus. Il le faut pour qu'elle
       garde son toucher et sa sélection dans l'éditeur : sur Wear OS 4 (rectangle) comme sur Wear OS 6 (zone), le
       dernier emplacement déclaré l'emporte.
     - Wear OS 6 rogne le dessin de chaque emplacement à sa zone.
     - En WFF v1, un emplacement ne sait rien des données d'un autre.

     Aucun emplacement ne peut donc dessiner un message centré par-dessus la colonne de droite, ni savoir qu'il faut le
     faire. La seule bande que rien ne recouvre sous les colonnes, entre le compte à rebours (fin à 341 px) et la ligne
     des pas (début à 357 px), ne fait que 16 px.
   - **Question pour Daouda (BC91)** :
     - **(1) proposition de Claude** : les messages prennent la place de la colonne de gauche (89 à 223 px, deux ou trois
       lignes, comme une colonne), y compris « Ouvrez ou installez Seli » dessiné hors des emplacements. Rien ne peut
       alors les recouvrir, quoi que montre la colonne de droite ou que reçoive la colonne de gauche. En veille, ils
       restent centrés (la colonne de gauche glisse au centre, comme aujourd'hui). Cela revient sur le point 6 du 04/12
       au soir (message centré sous l'heure), mais seulement en mode actif.
     - **(2)** garder la mise en page actuelle et noter la limite.
4. **Trouvé pendant les essais (BC90, corrigé)** : sur Wear OS 6, un emplacement où l'on vient de choisir Seli dans
   l'éditeur restait « sans donnée » jusqu'à l'ouverture de l'appli. Le système ne demande pas la première donnée
   (`UPDATE_PERIOD_SECONDS` = 0) ; dans la colonne de gauche, on voyait « Open or / Se ». Mesures sur emulator-5566 :
   - deux essais, plus d'une minute sans donnée ;
   - avec la correction, la donnée arrive 0,1 s après le choix.

   Correction : à l'activation, Seli demande la mise à jour de cet emplacement (`ActivationUpdateTest`, qui échoue
   sans la correction).

## 06/12/2026 (soir) — réponse de Daouda sur BC91

1. **Option (1) retenue, sous réserve de la planche.** En mode actif, les messages prennent la place de la colonne de
   gauche, sur deux ou trois lignes, comme une colonne : « Ouvrez Seli pour configurer », « Ouvrez ou installez
   Seli » et le message du cadran sans l'appli. En veille, ils restent centrés.
2. **Planche à envoyer avant de finaliser** : FR grand écran et EN petit écran, actif et veille, pour chacun de ces
   cas :
   - a) colonne de droite = Seli ;
   - b) colonne de droite = une autre appli (Batterie, Date) ;
   - c) colonne de droite vide ou sans donnée (cadran sans l'appli).
3. **Cas c)** : le message seul à gauche avec un trou à droite risque de déséquilibrer l'écran. Claude propose ce qui
   s'affiche à droite (ou une autre mise en page) pour que ce cas reste équilibré, sans texte coupé dans aucun cas.
4. **Cas rare « anneau et colonne de gauche sur Vide »** : ajouter une vérification automatique (lint_faces ou test
   sur captures). Elle échoue si un morceau de message apparaît dans ce cas ou dans les cas a, b et c.
5. Ensuite : « Bugs connus » vide, contrôles habituels, scénarios datés refaits (le cadran change), 5554 inchangé,
   5566 fermé. **Ne pas pousser le cadran avant l'accord de Daouda sur la planche.**

### BC91 fait, en attente de l'accord de Daouda sur la planche (06/12 au soir)

Planche : `captures-emulateur/2026-12-06/bc91-planche/planche-bc91.png` (version réduite : `planche-bc91-reduite.png`).
Elle montre FR grand écran (Wear OS 6, 5566) et EN petit écran (Wear OS 4, 5568), en mode actif et en veille, pour
chaque cas. Le cadran n'est pas encore poussé.

1. **Mise en page.** En mode actif, les trois messages s'écrivent sur deux lignes en 18 px, à la place de la colonne
   de gauche (86 à 220 px). Ils finissent à 310 px, au-dessus du compte à rebours. En veille, rien ne change : le
   message s'écrit au centre sous l'heure, en 23 px. Les caches de l'anneau et de la colonne de gauche couvrent la place
   du message en mode actif, et le rectangle centré en veille.
2. **Cas a) colonne de droite = Seli.** Quand Seli n'y dessine rien (pas encore réglé, aucune donnée), la droite montre
   l'emblème : « Seli » en titre et le croissant de l'icône, dans la couleur d'accent. Il est dessiné sous les
   emplacements, en mode actif seulement. La colonne de droite le recouvre en entier dès qu'elle dessine quelque chose
   ou reçoit « Vide ».
3. **Cas b) une autre appli à droite** (Batterie, Date) : elle s'affiche, et le message reste entier à gauche.
4. **Cas c), proposition de Claude : cadran sans l'appli.**
   - À gauche : « Ouvrez ou installez Seli », le même texte que pour « aucune donnée ». Le texte long « Ouvrez ou
     installez l'appli Seli pour les horaires de prière » ne tient pas en trois lignes de 134 px, même en 15 px. Il
     est retiré.
   - À droite : le repli de la colonne de droite devient le lever / coucher du soleil du système (il était « Vide »),
     écrit comme une colonne : « Lever du soleil » / « 8:28 AM ». L'étiquette est en 16 px, car « Coucher du soleil »
     fait 150 px en 19 px. Sans position (« -- »), la droite montre l'emblème.
   - Le cadran n'est pas encore publié : aucun exemplaire déjà posé ne garde l'ancien repli « Vide ».
5. **Anneau « Vide »** : sa branche EMPTY peint aussi les caches.
   - **Cas rare** (06/12 au soir, Wear OS 6) : l'anneau et la colonne de gauche sur « Vide » sont arrivés tous deux en
     NO_DATA. Le message « Ouvrez ou installez Seli » s'affiche alors **entier** (il n'est plus jamais en morceaux),
     mais il est faux : Seli est réglé.
   - Rien ne permet au cadran de le savoir : en WFF v1, aucun emplacement ne connaît les données d'un autre. Limite
     d'un cas rare, notée.
6. **Vérification automatique : règle 9 de `tools/wff/lint_faces.py`** (`tools/wff/messages.py`). Pour chaque message
   (textes « @string/… » et groupes « msg_… »), en mode actif et en veille, trois contrôles :
   - le message reste dans la zone de son emplacement ;
   - rien d'un emplacement dessiné après lui ne le recouvre en partie (au pire, n'importe quelle appli dans chaque
     emplacement : cas rare, a, b, c compris) ;
   - le texte tient dans sa boîte, en français et en anglais.

   `python3 tools/wff/test_messages.py` vérifie que la règle passe sur le cadran actuel et échoue dans cinq cas : le
   cadran d'avant BC91 (commit a4136a5, « Ouvrez Seli pour configurer » et « Ouvrez ou installez Seli » coupés par
   la colonne de droite), la colonne de droite sans cache, un cache de l'anneau trop étroit, un message trop grand et
   un message descendu sur le compte à rebours.
7. **Vu pendant les essais, hors BC91.**
   - Wear OS 4 (5568), une seule fois, juste après la première séance d'éditeur : la Batterie à droite s'est affichée
     « 1 00 », découpée comme une heure. La condition gardait l'heure de l'aperçu (« 6:32 PM »). Pas reproduit en
     trois essais. Même famille que BC89 (l'éditeur de Wear OS 4 fige des valeurs de l'aperçu) ; reposer le cadran
     rétablit l'affichage.
   - **BC92 (question)** : Wear OS 4 petit écran (5568), une fois, après la pose d'un cadran neuf. La ligne des dates du
     repli s'est affichée en double : la ligne complète et la date hégirienne seule, superposées. Ni la veille ni
     reposer le cadran ne l'ont corrigée ; la réinstallation, si. Pas reproduit ensuite. Capture :
     `bc91-planche/bc92-ligne-des-dates-doublee-emulator-5568.png`.

     Cause supposée : les deux lignes s'excluent par une transparence calculée sur l'année hégirienne. La seconde ne
     sert qu'hors de la table (avant 2018 ou après 2088). Options :
     - (1), proposition de Claude : retirer la ligne « date hégirienne seule ». Il ne reste alors qu'un texte, et il ne
       peut plus apparaître en double ; après 2088, la partie grégorienne serait fausse.
     - (2) garder, et surveiller au test interne.

## 07/12/2026 — réponses de Daouda sur BC91 et BC92

1. **Planche BC91 : validée.** BC91 est coché.
2. **Cas c), cadran sans l'appli** : on garde le lever / coucher du soleil à droite (l'emblème quand il n'y a pas de
   position) et le texte court « Ouvrez ou installez Seli ».
3. **BC92 : option (1).** La ligne « date hégirienne seule » (hors de la table, avant 2018 ou après 2088) est retirée.
   BC92 est coché.
   - Fait le 07/12 : la ligne des dates du repli n'est plus qu'un seul texte (`ligne_dates_fr` / `ligne_dates_en`),
     sans transparence calculée. Elle ne peut plus s'afficher en double. Après 2088, la partie grégorienne serait
     fausse : limite acceptée.
   - La règle 8 de `tools/wff/lint_faces.py` le garde. Elle signale comme IMPORTANT une seconde ligne des dates et
     toute transparence ou position calculée sur la ligne. Sur le cadran d'avant : 4 remarques. Sur le cadran actuel :
     0.
4. **Cas rare accepté** : sur Wear OS 6, l'anneau et la colonne de gauche sur « Vide » peuvent arriver tous deux en
   NO_DATA. Le cadran montre alors « Ouvrez ou installez Seli » alors que Seli est réglé. C'est noté dans `recette.md`
   (section 5).
5. **« Sunrise 1:50 AM » à 10:16 PM** (planche, ligne c) en anglais, petit écran, Wear OS 4) : **cela vient du
   fournisseur système** du lever / coucher du soleil (`com.google.android.wearable.sysui`), avec la position par
   défaut de l'émulateur. **Ce n'est pas le cadran.**
   - L'émulateur 5568 avait pour position Mountain View (37,42 ; -122,08), la position GPS par défaut de l'émulateur.
     Son fuseau, lui, est Paris. Le fournisseur envoie donc les heures de Mountain View, écrites à l'heure de Paris :
     1:50 AM est le coucher du 6/12 à Mountain View (16:50 heure locale). Le fournisseur n'envoie qu'une heure, sans
     titre. Le cadran l'étiquette par AM / PM (BC88), d'où « Sunrise ». Après 16:09, le lever de Mountain View
     apparaissait de même comme « Sunset 4:10 PM ».
   - Sur une vraie montre, la position et le fuseau vont ensemble : l'étiquette est juste. Sur 5554, aucune position
     n'est connue ; le lever affiché (« 8:28 AM ») est cohérent avec Paris.
   - Vérifié avec une position réelle, Niort (`emu geo fix -0.4645 46.3237`), sur 5568, cadran sans l'appli :
     « Sunset 5:15 PM » à 4:30 PM, et « Sunrise 8:32 AM » à 10:16 PM (lever du 8/12 à Niort). Captures dans
     `captures-emulateur/2026-12-07/soleil-niort/`.
   - À savoir pour les essais : le fournisseur garde l'événement déjà calculé jusqu'à ce qu'il soit passé. Après un
     `geo fix`, l'heure affichée ne change qu'après cet événement (ici, après avoir avancé l'heure de l'émulateur).
     Ni reposer le cadran, ni redémarrer `sysui` ne la rafraîchissent.

## 08/12/2026 — correctifs après les essais sur la Pixel Watch 3

Daouda : « Faites le correctif » (réponse au compte rendu des essais du 08/12).

1. **BC93 (petit carré au passage veille ↔ actif) : correction appliquée.** Wear OS 6 et 7 animent la transparence
   des éléments du cadran ; deux caches qui s'effaçaient ensemble laissaient voir un rectangle et les messages dessous.
   - Les caches de l'anneau et de la colonne de gauche couvrent la place des deux colonnes (86 à 364 px, 249 à
     319 px) : un fond noir qui ne s'efface jamais, puis le dégradé du fond, qui s'efface au même rythme que le fond.
   - L'emblème de Seli est caché par eux dans le cas courant ; quand Seli est à régler ou que le repli du soleil n'a
     pas d'heure, la colonne de droite le redessine elle-même.
   - Bords des caches, cache de l'emblème et messages d'avant l'appli : dans des groupes imbriqués qui s'effacent
     chacun ; leurs transparences se multiplient, ils disparaissent presque tout de suite au début du passage.
   - Même correction sur le cache de la ligne des dates, qui faisait aussi un cadre pendant le passage.
   - Essayé et écarté : une largeur nulle en veille (la largeur s'anime aussi ; un fond noir de largeur nulle en mode
     actif était dessiné au mauvais endroit, un bloc noir à droite de l'écran).
2. **BC94 (second écran Aujourd'hui) : `launchMode="singleTask"`.** Toucher le cadran, une notification ou le widget
   ramène l'écran Seli déjà ouvert, là où on l'avait laissé.
3. **BC95 (note coupée) : la note s'écrit sur autant de lignes qu'il faut**, texte inchangé (choix fait sans réponse
   explicite de Daouda entre « plus de lignes » et « plus court » ; à confirmer).
4. **BC96 (« Dhohr dans 0 min » sur la tuile)** : pas encore touché, la formulation reste à choisir par Daouda.

## 08/12/2026 (soir) — rappels sans l'heure exacte (BC97)

Constat de Daouda au poignet : ni vibration ni notification à l'heure des prières. Lu sur sa Pixel Watch 3 : sans
l'autorisation « heure exacte », `setWindow` attendait le réveil suivant de la montre, qui reste en veille profonde ;
Fajr et Dhohr sont arrivés avec plus de 20 min de retard et Seli les a jetés.

Daouda : « Je te donne le go pour le point 1 et pour tout le reste. » (propositions 1 à 3 du compte rendu)

1. **Rappels de prière sans heure exacte : réveils relais `setAndAllowWhileIdle`**, livrés même en veille profonde,
   sans autorisation à demander (`core/reminders/WakeRelay.kt`). Android peut les décaler de 75 % du délai demandé
   (plafond 1 h) et n'en livre qu'un toutes les 9 min en veille profonde : chaque relais est demandé assez tôt pour
   tomber avant l'heure, le dernier 10 min avant. À l'heure quand Android livre à l'heure demandée ; au pire environ
   14 min de retard, sous la limite de 20 min (le rappel n'est plus jeté). Avec l'heure exacte : inchangé.
   La question de la veille garde `setWindow` (elle reste affichée jusqu'à la réponse, et ne doit pas prendre la
   place d'un rappel dans la limite des 9 min).
2. **Étape « Rappels à l'heure » dans l'accueil**, juste après la permission de notification, si les rappels sont
   actifs et l'heure exacte absente : « Autoriser » ouvre l'interrupteur du système, l'étape se ferme seule au
   retour si l'heure exacte est accordée ; « Plus tard » continue. La ligne de fin d'accueil (décision du 02/12, Q12)
   est retirée.
3. **Carte sur l'écran Aujourd'hui** tant que l'heure exacte manque (rappels actifs, notifications accordées) :
   « Autoriser l'heure exacte · Pour des rappels à l'heure exacte ».
4. La note « heure exacte » ne dit plus qu'un rappel peut être manqué : « Sans cette autorisation, un rappel peut
   arriver avec quelques minutes de retard. » (textes de l'étape et de la carte écrits par Claude, à relire).
5. `USE_EXACT_ALARM` reste exclue (réservée par Google Play aux réveille-matin et agendas, cahier 11 et 18.4).
6. Méthode proposée par Claude (à confirmer par Daouda) : correctif essayé sur les émulateurs, puis installé sur la
   montre de Daouda ; le test interne Play vient ensuite, une fois tout validé.

## 09/12/2026 — rappel du Fajr manqué pendant le sommeil

Constat de Daouda : le Fajr est arrivé (07:20:45) mais il dormait ; au réveil, la notification n'était plus là
(effacée au bout de 30 minutes), et la montre, sur son chargeur, n'avait pas vibré (Wear OS coupe les vibrations
pendant la charge, réglage du système). La vibration de Seli était déjà jouée à pleine puissance (lu sur la montre).

Choix de Daouda (questions du 09/12) :

1. **La notification d'un rappel reste jusqu'à la prière suivante** (« Jusqu'à la prière suivante (Recommandé) ») :
   le Fajr jusqu'au Dhohr (le Chourouq n'est pas une prière), l'Icha jusqu'au Fajr du lendemain, l'imsak jusqu'au
   Fajr. Sans heure connue (latitude extrême) : 30 minutes, comme avant. Remplace « disparaît après 30 minutes »
   (décision du 01/12, point 3).
2. **Réglage « Vibration forte »** dans Réglages › Rappels (« Réglage Normale / Forte (Recommandé) »), coupé par
   défaut : trois impulsions de 0,7 s (2,6 s) au lieu de deux de 0,4 s ; la montre la fait sentir quand on touche
   l'interrupteur. Second canal de notification « Rappels des prières (vibration forte) » (le motif d'un canal ne
   change plus une fois créé). Limite vue sur l'émulateur Wear OS 4 : le système y joue sa propre vibration de
   notification et ignore le motif de l'appli (normal comme fort) ; la Pixel Watch 3 joue celui de Seli (08/12).

## 09/12/2026 (après-midi) — réglages des rappels plus en évidence

Constat de Daouda : « Autoriser l'heure exacte » était tout en bas de Réglages › Rappels, il a fallu descendre pour
la trouver. Règle donnée par Daouda : un petit réglage de ce type se met en haut, pas en bas ; on parcourt la liste
des prières, pas toujours jusqu'au bout.

1. **Réglages › Rappels** : « Vibrer à l'heure des prières », puis « Autoriser l'heure exacte » (si elle manque), puis
   « Vibration forte », puis la liste « Pour quelles prières ? » (dont l'imsak, qui reste dans cette liste).
2. **Accueil** : l'étape « Rappels » propose « Vibration forte » juste sous l'interrupteur (vibration jouée au choix),
   et l'étape « Rappels à l'heure » (heure exacte) suit toujours la permission de notification.
3. Vu sur la montre à 13:23 : avec l'heure exacte accordée par Daouda, l'Asr de 14:58 est programmé à l'heure exacte
   (`window=0 exactAllowReason=permission`).

## 09/12/2026 (soir) — TalkBack et l'anneau de « Prochaine prière » (BC99)

Daouda : TalkBack relit sans fin sur le cadran Seli ; il veut la vraie correction, pas un contournement. La valeur de
l'anneau, calculée par la montre à la seconde près, est arrondie à la minute : la montre ne recharge plus la
complication qu'une fois par minute, et l'anneau avance toujours seul, sans réveiller l'appli.

## 09/12/2026 (soir) — TalkBack sur le cadran Seli (BC100)

Daouda, avec TalkBack sur sa montre : un cadre vert mal placé en haut, une zone vide (la pastille) qui lit la date ;
« il faut voir les éléments intéressants à sélectionner ». Revue de Seli seulement (les autres cadrans sont traités
dans le dépôt cadrans-montres).

1. **Ce que lit le cadran** (« Oui, cette liste (Recommandé) ») : date, date hégirienne, heure (une zone, qui ouvre
   Seli), prochaine prière « Fajr à 07:17, dans 11 h 28 min », prière d'après « Chourouq à 08:34 », compte à rebours,
   batterie, pas. Rien pour la lune, le décor, les horloges en double. L'anneau reste la zone de secours.
2. **Pastille « Jour spécial » : rien les jours ordinaires** (« Rien les jours ordinaires (Recommandé) ») : retour au
   cahier (section 7, « NO_DATA les jours ordinaires ») ; remplace le choix de la recette du 04/12 (point 9 : date
   hégirienne ces jours-là). Sur un autre cadran, l'emplacement reste vide ces jours-là ; « Date hégirienne » donne
   la date.
3. Textes lus en anglais : « Fajr at 7:15 AM, in 11 hr 4 min », « 8:11 PM », « Battery 100 percent ». En français, en
   12 h, l'heure se lit « 8 h 5 PM » comme l'écran ; en 24 h « 20 h 5 ».

## 09/12/2026 (nuit) — TalkBack sur la Pixel Watch 3 (BC101)

Retours de Daouda, TalkBack actif sur sa montre.

1. **Écran « 7 jours »** (« Prière + heure (Recommandé) ») : chaque prière est un seul élément, « Fajr 07:20 » ;
   avant, TalkBack lisait « Fajr », « Chourouq », puis les heures.
2. **Étoile à 6 h** (« Muet, sans toucher (Recommandé) ») : le décor n'a plus d'action au toucher et TalkBack l'ignore,
   comme la lune ; toucher l'étoile n'ouvre plus Seli (l'heure l'ouvre toujours).
3. Conséquence technique, sans nouveau choix : les messages de repli du cadran (« Ouvrez Seli pour configurer »,
   « Ouvrez ou installez Seli ») deviennent muets pour TalkBack : lus, Wear OS 4 les exposait aussi quand ils sont
   cachés. Ils ouvrent toujours Seli au toucher.

## 10/12/2026 — TalkBack : ordre et cadres du cadran Seli (BC102)

Écoute de Daouda sur sa Pixel Watch 3 (« OK pour les recommandations »).

1. **Ligne des dates** : un seul cadre, juste après l'anneau, « jeudi 10 décembre, 2 Rajab 1448 ». La complication
   « Date hégirienne » (forme longue) lit donc aussi la date du jour, sur tous les cadrans.
2. **Prochaine prière** : son grand cadre lit les deux prières, « Fajr à 07:21, dans …, puis Chourouq à 08:35 ».
   L'anneau, qui vient de la même complication, dit la même phrase.
3. **Heure** : lue après les pas, comme avant. **Batterie** : sa zone part sous le compte à rebours.
4. **Pas de cadre séparé pour la prochaine prière** (« si c'est du bidouillage […] on peut laisser ») : il faudrait
   faire dessiner la colonne de gauche par l'anneau, ou perdre le centrage en veille. Chourouq est lu deux fois :
   accepté.

## 10/12/2026 (soir) — tuile à l'heure exacte (BC96)

À l'heure d'un moment, la montre met quelques secondes à changer la tuile : elle affiche « Dhohr maintenant »
(« Dhuhr now ») au lieu de « Dhohr dans 0 min ».

## 10/12/2026 (nuit) — pas de widget dans la 1.0

Daouda ne connaît personne qui ait une Galaxy Watch sous Wear OS 7, seule montre citée par Google où le widget
s'affiche (une Pixel Watch montre la tuile, vu sur la sienne). Le widget est **retiré de la 1.0 et reporté en 1.1**,
une fois validé sur une vraie montre. Remplace la décision du 01/12 (« gardé en V1 sous condition »).

## 11/12/2026 — revue et préparation de la mise en production

Demande de Daouda : « fais une review […] avec les experts qu'il faut, corrige et fais le nécessaire pour que l'on puisse
faire un déploiement ce soir […] et dis-moi les blocages pour la MEP ». Revue et corrections BC104 à BC107
(`avancement.md`), déroulé dans `mep-1.0.md`. La clé d'envoi, la Play Console et la validation des fiches restent à Daouda.

## 11/12/2026 — heure de la Joumou'a, dans la 1.0

La Joumou'a de la mosquée de Daouda est à 13:00 toute l'année, été compris. Demande de Daouda, d'abord pour la 1.1, puis
« ça part avec la v1 » :
1. **Réglage facultatif**, proposé à l'utilisateur, jamais bloquant. Sans réglage, rien ne change (heure du Dhohr).
2. Réglée, l'heure remplace celle du Dhohr **le vendredi seulement**, partout ; l'heure du Dhohr reste visible dans
   Aujourd'hui. Rappel possible 15, 30 ou 45 min avant.
3. Autre ville, ou heure hors de l'intervalle Chourouq – Asr : retour automatique à l'heure du Dhohr.

## 11/12/2026 (nuit) — recette finale, jeûne du lundi et du jeudi

Recette finale faite par Claude sur emulator-5554 puis vérifiée sur la Pixel Watch 3 ; Daouda a accordé les corrections
BC113 à BC116 (voir `avancement.md`).
1. **Ordre de la pastille le jour d'un jeûne du lundi ou du jeudi : gardé.** Le jeûne passe après toutes les autres
   pastilles, rappels compris : le jour même, « Ramadan dans 14 jours » ou « Jours blancs dans 7 jours » s'affiche à
   sa place ; la veille au soir, « Demain : jeûne du lundi » s'affiche s'il n'y a pas d'autre pastille (règle 5 de
   `BadgeRule`, décision du 29/11 confirmée).

## 12/12/2026 — prix de l'appli sur la Play Console

La Console ajoute la TVA au prix de référence (1,99 € donnait 2,39 € en France). Choix de Daouda : **1,99 € TTC en
France**, donc **prix de référence 1,66 €** ; prix locaux calculés par Google, à ajuster plus tard. Relevé avant
enregistrement : France et Belgique 1,99 € ; Sénégal et Côte d'Ivoire 1 300 FCFA ; Mali 1,69 € ; Maroc 21,99 MAD ;
Algérie 250 DZD ; Tunisie et États-Unis 1,79 USD. Fiche créée le 12/12 (payante, protection automatique de Google
activée : à vérifier pendant le test interne, montre en mode avion après un redémarrage).

## 12/12/2026 — testeurs

Aucun proche n'a de montre Wear OS : **test interne avec Daouda seul** (Pixel Watch 3), pendant une semaine, puis
production. Après la sortie, chercher **une dizaine d'utilisateurs dans des villes différentes** (forums Wear OS,
r/WearOS, XDA ; Galaxy Watch surtout), avec des **codes promo** de la Play Console, en échange d'un retour.

## 12/12/2026 — test interne : ville trouvée, heure exacte, version 1.0.1

1. **Ville trouvée montrée à l'accueil** (demande de Daouda) : après « Utiliser ma position », un écran « Position
   trouvée » montre la ville et son pays, avec « Continuer » et « Choisir une autre ville », avant la méthode.
2. **Heure exacte** : « Autoriser » ouvre la liste « Alarmes et rappels » (on y touche Seli), plus l'écran de Seli
   directement : les Paramètres de la Pixel Watch 3 plantaient sur cette adresse.
3. La 1.0.0 (10000) étant déjà envoyée en test interne, la première version publique sera la **1.0.1 (10001)**,
   appli et cadran.
4. **Calibration de la boussole** (demande de Daouda : « impératif d'être le plus précis possible ») : l'écran
   « Calibrer la boussole » (« Dessinez un 8 dans l'air avec le poignet, deux ou trois fois. ») passe avant la
   boussole **à chaque ouverture de la Qibla**, comme Mawaqit. La précision annoncée par la montre s'y affiche en
   direct (« Précision : peu fiable / basse / moyenne / bonne ») ; à « bonne », vibration, « Boussole calibrée », et
   la boussole s'ouvre seule après 1,5 s. « C'est fait » reste pour passer. L'écran revient pendant l'usage si la
   boussole devient imprécise (« peu fiable » ou « basse » pendant 2 s), avec « La boussole de la montre est
   imprécise. ».
5. **Champ magnétique perturbé** (la boussole de Daouda change de direction selon les pièces) : Seli compare la force
   du champ mesuré à celle du champ terrestre attendu au lieu (modèle `GeomagneticField`). Au-delà de 25 % d'écart
   pendant 1,5 s (fin sous 15 %), la ligne sous la boussole devient « Champ magnétique perturbé », avec « Métal ou
   appareil électrique à proximité : la direction peut être fausse. Éloignez-vous-en ou changez de pièce. », et
   « Face à la Qibla » (or et vibration) est coupé tant que dure la perturbation.
6. **Version 1.0.2 (10002)**, appli et cadran, pour que la calibration et l'avertissement de champ perturbé partent en
   test interne sans attendre ; elle remplace la 1.0.1 si celle-ci n'était pas encore publiée (un numéro sauté ne
   gêne pas Play).

## 12/12/2026 — V1 élargie et appli compagnon

1. **Tout ce qui se fait maintenant part dans la V1**, sauf le widget Wear OS 7 et l'arabe (impossibles à tester
   sans montre Wear OS 7 ni lecteur arabophone). « Caler sur ma mosquée » (saisie des horaires d'adhan d'une ou deux
   journées, recherche du calcul le plus proche) en fait partie.
2. **Pas de données Mawaqit** : leurs conditions interdisent tout usage lucratif.
3. **Appli compagnon sur téléphone** : même paquet `tech.bagaly.seli`, même clé, **même fiche Play**, qui devient
   « téléphone + montre » (accord de Daouda). Montre et téléphone se parlent par la Wearable Data Layer, toujours
   sans permission INTERNET. La montre reste **autonome** (`wearable.standalone = true`) : le téléphone est un bonus,
   jamais un prérequis. La fiche devra dire clairement qu'il faut une montre Wear OS.
4. **Import du calendrier de la mosquée par photo dès la première version du compagnon** : c'est un des objectifs
   principaux de l'appli. Lecture sur le téléphone, hors ligne ; vérification mois par mois avant l'envoi ; un jour
   illisible reste vide (la montre calcule ce jour-là).
5. **Tous les réglages sont modifiables depuis le téléphone**, synchronisés dans les deux sens.
6. **Thème** : le même que l'appli de la montre (un seul thème, nuit).
7. Maquettes (accueil, ma mosquée une journée, calendrier annuel, réglages, aide) : **validées par Daouda** le 12/12
   (« cohérent avec la montre ») ; développement lancé après une revue.

## 12/12/2026 — appli compagnon : choix techniques

1. **Numéros de version** : l'appli de la montre et celle du téléphone partagent la fiche Play, donc chacune son
   `versionCode` (exigence de Google : un numéro unique par fichier envoyé, même paquet et même clé ;
   developer.android.com/training/wearables/packaging). Règle : base = MAJEUR × 10000 + MINEUR × 100 + CORRECTIF ;
   **montre = base × 10 + 1**, **téléphone = base × 10** (1.1.0 → 101001 et 101000). Le nom de version reste commun
   aux trois (montre, téléphone, cadran). Le cadran, sur sa propre fiche, garde base (`VersionRuleTest`). Les
   numéros montent toujours (la 1.0.2 donne 100021 pour la montre et 100020 pour le téléphone, au-dessus des 10001 et
   10002 d'avant).
2. **La montre reste maîtresse de ses réglages** : le téléphone affiche ce qu'elle publie et lui envoie seulement les
   champs changés ; hors de portée, ses réglages sont en lecture seule. Ne passent pas : la langue, la Qibla, les
   réponses à la question de la veille (propres à la montre).
3. **Calendrier de la mosquée** : il passe avant le calcul pour ses dates et son lieu (25 km), puis la montre revient
   au calcul calé. Chaque mois lu est vérifié par l'utilisateur avant l'envoi ; rien n'est inventé.
4. **Lecture des photos et PDF : ML Kit embarqué** (modèle latin, dans l'appli, sans Internet). Les permissions
   INTERNET et ACCESS_NETWORK_STATE qu'il apporte pour ses statistiques sont retirées du manifeste. Limite : pas de
   chiffres arabes orientaux (٠١٢…) ; l'écran le dit et renvoie vers « Une journée ». Les tableurs passent par CSV.
5. **Photo sans permission CAMERA** (appli Appareil photo du téléphone) ; **position du téléphone** approximative,
   au premier plan, lue une fois à la demande et envoyée à la montre comme une ville choisie.
6. **Cadran sans l'appli** : « Prières : appli Seli » dans la zone des prières (le toucher ouvre la fiche Play) ;
   « Ouvrez ou installez Seli » reste pour une appli installée mais jamais ouverte.

## 12/12/2026 — appli compagnon : 1er tour de revue et corrections

Quatre relectures (synchro, calcul, interface, sécurité) ; corrections faites et testées :

1. **Chaque envoi du téléphone est confirmé par la montre** : le message porte un numéro de demande que la montre
   renvoie dans son état. Sans écho en 12 s, le téléphone remet l'état réel de la montre et le dit. Une seule montre
   est suivie (la plus proche) ; le téléphone écoute les montres qui arrivent ou s'en vont.
2. **Capacité « seli_watch » gardée en release** (`res/raw/keep.xml`) : la réduction des ressources la retirait,
   le téléphone n'aurait jamais trouvé la montre une fois publié (vérifié avec `aapt2` sur l'APK release).
3. **Calendrier lu** : affiche à cheval sur deux mois, colonne du jour choisie (jour du Ramadan, date complète),
   Icha après minuit (jusqu'à 3 h), iqama et imsak sans en-tête (Fajr à vérifier s'il reste un doute) ; au plus
   800 jours.
4. **Caler sur ma mosquée** : les intervalles se mesurent depuis le Chourouq et le Maghrib de la mosquée ; le Fajr
   à intervalle part du Chourouq affiché (comme l'Icha depuis le Maghrib affiché, Q7 du 02/12).
5. **Confidentialité** : textes de la montre et du téléphone corrigés (« rien n'est envoyé au développeur ni à des
   tiers ; réglages et lieu échangés par les services Google pour montres »). La politique publiée et la section
   Sécurité des données de Play sont **à mettre à jour par Daouda avant d'envoyer le bundle du téléphone**.
6. **Téléphone en cible API 36** (exigée par Play pour les applis de téléphone depuis le 31/08/2026) ; la montre
   reste en API 35 (seuil Wear OS).
7. **ML Kit sans état du réseau** : essai sur appareil (Android 16) : la lecture marche, ses statistiques échouent
   (« Error scheduling event ») sans arrêter l'appli (`PageReaderDeviceTest`).
8. **Revues** : deux tours prévus, avec des relecteurs neufs pour le 2e ; un 3e si le 2e trouve encore des
   problèmes importants.

## 12/12/2026 — appli compagnon : 2e tour de revue et corrections

Trois relectures neuves (synchro, interface et sécurité du téléphone, calcul et lecture du calendrier). Corrections
faites et testées (450 tests verts, `PageReaderDeviceTest` sur l'émulateur de téléphone) :

1. **Refus de la montre** : un réglage inconnu (appli de la montre plus ancienne), un calendrier illisible ou une
   écriture impossible ne sont plus confirmés comme appliqués ; la montre renvoie le numéro marqué « ! » et le
   téléphone dit « La montre n'a pas pu prendre ce changement : mettez à jour Seli et la montre, puis réessayez. »
   (texte revu au 3e tour).
2. **Envois en file** : deux changements rapprochés partent l'un après l'autre, chacun attend sa confirmation ; seule
   la montre suivie est lue.
3. **Pages du calendrier gardées** si Android ferme l'appli pendant la photo (fichier privé, non sauvegardé) ; CSV
   d'Excel (Windows-1252) lus ; photo annulée effacée ; tableau lisible en très grande police ; états lus par TalkBack.
4. **Lecture du calendrier** : une date lue n'est gardée que si les lignes voisines la confirment ; une erreur
   (« 3O » pour 30, « 31 » pour 13, « 18/07 » pour 18/02) ne décale ni ne perd plus d'autres jours, et ne crée plus de
   mois fantôme ; la ligne prend la date que donnent ses deux voisines. Le second mois d'une affiche est lu même sans
   les dernières lignes du premier. Dates « 18.02.2027 » lues. Sans en-tête, une colonne proche du Maghrib ou du Dhohr
   (coucher du soleil, zawal : 10 min ou moins) met ces cases **à vérifier** ; un jour sans voisine aussi. Un nom
   centré sur deux colonnes (« Fajr » au-dessus de « Begins | Jamaat ») n'étiquette plus aucune des deux.
   Le 1er du mois mal lu reste vide (aucune voisine avant lui) : l'utilisateur le remplit.
5. **Mois lu deux fois** (affiche de mars, puis affiche du Ramadan qui finit le 9 mars) : chaque jour garde sa dernière
   lecture, le reste du mois est gardé. Corriger le mois d'une affiche de deux mois recale aussi le second.
6. **Réglages reçus** : un ajustement illisible fait ignorer la table au lieu de remettre l'ajustement à 0.
7. **Confidentialité** : le calendrier de la mosquée est cité parmi ce qui passe par les services Google pour montres
   (textes de la montre et du téléphone).
8. Espaces insécables dans « 30 min » et « 2 h 45 » sur la montre.

Limites connues, laissées en l'état :
- une affiche qui n'a **que** le jour du Ramadan (1 à 30), sans jour du mois ni date, est lue comme si le 1er du
  Ramadan était le 1er du mois choisi : l'utilisateur doit corriger le mois ou vérifier les dates ;
- **question pour Daouda** : quand le calcul ne donne rien (soleil de minuit, nuit polaire), la montre montre le
  message du cercle polaire même si le calendrier de la mosquée a les heures de ce jour. Faut-il suivre la mosquée ces
  jours-là ? (cas des villes au-delà du cercle polaire seulement).

Un 3e tour de revue est lancé : le 2e a encore trouvé des problèmes importants.

## 12/12/2026 — appli compagnon : 3e tour de revue et corrections

Deux relectures neuves (synchro et téléphone ; lecture du calendrier, avec essais chiffrés). Corrigé et testé
(463 tests verts, `PageReaderDeviceTest` sur l'émulateur de téléphone) :

1. **Versions différentes des deux applis** : la montre refuse tout l'envoi si une valeur ne se lit pas (nouvelle
   méthode de calcul, lieu ou prière inconnus) ; avant, elle appliquait le reste (ajustements calculés pour une méthode
   qu'elle ignore : heures fausses sans message).
2. **Résultat des 8 dernières demandes publié par la montre** : un refus n'est plus masqué par l'écho de la demande
   suivante (les pages vérifiées étaient effacées alors que la montre avait refusé le calendrier). Échec d'écriture
   sur la montre : message à part (« La montre n'a pas pu enregistrer ce changement : réessayez. »).
3. Téléphone : état de la montre relu avant de conclure à un délai dépassé ; envoi seulement à la montre suivie ;
   page affichée juste après une relecture ; fichier des pages écrit d'un bloc ; « Envoyé » gardé en tournant l'écran.
4. **Mois lu sur deux affiches** : fusion prière par prière (un jour incomplet sur la seconde affiche ne retire plus les
   heures de la première).
5. **Lecture du calendrier** :
   - photo penchée (1 à 3°) redressée : la fin d'une ligne ne se mêle plus à la suivante ; deux heures dans la même
     case → case vide ;
   - les dates des lignes sont choisies sur le Chourouq, le Dhohr et le Maghrib, qui ne dépendent pas de la méthode ;
     les mois voisins du mois proposé sont essayés (sauf mois choisi par l'utilisateur) ; les jours de la semaine
     écrits doivent coller ; si deux lectures des dates se valent, ou si le Chourouq ou le Maghrib s'écartent de plus
     de 12 min du calcul, **toutes les cases sont à vérifier** ;
   - lignes prises dans l'ordre (aucune date lue) : seulement sans trou, et toutes les cases à vérifier ;
   - année écrite lue (CSV d'une année : 14 mois), dates « 18.02. » et « 18.02.27 », « Vendredi 1 » ;
   - Fajr et Icha jusqu'à 2 h d'écart au calcul (Icha fixée à 20:00), Asr 1 h 30 ;
   - page sur 24 h : jamais relue sur 12 h ; iqamas en bloc séparé reconnues ;
   - doutes : une case n'est douteuse par ses voisines que si elle rompt aussi la suite des heures de l'affiche
     (Lille en été : plus de doutes à tort).

Limites connues, laissées en l'état :
- tableau en deux blocs côte à côte (1–15 | 16–31) : seul le bloc de gauche est lu ;
- deux lignes de texte par jour (date hégirienne sous la date) : la page n'est lue que si elle fait le mois sans trou ;
- sans en-têtes, « imsak | Fajr » ou « adhan | iqama » : toute la colonne est à vérifier (31 doutes) ; une seule
  question par colonne (« adhan ou iqama ? ») serait plus simple : **idée pour plus tard, à valider par Daouda**.

Un 4e tour de revue est lancé (le 3e a trouvé des défauts importants).

## 12/12/2026 — appli compagnon : 4e tour de revue et corrections

Deux relectures neuves (synchro et téléphone ; lecture du calendrier, avec essais chiffrés). Le relecteur du lecteur a
trouvé des **régressions dues au 3e tour** : une affiche de juin sans en-têtes lue comme juillet sans aucun doute, et
l'iqama ou l'imsak pris pour le Fajr en été. Corrigé et testé (477 tests verts, `PageReaderDeviceTest` sur l'émulateur
de téléphone ; 8 des 10 nouveaux tests du lecteur échouaient sur la version d'avant) :

1. **Synchro** : une demande absente du résultat publié par la montre n'est jamais crue faite (« non confirmé ») ;
   l'état affiché est l'état publié avec les demandes en attente par-dessus ; un échec d'envoi ne touche que sa
   demande ; relecture attendue 9 s ; un message que la montre n'a pas pu traiter (erreur, délai) est noté
   « non enregistré ».
2. **Pages du calendrier** : gardées avec leur lieu (un autre lieu ne les reprend pas) ; pages changées pendant l'envoi
   gardées ; un jour lu sur deux affiches prend **la dernière lecture complète** (5 prières), sans mélanger deux
   affiches (remplace la fusion prière par prière du 3e tour) ; écriture du fichier groupée.
3. **Lecture du calendrier** :
   - les dates sont choisies sur le Chourouq, le Dhohr et le Maghrib seuls (le Fajr et l'Icha d'une méthode éloignée
     faisaient lire juin comme juillet) ; un mois autre que celui proposé, sans date complète ni jour de la semaine
     écrits pour le confirmer → **toutes les cases à vérifier** ;
   - colonne du jour hégirien (même décalée de 1 ou 2 jours) reconnue et écartée ;
   - une colonne de dates complètes écrites l'emporte ; dates avec le nom du mois lues (« 1 mars », « 3 Mar »,
     « Wed 3 Mar », « 1er janv. 2027 ») ; tableau d'un an sans l'année (septembre à août) ;
   - page haute penchée (jusqu'à 5°) redressée aussi en largeur ;
   - Fajr ou Icha sans en-têtes : s'il reste une autre colonne qui pourrait l'être (imsak à 18°, iqama par paliers),
     la prière est à vérifier ;
   - jours de la semaine lus seulement dans la case du jour (« Mon cours » dans une colonne de notes n'est pas un
     lundi) ; tous contredits → lecture sans ce contrôle, toutes les cases à vérifier ;
   - erreurs de 5 min sur l'affiche signalées même quand le calcul est régulier.

Limites connues, laissées en l'état :
- deux montres reliées au même téléphone : seule la montre suivie est lue et reçoit les envois ;
- tableau en deux blocs côte à côte ; deux lignes de texte par jour (voir 3e tour) ;
- dates « 01.03 » lues comme une heure (1 h 03) quand rien d'autre ne les distingue.

Un **5e tour** de revue est lancé, centré sur la lecture du calendrier (chaque tour y a trouvé des régressions) et sur
les changements de synchro du 4e tour.

## 12/12/2026 — appli compagnon : 5e tour de revue et corrections

Deux relectures neuves. La synchro n'a plus de défaut grave ; le lecteur du calendrier, relu sur des affiches lues
**mot à mot** comme le fait ML Kit (« 1 Mar » en deux morceaux), en avait encore. Corrigé et testé (492 tests verts,
`PageReaderDeviceTest` sur l'émulateur de téléphone ; chaque nouveau test échouait avant la correction) :

1. **Synchro et pages** : pages écrites en quittant l'appli (un changement des 300 dernières ms était perdu) ; même
   photo lue deux fois : le mois corrigé est celui de la page affichée ; la montre publie le résultat des
   **32** dernières demandes (au-delà de 8 changements rapprochés, faux « non confirmé ») ; le délai d'une demande
   n'abandonne plus une demande encore en route.
2. **Lecture du calendrier** :
   - dates écrites ou jours de la semaine ne confirment le mois que si le Chourouq et le Maghrib collent au calcul
     (colonne hégirienne « 22/09 » lue comme septembre ; février et mars 2027 commencent le même jour) ;
   - deux colonnes du même nom (« Asr Mithl 1 | Asr Mithl 2 ») : le calcul de l'utilisateur départage, à vérifier si
     elles sont proches ; Asr sans en-têtes avec une autre colonne possible (jama'a) : à vérifier ;
   - en-tête sur deux niveaux (« Asr » au-dessus de « Begins | Jamaat ») et mots d'une même case réunis ;
   - « Ichraq » / « Doha » écartés ; Chourouq lu plus de 6 min après le lever calculé : à vérifier ;
   - chiffre mal lu (2↔7, 3↔8, 4↔9 : 5 min) à vérifier ; photo prise de biais (perspective, jusqu'à ±15 %) lue ;
   - CSV d'Excel avec les secondes, dates « 2027-03-01 », « 1-Mar-27 », « Mon 1st March » ;
   - Abidjan (deux mois voisins aux heures presque égales) : plus de doutes à tort quand le mois est écrit en titre.

Limites connues, laissées en l'état :
- erreur d'une minute (5↔6, 8↔9) : indétectable ;
- CSV au format américain (« 03/01/2027 ») : tout à vérifier ; Abidjan sans titre en novembre : tout à vérifier ;
- en-têtes écrits sous le tableau : non lus (seulement au-dessus) ;
- montre : une écriture de plus de 10 s qui aboutit quand même est notée « non enregistrée » (réessayer est sans
  danger) ; au lancement, la première lecture peut venir d'une ancienne montre gardée par le téléphone (variante de
  la limite des deux montres).

Un **6e tour** court et ciblé est lancé sur le nouveau code (choix des dates, en-têtes, perspective ; fermeture de
l'appli et délai d'attente). Toutes les affiches des tests sont simulées : **de vraies photos d'affiches** seraient
le meilleur contrôle (demandé à Daouda).

## 12/12/2026 — appli compagnon : 6e tour de revue et premières vraies photos

**6e tour** (relectures courtes du nouveau code). Corrigé et testé :
- synchro : un envoi annulé par les services Google compte comme un échec (une demande restait en attente pour
  toujours, boutons bloqués) ; plus aucune écriture des pages après la fermeture de l'appli ;
- lecteur (quatre régressions du 5e tour, deux défauts plus anciens) : affiche anglaise en deux blocs nommés
  (débuts puis jama'as) : le premier bloc est gardé ; colonne hégirienne « jj/mm » écartée (sous les tropiques, le
  lever et le coucher changent trop peu pour trancher) ; colonnes de dates repérées par leur place (une colonne du
  jour du Ramadan vide avant le Ramadan faisait lire février comme mars) ; note au-dessus des en-têtes ignorée ; deux
  tableaux l'un sous l'autre ne sont pas une perspective ; Chourouq comparé au lever astronomique (méthode Diyanet).

**Vraies photos** : Daouda a photographié le calendrier 2027 de l'ACMDS (Niort) : sept photos (janvier en entier, de
près et coupé à gauche ou à droite, février pendant le Ramadan, avril, juin). Lues par ML Kit sur l'émulateur de
téléphone (outil `PosterDumpTool`) ; heures de l'affiche recopiées à la main et vérifiées contre la lecture de ML Kit.
Seuls les morceaux lus et les heures sont gardés dans le dépôt (`core/src/test/resources/affiches`), **pas les
photos** (adresse et téléphone de la mosquée et de l'imprimeur visibles, objets personnels autour).

Ce que les photos ont révélé, que les affiches simulées ne montraient pas, et corrigé :
- photo prise de biais : la pente des lignes change du haut au bas de la page (1,7° → 4,4°) ; une pente unique
  laissait le 1er du mois coupé en deux ;
- le texte des bandeaux de côté (« 1449 », « Achoura », « POUR PLUS D'INFOS ») comptait comme des lignes du tableau
  et cassait le rang des jours (1er et 17 janvier perdus, puis des semaines entières sur les photos plus penchées) ;
  les lignes se forment maintenant sur les heures, et le rang vient de l'écart entre lignes ;
- le mois proposé était **juin** pour la page de février (« Juin » deux fois dans le bandeau des fêtes,
  « FÉVRIER » une fois en tête du tableau) : le mois écrit au-dessus du tableau compte maintenant dix fois plus.

Résultat : chaque case lue par ML Kit est juste, **aucune case à vérifier**, sur les cinq photos entières (186, 185,
168, 178 et 170 cases ; les autres n'ont pas été lues par ML Kit : reflets). Les deux photos coupées (trois
colonnes) ne donnent rien plutôt qu'une lecture devinée. Photos réduites par l'envoi (1659 × 2212) : les originales
du téléphone seraient encore mieux lues.

Un **7e tour** court est lancé sur ces changements de structure (regroupement des lignes, rang des lignes, pente
variable, colonnes de dates par leur place).

## 12/12/2026 — appli compagnon : 7e tour de revue, fin des revues sur affiches simulées

7e tour court sur les changements de structure du lecteur. Corrigé et testé (514 tests verts, `RealPostersTest`
toujours sans aucune case à vérifier) :
- pente mesurée sur toute la ligne, et non plus entre deux heures voisines, page redressée deux fois : sur 810 pages
  simulées serrées et penchées (jusqu'à 4,5°), les cases fausses sans doute passent de 553 à 7, les cases perdues de
  4081 à 802 ;
- un mot à mi-chemin de deux lignes (colonne des jours décalée d'une demi-ligne) n'est rattaché à aucune : la page
  est lue sans dates, tout à vérifier, au lieu d'un mois décalé d'un jour ;
- colonnes de dates étroites côte à côte (« jour du Ramadan | jour du mois ») séparées ;
- une ligne sur deux illisible ne fait plus perdre les autres ; lignes vides d'un tableur sautées ;
- deux mois écrits autant de fois : le premier écrit l'emporte (« Décembre – Janvier »).

Limites connues, laissées en l'état : colonne des jours décalée de 0,7 ligne ou plus (elle est géométriquement sur
la ligne suivante) ; tableau très serré et très bruité : rarement une ou deux cases fausses d'une à deux minutes ;
jours de la semaine seuls (sans numéros) avec un trait épais : rien lu.

**Décision (Claude, 12/12)** : les revues sur affiches simulées s'arrêtent là. Les derniers tours ne trouvent plus que
des cas extrêmes, tandis que les vraies photos sont lues sans faute. La suite se fait sur de **vraies photos**
(autres mosquées, affiches anglaises, colonne Ramadan, photos penchées), chacune ajoutée à `RealPostersTest`, et
sur l'essai de bout en bout montre ↔ téléphone.

## 13/12/2026 — essai sur la vraie montre et le vrai téléphone, revue de design

1. **Rappel de l'Icha reçu à 18:31 au lieu de 18:25** (Pixel Watch 3, Seli 1.0.0 du test interne) : l'heure exacte
   n'était pas autorisée, et le bouton de la 1.0.0 faisait planter les Paramètres (corrigé dans la 1.0.1 et la 1.0.2).
   Sans elle, Android peut retarder un rappel de plusieurs minutes (fenêtre des réveils et un seul réveil toutes les
   9 minutes en veille) ; le « au pire 1 min 30 s » écrit dans `Reminders.kt` est faux, à corriger.
2. **Accord de Daouda** : Seli du test interne désinstallée de la montre, versions de test (appli, cadran, appli
   téléphone) installées sur sa montre et son téléphone ; une fois validé, on nettoie et on repasse par le test interne.
3. **Essai de bout en bout réussi** (BC134) ; défauts relevés et corrigés en revue de design (BC135).
4. **En attente de Daouda** : comment faire connaître l'appli téléphone (propositions A montre, B « Caler sur ma
   mosquée » de la montre, C fiche Play) ; lieu d'un calendrier importé (ville réglée ou lieu de la mosquée).
5. **Faire connaître l'appli téléphone** (réponse de Daouda) : A, B et C ensemble. Sur la montre, un bouton « Appli
   Seli pour téléphone » ouvre la fiche Play sur le téléphone : à la fin de l'accueil, juste avant « Terminé » (on le
   voit en descendant jusqu'au bouton), en bas des Réglages, et sur « Caler sur ma mosquée ». Il n'apparaît que si
   l'appli du téléphone n'est pas installée, et jamais avec un iPhone. Les fiches Play ont un paragraphe sur l'appli.
6. **Ville d'un calendrier importé** (réponse de Daouda) : le téléphone affiche la ville du calendrier, par défaut la
   ville réglée, avec la possibilité d'en choisir une autre. Les heures lues sont vérifiées avec le calcul de cette
   ville ; la montre ne suit le calendrier que dans cette ville et ses environs (25 km), et le téléphone le dit quand
   ce n'est pas la ville réglée.
7. **Qibla sur le téléphone** (demande de Daouda) : un onglet « Qibla » dans l'appli du téléphone, avec la même
   boussole que la montre (déclinaison magnétique, vibration face à la Qibla, champ perturbé signalé), pour la ville
   réglée sur la montre (aucune position demandée). Calibration : une carte au-dessus de la boussole quand le
   téléphone la dit imprécise, sans écran à passer ; « Face à la Qibla » n'est pas affiché tant qu'elle est imprécise
   ou que le téléphone n'est pas à plat. L'onglet « Ma mosquée » devient « Mosquée » pour tenir sur une ligne avec
   cinq onglets. Le téléphone n'est pas plus précis que la montre (même genre de boussole) : il apporte un grand
   écran et une calibration plus simple.

## 14/12/2026 — attente pendant la recherche de la position

1. **Écran pendant une attente** (question de Daouda : la montre passait en veille, l'heure sur l'appli floutée, puis
   revenait au cadran pendant « Recherche de la position… ») : l'attente est raccourcie, et l'écran reste allumé
   seulement pendant la recherche de la position (25 s au plus sur la montre, 20 s sur le téléphone), puis s'éteint
   normalement. Pas d'écran allumé ailleurs dans la configuration : les autres étapes attendent un geste de
   l'utilisateur, pas une réponse de la montre.

## 14/12/2026 — fluidité jugée sur la version du test interne

1. **Versions de débogage gardées pour les essais** sur la montre et le téléphone : elles donnent plus
   d'informations, et leurs saccades sont normales (BC140 : 15 à 18 % d'images en retard en débogage, contre 0,6 à
   5 % en version optimisée).
2. **Une interface fluide est une condition de base** de chaque appli. Elle se juge sur la version sans débogage,
   celle du test interne Play : défilements, retours, démarrage. Case ajoutée dans `avancement.md`
   (« Avant publication »). Décision commune à tous les projets, relayée par la session de Temps visible.
2. **Proposer l'appli du téléphone** (règle commune de Daouda du 14/12 pour toutes ses applis,
   `temps-visible/docs/regle-appli-telephone.md`, transmise par la session Temps visible) : remplace le point 5 du 13/12.
   Proposer, jamais insister. Seulement si le téléphone est un Android **relié en ce moment** (une montre seule se dit
   « Android »), si l'appli n'y est pas (capacité `seli_phone`, 3 s au plus) et si l'utilisateur n'a pas répondu « Ne
   plus proposer » (réglage local de la montre). Trois endroits : dernière page de l'accueil (« Aussi sur votre
   téléphone », « Ouvrir sur le téléphone », « Plus tard ») ; ligne « Appli du téléphone » juste avant Réglages sur
   l'écran du jour (page avec « Ne plus proposer ») ; Réglages, toujours (« Installée sur le téléphone » ou la page).
   Chaque page dit d'abord trois avantages : importer le calendrier de la mosquée, régler Seli sur grand écran, la
   Qibla avec la boussole du téléphone. Plus de bouton sur « Caler sur ma mosquée » : la phrase qui renvoie à l'onglet
   « Mosquée » reste quand l'appli est installée (un état, pas une proposition).


## 14/12/2026 — appli du téléphone : textes et « Caler sur ma mosquée »

1. **Textes des trois avantages** (importer le calendrier de la mosquée, régler Seli sur grand écran, la Qibla avec la
   boussole du téléphone) : acceptés pour l'instant ; Daouda dira s'il voit quelque chose à changer.
2. **« Caler sur ma mosquée », appli du téléphone absente** : critère de Daouda, « si c'est pertinent, oui ». Jugé
   pertinent : c'est là que l'utilisateur veut suivre sa mosquée, et l'import du calendrier de l'année (exact, que seul
   le téléphone sait faire) vaut mieux que le calage. Une phrase, **sans bouton**, qui renvoie à Réglages, « Appli du
   téléphone » ; mêmes conditions que la règle commune (Android relié, appli absente), et rien après « Ne plus
   proposer ». Quatrième endroit propre à Seli : `PhoneAppRule.Place.MOSQUE`, testé.
3. **Import des 12 mois du calendrier** : toujours proposé (Daouda : « c'est toujours bien »), il donne les horaires
   exacts de la mosquée pour chaque jour importé.
4. **Calendrier du Ramadan** (idée de Daouda) : l'onglet « Calendrier de l'année » devient « Calendrier », et les
   textes du téléphone et de la montre disent « calendrier de l'année ou du Ramadan » (textes validés). Le lecteur
   lisait déjà ces affiches (à cheval sur deux mois, colonne du jour du Ramadan).
5. **Calage sur un calendrier importé** (idée de Daouda : « une capture de janvier, et Seli se cale sur l'écart ») :
   à l'envoi d'un calendrier, bloc « Les autres jours » avec le calcul le plus proche de la mosquée pour les jours que
   le calendrier ne couvre pas, case « Caler aussi le calcul sur ce calendrier » (cochée, décochable) ; seulement pour
   la ville de la montre. Jours du Ramadan écartés (Icha des tarawih, Fajr avancé), sauf calendrier du Ramadan seul,
   avec une mise en garde. Sans un mois près de juin et un près de décembre, Seli demande de l'ajouter (Daouda :
   « s'il faut demander un horaire d'été et d'hiver, n'hésite pas »). Une seule saison se cale comme un seul jour
   (l'angle qui redonne l'heure sans ajustement, pas un Icha à intervalle fixe, faux l'été).
6. **Imsak de l'affiche** : quand la colonne est sûre (nommée « Imsak », ou sans nom entre l'imsak et l'iqama autour
   du Fajr) et l'écart constant (1 à 20 min), case « Reprendre l'imsak de l'affiche » dans le même bloc.

## 15/12/2026 — test interne de la montre et du téléphone ensemble

1. **Test interne ce soir, montre et téléphone ensemble** (feu vert de Daouda, relayé par la session seli-a6) : Daouda
   utilise Seli lui-même pendant une semaine. Version **1.0.3** : la Console a déjà la 1.0.2 (10002) sur les deux
   fiches, et le code a changé depuis (BC141 à BC146). Codes : montre 100031, téléphone 100030, cadran 10003
   (règle du 12/12). Gestes de Daouda : `docs/test-interne-1.0.3.md`.
2. **Android XR** (actif sur les deux fiches, relevé de la Console du 15/12) : recommandation de Claude, le décocher ;
   à confirmer par Daouda dans la Console.

## 16/12/2026 — corrections du test sur Pixel Watch 3 et Honor (version 1.0.4)

Demandes de Daouda après l'essai de la 1.0.3 en test interne. Codes : montre 100041, téléphone 100040, cadran 10004.

1. **Écran allumé là où l'on lit, choisit, attend ou fait un geste**, jamais sur les écrans qu'on regarde d'un coup
   d'œil (remplace la dernière phrase du point 1 du 14/12, « attente pendant la recherche de la position »). Limites
   sans aucun toucher, pour la batterie : 10 min là où l'on attend ou fait un geste, 2 min là où l'on lit ou choisit.
   Tableau des écrans : `avancement.md`, « Retours du test interne ».
2. **Accueil repris à la même étape** après une mise en veille, un retour au cadran ou un arrêt de l'appli.
3. **Validation** : coche ronde en bas des réglages de la montre, « Valider » sur le téléphone, puis « Enregistré »
   environ 1 s avec une vibration légère. Revenir en arrière enregistre toujours. Toucher un choix ne ferme plus l'écran.
4. **Configurer sur le téléphone** proposé dès l'accueil de la montre ; « Terminer » sur le téléphone fait avancer la
   montre.
5. **Position** : raison donnée quand elle échoue (localisation coupée, refus, délai), ville au choix à tout moment.
6. **Écran tactile exigé** dans l'appli du téléphone, pour écarter les TV et les box.
7. **Cadran ajouté avant l'appli** : Seli le repère (dates d'installation et aucun emplacement Seli actif), l'explique
   et ouvre la liste des cadrans. Une appli ne peut pas reposer un cadran à la place de l'utilisateur.
8. **Fiche du cadran** : bandeau « Horaires de prière avec l'appli Seli » et image du cadran sans l'appli.
9. **Calage sur la mosquée, jamais de date passée imposée** : la date qu'on a, aujourd'hui par défaut ; la deuxième
   date (prochain 21 juin ou 21 décembre) est à venir et facultative, avec un rappel unique à 10 h, refusable et
   désactivable dans les rappels. Les heures de la première date sont gardées d'ici là. Précision mesurée :
   `etude-calage-mosquee.md`, « Mesures du 16/12 ».
10. **Calibration de la boussole** : signe ∞ couché, anneau qui montre la précision en direct, passage automatique dès
    que le niveau est bon ; « Continuer quand même » toujours disponible. Pas de « Face à la Qibla » quand la précision
    est faible.
11. **Le téléphone suit la montre** : mêmes corrections, mêmes libellés, même version.
12. **Socle commun** : `ui/ScreenOn.kt` et `ui/Confirm.kt` sont faits pour être recopiés dans Stade, Temps visible et
    Léon Compagnon. Ces dépôts n'ont pas été modifiés (en pause).

### 16/12/2026 au soir — après l'essai de la 1.0.4 (pour la prochaine version)

- **Deuxième date du calage, l'année au choix** (complète le point 9) : Seli dit pourquoi l'autre saison aide, puis
  propose la dernière date passée **ou** la prochaine (en décembre 2026 : 21 juin 2026 ou 21 juin 2027 ; en juin, du 1er
  au 30 : 21 décembre passé ou à venir). Les heures du soleil sont les mêmes à une minute près d'une année à l'autre.
  Toujours facultative ; le rappel, lui, vise la prochaine date. Montre et téléphone.
- **Jeûne du lundi ou du jeudi, un jour spécial tombe le même jour** : rappel de la décision du 11/12 (nuit), inchangée :
  le jour spécial passe avant, une seule pastille à la fois.
- **Calibration de la boussole** (complète le point 10, 1.0.6). Constat de Daouda : montre portée à gauche, bougée à plat,
  rien ne réagissait. Mesuré sur sa Pixel Watch 3 : 76 s sans calibration à 21 h 31 ; puis, montre penchée dans tous les
  sens, précision bonne en 25 s environ, à la dixième inclinaison différente. Donc :
  - consigne « dans tous les sens, pas seulement à plat », plus facile montre dans la main (elle disait de la garder au poignet) ;
  - le ∞ se remplit à chaque nouvelle inclinaison (10 pour le remplir) ; il ne décide de rien, seule la précision compte ;
  - sur le chargeur (4 000 µT mesurés, l'aimant), « Retirez la montre de son chargeur » à la place de la consigne ;
  - calibration refaite quand on revient sur la boussole après une minute hors de l'appli (elle était sautée).
- **Retour dans l'appli après 15 minutes : l'accueil**, en haut de page, et non le dernier écran. Exceptions : première
  configuration et saisie des horaires de la mosquée. Montre et téléphone.

## 17/12/2026 — Veille r/WearOS : ce qui est retenu pour Seli (accord de Daouda)

Étude du 16/12 (sources religieuses par école, avis d'applis de prière, faisabilité). Daouda : tout faire, même ce qui
n'était noté qu'« à tester ». Développé à part de la 1.0.6 en test interne ; rien n'est publié sans son accord.
1. **Fiche Play** : commencer par « les horaires de votre mosquée », puis Ramadan automatique, méthode selon le pays, sans
   réseau ni publicité. Ne jamais promettre « exact partout ».
2. **Rappel avant la prière**, X minutes avant, au choix.
3. **Horaires montre verrouillée** : à vérifier sur la Pixel Watch 3.
4. **Consignes testeurs** en 5 étapes, sans formulaire.
5. **Iqama** : délai facultatif après l'adhan, par prière, désactivé par défaut.
6. **Adhan court** sur la montre, désactivé par défaut (revient sur « pas d'adhan en V1 ») : **retiré le 17/12 au soir**, voir plus bas.
7. **Anneau de la journée sur 24 h**, dans un second cadran : les 8 emplacements du cadran actuel sont tous pris.

**Temps conseillés en couleurs : non** (étude école par école). La prière obligatoire du moment se fait même tard ; les
moments déconseillés ou interdits (Muslim 831, Bukhari 586) visent les prières facultatives, et le rattrapage chez les
hanafites. Les bornes divergent selon les écoles. À rouvrir seulement avec l'avis d'un imam.

### 17/12/2026 — choix faits en codant (branche `nouveautes-1.1`, à confirmer par Daouda)

- **Rappel avant la prière** (5, 10, 15, 20 ou 30 min) : il s'ajoute au rappel à l'heure, pour chaque prière cochée.
- **Iqama** : heure affichée (Aujourd'hui, rappel), sans alerte à elle. Pas pour le Chourouq ni la Joumou'a ; rien si elle
  tombe après la prière suivante.
- **Adhan : retiré de la 1.1** (décision de Daouda du 17/12 au soir). L'extrait de 11 s saccadait et coupait (enregistrement
  saturé) ; l'adhan entier (2 min 34) a été essayé sur 5554 : le son d'un canal de notification est coupé par Wear OS quand
  l'interface du système libère sa mémoire (3 fois sur 3), il faut donc que Seli le joue elle-même (service au premier plan
  « lecture multimédia », déclaration Play avec vidéo), sans l'adhan du Fajr. Jugé peu utile au poignet (petit haut-parleur,
  2 min 34, montres souvent en silencieux) : la vibration reste. Code gardé dans l'historique : commits `41142ae` (extrait) et
  `f7882b4` (adhan entier, `AdhanService`), sur `nouveautes-1.1`.
- **Second cadran « Seli Anneau 24 h »** : midi en haut, minuit en bas ; prière en cours pleine, autres en contour ; rien entre
  le Chourouq et le Dhohr ; l'Icha va jusqu'au Fajr. Nom et identifiant `tech.bagaly.watchface.seli24` **provisoires** : à
  fixer avant tout envoi (définitifs une fois publiés).
- **Les six heures dans un seul emplacement** (`DayRing`, trois nombres) plutôt qu'une image : anneau net, veille légère.
- **Défaut vu deux fois, non expliqué** : sur l'émulateur Wear OS 6, le cadran 24 h a montré une graisse dans la police d'un
  autre cadran (Encre, puis Bogolan). Non reproduit ensuite en 47 essais (changement de cadran, réinstallation, mise à jour,
  langue), sur les deux cadrans de Seli. À surveiller sur la Pixel Watch 3.

## 19/12/2026 — retours de Daouda après quelques jours sur la Pixel Watch 3

- **Pas et batterie en 24 px** (20 avant), **date en 21 px** (19 avant) sur le cadran « Seli Prière » : trop petits au
  poignet. La ligne du bas grandit de 4 px autour du même centre, pile et empreintes agrandies d'autant. La date reste en
  21 px : en 22, « mer. 30 sept. · 29 Dhou al-hijja 1448 » dépasserait l'emplacement (354 px). Aperçus du sélecteur à
  reprendre avant la prochaine version.
- **Seconds cadrans mis de côté** (anneau 24 h, pistes A à F du canevas « propositions de second cadran ») : pas pour
  l'instant.
- **Idée pour plus tard** (liste « après ») : un cadran qui garde les prières de Seli **et** des données de santé
  (fréquence cardiaque, pas…), par des emplacements de complication avec les fournisseurs du système, jamais
  `[HEART_RATE]` ni `[STEP_COUNT]`. Daouda garde le cadran actuel pour la V1 : sobre, pour ceux qui veulent surtout les
  horaires.
- **Batterie** (relevé du 19/12, 1 j 19 h sur batterie, écran toujours allumé) : l'appli Seli compte pour 1,5 % de la
  dépense (20 réveils, un par rappel), le moteur des cadrans 15 %, l'écran en veille 21 %, Fitbit 17 %.

## 20/12/2026 — second cadran prière + santé : principes (accord de Daouda)

- **Cadran autonome, que Seli complète** : beau et complet sans l'appli ; avec Seli, la prière et la date hégirienne
  s'ajoutent. Sans Seli, **rien ne doit sembler manquer** : le cadran dessine un décor là où Seli écrit (soleil
  levant, fleurons…), et l'emplacement de Seli le recouvre d'un fond noir quand il a des données. Même règle pour les
  emplacements vides (cœur, emplacement libre) : un guichet appartient à son emplacement. Cas « Seli jamais
  installée / jamais ouverte / désinstallée » à essayer sur Wear OS 4 et 6.
- **Six éléments**, d'après la veille du 19/12 (`docs/veille-concurrence.md`) : heure ; date grégorienne et
  hégirienne ; prière en cours, suivante et temps restant ; batterie ; pas ; fréquence cardiaque ; un emplacement
  libre (météo, calories, sommeil…).
- **Style « classe »** et accessibilité dès la maquette : données à 20 px au moins (24 px pour les valeurs), veille
  dessinée pour chaque style, TalkBack, contraste. Trois styles proposés (canevas « Seli — propositions de second
  cadran », rangée du 19/12) : Atelier, Zellige, Épure. Choix en attente.
- **Pas de motif religieux ou « islamique »** dans le design (porte de mosquée, zellige…) : un cadran classe et
  fonctionnel, où la prière est mise en avant par la place et la taille, pas par le décor. Sans Seli, la place de la
  prière montre une donnée utile (prochain lever ou coucher du soleil, fournisseur du système), pas un ornement ;
  noire et équilibrée si la montre ne donne rien. Zellige et Arche écartées (motifs) ; Épure préférée à Atelier.
- **Secondes** : toujours proposées, en réglage du cadran (activées par défaut), jamais en veille.
- **Un bord gradué doit donner l'heure** (traits allumés jusqu'à la minute, trait long pour l'heure, point des
  secondes), sinon pas de bord gradué.
- **Calories ajoutées** (demande du 20/12) : un emplacement de plus, sans fournisseur du système (Fitbit, Samsung
  Health…) ; vide tant qu'on ne l'a pas choisi, et il ne dessine alors ni icône ni nombre.

### 20/12/2026 — calibration de la boussole, après l'essai enregistré sur la Pixel Watch 3 (1.1.1)

- **Mesuré** : ∞ rempli en 3 s, précision encore « faible », puis recalage par le système de la montre 16 s après le retrait du
  chargeur, une fois la montre remise en mouvement. Seli suivait bien ; l'écran, lui, paraissait figé. Cause du blocage de
  45 s de 14 h 53 (chargeur quitté depuis 13 h) : non enregistrée, donc inconnue.
- **La précision passe avant la vitesse** (Daouda) : pas de correction calculée par Seli. Essayée sur ces mesures, elle écarte la
  direction de 5° en général et de 19° au pire après 3 s, de 4° et 10° après 35 s, par rapport à la montre calibrée.
- **L'écran dit ce qui se passe** : ∞ rempli, « La boussole se recale… Continuez le geste, cela peut prendre plus d'une minute. »,
  et la part suivante de l'anneau bat ; immobile 3 s, « Bougez encore : la boussole ne se recale qu'en mouvement. » Montre et
  téléphone. Le temps passé sur le chargeur ne compte plus dans les 30 s de « Calibration difficile ».
- **Vibration nette** à « Boussole calibrée » (0,75 s), montre et téléphone.
- **Journal de la boussole** dans la version de test interne de la montre : un fichier sur la montre, jamais envoyé, sans position.
  À couper avant la production (`COMPASS_JOURNAL`, `construire.py --production` le refuse).

### 21/12/2026 — calibration de la boussole, deuxième essai sur la Pixel Watch 3 (1.1.1, journal)

- **Mesuré** : ∞ rempli en 2 s, puis **62 s** de mouvement continu avant que le système de la montre se recale (correction
  de 15 µT sur un axe) ; précision « bonne » 66 s après l'ouverture. Le geste était correct : la durée vient du système.
- **Les 16 s du 20/12 ne valent pas comme mesure** (Daouda) : la montre avait déjà été bougée en tous sens avant.
  Durée à retenir : **une minute environ**, comme l'annonce l'écran.
- Champ tombé à 17-21 µT vers 13 h 53 min 14 s et 13 h 53 min 32 s, avant la fermeture (13 h 53 min 36 s) et avant la
  mise sur le chargeur (13 h 53 min 48 s, journal de la batterie) : cause inconnue (chargeur approché ?). Message
  « Champ magnétique perturbé » non remarqué ; le journal ne note pas cet avertissement.

### 20/12/2026 — seconds cadrans : cinq retenus, prix à décider

- **Cadrans retenus par Daouda** (dernières versions du canevas « Seli — propositions de second cadran ») : Épure en
  couleurs, Horizon en couleurs, Galet plus vif, Halo aurore, Aiguilles (coloris Terre, Nuit et Sauge). Plus de nouvelle
  proposition. Reste ouvert : la place des secondes d'Épure.
- **Prix : proposé, pas encore décidé.** Cadrans gratuits, Seli (1,99 €) seul produit payant, sorties un par un. Étude et
  sources : `docs/veille-concurrence.md`, relevé du 20/12/2026.

## 23/12/2026 — Seli gratuite, version de production (décisions de Daouda)

- **Seli est publiée gratuite, sans publicité** (remplace « appli payante 1,99 € » du 01/12 et du 12/12, et la proposition du 20/12
  « cadrans gratuits, Seli payante »). Tout ce qui sert à prier est gratuit, précision comprise : horaires, méthodes, ajustements,
  import du calendrier, rappels, Qibla, Ramadan, Aïd, tuile, complications, cadran Seli, langues, silencieux automatique.
- **On ne vend que du confort** : des cadrans à 1,99 € (Aiguilles et Galet d'abord), proposés dans un écran « Cadrans ». Ne
  jamais rendre payant ce qui était gratuit.
- **Langues** : français, anglais, arabe, turc, ourdou ; indonésien en attente (pas de relecteur).
- **Une branche par chantier**, rien dans `main` sans accord ; pendant le Ramadan, corrections seulement.
- **1.1.2** = version de production, sans le journal de la boussole (branche `production-1.1.2`).
- **Vérifié le 23/12 sur `emulator-5554`** (Wear OS 4) : en veille, le cadran Seli garde la prochaine prière et son heure, et passe
  seul à la suivante (Dhohr 12:51, puis Asr 14:41 à 12:52). À la plus petite police d'Android (0,85), accueil, 7 jours, Qibla,
  réglages et tuile restent lisibles, rien de coupé. Appli téléphone : vue sans montre associée seulement.

## 23/12/2026 — arabe, turc et ourdou : ce qui a été fait et constaté (branche `langues-ar-tr-ur`)

Demande de Daouda. Choix faits par défaut, **à confirmer** ; les hésitations de mots sont dans `docs/langues/questions-<langue>.md`.

- **Chiffres** (arabe et ourdou) : réglage « selon la langue / orientaux / 0-9 ». Par défaut, ce que fait Android : ١٢٣ pour l'arabe
  d'Égypte, 0-9 pour l'arabe du Maghreb ou des Émirats et pour l'ourdou du Pakistan. Réglé séparément sur la montre et le téléphone.
- **Sens de lecture** : tout est en miroir, sauf le cadran, où la prochaine prière reste à gauche.
- **Tuile en arabe et en ourdou** : quatre lignes (la prochaine prière et les suivantes) au lieu de la grille de six heures, sans la
  date hégirienne. Les lignes de ces écritures sont plus hautes : la troisième rangée était coupée sur Wear OS 4 et 6. Côtés fixés
  par l'appli : Wear OS 6 inverse les rangées quand la montre est en arabe, Wear OS 4 non.
- **Aide de la tuile** : en arabe et en ourdou, on balaye vers la **droite** (vérifié sur Wear OS 4).
- **Cadran** : un `%d` calculé fait planter le moteur de Wear OS 4 avec les chiffres ١٢٣ (règle 11) ; deux morceaux de texte posés
  sur la même ligne sortent dans le désordre (règle 12). Corrigés sur cette branche. **Le cadran 1.1.2 de la branche
  `production-1.1.2` a le premier défaut** sur une montre réglée en arabe d'Égypte (5 plantages sur 9 chargements ; 0 sur 15 corrigé).
- L'image d'essai Wear OS 6 accepte l'arabe des Émirats, pas l'ourdou : l'ourdou se choisit alors dans Seli.
- **Défaut de Seli trouvé en photographiant ses complications sur un autre cadran** : « Jour spécial » (texte long) envoyait un
  titre fait d'espaces sans chasse. Sur Wear OS 4, tout cadran qui dessine ce titre plante et reste noir. Remplacés par des
  espaces insécables sur cette branche ; **la 1.1.2 a encore ce défaut**, dans toutes les langues (même code).
- **Rappel d'une seule heure** (iftar : « 18:19 ») en arabe et en ourdou : le système rangeait l'heure à gauche, loin du titre.
  Une marque de droite à gauche la remet du côté du titre.
- **Turc, petite complication « Jour spécial »** : « Bayram / Ramazan » se lisait à l'envers, et la veille de l'Aïd « Demain ? /
  Ramazan » faisait croire au Ramadan. Désormais « Bugün / Bayram » et « Bugün / Kurban » (à relire).
- **Page Méthode** : les heures d'exemple suivent maintenant le réglage « Chiffres » (elles restaient dans les chiffres de la montre).
- **Petit écran (192 dp)**, montre et tuile photographiées dans les trois langues, trois défauts corrigés : compte à rebours de la
  tuile coupé des deux côtés en turc (police plus petite sur petit écran, pour toutes les langues) ; titre turc de la page Méthode
  coupé (« Caminizin hesaplama yöntemi hangisi? ») ; cadran ourdou sans l'appli, en veille : message collé et dans le désordre,
  raccourci en « نماز: Seli ایپ ». La règle 12 de `lint_faces.py` a maintenant une marge de 12 % et repère ce cas.
- **« Jour spécial » vérifié avec la 1.1.2 en français** (Wear OS 4) : un cadran d'essai qui dessine son titre plante 3 fois sur 3,
  écran noir ; 0 sur 3 avec cette branche. Pas de report dans la 1.1.2 (décision du 24/12, plus bas).

## 23/12/2026 — cadrans payants Aiguilles et Galet : ce qui a été fait et constaté (branche `cadrans-payants`)

Cahier de Daouda : `docs/cadrans-payants/cahier.md`. Choix faits par défaut, **à confirmer** ; détail dans le compte rendu de chaque cadran.

- **Plan accepté par Daouda** : pas de calories (aucune montre ne les fournit aux cadrans) ni de cœur sur Wear OS 4 : notifications à ces places.
- **Paquets proposés, pas encore validés** : `tech.bagaly.watchface.aiguilles` et `tech.bagaly.watchface.galet`.
- **Aucune modification de l'appli Seli** : la complication « Prochaine prière » donne déjà l'heure, la durée et le temps écoulé.
- **Un paquet, trois paliers** : Wear OS 4 (format 1), 5 (format 2 : cœur et météo) et 6 (format 4). Le palier de Wear OS 5 n'a jamais été affiché
  sur un émulateur Wear OS 5.
- **Pas** : sur Pixel Watch, objectif réel donné par Fitbit (essai du 24/12). Ailleurs, la montre ne donne pas l'objectif : Aiguilles compte
  sur 10 000 pas, Galet dessine un cercle plein.
- **Sans météo, et toujours sur Wear OS 4** : phase de la lune.
- **Galet** : remplissage plus sombre que la maquette (`#117568` au lieu de `#2FD3B4`), le texte y tombait à 1,6:1 ; le fil qui coupait
  le texte est remplacé par deux petits traits.
- **Aiguilles** : petits cadrans de rayon 37 au lieu de 31, pour « 12 345 » et « 100 % » ; texte secondaire de Terre éclairci (4,51:1).
- **Limite commune avec le cadran Seli** : Seli installée après le cadran, il faut ajouter le cadran de nouveau. Seli désinstallée après coup
  (Wear OS 6) : la dernière prière reste affichée, donc fausse, jusqu'à ce qu'on repose le cadran.
- **TalkBack** : l'heure n'est pas lue en premier, la montre lit les emplacements avant le reste.
- **Temps restant en veille (Wear OS 4)** : Galet affichait « dans 37 min » au lieu de « dans 2 h 37 » pendant une minute, Aiguilles parfois une
  minute de trop. Corrigé : un seul texte sans condition, et le dernier chiffre de l'heure de la prière fixe la minute juste.
- **Essais sur la Pixel Watch 3** (24/12, accord de Daouda) : météo, veille, toucher et éditeur bons ; « Toujours allumé » activé le temps des
  captures, puis coupé de nouveau. Reste à Daouda : le pouls au poignet, la lisibilité dehors et le soir, l'écoute de TalkBack.

### 24/12/2026 — une seule prochaine livraison (décision de Daouda)

- **Pas de livraison de la 1.1.2 seule** : la prochaine livraison est le travail en cours. Tout est réuni une fois validé, au moment du
  passage en test interne. Les deux corrections de Wear OS 4 (cadran en arabe avec ١٢٣, « Jour spécial ») ne sont donc pas reportées
  sur `production-1.1.2`.
- Rien à fusionner entre les branches : `cadrans-payants` contient `langues-ar-tr-ur`, qui contient `production-1.1.2` (journal de la
  boussole coupé). Les fichiers 1.1.2 déjà construits ne sont pas à envoyer ; nouveau numéro de version à la prochaine construction.

### 24/12/2026 — relecture par un lien, code lisible (demandes de Daouda)

- **Relecture des langues par une page web** à partager, une par langue. Sans serveur : le relecteur valide ou corrige chaque écran,
  puis envoie ses réponses, en une ou plusieurs fois, par WhatsApp ou par copie.
- **Code lisible par un humain** : Daouda relit le code et apprend avec. Règle ajoutée à ses consignes globales ; pour Seli, passe de
  lisibilité sur une branche à part, après le travail en cours, sans bloquer la mise en production.
- **Aiguilles et Galet sur les mêmes pages de relecture** (accord du 24/12) : mots nouveaux, questions et fiches Play des deux cadrans,
  pour ne solliciter les relecteurs qu'une fois. Leurs autres textes sont ceux de Seli.
- **Aiguilles, icône de la batterie** (retour de Daouda sur sa montre) : pleine, elle s'arrêtait 4 px avant le bord. Corrigé, vérifié
  à 100, 95, 50 et 15 % sur Wear OS 4. Galet n'a pas ce défaut.
- **Aiguilles, date plus grande** (demande de Daouda, 24/12) : les deux lignes passent de 20 à 24 px ; les noms de mois hégiriens longs
  (plus de 18 caractères avec le jour et l'année) restent à 20 px pour ne pas toucher les index. Place gagnée en remontant les petits
  cadrans : 13 px en haut, 18 px en bas. Vérifié en français, arabe et turc sur Wear OS 4, en français sur Wear OS 6, actif et veille.

### 24/12/2026 — suite du chantier 3 : plan accepté par Daouda

- **Ramadan, pour Galet et Aiguilles** : Dhohr, Asr, puis « Iftar » quand Maghrib est la prochaine prière ; après l'iftar, Icha puis Fajr. L'imsak
  est sur la ligne du bas de Galet, jusqu'à son heure (jamais une heure passée). Le cadran Seli garde « Iftar » toute la journée.
- **Ligne du bas de Galet pendant le Ramadan** : « Iftar » tant que la pastille montre Dhohr ou Asr, l'iqama quand la pastille montre l'iftar.
- **Galet en WFF 2 minimum** : plus de Wear OS 4. Essais sur Wear OS 5 (5564), Wear OS 6 (5566) et un petit écran Wear OS 5 à créer.
- **Iqama** : complication à créer ; les iqamas du calendrier importé, ignorées jusqu'ici, sont à garder.

### 24/12/2026 — sept nouveaux cadrans (Daouda)

- Sept cadrans à venir, **tous payants**, utilisables **sans Seli et avec** : une seule version, qui s'adapte à ce qu'elle reçoit.
- Dépôt : proposé `cadrans-montres` pour les sept ; Aiguilles et Galet se terminent ici puis y seraient déplacés avant leur fiche Play. **À confirmer.**

### 24/12/2026 — prototype du réglage « Affichage » de Galet : un seul réglage suffit

Cadran jetable à cinq emplacements, essayé sur Wear OS 5 (5564) et Wear OS 6 (5566) :

- `[CONFIGURATION.affichage]` donne l'identifiant de l'option choisie dans une expression (WFF 2) : chaque emplacement est déclaré une seule
  fois et dessiné ou non selon le réglage.
- Le choix fait pour un emplacement est gardé quand on change de niveau (essai sur Wear OS 5 : « Alarme » choisie, puis les trois niveaux).
- **Un emplacement caché garde son toucher** : « Alarme » s'ouvrait en Épuré. Parade : dans la branche cachée, un `Launch` vers une activité
  qui n'existe pas, sur toute la zone ; le toucher n'ouvre plus rien, et l'action revient en Complet.
- La pastille se déplace par un `Transform` sur `y`. Wear OS 6 rogne le dessin à la zone de l'emplacement, Wear OS 5 non : la zone doit couvrir
  les deux positions.
- Pas encore vérifié : TalkBack (lit-il un emplacement caché ?) et la montre réelle.

### 24/12/2026 — suite du chantier 3 réalisée : ce qui a été fait et constaté (branche `cadrans-payants`)

**Appli Seli** (prochaine livraison) : deux complications pour les cadrans payants, règles dans `core/day/FaceDay.kt`.

- `FacePrayerService` : la prochaine prière avec un numéro stable (1 Fajr, 2 Chourouq, 3 Dhohr ou Joumou'a, 4 Asr, 5 Maghrib ou Iftar, 6 Icha),
  placé dans la borne basse de la jauge (numéro × 100 000). **Ne jamais changer ces numéros.**
- `FaceLineService` : « Iqama dans 8 min », iftar, imsak ou « Iqama 15:15 ». Iqama inconnue : rien.
- Iqamas du calendrier importé : lues seulement dans une colonne qui porte ce nom, pas pour la prière du vendredi. Elles servent aussi à l'écran
  Aujourd'hui et aux rappels. On les voit après l'import, mais on ne peut pas les corriger à l'écran.
- Date hégirienne : forme courte dans le titre quand la date dépasse 18 caractères (« 13 Dhul-qi. 1448 »).

**Galet** (Wear OS 5 et plus), écarts avec la planche :

- Ligne du bas à y 396 et jauges 8 px plus haut : avec une notification en attente, Wear OS dessine un point blanc dans un disque noir qui commence
  46 px au-dessus du bas ; à y 405, il mangeait le texte.
- Côtés : icône et valeur 15 px plus bas que la planche (les pixels demandés, donc un peu moins que « 8 à 10° »).
- Côtés vides au départ : Wear OS ne propose ni calories ni minutes actives, c'est à l'utilisateur de choisir. TalkBack y dit « Aucune donnée ».
- Cloche : icône de la montre (pleine), pas le trait de la planche ; le cadran ne sait pas si la donnée est bien celle des notifications.
- Pas sans objectif : piste grise, pas d'anneau rempli.
- « Iqama » en anglais aussi (le cahier disait « Iqamah »). WFF 4 n'apporte rien d'utile ici.

**Aiguilles** : mêmes données, « IFTAR » quand le Maghrib arrive, mois court à la taille normale, pas d'iqama.

**Défauts trouvés sur Wear OS 6 et corrigés** : les jauges et les côtés n'ouvraient pas leur appli ; côtés rognés ; « in 9 min » restait en anglais
après un changement de langue ; la lune se voyait sous l'iqama pendant le passage en veille.

**Après la publication** : ne plus changer l'ordre des emplacements d'un cadran. La montre range les choix de l'utilisateur dans cet ordre ; un
essai de changement les a mélangés (le pouls dans la pastille).

### 24/12/2026 — nettoyage des branches (demande de Daouda)

- But : à la fin, seulement `main`. Rien n'y est fusionné aujourd'hui : l'essai sur la Pixel Watch et l'accord de Daouda manquent encore.
- Branches locales supprimées, toutes contenues dans `cadrans-payants` : `caler-mosquee` (a4b5790), `nouveautes-1.1` (16c570f), `production-1.1.2`
  (a3601c3), `recette-1.0` (d27dbc8), `cadrans-aiguilles` (b2de1b4), `cadrans-galet` (23cd296). Pour en retrouver une :
  `git branch <nom> <numéro>`.
- Après l'accord : fusionner `cadrans-externes`, mettre `main` à jour, puis supprimer les autres.

### 24/12/2026 — Seli reliée aux cadrans externes (branche `cadrans-externes`)

Demande de Daouda : garantir que Seli donne tout ce qu'il faut aux 13 cadrans réalistes du dépôt `cadrans-montres`.

- **Push de `cadrans-externes`** accepté par Daouda, dépôt public compris.
- Choix faits seul, réversibles :
  - branche créée depuis `cadrans-payants`, la seule qui réunit les langues, Aiguilles et Galet ;
  - `docs/contrat-cadrans.md` fait foi pour tous les cadrans externes ; `WatchFaceContractTest` échoue si Seli s'en écarte ;
  - la liste de nos cadrans n'existe que dans `<queries>` du manifeste : Android ne montre à l'appli que ces paquets ;
  - l'aide nomme le cadran avec le nom lu sur la montre. S'il y en a plusieurs, le dernier installé avant l'appli ;
  - phrases turques de cette aide tournées en « … kadranı », car un suffixe ne s'accorde pas avec un nom inconnu. À relire ;
  - aucune donnée ajoutée : « Prochaine prière » suffit au temps restant et à l'avancement.
- **Polices mélangées entre cadrans** (défaut du cadran 24 h « vu deux fois, non expliqué ») : la session des cadrans l'a reproduit sur
  Wear OS 6, 4 fois sur 4 sans attribut `weight`, 0 fois sur 4 avec un `weight` différent par police. Nos quatre cadrans n'en déclarent
  aucun. Correction pas faite ni essayée chez nous : les cadrans sont en chantier sur `cadrans-payants`.

### 24/12/2026 — Aiguilles et Galet essayés sur la Pixel Watch 3 avec la nouvelle Seli

- **Montre de Daouda** : Seli 1.1.2 (variante « mesure », branche `cadrans-externes`) remplace la 1.1.1 du Play Store, avec son accord. Elle
  reste, avec les cadrans, jusqu'au test interne ; tout sera alors désinstallé pour repartir de zéro.
- **Vu et juste** : prière, temps restant, date, pas, météo et batterie, en actif et en veille ; toucher ; ligne « Iqama 07:20 » de Galet ; ses trois
  niveaux d'affichage. Avec Seli 1.1.1, les deux cadrans marchent aussi (sans l'iqama). Veille : Galet 6,2 % de pixels allumés, Aiguilles 4,4 %.
- **Défaut de Galet** : toucher les notifications ouvrait Seli, quatre fois sur quatre. Corrigé le 25/12 : ce fournisseur n'a pas d'action, donc
  la montre passait le toucher à la pastille et à la ligne du bas, dessinées dessous. Une zone muette les sépare maintenant.
- **Mise à jour d'un cadran déjà posé** : l'ancien Galet a gardé ses choix et les a mélangés, l'ordre des emplacements ayant changé.

### 25/12/2026 — les cadrans payants dans `cadrans-montres`, Seli 1.2.0 et test interne

Décisions de Daouda :

- **Aiguilles et Galet passent dans le dépôt `cadrans-montres`**, avec les 13 cadrans réalistes. Ici ne restent que les cadrans gratuits de Seli.
- Chaque session prépare ses bundles et un prompt pour l'appli Claude, qui remplit la Play Console. Rien n'est envoyé d'ici.
- **Seli propose les cadrans, les cadrans parlent de Seli dans leur fiche Play.** Côté cadrans, l'usage sans Seli vient d'abord. Le détail est laissé
  au jugement de la session.

Choix faits seul, réversibles :

- **Écran « Cadrans »** dans les réglages de la montre (avant « À propos »), et sur le téléphone dans Réglages et dans l'Aide. Cadran gratuit d'abord,
  mention « Payant » sans prix, « Installé » s'il l'est déjà. Ni bannière, ni fenêtre, ni notification, rien sur l'écran des prières.
- La montre cache les cadrans qu'elle ne peut pas installer : sous Wear OS 4, seulement Seli Prière et Aiguilles.
- **Une seule liste** : `OurFace`, dans `core/faces`. Un test vérifie qu'elle va avec `<queries>` du manifeste.
- **Condition de sortie** : un cadran absent du Play Store donne une fiche vide. Seli 1.2.0 et les cadrans de la liste sortent donc le même jour
  (« publication gérée » de la Play Console), ou bien on retire de la liste ceux qui attendent.
- **« Maghrib (Iftar) »** sur nos cadrans un jour de jeûne, au lieu de « Iftar » seul (demande de Daouda dans la session des cadrans). Le cadran Seli,
  la tuile et les rappels ne changent pas.
- `FacePrayerService` et `FaceLineService` entrent dans le contrat des cadrans, avec leurs tests : leurs numéros ne changent plus.
- **Polices** : une graisse déclarée par police dans les cadrans de Seli, pour ne plus prendre celle du cadran montré juste avant.

Constaté : une montre en allemand, espagnol ou portugais affiche Seli en **français** (règle du cahier), alors que les cadrans passent à l'anglais ou à
leur langue. On lit alors « in 7 min » et « Joumou'a » sur le même cadran. L'anglais serait plus logique : **à décider par Daouda**, rien n'est changé.

Réponses de Daouda, le 25/12 après-midi : les **15 identifiants** des cadrans payants (liste `OurFace`) sont **définitifs** ; les trois bundles de Seli
1.2.0 sont signés avec la clé d'envoi de Seli, pour le test interne.

Suite, le même jour : **les prix des cadrans payants se décident avant chaque mise en production**. Daouda envisage d'en sortir un ou deux par semaine, après les
avoir portés au moins une journée (à confirmer). Conséquence : le menu « Cadrans » de la 1.2.0 montre les 15 d'un coup, ce qui convient au test
interne seulement. Avant la production de Seli, il ne devra proposer que les cadrans déjà sortis.

**26/12/2026 — prix des 15 cadrans payants**, donnés par Daouda dans la session des cadrans, affichés en France taxes comprises : **1,99 €** pour Chrono,
Grande date et Eau ; **1,49 €** pour les douze autres, Aiguilles et Galet compris. Remplace le 1,99 € du 23/12 et « les prix se décident avant chaque
mise en production ». Aucun prix n'est écrit dans Seli ni dans ses fiches : Google Play l'affiche. Rien à changer dans la 1.2.0.
