# Contrat entre Seli et les cadrans

**Version 1, 24/12/2026, complétée le 25/12** (deux services ajoutés, rien de changé). Ce que l'appli Seli envoie aux cadrans faits ailleurs (dépôt `cadrans-montres`).

Un cadran vendu ne se corrige pas depuis Seli. Tout changement de l'appli doit donc rester compatible avec cette page, ou changer
son numéro de version et prévenir les cadrans. Les tests `WatchFaceContractTest` échouent si une de ces règles change.

## Services

Paquet `tech.bagaly.seli`, services `tech.bagaly.seli.complication.<nom>`. Aucun cadran n'est écarté : Seli ne déclare pas de
`SAFE_WATCH_FACES`.

| Service | Types | Titre | Texte |
|---|---|---|---|
| `NextPrayerService` | RANGED_VALUE, SHORT_TEXT, LONG_TEXT | nom du moment | heure |
| `HijriDateService` | LONG_TEXT, SHORT_TEXT | voir plus bas | date hégirienne |
| `FollowingPrayerService` | SHORT_TEXT, LONG_TEXT | nom du moment d'après (SHORT_TEXT) | heure ; en LONG_TEXT, nom et heure |
| `CountdownService` | SHORT_TEXT, LONG_TEXT | nom (SHORT_TEXT) | durée écrite par la montre |
| `FacePrayerService` (Seli 1.1.2) | RANGED_VALUE | nom du moment | heure |
| `FaceLineService` (Seli 1.1.2) | RANGED_VALUE, SHORT_TEXT, LONG_TEXT | sujet, ou absent | heure, phrase ou texte vide |

Les 13 cadrans réalistes utilisent `FacePrayerService` (avec `NextPrayerService` en repli) et `HijriDateService` en LONG_TEXT ; six
d'entre eux ont aussi la ligne `FaceLineService`, coupée au départ.

## Prochaine prière : `NextPrayerService`, RANGED_VALUE

| Champ | Contenu |
|---|---|
| Titre | Fajr, Chourouq, Dhohr, Joumou'a (le vendredi), Asr, Maghrib, Icha, Iftar ou Imsak, dans la langue de Seli |
| Texte | heure du moment : `12:52`, ou `12:52 PM` avec une espace insécable. Une heure estimée commence par `≈ ` |
| Minimum | 0 |
| Maximum | durée totale, en secondes, entre le moment précédent et celui-ci |
| Valeur | secondes écoulées depuis le moment précédent |
| Toucher | ouvre Seli |

- **La montre calcule la valeur seule**, une fois par minute, sans réveiller Seli, en veille aussi.
- Seli envoie 36 heures d'avance. La montre passe seule d'une prière à la suivante.
- L'heure est celle de la ville réglée dans Seli. En voyage, elle peut différer de l'heure de la montre.
- En arabe et en ourdou, les chiffres peuvent être `٠١٢٣` ou `۰۱۲۳`, selon le réglage « Chiffres » de Seli.

### Temps restant : corriger la minute

`maximum − valeur` donne les minutes **pleines** qui restent. À 10:10:30 pour une prière à 12:52, cela fait 2 h 41, alors qu'on attend
2 h 42. En veille, la valeur peut aussi avoir une minute de retard. Le dernier chiffre de l'heure de la prière donne la bonne minute :

1. `reste = round((maximum − valeur) / 60)`, en minutes ;
2. `chiffre` = dernier chiffre des minutes du texte (attention au suffixe AM / PM) ;
3. si `(minute de la montre + reste) % 10 = chiffre`, garder `reste` ;
4. sinon, si `(minute de la montre + reste − 1) % 10 = chiffre`, prendre `reste − 1` ;
5. sinon, prendre `reste + 1`.

Ce calcul est celui d'Aiguilles et de Galet (`tools/cadrans/gen_aiguilles.py`, constantes `LEFT`, `REST` et `PEARL`). Il a été essayé en
veille sur Wear OS 4 et 6.

- **Écrire le temps restant dans un seul texte**, sans condition sur la durée ou la langue. En veille, une branche qui apparaît peut
  montrer une minute entière un texte faux (« dans 37 min » pour 2 h 37).
- **Perle à l'heure de la prière** : `((minutes depuis minuit + reste corrigé) % 720) / 2` degrés.
- **Avancement** : `valeur / maximum`, borné entre 0 et 1.

### Exemples réels (Paris, réglages par défaut)

| Moment affiché | Titre | Texte | Valeur | Maximum |
|---|---|---|---|---|
| Jeudi 24/12/2026, 10:10:00 | Dhohr | 12:52 | 5 220 | 14 940 |
| Jeudi 24/12/2026, 10:10:30 | Dhohr | 12:52 | 5 280 | 14 940 |
| Vendredi 25/12/2026, 10:10 | Joumou'a | 12:52 | 5 220 | 14 940 |
| Jeudi 24/12/2026, 23:59 | Fajr | 06:46 | 18 660 | 43 080 |
| Vendredi 25/12/2026, 00:01 | Fajr | 06:46 | 18 780 | 43 080 |
| Veille du Ramadan, 07/02/2027, 17:00 | Maghrib | 17:58 | 5 220 | 8 700 |
| Même soir, 21:00 | Imsak | 06:13 | 10 920 | 44 100 |
| Premier jour de jeûne, 14:00 | Iftar | 18:00 | 28 020 | 42 420 |
| Même soir, 21:00 | Imsak | 06:12 | 10 800 | 43 920 |

### Ramadan

Seli décide, le cadran affiche. Avec ce service, un jour de jeûne :

- de l'imsak au Fajr : « Fajr » ;
- du Fajr au Maghrib : « **Iftar** » toute la journée, sans Dhohr ni Asr, comme sur le cadran Seli ;
- du Maghrib à l'imsak suivant : « Imsak ». Le dernier soir du Ramadan, les prières habituelles reviennent.

Pour garder Dhohr et Asr pendant le Ramadan, utiliser le service suivant.

## Prochaine prière, Dhohr et Asr gardés : `FacePrayerService`, RANGED_VALUE

Titre, texte, toucher et avance de 36 heures : comme `NextPrayerService`. Deux différences.

- **Ramadan** : Dhohr, Asr, puis « **Maghrib (Iftar)** » ; ensuite Icha et Fajr. Jamais « Imsak ». Turc : « Akşam (İftar) » ; arabe :
  « المغرب (الإفطار) » ; ourdou : « مغرب (افطار) ». Toujours une espace, puis le mot entre parenthèses. Seli 1.1.2 (essais seulement) envoyait
  « Iftar » seul.
- **Bornes décalées** : le minimum vaut `numéro × 100 000`, et la valeur et le maximum sont décalés d'autant.
  - Numéros, qui ne changeront jamais : 1 Fajr, 2 Chourouq, 3 Dhohr ou Joumou'a, 4 Asr, 5 Maghrib ou Iftar, 6 Icha.
  - Durée totale : `maximum − minimum`. Temps restant : `maximum − valeur`. Avancement : `(valeur − minimum) / (maximum − minimum)`.
  - Ne pas comparer le minimum à 0, ni le maximum à une durée.

Seli pas réglée : même message que `NextPrayerService` (titre `Seli`, texte `Régler`, valeur 0, minimum 0, maximum 1).

## Iqama, iftar ou imsak : `FaceLineService`, RANGED_VALUE

Minimum 0, maximum 4. **La valeur dit de quoi parle la ligne**, et ces numéros ne changeront jamais.

| Valeur | Sujet | Titre | Texte |
|---|---|---|---|
| 0 | rien à dire, ou Seli pas réglée | absent | vide |
| 1 | iqama de la prochaine prière | Iqama | heure |
| 2 | entre l'adhan et l'iqama | absent | « Iqama dans 8 min », écrit par la montre |
| 3 | jour de jeûne, iftar à venir | Iftar | heure |
| 4 | soir de Ramadan, imsak à venir | Imsak | heure |

- Seli n'invente jamais une iqama : sans réglage de l'utilisateur ni calendrier de mosquée, la valeur est 0.
- À la valeur 0, il n'y a ni icône ni action : le toucher passe à ce qui est dessiné dessous.

## Date hégirienne : `HijriDateService`, LONG_TEXT

- **Texte** : `15 Rajab 1448`, toujours avec l'année. Les plus longs : `30 Dhou al-qi'da 1448` et `30 Dhou al-hijja 1448`.
- **Titre** : absent le plus souvent. Quand le texte dépasse 18 caractères, c'est une forme courte de la même date.
  À écrire à la place du texte quand la place manque : sur Sable, « 29 Dhou al-qi'da 1448 » touche les index de 5 h et 7 h.
  **Une date de 16 à 18 caractères n'a pas de titre et prend plus de place que la forme courte** : « 28 Mouharram 1449 » touche ces
  mêmes index (essai du 24/12). Prévoir une police plus petite au-delà de 15 caractères.
  Titre « Seli » : l'appli n'est pas réglée (voir plus bas). Ce titre court arrive avec la prochaine version de Seli.
- **La date change au Maghrib**, pas à minuit.
- **Toucher** : ouvre Seli.
- La description lue par TalkBack contient déjà la date du jour : « jeudi 24 décembre, 15 Rajab 1448 ».

## Cas sans prière

Sans donnée, rien de ce qui est dessiné dans l'emplacement ne s'affiche : la date civile doit rester visible, donc être dessinée en dehors.

| Cas | Ce que reçoit le cadran | À faire |
|---|---|---|
| Seli installée mais pas réglée | Prière : titre `Seli`, texte `Régler`, valeur 0, minimum 0, maximum 1. **Date hégirienne : même titre, même texte** | Tester le titre `Seli`, identique dans toutes les langues. Ni perle, ni temps restant, ni date |
| Plus de 36 h sans nouveau calcul (Seli arrêtée de force) | Pas de donnée (NO_DATA) | Repli |
| Lieu sans horaires (près du pôle) | Pas de donnée | Repli |
| Seli jamais ouverte (Wear OS 6) | Pas de donnée. Le cadran se rétablit à la première ouverture | Repli |
| Seli absente à la pose du cadran | Fournisseur de repli choisi par le cadran (`SUNRISE_SUNSET`) | Sur les cadrans en chiffres, la perle peut suivre la journée, de minuit à minuit. Seli installée ensuite ne remplace pas ce repli : son aide explique d'ajouter de nouveau le cadran |
| Seli désinstallée après coup (Wear OS 6) | La dernière prière peut rester affichée, donc fausse | Limite du système : poser de nouveau le cadran |
| Une autre appli choisie par l'utilisateur | Une plage sans rapport | Pas de perle ni de temps restant si le maximum est inférieur à 600 ou si le texte n'est pas une heure |
| Valeur au-delà du maximum | Possible un court instant, au changement de prière | Borner l'avancement et la perle |

## Nouveau cadran : à déclarer dans Seli

Ajouter son paquet dans le bloc `<queries>` de `apps/seli/app/src/main/AndroidManifest.xml`, puis dans `OurFace` (module `core`) le jour où
il est publié : l'écran « Cadrans » de Seli le propose alors. Un test vérifie que les deux listes vont ensemble. La première sert à l'aide
« cadran ajouté avant l'appli », qui lit le nom du cadran sur la montre. Les données, elles, arrivent sans cette déclaration.

Le nom vient de l'attribut `android:label` de l'application du cadran : il doit être celui que l'utilisateur voit dans la liste.
