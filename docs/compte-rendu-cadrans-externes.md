# Seli et les 13 cadrans externes : compte rendu (24/12/2026)

Branche `cadrans-externes`, poussée. Dossier : `~/Desktop/Projets/seli-externes`. Rien n'est publié, rien n'est sur `main`.

**Seli donne déjà tout ce qu'il faut aux 13 cadrans.** Aucune donnée n'a été ajoutée ni changée pour eux.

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

- **Onze des 13 cadrans avec Seli** : pas encore annoncés par l'autre session.
- **Repos profond forcé** (`dumpsys deviceidle force-idle`) : tout le cadran se fige, aiguilles comprises, puis se rattrape au réveil. Cela semble
  venir de l'émulateur ; à regarder sur une vraie montre.
- **Wear OS 6** : pas essayé dans ce lot, 5566 sert à l'autre session. **TalkBack** : pas écouté.
- **Phrases turques de l'aide** : reformulées, à relire. Les pages de relecture montrent encore l'ancien texte de l'aide.

## Décisions prises seul

Elles sont dans `docs/decisions.md`, « Seli reliée aux cadrans externes ». Toutes sont réversibles.

## Version de Seli à sortir avant ces cadrans

La prochaine livraison de Seli, avec cette branche, sous un numéro plus haut que 1.1.2 (à choisir à la construction). La 1.1.1 ne va
jamais en production. Sans cette branche, les cadrans reçoivent les mêmes prières, mais l'aide ne les reconnaît pas.

## Cadrans essayés avec Seli

| Cadran | Montre | Résultat |
|---|---|---|
| Aiguilles (déjà existant) | Wear OS 4 | Prière, temps restant, perle et date hégirienne reçus, actif et en veille |
| Sable | Wear OS 5 | Tout est reçu et juste, toucher compris. **À corriger** : une date hégirienne longue touche les index de 5 h et 7 h |
| Sable en chiffres | Wear OS 5 | Tout est reçu et juste, toucher compris. **À décider** : une perle reste sur l'arc quand Seli n'est pas réglée |
| Les 11 autres | — | En attente |

Essais de Sable et Sable en chiffres (24/12, version format 2) : actif et veille, passage de la Joumou'a à l'Asr en veille à la minute juste,
Iftar un jour de jeûne, dates longues en français et en anglais, Seli pas réglée, sans Seli, Seli installée après. Dans ce dernier cas,
l'aide de Seli nomme bien le nouveau cadran.
