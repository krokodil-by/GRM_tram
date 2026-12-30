# Extrait de données réelles

Quelques heures de service du réseau Grand Reims Mobilités, le 30 décembre 2026 vers 12 h 18 :

- `gtfs.zip` : horaires théoriques (GTFS), limités aux courses qui passent à six arrêts, lignes d'origine
  inchangées ;
- `flux.pb` : passages en temps réel (GTFS-RT) des mêmes courses ;
- `attendu.tsv` : passages attendus à ces arrêts — arrêt, heure, course, heure de la grille, origine —
  calculés par `extraire.py` sans aucun code de l'application.

Source : Communauté urbaine du Grand Reims, « Offre de transport du réseau Grand Reims Mobilités »,
<https://transport.data.gouv.fr/datasets/offre-de-transport-du-reseau-grand-reims-mobilites-communaute-urbaine-du-grand-reims>,
sous licence ouverte Etalab.

Pour le refaire à partir de données récentes :

```bash
curl -o horaires.zip "https://api.grandest2.cityway.fr/exs/GTFS?Key=OPENDATA&OperatorCode=REI"
curl -o flux.pb https://proxy.transport.data.gouv.fr/resource/fluo-citura-reims-gtfs-rt
python3 extraire.py horaires.zip flux.pb
```
