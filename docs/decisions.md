# Journal des décisions — Seli

Ajouter chaque nouvelle décision en bas, datée. Les décisions plus récentes remplacent les anciennes.

## 29/11/2026 (Daouda, avec Claude)

- **Produit** : une seule appli Wear OS qui regroupe horaires, mode Ramadan, jours spéciaux, complications, tuile, widget Wear OS 7 ; plus un cadran WFF dédié. Une seule sortie, tout inclus (le widget seul peut passer en V1.1 s'il n'est pas testable).
- **Nom** : Seli (« la prière » en bambara). Fiche : « Seli — Horaires de prière & Ramadan ». Paquets `tech.bagaly.seli` et `tech.bagaly.watchface.seli`.
- **Calcul** : sur la montre (Adhan Kotlin), sans réseau, aucune donnée collectée.
- **Méthode** : choisie automatiquement selon le pays, comme les grandes applis (type Muslim Pro), affichée et modifiable, avec ajustements ± minutes. Exception France : 12° / 15° / 18° présentés côte à côte, sans présélection. Afrique de l'Ouest : Ligue islamique mondiale.
- **Ramadan** : détection automatique par la date hégirienne + décalage −2…+2 jours + question de la veille (après le Maghrib). Imsak = marge de précaution réglable (0–20 min, défaut 10) ; le jeûne commence au Fajr. « Jour N », jamais « N/30 ».
- **Jours spéciaux** : niveaux « principaux » (défaut) / « tous » / « aucun » ; une seule pastille à la fois ; annonce garantie la veille (« Demain : … », « ce soir : … » pour les nuits) ; rappel 14 jours avant le Ramadan, 7 jours avant les autres ; Achoura en couleur neutre, sans vœu.
- **Cadran** : proposition **D** (lune réelle en haut, pastille entre la lune et les dates, dates grégorienne + hégirienne complète, heure + secondes alignées en haut des chiffres, deux colonnes de prières de même largeur centrées, compte à rebours, batterie · pas). Secondes masquées en veille (impossible techniquement de les animer).
- **Infos classiques** : batterie toujours visible ; pas via le fournisseur système (aucune permission santé) ; emplacement libre facultatif.
- **Voir tous les horaires** : toucher les colonnes ouvre l'écran « Aujourd'hui » de l'appli ; la tuile montre aussi la journée.
- **Rappels vibrants** : dès la V1, proposés à l'onboarding, désactivables globalement ou prière par prière ; pas de rappel pour le Chourouq.
- **Langues** : français et anglais ; noms arabes des prières ; pas de langues africaines en V1 ; arabe possible plus tard (mise en page RTL préparée).
- **Prix (proposé, à confirmer)** : appli payante 1,99–2,99 € avec tout inclus, cadran gratuit.
- **Planning** : développement lancé le 29/11 ; sortie dès la recette validée, au plus tard mi-janvier 2027 (Ramadan vers le 8 février 2027).
- **Recette** : émulateurs (API 33 + Wear OS 7) puis test interne Play avec des proches équipés (Daouda n'a pas de montre Wear OS).
- **Revues expertes** (pratique musulmane, technique Wear OS/Play) intégrées : section 18 du cahier des charges.
