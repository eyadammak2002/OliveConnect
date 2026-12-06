# 03 — La base de données (Cassandra)

## 1. Ce qu'il faut savoir d'abord

Le cahier des charges demandait **« Spring Boot + NoSQL »**. L'équipe a choisi **Apache Cassandra**, hébergée dans le cloud par **DataStax Astra DB**.

- **NoSQL** : famille de bases de données qui ne suivent pas le modèle relationnel classique (tables liées par des clés étrangères + SQL + jointures).
- **Cassandra** : base NoSQL **distribuée** (les données sont réparties sur plusieurs machines), très rapide en écriture et toujours disponible. Elle se manipule avec **CQL** (*Cassandra Query Language*), qui ressemble beaucoup au SQL.
- **Keyspace** : l'équivalent d'une « base » (ou d'un schéma) en SQL. Ici : `oliveconnect` (`spring.cassandra.keyspace-name=oliveconnect`).

> ⚠️ **Il n'y a ni JPA, ni Hibernate, ni `@Entity`, ni `@OneToMany` dans ce projet.** La consigne « Hibernate transforme les classes en tables » ne s'applique donc pas telle quelle. Son équivalent ici est **Spring Data Cassandra**, présenté en section 4, avec une comparaison JPA ↔ Cassandra.

### La connexion

La connexion à Astra passe par un « bundle » de connexion sécurisée (fichier zip contenant les certificats) chargé dans [AstraConfig.java](../../oliveconnectBE/src/main/java/oliveconnectBE/config/AstraConfig.java) :

```java
@Configuration
public class AstraConfig {
    @Bean
    public CqlSessionBuilderCustomizer astraCustomizer() throws IOException {
        var bundle = new ClassPathResource("secure-connect-connectolive.zip").getInputStream();
        return (CqlSessionBuilder builder) -> builder.withCloudSecureConnectBundle(bundle);
    }
}
```

L'identifiant est le mot littéral `token` et le mot de passe est le jeton Astra (`ASTRA_DB_TOKEN`), voir `application.properties`.

## 2. La règle d'or de Cassandra : « une table par requête »

En SQL, on **normalise** (chaque information à un seul endroit), puis on fait des **jointures** à la lecture.
En Cassandra, **il n'y a pas de jointure**, et on ne peut filtrer efficacement **que par la clé**. On fait donc l'inverse : on part des **questions** que l'application va poser et on crée **une table adaptée à chaque question**, quitte à **copier** les mêmes données à plusieurs endroits (**dénormalisation**).

> Analogie : dans une bibliothèque SQL, chaque livre est rangé une seule fois et on consulte des fiches pour le retrouver. Dans une bibliothèque Cassandra, on achète **plusieurs exemplaires** du même livre et on en met un dans le rayon « par auteur », un dans le rayon « par thème »… La recherche est instantanée, mais il faut penser à mettre à jour tous les exemplaires.

### 2.1 La clé primaire Cassandra = partition + clustering

Une clé primaire Cassandra a deux parties :

| Partie | Rôle | Analogie |
|---|---|---|
| **Clé de partition** (`PARTITIONED`) | Décide **sur quelle machine** et dans quel « tiroir » sont rangées les lignes. On doit **toujours** la donner pour lire efficacement. | Le **tiroir** d'un classeur |
| **Colonnes de clustering** (`CLUSTERED`) | Décident **l'ordre** des lignes à l'intérieur du tiroir. Permettent de lire une plage triée. | L'**ordre des fiches** dans le tiroir |

Exemple réel, [OrchardKey.java](../../oliveconnectBE/src/main/java/oliveconnectBE/entities/OrchardKey.java) :

```java
@PrimaryKeyClass
public class OrchardKey implements Serializable {
    @PrimaryKeyColumn(name = "farmer_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED)
    private UUID farmerId;     // tiroir = un agriculteur
    @PrimaryKeyColumn(name = "id", ordinal = 1, type = PrimaryKeyType.CLUSTERED, ordering = Ordering.ASCENDING)
    private UUID id;           // un verger dans ce tiroir
}
```

Résultat : « donne-moi tous les vergers de l'agriculteur X » est une lecture d'un seul tiroir, très rapide :

```java
@Query("SELECT * FROM orchards WHERE farmer_id = ?0")
List<Orchard> findByFarmerId(UUID farmerId);
```

Mais « donne-moi tous les vergers de la région de Sfax » obligerait à **ouvrir tous les tiroirs** (`findAll()` puis filtre en Java). C'est ce que fait par exemple `OrchardServiceImpl.findPublic()`, mis en **cache Redis** pour cette raison.

## 3. Les tables du projet

Le projet compte **25 classes `@Table`**. Les voici par domaine, avec leur clé.

| Table | Classe Java | Clé de partition | Clustering (ordre) | Question à laquelle elle répond |
|---|---|---|---|---|
| `users` | `User` | `id` | — | Trouver un compte par son id |
| `users_by_email` | `UserByEmail` | `email` | — | Trouver l'id d'un compte à partir de l'e-mail (connexion) |
| `invitation_tokens` | `InvitationToken` | `token_hash` | — | Vérifier un lien d'invitation |
| `registration_requests` | `RegistrationRequest` | `email` | — | Demandes d'adhésion |
| `farmers` | `Farmer` | `user_id` | — | Profil détaillé d'un agriculteur |
| `orchards` | `Orchard` | `farmer_id` | `id` ↑ | Les vergers d'un agriculteur |
| `olive_varieties` | `OliveVariety` | `id` | — | Catalogue des variétés d'olives |
| `harvest_requests` | `HarvestRequest` | `farmer_id` | `id` ↓ | Les demandes d'un agriculteur |
| `harvest_request_lookup` | `HarvestRequestLookup` | `request_id` | — | Retrouver l'agriculteur d'une demande à partir de son id |
| `harvest_requests_queue` | `HarvestRequestQueue` | `scope` (toujours `"ALL"`) | `created_at` ↓, `request_id` | La file de toutes les demandes pour le responsable de collecte |
| `tours` | `Tour` | `id` | — | Une tournée par son id |
| `tours_all` | `TourAll` | `scope` (`"ALL"`) | `scheduled_date` ↑, `tour_id` | Toutes les tournées entre deux dates (calendrier) |
| `tours_by_team_leader` | `TourByTeamLeader` | `team_leader_id` | `scheduled_date` ↑, `tour_id` | Les tournées d'un chef d'équipe |
| `resources` | `Resource` | `category` (TRACTOR, BENNE, WORKER, EQUIPMENT, PRESSOIR) | `id` | Toutes les ressources d'une catégorie |
| `mills` | `Mill` | `id` | — | Fiche d'un pressoir et sa capacité |
| `receipts_by_mill_day` | `ReceiptByMillDay` | (`mill_id`, `receipt_day`) | `received_at` ↓, `receipt_id` | Les réceptions d'un pressoir un jour donné |
| `receipts_by_tour` | `ReceiptByTour` | `tour_id` | `received_at` ↓, `receipt_id` | La réception d'une tournée |
| `incidents` | `Incident` | `scope` (`"ALL"`) | `created_at` ↓, `id` | Liste de tous les incidents, du plus récent au plus ancien |
| `notifications` | `Notification` | `user_id` | `created_at` ↓, `id` | Les notifications d'un utilisateur, les plus récentes d'abord |
| `diagnoses` | `Diagnosis` | `farmer_id` | `id` ↓ | Les diagnostics IA d'un agriculteur |
| `weather_data` | `WeatherSnapshot` | `orchard_id` | `captured_at` ↓ | Dernière météo d'un verger (`LIMIT 1`) |
| `weather_alerts` | `WeatherAlert` | `orchard_id` | `record_id` | Alertes météo d'un verger |
| `agricultural_recommendations` | `AgriculturalRecommendation` | `orchard_id` | `record_id` | Conseils agricoles d'un verger |
| `business_events_by_day` | `BusinessEventByDay` | `event_day` | `created_at` ↓, `event_id` | Le journal d'activité d'une journée |
| `business_events_by_entity` | `BusinessEventByEntity` | `timeline_id` | `created_at` ↓, `event_id` | L'historique d'un objet (une tournée, une demande…) |

(↑ = tri croissant, ↓ = tri décroissant)

### 3.1 Les techniques NoSQL utilisées (avec exemples)

| Technique | Explication | Exemple dans le projet |
|---|---|---|
| **Table d'index** | Une petite table qui permet de chercher par une autre colonne | `users_by_email` (e-mail → id), `harvest_request_lookup` (id de demande → id d'agriculteur) |
| **Projections** (même donnée, plusieurs tables) | La même tournée est écrite dans 3 tables, chacune triée différemment | `tours`, `tours_all`, `tours_by_team_leader`, toutes écrites par `TourProjectionWriter.save()` |
| **Référence étendue** | On **copie** quelques attributs stables d'un autre objet pour éviter une 2ᵉ lecture | `HarvestRequest.farmerName`, `orchardName`, `latitude`, `longitude` copiés depuis le verger |
| **UDT** (*User Defined Type*) | Un objet composé stocké **dans** une colonne (comme un objet JSON typé) | `Tour.stops : list<frozen<tour_stop>>` : les étapes d'une tournée sont dans la ligne de la tournée |
| **Table polymorphe** | Une seule table pour plusieurs types proches, avec une map d'attributs libres | `resources` : tracteurs, bennes, ouvriers, matériel et pressoirs, avec `attributes map<text,text>` (`capacityTons`, `brand`, `phone`…) |
| **Partition « scope »** | Une partition constante `"ALL"` pour pouvoir lire *toutes* les lignes triées | `tours_all`, `harvest_requests_queue`, `incidents` |
| **Partition composée** | Clé de partition sur deux colonnes | `receipts_by_mill_day` : (`mill_id`, `receipt_day`) |
| **Index secondaire** | Permet de filtrer sur une colonne non-clé (à utiliser avec prudence) | `@Indexed private String status;` dans `Resource` |
| **Écriture conditionnelle (LWT)** | Écrire seulement si une condition est vraie, de façon atomique | `UPDATE invitation_tokens SET used = true WHERE token_hash = ?0 IF used = false` : un lien d'invitation ne peut servir qu'une fois |

## 4. Comment Spring Data Cassandra transforme les classes en tables

### 4.1 Le principe (comme un ORM)

Au démarrage, Spring Data Cassandra lit les annotations de chaque classe et construit une « carte » objet ↔ table :

```mermaid
flowchart LR
    subgraph Java
      C["classe Orchard<br/>@Table orchards"]
      F1["champ key : OrchardKey<br/>@PrimaryKey"]
      F2["champ oliveTreeCount<br/>@Column olive_tree_count"]
      F3["champ recentAlerts<br/>List of @Frozen AlertSummary"]
    end
    subgraph Cassandra
      T["table orchards"]
      K["PRIMARY KEY ((farmer_id), id)"]
      COL["colonne olive_tree_count int"]
      U["colonne recent_alerts<br/>list of frozen alert_summary"]
    end
    C --> T
    F1 --> K
    F2 --> COL
    F3 --> U
```

**Comment lire ce schéma :** à gauche, la classe Java et ses champs annotés ; à droite, ce que cela devient dans Cassandra. Chaque flèche est une correspondance faite automatiquement par Spring Data.

Ensuite, quand on appelle :
- `orchardRepository.save(orchard)` → Spring génère `INSERT INTO orchards (farmer_id, id, name, ...) VALUES (...)` ;
- `orchardRepository.findById(key)` → `SELECT * FROM orchards WHERE farmer_id = ? AND id = ?` ;
- `orchardRepository.delete(orchard)` → `DELETE FROM orchards WHERE farmer_id = ? AND id = ?`.

> Attention : en Cassandra, `INSERT` et `UPDATE` sont des **« upserts »** : si la ligne existe, elle est remplacée. `save()` sert donc à la fois à créer et à modifier.

### 4.2 Qui crée les tables ?

`application.properties` contient `spring.cassandra.schema-action=none` : Spring **ne crée pas** les tables tout seul au démarrage. Le schéma est géré par :
- [CassandraModelMigration.java](../../oliveconnectBE/src/main/java/oliveconnectBE/config/CassandraModelMigration.java) (`@Order(HIGHEST_PRECEDENCE)`, s'exécute en premier) : ajoute les colonnes manquantes (`ALTER TABLE`), crée les UDT et copie les anciennes données une seule fois (suivi dans une table `schema_migrations`) ;
- [HarvestRequestSchemaInitializer.java](../../oliveconnectBE/src/main/java/oliveconnectBE/config/HarvestRequestSchemaInitializer.java) : prépare les tables des demandes de récolte ;
- le script de référence [nosql-refactoring.cql](../../oliveconnectBE/src/main/resources/cql/nosql-refactoring.cql) qui documente le modèle cible.

Ces classes implémentent `ApplicationRunner` : Spring exécute leur méthode `run()` juste après le démarrage.

### 4.3 Comparaison JPA/Hibernate ↔ Spring Data Cassandra

| Notion | JPA / Hibernate (cours JEE classique) | Spring Data Cassandra (OliveConnect) |
|---|---|---|
| Déclarer une table | `@Entity` + `@Table(name="...")` | `@Table("...")` |
| Clé primaire | `@Id` (+ `@GeneratedValue`) | `@PrimaryKey` (l'UUID est généré en Java : `UUID.randomUUID()`) |
| Clé composée | `@EmbeddedId` / `@IdClass` | `@PrimaryKeyClass` + `@PrimaryKeyColumn` |
| Colonne | `@Column(name="...")` | `@Column("...")` |
| Relation 1-N | `@OneToMany` / `@ManyToOne` + jointure SQL | UUID en colonne + lecture séparée, ou **UDT** imbriqué |
| Objet embarqué | `@Embeddable` / `@Embedded` | `@UserDefinedType` + `@Frozen` |
| Repository | `JpaRepository<T, ID>` | `CassandraRepository<T, ID>` |
| Requête manuelle | `@Query` en JPQL | `@Query` en CQL |
| Transactions | `@Transactional` (tout ou rien) | ❌ pas de transaction multi-tables |
| Création du schéma | `spring.jpa.hibernate.ddl-auto` | `spring.cassandra.schema-action` (ici `none`) + migrations maison |

**Conséquence pratique de l'absence de transaction :** quand le code écrit la même donnée dans plusieurs tables (ex. une demande de récolte dans `harvest_requests` **puis** dans `harvest_requests_queue`), une panne entre les deux écritures pourrait laisser les tables désynchronisées. Le projet limite ce risque en faisant passer **toutes** les écritures par une seule méthode (`HarvestRequestServiceImpl.saveAndIndex`, `TourProjectionWriter.save`, `ResourceStore.save`).

## 5. Diagramme entité-association

Cassandra n'a pas de clés étrangères ; ce diagramme montre les **liens logiques** que le code Java suit. Il est découpé en deux pour rester lisible.

### 5.1 Comptes, vergers et demandes

```mermaid
erDiagram
    USERS ||--o| FARMERS : "profil"
    USERS ||--|| USERS_BY_EMAIL : "index e-mail"
    USERS ||--o{ INVITATION_TOKENS : "invitation"
    REGISTRATION_REQUESTS ||--o| USERS : "devient (si approuvée)"
    USERS ||--o{ ORCHARDS : "possède (farmer_id)"
    ORCHARDS ||--o{ HARVEST_REQUESTS : "concerne (orchard_id)"
    HARVEST_REQUESTS ||--|| HARVEST_REQUEST_LOOKUP : "index id"
    HARVEST_REQUESTS ||--|| HARVEST_REQUESTS_QUEUE : "copie file"
    ORCHARDS ||--o{ DIAGNOSES : "photo analysée"
    ORCHARDS ||--o{ WEATHER_DATA : "météo"
    USERS ||--o{ NOTIFICATIONS : "reçoit (user_id)"

    USERS {
        uuid id PK
        text email
        text password_hash
        text role
        boolean enabled
    }
    ORCHARDS {
        uuid farmer_id PK "partition"
        uuid id PK "clustering"
        text name
        double latitude
        double longitude
        text maturity_status
    }
    HARVEST_REQUESTS {
        uuid farmer_id PK "partition"
        uuid id PK "clustering"
        uuid orchard_id
        text status
        date preferred_date
        int estimated_quantity_kg
        uuid tour_id
    }
```

**Comment lire ce schéma :** chaque boîte est une table. Les symboles aux extrémités indiquent les cardinalités : `||` = exactement un, `o|` = zéro ou un, `o{` = zéro ou plusieurs. Par exemple « un utilisateur possède zéro ou plusieurs vergers ». `PK` marque les colonnes de la clé primaire.

### 5.2 Tournées, ressources et pressoir

```mermaid
erDiagram
    TOURS ||--|| TOURS_ALL : "projection par date"
    TOURS ||--|| TOURS_BY_TEAM_LEADER : "projection par chef"
    USERS ||--o{ TOURS_BY_TEAM_LEADER : "chef d'équipe"
    TOURS ||--|{ TOUR_STOP : "stops (UDT imbriqué)"
    TOUR_STOP }o--|| HARVEST_REQUESTS : "request_id"
    TOURS ||--o{ RESOURCE_SNAPSHOT : "assigned_resources (UDT)"
    RESOURCE_SNAPSHOT }o--|| RESOURCES : "resource_id"
    TOURS }o--|| MILLS : "pressoir_id"
    MILLS ||--o{ RECEIPTS_BY_MILL_DAY : "réceptions du jour"
    TOURS ||--o| RECEIPTS_BY_TOUR : "réception"
    TOURS ||--o{ INCIDENTS : "tour_id"

    TOURS {
        uuid id PK
        timestamp scheduled_date
        text status
        uuid team_leader_id
        uuid pressoir_id
        int harvested_quantity_kg
    }
    RESOURCES {
        text category PK "partition"
        uuid id PK "clustering"
        text name_or_matricule
        text status
        map attributes
    }
    MILLS {
        uuid id PK
        text name
        double daily_capacity_kg
        double available_capacity_kg
    }
    RECEIPTS_BY_TOUR {
        uuid tour_id PK "partition"
        timestamp received_at PK
        uuid receipt_id PK
        double weight_kg
        text quality
    }
```

**Comment lire ce schéma :** même lecture que le précédent. `TOUR_STOP` et `RESOURCE_SNAPSHOT` ne sont **pas** de vraies tables : ce sont des UDT stockés à l'intérieur de la ligne de `TOURS` (on les montre comme des boîtes pour bien voir le lien).

## 6. Les énumérations (valeurs autorisées)

Les colonnes de statut sont stockées en texte mais déclarées en Java comme des `enum`, ce qui empêche les valeurs inventées.

| Enum | Valeurs | Utilisée par |
|---|---|---|
| `HarvestRequestStatus` | `PENDING`, `APPROVED`, `SCHEDULED`, `CANCELLED`, `COMPLETED` | Demande de récolte |
| `HarvestRequestType` | `PLANNED`, `URGENT` | Demande de récolte |
| `TourStatus` | `PLANNED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED` | Tournée |
| `OrchardStatus` | `ACTIVE`, `INACTIVE`, `HARVESTING` | Verger |
| `MaturityStatus` | `UNKNOWN`, `NOT_READY`, `OPTIMAL`, `URGENT` | Verger (couleur sur la carte) |
| `ResourceCategory` | `TRACTOR`, `BENNE`, `WORKER`, `EQUIPMENT`, `PRESSOIR` | Partition de `resources` |
| `ReceiptStatus` | `RECEIVED`, `VALIDATED`, `REFUSED`, `CLOSED` | Réception au pressoir |
| `ReceiptQuality` | `EXCELLENT`, `GOOD`, `AVERAGE`, `POOR` | Réception au pressoir |
| `IncidentStatus` / `IncidentPriority` | `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED` / `LOW`, `MEDIUM`, `HIGH` | Incident terrain |
| `RegistrationRequestStatus` | `PENDING`, `APPROVED`, `REJECTED` | Demande d'adhésion |
| `DiagnosisStatus` | `DETECTED`, `NO_DETECTION`, `UNCERTAIN` | Diagnostic IA |
| `Role` | `ADMIN`, `FARMER`, `COLLECTION_MANAGER`, `TEAM_LEADER`, `LOGISTICS_MANAGER`, `MILL_MANAGER` | Compte utilisateur |
