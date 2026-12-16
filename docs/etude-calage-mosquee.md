# Étude « Caler sur ma mosquée » (12/12/2026)

But : savoir si l'on peut retrouver le calcul d'une mosquée à partir de ses horaires d'**un ou deux jours**, et avec
quelle justesse sur le reste de l'année. C'est la base de « Caler sur ma mosquée » sur la montre
(`core/mosque/MosqueFit.kt`) et de l'appli compagnon.

## Données

Calendriers annuels 2026 de 12 mosquées, relevés sur les pages publiques de Mawaqit (`mawaqit.net/fr/m/…`) pour
l'étude seulement. **Aucune donnée Mawaqit n'est livrée dans Seli** : leurs conditions interdisent tout usage
lucratif (décision du 12/12). Les tests de Seli utilisent leurs propres références (`NiortMawaqitTest` est un relevé
fait avant cette décision, en test seulement, jamais dans l'appli).

| Ville | Mosquée (page Mawaqit) |
|---|---|
| Paris | grande-mosquee-de-paris |
| Lyon | grande-mosquee-de-lyon-lyon-69008-france |
| Marseille | la-grande-mosquee-ali-hacene-blidi-marseille-13003-france |
| Strasbourg | lagms ; mosquee-de-la-gare-de-strasbourg-strasbourg |
| Lyon (Décines) | mosquee-centrale-lyon-ditib-decines-charpieu-69150-france |
| Niort | mosquee-acmds-niort-79000-france |
| Bruxelles | gmb |
| Londres (Hedon) | hedon-mosque-islamic-london-united-kingdom |
| Montréal | alsalam-mtl |
| Bamako | mosque-al-ikhlass-bamako-91094-mali |
| Dakar | grande-mosquee-des-mamelles-dakar-15000-senegal |

## Résultats

Part des jours de l'année où les six heures de Seli sont **à 2 min au plus** de celles de la mosquée (11 mosquées,
Bamako mise à part, voir plus bas) :

| Stratégie | À 2 min |
|---|---|
| Méthode par défaut du pays, sans ajustement | 50 % |
| Ajustements tirés d'un jour | 82 % |
| Méthode la plus proche, d'après un jour | 87 % |
| Angles retrouvés d'après un jour | 86 % |
| Deux jours (hiver + été), angles | 88 % |
| **Deux jours, angles ou intervalles fixes** | **91 %** (96 % à 5 min) |

- Par prière, avec la meilleure stratégie : Fajr 80 %, Icha 82 %, Asr 94 %.
- Six mosquées sont reproduites toute l'année à 1 min près.
- Strasbourg (grande mosquée) et Lyon DITIB suivent des règles saisonnières qu'aucun calcul simple ne reproduit.
- **Asr** : Seli est à −0,5 / +1,5 min des tables de la NOAA ; les mosquées arrondissent leur Asr à ±2 min selon la
  saison. D'où un ajustement de l'Asr seulement à partir de 3 min.
- Beaucoup de mosquées d'Europe mettent le **Fajr à un intervalle fixe avant le lever** (souvent 1 h 30) et l'**Icha
  à un intervalle fixe après le Maghrib** : d'où les intervalles fixes ajoutés au calcul (`CalcSettings`).

## Bamako

Les heures Mawaqit de la mosquée Al-Ikhlass ne sont pas fiables (Maghrib jamais avant 18:40, date de mise à jour
inconnue). D'après Daouda : le Maghrib va d'environ 18:00 à 19:00 selon la saison, et l'Icha vient environ 1 h après.
Le calcul MWL de Seli correspond à cette description. **Ne pas se fier aux calendriers en ligne d'une mosquée sans
savoir s'ils sont tenus à jour.**

## Mesures du 16/12 (une date ou deux)

Réglages de départ par défaut, écart sur toute l'année avec les heures de la mosquée : moyenne, plus grand écart, part
des heures à 2 min au plus.

| Mosquée | Sans calage | Une date | Deux dates |
|---|---|---|---|
| Niort, calendrier réel 2026 | 13,3 min ; 72 ; 40 % | 0,7 min ; 6 ; 97 % | 0,6 min ; 6 ; 98,6 % |
| Casablanca, calendrier officiel des Habous (186 jours) | 2,85 min ; 7 ; 33 % | 0,4 min ; 7 ; 99,6 % | 0,4 min ; 2 ; 100 % |
| Cas fictif : intervalles fixes de 90 min, Bruxelles | 11 min | 5,2 min ; 88 ; 74 % | 0,2 min ; 51 (rare) ; 98,5 % |

- Pour une mosquée ordinaire, la deuxième date apporte presque rien : elle est donc facultative. Elle compte pour les
  mosquées qui suivent des intervalles fixes, surtout dans le nord de l'Europe.
- Une seule date **de juin** vaut autant : Niort 0,56 min en moyenne et 98,9 % à 2 min ; Casablanca 0,44 min et 100 % ;
  intervalles fixes à Bruxelles 6 min et 74 % (la deuxième date y reste utile).
- Deux défauts du calage trouvés et corrigés : la méthode Moonsighting n'est plus déduite d'une seule saison ni mêlée à
  un intervalle fixe (jusqu'à 24 min d'écart quelques jours par an) ; un intervalle fixe n'est retenu que si les deux
  dates le distinguent vraiment d'un angle (6 min d'écart au moins ; jusqu'à 20 min d'erreur sinon).

## Ce qu'on en retient pour Seli

1. Un jour suffit presque toujours ; **un deuxième jour à l'autre saison** (21 juin ou 21 décembre) départage un angle
   d'un intervalle fixe. Depuis le 16/12, il est facultatif, l'année passée ou à venir au choix.
2. Ordre de recherche : méthodes connues, puis angles de 10° à 22° par demi-degré, puis intervalles fixes ; une
   méthode connue à 0,5° près est préférée à des angles (plus parlante) ; les réglages actuels sont gardés quand ils
   collent aussi bien (essai du 12/12 sur 5554).
3. Doutes signalés : Chourouq à plus de 10 min du lever calculé (autre ville ?), Dhohr à plus de 15 min ou Maghrib à
   plus de 10 min après le calcul (heure de l'iqama ?), écart restant de plus de 3 min (heures fixes ?).
4. Pour les mosquées aux règles propres, la vraie réponse est le **calendrier de l'année** importé par l'appli
   compagnon (photo ou fichier), suivi tel quel par la montre.
