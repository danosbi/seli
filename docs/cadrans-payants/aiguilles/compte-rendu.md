# Aiguilles : compte rendu (23/12/2026)

> **Modifié depuis** (suite du 24/12) : états actuels dans [images/etats-24-12.webp](images/etats-24-12.webp), choix et écarts dans
> `docs/decisions.md`. La fiche Play et la planche datent d'avant et sont à refaire.

**Paquet à valider avant toute fiche Play : `tech.bagaly.watchface.aiguilles`.** Il est définitif une fois publié.

Le cadran est construit pour Wear OS 4, 5 et 6, et essayé sur émulateur seulement. Rien n'est publié, aucune clé n'est créée.
Images : `planche.html` (téléphone) ou `planche.md`. Fiches : `fiches-play.md`. Captures pour la fiche : `fiche/`.

## Questions pour Daouda

1. Le paquet `tech.bagaly.watchface.aiguilles` te convient-il ?
2. La signature « SELI » reste à 12 px par défaut. La garder (recommandé) ou la retirer ? Les deux sont sur la planche.
3. L'arc des pas suit l'objectif de Fitbit sur Pixel Watch. Ailleurs, la montre ne le donne pas : arc sur 10 000 pas. D'accord, ou pas d'arc ?
4. Quand la prière est à plus de 12 h (Fajr, le soir en hiver), l'aiguille des heures passe une première fois sur la perle avant
   l'heure. Laisser la perle (recommandé : « dans 12 h 03 » est écrit) ou la cacher au-delà de 12 h ?
5. Nom en anglais : « Hands ». Il est court mais peu parlant. L'idée te va ?

## Ce qui marche

- **Perle** : son angle, mesuré sur les captures, donne l'heure affichée à la minute. Vérifié pour Dhohr, Joumou'a, Maghrib, Iftar,
  Imsak, Fajr et Chourouq, à plus de 12 h (Fajr à 18 h 45, « dans 12 h 03 ») et après minuit. Wear OS 4 et 6, écran de 192 dp.
- **Avec Seli** : nom, heure et temps restant ; date hégirienne ; le temps restant est juste en veille aussi (voir plus bas).
- **Sans Seli** : lever ou coucher du soleil, date, pas de perle. Si la montre ne connaît pas sa position, l'heure s'écrit en chiffres.
- **Toucher** : la prière et la date hégirienne ouvrent Seli ; sans Seli, la prière ouvre le Play Store ; la batterie ouvre son réglage.
  Le bord et le centre ne font rien.
- **Éditeur** (Wear OS 6) : les trois coloris se choisissent et restent.
- **Langues** : français et anglais, 12 h et 24 h ; turc sur Wear OS 4 et 6 ; arabe (chiffres ١٢٣) et ourdou sur Wear OS 4. Noms arabes et
  ourdous sans capitales ni lettres espacées. Aucun plantage du cadran.
- **Aucune modification de l'appli Seli** : ses complications actuelles suffisent.

## Mesures

| Mesure | Résultat |
|---|---|
| Pixels allumés en veille (moins de 15 %) | avec Seli 3,6 % (Wear OS 6), 3,9 % (Wear OS 4), 4,0 % (192 dp) ; sans Seli 2,5 à 2,7 % |
| Contrastes | 0 insuffisant. Le plus bas, « dans 2 h 54 » : Terre 4,51, Nuit 4,67, Sauge 4,83 (4,5 demandé) |
| Validateur officiel, paliers 1, 2 et 4 | réussi, 0 erreur dans les expressions |
| Test mémoire officiel, paliers 1, 2 et 4 | réussi |
| `lint_faces.py aiguilles` | 0 problème |
| Code dans le paquet | 0 fichier .dex, 551 Ko par palier |

**Anti-marquage** : le cadran se décale de 2 px au plus en veille, une position par minute, neuf positions. Sur Wear OS 4, le système
affiche en plus un point sur deux après une à deux minutes de veille ; il fait la même chose avec le cadran Seli.

## Écarts avec la maquette

- Petits cadrans de rayon 37 au lieu de 31 : « 12 345 » et « 100 % » à 24 px n'entrent pas dans 31.
- Perle à 215 px du centre, comme sur la maquette. À 203 px (texte du cahier), elle couvrirait les index.
- Texte secondaire de Terre éclairci au plus juste, `#8F8273` → `#938677` (4,28 → 4,51:1).
- Textes de 18 px remontés à 20 px.
- Lune à la place de la météo quand la montre n'a pas de météo, et toujours sur Wear OS 4.
- Notifications à la place du cœur sur Wear OS 4 : le format 1 des cadrans ne propose pas ce fournisseur.
- Une seule image de fond, teintée, au lieu d'une par coloris : même rendu à un niveau de couleur près.
- Lettres espacées par des espaces : la maquette a 3 px, le cadran environ 4 px.

## Temps restant en veille (corrigé le 24/12)

Défaut vu sur Wear OS 4, sur les deux tailles d'écran : pendant une minute, le cadran écrivait une minute de trop. Exemples avant
le correctif : « 1 h 02 » à 11 h 47 pour 12 h 48, « 1 h 00 » à 11 h 49 au lieu de « 59 min », « 1 h 52 » au lieu de « 1 h 51 » à l'arrivée
de la prière suivante. La perle utilise le même calcul, elle pouvait donc se décaler d'une minute aussi.

- **Cause** : la donnée de Seli a parfois une minute d'écart au moment où la veille se redessine. Le dernier chiffre de l'heure de la
  prière tranche maintenant, comme sur le cadran Galet.
- **Branches imbriquées** (constat du cadran Galet, « dans 37 min » pour 2 h 37) : pas reproduit ici, ni texte anglais, ni
  « dans 157 min ». Corrigé quand même : un seul texte, sans condition de durée ni de langue.
- **Après le correctif**, sept minutes de veille relevées par langue, toutes justes : passage de 1 h 02 à 59 min, dernière minute, prière
  suivante. Wear OS 4 : français et arabe (454 px), ourdou et turc (192 dp). Wear OS 6 : français. Aucun plantage. Anglais relu ensuite sur
  Wear OS 4 (454 px, 24/12) : juste, de 1 h 02 à 59 min puis à l'arrivée d'Asr.
- **Reste possible** : le bloc entier dépend encore d'une condition (donnée de Seli ou d'une autre appli). S'il apparaît pendant la
  veille, la ligne du temps restant peut manquer une minute ; elle ne peut plus être fausse à cause de la langue ou de la durée.
- **Nom de la prière** : laissé avec une branche par longueur. Essayé en un seul texte, `lint_faces.py` ne sait alors plus mesurer sa
  largeur ; et le pire cas est un nom écrit sans lettres espacées pendant une minute.

## Limites et points non vérifiés

- **Météo** : jamais vue avec de vraies données, seulement dans l'aperçu de l'éditeur (« 25° » et un soleil). L'émulateur n'en a pas.
- **TalkBack** : zones relevées sur Wear OS 4 seulement, pas écoutées. Lu : la prière (deux fois : la perle, puis le bloc, comme
  l'anneau de Seli, accepté le 10/12), les pas, l'heure, les notifications, la batterie, la date avec l'hégirien. L'ordre du cahier
  (l'heure d'abord) n'est pas possible : la montre lit les emplacements avant le reste.
- **Seli installée après le cadran** : il faut ajouter le cadran de nouveau, ou choisir les éléments Seli dans Personnaliser. C'est écrit
  dans les fiches. Même limite que le cadran Seli.
- **Seli désinstallée après coup** (Wear OS 6) : la dernière prière reste affichée, donc fausse, jusqu'à ce qu'on repose le cadran.
  Le système garde l'ancienne donnée.
- **Éditeur sur Wear OS 4** : l'enregistrement d'un réglage fait planter l'interface de l'émulateur (« Timed out waiting for 10000 ms »).
  Le cadran Seli, seul, fait la même chose : c'est l'émulateur. Les coloris et le choix d'une autre donnée ne sont donc pas validés
  jusqu'au bout sur Wear OS 4.
- **Arabe et ourdou sur Wear OS 6** : l'émulateur refuse ces langues. Wear OS 5 : pas essayé ; le palier 2 a été essayé sur Wear OS 6.
- **Rectangle noir** : vu une fois sur Wear OS 6, sans Seli, pendant que la montre attendait une donnée. Corrigé (le cache est
  maintenant une image, que la montre retire en même temps que le texte), mais je n'ai pas pu refaire le cas pour le prouver.
- En arabe, les pas et les notifications restent en chiffres 0-9 (écrits par la montre), la batterie et la prière en ١٢٣.

## Essais sur la Pixel Watch 3 (24/12/2026, Wear OS 7, Seli 1.1.1)

Cadran d'essai (palier 4), sans changer l'heure, la langue ni Seli. La montre était sur son chargeur.

- **Pas** : la montre passe par Fitbit, qui n'envoie ni titre ni objectif au fournisseur du système. Corrigé : le cadran demande d'abord la
  jauge de Fitbit, avec l'objectif de la personne (820 sur 10 000), puis le fournisseur du système. Repli vérifié sur Wear OS 4 et 6.
- **Météo réelle** : vue (« 9° », nuage).
- **Veille** : 4,1 % de pixels allumés, icônes du système comprises.
- **Éditeur** : le coloris Nuit se choisit et reste.
- **Toucher** : prière et date hégirienne → Seli ; pas et cœur → Fitbit ; batterie → réglages.
- **TalkBack** : zones relevées, pas écoutées. L'emplacement libre posé sur la météo est lu « Aucune donnée » : défaut connu, pas corrigé.
- **Pas vu** : le pouls au poignet (« - - » sur le chargeur), la lisibilité dehors, la nuit.

## Questions de langue, à faire relire

| Langue | Écrit | Question |
|---|---|---|
| Arabe | عقارب الساعة (nom), عقارب (fiche) | « عقارب » veut aussi dire « scorpions » : seul dans le titre de la fiche, est-ce gênant ? |
| Arabe | ترابي، ليلي، أخضر مريمية | Noms de couleur naturels ? |
| Arabe | اللؤلؤة · وقت الصلاة | « La perle » pour le point du bord : clair ? |
| Arabe | ٦٤ % | Le signe à droite du nombre : normal, ou « ٪ » collé ? |
| Turc | Akrep ile Yelkovan | Nom du cadran : naturel ? |
| Turc | Toprak, Gece, Adaçayı | Noms de couleur naturels ? |
| Turc | İnci · namaz vakti | « İnci » clair pour le point du bord ? |
| Ourdou | گھڑی کی سوئیاں | Nom du cadran : naturel ? |
| Ourdou | مٹیالا، رات، سیج سبز | « سیج سبز » compris ? |
| Ourdou | موتی · نماز کا وقت | « موتی » clair pour le point du bord ? |
| Les trois | À gauche, À droite, En bas à droite | Noms des emplacements dans l'éditeur : formes à relire. |

Les noms des prières et la date hégirienne viennent de Seli. Le temps restant est écrit par le cadran, avec les mots de Seli, dans la langue
de la montre.

## À regarder sur la vraie montre (une séance courte)

1. La météo et le cœur, avec de vraies valeurs.
2. La lisibilité dehors, surtout « dans 2 h 54 » et la perle.
3. La veille le soir : assez claire, pas trop.
4. TalkBack : ce qui est lu, dans quel ordre.
5. L'éditeur : changer de coloris, puis mettre une autre donnée à la place de la météo.

## À ajouter ailleurs (je n'y ai pas touché)

- `docs/avancement.md` : cadran Aiguilles construit et essayé sur émulateur, en attente de l'accord de Daouda.
- `docs/decisions.md` : les réponses aux questions ci-dessus.
- `docs/langues/questions-ar.md`, `-tr.md`, `-ur.md` : le tableau des questions de langue.
- `CLAUDE.md`, règles WFF :
  - entre deux lettres, seule l'espace ordinaire s'affiche ; les espaces insécables et fines disparaissent (Wear OS 6) ;
  - `icuBestText(EEEdMMM)` sans guillemets peut entrer dans `subText`, avec des guillemets ou dans `textLength` utilisé comme borne : « parse error » ;
  - le fournisseur système des pas n'envoie qu'un texte court, sans objectif ; WFF ne convertit pas un texte en nombre ;
  - `BoundingArc` : la largeur est celle du bord extérieur, l'épaisseur va vers l'intérieur ;
  - pendant l'attente d'une donnée, Wear OS 6 retire textes et images d'un emplacement mais garde ses dessins : cacher avec une image ;
  - la valeur à plage de Seli peut avoir une minute d'écart quand la veille se redessine (Wear OS 4) : vérifier avec le dernier chiffre
    de l'heure affichée ; et ne pas mettre de condition dans une branche qui peut apparaître en veille ;
  - une appli désinstallée après coup laisse sa dernière donnée sur le cadran posé (Wear OS 6) ;
  - `cmd locale set-device-locale` refuse `ar-EG` et `ur-PK` sur l'émulateur Wear OS 6 ;
  - sur Wear OS 4, avancer l'heure puis changer de langue puis reculer l'heure fige le cadran : reculer l'heure avant.

## Fichiers communs modifiés

- `tools/cadrans/commun.py`, commit séparé : la fenêtre de rendu des images fait au moins 600 × 600. Chrome répétait des bandes dans une très
  petite fenêtre (aiguille coupée, icône de l'appli abîmée). **Le cadran Galet doit régénérer ses petites images et les regarder.**

## Refaire le cadran

`python3 tools/cadrans/gen_aiguilles.py`, puis `./gradlew assembleDebug` dans `faces/aiguilles`. Option `--sans-signature` pour l'essai.
