# 05i — Module Tableaux de bord, statistiques, supervision et journal

## 1. Rôle fonctionnel

Ce module **ne crée aucune donnée** : il **lit** les données des autres modules et les **agrège** (sommes, moyennes, comptages, classements) pour les afficher sous forme de chiffres clés et de graphiques.

| Écran | Pour qui | Contenu |
|---|---|---|
| Tableau de bord agriculteur (`/dashboard/farmer`) | FARMER | Ses vergers, ses demandes en cours, alertes |
| Tableau de bord collecte (`/dashboard/collection`) | COLLECTION_MANAGER | Demandes à traiter, tournées du jour, événements récents, incidents |
| Tableau de bord admin (`/dashboard/admin`) | ADMIN | Vue générale de la coopérative |
| Statistiques (`/statistics`) | Tous les rôles | Mêmes graphiques, mais **chaque rôle ne voit que ses données** (périmètre calculé côté serveur) |
| Suivi des récoltes (`/harvest-monitoring`) | ADMIN | Quantités récoltées par période, avancement |
| Supervision des collectes (`/collection-supervision`) | ADMIN | Tournées sur une carte, durée moyenne, retards |
| Journal d'activité (`/activity-log`) | ADMIN | Historique filtrable de tous les événements métier (lecture seule) |
| Page publique | Visiteur | Quelques chiffres clés (`/api/public/stats`) |

## 2. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `controller/AdminStatsController.java` + `service/impl/AdminStatsServiceImpl.java` | `GET /api/admin/stats?period=&from=&to=&granularity=&millId=` : statistiques globales (mises en cache 5 min) |
| `controller/UserStatsController.java` + `service/impl/UserStatsServiceImpl.java` | `GET /api/stats/me` : mêmes statistiques limitées au **périmètre du rôle** |
| `controller/FarmerDashboardController.java` + `service/impl/FarmerDashboardServiceImpl.java` | `GET /api/dashboard/farmer` |
| `controller/HarvestMonitoringController.java` + `service/impl/HarvestMonitoringServiceImpl.java` | `GET /api/harvest-monitoring` |
| `controller/CollectionSupervisionController.java` + `service/impl/CollectionSupervisionServiceImpl.java` | `GET /api/collection-supervision?days=7` |
| `controller/AdminActivityLogController.java` + `service/impl/ActivityLogService.java` | `GET /api/admin/activity-log?period=7d` (journal, secrets masqués) |
| `controller/BusinessEventController.java` + `service/impl/ActivityService.java` | Événements récents et résumé pour le responsable de collecte |
| `service/impl/PublicStatsService.java` | Chiffres de la page publique (cache 10 min) |
| `controller/ShardingController.java` + `service/impl/ShardingInfoService.java` | `GET /api/admin/sharding` : répartition des données dans le cluster Cassandra (technique) |
| `service/impl/HarvestQuantities.java`, `TourDurations.java` | Règles de calcul communes (quantités, durées) |
| `config/CacheConfig.java` | Caches Redis : `adminStats` (5 min), `publicStats` (10 min), `publicOrchards` (15 min), `oliveVarieties` (1 h) |
| `config/CassandraConsistencyConfig.java` | Lectures statistiques non critiques en niveau de cohérence `LOCAL_ONE` (plus rapide) |
| `monitoring/OliveConnectBusinessMetrics.java`, `InFlightHttpRequestsFilter.java` | Compteurs Prometheus (connexions, notifications, requêtes en cours) |
| `exception/InvalidStatsQueryException.java` | Période incohérente → 422 |
| `dto/AdminStatsDtos.java`, `UserStatsDtos.java`, `FarmerDashboardResponse.java`, `HarvestMonitoringDtos.java`, `CollectionSupervisionDtos.java`, `ActivityLogDtos.java`, `PublicStatsResponse.java` | Réponses |

### Frontend

| Fichier | Rôle |
|---|---|
| `pages/statistics/statistics-page.*`, `statistics-drawer.css`, `stats-format.ts` | Page de statistiques (filtres de période, export) |
| `pages/statistics/charts/*.ts` | Graphiques réutilisables en SVG fait main : `donut-chart`, `activity-chart`, `collectes-chart`, `quality-trend-chart`, `quality-compare-chart`, `orchard-ranking`, `pressoirs-chart`, `stats-table` |
| `pages/admin-dashboard/*`, `pages/dashboard/farmer-dashboard-page.*`, `pages/collection-dashboard/*` | Tableaux de bord |
| `pages/harvest-monitoring/*`, `pages/collection-supervision/*`, `pages/activity-log/*` | Écrans admin |
| `services/admin-stats.service.ts`, `user-stats.service.ts`, `farmer-dashboard.service.ts`, `harvest-monitoring.service.ts`, `collection-supervision.service.ts`, `activity-log.service.ts`, `activity.service.ts` | Appels HTTP |
| `models/admin-stats.model.ts`, `user-stats.model.ts`, `harvest-monitoring.model.ts`, `collection-supervision.model.ts`, `activity-log.model.ts`, `activity.model.ts` | Types |

> Les graphiques sont dessinés **sans bibliothèque de graphiques** (pas de Chart.js) : ce sont des composants Angular qui génèrent du SVG à partir de leurs `input()`.

## 3. Schéma des liens

```mermaid
flowchart LR
    SP["statistics-page"] --> USS["user-stats.service"]
    SP --> CH["charts/* (input())"]
    AD["admin-dashboard-page"] --> ASS["admin-stats.service"]
    AL["activity-log-page"] --> ALS["activity-log.service"]
    USS -->|"/api/stats/me"| USC["UserStatsController"]
    ASS -->|"/api/admin/stats"| ASC["AdminStatsController"]
    ALS -->|"/api/admin/activity-log"| ALC["AdminActivityLogController"]
    USC --> USSI["UserStatsServiceImpl"]
    USSI --> ASSI["AdminStatsServiceImpl"]
    ASC --> ASSI
    ALC --> ALSV["ActivityLogService"]
    ASSI -. "@Cacheable adminStats" .-> R[("Redis")]
    ASSI --> T1[("tours_all<br/>(plage de dates)")]
    ASSI --> T2[("receipts_by_mill_day<br/>(IN pressoirs × jours)")]
    ASSI --> T3[("orchards, mills,<br/>harvest_requests_queue")]
    ALSV --> T4[("business_events_by_day")]
```

**Comment lire ce schéma :** `UserStatsServiceImpl` **réutilise** le calcul de `AdminStatsServiceImpl` en le limitant aux données du rôle. Les lectures sont toujours **bornées** (plage de dates sur la colonne de tri), puis les totaux sont calculés en Java.

## 4. Diagrammes de séquence

### 4.1 Statistiques de l'administrateur

```mermaid
sequenceDiagram
    actor Ad as Admin
    participant SP as StatisticsPage
    participant C as AdminStatsController
    participant S as AdminStatsServiceImpl
    participant R as Redis
    participant DB as Cassandra

    Ad->>SP: choisit « saison », granularité « semaine »
    SP->>C: GET /api/admin/stats?period=season&granularity=week
    C->>S: stats(period, from, to, granularity, millId)
    S->>R: clé = (paramètres + date du jour) en cache ?
    alt en cache (moins de 5 min)
        R-->>S: AdminStatsResponse
    else
        S->>S: resolvePeriod → dates de début et fin (campagne 01/09 → 31/01)
        S->>DB: tours_all WHERE scope='ALL' AND scheduled_date dans la période
        S->>DB: receipts_by_mill_day WHERE mill_id IN (...) AND receipt_day IN (...) (par lots)
        S->>DB: orchards, mills, file des demandes
        S->>S: sommes, moyennes, répartitions, comparaison avec la période précédente, « insights »
        S->>R: met en cache
    end
    S-->>SP: AdminStatsResponse
    SP->>SP: passe les données aux graphiques via input()
```

**Comment lire ce schéma :** Cassandra ne sait pas faire de `SUM` ou de `GROUP BY` sur plusieurs partitions ; le service lit donc uniquement les partitions utiles à la période, puis calcule en Java. Le cache Redis évite de refaire ce calcul coûteux à chaque affichage.

### 4.2 Statistiques « par rôle »

```mermaid
sequenceDiagram
    actor U as Utilisateur (ex. chef d'équipe)
    participant SP as StatisticsPage
    participant C as UserStatsController
    participant AS as AuthServiceImpl
    participant S as UserStatsServiceImpl
    participant DB as Cassandra

    U->>SP: ouvre /statistics
    SP->>C: GET /api/stats/me?period=season
    C->>AS: currentUser(userId) → rôle ACTUEL du compte (pas seulement celui du JWT)
    C->>S: stats(userId, TEAM_LEADER, ...)
    S->>DB: tours_by_team_leader WHERE team_leader_id=? (ses tournées seulement)
    S->>S: agrège + sections propres au rôle
    S-->>SP: UserStatsResponse
```

**Comment lire ce schéma :** la même page Angular sert à tous ; c'est le **serveur** qui choisit le périmètre. Un agriculteur, par exemple, ne voit pas les quantités des autres agriculteurs.

### 4.3 Journal d'activité

```mermaid
sequenceDiagram
    actor Ad as Admin
    participant AL as ActivityLogPage
    participant C as AdminActivityLogController
    participant S as ActivityLogService
    participant DB as Cassandra

    Ad->>AL: choisit « 7 derniers jours »
    AL->>C: GET /api/admin/activity-log?period=7d
    C->>C: @PreAuthorize hasRole('ADMIN')
    C->>S: log(period, filtres)
    S->>DB: business_events_by_day pour chaque jour de la période
    S->>S: catégorie dérivée du type, événements « importants », métadonnées secrètes retirées
    S-->>AL: ActivityLogResponse
```

**Comment lire ce schéma :** le journal est en **lecture seule** ; il lit les événements que le module 05h a enregistrés.

## 5. Explication des méthodes importantes

- **`AdminStatsServiceImpl.stats(period, from, to, granularity, millId)`** : `@Cacheable` avec une clé qui contient la **date du jour** (le cache change chaque jour) ; la méthode surchargée avec `today` sert aussi au calcul par rôle. La campagne oléicole vient de `app.season.start=09-01` et `app.season.end=01-31` (elle peut chevaucher deux années).
- **Seuils d'« insights »** : `app.stats.production-change-threshold=15` (variation de production signalée au-delà de 15 %) et `app.stats.pressoir-saturation-threshold=90` (pressoir signalé saturé au-delà de 90 %).
- **Règle des quantités** : une quantité non saisie reste `null` (« non renseignée ») et n'est **jamais** comptée comme 0, pour ne pas fausser les moyennes.
- **`UserStatsController.myStats`** relit le rôle **en base** (`authService.currentUser`) : si l'admin a changé le rôle d'un utilisateur, son périmètre change immédiatement, même avec un ancien jeton.
- **`@CacheEvict(ADMIN_STATS)`** est posé sur les écritures des autres modules (vergers, tournées, réceptions, pressoirs, profils) : les statistiques sont recalculées après chaque changement.
