# Publier l'application

Tout ce qui peut être préparé à l'avance l'est. Restent les étapes qui engagent la personne qui
publie : compte, identité, adresse de contact et envoi.

| Prêt | Où |
| --- | --- |
| Paquet Google Play | `./gradlew :app:bundlePlay` → `app/build/outputs/bundle/play/app-play.aab` |
| Titre, descriptions, nouveautés (français, anglais) | `fastlane/metadata/android/` |
| Icône, bandeau et captures (français, anglais) | `fastlane/metadata/android/*/images/` |
| Politique de confidentialité | [`docs/confidentialite.md`](confidentialite.md), et dans l'application |
| Réponses aux déclarations | ci-dessous |

La version Google Play est l'application normale, sans l'autorisation « position en permanence » :
Google la réserve aux applications dont une fonction principale en dépend. Le suivi en direct rend le
même service.

## 1. Avant l'envoi

1. **Compte.** Ouvrir un [compte Play Console](https://support.google.com/googleplay/android-developer/answer/6112435?hl=fr) :
   25 $ une seule fois, avec une vérification d'identité. Un compte personnel
   [affiche publiquement](https://support.google.com/googleplay/android-developer/answer/13628312?hl=fr)
   le nom légal, le pays et une adresse électronique : en créer une dédiée à l'application.
2. **Adresse de contact.** Inscrire cette adresse dans `contact_address`
   (`app/src/main/res/values/strings.xml`) : la rubrique « Contact » apparaît alors dans
   l'application. Recompiler ensuite.
3. **Page de confidentialité.** Google exige une
   [adresse web publique](https://support.google.com/googleplay/android-developer/answer/10144311?hl=fr).
   Celle-ci est déjà en ligne et suit la branche par défaut du dépôt :
   `https://github.com/krokodil-by/GRM_tram/blob/HEAD/docs/confidentialite.md`

## 2. Créer la fiche

| Champ | Réponse |
| --- | --- |
| Nom, langue par défaut | Passages Reims, français (France) |
| Type, prix | application, gratuite |
| Catégorie | Cartes et navigation |
| Publicité | non |
| Accès à l'application | tout est accessible sans compte |
| Public visé | 13 ans et plus ; l'application n'est pas conçue pour les enfants |
| Classification du contenu | catégorie utilitaire, « non » à toutes les questions |
| Application développée pour un organisme public | non ; la description cite la source des données et l'absence de lien officiel, [comme Google le demande](https://support.google.com/googleplay/android-developer/answer/9514050?hl=fr) |

À la première version, Google propose de créer la clé de signature. Pour que la version du Play Store
puisse remplacer un APK déjà installé, choisir plutôt d'envoyer la clé existante
([signature d'application Play](https://support.google.com/googleplay/android-developer/answer/9842756?hl=fr)).
Sinon, il faudra désinstaller l'APK, et ses favoris, avant d'installer la version du Play Store.

## 3. Déclarations

Textes en anglais, à copier tels quels.

### Sécurité des données

- Collecte ou partage de données : **non**. La position est traitée sur le téléphone uniquement, ce que
  Google [ne considère pas comme une collecte](https://support.google.com/googleplay/android-developer/answer/10787469?hl=fr).
- Si les questions suivantes sont posées : données chiffrées pendant le transfert, oui (HTTPS) ;
  création de compte, non.

### Position exacte

Depuis 2026, une application pour Android 17 qui lit la position exacte plus d'une fois doit le
[justifier](https://support.google.com/googleplay/android-developer/answer/17033915?hl=fr).

> The app shows the next departures at the user's nearest favourite stop, in the app and in a
> widget. In Reims, half of the stops are less than 260 m away from another one. Approximate
> location, accurate to a few kilometres, cannot tell them apart and would show the wrong stop.
> Precise location is optional: the app asks for approximate location first, suggests precise
> location only when favourites are close to each other or when the user searches for stops around,
> and remains fully usable without any location. Location is read when departures are refreshed,
> compared on the device with the coordinates of the stops, then discarded. It is never stored or
> sent.

### Services de premier plan

Google demande, [pour chaque type](https://support.google.com/googleplay/android-developer/answer/13392821?hl=fr),
une description et une courte vidéo.

`FOREGROUND_SERVICE_SPECIAL_USE`

> Live tracking, turned on by the user in the settings and off by default, keeps the next departures
> up to date on the lock screen, in an ongoing notification and in the widget. The data changes every
> minute, only matters while the screen is on, and no other foreground service type covers it.
> If the task were deferred, the user would read an outdated waiting time and miss a tram. It is
> stopped from the notification, by dismissing it, or in the settings. No work is done while the
> screen is off. The same service runs for a few seconds when the user taps "Refresh" in the widget.

`FOREGROUND_SERVICE_LOCATION`

> While live tracking is on, or when the user taps "Refresh" in the widget, the app reads the location
> to show the nearest favourite stop. Without it, the lock screen would keep showing the previous
> stop after the user has moved. Location is processed on the device and discarded.

Vidéo, moins de 30 secondes, une seule suffit : réglages, activer « Suivi en direct », verrouiller,
montrer la notification et le widget qui s'actualisent, toucher « Arrêter ».

## 4. Test fermé, puis mise en ligne

Un compte personnel créé après le 13 novembre 2023 doit d'abord faire tester l'application par
[au moins 12 personnes pendant 14 jours consécutifs](https://support.google.com/googleplay/android-developer/answer/14151465?hl=fr) :
créer un test fermé, y envoyer le paquet, partager le lien d'inscription, puis demander l'accès à la
production.

## 5. Versions suivantes

1. Augmenter `versionCode` et `versionName` dans `app/build.gradle.kts`.
2. Lancer `./gradlew :app:testDebugUnitTest :app:lintDebug :app:bundlePlay :app:assembleRelease`.
3. Écrire les nouveautés dans `fastlane/metadata/android/*/changelogs/<versionCode>.txt`.
4. Envoyer le paquet dans Play Console, avec un déploiement progressif.

Les horaires se mettent à jour seuls : une nouvelle version n'est nécessaire que si les adresses des
données changent.

## Diffuser l'APK hors de Google Play

C'est possible, par exemple depuis les « releases » de GitHub, mais fragile : à partir de janvier
2027, Android étend progressivement à tous les pays la
[vérification des développeurs](https://developer.android.com/blog/posts/android-developer-verification-2027).
Une application non enregistrée ne s'installera et ne se mettra plus à jour qu'après une procédure
avancée : mode développeur, redémarrage et un jour d'attente. Le compte Play Console permet aussi
d'enregistrer un APK diffusé ailleurs. Un compte gratuit à diffusion limitée existe, pour 50 appareils
au plus.
