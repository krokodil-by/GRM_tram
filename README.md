# Passages Reims

<img src="fastlane/metadata/android/fr-FR/images/featureGraphic.png" alt="Passages Reims : trams et bus de Reims, en temps réel">

Les prochains trams et bus du Grand Reims dans une application Android et un widget, lisible sur
l'écran de verrouillage des téléphones qui l'acceptent. En français et en anglais.

- **Tout le réseau** : tramway et bus, lignes et arrêts lus dans les données officielles.
- **L'arrêt qu'il faut** : le favori le plus proche s'affiche tout seul, ou celui choisi à la main.
- **Rien que les directions utiles** : toutes celles d'un arrêt, quelques-unes ou une seule.
- **Temps réel et théorique jamais confondus** : le temps réel est sur une plaque pleine, avec
  un symbole d'ondes ; le théorique n'a qu'un contour, une horloge et la mention « théorique ».
- **Ni compte, ni publicité, ni mesure d'audience, ni serveur intermédiaire.** La position ne quitte
  pas le téléphone.

<p>
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/1.png" width="200" alt="Passages à l'arrêt Opéra">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/2.png" width="200" alt="Le widget sur l'écran de verrouillage">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/3.png" width="200" alt="Détail d'une ligne : temps réel et horaires théoriques">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/4.png" width="200" alt="Arrêts alentour et lignes qui les desservent">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/5.png" width="200" alt="Choix des directions affichées pour un arrêt">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/6.png" width="200" alt="Réglages du widget">
</p>

Application indépendante, sans lien avec Grand Reims Mobilités, la Communauté urbaine du Grand Reims
ni leur exploitant.

## Installer

Il faut Android 12 ou une version suivante.

1. Télécharger [`dist/passages-reims.apk`](dist/passages-reims.apk) sur le téléphone et l'ouvrir.
2. Android demande d'autoriser l'installation depuis l'application utilisée (Fichiers, Chrome…) :
   accepter, puis revenir en arrière.
3. Ouvrir **Passages Reims** avec une connexion Internet : les horaires de tout le réseau (environ
   4 Mo) sont téléchargés et enregistrés.
4. Choisir un premier arrêt, par son nom ou parmi les **arrêts autour de moi**, puis les directions à
   afficher.

L'installation d'applications hors Play Store est bloquée si la « Protection avancée » d'Android est
activée. À partir de 2027, Android étend aussi à tous les pays la
[vérification des développeurs](docs/publication.md#diffuser-lapk-hors-de-google-play).

## Ajouter le widget

**Écran d'accueil** : dans les réglages de l'application, ouvrir **Widget** puis toucher **Ajouter à
l'écran d'accueil**.

**Écran de verrouillage** : l'application indique la marche à suivre sur la même page. Sur Pixel, ces
widgets sont désactivés d'origine.

1. Toucher **Ouvrir ces réglages** et activer **Widgets sur l'écran de verrouillage**.
2. Verrouiller le téléphone et balayer l'écran de verrouillage **vers la gauche**.
3. Toucher **Ajouter des widgets** ou, si la page en contient déjà, appuyer longuement et choisir
   **Personnaliser les widgets**, puis **Ajouter un widget**.
4. Dans l'onglet **Parcourir**, choisir **Passages Reims**, toucher **Ajouter**, puis **OK**.

Sur les autres marques, tout dépend du constructeur : Android ne permet pas à une application de
savoir si le téléphone accepte les widgets sur l'écran de verrouillage.

Android ne permet pas non plus de poser un widget à côté de l'horloge : il occupe la page voisine.
Pour voir les passages sans aucun geste, sur tous les téléphones, activer le **suivi en direct**, qui
les affiche dans une notification.

<p>
  <img src="docs/widget_reseau.png" width="380" alt="Widget clair : Opéra, deux trams et deux bus aux couleurs de leurs lignes">
  <img src="docs/widget_tram.png" width="380" alt="Widget sombre : Opéra, trois directions de tram en temps réel">
  <img src="docs/widget_une.png" width="380" alt="Widget : une seule direction, affichée en grand">
  <img src="docs/widget_theorique.png" width="380" alt="Widget : horaires théoriques, temps réel indisponible">
</p>

## Personnaliser

| Réglage | Où |
| --- | --- |
| Arrêt automatique ou épinglé | **Passages** : toucher **Le plus proche**, sous son nom |
| Ajouter ou retirer un favori | **Arrêts** : toucher l'étoile |
| Directions affichées pour un arrêt | **Passages** : toucher **Toutes les directions**, sous son nom |
| Nom d'un favori | ouvrir l'arrêt, puis **Personnaliser** |
| Nombre de directions et passage suivant dans le widget | **Réglages** : **Widget** |
| Thème clair, sombre ou automatique | **Réglages** |
| Langue | réglages d'Android, langue de l'application |

Tout est enregistré sur le téléphone et conservé après une mise à jour ou un redémarrage.

Les directions se choisissent dès l'ajout d'un arrêt, puis à tout moment : la première touchée devient
la seule affichée, les suivantes s'y ajoutent. Le choix vaut pour l'application, le widget et le suivi
en direct. Si le réseau crée plus tard une destination sur une ligne choisie, elle apparaît d'elle-même
et peut être retirée : un changement de nom ou une déviation ne vide donc pas l'affichage.

## Lire le widget

| Affichage | Signification |
| --- | --- |
| **4 min** sur une plaque pleine, avec les ondes | temps réel : heure annoncée par l'exploitant pour ce véhicule |
| **5 min** dans un simple contour, avec une horloge et « théorique » | heure de la grille, non confirmée pour ce véhicule |
| **05:12** | passage dans plus d'une heure, ou écran éteint lors du dernier affichage |
| `14:31` en haut | dernière actualisation réussie du temps réel |
| « Horaires théoriques » en haut | temps réel indisponible ou vieux de plus de cinq minutes |

Même quand le temps réel fonctionne, un passage est « théorique » dans trois cas, fréquents en bus :

- le véhicule passe dans plus d'une heure environ : l'exploitant ne l'annonce pas encore ;
- l'exploitant publie pour lui une simple copie de la grille, sans suivi (environ un bus sur six
  lors des mesures du 30 décembre 2026) ;
- l'arrêt manque dans les données temps réel de la course. L'heure est alors décalée du retard
  constaté aux arrêts voisins. Si l'arrêt n'est pas desservi à cause d'une déviation, les données ne
  permettent pas de le savoir.

Les courses supprimées disparaissent du widget et restent visibles, barrées, dans l'application.

## Fréquence d'actualisation

Android décide en dernier ressort. Voici ce que fait l'application, et ce que le système permet :

| Situation | Sans suivi en direct | Avec suivi en direct |
| --- | --- | --- |
| Écran allumé, verrouillé | environ chaque minute | environ toutes les 30 secondes |
| Écran allumé, déverrouillé | environ chaque minute en Wi‑Fi, toutes les 4 minutes en réseau mobile, jamais si le widget n'est que sur l'écran de verrouillage | environ chaque minute en Wi‑Fi, toutes les 4 minutes en réseau mobile |
| Allumage de l'écran | dès qu'Android remet l'alarme en attente, en général aussitôt | aussitôt |
| Téléphone resté longtemps immobile (veille prolongée) | peut attendre jusqu'à 9 minutes ; le bouton du widget fonctionne toujours | aussitôt |
| Écran éteint | aucune requête | aucune requête |
| Aucun passage avant 45 minutes | toutes les 10 minutes | toutes les 10 minutes |

L'exploitant lui-même ne publie de nouvelles données que toutes les 45 secondes à 4 minutes. Chaque
actualisation commence donc par une question d'un demi-kilooctet (« y a‑t‑il du nouveau ? ») ; les
170 Ko du flux ne sont téléchargés que s'il a changé.

Écran éteint, le widget remplace les minutes par des **heures de passage** (« 14:36 ») dès qu'il en
a l'occasion : elles restent justes même si Android retarde la mise à jour suivante.

### Suivi en direct (facultatif)

Une application de widget n'est pas prévenue de l'allumage de l'écran, et Android lui coupe le
réseau et la position en veille prolongée. Seul un **service de premier plan** lève ces limites, au
prix d'une notification permanente. Il est désactivé par défaut et s'active dans les réglages de
l'application. Il s'arrête au même endroit, par le bouton **Arrêter** de la notification ou en la
balayant.

## Choix automatique de l'arrêt

Le favori le plus proche l'emporte, quel que soit leur nombre. Pour éviter les allers-retours,
l'application ne change d'arrêt que si l'autre est nettement plus proche : l'avantage doit atteindre
40 % de la distance qui sépare les deux arrêts, avec un maximum d'un kilomètre. Si la position est
absente ou trop vague pour départager deux arrêts, le dernier arrêt reste affiché.

La position approximative d'Android ne distingue pas deux arrêts voisins. L'application le signale et
propose la position exacte quand des favoris sont à moins de trois kilomètres l'un de l'autre.

## Autorisations

| Autorisation | Utilité | Obligatoire |
| --- | --- | --- |
| Internet, état du réseau | télécharger les horaires | oui (accordée d'office) |
| Position approximative | choisir le favori le plus proche | non : l'arrêt peut être imposé |
| Position exacte | départager des favoris voisins, trouver les arrêts alentour | non |
| Position en permanence | changer d'arrêt tout seul, écran verrouillé et sans suivi en direct | non ; absente de la version Google Play |
| Notifications | afficher la notification du suivi en direct | non |
| Service de premier plan | bouton « Actualiser » du widget et suivi en direct | accordée d'office |
| Démarrage du téléphone | relancer le suivi en direct s'il était activé | accordée d'office |

Sans la position en permanence, Android refuse la position à une application en arrière-plan. Le
widget garde alors le dernier arrêt jusqu'à un appui sur **Actualiser**, qui la rend de nouveau
accessible. Le suivi en direct y a accès aussi, sauf juste après un redémarrage du téléphone.

## Vie privée

- La position sert uniquement à choisir l'arrêt et à trouver ceux des alentours, sur le téléphone.
  Elle n'est ni enregistrée ni transmise.
- L'application ne contacte que deux adresses, celles des horaires, sans identifiant ni cookie. Elle
  télécharge toujours le réseau entier : rien n'indique quels arrêts sont suivis.
- Les favoris restent sur le téléphone, hors de la sauvegarde Google.
- Sur l'écran de verrouillage, le widget est lisible par toute personne qui tient le téléphone, nom
  du favori compris.
- Aucun outil de mesure d'audience ni bibliothèque publicitaire.

[Politique de confidentialité](docs/confidentialite.md), la même que dans l'application.

## Données

| Donnée | Source | Mise à jour |
| --- | --- | --- |
| Lignes, arrêts et horaires (GTFS) | `api.grandest2.cityway.fr` | vérifiés chaque jour en Wi‑Fi ; plus tôt si la grille expire ou si le temps réel cite des courses inconnues |
| Temps réel (GTFS‑RT) | `proxy.transport.data.gouv.fr` | voir la fréquence d'actualisation |

Les deux sont publiées par la Communauté urbaine du Grand Reims, sous licence ouverte Etalab :
[Offre de transport du réseau Grand Reims Mobilités](https://transport.data.gouv.fr/datasets/offre-de-transport-du-reseau-grand-reims-mobilites-communaute-urbaine-du-grand-reims).

Les derniers horaires valides sont gardés sur le téléphone (environ 7 Mo) : sans réseau, le widget
continue avec la grille théorique. Un arrêt renommé ou déplacé dans les données est suivi
automatiquement.

## Compiler

Il faut un JDK 21 et le SDK Android 37.2.

```bash
./gradlew :app:assembleRelease
```

L'APK se trouve ensuite dans `app/build/outputs/apk/release/`. Pour Google Play, `:app:bundlePlay`
prépare la même application sans la position en permanence : voir le
[guide de publication](docs/publication.md).

Android n'accepte une mise à jour que si elle est signée avec la même clé que la version installée.
La clé n'est pas dans le dépôt. Pour signer, placer à la racine le fichier de clé et un fichier
`keystore.properties` (ignorés par git) :

```properties
storeFile=ma-cle.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Sans eux, l'APK est signé avec la clé de débogage de la machine : il s'installe, mais ne remplace
pas une version signée autrement. Penser à augmenter `versionCode` dans `app/build.gradle.kts` à
chaque nouvelle version.

## Organisation du code

Kotlin, sans service Google ni bibliothèque réseau. Le widget est un `AppWidgetProvider` avec
`RemoteViews`, la solution native la plus directe : elle donne la main sur chaque taille et chaque
mise à jour.

| Dossier (`app/src/main/kotlin/fr/tramreims/`) | Rôle |
| --- | --- |
| `gtfs`, `realtime` | lecture des horaires officiels et du flux temps réel |
| `model` | réseau, favoris, passages, préférences d'affichage |
| `engine` | calculs sans accès au téléphone : passages, choix de l'arrêt, recherche, fréquence, textes |
| `data` | téléchargement, stockage, préférences ; `TramRepository` relie l'ensemble |
| `widget`, `live`, `refresh` | widget, suivi en direct, alarme et vérification quotidienne |
| `location` | position, lue seulement au moment d'actualiser |
| `ui` | écrans de l'application (Compose) |

Les couleurs et les formes sont définies une seule fois, dans `res/values/colors.xml` et
`res/values/dimens.xml` : les écrans Compose et le widget y puisent tous les deux. `PaletteTest` vérifie
les contrastes dans les deux thèmes.

Les animations partent toutes de `ui/Motion.kt` : durées, courbes, ressorts, appui, réponse haptique,
apparition des cartes et repère de sélection. Trois règles les encadrent :

- une animation suit un geste ou un changement réel de valeur, jamais une simple actualisation ;
- elle agit sur le dessin plutôt que sur la mise en page, et rien ne tourne en boucle hors chargement ;
- elle suit l'échelle de durée d'Android : « Supprimer les animations » affiche aussitôt l'état final.

Le widget n'est pas animé. Android le redessine d'un bloc, hors de l'application : sa stabilité et la
batterie passent avant.

Les textes sont en anglais dans `res/values` et en français dans `res/values-fr`.

## Tests

```bash
./gradlew :app:testDebugUnitTest
```

Les tests s'exécutent sans téléphone. Ils couvrent la lecture des données, la fusion du temps réel et
de la grille (retards, suppressions, arrêts omis, flux interrompu, passage à minuit, changement
d'heure), le choix de l'arrêt, les pannes de réseau, la localisation refusée ou désactivée, les
préférences, le widget et les écrans dans de nombreuses tailles, avec de grands caractères et dans les
deux langues, et la notification. Certains s'exécutent aussi sur Android 12 et 14.

`RealDataTest` compare l'application à un calcul indépendant sur un
[extrait de données réelles](app/src/test/resources/donnees_reelles/LISEZMOI.md). Les aperçus du
widget et des écrans sont enregistrés dans `app/build/apercus/`. `MotionTest` y ajoute chaque animation,
image par image (`film_*.png`), et `ReducedMotionTest` vérifie que tout reste immédiat sans animations.

L'APK a aussi été essayé sur deux téléphones émulés, avec les données réelles :

- **Android 17** : installation, mise à jour et redémarrage sans perte des réglages, widget sur
  l'écran d'accueil et sur l'écran de verrouillage, actualisation automatique, bouton **Actualiser**
  sans déverrouiller, suivi en direct et son arrêt. L'émulateur désactive d'origine la page de widgets
  de l'écran de verrouillage : elle a été activée pour l'essai ;
- **Android 12** : première ouverture, recherche, arrêts alentour, favoris, widget posé depuis
  l'application puis actualisé, suivi en direct, mise à jour. Les animations de la 3.1.0 y ont été
  filmées au ralenti, puis revues image par image : onglets, cartes, chiffres, plaques, changement
  d'arrêt, étoile, panneau des directions, thème et retour. Leur fluidité, elle, ne se mesure pas
  sur un téléphone émulé.

Rien n'a encore été vérifié sur un vrai téléphone.

## Limites

- **Écran de verrouillage** : le widget est sur une page voisine de l'horloge, à un balayage. Le
  toucher ailleurs que sur **Actualiser** ouvre l'application, donc demande le déverrouillage.
- **Fréquence** : aucune cadence n'est garantie. L'économiseur de batterie et l'économiseur de
  données peuvent suspendre les actualisations ; le widget passe alors aux horaires théoriques après
  cinq minutes.
- **Précision** : l'heure en temps réel est celle de l'exploitant. Sur 23 minutes de mesures le
  30 décembre 2026, elle tombait juste à une minute près dans 93 % des cas pour les trams et 86 %
  pour les bus à moins de cinq minutes du passage ; entre dix et vingt minutes, dans 88 % et 56 %
  des cas. Pour un tram qui n'a pas quitté son terminus, elle reprend l'heure prévue.
- **Déviations et arrêts non desservis** : l'application ne les affiche que si l'exploitant les
  indique dans ses données, ce qu'il ne semble pas faire systématiquement.
- **Application jamais touchée** : au bout de plusieurs mois sans la moindre interaction, Android met
  une application en sommeil et lui retire ses autorisations. Un appui sur le widget suffit à
  l'éviter. L'option **Gérer l'appli si inutilisée**, dans les infos de l'application, désactive ce
  comportement.
- **Installation hors Play Store** : à partir de janvier 2027, Android étend progressivement à tous
  les pays la [vérification des développeurs](docs/publication.md#diffuser-lapk-hors-de-google-play).
  Un APK non enregistré ne s'installera et ne se mettra plus à jour qu'après une procédure avancée.
