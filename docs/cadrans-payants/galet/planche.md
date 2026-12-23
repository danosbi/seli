# Planche Galet : maquette et captures

Captures d'émulateur du 23/12/2026, à côté de la maquette. Wear OS 6 reçoit le palier 4, Wear OS 4 et le petit écran le palier 1. Rien n'est publié.

Les heures de prière viennent de l'appli Seli de l'émulateur : elles diffèrent de celles de la maquette, écrites à la main.

## Avec Seli

| Maquette | Wear OS 6 | Wear OS 4 |
|---|---|---|
| ![Maquette](images/maquette-avec-seli.jpg) | ![Wear OS 6](images/6p-fr-FR.jpg) | ![Wear OS 4](images/m0.jpg) |

- Remplissage plus sombre que la maquette : le crème sur `#2FD3B4` n'a que **1,6:1** de contraste. Il est maintenant à 4,7:1 au moins.
- Cœur et notifications sur Wear OS 5 et 6 ; notifications et agenda sur Wear OS 4, qui ne propose pas le cœur.
- Lune à la place de la météo : l'émulateur n'a pas de météo, et Wear OS 4 n'en propose pas aux cadrans.

## La limite du remplissage : deux solutions

| Deux petits traits (choisi) | Sans trait |
|---|---|
| ![Deux petits traits (choisi)](images/fil-traits.jpg) | ![Sans trait](images/fil-sans.jpg) |

- Même taux forcé (40 %) sur les deux, pour que la limite passe sous le texte. Aucun trait ne touche le texte.
- Contraste du texte **identique** dans les deux cas : nom et heure 4,74:1 sur le remplissage, 14,5:1 sur le fond ; « dans 2 h 54 » 4,70:1 et 14,4:1.
- Les traits sont gardés parce qu'ils marquent mieux la limite.

## Pastille presque vide, presque pleine

| 2 % (forcé) | 97 % (forcé) |
|---|---|
| ![2 % (forcé)](images/j02.jpg) | ![97 % (forcé)](images/j97.jpg) |

- Le remplissage et les traits suivent l'arrondi.

## Sans Seli

| Maquette | Wear OS 6, coucher | Wear OS 6, lever |
|---|---|---|
| ![Maquette](images/maquette-sans-seli.jpg) | ![Wear OS 6, coucher](images/6p-sans.jpg) | ![Wear OS 6, lever](images/6s2.jpg) |

- Sur l'émulateur, la position ne correspond pas au fuseau horaire : l'heure du lever (01:52) est donc étrange, mais c'est bien celle que donne la montre.

## Sans Seli, sans heure du soleil

| Wear OS 4, position inconnue | Seli pas encore réglée | Seli pas réglée, veille |
|---|---|---|
| ![Wear OS 4, position inconnue](images/s1.jpg) | ![Seli pas encore réglée](images/g1.jpg) | ![Seli pas réglée, veille](images/g1v.jpg) |

- Toucher la pastille ouvre Seli (vérifié). Si Seli n'est pas installée, le toucher doit ouvrir sa fiche Play : pas essayé avec Galet.

## Veille

| Maquette | Wear OS 4 : 6,2 % de pixels allumés | Wear OS 6 : 5,6 % |
|---|---|---|
| ![Maquette](images/maquette-veille.jpg) | ![Wear OS 4 : 6,2 % de pixels allumés](images/m1.jpg) | ![Wear OS 6 : 5,6 %](images/6w5.jpg) |

- Wear OS 6 assombrit lui-même la veille : le cadran Seli s'assombrit aussi. À regarder sur la vraie montre.

## Accents

| Or | Sable | Choix dans l'éditeur |
|---|---|---|
| ![Or](images/6or.jpg) | ![Sable](images/sable1.jpg) | ![Choix dans l'éditeur](images/e5.jpg) |

- La pastille, la date hégirienne et les secondes changent ; les icônes gardent leurs couleurs.

## Vendredi, Ramadan

| Joumou'a | Iftar | Iftar en veille |
|---|---|---|
| ![Joumou'a](images/vendredi.jpg) | ![Iftar](images/ramadan.jpg) | ![Iftar en veille](images/ramadan-v.jpg) |

## Passage à la prière suivante

| 12:47, Dhohr à 12:48 | 12:49, sans rien toucher |
|---|---|
| ![12:47, Dhohr à 12:48](images/p1.jpg) | ![12:49, sans rien toucher](images/p3.jpg) |

- À 12:48, la montre affiche le rappel de Seli, puis la pastille repart de zéro vers Asr.

## 12 heures

| AM | PM, Wear OS 6 | Veille |
|---|---|---|
| ![AM](images/h12.jpg) | ![PM, Wear OS 6](images/6h12.jpg) | ![Veille](images/h12v.jpg) |

- Sur la capture PM, la jauge des pas est absente : l'heure venait d'être reculée d'un jour et la montre ne donnait pas encore la valeur.

## Anglais, et températures sous zéro

| Anglais | Jumu'ah | -12° (valeur forcée) |
|---|---|---|
| ![Anglais](images/6p-en-US.jpg) | ![Jumu'ah](images/6en.jpg) | ![-12° (valeur forcée)](images/6sable.jpg) |

## Petit écran 192 dp

| 24 h | Date hégirienne longue, 12 h | Veille |
|---|---|---|
| ![24 h](images/8a.jpg) | ![Date hégirienne longue, 12 h](images/8b.jpg) | ![Veille](images/8av.jpg) |

- Rien de coupé.

## Arabe, turc, ourdou

| Arabe | Turc | Ourdou |
|---|---|---|
| ![Arabe](images/8-ar-EG.jpg) | ![Turc](images/8-tr-TR.jpg) | ![Ourdou](images/8-ur-PK.jpg) |

| Arabe, 6 minutes avant | Turc, 6 minutes avant | Ourdou, 6 minutes avant |
|---|---|---|
| ![Arabe, 6 minutes avant](images/8s-ar-EG.jpg) | ![Turc, 6 minutes avant](images/8s-tr-TR.jpg) | ![Ourdou, 6 minutes avant](images/8s-ur-PK.jpg) |

- En arabe et en ourdou, la pastille se remplit de droite à gauche.
- Le Bluetooth barré vient de la montre, pas du cadran.

## Autres écarts avec la maquette

- Batterie et météo remontées de 16 px : les mois hégiriens longs les touchaient.
- Jauge des pas en cercle plein : la montre donne le nombre de pas, pas l'objectif. Une appli qui donne un objectif aura un arc.
- Date hégirienne à y 113 au lieu de 112.

## Questions

- Elles sont en tête de `compte-rendu.md`.
