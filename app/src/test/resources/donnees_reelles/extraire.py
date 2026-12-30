#!/usr/bin/env python3
"""Fabrique l'extrait de données réelles utilisé par RealDataTest, et le résultat attendu.

    python3 extraire.py horaires.zip flux.pb

Les deux fichiers sont ceux que publie Grand Reims Mobilités (adresses dans LISEZMOI.md). Le résultat
attendu est calculé ici sans une ligne de code de l'application : c'est ce qui donne sa valeur au test.
"""
import csv
import datetime
import io
import os
import sys
import zipfile
import zoneinfo

PARIS = zoneinfo.ZoneInfo("Europe/Paris")
JOURS = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]

# Danton-Rauseo, Gare de Champagne-Ardenne TGV, C.C. Cernay (départ de lignes omis par le flux),
# Géruzez (arrêt jamais décrit), Romains, Nelmonts (véhicules non suivis).
ARRETS = ["208401", "151784", "103119", "103175", "103258", "103466"]
AVANCE = 20          # l'application interroge le flux quelques secondes après sa production
FENETRE = 3 * 3600   # courses conservées : celles qui passent dans les trois heures


def champs(octets):
    """Champs d'un message Protocol Buffers : (numéro, valeur, octets d'origine)."""
    def entier(i):
        valeur = decalage = 0
        while True:
            valeur |= (octets[i] & 127) << decalage
            decalage += 7
            i += 1
            if octets[i - 1] < 128:
                return valeur, i
    i = 0
    while i < len(octets):
        debut = i
        cle, i = entier(i)
        if cle & 7 == 0:
            valeur, i = entier(i)
        else:
            assert cle & 7 == 2, "type inattendu"
            taille, i = entier(i)
            valeur, i = octets[i:i + taille], i + taille
        yield cle >> 3, valeur, octets[debut:i]


def lire_flux(octets):
    """Horodatage, puis pour chaque course : ses arrêts décrits {rang: (heure, écart)} et ses octets."""
    horodatage, entete, courses = 0, b"", {}
    for numero, valeur, brut in champs(octets):
        if numero == 1:
            horodatage, entete = {n: v for n, v, _ in champs(valeur)}[3], brut
        elif numero == 2:
            mise_a_jour = {n: v for n, v, _ in champs(valeur)}[3]
            course, arrets = "", {}
            for n, v, _ in champs(mise_a_jour):
                if n == 1:
                    course = {n: v for n, v, _ in champs(v)}[1].decode()
                elif n == 2:
                    arret = {n: v for n, v, _ in champs(v)}
                    heure = {n: v for n, v, _ in champs(arret.get(3) or arret[2])}
                    ecart = heure.get(1)
                    if ecart is not None and ecart >> 63:
                        ecart -= 1 << 64
                    arrets[arret[1]] = (heure[2], ecart)
            courses[course] = (arrets, brut)
    return horodatage, entete, courses


def secondes(heure):
    h, m, s = heure.split(":")
    return int(h) * 3600 + int(m) * 60 + int(s)


def main(horaires, flux):
    sortie = os.path.dirname(os.path.abspath(__file__))
    archive = zipfile.ZipFile(horaires)
    textes = {n: archive.read(n + ".txt").decode("utf-8") for n in (
        "agency", "routes", "stops", "calendar", "calendar_dates", "trips", "stop_times")}

    def lire(nom):
        return csv.DictReader(io.StringIO(textes[nom].lstrip("\ufeff"), newline=""))

    horodatage, entete, temps_reel = lire_flux(open(flux, "rb").read())
    maintenant = horodatage + AVANCE
    aujourdhui = datetime.datetime.fromtimestamp(maintenant, PARIS).date()
    dates = [aujourdhui + datetime.timedelta(d) for d in (-1, 0, 1)]

    def actifs(date):
        jour = date.strftime("%Y%m%d")
        services = {r["service_id"] for r in lire("calendar")
                    if r["start_date"] <= jour <= r["end_date"] and r[JOURS[date.weekday()]] == "1"}
        for r in lire("calendar_dates"):
            if r["date"] == jour:
                (services.add if r["exception_type"] == "1" else services.discard)(r["service_id"])
        return services

    # Minuit de service : midi moins douze heures, pour les jours de changement d'heure.
    minuits = {d: int(datetime.datetime(d.year, d.month, d.day, 12, tzinfo=PARIS).timestamp()) - 43200 for d in dates}
    services = {d: actifs(d) for d in dates}
    service_de = {r["trip_id"]: r["service_id"] for r in lire("trips")}
    arret_du_quai = {r["stop_id"]: r["parent_station"] or r["stop_id"] for r in lire("stops")}

    passages, terminus = [], {}
    for r in lire("stop_times"):
        course, rang = r["trip_id"], int(r["stop_sequence"])
        terminus[course] = max(rang, terminus.get(course, 0))
        if arret_du_quai[r["stop_id"]] in ARRETS and r["pickup_type"] != "1":
            passages.append((arret_du_quai[r["stop_id"]], course, rang, secondes(r["departure_time"])))
    passages = [p for p in passages if p[2] != terminus[p[1]]]

    # Courses conservées dans l'extrait.
    gardees = {course for _, course, _, depart in passages for d in dates
               if service_de[course] in services[d]
               and maintenant - 3600 <= minuits[d] + depart <= maintenant + FENETRE}

    attendu = []
    for arret, course, rang, depart in passages:
        if course not in gardees:
            continue
        for d in dates:
            prevu = minuits[d] + depart
            if service_de[course] not in services[d] or not maintenant - 5400 <= prevu <= maintenant + 86400:
                continue
            heure, origine = prevu, "SCHEDULED"
            arrets = temps_reel[course][0] if course in temps_reel and abs(prevu - horodatage) <= 21600 else {}
            if rang in arrets:
                annonce, ecart = arrets[rang]
                if ecart is not None or annonce != prevu:       # sinon, simple copie de la grille
                    heure, origine = annonce, "REALTIME"
            elif arrets and prevu <= maintenant + 3600:          # arrêt omis : retard du plus proche décrit
                proche = max((r for r in arrets if r < rang), default=min(arrets))
                heure = prevu + (arrets[proche][1] or 0)
            if heure >= maintenant - (30 if origine == "REALTIME" else 0):
                attendu.append((arret, heure, course, prevu, origine))

    with open(os.path.join(sortie, "attendu.tsv"), "w", encoding="utf-8") as f:
        f.write(f"# calculé pour {maintenant}\n")
        f.writelines("\t".join(map(str, ligne)) + "\n" for ligne in sorted(attendu))
    with open(os.path.join(sortie, "flux.pb"), "wb") as f:
        f.write(entete + b"".join(brut for course, (_, brut) in temps_reel.items() if course in gardees))

    def garder(nom, condition):
        """Conserve les lignes d'origine telles quelles : BOM, guillemets et fins de ligne compris."""
        lignes = textes[nom].splitlines(keepends=True)
        titres = next(csv.reader([lignes[0].lstrip("\ufeff")]))
        return lignes[0] + "".join(
            ligne for ligne in lignes[1:]
            if ligne.strip() and condition(dict(zip(titres, next(csv.reader([ligne]))))))

    grille = garder("stop_times", lambda r: r["trip_id"] in gardees)
    quais = {r["stop_id"] for r in csv.DictReader(io.StringIO(grille.lstrip("\ufeff"), newline=""))}
    quais |= {arret_du_quai[q] for q in quais}
    lignes = {r["route_id"] for r in lire("trips") if r["trip_id"] in gardees}
    utiles = {service_de[c] for c in gardees}
    extrait = {
        "agency": textes["agency"],
        "routes": garder("routes", lambda r: r["route_id"] in lignes),
        "stops": garder("stops", lambda r: r["stop_id"] in quais),
        "calendar": garder("calendar", lambda r: r["service_id"] in utiles),
        "calendar_dates": garder("calendar_dates", lambda r: r["service_id"] in utiles),
        "trips": garder("trips", lambda r: r["trip_id"] in gardees),
        "stop_times": grille,
    }
    with zipfile.ZipFile(os.path.join(sortie, "gtfs.zip"), "w") as z:
        for nom, contenu in extrait.items():
            fichier = zipfile.ZipInfo(nom + ".txt", (2026, 12, 30, 0, 0, 0))
            fichier.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(fichier, contenu.encode("utf-8"), compresslevel=9)
    print(f"{len(gardees)} courses, {len(lignes)} lignes, {len(attendu)} passages attendus")


if __name__ == "__main__":
    main(*sys.argv[1:])
