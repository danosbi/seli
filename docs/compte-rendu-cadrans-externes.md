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

