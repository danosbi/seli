# Seli 1.0.3 en test interne, montre et téléphone ensemble (15/12/2026)

Préparé le 15/12 pour le soir même : Daouda utilise Seli lui-même pendant une semaine. Rien n'est envoyé depuis le
dépôt ; les gestes ci-dessous sont à faire par Daouda. Déroulé complet de la première mise en ligne : `mep-1.0.md`.

## 1. Les fichiers (prêts sur le Mac)

Dans `out/publication/`, construits et contrôlés par `python3 tools/publication/construire.py` (tests, Lint,
validation du cadran, signature avec la clé d'envoi de Seli, permissions, capacité Wear gardée) :

| Fiche | Piste | Bundle | Code |
|---|---|---|---|
| Appli `tech.bagaly.seli` | Test interne **Wear OS** | `seli-montre-1.0.3-100031.aab` | 100031 |
| Appli `tech.bagaly.seli` | Test interne (piste principale, **téléphone**) | `seli-telephone-1.0.3-100030.aab` | 100030 |
| Cadran `tech.bagaly.watchface.seli` | Test interne **Wear OS** | `seli-cadran-1.0.3-10003.aab` | 10003 |

Pourquoi 1.0.3 : la Console a déjà la 1.0.2 (10002) sur les deux fiches, et le code a changé depuis (appli du
téléphone, calendrier du Ramadan, BC141 à BC146). Les codes suivent la règle du 12/12 (`publication.md`, 5 ter) et
dépassent tous 10002. Le cadran a changé après la construction de la 1.0.2 (« Prières : appli Seli », 12/12) :
l'envoyer aussi.

## 2. Dans la Play Console, ce soir

Appli `tech.bagaly.seli` :

1. **Tester › Test interne › piste Wear OS** › Créer une version › importer `seli-montre-1.0.3-100031.aab`.
   Nom : « 1.0.3 ». Notes de version (ci-dessous) › Enregistrer › Examiner › Déployer.
2. **Tester › Test interne (piste principale, téléphones)** › Créer une version › importer
   `seli-telephone-1.0.3-100030.aab`, même nom et mêmes notes › Déployer.
3. **Testeurs** : cocher la même liste « Proches Seli » sur **les deux pistes** (sinon la fiche dit sur le téléphone
   « disponible seulement pour vos autres appareils », essai du 14/12). Ouvrir le lien d'inscription de chaque piste
   avec son compte et accepter.
4. **Android XR** : **à décocher** (Paramètres avancés › Facteurs de forme), recommandation : Seli n'a ni écran ni
   essai pour un casque ; l'appli du téléphone n'y sert à rien sans montre. Même chose sur la fiche du cadran.

Cadran `tech.bagaly.watchface.seli` :

5. **Test interne, piste Wear OS** › importer `seli-cadran-1.0.3-10003.aab`, nom « 1.0.3 » › Déployer ;
   Android XR décoché ; même liste de testeurs.

Notes de version (500 caractères au plus) :

- fr-FR : « Appli du téléphone : importez le calendrier de l'année ou du Ramadan de votre mosquée (photo ou fichier) ;
  la montre suit ses horaires et cale son calcul pour les autres jours. Réglages partagés entre la montre et le
  téléphone. Corrections. »
- en-US : « Phone app: import your mosque's yearly or Ramadan timetable (photo or file); the watch follows its times
  and fits its calculation for the other days. Settings shared between watch and phone. Fixes. »

Si la Console signale une erreur de signature, de `versionCode` ou de `targetSdk` : s'arrêter et noter le message exact.

## 3. Sur la montre et le téléphone

- **Désinstaller d'abord les versions d'essai** : Seli sur la montre, le cadran Seli, et Seli sur le téléphone. Elles
  sont signées avec la clé de débogage : Play ne peut pas les remplacer (« conflit avec un paquet existant »).
- **Réglages** : rien à perdre, Seli a été remis à zéro cette nuit ; l'accueil est à refaire de toute façon (Seli n'a
  pas de sauvegarde Google, `allowBackup="false"`).
- Installer depuis Play : l'appli du **téléphone** sur le Honor ; l'appli de la **montre** et le **cadran** depuis le
  Play Store de la montre (ou depuis le téléphone, « Installer sur d'autres appareils »).
- Ouvrir Seli sur la montre, faire l'accueil (position, méthode, rappels, heure exacte), puis ouvrir l'appli du
  téléphone : « Montre reliée » doit s'afficher. Poser le cadran Seli s'il le souhaite.

Vérifications de la semaine : celles de `mep-1.0.md`, section 4, plus la fluidité (version sans débogage) et un
calendrier de mosquée importé depuis le téléphone.
