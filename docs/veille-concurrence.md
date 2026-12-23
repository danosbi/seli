# Veille concurrentielle

Un relevé par date, le plus récent en haut. Ce sont des **pistes à examiner, pas des décisions** : ce que Daouda retient
va dans `docs/decisions.md`.

## Écartées, et pourquoi

Revu le 17/12/2026 après l'étude de chaque idée (décisions : `docs/decisions.md`, 17/12). **Ne pas les reproposer** sans
élément nouveau.

- **Temps conseillés ou moments makruh en couleurs** : les écoles divergent sur les bornes, et le jaunissement du soleil
  n'a pas d'heure reconnue (40 à 50 min avant le coucher selon la Diyanet, 15 à 20 min selon une autre source hanafite).
  Règle de Daouda : seulement si les sources sont claires **et** concordantes. À rouvrir avec l'avis d'un imam.
- **Une couleur par prière** : cinq couleurs à apprendre, peu sûres pour un daltonien ; l'accent unique montre la prochaine.
- **Anneau 12 h et spirale** : changent de contenu dans la journée, les moins lisibles ; l'anneau 24 h est retenu, dans un
  second cadran.
- **Batterie du téléphone** : hors sujet pour la prière, relevés souvent faux chez les autres. Une complication gratuite
  existe, à mettre à la place des pas.
- **Page d'inscription des testeurs avec Gmail** : contraire à « aucune donnée collectée » ; une page de consignes suffit.

## Relevé du 19/12/2026 : ce que les gens affichent sur leur cadran (second cadran prière + santé)

Études lues : enquête Islam et al. 2020, 237 porteurs (arxiv.org/abs/2009.00750) ; Dong et al. 2025, PLOS ONE, 435
cadrans Facer et 518 Huawei (doi 10.1371/journal.pone.0327647) ; Islam et al., 358 cadrans premium Facer
(arxiv.org/abs/2310.16185) ; « This Watchface Fits with my Tattoos », 386 sportifs (escholarship.org/uc/item/4d89x3jn).

- **Ce qu'affichent les porteurs** (enquête 2020) : pas 62 %, fréquence cardiaque 46 %, calories 44 %, distance 35 %,
  étages 23 %, sommeil et tension 13 %. Données les plus citées : batterie de la montre (165), température (158), pas (147).
- **Ce que proposent les cadrans** : batterie 90 % (Facer) et 93 % (Huawei), pas 85 et 97 %, fréquence cardiaque 72 et
  95 %, température 81 % (Facer), calories 74 % (Huawei) et 15 % (Facer).
- **Combien** : médiane de 5 données par cadran (porteurs comme cadrans Facer) ; les cadrans premium les mieux classés ont
  au moins 4 complications et moins de teintes ; 43 % n'ont qu'une teinte.
- **Comment** : « icône + nombre » est la forme la plus courante (pas, cœur, batterie) ; graphiques surtout pour
  calories, pas et batterie. Regard moyen sur le cadran : 3,8 s.
- **Pourquoi on personnalise** : soit plusieurs fois par jour, soit jamais ; raisons : la situation, l'esthétique et le
  **sens personnel**.
- **Pour Seli** : la météo, très demandée, n'est possible que par un emplacement libre (fournisseur d'une appli météo
  choisie par l'utilisateur) : WFF v1 n'a pas la météo et Seli n'a pas de réseau.

## Relevé du 16/12/2026

Source : r/WearOS, captures d'écran de Daouda du 16/12/2026.

### Seli

**Nefha Ezan Saati** (u/akifit, posté vers le 24/11, test fermé) — cadran Wear OS des cinq prières.
- Anneau extérieur découpé par prière (Fajr, Duha, Dhuhr, Asr, Maghrib, Isha), une couleur chacune ; **moments
  makruh grisés** (quand ne pas prier) ; la prière en cours reste vive, le reste s'estompe.
- Compte à rebours jusqu'à la prochaine prière et date hégirienne sous le 12.
- Trois anneaux au choix : 24 h ; **12 h où l'aiguille des heures pointe dans la prière en cours** ; « 12 Spiral »
  (deux tours tressés, les 12 h en cours devant, les 12 suivantes derrière).
- Aiguilles et heure numérique prennent la couleur de la prière en cours ; 5 emplacements de complications +
  batterie du téléphone à côté de celle de la montre.
- Les horaires viennent de leur appli gratuite (Nefha Hatim Vakti) installée sur le téléphone **et** la montre : même
  minute partout. Ni pub, ni compte. Wear OS 4+.
- Recrutement des testeurs : page d'inscription sur leur site (Gmail obligatoire), consignes en 5 étapes, garder le
  cadran 14 jours.

**À examiner pour Seli** : grisage des moments makruh (à faire valider sur le plan religieux et selon les écoles),
anneau 12 h « aiguille dans la prière », couleur de la prière en cours sur les aiguilles, batterie du téléphone ;
s'inspirer de leur page testeurs ; bien différencier Seli (Ramadan automatique, import du calendrier de la mosquée,
méthode de calcul selon le pays).

### Pour tous les projets : promo, testeurs, règles du sub

- Ce qui fait réagir : **donner quelque chose**. Wear Gestures : 50 codes promo, tous partis, 39 commentaires.
  Pigment : 20 testeurs recherchés via un groupe Google + code promo offert, 45 commentaires. Les posts sans offre
  font 0 à 6 commentaires. → confirme la stratégie de codes promo après la sortie.
- Le test fermé de 14 jours exigé par Google concerne les comptes personnels récents ; le compte « DAOUDA BENGALY »
  est antérieur à 2023 (à confirmer dans la Play Console avant de compter dessus).
- Règles r/WearOS à respecter pour chaque post : flair adapté (règle 4), **modèle obligatoire pour les posts d'appli**
  (règle 5 : nom de l'appli, description courte des fonctions, prix), **pas de post de cadran seul** (règle 7 : seuls
  Seli, Stade, Temps visible, Léon Compagnon peuvent y être présentés, en tant qu'applis), pas de spam (règle 6),
  pas de doublon de post de mise à jour (règle 12).
- Les testeurs du sub sont surtout sur **Galaxy Watch** (One UI) : prévoir les détails Samsung (bouton Retour, Now
  Bar) et chercher des retours sur Galaxy, la Pixel Watch 3 ne suffit pas.

Complément du 16/12/2026 :
- **Règle 8 du sub** : toute distribution de codes promo (giveaway) doit être approuvée par les modérateurs **avant** le
  post (« Message the mods »).
- Les cadrans sont interdits sur r/WearOS, mais on peut les présenter sur **r/androidwatchfaces** (~17,6 k membres) et
  **r/wearosfaces**.
- **Flairs** : Seli et Temps visible → « App - Paid - One-Time » ; Léon → « App - Free - In-app Purchases » ;
  recrutement de testeurs → « App - Testers Wanted ».
- **Les posts qui marchent** : titre « j'avais ce problème, alors j'ai fait… », puis une demande (testeurs, avis). Record
  fin août : BezelTape (la lunette tournante de la Galaxy Watch devient un mètre ruban), 406 votes et 68 commentaires.
  Détourner le matériel de la montre attire beaucoup.
- Fin août, un firmware Galaxy Watch aurait fait planter des services en boucle (aucune source retrouvée le 16/12) :
  **tester aussi sur Galaxy**.
- **Codes promo** : 500 par trimestre et par appli au plus, jamais en échange d'une note ou d'un avis Play.

## Relevé du 20/12/2026 : prix des cadrans et des applis de prière

Limite : les fiches Google Play n'ont pas pu être lues directement (page vide) ; ce qui suit vient de résultats de
recherche. Prix des cadrans My Prayer, d'ALFAJR et d'Islamic WatchFace : **non trouvés**, à relever à la main.

- **My Prayer** (le modèle le plus proche : appli + cadrans) : appli de montre indiquée gratuite sur une ancienne fiche,
  achats dans l'appli pour soutenir le développeur, deux cadrans (Classic, 8 complications ; Digital, 4), Wear OS 5 et plus ;
  plus de 5 millions de téléchargements de l'appli du téléphone selon une page de 2017.
- **Muslim Pro** : 12,99 $ par mois ou 34,99 $ par an (États-Unis). Avis d'un acheteur « à vie » qui doit repayer chaque année
  pour ne plus avoir de publicité. **Pillars** : gratuite et sans publicité (source secondaire).
- **Facer** : plaintes sur l'abonnement (4,99 $ par mois), sur les cadrans perdus à son arrêt et après le passage à Wear OS 5.
- **Nos 6 cadrans, 0 vente** : au 15/12, 2 ou 3 acquisitions chacun en 28 jours et 4 visiteurs sur la fiche de Léon (relevé de la
  Console). Le manque de visibilité vient avant le prix ; ces chiffres ne permettent pas de juger les prix.
- **Ventes de cadrans** : seulement des estimations de sites de suivi, peu fiables ; aucun témoignage de développeur trouvé.
- **Règles de Google Play** : gratuit → payant impossible, payant → gratuit possible ; promotion de 1 à 14 jours, 30 jours
  entre deux, **0 € permis** et temporaire ; 500 codes promo par trimestre et par appli ; aucune offre groupée entre
  applis dans les pages lues.
- **Watch Face Push** : une appli peut poser ses cadrans elle-même, à partir de Wear OS 6, un seul à la fois.

Sources : support.google.com/googleplay/android-developer/answer/ 6321495 (codes), 6334373 (prix), 7271135 (promotions) ;
developer.android.com/training/wearables/watch-face-push ; fiches Play com.haz.prayer et com.haz.prayer.watch.classic ;
apps.apple.com/us/app/muslim-pro-quran-athan/id388389451 ; fiche Play et Trustpilot de Facer.
