# Glossaire FR / EN — Seli

À utiliser tel quel dans `strings.xml`. Toute modification passe par Daouda (et idéalement un pratiquant / imam).

## Prières et moments

| Clé | Français | English | Remarque |
|---|---|---|---|
| fajr | Fajr | Fajr | début du jeûne |
| sunrise | Chourouq | Sunrise | « fin du Fajr », **pas une prière**, aucun rappel par défaut |
| dhuhr | Dhohr | Dhuhr | |
| jumuah | Joumou'a | Jumu'ah | remplace Dhohr le vendredi |
| asr | Asr | Asr | |
| maghrib | Maghrib | Maghrib | = iftar en Ramadan |
| isha | Icha | Isha | |
| imsak | Imsak (précaution) | Imsak (precaution) | marge avant le Fajr |
| suhoor_end | Fin du suhoor | End of suhoor | = Fajr |
| iftar | Iftar | Iftar | |
| adhan | adhan | adhan | l'appel à la prière : l'heure affichée par la mosquée (« Caler sur ma mosquée », 12/12) |
| iqama | iqama | iqama | le début de la prière en commun, quelques minutes après l'adhan ; ne pas confondre |

## Mois hégiriens

| # | Français | English |
|---|---|---|
| 1 | Mouharram | Muharram |
| 2 | Safar | Safar |
| 3 | Rabi' al-awwal | Rabi' al-Awwal |
| 4 | Rabi' ath-thani | Rabi' al-Thani |
| 5 | Joumada al-oula | Jumada al-Ula |
| 6 | Joumada ath-thania | Jumada al-Thaniyah |
| 7 | Rajab | Rajab |
| 8 | Cha'bane | Sha'ban |
| 9 | Ramadan | Ramadan |
| 10 | Chawwal | Shawwal |
| 11 | Dhou al-qi'da | Dhu al-Qi'dah |
| 12 | Dhou al-hijja | Dhu al-Hijjah |

Forme courte, **la seule employée partout** (appli, cadran, complications, tuile, widget ; recette du 04/12 au soir,
point 12) : « Rabi' I », « Rabi' II », « Joumada I », « Joumada II » (EN « Rabi' I », « Rabi' II », « Jumada I »,
« Jumada II ») ; les autres mois restent en entier. La forme longue du tableau ci-dessus sert de référence (nom du mois).
Le repli du cadran sans l'appli (date du système) écrit le mois en lettres, avec les formes de la ligne « Mois en
titre d'un emplacement court » ci-dessous : « 25 Joum. II 1448 » / « 25 Jum. II 1448 » (décision du 05/12 au soir ;
`tools/seli/hijri.py` lit cette ligne : la garder sous cette forme).

## Jours spéciaux (libellés des pastilles)

| Clé | Français | English | Ton |
|---|---|---|---|
| new_year | Nouvel an hégirien | Islamic New Year | aucun vœu |
| tasua | Tassou'a | Tasu'a | |
| ashura | Achoura | Ashura | **neutre**, aucun vœu |
| mawlid | Mawlid (naissance du Prophète ﷺ) | Mawlid (birth of the Prophet ﷺ) | niveau « tous » seulement |
| isra_miraj | Isra et Mi'raj (date traditionnelle) | Isra and Mi'raj (traditional date) | sur le cadran : sans la parenthèse |
| mid_shaban | Mi-Cha'bane | Mid-Sha'ban | aucune mention de jeûne |
| ramadan_day | Ramadan · jour %d | Ramadan · day %d | jamais « /30 » |
| la_mecque | La Mecque | Makkah (jamais « Mecca ») | décision du 01/12 (Daouda) |
| badr | bataille de Badr | Battle of Badr | décision du 30/11, majuscule en anglais le 01/12 (Daouda) |
| odd_night | nuit impaire | odd night | « ce soir : … » la veille |
| night_27 | Nuit du 27 | 27th night | |
| last_ten | 10 dernières nuits | Last ten nights | dès le Maghrib du 20 |
| eid_fitr | Aïd al-Fitr | Eid al-Fitr | « Aïd moubarak » / « Eid Mubarak » |
| shawwal_six | 6 jours de Chawwal | Six days of Shawwal | |
| dhul_hijja_ten | 10 premiers jours de Dhou al-hijja | First ten days of Dhu al-Hijjah | |
| arafat | Jour d'Arafat | Day of Arafah | |
| eid_adha | Aïd al-Adha | Eid al-Adha | « Aïd moubarak » / « Eid Mubarak » |
| tashriq | Jours de Tachriq | Days of Tashriq | aucune mention de jeûne |
| white_days | Jours blancs | White days | sauf 13 Dhou al-hijja |
| monday_fast | Jeûne du lundi | Monday fast | option désactivée par défaut ; jamais en Ramadan, à l'Aïd ni pendant le Tachriq |
| thursday_fast | Jeûne du jeudi | Thursday fast | idem |

## Formes courtes (décisions de Daouda du 02/12 et du 03/12)

Pour les emplacements courts des cadrans (SHORT_TEXT : texte de 7 caractères environ + titre) et pour l'en-tête
abrégé de la tuile et du widget. À utiliser telles quelles.

| Clé | FR texte | FR titre | EN texte | EN titre |
|---|---|---|---|---|
| Nouvel an hégirien | An 1449 | Nouvel | Yr 1449 | New |
| 10 premiers jours de Dhou al-hijja (03/12) | 10 j. | Dhul-hij. | 10 d. | Dhul-hij. |
| 6 jours de Chawwal | 6 jours | Chawwal | 6 days | Shawwal |
| Mi-Cha'bane | ½ Chab. | — | ½ Shab. | — |
| Jours blancs | Blanc | Jour | White | Day |
| Aïd al-Fitr / Aïd al-Adha | Fitr / Adha | Aïd | Fitr / Adha | Eid |
| Ramadan, jour N | Ram. N | — | Ram. N | — |
| Nuits impaires, nuit du 27 | Nuit N | Ce soir | Night N | Tonight |
| « Demain : X » | forme courte de X | Demain | forme courte de X | Tmrw |
| « X dans N jours » | forme courte de X | J-N | forme courte de X | D-N |
| Achoura, Arafat, Badr, Mawlid, Isra, Tachriq | tels quels (Achoura, Arafat, Badr, Mawlid, Isra, Tachriq) | — | Ashura, Arafah, Badr, Mawlid, Isra, Tashriq | — |
| Jeûne du lundi / du jeudi (03/12) | Lundi / Jeudi | Jeûne | Mon. / Thu. | Fast |
| Tassou'a (03/12) | Tassoua | — | Tasu'a | — |
| Début ou Aïd pas encore confirmé | Ramadan / Fitr | Demain ? | Ramadan / Fitr | Tmrw? |

Mois en titre d'un emplacement court : Mouh. / Muh., Safar, Rabi' I, Rabi' II, Joum. I / Jum. I, Joum. II / Jum. II,
Rajab, Chab. / Sha'b., Ramadan, Chaw. / Shaw., Dhul-qi. / Dhul-Q., Dhul-hij. / Dhul-H.

En-tête abrégé de la tuile et du widget en Ramadan (règle du 30/11, Q3 du 02/12) : « J16 » (jour du Ramadan),
« nuit 27 » / « night 27 », « Badr » : « J16 · demain : Badr », « J26 · ce soir : nuit 27 ».

## Formules

| Clé | Français | English |
|---|---|---|
| tomorrow | Demain : %s | Tomorrow: %s |
| tonight | Ce soir : %s | Tonight: %s |
| in_days | %1$s dans %2$d jours | %1$s in %2$d days |
| in_time | dans %s | in %s |
| ramadan_q | Le Ramadan commence-t-il demain chez vous ? | Does Ramadan start tomorrow where you are? |
| eid_q | L'Aïd est-il demain chez vous ? | Is Eid tomorrow where you are? |
| eve_yes | Oui, demain | Yes, tomorrow |
| eve_day_after | Non, après-demain | No, the day after |
| eve_r_yes / eve_r_day_after / eve_r_today | Oui, jeûne demain / Non, jeûne après-demain / Jeûne commencé aujourd'hui | Yes, fasting tomorrow / No, fasting the day after / Fasting started today |
| (le matin) | Le Ramadan commence-t-il aujourd'hui chez vous ? — Oui, jeûne aujourd'hui / Non, jeûne demain / Jeûne commencé hier | Does Ramadan start today where you are? — Yes, fasting today / No, fasting tomorrow / Fasting started yesterday |
| (Aïd, le matin) | L'Aïd est-il aujourd'hui chez vous ? — Oui, aujourd'hui / Non, demain | Is Eid today where you are? — Yes, today / No, tomorrow |
| ramadan_tomorrow_q | Ramadan demain ? | Ramadan tomorrow? |
| eve_not_yet | Pas encore annoncé | Not announced yet |
| eve_dh_title | Date de l'Aïd al-Adha | Date of Eid al-Adha |
| dhul_hijja_q | Le mois de Dhou al-hijja commence-t-il demain chez vous ? (le matin : … aujourd'hui …) — Oui, demain / Non, après-demain / Il a commencé aujourd'hui (le matin : Oui, aujourd'hui / Non, demain / Il a commencé hier) / Pas encore annoncé | Does the month of Dhu al-Hijjah start tomorrow where you are? (morning: … today …) — Yes, tomorrow / No, the day after / It started today (morning: Yes, today / No, tomorrow / It started yesterday) / Not announced yet |
| eve_dh_if_yes | Si oui, l'Aïd al-Adha sera le %s. (« dimanche 16 mai ») | If so, Eid al-Adha will be on %s. |
| badge_tonight | Ce soir : %s (événements de nuit) | Tonight: %s |
| ramadan_note_tomorrow | demain : %s (« demain : bataille de Badr ») | tomorrow: %s |
| high_latitude_fasting | Au-delà d'environ 48° de latitude, l'aube ou la nuit complète peuvent ne pas exister en été : les horaires marqués ≈ sont estimés. Pour le jeûne, les avis diffèrent (horaires locaux estimés, horaires du pays le plus proche, ou ceux de La Mecque). Suivez l'avis de votre mosquée. | Beyond about 48° latitude, dawn or full night may not occur in summer: times marked ≈ are estimated. For fasting, opinions differ (estimated local times, times of the nearest country, or those of Makkah). Follow your mosque's guidance. |
| eve_can_correct | Vous pourrez corriger votre réponse dans les réglages. | You can correct your answer in Settings. |
| month_start | Début du Ramadan %d / Aïd al-Fitr %d / Début de Dhou al-hijja %d | Start of Ramadan %d / Eid al-Fitr %d / Start of Dhu al-Hijjah %d |
| month_start_forget | Revenir au calcul (Efface votre réponse) | Back to calculation (Erases your answer) |
| method_gmp18 | France 18° | France 18° |
| approx | ≈ heure estimée (haute latitude) | ≈ estimated time (high latitude) |
| qibla_note | Direction approximative ; en cas de doute, suivez la mosquée. | Approximate direction; if in doubt, follow your mosque. |
| today_city_time | Horaires à l'heure de %1$s (UTC+1) — décalage de la ville, « UTC+0 » pour un décalage nul | Times in %1$s time (UTC+1) |
| zone_changed | Vous avez changé de fuseau horaire (UTC+1). Mettre à jour votre ville ? — décalage de la montre (décision du 05/12) | You have changed time zone (UTC+1). Update your city? |
| zone_buttons | Utiliser ma position / Choisir une ville / Garder %s | Use my location / Choose a city / Keep %s |
| onb_location_disabled | Localisation désactivée : activez-la ou choisissez une ville. | Location is off: turn it on or choose a city. |

## Arabe, turc et ourdou (23/12/2026, à relire)

Propositions de la branche `langues-ar-tr-ur`, **pas encore relues** par une personne dont c'est la langue. Hésitations :
`docs/langues/questions-<langue>.md`. Source des textes : `tools/seli/langues/<langue>.txt`.

### Prières et moments

| Français | العربية | Türkçe | اردو |
|---|---|---|---|
| Fajr | الفجر | Sabah | فجر |
| Chourouq | الشروق | Güneş | طلوع آفتاب |
| Dhohr | الظهر | Öğle | ظہر |
| Joumou'a | الجمعة | Cuma | جمعہ |
| Asr | العصر | İkindi | عصر |
| Maghrib | المغرب | Akşam | مغرب |
| Icha | العشاء | Yatsı | عشاء |
| Imsak (précaution) | الإمساك (احتياطًا) | İmsak (temkinli) | امساک (احتیاطی) |
| Fin du suhoor | نهاية السحور | Sahurun sonu | ختمِ سحری |
| Iftar | الإفطار | İftar | افطار |
| Iqama | الإقامة | Kamet | اقامت |

### Mois hégiriens (forme affichée)

| Français | العربية | Türkçe | اردو |
|---|---|---|---|
| Mouharram | محرم | Muharrem | محرم |
| Safar | صفر | Safer | صفر |
| Rabi' I | ربيع الأول | Rebiülevvel | ربیع الاول |
| Rabi' II | ربيع الآخر | Rebiülahir | ربیع الثانی |
| Joumada I | جمادى الأولى | Cemaziyelevvel | جمادی الاول |
| Joumada II | جمادى الآخرة | Cemaziyelahir | جمادی الثانی |
| Rajab | رجب | Recep | رجب |
| Cha'bane | شعبان | Şaban | شعبان |
| Ramadan | رمضان | Ramazan | رمضان |
| Chawwal | شوال | Şevval | شوال |
| Dhou al-qi'da | ذو القعدة | Zilkade | ذوالقعدہ |
| Dhou al-hijja | ذو الحجة | Zilhicce | ذوالحجہ |

### Jours spéciaux

| Français | العربية | Türkçe | اردو |
|---|---|---|---|
| Nouvel an hégirien | رأس السنة الهجرية | Hicri yılbaşı | اسلامی نیا سال |
| Tassou'a | تاسوعاء | Tasua | 9 محرم (تاسوعاء) |
| Achoura | عاشوراء | Aşure günü | یومِ عاشوراء |
| Mawlid (naissance du Prophète ﷺ) | المولد النبوي (مولد النبي ﷺ) | Mevlid Kandili (Peygamberimizin ﷺ doğumu) | عید میلاد النبی ﷺ |
| Isra et Mi'raj (date traditionnelle) | الإسراء والمعراج (التاريخ المتداول) | Miraç Kandili (geleneksel tarih) | شبِ معراج (روایتی تاریخ) |
| Mi-Cha'bane | النصف من شعبان | Berat Kandili | شبِ برات (15 شعبان) |
| Ramadan | رمضان | Ramazan | رمضان |
| Aïd al-Fitr | عيد الفطر | Ramazan Bayramı | عید الفطر |
| 6 jours de Chawwal | ستة أيام من شوال | Şevval orucu (6 gün) | شوال کے چھ روزے |
| 10 premiers jours de Dhou al-hijja | العشر الأوائل من ذي الحجة | Zilhicce'nin ilk 10 günü | عشرۂ ذوالحجہ |
| Jour d'Arafat | يوم عرفة | Arefe günü | یومِ عرفہ |
| Aïd al-Adha | عيد الأضحى | Kurban Bayramı | عید الاضحیٰ |
| Jours de Tachriq | أيام التشريق | Teşrik günleri | ایامِ تشریق |
| Jours blancs | الأيام البيض | Eyyam-ı bîd | ایامِ بیض |
| Jeûne du lundi | صيام الاثنين | Pazartesi orucu | پیر کا روزہ |
| Jeûne du jeudi | صيام الخميس | Perşembe orucu | جمعرات کا روزہ |
| Aïd moubarak | عيد مبارك | Bayramınız mübarek olsun | عید مبارک |
