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

