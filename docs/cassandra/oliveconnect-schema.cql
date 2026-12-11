-- ============================================================================
-- OliveConnect : schéma Cassandra (extrait d'Astra DB avec DESCRIBE KEYSPACE)
--
-- Utilisation locale (Cassandra 5 requis : index StorageAttachedIndex) :
--   docker run -d --name cassandra -p 9042:9042 cassandra:5
--   (attendre ~1 min le démarrage)
--   docker exec -i cassandra cqlsh < docs/cassandra/oliveconnect-schema.cql
--
-- Différences avec Astra :
--   * réplication SimpleStrategy / RF 1 (Astra : NetworkTopologyStrategy us-east-2 x3) ;
--   * options de table par défaut (compaction, compression, caching...) non reprises.
-- ============================================================================

CREATE KEYSPACE IF NOT EXISTS oliveconnect
  WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1}
  AND durable_writes = true;

USE oliveconnect;

-- ----------------------------------------------------------------------------
-- Types utilisateur
-- ----------------------------------------------------------------------------

CREATE TYPE IF NOT EXISTS alert_summary (
    diagnosis_id uuid,
    alert_type text,
    description text,
    created_at timestamp,
    status text
);

CREATE TYPE IF NOT EXISTS resource_snapshot (
    resource_id uuid,
    name_or_matricule text,
    category text
);

CREATE TYPE IF NOT EXISTS tour_stop (
    request_id uuid,
    orchard_id uuid,
    orchard_name text,
    farmer_name text,
    latitude double,
    longitude double,
    estimated_quantity double,
    harvested_quantity double,
    status text,
    stop_order int
);

-- ----------------------------------------------------------------------------
-- Utilisateurs, inscriptions
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS users (
    id uuid PRIMARY KEY,
    created_at timestamp,
    email text,
    enabled boolean,
    full_name text,
    password_hash text,
    preferred_language text,
    role text
);

CREATE TABLE IF NOT EXISTS users_by_email (
    email text PRIMARY KEY,
    user_id uuid
);

CREATE TABLE IF NOT EXISTS invitation_tokens (
    token_hash text PRIMARY KEY,
    expires_at timestamp,
    used boolean,
    user_id uuid
);

CREATE TABLE IF NOT EXISTS registration_requests (
    email text PRIMARY KEY,
    agricultural_status text,
    "delegation" text,
    farm_address text,
    farm_name text,
    first_name text,
    full_name text,
    governorate text,
    last_name text,
    olive_tree_count int,
    olive_varieties text,
    orchard_count int,
    phone text,
    requested_at timestamp,
    status text,
    supporting_document_key text,
    total_area_hectares decimal
);

CREATE TABLE IF NOT EXISTS registration_request_details (
    email text PRIMARY KEY,
    agricultural_status text,
    "delegation" text,
    farm_address text,
    farm_name text,
    first_name text,
    governorate text,
    last_name text,
    olive_tree_count int,
    olive_varieties text,
    orchard_count int,
    phone text,
    supporting_document_key text,
    total_area_hectares decimal
);

CREATE TABLE IF NOT EXISTS farmers (
    user_id uuid PRIMARY KEY,
    agricultural_status text,
    "delegation" text,
    farm_address text,
    farm_name text,
    first_name text,
    governorate text,
    last_name text,
    olive_tree_count int,
    olive_varieties text,
    orchard_count int,
    phone text,
    total_area_hectares decimal,
    updated_at timestamp
);

-- ----------------------------------------------------------------------------
-- Vergers, variétés, diagnostics, météo
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS orchards (
    farmer_id uuid,
    id uuid,
    address text,
    area decimal,
    created_at timestamp,
    "delegation" text,
    farmer_name text,
    governorate text,
    latitude double,
    longitude double,
    maturity_status text,
    name text,
    olive_tree_count int,
    olive_varieties text,
    olive_variety_name text,
    orchard_status text,
    recent_alerts list<frozen<alert_summary>>,
    updated_at timestamp,
    PRIMARY KEY (farmer_id, id)
) WITH CLUSTERING ORDER BY (id ASC);

CREATE TABLE IF NOT EXISTS olive_varieties (
    id uuid PRIMARY KEY,
    created_at timestamp,
    is_active boolean,
    label text,
    updated_at timestamp
);

CREATE TABLE IF NOT EXISTS diagnoses (
    farmer_id uuid,
    id uuid,
    confidence double,
    created_at timestamp,
    detection_count int,
    disease_name text,
    image_height int,
    image_key text,
    image_type text,
    image_width int,
    orchard_id uuid,
    orchard_name text,
    predictions_json text,
    status text,
    PRIMARY KEY (farmer_id, id)
) WITH CLUSTERING ORDER BY (id DESC);

CREATE TABLE IF NOT EXISTS agricultural_recommendations (
    orchard_id uuid,
    record_id uuid,
    generatedat timestamp,
    payload text,
    PRIMARY KEY (orchard_id, record_id)
) WITH CLUSTERING ORDER BY (record_id ASC);

CREATE TABLE IF NOT EXISTS weather_alerts (
    orchard_id uuid,
    record_id uuid,
    generatedat timestamp,
    payload text,
    PRIMARY KEY (orchard_id, record_id)
) WITH CLUSTERING ORDER BY (record_id ASC);

CREATE TABLE IF NOT EXISTS weather_data (
    orchard_id uuid,
    captured_at timestamp,
    payload text,
    PRIMARY KEY (orchard_id, captured_at)
) WITH CLUSTERING ORDER BY (captured_at DESC);

-- ----------------------------------------------------------------------------
-- Demandes de récolte
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS harvest_requests (
    farmer_id uuid,
    id uuid,
    created_at timestamp,
    estimated_quantity_kg int,
    farmer_name text,
    latitude double,
    longitude double,
    notes text,
    olive_variety_name text,
    orchard_id uuid,
    orchard_name text,
    preferred_date date,
    preferred_hour int,
    rejection_reason text,
    request_type text,
    scheduled_date timestamp,
    status text,
    tour_id uuid,
    tour_status text,
    updated_at timestamp,
    urgency_reason text,
    PRIMARY KEY (farmer_id, id)
) WITH CLUSTERING ORDER BY (id DESC);

CREATE TABLE IF NOT EXISTS harvest_requests_queue (
    scope text,
    created_at timestamp,
    request_id uuid,
    estimated_quantity_kg int,
    farmer_id uuid,
    farmer_name text,
    latitude double,
    longitude double,
    notes text,
    olive_variety_name text,
    orchard_id uuid,
    orchard_name text,
    preferred_date date,
    preferred_hour int,
    rejection_reason text,
    request_type text,
    scheduled_date timestamp,
    status text,
    tour_id uuid,
    tour_status text,
    updated_at timestamp,
    urgency_reason text,
    PRIMARY KEY (scope, created_at, request_id)
) WITH CLUSTERING ORDER BY (created_at DESC, request_id ASC);

-- Colonnes sans underscore : requestid / farmerid (conforme à l'entité).
CREATE TABLE IF NOT EXISTS harvest_request_lookup (
    requestid uuid PRIMARY KEY,
    farmerid uuid
);

CREATE TABLE IF NOT EXISTS harvest_request_tour_links (
    request_id uuid PRIMARY KEY,
    farmer_id uuid,
    tour_id uuid
);

-- ----------------------------------------------------------------------------
-- Tournées, réceptions, ressources
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS tours (
    id uuid PRIMARY KEY,
    assigned_resources list<frozen<resource_snapshot>>,
    benne_ids list<uuid>,
    created_at timestamp,
    created_by_manager_id uuid,
    harvest_request_ids list<uuid>,
    harvested_quantity_kg int,
    notes text,
    pressoir_id uuid,
    pressoir_name text,
    resources_summary text,
    scheduled_date timestamp,
    status text,
    stops list<frozen<tour_stop>>,
    team_leader_id uuid,
    team_leader_name text,
    tractor_id uuid,
    updated_at timestamp,
    worker_ids list<uuid>
);

CREATE TABLE IF NOT EXISTS tours_all (
    scope text,
    scheduled_date timestamp,
    tour_id uuid,
    assigned_resources list<frozen<resource_snapshot>>,
    benne_ids list<uuid>,
    created_at timestamp,
    created_by_manager_id uuid,
    harvest_request_ids list<uuid>,
    harvested_quantity_kg int,
    notes text,
    pressoir_id uuid,
    pressoir_name text,
    resources_summary text,
    status text,
    stops list<frozen<tour_stop>>,
    team_leader_id uuid,
    team_leader_name text,
    tractor_id uuid,
    updated_at timestamp,
    worker_ids list<uuid>,
    PRIMARY KEY (scope, scheduled_date, tour_id)
) WITH CLUSTERING ORDER BY (scheduled_date ASC, tour_id ASC);

CREATE TABLE IF NOT EXISTS tours_by_team_leader (
    team_leader_id uuid,
    scheduled_date timestamp,
    tour_id uuid,
    assigned_resources list<frozen<resource_snapshot>>,
    benne_ids list<uuid>,
    created_at timestamp,
    created_by_manager_id uuid,
    harvest_request_ids list<uuid>,
    harvested_quantity_kg int,
    notes text,
    pressoir_id uuid,
    pressoir_name text,
    resources_summary text,
    status text,
    stops list<frozen<tour_stop>>,
    team_leader_name text,
    tractor_id uuid,
    updated_at timestamp,
    worker_ids list<uuid>,
    PRIMARY KEY (team_leader_id, scheduled_date, tour_id)
) WITH CLUSTERING ORDER BY (scheduled_date ASC, tour_id ASC);

CREATE TABLE IF NOT EXISTS receipts_by_tour (
    tour_id uuid,
    received_at timestamp,
    receipt_id uuid,
    acidity_percent double,
    benne_reference text,
    mill_id uuid,
    notes text,
    quality text,
    received_by uuid,
    status text,
    status_reason text,
    updated_at timestamp,
    updated_by uuid,
    weight_kg double,
    PRIMARY KEY (tour_id, received_at, receipt_id)
) WITH CLUSTERING ORDER BY (received_at DESC, receipt_id ASC);

CREATE TABLE IF NOT EXISTS receipts_by_mill_day (
    mill_id uuid,
    receipt_day date,
    received_at timestamp,
    receipt_id uuid,
    acidity_percent double,
    benne_reference text,
    notes text,
    quality text,
    received_by uuid,
    status text,
    status_reason text,
    tour_id uuid,
    updated_at timestamp,
    updated_by uuid,
    weight_kg double,
    PRIMARY KEY ((mill_id, receipt_day), received_at, receipt_id)
) WITH CLUSTERING ORDER BY (received_at DESC, receipt_id ASC);

CREATE TABLE IF NOT EXISTS mills (
    id uuid PRIMARY KEY,
    "active" boolean,
    available_capacity_kg double,
    capacity_updated_at timestamp,
    created_at timestamp,
    daily_capacity_kg double,
    location text,
    name text
);

CREATE TABLE IF NOT EXISTS bennes (
    id uuid PRIMARY KEY,
    available boolean,
    capacity double,
    created_at timestamp,
    reference text,
    registration_number text,
    type text
);

CREATE TABLE IF NOT EXISTS tractors (
    id uuid PRIMARY KEY,
    available boolean,
    brand text,
    created_at timestamp,
    model text,
    reference text,
    registration_number text
);

CREATE TABLE IF NOT EXISTS workers (
    id uuid PRIMARY KEY,
    available boolean,
    created_at timestamp,
    full_name text,
    phone text,
    skill text
);

CREATE TABLE IF NOT EXISTS equipment (
    id uuid PRIMARY KEY,
    created_at timestamp,
    last_restocked_at timestamp,
    low_stock_threshold int,
    quantity int,
    reference text,
    type text
);

CREATE TABLE IF NOT EXISTS resources (
    category text,
    id uuid,
    attributes map<text, text>,
    created_at timestamp,
    name_or_matricule text,
    status text,
    PRIMARY KEY (category, id)
) WITH CLUSTERING ORDER BY (id ASC);

CREATE CUSTOM INDEX IF NOT EXISTS resources_status_idx
  ON resources (status) USING 'StorageAttachedIndex';

-- ----------------------------------------------------------------------------
-- Incidents, événements, notifications
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS incidents (
    scope text,
    created_at timestamp,
    id uuid,
    assignee_id uuid,
    assignee_name text,
    description text,
    farmer_id uuid,
    orchard_name text,
    priority text,
    reported_by uuid,
    reported_by_name text,
    request_id uuid,
    resolution_note text,
    status text,
    tour_date timestamp,
    tour_id uuid,
    type text,
    updated_at timestamp,
    PRIMARY KEY (scope, created_at, id)
) WITH CLUSTERING ORDER BY (created_at DESC, id ASC);

CREATE TABLE IF NOT EXISTS business_events_by_day (
    event_day date,
    created_at timestamp,
    event_id uuid,
    actor_id uuid,
    actor_name text,
    actor_role text,
    description text,
    entity_id uuid,
    entity_type text,
    event_type text,
    metadata map<text, text>,
    new_status text,
    old_status text,
    reference_id uuid,
    related_ids set<uuid>,
    title text,
    PRIMARY KEY (event_day, created_at, event_id)
) WITH CLUSTERING ORDER BY (created_at DESC, event_id ASC);

CREATE TABLE IF NOT EXISTS business_events_by_entity (
    timeline_id uuid,
    created_at timestamp,
    event_id uuid,
    actor_id uuid,
    actor_name text,
    actor_role text,
    description text,
    entity_id uuid,
    entity_type text,
    event_type text,
    metadata map<text, text>,
    new_status text,
    old_status text,
    reference_id uuid,
    related_ids set<uuid>,
    title text,
    PRIMARY KEY (timeline_id, created_at, event_id)
) WITH CLUSTERING ORDER BY (created_at DESC, event_id ASC);

-- TTL de 90 jours (7776000 s)
CREATE TABLE IF NOT EXISTS notifications (
    user_id uuid,
    created_at timestamp,
    id uuid,
    action text,
    direction text,
    entity_id uuid,
    entity_type text,
    expected_action text,
    is_read boolean,
    message text,
    new_status text,
    previous_status text,
    priority text,
    read_at timestamp,
    reason text,
    reference_id uuid,
    sender_id uuid,
    sender_name text,
    target_route text,
    title text,
    type text,
    PRIMARY KEY (user_id, created_at, id)
) WITH CLUSTERING ORDER BY (created_at DESC, id ASC)
  AND default_time_to_live = 7776000;

-- ----------------------------------------------------------------------------
-- Migrations
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS schema_migrations (
    id text PRIMARY KEY,
    applied_at timestamp
);
