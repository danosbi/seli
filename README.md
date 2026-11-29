# Seli — horaires de prière & Ramadan pour Wear OS

**Seli** (« la prière » en bambara) affiche les horaires de prière partout sur la montre : complication pour
n'importe quel cadran, tuile, cadran dédié et widget Wear OS 7. Les horaires sont calculés **sur la montre, sans
réseau**. Pendant le Ramadan, tout passe automatiquement en suhoor/iftar, puis revient en mode normal.

- Appli : `tech.bagaly.seli` (Kotlin, Compose for Wear OS) — `apps/seli/`
- Cadran : `tech.bagaly.watchface.seli` (Watch Face Format v1, sans code) — `faces/seli/`
- Wear OS 4+ (minSdk 33), français et anglais.

## Documents

| Fichier | Contenu |
|---|---|
| [`docs/cahier-des-charges.md`](docs/cahier-des-charges.md) | Cahier des charges complet (la section 18 fait foi) |
| [`docs/cahier-des-charges.html`](docs/cahier-des-charges.html) | Version interactive : maquettes du cadran, situations (normal, Ramadan, jour spécial, veille) |
| [`docs/decisions.md`](docs/decisions.md) | Journal des décisions |
| [`docs/glossaire.md`](docs/glossaire.md) | Termes religieux FR/EN |
| [`docs/avancement.md`](docs/avancement.md) | Suivi des jalons |
| [`CLAUDE.md`](CLAUDE.md) | Instructions pour Claude Code |

## Principes

- Aucune donnée collectée, aucune permission Internet.
- La méthode de calcul est choisie selon le pays et reste modifiable (en France : 12°, 15° ou 18°, au choix).
- Calcul : bibliothèque [Adhan](https://github.com/batoulapps/adhan-kotlin) (MIT). Villes : [GeoNames](https://www.geonames.org/) (CC BY 4.0).

## Démarrer

Ouvrir `apps/seli/` dans Android Studio (le projet est créé au jalon J1), lancer un émulateur
« Wear OS Large Round » API 33, puis :

```
./gradlew :app:installDebug      # depuis apps/seli/
./gradlew test                    # tests unitaires de core/
```

© Daouda Bengaly — Bagaly Tech. Tous droits réservés.
