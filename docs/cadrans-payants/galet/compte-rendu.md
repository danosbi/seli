# Galet : compte rendu (23/12/2026)

> **Modifié depuis** (suite du 24/12) : états actuels dans [images/etats-24-12.webp](images/etats-24-12.webp), choix et écarts dans
> `docs/decisions.md`. La fiche Play et la planche datent d'avant et sont à refaire ; Galet demande maintenant Wear OS 5.

**Paquet à valider avant toute fiche Play : `tech.bagaly.watchface.galet`.** Il est définitif une fois publié.

Le cadran est construit pour Wear OS 4, 5 et 6, et essayé sur émulateur seulement. Rien n'est publié, aucune clé n'est créée.
Images : `planche.html` (téléphone) ou `planche.md`. Fiches : `fiches-play.md`. Captures pour la fiche : `fiche/`.

## Questions pour Daouda

1. Le paquet `tech.bagaly.watchface.galet` te convient-il ?
2. Le vert de la pastille est plus sombre que sur ta maquette, pour que le texte reste lisible. D'accord ?
3. Limite du remplissage : deux petits traits en haut et en bas (choisi), ou rien ? Le contraste est le même, les deux sont sur la planche.
4. Sur Wear OS 4, qui ne propose pas le cœur aux cadrans : notifications au milieu et agenda à droite. Cela te va ?
5. Sans météo, la place montre la phase de la lune. D'accord ?

## Ce qui marche

- **Pastille** : elle se remplit avec le temps et passe seule à la prière suivante (Dhohr puis Asr, sans toucher la montre).
- **« dans 2 h 54 »** : calculé par le cadran à partir de la donnée de Seli. L'autre complication de Seli écrit « 2:54 », et resterait
  affichée à côté d'une autre appli si l'utilisateur changeait la pastille. Suivi en veille, y compris de 1 h 01 à 1 h 00.
- **Sans Seli** : prochain lever ou coucher du soleil avec notre icône ; si la montre ne connaît pas sa position, « Prières : appli Seli ».
- **Seli pas réglée** : « Ouvrez Seli pour configurer ». Toucher la pastille ouvre Seli (Wear OS 4 et 6).
- **Joumou'a, Iftar, 12 h et 24 h, dates hégiriennes longues, petit écran 192 dp** : rien ne se touche.
- **Accents** : sarcelle, or, sable. Le choix de l'or dans l'éditeur a été essayé sur Wear OS 6 : il reste.
- **Langues** : français et anglais sur Wear OS 4 et 6 ; arabe (١٢٣), turc et ourdou sur Wear OS 4 ; arabe avec chiffres 0-9 sur Wear OS 6.
  En arabe et en ourdou, la pastille se remplit de droite à gauche. Aucun plantage du cadran.
- **Aucune modification de l'appli Seli.**

## Mesures

| Mesure | Résultat |
|---|---|
| Pixels allumés en veille (moins de 10 %) | avec Seli 6,0 à 6,4 % (Wear OS 4 et 192 dp), 5,6 % (Wear OS 6) ; en arabe 3,3 % ; sans Seli 4,9 % |
| Contrastes | 0 insuffisant |
| Validateur officiel, paliers 1, 2 et 4 | réussi, 0 erreur dans les expressions |
| Test mémoire officiel, paliers 1, 2 et 4 | réussi |
| `lint_faces.py galet` | 0 problème |
| Code dans le paquet | 0 fichier .dex, 245 à 247 Ko par palier |

Contraste des textes de la pastille (4,5:1 demandé), au point le plus clair du remplissage puis sur le fond sombre :

| | Nom et heure | « dans 2 h 54 » |
|---|---|---|
| Maquette : `#2FD3B4`, puis fond | **1,61** · 14,53 | **1,60** · 14,42 |
| Sarcelle | 4,74 · 14,53 | 4,70 · 14,42 |
| Or | 4,86 · 14,96 | 4,63 · 14,25 |
| Sable | 4,66 · 14,75 | 4,50 · 14,25 |

**Anti-marquage** : en veille, tout le cadran se décale de 2 px au plus, une position par minute, 25 positions. Wear OS 4 affiche en plus un
point sur deux après une à deux minutes.

## Écarts avec la maquette

- Remplissage plus sombre : même teinte, mais il s'arrête à `#117568` au lieu de `#2FD3B4`. C'est ce qui garde le texte lisible partout.
- Le fil qui coupait le texte est remplacé par deux petits traits.
- Batterie et météo remontées de 16 px : à 24 px, elles touchaient les mois hégiriens longs.
- Jauge des pas : arc sur l'objectif avec Fitbit (Pixel Watch), cercle plein ailleurs, car la montre ne donne pas l'objectif.
- Notifications à la place des calories (ton accord). Une donnée inconnue du cadran s'affiche en crème avec l'icône de son appli.

## Défauts trouvés et corrigés pendant les essais

- « dans 37 min » au lieu de « dans 2 h 37 » pendant une minute, en veille (petit écran).
- « parse error » à la place de la date en français, sur Wear OS 6.
- Première lettre détachée dans la date en arabe.
- Images : le cadre de la pastille et l'icône de l'appli sortaient abîmés de Chrome, corrigés avant les premiers essais. Après le correctif commun
  (`34a466a`), toutes les images ont été refaites et regardées : seule la pluie a changé, de quelques pixels à peine visibles. Elle
  n'est sur aucune capture : rien à refaire.

## Limites et points non vérifiés

- **Météo** : jamais vue avec de vraies données. Vue dans l'aperçu de l'éditeur (« 25° ») et avec une valeur forcée (« -12° »).
- **Wear OS 5** : pas essayé ; son palier 2 est validé et compilé, pas affiché. **Ourdou sur Wear OS 6** : l'émulateur refuse la langue ; **turc** : pas essayé.
- **Toucher sans Seli installée** : la fiche Play devrait s'ouvrir ; pas essayé avec Galet (Seli était désactivée, pas désinstallée).
- **TalkBack** : zones relevées sur Wear OS 4, pas écoutées. Lu : la date avec l'hégirien, la prière, les pas, les notifications, l'agenda,
  l'heure, la batterie. L'ordre du cahier (l'heure d'abord) n'est pas possible : la montre lit les emplacements avant le reste.
- **Éditeur** : le choix d'une autre donnée dans une jauge n'a pas été essayé, ni l'éditeur sur Wear OS 4.
- **Veille sur Wear OS 6** : le système assombrit l'écran, celui de Seli aussi. Sur la capture, le gris de l'heure passe de `#9C988F` à environ `#42403D`.
- **Attente d'une donnée (Wear OS 6)** : la montre peut retirer les textes un instant et laisser la pastille vide. Pas vu avec Galet, sur
  deux films.
- **Message « Ouvrez ou installez Seli »** : il apparaît une seconde après l'installation, le temps que Seli réponde. Vu aussi une fois en
  veille sur Wear OS 4, juste après un redémarrage de la montre ; pas revu ensuite.
- **Jauge des pas absente** quelques instants après un recul de l'heure d'un jour (Wear OS 6) ; même chose une fois pour l'agenda (Wear OS 4).
- **Heures approchées « ≈ »** : pas essayées ; ce signe n'est pas dans la police Outfit, la montre prendrait la sienne.
- **Sans Seli ni position, en veille** : le texte a été recentré après la capture ; pas revu depuis.
- **12 h en arabe et en ourdou** : « PM » reste en lettres latines, à gauche de l'heure.
- L'aperçu du sélecteur montre le cœur, même sur Wear OS 4 où cette place montre les notifications.

## Essais sur la Pixel Watch 3 (24/12/2026, Wear OS 7, Seli 1.1.1)

Cadran d'essai (palier 4), sans changer l'heure, la langue ni Seli. La montre était sur son chargeur.

- **Pas** : la montre passe par Fitbit, qui n'envoie ni titre ni objectif au fournisseur du système. Corrigé : le cadran demande d'abord la
  jauge de Fitbit, avec l'objectif de la personne (820 sur 10 000), puis le fournisseur du système. Repli vérifié sur Wear OS 4 et 6.
- **Météo réelle** : vue (« 9° », nuage).
- **Veille** : 6,3 % de pixels allumés, icônes du système comprises.
- **Éditeur** : l'accent or se choisit et reste ; « Alarme » mise à la place des notifications, aussi.
- **Toucher** : pastille et date hégirienne → Seli ; pas et cœur → Fitbit ; batterie et météo : rien.
- **TalkBack** : zones relevées, pas écoutées. Tout est lu une seule fois.
- **Pas vu** : le pouls au poignet (« - - » sur le chargeur), la lisibilité dehors, la nuit.
- **Météo au premier affichage** : une fois, la lune est restée au moins 40 secondes avant la météo ; juste ensuite, y compris après deux
  réinstallations.
- **Couleurs** : pas en vert d'eau et cœur en rose avec Fitbit aussi, avec les icônes de Fitbit.

## Questions de langue, à faire relire

| Langue | Écrit | Question |
|---|---|---|
| Arabe | تركوازي، ذهبي، رملي | Noms de couleur naturels ? |
| Arabe | المؤشر الأيسر / الأوسط / الأيمن · أعلى اليمين | « مؤشر » clair pour une jauge ronde ? |
| Arabe | شريط (fiche) | Bon mot pour la pastille qui se remplit ? |
| Turc | Turkuaz, Altın, Kum | Noms de couleur naturels ? |
| Turc | Sol / Orta / Sağ gösterge · Sağ üst | « gösterge » clair pour une jauge ronde ? |
| Turc | alan, namaz alanı (fiche) | Bon mot pour la pastille ? |
| Ourdou | فیروزی، سنہری، ریتیلا | « ریتیلا » compris comme une couleur ? |
| Ourdou | بایاں / درمیانی / دایاں گیج · اوپر دائیں | « گیج » compris ? |
| Ourdou | پٹی (fiche) | Bon mot pour la pastille ? |
| Les trois | Météo : « الطقس », « Hava durumu », « موسم » | Phrase lue par TalkBack avec le temps et la température. |

Le nom reste « Galet » dans toutes les langues. Les prières et la date hégirienne viennent de Seli ; « dans … » reprend ses mots.

## À regarder sur la vraie montre (une séance courte)

1. La veille le soir et dehors : assez claire ?
2. La météo et le cœur, avec de vraies valeurs.
3. « dans 2 h 54 » sur le remplissage, en plein soleil.
4. TalkBack : ce qui est lu, dans quel ordre.
5. L'éditeur : changer l'accent, puis mettre une autre donnée dans une jauge.

## À ajouter ailleurs (je n'y ai pas touché)

- `docs/avancement.md` : cadran Galet construit et essayé sur émulateur, en attente de l'accord de Daouda.
- `docs/decisions.md` : les réponses aux questions ci-dessus.
- `docs/langues/questions-ar.md`, `-tr.md`, `-ur.md` : le tableau des questions de langue.
- `CLAUDE.md`, règles WFF :
  - en veille, une branche qui devient active est dessinée une minute avec ses conditions intérieures pas encore relues : un texte dont la forme
    change (« 2 h 37 » / « 37 min ») doit tenir dans un seul `Template`, avec des morceaux `subText` de longueur nulle ;
  - `textLength(icuBestText(…))` donne « parse error » sur Wear OS 6 ;
  - les fournisseurs système des pas et du cœur ne donnent qu'un texte court, sans maximum ni icône ;
  - l'agenda vide de Wear OS 4 envoie une icône presque noire ;
  - après un changement du fournisseur ou de l'accent par défaut, désinstaller puis réinstaller le cadran : l'ancien réglage reste ;
  - changer la langue sur Wear OS 4 : attendre 4 secondes entre `settings put` et `stop`, sinon le réglage est perdu.

## Fichiers communs modifiés

- `tools/cadrans/commun.py`, commits séparés : une page par image, puis reprise du correctif d'Aiguilles (`34a466a`). Le fichier est
  maintenant identique à celui de la branche `cadrans-aiguilles`.

## Refaire le cadran

`python3 tools/cadrans/gen_galet.py`, puis `./gradlew assembleDebug` dans `faces/galet`. Les options d'essai sont en tête du générateur.
