# Aiguilles : maquette et capture côte à côte

23/12/2026. Version à ouvrir sur téléphone : `planche.html` (images incluses). Maquette à gauche, capture d'émulateur à droite.

## Avec Seli, coloris Terre

| Maquette | Capture |
|---|---|
| ![maquette](images/maquette-aiguilles-1.jpg) | ![capture](images/wo6-terre.jpg) |

Wear OS 6. La prière est celle de Paris le 19 décembre à 10 h 10. La perle est à 24,0°, soit 12 h 48 : l'heure affichée. Les pas et le cœur sont ceux de l'émulateur. La lune remplace la météo, que l'émulateur n'a pas.

## Sans Seli

| Maquette | Capture |
|---|---|
| ![maquette](images/maquette-aiguilles-0.jpg) | ![capture](images/wo6-sans.jpg) |

Wear OS 6, appli Seli désinstallée avant la pose du cadran. Pas de perle, pas de date hégirienne ; en haut, le prochain coucher du soleil.

## Veille

| Maquette | Capture |
|---|---|
| ![maquette](images/maquette-aiguilles-2.jpg) | ![capture](images/wo6-terre-veille.jpg) |

Wear OS 6. L'émulateur baisse lui-même la lumière en veille (il fait pareil avec le cadran Seli) : les vraies couleurs sont celles de la capture Wear OS 4, plus bas.

## Coloris Terre

| Maquette | Capture |
|---|---|
| ![maquette](images/maquette-aiguilles-coloris-0.jpg) | ![capture](images/wo6-sans-signature.jpg) |

Même cadran sans la signature « SELI », pour comparer.

## Coloris Nuit

| Maquette | Capture |
|---|---|
| ![maquette](images/maquette-aiguilles-coloris-1.jpg) | ![capture](images/wo6-nuit.jpg) |

Choisi dans l'éditeur de la montre.

## Coloris Sauge

| Maquette | Capture |
|---|---|
| ![maquette](images/maquette-aiguilles-coloris-2.jpg) | ![capture](images/wo6-sauge.jpg) |

Choisi dans l'éditeur de la montre.

## Autres états (sans maquette)

| | |
|---|---|
| ![Veille, Wear OS 4](images/wo4-terre-veille.jpg)<br>Veille, Wear OS 4 | ![Veille sans Seli](images/wo6-sans-veille.jpg)<br>Veille sans Seli |
| ![Wear OS 4 : notifications et lune](images/wo4-terre.jpg)<br>Wear OS 4 : notifications et lune | ![Petit écran, Wear OS 4, sans Seli](images/p192-sans.jpg)<br>Petit écran, Wear OS 4, sans Seli |
| ![Petit écran 192 dp](images/p192-terre.jpg)<br>Petit écran 192 dp | ![Petit écran, vendredi](images/p192-jumuah.jpg)<br>Petit écran, vendredi |
| ![Vendredi, français](images/wo6-jumuah.jpg)<br>Vendredi, français | ![Vendredi, anglais, 12 h](images/wo6-en-12h-jumuah.jpg)<br>Vendredi, anglais, 12 h |
| ![12 h, français](images/wo6-12h-fr.jpg)<br>12 h, français | ![12 h, Chourouq, Wear OS 4](images/wo4-12h.jpg)<br>12 h, Chourouq, Wear OS 4 |
| ![Ramadan : Iftar, turc](images/wo6-tr-ram.jpg)<br>Ramadan : Iftar, turc | ![Ramadan : Imsak](images/wo4-imsak.jpg)<br>Ramadan : Imsak |
| ![Plus de 12 h avant Fajr](images/wo6-isha12h.jpg)<br>Plus de 12 h avant Fajr | ![Après minuit](images/wo6-minuit.jpg)<br>Après minuit |
| ![Arabe](images/p192-ar.jpg)<br>Arabe | ![Arabe, vendredi](images/p192-ar-vendredi.jpg)<br>Arabe, vendredi |
| ![Ourdou](images/p192-ur.jpg)<br>Ourdou | ![Turc](images/p192-tr.jpg)<br>Turc |
| ![Soleil inconnu : l'heure en chiffres](images/wo6-sans-soir.jpg)<br>Soleil inconnu : l'heure en chiffres | ![Éditeur : une autre donnée](images/e5.jpg)<br>Éditeur : une autre donnée |

## Écarts avec la maquette, et pourquoi

- Petits cadrans de rayon 37 au lieu de 31 : « 12 345 » et « 100 % » à 24 px n'entrent pas dans 31. Ils ne se touchent pas et chaque zone de toucher fait 80 px.
- Perle à 215 px du centre, comme sur la maquette. Le texte du cahier dit « vers 203 » : elle couvrirait les index et les points des minutes.
- « dans 2 h 54 » en Terre : #938677 au lieu de #8F8273. L'ancienne couleur donnait 4,28:1 sur la lame la plus claire ; la nouvelle donne 4,51:1.
- Textes de 18 px remontés à 20 px (date, date hégirienne, temps restant), valeurs à 24 px.
- Arc des pas : la montre n'envoie qu'un texte, sans objectif. L'arc est calculé sur 10 000 pas, fixe.
- Lune à la place de la météo quand la montre n'a pas de météo, et toujours sur Wear OS 4 (la météo n'existe qu'à partir de Wear OS 5).
- Sur Wear OS 4, notifications à la place du cœur : la montre n'y propose pas la fréquence cardiaque aux cadrans.
- Une seule image de fond, teintée par le coloris, au lieu d'une image par coloris : même rendu à un niveau près, moins de mémoire.
- « Mer. 23 déc. » : la date suit le format de la montre. En turc, le jour vient après (« 19 Ara Cmt »).
- Si la montre ne connaît pas le soleil, l'heure s'écrit en chiffres en haut : la zone n'est jamais vide.

## Questions

1. Signature « SELI » à 12 px : la garder (recommandé : c'est une signature, pas une information) ou la retirer ?
2. Objectif de 10 000 pas, fixe : d'accord, ou pas d'arc du tout ?
3. Quand la prochaine prière est à plus de 12 h (Fajr, le soir en hiver), la perle se pose là où l'aiguille passe déjà une fois avant l'heure. La laisser (recommandé : « dans 12 h 03 » lève le doute), ou la cacher au-delà de 12 h ?
