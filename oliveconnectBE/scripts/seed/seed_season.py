#!/usr/bin/env python3
"""
Données de test pour la page « Statistiques et analyses » (séparé du code applicatif).

Génère une campagne oléicole complète (1er sept. -> 31 janv.) et, pour les variations, la campagne précédente
(volume réduit) : tournées (tours, tours_all, tours_by_team_leader) et réceptions au pressoir
(receipts_by_mill_day, receipts_by_tour). Les vergers, pressoirs, chefs d'équipe et responsables pressoir
utilisés sont ceux DÉJÀ présents en base (lus en lecture seule) : aucune entité de référence n'est inventée.

Par défaut, le script n'écrit RIEN en base : il produit deux fichiers à relire avant usage :
  seed_season.cql          les INSERT
  seed_season_cleanup.cql  les DELETE correspondants (suppression exacte des lignes générées)

Usage :
  python seed_season.py                 # génère les fichiers
  python seed_season.py --apply         # génère puis exécute seed_season.cql dans le conteneur
  python seed_season.py --season-start 2026-09-01 --today 2026-11-30 --seed 42

Prérequis : conteneur Docker « cassandra » (cqlsh disponible), keyspace « oliveconnect ».
"""
import argparse
import json
import random
import subprocess
import uuid
from datetime import date, datetime, time, timedelta, timezone
from pathlib import Path

KEYSPACE = "oliveconnect"
CONTAINER = "cassandra"
MARKER = "[seed-saison]"
HERE = Path(__file__).resolve().parent

# Répartition réaliste de l'activité sur la campagne (pic novembre / décembre).
MONTH_ACTIVITY = {9: 0.25, 10: 0.7, 11: 1.0, 12: 0.95, 1: 0.45}
QUALITY_WEIGHTS = [("EXCELLENT", 0.34), ("GOOD", 0.41), ("AVERAGE", 0.18), ("POOR", 0.07)]
ACIDITY = {"EXCELLENT": (0.2, 0.6), "GOOD": (0.5, 0.9), "AVERAGE": (0.9, 1.6), "POOR": (1.6, 3.2)}
RECEIPT_STATUS_WEIGHTS = [("VALIDATED", 0.58), ("CLOSED", 0.27), ("RECEIVED", 0.10), ("REFUSED", 0.05)]
MAX_MILL_DAILY_KG = 50_000  # exclut les pressoirs de test à capacité aberrante


def cql_select_json(query: str) -> list[dict]:
    out = subprocess.run(["docker", "exec", CONTAINER, "cqlsh", "-e", query],
                         check=True, capture_output=True, text=True).stdout
    return [json.loads(line.strip()) for line in out.splitlines() if line.strip().startswith("{")]


def q(value) -> str:
    """Littéral CQL."""
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, (int, float)):
        return repr(round(value, 2)) if isinstance(value, float) else str(value)
    if isinstance(value, uuid.UUID):
        return str(value)
    if isinstance(value, datetime):
        return "'" + value.astimezone(timezone.utc).strftime("%Y-%m-%d %H:%M:%S+0000") + "'"
    if isinstance(value, date):
        return f"'{value.isoformat()}'"
    return "'" + str(value).replace("'", "''") + "'"


def weighted(rng: random.Random, pairs):
    return rng.choices([p[0] for p in pairs], weights=[p[1] for p in pairs])[0]


def tunis(day: date, hour: int) -> datetime:
    # Africa/Tunis = UTC+1 toute l'année.
    return datetime.combine(day, time(hour, 0), tzinfo=timezone(timedelta(hours=1)))


def season_days(start: date):
    end = date(start.year + 1, 1, 31)
    day = start
    while day <= end:
        yield day
        day += timedelta(days=1)


def generate(args):
    rng = random.Random(args.seed)
    today = args.today
    orchards = [o for o in cql_select_json(
        f"SELECT JSON farmer_id, id, name, farmer_name, latitude, longitude FROM {KEYSPACE}.orchards;")]
    mills = [m for m in cql_select_json(f"SELECT JSON id, name, daily_capacity_kg, active FROM {KEYSPACE}.mills;")
             if m["active"] and 0 < (m["daily_capacity_kg"] or 0) <= MAX_MILL_DAILY_KG]
    users = cql_select_json(f"SELECT JSON id, full_name, role FROM {KEYSPACE}.users;")
    leaders = [u for u in users if u["role"] == "TEAM_LEADER"]
    mill_managers = [u for u in users if u["role"] == "MILL_MANAGER"]
    if not orchards or not mills:
        raise SystemExit("Il faut au moins un verger et un pressoir actif en base pour générer les données.")
    # Le plus petit pressoir reçoit une part plus forte : utilisation contrastée entre pressoirs.
    mills.sort(key=lambda m: m["daily_capacity_kg"])
    mill_weights = [3] + [1] * (len(mills) - 1)

    inserts, deletes = [], []
    seasons = [(args.season_start, 1.0)]
    if not args.no_previous:
        seasons.append((args.season_start.replace(year=args.season_start.year - 1), 0.8))

    for start, volume in seasons:
        for day in season_days(start):
            expected = 2.2 * MONTH_ACTIVITY[day.month] * volume
            n_tours = sum(1 for _ in range(4) if rng.random() < expected / 4)
            for _ in range(n_tours):
                add_tour(rng, day, today, orchards, mills, mill_weights, leaders, mill_managers, inserts, deletes)

    header = f"-- Généré par seed_season.py le {datetime.now():%Y-%m-%d %H:%M} — marqueur {MARKER}\n"
    (HERE / "seed_season.cql").write_text(header + "\n".join(inserts) + "\n", encoding="utf-8")
    (HERE / "seed_season_cleanup.cql").write_text(header + "\n".join(deletes) + "\n", encoding="utf-8")
    tours = sum(1 for s in inserts if s.startswith(f"INSERT INTO {KEYSPACE}.tours ("))
    receipts = sum(1 for s in inserts if s.startswith(f"INSERT INTO {KEYSPACE}.receipts_by_mill_day"))
    print(f"{tours} tournées et {receipts} réceptions générées -> {HERE / 'seed_season.cql'}")
    print(f"Nettoyage : {HERE / 'seed_season_cleanup.cql'}")


def add_tour(rng, day, today, orchards, mills, mill_weights, leaders, mill_managers, inserts, deletes):
    tour_id = uuid.uuid4()
    scheduled = tunis(day, rng.choice([6, 7, 8]))
    if day < today - timedelta(days=1):
        status = "PLANNED" if rng.random() < 0.03 else "COMPLETED"  # quelques collectes en retard
    elif day <= today:
        status = "IN_PROGRESS"
    else:
        status = "PLANNED"
    mill = rng.choices(mills, weights=mill_weights)[0]
    leader = rng.choice(leaders) if leaders else None

    stops, total = [], 0.0
    for order, orchard in enumerate(rng.sample(orchards, k=min(len(orchards), rng.randint(1, 3))), start=1):
        estimated = float(rng.randrange(800, 4200, 50))
        harvested = round(estimated * rng.uniform(0.82, 1.1)) if status == "COMPLETED" else None
        total += harvested or 0
        stops.append("{" + ", ".join([
            f"request_id: {uuid.uuid4()}", f"orchard_id: {orchard['id']}",
            f"orchard_name: {q(orchard['name'])}", f"farmer_name: {q(orchard['farmer_name'])}",
            f"latitude: {q(orchard['latitude'])}", f"longitude: {q(orchard['longitude'])}",
            f"estimated_quantity: {estimated}", f"harvested_quantity: {q(harvested)}",
            f"status: {q('COMPLETED' if status == 'COMPLETED' else 'SCHEDULED')}", f"stop_order: {order}",
        ]) + "}")

    created = scheduled - timedelta(days=rng.randint(2, 6))
    updated = scheduled + timedelta(hours=9) if status == "COMPLETED" else created
    common = {
        "status": status, "team_leader_id": leader and uuid.UUID(leader["id"]),
        "team_leader_name": leader and leader["full_name"], "pressoir_id": uuid.UUID(mill["id"]),
        "pressoir_name": mill["name"], "harvested_quantity_kg": int(total) if status == "COMPLETED" else None,
        "notes": MARKER, "created_at": created, "updated_at": updated,
    }
    cols = ", ".join(common) + ", stops"
    vals = ", ".join(q(v) for v in common.values()) + ", [" + ", ".join(stops) + "]"
    inserts.append(f"INSERT INTO {KEYSPACE}.tours (id, scheduled_date, {cols}) VALUES ({tour_id}, {q(scheduled)}, {vals});")
    inserts.append(f"INSERT INTO {KEYSPACE}.tours_all (scope, scheduled_date, tour_id, {cols}) "
                   f"VALUES ('ALL', {q(scheduled)}, {tour_id}, {vals});")
    deletes.append(f"DELETE FROM {KEYSPACE}.tours WHERE id = {tour_id};")
    deletes.append(f"DELETE FROM {KEYSPACE}.tours_all WHERE scope = 'ALL' AND scheduled_date = {q(scheduled)} "
                   f"AND tour_id = {tour_id};")
    if leader:
        inserts.append(f"INSERT INTO {KEYSPACE}.tours_by_team_leader (team_leader_id, scheduled_date, tour_id, {cols}) "
                       f"VALUES ({leader['id']}, {q(scheduled)}, {tour_id}, {vals});")
        deletes.append(f"DELETE FROM {KEYSPACE}.tours_by_team_leader WHERE team_leader_id = {leader['id']} "
                       f"AND scheduled_date = {q(scheduled)} AND tour_id = {tour_id};")

    if status != "COMPLETED" or total <= 0:
        return
    # Réceptions : le chargement est livré au pressoir en 1 à 2 bennes, le jour même ou le lendemain.
    lots = 1 if total < 3000 else 2
    remaining = total
    for lot in range(lots):
        weight = remaining if lot == lots - 1 else round(total * rng.uniform(0.4, 0.6))
        remaining -= weight
        receipt_id = uuid.uuid4()
        receipt_day = day + timedelta(days=rng.choice([0, 0, 1]))
        received_at = tunis(receipt_day, rng.randint(13, 19)) + timedelta(minutes=rng.randint(0, 59))
        quality = weighted(rng, QUALITY_WEIGHTS)
        receipt_status = weighted(rng, RECEIPT_STATUS_WEIGHTS)
        manager = rng.choice(mill_managers) if mill_managers else None
        values = {
            "tour_id": tour_id, "benne_reference": f"BN-{rng.randint(100, 999)}", "weight_kg": float(weight),
            "quality": quality, "acidity_percent": round(rng.uniform(*ACIDITY[quality]), 2), "notes": MARKER,
            "received_by": manager and uuid.UUID(manager["id"]), "status": receipt_status,
            "status_reason": "Olives trop endommagées" if receipt_status == "REFUSED" else None,
            "updated_at": received_at,
        }
        cols = ", ".join(values)
        vals = ", ".join(q(v) for v in values.values())
        inserts.append(f"INSERT INTO {KEYSPACE}.receipts_by_mill_day (mill_id, receipt_day, received_at, receipt_id, {cols}) "
                       f"VALUES ({mill['id']}, {q(receipt_day)}, {q(received_at)}, {receipt_id}, {vals});")
        by_tour = {k: v for k, v in values.items() if k != "tour_id"}
        inserts.append(f"INSERT INTO {KEYSPACE}.receipts_by_tour (tour_id, received_at, receipt_id, mill_id, "
                       f"{', '.join(by_tour)}) VALUES ({tour_id}, {q(received_at)}, {receipt_id}, {mill['id']}, "
                       f"{', '.join(q(v) for v in by_tour.values())});")
        deletes.append(f"DELETE FROM {KEYSPACE}.receipts_by_mill_day WHERE mill_id = {mill['id']} AND receipt_day = "
                       f"{q(receipt_day)} AND received_at = {q(received_at)} AND receipt_id = {receipt_id};")
        deletes.append(f"DELETE FROM {KEYSPACE}.receipts_by_tour WHERE tour_id = {tour_id} AND received_at = "
                       f"{q(received_at)} AND receipt_id = {receipt_id};")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--season-start", type=date.fromisoformat, default=date(2026, 9, 1))
    parser.add_argument("--today", type=date.fromisoformat, default=date.today(),
                        help="date de référence des statuts (terminée / en cours / planifiée)")
    parser.add_argument("--seed", type=int, default=2026)
    parser.add_argument("--no-previous", action="store_true", help="ne pas générer la campagne précédente")
    parser.add_argument("--apply", action="store_true", help="exécuter seed_season.cql dans le conteneur")
    args = parser.parse_args()
    generate(args)
    if args.apply:
        with open(HERE / "seed_season.cql", encoding="utf-8") as cql:
            subprocess.run(["docker", "exec", "-i", CONTAINER, "cqlsh"], stdin=cql, check=True)
        print("Données insérées.")


if __name__ == "__main__":
    main()
