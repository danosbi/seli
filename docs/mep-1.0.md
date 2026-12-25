# Mise en production de Seli (version 1.2.0)

Préparé le 11/12/2026, mis à jour le 25/12/2026. Tout ce qui pouvait l'être est prêt ; les étapes ci-dessous sont à faire par Daouda (clé, Play
Console). Rien n'est publié depuis le dépôt.

> **Avant la mise en production (règle du 20/12/2026).** La **1.1.1 ne va jamais en production**, même par « Promouvoir la
> version » : elle contient le journal de la boussole, réservé au test interne. Quand Daouda donne le go, **Claude Code** :
> 1. met `COMPASS_JOURNAL = false` (`apps/seli/app/build.gradle.kts`) et monte la version (1.1.2 ou plus : Play refuse un
>    code déjà envoyé) ;
> 2. lance `python3 tools/publication/construire.py --production`, qui échoue si le journal est resté actif ;
> 3. donne à Daouda les noms des trois fichiers et les consignes d'envoi pour l'appli Claude.
>
> **Fait depuis la 1.1.2 (23/12/2026). La 1.2.0 la remplace** : elle passe d'abord en test interne, puis cette même version va en production, **le même
> jour que les cadrans payants** qu'elle propose (écran « Cadrans »). Un cadran qui ne sort pas ce jour-là se retire de `OurFace` avant la construction.
>
> L'appli Claude n'envoie en production que ces fichiers, et seulement après le go de Daouda.

**Ordre : l'appli d'abord, le cadran ensuite** (le cadran renvoie vers l'appli).

## 1. Sur le Mac (5 minutes)

```sh
cd ~/Desktop/Projets/seli
bash tools/publication/creer_cle.sh                       # une seule fois (déjà fait)
python3 tools/publication/construire.py --production      # tests, contrôles, puis les trois bundles signés
```

Sauvegarder hors du Mac `~/cles/seli-upload.jks` et son mot de passe. Le second script doit finir par « Prêt à envoyer
sur la Play Console ». Les fichiers à envoyer sont dans `out/publication/` :

| Fiche | Bundle | Visuels |
|---|---|---|
| Appli `tech.bagaly.seli`, piste Wear OS | `seli-montre-1.2.0-102001.aab` | `play/appli/` |
| Appli `tech.bagaly.seli`, piste téléphone | `seli-telephone-1.2.0-102000.aab` | `play/appli/` |
| Cadran `tech.bagaly.watchface.seli` | `seli-cadran-1.2.0-10200.aab` | `play/cadran/` |

## 2. Play Console : à vérifier une fois pour le compte

- **Japon** : qui vend au Japon devait donner une autorisation de paiement avant le 01/12/2026 ; sinon Google retient
  **tous** les versements, de tous les pays, jusqu'à ce que ce soit fait. Cela concerne aussi les cadrans déjà en vente.
  Play Console ou centre de paiement › bouton « Continuer »
  ([règle](https://support.google.com/googleplay/android-developer/answer/18100766)). Sinon, décocher le Japon.
- **Statut de commerçant** (Europe) : à déclarer avant le 01/02/2027, sous peine de blocage des mises à jour. Un compte
  personnel déclaré commerçant verra son **adresse et son téléphone affichés** sur Google Play à partir du 01/03/2027
  ([règle](https://support.google.com/googleplay/android-developer/answer/17594752)). Choix de Daouda.
- **12 testeurs pendant 14 jours** : seulement pour les comptes personnels créés après le 13/11/2023, donc pas celui-ci.
  Si la Console le réclame quand même, la production attend ces 14 jours.

## 3. Play Console : pour chaque fiche

1. **Les deux fiches sont « Gratuites »** (décision du 23/12/2026) : l'appli **et** le cadran. **Choix définitif, fait par Daouda
   lui-même dans la Console** : Google ne permet pas de revenir en arrière.
   - Une fiche à créer se crée « Gratuite ». Celle de l'appli existe depuis le 12/12 avec un prix : la passer en gratuit.
   - Noms : « Seli : horaires de prière » ; « Seli — Cadran Prière ».
2. **Passage de l'appli en gratuit** : Monétisation › Prix de l'appli › « Gratuite », **avant** la mise en production.
3. **Activer Wear OS** : Test et publication › Paramètres avancés › Formats › « + Ajouter un format » › Wear OS, puis
   Gérer › « Utiliser une piste de publication dédiée à Wear OS ». Après l'étape 7 (bundle importé), y revenir : s'il propose
   d'accepter la distribution Wear OS et les règles d'examen, accepter
   ([aide](https://support.google.com/googleplay/android-developer/answer/13295490)).
4. **Fiche principale** (français, puis anglais) : textes de `docs/publication.md`, section 4 ; visuels du dossier `play/`.
   - Icône : `icone-512.png` ; image de présentation : `presentation-1024x500-fr.png` ou `-en.png`.
   - Captures Wear OS : toutes les `fr/montre-…` ou `en/montre-…` ; captures téléphone : `telephone-1…4`.
   - Cadran : « Gérer les tags », choisir ceux qui décrivent le cadran (règle WO-G9 de Google).
   - Catégorie : appli « Style de vie », cadran « Personnalisation » ; contact support.apps@bagalytech.com.
5. **Contenu de l'appli**, les mêmes réponses pour les deux fiches :

   | Question | Réponse |
   |---|---|
   | Politique de confidentialité | https://danosbi.github.io/apps-privacy/seli/ |
   | Annonces | Non |
   | Accès à l'appli | Aucune connexion requise |
   | Classification du contenu | Questionnaire, aucun contenu sensible |
   | Public cible | 13 ans et plus |
   | Sécurité des données | Aucune donnée collectée ni partagée |
   | Fonctions financières, santé | Aucune |
   | ID publicitaire, actualités, appli gouvernementale | Non |

6. **Pays** : tous ceux proposés, pour les deux fiches (Guinée et Mauritanie à recocher pour le cadran : l'appli est gratuite).
7. **Test interne** : la montre sur la piste **Wear OS**, le téléphone sur la piste **principale**, le cadran sur la piste Wear OS
   de sa fiche ; les mêmes testeurs partout. Créer une version › importer le bundle › nom « 1.2.0 » › Enregistrer ›
   Examiner › Déployer.

S'arrêter et noter le message exact si la Console signale une erreur de signature, de `versionCode` ou de `targetSdk`.

**« Vous n'avez pas importé de symboles de débogage »** (bundle du téléphone, vu le 15/12) : simple avertissement, on peut
déployer. La construction les demande depuis la 1.0.4 (`debugSymbolLevel`), mais il n'y en a pas à importer : les deux
seules bibliothèques natives viennent de Google (`libmlkit_google_ocr_pipeline.so`, `libandroidx.graphics.path.so`),
livrées sans symboles ; Seli n'a pas de code natif à elle. S'il y en avait un jour, `construire.py` copierait
`native-debug-symbols.zip` à côté des bundles, dans `out/publication/` (à importer sur la page du bundle : Explorateur
d'app bundles › Téléchargements). Les plantages de Seli (Kotlin) restent lisibles : leur fichier est dans le bundle.

## 4. Sur la montre, depuis le lien de test interne

Désinstaller d'abord la version d'essai de Seli et son cadran (signés avec une autre clé : Play ne peut pas les
remplacer, et les réglages seront à refaire).

- [ ] Installer l'appli, faire l'accueil, puis installer et poser le cadran.
- [ ] Autoriser l'heure exacte ; vibration et notification à l'heure d'une prière.
- [ ] Tuile ajoutée à la main ; complications gardées après un redémarrage.
- [ ] Qibla vers la bonne direction, y compris après avoir retourné l'écran (Paramètres › Orientation).
- [ ] Une journée de batterie ; TalkBack (`docs/recette.md`, section 11).

## 5. Production

Après le test interne (une semaine prévue au cahier) : promouvoir la version de la piste Wear OS en production, appli
d'abord, et l'envoyer à l'examen de Google (souvent 7 jours ou moins, parfois davantage). Le cadran suit quand l'appli est en
ligne. Mettre ensuite `main` à jour depuis `recette-1.0`, après accord de Daouda.

## Limites connues, acceptées ou à revoir en 1.1

- **Asr** : peut s'afficher une à deux minutes avant l'heure calculée précisément, en automne (Bamako 37 s, Paris 59 s ; au
  pire 87 s entre 40° et 48° de latitude, 123 s à 60°, mesuré le 11/12).
- **Décalage hégirien changé à la main** pendant un mois dont le début a été noté par la question de la veille, puis question
  de l'Aïd laissée sans réponse : le 1 Chawwal peut ne pas s'afficher. Répondre à la question suffit.
- **Maroc, montres au fuseau non mis à jour** : le Maroc est à UTC+0 depuis le 20/09/2026. Si la montre l'ignore et que
  l'utilisateur corrige l'heure en choisissant un autre fuseau, les horaires de Casablanca s'affichent avec une heure de
  décalage. Les rappels sonnent au bon moment.
- **Aïd al-Fitr 1448** : calculée le 9 mars 2027 ; plusieurs pays annonceront peut-être le 10. Seli pose la question le 8 au
  soir ; il faut y répondre.
- **Montre qui redémarre la nuit avec un code de verrouillage** : les rappels repartent au premier déverrouillage ; le Fajr
  peut manquer (règle d'Android, non vérifiée sur la montre).
- **Wear OS 4** : batterie du cadran figée après un passage par l'éditeur (BC89).
