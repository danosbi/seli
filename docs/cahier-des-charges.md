# Cahier des charges — Seli, horaires de prière & Ramadan (Wear OS)

> Version 1.0 — 29/11/2026 — Projet de Daouda Bengaly (Bagaly Tech)
> Statut : validé dans ses grandes lignes, décisions ouvertes en fin de document.
> Destinataire : Claude Code (développement) et Daouda (relecture fonctionnalité par fonctionnalité).

## 1. Résumé

**Seli** (« la prière » en bambara) : une appli Wear OS qui affiche **les horaires de prière** partout sur la montre (complication, tuile, cadran, widget Wear OS 7), calculés **sur la montre, sans réseau**, et qui passe **automatiquement en mode Ramadan** (suhoor, iftar, jour du mois) puis revient en mode normal.

- Une seule appli et une seule sortie : V1 + mode Ramadan + jours spéciaux + widget (le widget ne bloque pas la sortie).
- Aucune donnée collectée ni transmise. Pas de permission INTERNET.
- Objectif : tout développer maintenant et publier l'ensemble en une seule sortie dès la recette validée (**décembre 2026 visé**), bien avant le Ramadan 1448 (début prévu vers le 8 février 2027, selon l'observation de la lune).

## 2. Ce que l'utilisateur obtient

| Surface | Mode normal | Mode Ramadan |
|---|---|---|
| Complication (tous les cadrans) | « Asr 15:42 » / « Asr dans 1 h 12 » + anneau de progression | « Iftar dans 2 h 14 » + anneau jusqu'à l'iftar |
| Tuile | Les 5 prières du jour (+ Chourouq), la prochaine en avant, date hégirienne | Imsak/Suhoor, Iftar, « Jour 12 », puis les 5 prières |
| Cadran « Prière » (WFF) | Heure, prochaine prière, anneau du temps restant, date hégirienne | Même cadran, décor Ramadan (croissant), contenu Ramadan |
| Écran de l'appli | Horaires du jour + 7 jours, Qibla, réglages | Idem + calendrier du Ramadan |
| Widget (Wear OS 7) | Petit : prochaine prière ; grand : la journée | Petit : iftar ; grand : suhoor + iftar + jour |

Toucher la complication, la tuile ou le widget ouvre l'appli sur les horaires du jour.

## 3. Architecture

Deux paquets, car un cadran WFF ne peut contenir aucun code (`hasCode="false"`) :

| Paquet | Contenu | Langage |
|---|---|---|
| `tech.bagaly.seli` | Appli : calcul, réglages, complications, tuile, widget, écrans | Kotlin, Compose for Wear OS |
| `tech.bagaly.watchface.seli` | Cadran WFF v1 qui affiche la complication de l'appli | WFF XML (chaîne `tools/` existante) |

Emplacement proposé dans le dépôt : `apps/seli/` (appli) et `faces/seli/` (cadran).

### 3.1 Bibliothèques

- **Adhan Kotlin** (`com.batoulapps.adhan:adhan2`, licence MIT) : horaires, Qibla, Sunnah times. Garder la mention de licence dans « À propos ».
- **java.time.chrono.HijrahDate** (Umm al-Qura, intégré à Android) : date hégirienne, + décalage utilisateur.
- **androidx.wear.watchface.complications.datasource** : `ComplicationDataSourceService`.
- **androidx.wear.tiles + protolayout** : tuile.
- **Widget Wear OS 7** : API widgets de Wear OS 7 (Glance / RemoteCompose, à confirmer au moment du développement).
- **Liste de villes hors ligne** : GeoNames `cities15000` (CC BY 4.0, ~25 000 villes, avec fuseau horaire). Citer GeoNames dans « À propos ».
- minSdk 33 (Wear OS 4), targetSdk 35, comme les cadrans.

### 3.2 Modules

```
apps/seli/
  core/        calcul (Adhan), hégirien, modèle « journée », règles Ramadan — Kotlin pur, testé
  settings/    DataStore : lieu, méthode, réglages, onboarding fait
  complication/ ComplicationDataSourceService(s)
  tile/        TileService
  widget/      widget Wear OS 7 (activé seulement si l'API est présente)
  app/         écrans Compose (onboarding, aujourd'hui, 7 jours, Qibla, réglages, à propos)
```

`core/` ne dépend d'aucune API Android (sauf `java.time`) → tests unitaires rapides. Il servira de modèle aux futures applis (Temps visible, Léon Compagnon).

## 4. Calcul des horaires

### 4.1 Entrées

- Coordonnées (lat, lon) + fuseau horaire IANA.
- Date locale.
- Paramètres : méthode, école de l'Asr, règle hautes latitudes, ajustements ± minutes par prière.

### 4.2 Méthodes proposées

| Id | Libellé affiché | Fajr / Isha | Source Adhan |
|---|---|---|---|
| `mf12` | France — Musulmans de France, ex-UOIF (12°) | 12° / 12° | `Other` + angles |
| `fr15` | France — 15° | 15° / 15° | `Other` + angles |
| `gmp18` | France — Grande Mosquée de Paris (18°) | 18° / 18° | `Other` + angles |
| `mwl` | Ligue islamique mondiale | 18° / 17° | `MuslimWorldLeague` |
| `ummalqura` | Umm al-Qura (La Mecque) | 18.5° / 90 min | `UmmAlQura` |
| `egypt` | Égypte | 19.5° / 17.5° | `Egyptian` |
| `karachi` | Karachi | 18° / 18° | `Karachi` |
| `isna` | Amérique du Nord (ISNA) | 15° / 15° | `NorthAmerica` |
| `moonsighting` | Moonsighting Committee | 18° / 18° + saisons | `MoonsightingCommittee` |
| `maroc` | Maroc | 19° / 17° (+ minutes ministérielles à vérifier) | `Other` + angles |
| `algerie` | Algérie | 18° / 17° (à vérifier) | `Other` + angles |
| `tunisie` | Tunisie | 18° / 18° (à vérifier) | `Other` + angles |
| `dubai`, `qatar`, `kuwait`, `singapore`, `turkey` | Méthodes nationales | — | équivalents Adhan |
| `custom` | Personnalisée | angles saisis | `Other` |

Vérifier chaque valeur contre la documentation Adhan et les calendriers officiels au moment du développement (ne pas recopier ce tableau aveuglément). L'appli calcule selon les écoles sunnites ; la méthode chiite (Jafari : Fajr 16°, Maghrib 4°, Isha 14°) n'est pas dans Adhan Kotlin → hors V1, et la fiche Play le dit clairement.

### 4.3 Suggestion par pays (onboarding)

Comme les applis de prière les plus utilisées : **la méthode est choisie automatiquement selon le pays détecté**, affichée clairement (« Méthode : Ligue islamique mondiale · modifier ») et modifiable à tout moment, avec les ajustements ± minutes pour caler sur sa mosquée. **Seule exception : la France**, où il n'existe pas de norme unique → l'onboarding montre 12°, 15° et 18° côte à côte.

| Pays détecté | Suggestion | Autres en tête de liste |
|---|---|---|
| France | **aucune présélection** : « Quelle est la méthode de votre mosquée ? » avec 12° (Musulmans de France), 15° et 18° (Grande Mosquée de Paris) côte à côte, chacune avec l'heure du Fajr et de l'Isha du jour | — |
| Mali, Sénégal, Côte d'Ivoire… | Ligue islamique mondiale (raisonnable ; à confirmer, voir 4.3.1 ; insister sur les ajustements ± min, car beaucoup de mosquées décalent Dhohr et Icha) | 15°, Égypte |
| Maroc / Algérie / Tunisie | méthode nationale du pays (tableau 4.2, à vérifier sur les calendriers officiels) | MWL |
| Arabie saoudite | Umm al-Qura | — |
| Autre | Ligue islamique mondiale | — |

#### 4.3.1 Confirmer la méthode réellement suivie au Mali et au Sénégal

1. Récupérer 2 ou 3 **calendriers de mosquées** locales (Grande Mosquée de Bamako, mosquées de quartier, Dakar), en photo ou PDF, sur plusieurs mois (idéalement un mois d'été et un d'hiver).
2. Calculer avec `core/` les horaires de ces dates pour chaque méthode (MWL, 15°, Égypte, Karachi, Umm al-Qura).
3. La méthode dont Fajr et Isha collent le mieux (écart moyen le plus faible) est la bonne ; noter aussi l'éventuel décalage fixe (beaucoup de mosquées ajoutent quelques minutes).
4. Script prévu : `tools/seli/compare_methodes.py <calendrier.csv>` → tableau des écarts par méthode.

Le tableau est un fichier de configuration (`core/.../suggestions.json`), facile à corriger.

### 4.4 Autres réglages de calcul

- **Asr** : « Standard (malékite, chafiite, hanbalite) » / « Hanafite ». Par défaut : Standard.
- **Hautes latitudes** : Automatique (`HighLatitudeRule.recommended(coords)`) / Milieu de la nuit / Septième de la nuit / Angle. Par défaut : Automatique. **S'applique aussi en France** : autour du solstice, le soleil ne descend qu'à environ −17,7° à Paris (encore moins à Lille), donc le Fajr/Isha à 18° n'existe pas certaines nuits. Toute heure obtenue par approximation est marquée « ≈ » avec une ligne d'explication. Pour le jeûne en très haute latitude, l'appli informe des avis existants sans trancher.
- **Ajustements** : −30 à +30 min par prière (Fajr, Chourouq, Dhohr, Asr, Maghrib, Icha). Sert à caler sur la mosquée.
- **Source du calendrier hégirien** : Calcul (Umm al-Qura) / Suivre l'Arabie saoudite / Observation locale (décalage manuel). S'ajoute au décalage mois par mois. Option « Jour d'Arafat selon La Mecque ».
- **Chourouq** : affiché comme « Chourouq (fin du Fajr) », ce n'est pas une prière ; jamais de rappel par défaut.
- **Translittérations FR** : Fajr (ou Sobh), Chourouq, Dhohr, Asr, Maghrib, Icha ; vendredi : « Joumou'a » remplace « Dhohr » partout (colonnes, tuile, pastille non utilisée).
- **Format** : suit le réglage 12/24 h de la montre.

## 5. Lieu

Deux modes, choisis à l'onboarding et modifiables :

1. **Automatique** : `ACCESS_COARSE_LOCATION` (position approximative suffisante, ~quelques km = quelques secondes d'écart). Actualisation au plus 1 fois toutes les 6 h et seulement si l'appli/tuile est utilisée ; si la position change de > 25 km, recalcul. Fuseau = fuseau de la montre.
2. **Ville choisie** : recherche dans la liste GeoNames hors ligne (nom, pays). Fuseau = celui de la ville. Aucune permission requise.

Si la permission est refusée → bascule sur « Ville choisie », sans bloquer.

## 6. Mode Ramadan

### 6.1 Détection

- Date hégirienne = `HijrahDate.from(date locale)` + **décalage utilisateur** (−2 à +2 jours, défaut 0).
- Le jour hégirien commence au **Maghrib** : après le Maghrib, on affiche déjà le jour suivant (important pour la 1re nuit du Ramadan et pour l'Aïd). **Exception d'affichage** : le numéro du jour de jeûne (« Jour 12 ») suit la journée de jeûne ; les événements de nuit sont annoncés « ce soir » pendant la journée qui précède.
- Mode Ramadan = mois hégirien 9.
- **La veille probable du Ramadan** (29 Cha'bane), notification facultative envoyée **après le Maghrib** (heure des annonces) : « Le Ramadan commence-t-il demain chez vous ? » → « Oui, demain » / « Non, après-demain » (+1) / « Il a commencé aujourd'hui » (−1) / « Pas encore annoncé » (relance après l'Icha, puis le lendemain matin). Même question le 29 Ramadan pour l'Aïd.

### 6.2 Contenu Ramadan

- **Imsak (précaution)** = Fajr − 10 min, réglable de 0 à 20 min ; à 0, la colonne affiche « Fajr ». Le libellé dit bien que c'est une marge de précaution : **le jeûne commence au Fajr**, et l'écran Aujourd'hui affiche « Fin du suhoor : Fajr hh:mm ».
- **Iftar** = Maghrib.
- En France, une ligne discrète en Ramadan : « L'heure de début du jeûne dépend de la méthode choisie (12°, 15°, 18°). »
- Complication : avant l'iftar « Iftar dans … » ; après l'iftar jusqu'à l'imsak « Imsak dans … ».
- Tuile : Imsak, Iftar, « Jour 12 » (jamais « /30 » : le mois peut compter 29 jours), puis les prières.
- Réglage « Mode Ramadan : Automatique / Désactivé ».
- Aïd al-Fitr (1 Chawwal) : message « Aïd moubarak » sur la tuile ce jour-là.

### 6.3 Jours spéciaux du calendrier hégirien

Calculés à partir de la date hégirienne (avec le décalage). Réglage « Jours spéciaux : principaux (défaut) / tous / aucun ». Les dates sur lesquelles les avis divergent ne s'affichent qu'avec « tous ».

| Date hégirienne | Pastille | Niveau | Remarques |
|---|---|---|---|
| 1 Mouharram | Nouvel an hégirien | principaux | libellé simple, aucun vœu |
| 9 Mouharram | Tassou'a | tous | |
| 10 Mouharram | Achoura | principaux | **couleur neutre**, aucun vœu (jour de deuil chez les chiites) |
| 18 Safar | Magal de Touba | tous, suggéré au Sénégal | |
| 12 Rabi' al-awwal | Mawlid (naissance du Prophète ﷺ) | tous | fête majeure pour les confréries (Maouloud, Gamou), rejetée par d'autres → jamais en « principaux » |
| 27 Rajab | Isra et Mi'raj (date traditionnelle) | tous | |
| 15 Cha'bane | Mi-Cha'bane | tous | aucune mention de jeûne |
| 1 → 29/30 Ramadan | Ramadan · jour N | principaux | |
| 17 Ramadan | + Badr | tous | |
| nuits 21, 23, 25, 27, 29 | + « nuit impaire » | principaux | les 10 dernières nuits commencent au Maghrib du 20 |
| nuit du 27 | + « Nuit du 27 » | tous | usage répandu, présenté comme tel |
| 1 Chawwal | Aïd al-Fitr | principaux | « Aïd moubarak » |
| 2 → 7 Chawwal | 6 jours de Chawwal | tous | |
| 1 → 9 Dhou al-hijja | 10 premiers jours de Dhou al-hijja | tous | |
| 9 Dhou al-hijja | Jour d'Arafat | principaux | option « selon La Mecque » |
| 10 Dhou al-hijja | Aïd al-Adha | principaux | |
| 11 → 13 Dhou al-hijja | Jours de Tachriq | tous | aucune mention de jeûne |
| 13, 14, 15 de chaque mois | Jours blancs | tous | **sauf 13 Dhou al-hijja** (Tachriq, jeûne interdit selon l'avis courant) |
| vendredi | Joumou'a (remplace « Dhohr ») | principaux | |
| lundi, jeudi | — | option désactivée par défaut | |

Couleurs : or pour le Ramadan et les deux Aïd ; neutre pour tous les autres jours (pas de vert festif imposé).

Priorité : Ramadan > fêtes > autres. La nuit est annoncée « ce soir : … » pendant la journée qui précède. Une seule pastille à la fois. Le jour hégirien change au Maghrib : la pastille aussi. Affichage dans la complication « Jour spécial » et dans la tuile.

Ne pas mêler le jeûne intermittent (diète) à cette appli : produit distinct, hors périmètre.

## 7. Complications

Fournisseurs (chacun un `ComplicationDataSourceService`) :

| Fournisseur | Types | Contenu |
|---|---|---|
| Prochaine prière | `SHORT_TEXT`, `RANGED_VALUE`, `LONG_TEXT` | Nom court + heure ou compte à rebours ; valeur = part écoulée entre prière précédente et suivante |
| Ramadan (actif seulement pendant le mois, sinon renvoie la prochaine prière) | `SHORT_TEXT`, `RANGED_VALUE` | Iftar / Imsak |
| Date hégirienne | `LONG_TEXT`, `SHORT_TEXT` | « 18 Joumada II 1448 » (toujours avec l'année) / repli « 18 Jum. II » |
| Jour spécial | `SHORT_TEXT` | Pastille « Ramadan · jour 12 », « Achoura », « Aïd al-Fitr »…, ou rappel « Ramadan dans 12 jours » (≤ 14 j) / « Achoura dans 5 jours » (≤ 7 j) ; `NO_DATA` les jours ordinaires |
| Prière suivante | `SHORT_TEXT` | La prière d'après la prochaine (« Isha 18:20 ») ; en Ramadan « Imsak » ou « Iftar » selon le moment |
| Décor | `SMALL_IMAGE` (ou `PHOTO_IMAGE`) | Croissant pendant le Ramadan, motif normal sinon — utilisé par le cadran Prière |

Règles techniques :
- Compte à rebours via `TimeDifferenceComplicationText` : le système l'actualise **sans réveiller l'appli**.
- Passage d'une prière à la suivante via une **timeline** (`ComplicationDataTimeline`) préparée pour la journée → aucun réveil à chaque prière.
- Recalcul : à minuit local, au Maghrib (changement de jour hégirien), après chaque modification de réglage, changement de fuseau (`ACTION_TIMEZONE_CHANGED`), changement d'heure, redémarrage. Utiliser `ComplicationDataSourceUpdateRequester`.
- Batterie : aucune boucle, aucun service permanent.

## 8. Tuile

- Titre : nom de la ville (tronqué) + date hégirienne.
- Liste : Fajr, Chourouq, Dhuhr, Asr, Maghrib, Isha ; la prochaine en couleur d'accent, les passées atténuées.
- Mode Ramadan : bloc Imsak / Iftar en tête, « Jour 12 ».
- Clic → appli, écran Aujourd'hui.
- Actualisation : `freshnessIntervalMillis` jusqu'à la prochaine prière.

## 9. Widget Wear OS 7

**Retiré de la 1.0, reporté en 1.1 (décision du 10/12/2026, section 18.6).**

- Formats petit et grand, contenu comme en section 2.
- Développé dans la V1 **si** l'API est stable et testable sur l'émulateur Wear OS 7 au moment du développement. Sinon : mise à jour V1.1 quelques semaines après, sans bloquer la sortie.
- Le code widget ne doit pas empêcher l'installation sur Wear OS 4–6.

## 10. Écrans de l'appli

1. **Onboarding** (première ouverture, 4 écrans max) :
   - Bienvenue (1 phrase).
   - Lieu : « Utiliser ma position » / « Choisir une ville ».
   - Méthode : « Quelle méthode suit votre mosquée ? » → suggestion en tête + 1 ligne d'explication (« Les horaires de Fajr et d'Isha varient selon l'angle choisi ») + liste.
   - Asr : Standard / Hanafi. Puis « Terminé » → affiche comment ajouter la complication.
2. **Aujourd'hui** : prochaine prière en grand + compte à rebours, liste du jour, date hégirienne.
3. **7 jours** : tableau défilant.
4. **Qibla** : boussole (capteur rotation vector / magnétomètre) **corrigée de la déclinaison magnétique** (`GeomagneticField`), angle en degrés, conseil de calibration ; mention « direction approximative ; en cas de doute, suivez la mosquée ». Si pas de capteur : angle seul.
5. **Réglages** : lieu, méthode, Asr, hautes latitudes, ajustements, décalage hégirien, mode Ramadan, imsak, jours spéciaux, rappels, langue.
6. **À propos** : version, licences (Adhan MIT, GeoNames CC BY), lien confidentialité, contact.

### 10.1 Langues (décision du 29/11 : simplifier)

- **V1 : français (défaut) et anglais.** Arabe : envisagé dans une mise à jour ultérieure (mise en page droite-à-gauche déjà préparée : `start/end`, `supportsRtl`).
- Les **noms des prières restent les noms arabes** dans toutes les langues : Fajr, Chourouq, Dhohr (Joumou'a le vendredi), Asr, Maghrib, Icha (anglais : Fajr, Sunrise, Dhuhr/Jumu'ah, Asr, Maghrib, Isha).
- Pas de langues africaines (bambara, wolof) ni de noms locaux des prières ou des fêtes en V1.
- Toutes les chaînes dans `strings.xml` ; aucun texte en dur ; glossaire FR/EN des termes religieux (`docs/glossaire.md`).
- Fiches Play en français et en anglais.
- Tests : captures de chaque écran, tuile et cadran en FR et EN ; vérification automatique des longueurs ; pseudo-langue `en-XA` en debug.

## 11. Rappels (dans la V1, proposés à l'onboarding, désactivables)

- Pas de rappel pour le Chourouq par défaut (ce n'est pas une prière).
- Vibration à l'heure de chaque prière, prière par prière (et suhoor/iftar en Ramadan). Décision de Daouda : présents dès la V1, **activés à l'onboarding** (écran dédié avec interrupteur, permission de notification Android 13+), désactivables globalement ou prière par prière.
- Implémentation : `AlarmManager.setExactAndAllowWhileIdle` avec `SCHEDULE_EXACT_ALARM` demandé à l'utilisateur ; s'il refuse → réveils relais `setAndAllowWhileIdle`, livrés même en veille profonde (décision du 08/12/2026, BC97 : `setWindow` attendait le réveil suivant de la montre, rappels perdus), et l'appli le dit.
- Ne pas utiliser `USE_EXACT_ALARM` (réservé par Play aux réveils/agendas).
- Notification d'un rappel affichée jusqu'à la prière suivante ; réglage « Vibration forte » (décisions du 09/12/2026).
- Réglages des rappels en haut de leur écran, sous l'interrupteur : heure exacte, puis vibration forte, avant la liste des prières ; la vibration forte est aussi proposée à l'onboarding (décision du 09/12/2026, après-midi).
- Pas d'adhan audio en V1.

## 12. Cadran « Prière » (WFF v1)

Suit les règles WFF du `CLAUDE.md` (ids de config uniques, coordonnées relatives, etc.) et passe `lint_faces.py` à 0. Disposition revue par un expert UI Wear OS (vérifiée contre le XSD WFF v1).

### 12.1 Disposition : trois propositions (choix de Daouda en attente)

Base commune : heure en grand (100 px) + secondes en petit (masquables), prochaine prière juste dessous en couleur d'accent, date grégorienne + **date hégirienne complète avec l'année**, **batterie toujours visible**, pastille Ramadan / jour spécial **en plus** de la date hégirienne (jamais à sa place), visible seulement les jours concernés. Les maquettes interactives sont dans `docs/cahier-des-charges.html`.

Positions en % de la hauteur (référence 450 px ; centre des éléments).

**D · B amélioré — recommandée** (combine A et B, aucune zone vide hors Ramadan)
| Élément | Position | Taille | Source |
|---|---|---|---|
| **Lune** : phase réelle du jour, avec contour de la partie sombre, léger halo et quelques cratères pour qu'on la reconnaisse tout de suite ; ne touche pas l'anneau | 12,5 % | 34 px | native WFF `[MOON_PHASE_POSITION]` (0–27, présent dès v1) → 8 images de phase ; aucune donnée de l'appli |
| Une ligne : « dim. 29 nov. · 18 Joumada II 1448 » (sous la pastille) | 30 % | 18 px | native + complication hégirienne `LONG_TEXT` |
| Pastille **seulement quand elle a du sens** (voir règle ci-dessous), **entre la lune et les dates** : un jour ordinaire, il reste un simple espace sous la lune | 22,3 % | 18 px | complication « Jour spécial » (`NO_DATA` les jours ordinaires → rien n'est dessiné) |
| Heure + secondes : **HH:MM centré seul** sur l'axe de la montre ; secondes **alignées sur le haut des chiffres**, posées à droite sans décaler l'heure | 47 % | 100 / 32 px | native |
| **Deux colonnes de même largeur, centrées sur l'axe** en permanence : hors Ramadan « Maghrib 16:50 » (accent) · « Icha 18:20 » (gris) ; en Ramadan « Imsak 06:35 » · « Iftar 16:50 » (la prochaine des deux en accent) | 62 % | libellé 17 px (*title*), heure 29 px (*text*) | colonne gauche = complication principale `RANGED_VALUE` (*title* = nom, *text* = heure, *value* = anneau) ; colonne droite = « Prière suivante » `SHORT_TEXT` (*title*/*text*) |
| Compte à rebours « Maghrib dans 1 h 20 » / « Iftar dans 1 h 20 » | 72,5 % | 20 px | **complication à part** « Compte à rebours » `SHORT_TEXT` (`TimeDifferenceComplicationText`) — un `RANGED_VALUE` n'a que deux champs texte |
| Ligne centrée batterie · pas | 83 % | 18 px | native + complication système STEP_COUNT |

**Voir tous les horaires** : toucher les colonnes de prière (ou la pastille) ouvre l'écran « Aujourd'hui » de l'appli avec les 6 horaires du jour (et l'Imsak en Ramadan), la prochaine en accent, les passées atténuées ; retour au cadran par glissement. C'est le comportement natif des complications (action « ouvrir l'appli ») : WFF v1 ne permet pas d'afficher une liste dans le cadran lui-même. La tuile, un glissement à côté du cadran, montre aussi la journée entière.

Même structure en Ramadan et hors Ramadan : rien ne saute, rien n'est vide. Règle de la pastille (une seule à la fois, par priorité) :
1. **Ramadan en cours** : « Ramadan · jour 12 » (or). Les événements du mois **s'ajoutent** à la pastille au lieu de la remplacer :
   - pendant la journée du 26 : « Ramadan · J26 · ce soir : nuit du 27 » (la nuit commence au Maghrib) ; idem pour les nuits impaires ;
   - à partir du 20 au soir : « 10 dernières nuits » ;
   - fin du mois : « Ramadan · J29 · Aïd demain ? » (lié à la question de la veille, section 6.1), puis « Aïd al-Fitr » le 1 Chawwal.
2. **Jour spécial aujourd'hui** : « Achoura », « Mi-Cha'bane »… (neutre ; or pour les deux Aïd).
3. **Veille d'un jour spécial — garantie** : « Demain : Mi-Cha'bane » (neutre) ; pour une nuit : « Ce soir : … ». Elle passe **avant** le compte à rebours du Ramadan : aucun jour spécial n'arrive sans avoir été annoncé au moins la veille.
4. **Rappels** (gris) : Ramadan 14 jours avant au plus, autres jours spéciaux 7 jours avant au plus ; en cas de chevauchement, l'événement le plus proche (à égalité : le Ramadan).
5. Sinon : rien (jour ordinaire). La lune, la ligne des dates et les deux colonnes suffisent à remplir le haut ; vérifié en maquette. Veille : lune, dates, heure, prochaine prière (une colonne), compte à rebours.

Longueurs : la pastille la plus longue (« Ramadan · J26 · ce soir : nuit du 27 », 36 car.) doit tenir à 18 px dans la largeur utile à y = 22 % ; sinon abréger (« J26 · ce soir : nuit 27 », « J29 · Aïd demain ? »). Tester dans toutes les langues.

**A · Équilibré** (lecture de haut en bas)
| Élément | Position | Taille |
|---|---|---|
| Date grégorienne « dim. 29 nov. », gris | 14,5 % | 19 px |
| Date hégirienne « 18 Joumada II 1448 » | 20,5 % | 22 px |
| Pastille (Ramadan / jour spécial) | 28 % | 18 px |
| Heure + secondes | 46 % | 100 / 32 px |
| « Asr 15:42 » (accent) | 61 % | 30 px |
| « dans 1 h 12 » | 67,6 % | 22 px |
| Ligne centrée : batterie (jauge + « 80 % ») · séparateur · pas (marcheur + « 6 842 pas ») | 79 % | 20 px |

**B · Ramadan en vedette**
| Élément | Position | Taille |
|---|---|---|
| Une ligne : « dim. 29 nov. · 18 Joumada II 1448 » | 20 % | 18 px |
| Pastille | 27 % | 18 px |
| Heure + secondes | 44 % | 100 / 32 px |
| Hors Ramadan : « Asr 15:42 » / « dans 1 h 12 » | 58 % / 64,6 % | 30 / 22 px |
| En Ramadan : deux colonnes « Imsak 06:35 » / « Iftar 16:50 » (iftar en accent) + « Iftar dans 1 h 20 » | 60 % / 70,5 % | 29 / 20 px |
| Ligne centrée batterie · pas | 81 % | 18 px |

**C · Épuré**
| Élément | Position | Taille |
|---|---|---|
| Date hégirienne en tête | 15 % | 22 px |
| Date grégorienne, gris | 21,5 % | 18 px |
| Pastille | 29 % | 18 px |
| Heure + secondes | 47 % | 100 / 32 px |
| Prochaine prière / compte à rebours | 62,5 % / 69 % | 30 / 22 px |
| Batterie : arc fin (rayon 38 %, de 125° à 55°) + « 80 % » | 82 % | 18 px |
| Pas : **pas affichés par défaut**, emplacement libre que l'utilisateur peut remplir | — | — |

Règles de mise en page :
- **Centrage** : chaque ligne est centrée sur l'axe vertical de la montre (x = 225). L'heure HH:MM est centrée seule ; les secondes s'ajoutent à droite sans la décaler. Les deux colonnes ont la même largeur. Vérifier sur capture d'émulateur avec un trait vertical au centre.
- **Secondes en veille : impossible.** En mode ambiant, Wear OS ne redessine le cadran qu'une fois par minute (économie d'énergie) ; des secondes resteraient figées et fausses. Elles sont donc masquées en veille, comme sur tous les cadrans Wear OS.
- Pas et batterie sur **une seule ligne centrée**, loin du bord : rien à moins de 30 px de l'intérieur de l'anneau (corrige le chevauchement de l'icône des pas avec l'anneau).
- Vérifier chaque proposition avec les textes les plus longs (« Chourouq 07:58 », « Imsak dans 10 h 05 », « 10 Mouharram 1449 », « Ramadan · J26 · ce soir : nuit du 27 » → abréger en « J26 · ce soir : nuit 27 » si trop long).
- Veille : heure + prochaine prière + date (+ pastille si présente), texte fin ; pas d'anneau, de secondes, de pas ni de batterie.

### 12.2 Règles

- **Complication principale** : `supportedTypes="RANGED_VALUE LONG_TEXT SHORT_TEXT"` (RANGED_VALUE en premier). L'appli envoie un `RANGED_VALUE` avec *title* = « Asr 15:42 », *text* = compte à rebours (`TimeDifferenceComplicationText`), *value* = part écoulée. Un seul emplacement ne peut fournir qu'un type à la fois : ne pas créer deux emplacements pour la même donnée.
- **Repli sans l'appli** : `DefaultProviderPolicy primaryProvider="tech.bagaly.seli/<Service>" primaryProviderType="RANGED_VALUE" defaultSystemProvider="SUNRISE_SUNSET" defaultSystemProviderType="SHORT_TEXT"` ; la mise en page doit rester belle avec un simple SHORT_TEXT.
- **Pas sans permission** : uniquement via l'emplacement (fournisseur système). Ne **jamais** utiliser les expressions `[STEP_COUNT]` ni `[HEART_RATE]` dans ce cadran → pas de permission ACTIVITY_RECOGNITION ni BODY_SENSORS. Le cœur n'existe pas comme fournisseur par défaut en v1 → l'emplacement libre part à `EMPTY`.
- **Ramadan** : « Iftar » / « Imsak » en couleur d'accent ; le croissant suffit comme décor.
- **Ambiant** : heure + prochaine prière seulement, texte fin, sans anneau, sans pas ni batterie.
- **Toucher** le bloc principal ouvre l'appli (comportement natif des complications).
- **Personnalisation** : secondes affichées/masquées, couleur d'accent (or, vert, blanc ; si blanc, texte secondaire en gris pour garder le contraste), réglage `anims` comme les autres cadrans.
- Sans l'appli installée : le cadran fonctionne (heure, date, pas, batterie, lever/coucher du soleil) et la fiche explique qu'il faut l'appli pour les prières.

### 12.3 À vérifier sur émulateur

- Le compte à rebours `TimeDifference` se rafraîchit bien chaque minute dans WFF.
- L'anneau avance : la valeur `RANGED_VALUE` doit être mise à jour (timeline ou valeur dynamique) — sinon elle reste figée.
- Installation de l'appli **après** le cadran : l'emplacement ne bascule probablement pas tout seul → l'appli affiche « Ajoutez Prochaine prière à votre cadran » avec le chemin.
- Play ne demande pas de déclaration santé pour un cadran qui n'utilise que le fournisseur système STEP_COUNT (non vérifié).

## 13. Confidentialité et Play

- Aucune permission INTERNET. Aucune donnée collectée ni partagée → section « Sécurité des données » : aucune donnée.
- Permission `ACCESS_COARSE_LOCATION` : justification « calcul des horaires sur la montre ; la position ne quitte pas l'appareil ».
- Pas de déclaration santé (aucun capteur de santé).
- Public cible : adultes (13+ ou 18+) — pas le programme Familles.
- Catégorie : Style de vie.
- Mettre à jour `docs/privacy.html` (section Prière).
- Fiches FR + EN, captures des deux modes (normal, Ramadan), tuile, complication sur un autre cadran (Segment).

## 14. Tests

Unitaires (`core/`) :
- Paris, Bamako, Dakar, La Mecque, Oslo (hautes latitudes) sur 4 dates (solstices, équinoxes) : comparer avec une source de référence (tables publiées), tolérance ±2 min.
- Chaque méthode et l'école Hanafi.
- Changement d'heure France (dernier dimanche de mars et d'octobre).
- Jour hégirien qui bascule au Maghrib ; décalage −2…+2 ; 1er et dernier jour du Ramadan ; Aïd.

Sur émulateur (script dans `tools/emulateur/`, comme `test-rc4.sh`) :
- Onboarding complet, permission acceptée / refusée.
- `adb shell date` : veille du Ramadan, 1er Ramadan avant/après Maghrib, 30 Ramadan, 1 Chawwal.
- Changement de fuseau, redémarrage de la montre.
- Complication sur Prière + sur Segment ; tuile ; widget (émulateur Wear OS 7).
- Batterie : aucun réveil hors timeline (vérifier `dumpsys alarm`).

Puis recette fonctionnelle par Daouda, fonctionnalité par fonctionnalité.

## 15. Jalons

Décision de Daouda : **tout lancer maintenant** et publier l'ensemble en une seule sortie (appli + cadran, mode Ramadan et jours spéciaux inclus), sans attendre janvier.

| Jalon | Contenu | Quand |
|---|---|---|
| J1 Socle | Projet, `core/` + tests, réglages, onboarding | dès maintenant |
| J2 Surfaces | Complications, tuile, écrans Aujourd'hui / 7 jours / Qibla | en parallèle de J1 dès que `core/` tourne |
| J3 Cadran | Cadran WFF Prière, proposition D | en parallèle |
| J4 Ramadan | Mode Ramadan, jours spéciaux, question de la veille, rappels | dans la même version |
| J5 Widget | Si l'émulateur Wear OS 7 permet de le tester ; sinon mise à jour juste après | dans la même version si possible |
| J6 Publication | Recette de Daouda, fiches, confidentialité, test interne, production | décembre visé |

## 16. Décisions ouvertes

1. **Disposition du cadran** : D recommandée (section 12.1) ; A, B, C gardées pour comparaison.
2. ~~Nom commercial~~ → décidé : **Seli** (« la prière » en bambara). Fiche : « Seli — Horaires de prière & Ramadan ». Paquets : `tech.bagaly.seli` et `tech.bagaly.watchface.seli` (définitifs une fois publiés).
3. **Modèle de prix** → décidé le 23/12/2026 : **appli et cadran Seli gratuits, sans publicité** ; seuls des cadrans de confort seront vendus. Ancienne proposition : appli payante (1,99–2,99 €) qui inclut tout ; cadran Prière gratuit (il ne sert qu'avec l'appli). Alternative : appli gratuite + cadran payant (risque : la complication gratuite marche sur tous les cadrans).
4. **Suggestions de méthode** Maroc / Algérie / Tunisie et confirmation Mali / Sénégal.
5. ~~Rappels vibrants~~ → décidé : V1, activés à l'onboarding, désactivables.
6. ~~Langues~~ → décidé : français + anglais, noms arabes des prières (section 10.1).

## 17. Hors périmètre V1

Horaires de mosquée (Mawaqit : API sur autorisation), adhan audio, jeûne intermittent, appli téléphone, synchronisation entre appareils, Huawei.

## 18. Revue experte (29/11/2026) — corrections qui priment sur le reste du document

Deux revues indépendantes : un expert de la pratique musulmane (corrections intégrées dans les sections 4, 6, 10 et 11) et un expert Wear OS / Google Play (ci-dessous). En cas de contradiction avec une section précédente, **cette section fait foi**.

### 18.1 Cadran WFF
- **Six emplacements de l'appli**, tous **personnalisables** (`isCustomizable="TRUE"`, jamais FALSE : si l'appli est installée après le cadran, l'utilisateur doit pouvoir choisir Seli) : principale (`RANGED_VALUE`), prière suivante (`SHORT_TEXT`), compte à rebours (`SHORT_TEXT`), jour spécial (`SHORT_TEXT`), date hégirienne (`LONG_TEXT`), décor (`SMALL_IMAGE`). Chacun a sa `DefaultProviderPolicy`.
- `primaryProvider` = **nom de composant complet**, ex. `tech.bagaly.seli/tech.bagaly.seli.complication.NextPrayerService`.
- Replis sans l'appli : principale → `SUNRISE_SUNSET` ; compte à rebours, suivante, jour spécial, décor → `EMPTY` ; date hégirienne → texte natif `<Localization calendar="ISLAMIC_UMALQURA">` (sans décalage ni bascule au Maghrib).
- Secondes dans un `Variant mode="AMBIENT"` (masquées en veille). Chiffres **à chasse fixe** pour que HH:MM reste centré quelle que soit l'heure.
- Fiche du cadran : dire clairement qu'il faut l'appli Seli pour les prières ; sans elle, lever/coucher du soleil.
- **TalkBack** (décisions du 09/12/2026, BC100, et du 10/12, BC102) : on lit l'anneau, les deux dates d'un seul cadre
  (« jeudi 10 décembre, 2 Rajab 1448 »), la prochaine prière et celle d'après (« Fajr à 07:21, dans 12 h 37 min, puis
  Chourouq à 08:35 »), la prière d'après seule, le compte à rebours, les pas, l'heure (une seule zone, qui ouvre Seli)
  et la batterie ; rien pour la lune, le décor ni une pastille vide. L'heure est
  écrite en textes (`PartText`), pas en `DigitalClock` (chaque horloge devenait une zone lue, parfois mal placée) ; voir
  la règle 10 de `lint_faces.py`.

### 18.2 Complications et tuile
- Anneau : `RangedValueComplicationData` avec **valeur dynamique** (`DynamicFloat` calculée depuis `DynamicInstant.platformTimeWithSecondsPrecision()`, Wear OS 4+), **arrondie à la minute** (BC99 : à la seconde, le cadran rechargeait la complication chaque seconde et TalkBack relisait sans fin) ; `ComplicationDataTimeline` pour le changement de prière ; `ComplicationDataSourceUpdateRequester` en secours.
- Tuile : `freshnessIntervalMillis` n'est qu'une indication → `TileService.getUpdater().requestUpdate()` à chaque changement de prière ; expressions dynamiques pour le compte à rebours.

### 18.3 Calcul
- **Umm al-Qura : Icha = Maghrib + 120 min pendant le Ramadan** (90 min le reste de l'année), à gérer soi-même.
- `HighLatitudeRule.recommended()` n'est pas documenté dans adhan-kotlin (0.0.7, pré-1.0) : vérifier, sinon implémenter la recommandation dans `core/`.
- Protéger `HijrahDate` contre `DateTimeException` (bornes de la table Umm al-Qura).

### 18.4 Lieu, alarmes, permissions
- Position lue **uniquement quand l'activité est au premier plan** ; jamais depuis la tuile ni la complication ; **pas** d'`ACCESS_BACKGROUND_LOCATION`.
- Ville choisie dans un autre fuseau que la montre : horaires affichés dans le fuseau de la ville, nom de la ville visible ; alarmes programmées en **instants** (UTC), pas en heures locales.
- Rappels : `SCHEDULE_EXACT_ALARM` (refusée par défaut depuis Android 14 → écran d'explication + lien vers le réglage) ; `USE_EXACT_ALARM` exclue. Ajouter `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `POST_NOTIFICATIONS` ; reprogrammer sur `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`, `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. Sans permission exacte, prévenir que le rappel peut arriver avec quelques minutes de retard (Doze). **Décision du 08/12/2026 (BC97)** : l'heure exacte a son étape dans l'accueil, juste après la permission de notification (bouton qui ouvre l'interrupteur du système, « Plus tard » possible), et une carte sur l'écran Aujourd'hui tant qu'elle manque ; sans elle, les rappels de prière passent par des réveils relais `setAndAllowWhileIdle` (dernier relais 10 min avant l'heure, limite d'Android : un réveil toutes les 9 min en veille profonde) : à l'heure quand Android livre à l'heure demandée, au pire environ 14 min de retard ; la question de la veille garde `setWindow`.

### 18.5 Langues
- Remplacé par la décision 10.1 (FR + EN). Si l'arabe est ajouté plus tard : `values-ar`, `supportsRtl`, noms des mois hégiriens écrits à la main.

### 18.6 Widgets
- **Décision du 10/12/2026 : pas de widget dans la 1.0, seulement la tuile ; widget en 1.1.** Remplace les mentions du widget en V1 (sections 1, 2, 9 et 15).
- Garder la tuile **et** ajouter un `GlanceWearWidgetService` relié par `group` (guide de migration Google) : la tuile reste nécessaire sur certaines montres Wear OS 7. Vérifier le minSdk de Glance Wear avant de l'ajouter ; à défaut, V1.1.

### 18.7 Données
- GeoNames : ne garder que nom, pays, latitude, longitude, fuseau ; compresser (~1 Mo). CC BY : citer GeoNames.

### 18.8 Tests ajoutés
- Icha après minuit (été, hautes latitudes) ; Fajr inexistant (Oslo ; Paris au solstice avec 18°).
- Doze (`adb shell dumpsys deviceidle force-idle`), arrêt forcé, mise à jour de l'appli, heure réglée à la main.
- Émulateur **API 33** (minimum) en plus de Wear OS 7.
- 13 Dhou al-hijja exclu des jours blancs ; « ce soir » la veille des nuits ; Umm al-Qura 120 min en Ramadan.

### 18.9 Planning
Après simplification (FR + EN, noms arabes, pas de langues africaines), le risque principal disparaît. Développement lancé le 29/11 ; sortie unique dès la recette validée, **au plus tard mi-janvier**. Le widget reste détachable (V1.1) s'il n'est pas testable.

**Recette sans montre** : émulateurs Wear OS (API 33 rond + Wear OS 7), scripts de dates (`adb shell date`) pour le Ramadan et les jours spéciaux, comparaison automatique des horaires calculés avec des tables publiées ; puis **test interne Play** auprès de quelques personnes équipées d'une montre Wear OS (Galaxy Watch 4 ou plus récente, Pixel Watch) avant la production.

### 18.10 À faire valider par un imam ou des pratiquants locaux
- Angles et minutes ajoutées réellement utilisés à Bamako, Dakar et au Maghreb.
- Niveau d'affichage du Mawlid par pays ; formulation de la question de la veille et de « Aïd demain ? ».
