# Passages Reims

Prochains trams et bus du réseau Grand Reims Mobilités dans un widget Android natif, lisible sur
l'écran de verrouillage d'un Pixel sous Android 17, sans déverrouiller le téléphone.

<p>
  <img src="docs/widget_tram.png" width="380" alt="Widget sombre : Danton-Rauseo, deux destinations de tram en temps réel">
  <img src="docs/widget_tram_bus.png" width="380" alt="Widget clair : Opéra, deux trams et deux bus aux couleurs de leurs lignes">
</p>
<p>
  <img src="docs/widget_theorique.png" width="380" alt="Widget : horaires théoriques, temps réel indisponible">
  <img src="docs/widget_compact.png" width="380" alt="Widget compact, deux destinations côte à côte">
</p>

- **Tout le réseau** : tramway et bus, lignes et arrêts lus dans les données officielles. Aucun arrêt
  n'est figé dans le code.
- **Des favoris libres** : recherche par nom, choix des lignes et des destinations, renommage. Deux
  favoris sont proposés au départ ; ils se modifient et se suppriment comme les autres.
- **Un seul arrêt affiché**, le favori le plus proche du téléphone, ou celui choisi à la main.
- **Temps réel et théorique jamais confondus** : le temps réel est en couleur avec un symbole
  d'ondes ; le théorique est neutre et porte la mention « théorique ».
- Ni compte, ni publicité, ni serveur intermédiaire. La position ne quitte pas le téléphone.

## Installer

1. Copier `dist/passages-reims.apk` sur le téléphone et l'ouvrir.
2. Android demande d'autoriser l'installation depuis l'application utilisée (Fichiers, Chrome…) :
   accepter, puis revenir en arrière.
3. Ouvrir **Passages Reims** une première fois avec une connexion Internet : les horaires de tout le
   réseau (environ 4 Mo) sont téléchargés et enregistrés.
4. Toucher **Autoriser la position** : la position approximative suffit pour des favoris éloignés de
   plusieurs kilomètres.

Android 17 est nécessaire (`minSdk 37`). L'installation d'applications hors Play Store est bloquée
si la « Protection avancée » d'Android est activée.

## Ajouter le widget à l'écran de verrouillage

Sur Pixel, les widgets de l'écran de verrouillage sont désactivés par défaut.

1. Dans l'application, ouvrir les réglages (roue dentée) et toucher **Ouvrir ces réglages**, puis
   activer **Widgets sur l'écran de verrouillage**. Le chemin complet : Paramètres → Écran et
   tactile → Écran de verrouillage.
2. Verrouiller le téléphone et balayer l'écran de verrouillage **vers la gauche**.
3. Toucher **Ajouter des widgets** ou, si la page en contient déjà, appuyer longuement et choisir
   **Personnaliser les widgets**, puis **Ajouter un widget**.
4. Dans l'onglet **Parcourir**, choisir **Passages Reims**, puis toucher **Ajouter**.
5. Redimensionner le widget en hauteur si besoin, puis toucher **OK**.

<p>
  <img src="docs/verrouillage.png" width="300" alt="Page de widgets de l'écran de verrouillage : Danton-Rauseo, trois destinations de tram en temps réel">
</p>

Android ne permet pas de poser un widget sur la page principale de l'écran de verrouillage, à côté
de l'horloge : il occupe la page voisine. Pour voir les passages sans aucun geste, activer le
**suivi en direct**, qui les affiche dans une notification.

Pour l'écran d'accueil, le bouton **Ajouter à l'écran d'accueil** des réglages suffit.

## Personnaliser

<p>
  <img src="docs/app_accueil.png" width="250" alt="Accueil : passages détaillés, choix du favori, retards et suppressions">
  <img src="docs/app_recherche.png" width="250" alt="Recherche d'un arrêt et lignes qui le desservent">
  <img src="docs/app_favori.png" width="250" alt="Favori : nom, lignes et destinations affichées">
</p>

| Réglage | Où |
| --- | --- |
| Arrêt automatique ou imposé | accueil : **Auto**, ou l'un des favoris |
| Ajouter un arrêt | accueil ou réglages : **Ajouter un arrêt** |
| Lignes, destinations et nom d'un favori ; suppression | accueil : **Modifier ce favori**, ou réglages : toucher le favori |
| Nombre de destinations dans le widget | réglages : **Passages affichés** |
| Deuxième passage (« puis 11 min ») | réglages : **Passage suivant** |
| Thème clair, sombre ou automatique | réglages : **Thème** |

Tout est enregistré sur le téléphone et conservé après une mise à jour ou un redémarrage. Une ligne
ou une destination que le réseau ajoute à un arrêt apparaît d'elle-même, sauf si des lignes précises
ont été choisies pour ce favori.

## Lire le widget

| Affichage | Signification |
| --- | --- |
| **4 min** en couleur, avec les ondes | temps réel : heure annoncée par l'exploitant pour ce véhicule |
| **5 min** neutre, « théorique » | heure de la grille, non confirmée pour ce véhicule |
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
| Position exacte | départager des favoris voisins | non |
| Position en permanence | changer d'arrêt tout seul, écran verrouillé et sans suivi en direct | non |
| Notifications | afficher la notification du suivi en direct | non |
| Service de premier plan | bouton « Actualiser » du widget et suivi en direct | accordée d'office |
| Démarrage du téléphone | relancer le suivi en direct s'il était activé | accordée d'office |

Sans la position en permanence, Android refuse la position à une application en arrière-plan. Le
widget garde alors le dernier arrêt jusqu'à un appui sur **Actualiser**, qui la rend de nouveau
accessible. Le suivi en direct y a accès aussi, sauf juste après un redémarrage du téléphone.

## Vie privée

- La position sert uniquement à comparer les distances aux favoris, sur le téléphone. Elle n'est ni
  enregistrée ni transmise.
- L'application ne contacte que deux adresses, celles des horaires, sans identifiant ni cookie. Elle
  télécharge toujours le réseau entier : rien n'indique quels arrêts sont suivis.
- Les favoris restent sur le téléphone, hors de la sauvegarde Google.
- Sur l'écran de verrouillage, le widget est lisible par toute personne qui tient le téléphone, nom
  du favori compris.
- Aucun outil de mesure d'audience ni bibliothèque publicitaire.

## Données

| Donnée | Source | Mise à jour |
| --- | --- | --- |
| Lignes, arrêts et horaires (GTFS) | `api.grandest2.cityway.fr` | vérifiés chaque jour en Wi‑Fi ; plus tôt si la grille expire ou si le temps réel cite des courses inconnues |
| Temps réel (GTFS‑RT) | `proxy.transport.data.gouv.fr` | voir la fréquence d'actualisation |

Les deux sont publiées par la Communauté urbaine du Grand Reims, sous licence ouverte Etalab :
[Offre de transport du réseau Grand Reims Mobilités](https://transport.data.gouv.fr/datasets/offre-de-transport-du-reseau-grand-reims-mobilites-communaute-urbaine-du-grand-reims).
Application personnelle, sans lien avec l'exploitant.

Les derniers horaires valides sont gardés sur le téléphone (environ 7 Mo) : sans réseau, le widget
continue avec la grille théorique. Un arrêt renommé ou déplacé dans les données est suivi
automatiquement.

## Compiler

Il faut un JDK 21 et le SDK Android 37.2.

```bash
./gradlew :app:assembleRelease
```

L'APK se trouve ensuite dans `app/build/outputs/apk/release/`.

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

## Tests

```bash
./gradlew :app:testDebugUnitTest
```

Les tests s'exécutent sans téléphone. Ils couvrent la lecture des données, la fusion du temps réel et
de la grille (retards, suppressions, arrêts omis, flux interrompu, passage à minuit, changement
d'heure), le choix de l'arrêt, les pannes de réseau, la localisation refusée ou désactivée, les
préférences, le widget et les écrans dans de nombreuses tailles et avec de grands caractères, et la
notification.

`RealDataTest` compare l'application à un calcul indépendant sur un
[extrait de données réelles](app/src/test/resources/donnees_reelles/LISEZMOI.md). Les aperçus du
widget et des écrans sont enregistrés dans `app/build/apercus/`.

L'APK a aussi été essayé sur un téléphone Android 17 émulé, avec les données réelles : installation,
mise à jour et redémarrage sans perte des réglages, widget sur l'écran d'accueil et sur l'écran de
verrouillage, actualisation automatique, bouton **Actualiser** sans déverrouiller, suivi en direct et
son arrêt. L'émulateur désactive d'origine la page de widgets de l'écran de verrouillage : elle a été
activée pour l'essai. Rien n'a encore été vérifié sur un vrai Pixel.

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
- **Vérification des développeurs** : Google prévoit d'exiger à partir de 2027 que les applications
  installées hors Play Store proviennent d'un développeur vérifié. Une procédure est prévue pour
  s'en passer sur son propre téléphone ; ses modalités peuvent encore changer.
