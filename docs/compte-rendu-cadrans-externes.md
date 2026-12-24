# Seli et les 13 cadrans externes : compte rendu (24/12/2026)

Branche `cadrans-externes`, poussée. Dossier : `~/Desktop/Projets/seli-externes`. Rien n'est publié, rien n'est sur `main`.

**Seli donne déjà tout ce qu'il faut aux 13 cadrans, tous essayés avec elle sur Wear OS 5.** Aucune donnée n'a été ajoutée ni changée
pour eux. Deux défauts d'affichage trouvés dans les cadrans ont été corrigés par l'autre session, puis revérifiés.

## Questions pour Daouda

1. **Ramadan.** Avec le service choisi pour les 13 cadrans, un jour de jeûne affiche « Iftar » du Fajr au Maghrib, sans Dhohr ni Asr, comme le
   cadran Seli. Tu as choisi l'autre règle pour Galet et Aiguilles (Dhohr, Asr, puis Iftar). Laquelle pour ces 13 cadrans ? La seconde
   demande de changer de service (`FacePrayerService`) dans chaque cadran, avant sa publication.
2. **Identifiants des 13 paquets** : à confirmer avant toute publication, ils sont définitifs ensuite. La liste est dans le manifeste.

## Ce qui est fait

- **Contrat** : `docs/contrat-cadrans.md`, version 1, relu ligne par ligne dans le code. Corrections par rapport au kit :
  - le temps restant doit être corrigé avec le dernier chiffre de l'heure, sinon il manque souvent une minute ;
  - Seli pas réglée : la date hégirienne reçoit aussi « Seli » et « Régler » ;
  - en 12 h, l'espace avant AM / PM est insécable.
- **Tests du contrat** : 12 tests. Services et types, jour normal, sens de la valeur, vendredi, minuit, veille du Ramadan, Iftar et Imsak, avant le
  premier réglage, 36 h sans recalcul. La valeur est calculée comme le fait la montre, à la seconde près.
- **Liste unique des cadrans** : 17 cadrans dans `<queries>` du manifeste (Seli, Anneau 24 h, Aiguilles, Galet et les 13).
- **Aide « cadran ajouté avant l'appli »** : elle nomme le bon cadran, avec le nom affiché sur la montre, dans les cinq langues.
- **APK de test** : `apps/seli/app/build/outputs/apk/debug/app-debug.apk`, version 1.1.2 de débogage.

## Ce qui est vérifié

- **Tests** : tous verts (montre, téléphone, calcul). Android Lint : 0 erreur.
- **Veille, Wear OS 4 (5554), cadran Aiguilles** : une capture par minute de 16:36 à 17:03, soit 28 minutes de suite, sans toucher à l'heure.
  Le temps restant est juste à chaque minute. Le passage du Maghrib (16:58) à l'Icha (18:35, « dans 1 h 37 ») se fait seul, écran en veille.
- **Aide** : Seli installée après Aiguilles. Le cadran montrait ses replis, l'aide le nommait, et l'ajouter de nouveau l'a relié.

## Ce qui n'est pas vérifié

- **Repos profond forcé** (`dumpsys deviceidle force-idle`) : tout le cadran se fige, aiguilles comprises, puis se rattrape au réveil. Cela semble
  venir de l'émulateur ; à regarder sur une vraie montre.
- **Wear OS 6** : pas essayé dans ce lot, 5566 sert à l'autre session. Elle dit y avoir vu les 13 cadrans justes avec Seli.
- **TalkBack** : pas écouté. La date du jour sera sans doute lue deux fois quand Seli est là, par le cadran et par Seli.
- **Phrases turques de l'aide** : reformulées, à relire. Les pages de relecture montrent encore l'ancien texte de l'aide.

## Découvert en route : nos cadrans peuvent prendre la police d'un autre

L'autre session l'a reproduit sur Wear OS 6 en changeant de cadran, et l'a corrigé chez elle en donnant un `weight` différent à chaque
police. Seli, Anneau 24 h, Aiguilles et Galet n'en déclarent pas : c'est sans doute le défaut du 24 h « vu deux fois, non expliqué ».
Rien n'est changé ici, à faire et à essayer dans une tâche à part.

## Décisions prises seul

Elles sont dans `docs/decisions.md`, « Seli reliée aux cadrans externes ». Toutes sont réversibles.

## Version de Seli à sortir avant ces cadrans

La prochaine livraison de Seli, avec cette branche, sous un numéro plus haut que 1.1.2 (à choisir à la construction). La 1.1.1 ne va
jamais en production. Sans cette branche, les cadrans reçoivent les mêmes prières, mais l'aide ne les reconnaît pas.

## Cadrans essayés avec Seli

| Cadran | Montre | Résultat |
|---|---|---|
| Aiguilles (déjà existant) | Wear OS 4 | Prière, temps restant, perle et date hégirienne reçus, actif et en veille |
| Les 13 cadrans externes | Wear OS 5 | Tout est juste, après correction de deux défauts |

**Les deux défauts, corrigés dans les cadrans et revus le 24/12 au soir :**

1. « 28 Mouharram 1449 » touchait les index de 5 h et 7 h sur Neige, Sable, Eau, Sable fin et Neige immaculée. Seli n'envoie une forme
   courte qu'au-delà de 18 caractères. Ces cadrans écrivent maintenant plus petit au-delà de 15.
2. Seli désinstallée après la pose du cadran : la date civile disparaissait aussi, sauf sur Grande date (Chrono gardait le numéro du
   jour). Elle est maintenant dessinée hors de l'emplacement de Seli.

Essais du 24/12, version format 2, sur les 13 cadrans :

- Seli réglée, en actif et en veille : prière, temps restant à la minute, perle, date hégirienne ;
- jour de jeûne (« Iftar 18:00 »), dates longues en français (06/05 et 03/07/2027) ;
- Seli pas réglée : « Seli / Régler », sans perle ; sans Seli : lever du soleil et date civile ;
- toucher : la prière et la date hégirienne ouvrent Seli ;
- Seli installée après : l'aide nomme le dernier cadran installé, essayé avec « Sable en chiffres ».

Sur Sable et Sable en chiffres seulement : passage de la Joumou'a à l'Asr en veille, à la minute juste.
