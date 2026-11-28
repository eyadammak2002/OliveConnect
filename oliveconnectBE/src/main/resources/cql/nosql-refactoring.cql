-- OliveConnect — modèle Cassandra orienté requêtes (référence).
-- Appliqué automatiquement au démarrage par oliveconnectBE.config.CassandraModelMigration
-- (+ spring.cassandra.schema-action=create_if_not_exists pour les nouvelles tables).

-- 1. Types imbriqués (UDT)
CREATE TYPE IF NOT EXISTS tour_stop (
    request_id uuid, orchard_id uuid, orchard_name text, farmer_name text,
    latitude double, longitude double, estimated_quantity double, harvested_quantity double,
    status text, stop_order int);
CREATE TYPE IF NOT EXISTS resource_snapshot (resource_id uuid, name_or_matricule text, category text);
CREATE TYPE IF NOT EXISTS alert_summary (
    diagnosis_id uuid, alert_type text, description text, created_at timestamp, status text);

-- 2. Tournées : étapes et ressources imbriquées (remplace harvest_request_tour_links)
ALTER TABLE tours ADD team_leader_name text;
ALTER TABLE tours ADD stops list<frozen<tour_stop>>;
ALTER TABLE tours ADD assigned_resources list<frozen<resource_snapshot>>;
ALTER TABLE tours_all ADD team_leader_name text;
ALTER TABLE tours_all ADD stops list<frozen<tour_stop>>;
ALTER TABLE tours_all ADD assigned_resources list<frozen<resource_snapshot>>;
ALTER TABLE tours_by_team_leader ADD team_leader_name text;
ALTER TABLE tours_by_team_leader ADD stops list<frozen<tour_stop>>;
ALTER TABLE tours_by_team_leader ADD assigned_resources list<frozen<resource_snapshot>>;

-- 2b. Pressoir de destination des tournées (PRESSOIR = catégorie de la table resources)
ALTER TABLE tours ADD pressoir_id uuid;
ALTER TABLE tours ADD pressoir_name text;
ALTER TABLE tours_all ADD pressoir_id uuid;
ALTER TABLE tours_all ADD pressoir_name text;
ALTER TABLE tours_by_team_leader ADD pressoir_id uuid;
ALTER TABLE tours_by_team_leader ADD pressoir_name text;

-- 3. Fusion 1-1 registration_requests + registration_request_details
ALTER TABLE registration_requests ADD first_name text;
ALTER TABLE registration_requests ADD last_name text;
ALTER TABLE registration_requests ADD phone text;
ALTER TABLE registration_requests ADD agricultural_status text;
ALTER TABLE registration_requests ADD farm_name text;
ALTER TABLE registration_requests ADD governorate text;
ALTER TABLE registration_requests ADD delegation text;
ALTER TABLE registration_requests ADD farm_address text;
ALTER TABLE registration_requests ADD total_area_hectares decimal;
ALTER TABLE registration_requests ADD orchard_count int;
ALTER TABLE registration_requests ADD olive_varieties text;
ALTER TABLE registration_requests ADD olive_tree_count int;
ALTER TABLE registration_requests ADD supporting_document_key text;

-- 4. Table polymorphe des ressources logistiques (remplace bennes, tractors, workers, equipment)
CREATE TABLE IF NOT EXISTS resources (
    category text,
    id uuid,
    name_or_matricule text,
    status text,
    attributes map<text, text>,
    created_at timestamp,
    PRIMARY KEY ((category), id));
CREATE INDEX IF NOT EXISTS ON resources (status);

-- 5. Références étendues et motif Subset
ALTER TABLE orchards ADD farmer_name text;
ALTER TABLE orchards ADD olive_variety_name text;
ALTER TABLE orchards ADD recent_alerts list<frozen<alert_summary>>;
ALTER TABLE harvest_requests ADD farmer_name text;
ALTER TABLE harvest_requests ADD orchard_name text;
ALTER TABLE harvest_requests ADD olive_variety_name text;
ALTER TABLE harvest_requests ADD latitude double;
ALTER TABLE harvest_requests ADD longitude double;
ALTER TABLE harvest_requests_queue ADD farmer_name text;
ALTER TABLE harvest_requests_queue ADD orchard_name text;
ALTER TABLE harvest_requests_queue ADD olive_variety_name text;
ALTER TABLE harvest_requests_queue ADD latitude double;
ALTER TABLE harvest_requests_queue ADD longitude double;

-- 6. Notifications : TTL par défaut (app.notifications.ttl, 90 jours par défaut)
ALTER TABLE notifications WITH default_time_to_live = 7776000;

-- 7. Nettoyage OPTIONNEL, à exécuter manuellement une fois la migration vérifiée :
-- DROP TABLE IF EXISTS harvest_request_tour_links;
-- DROP TABLE IF EXISTS registration_request_details;
-- DROP TABLE IF EXISTS bennes;
-- DROP TABLE IF EXISTS tractors;
-- DROP TABLE IF EXISTS workers;
-- DROP TABLE IF EXISTS equipment;
-- ALTER TABLE tours DROP harvest_request_ids;  -- idem tractor_id, benne_ids, worker_ids
