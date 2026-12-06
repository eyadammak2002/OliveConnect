# 05d — Module Tournées (planification et exécution sur le terrain)

## 1. Rôle fonctionnel

Une **tournée** est une sortie d'équipe, un jour donné, qui passe par plusieurs vergers (les **étapes**, ou *stops*) puis livre les olives à un **pressoir**.

- Le **responsable de collecte** la **planifie** : il choisit le jour sur un calendrier (jours saturés et risque de pluie affichés), les demandes **validées** à collecter et leur ordre, un **chef d'équipe**, au moins un **tracteur**, des **bennes**, des **ouvriers**, du **matériel** et le **pressoir** de destination. Il peut demander un **itinéraire optimisé**. Il peut **modifier** ou **annuler** la tournée tant qu'elle n'a pas démarré.
- Le **chef d'équipe** (`TEAM_LEADER`) voit ses tournées dans son espace, la **démarre**, saisit la **quantité récoltée** sur chaque verger, **signale des incidents**, puis la **clôture**.
- Un contrôle automatique toutes les 15 minutes signale les tournées **en retard** (encore « planifiées » 2 h après l'heure prévue).

Statuts (`TourStatus`) : `PLANNED` → `IN_PROGRESS` → `COMPLETED`, ou `PLANNED` → `CANCELLED`.

## 2. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `controller/TourController.java` | 16 endpoints `/api/tours/**` (planification, exécution, incidents, réception pressoir) |
| `service/interfaces/TourService.java` + `impl/TourServiceImpl.java` | Créer, modifier, annuler, démarrer, saisir une étape, clôturer, signaler un incident ; notifications |
| `service/impl/TourPlanningServiceImpl.java` | Disponibilités d'un jour (ressources libres, chefs libres, capacité des pressoirs, pluie), calendrier du mois, **optimisation d'itinéraire** |
| `service/impl/TourCalendarServiceImpl.java` | Calendrier croisant les tournées existantes et les prévisions de pluie des vergers |
| `service/impl/TourProjectionWriter.java` | Écrit une tournée dans ses **3 tables** et supprime les anciennes lignes si la date ou le chef change |
| `service/impl/TourDurations.java`, `HarvestQuantities.java` | Petites règles de calcul (durées, quantité récoltée = somme des étapes) |
| `events/TourDelayMonitor.java` | Tâche planifiée (`@Scheduled`) qui détecte les tournées en retard |
| `dao/TourRepository.java`, `TourAllRepository.java`, `TourByTeamLeaderRepository.java` | Accès aux tables `tours`, `tours_all`, `tours_by_team_leader` |
| `entities/Tour.java`, `TourAll.java` + `TourAllKey.java`, `TourByTeamLeader.java` + `TourByTeamLeaderKey.java` | Les 3 « projections » d'une tournée |
| `entities/udt/TourStop.java` | Une étape (demande, verger, coordonnées, quantité estimée/récoltée, ordre) |
| `entities/udt/ResourceSnapshot.java` | Une ressource affectée (id, nom, catégorie), copiée dans la tournée |
| `entities/enums/TourStatus.java` | Statuts de la tournée |
| `dto/TourCreateRequest.java`, `TourUpdateRequest.java` | Ce que le responsable envoie pour créer/modifier |
| `dto/TourResponse.java`, `TeamLeaderResponse.java`, `TourCalendarResponse.java` | Réponses |
| `dto/TourPlanningDtos.java` | DTO de planification : résumé de jour, contexte, capacité pressoir, itinéraire optimisé |
| `dto/TourCompletionRequest.java`, `StopHarvestRequest.java`, `FieldIncidentRequest.java` | Saisies du chef d'équipe |

### Frontend

| Fichier | Rôle |
|---|---|
| `pages/harvest-requests/tours-page.*` | Liste des tournées (responsable, logistique) ; ouvre le planificateur |
| `pages/harvest-requests/tour-planner/tour-planner.*` | Planificateur : calendrier, sélection et ordre des demandes, ressources, carte de l'itinéraire, envoi |
| `pages/collection-dashboard/collection-dashboard-page.*` | Tableau de bord du responsable de collecte |
| `pages/team-leader/team-leader.routes.ts` + `team-leader-layout.ts` | Espace du chef d'équipe (menu + 9 sous-pages) |
| `pages/team-leader/team-leader.store.ts` | « Store » : état partagé de l'espace chef d'équipe (tournées, actions, toasts) |
| `pages/team-leader/team-leader.model.ts` | Types et transitions autorisées (`TOUR_TRANSITIONS`) |
| `pages/team-leader/pages/*.ts` | Vue d'ensemble, tournées, vergers, récoltes, équipe, alertes, historique, profil |
| `pages/team-leader/shared/tour-card.ts`, `dialogs.ts`, `orchard-map.ts`, `ui.ts` | Composants partagés de l'espace |
| `services/tour.service.ts` | Les appels HTTP `/api/tours` |
| `models/tour.model.ts` | Types `Tour`, `TourStop`, `TourSubmission`, `PlanningContext`… |

## 3. Schéma des liens entre fichiers

```mermaid
flowchart LR
    subgraph Angular
      TP["tours-page"] -->|"(saved)"| TPL["tour-planner"]
      TPL --> TS["tour.service"]
      TPL --> HRS["harvest-request.service"]
      TLR["team-leader.routes"] --> TLL["TeamLeaderLayout"] --> TLP["pages chef d'équipe"]
      TLP --> ST["TeamLeaderStore"] --> TS
    end
    TS -->|"/api/tours/**"| TC["TourController"]
    TC --> TSI["TourServiceImpl"]
    TC --> TPS["TourPlanningServiceImpl"]
    TC --> TCS["TourCalendarServiceImpl"]
    TSI --> TPS
    TSI --> HRSI["HarvestRequestServiceImpl<br/>(saveAndIndex)"]
    TSI --> TPW["TourProjectionWriter"]
    TSI --> NS["NotificationService"]
    TSI --> IS["IncidentService"]
    TPS --> RS["ResourceStore"]
    TPS --> WS["WeatherServiceImpl"]
    TPW --> R1["TourRepository"] --> T1[("tours")]
    TPW --> R2["TourAllRepository"] --> T2[("tours_all")]
    TPW --> R3["TourByTeamLeaderRepository"] --> T3[("tours_by_team_leader")]
    HRSI --> T4[("harvest_requests + queue")]
    DM["TourDelayMonitor<br/>@Scheduled 15 min"] --> R2
```

**Comment lire ce schéma :** deux espaces Angular (responsable à gauche en haut, chef d'équipe en bas) utilisent le même `tour.service`. Côté serveur, `TourServiceImpl` orchestre : il demande les disponibilités à `TourPlanningServiceImpl`, met à jour les demandes via `HarvestRequestServiceImpl`, et écrit la tournée via `TourProjectionWriter` dans les 3 tables.

## 4. Diagrammes de séquence

### 4.1 Planifier une tournée (créer)

```mermaid
sequenceDiagram
    actor R as Responsable de collecte
    participant PL as TourPlanner
    participant C as TourController
    participant PS as TourPlanningServiceImpl
    participant S as TourServiceImpl
    participant HR as HarvestRequestServiceImpl
    participant W as TourProjectionWriter
    participant DB as Cassandra
    participant N as NotificationService

    R->>PL: choisit un mois
    PL->>C: GET /api/tours/calendar-summary?month=2026-12
    C->>PS: calendarSummary(month)
    PS-->>PL: par jour : bennes/tracteurs/chefs libres, saturé ?, pluie
    R->>PL: choisit le jour
    PL->>C: GET /api/tours/planning-context?date=...
    C->>PS: planningContext(date)
    PS-->>PL: ressources libres, chefs libres, pressoirs + capacité restante, pluie
    R->>PL: coche les demandes, clique « Optimiser »
    PL->>C: POST /api/tours/optimize-route {requestIds, pressoirId}
    C->>PS: optimizeRoute(...)
    PS-->>PL: ordre conseillé des vergers + distance
    R->>PL: choisit chef, tracteurs, bennes, ouvriers, matériel, clique « Créer »
    PL->>C: POST /api/tours (TourCreateRequest)
    C->>S: create(managerId, request)
    S->>S: validateDate (future)
    S->>PS: availability(jour)
    S->>S: validatePlan : jour non saturé, chef libre,<br/>ressources libres ce jour-là, ≥ 1 tracteur,<br/>demandes APPROVED, capacité bennes ≥ tonnage,<br/>capacité pressoir ≥ tonnage, alerte pluie confirmée
    alt une règle échoue
        S-->>PL: IllegalArgumentException → 400 avec le message
    else tout est bon
        S->>S: new Tour(PLANNED), applyPlan → étapes (TourStop) + ressources (ResourceSnapshot)
        loop chaque demande
            S->>HR: schedule : status SCHEDULED, tourId, date → saveAndIndex
        end
        S->>W: save(tour, null)
        W->>DB: INSERT tours, tours_all, tours_by_team_leader
        S->>N: agriculteurs « Collecte planifiée », chef « Tournée assignée », logistique
        S-->>PL: 201 TourResponse
        PL-->>R: (saved) → la liste se recharge
    end
```

**Comment lire ce schéma :** les trois premiers allers-retours préparent l'écran (calendrier, disponibilités, itinéraire). Le `POST` final rejoue **toutes** les vérifications côté serveur avant d'écrire : le serveur ne fait jamais confiance à ce que l'écran a affiché.

### 4.2 Modifier ou annuler une tournée planifiée

```mermaid
sequenceDiagram
    actor R as Responsable
    participant C as TourController
    participant S as TourServiceImpl
    participant HR as HarvestRequestServiceImpl
    participant W as TourProjectionWriter
    participant N as NotificationService

    alt Modifier
        R->>C: PUT /api/tours/{id} (TourUpdateRequest)
        C->>S: update(id, request)
        S->>S: ensurePlanned (sinon 400), validatePlan en excluant cette tournée
        S->>S: previousKeys = keySnapshot(tour) (ancienne date, ancien chef)
        S->>HR: demandes retirées → APPROVED (clearSchedule)
        S->>W: save(tour, previousKeys) → supprime les anciennes lignes de projection puis réécrit
        S->>N: agriculteurs, chef (et ancien chef si réassignée), logistique
    else Annuler
        R->>C: PATCH /api/tours/{id}/cancel
        C->>S: cancel(id)
        S->>S: ensurePlanned
        S->>HR: chaque demande → APPROVED (pourra être replanifiée)
        S->>W: save(tour status=CANCELLED)
        S->>N: agriculteurs, chef, logistique « Tournée annulée »
        C-->>R: 204 No Content
    end
```

**Comment lire ce schéma :** le point délicat est la modification de la **date** ou du **chef** : ce sont des colonnes de **clé** dans `tours_all` et `tours_by_team_leader`. On ne peut pas modifier une clé en Cassandra ; il faut **supprimer** l'ancienne ligne et en **insérer** une nouvelle. C'est pourquoi on garde une copie `previousKeys`.

### 4.3 Exécuter la tournée (chef d'équipe)

```mermaid
sequenceDiagram
    actor CE as Chef d'équipe
    participant ST as TeamLeaderStore
    participant C as TourController
    participant S as TourServiceImpl
    participant HR as HarvestRequestServiceImpl
    participant W as TourProjectionWriter
    participant N as NotificationService
    actor A as Agriculteurs

    CE->>ST: ouvre son espace
    ST->>C: GET /api/tours/my
    C->>S: findMine(teamLeaderId) → lit tours_by_team_leader
    CE->>ST: « Démarrer »
    ST->>C: PATCH /api/tours/{id}/start
    C->>S: start(teamLeaderId, id)
    S->>S: getAssignedTour (sa tournée ?) et status = PLANNED ?
    S->>HR: chaque demande : tourStatus = IN_PROGRESS → saveAndIndex
    S->>W: save(tour IN_PROGRESS)
    S->>N: « Collecte en cours »
    N-->>A: notification
    loop pour chaque verger
        CE->>ST: saisit kg récoltés, coche « terminé »
        ST->>C: PATCH /api/tours/{id}/stops/{requestId}/harvest {harvestedQuantityKg, completed}
        C->>S: recordStopHarvest(...)
        S->>W: save(tour) (étape mise à jour)
        S->>N: « Récolte de votre verger terminée »
    end
    CE->>ST: « Clôturer »
    ST->>C: PATCH /api/tours/{id}/complete {harvestedQuantityKg, notes}
    C->>S: complete(...)
    S->>S: total = somme des étapes saisies (sinon total saisi)
    S->>HR: chaque demande → COMPLETED
    S->>W: save(tour COMPLETED)
    S->>N: « Récolte terminée »
```

**Comment lire ce schéma :** la boucle `loop` se répète pour chaque verger de la tournée. `getAssignedTour` garantit qu'un chef d'équipe ne peut agir **que** sur ses propres tournées, même s'il connaît l'id d'une autre.

### 4.4 Détection automatique des retards

```mermaid
sequenceDiagram
    participant SCH as Planificateur Spring (@Scheduled)
    participant DM as TourDelayMonitor
    participant DB as Cassandra
    participant TRK as BusinessEventTracker
    participant N as Notifications

    loop toutes les 15 minutes (2 min après le démarrage)
        SCH->>DM: checkDelays()
        DM->>DB: SELECT * FROM tours_all WHERE scope='ALL'
        DM->>DM: garde les PLANNED dont l'heure + 2 h est dépassée<br/>et sans événement TOUR_DELAYED déjà enregistré
        DM->>TRK: tourDelayed(tour, minutes de retard)
        TRK->>N: responsable de collecte + chef d'équipe
    end
```

**Comment lire ce schéma :** ici, aucun utilisateur ne déclenche l'action : c'est Spring qui appelle la méthode à intervalle régulier.

## 5. Explication des méthodes importantes

### `TourServiceImpl.validatePlan(...)` — le cœur des règles métier

Dans l'ordre, elle refuse (avec un message clair en français) si :
1. le **jour est saturé** (plus de benne, de tracteur ou de chef libre) ;
2. le **chef d'équipe** n'est pas un `TEAM_LEADER` actif, ou est **déjà pris** ce jour-là ;
3. une **ressource** choisie n'est pas libre ce jour-là, ou est choisie deux fois ;
4. aucun **tracteur** n'est choisi ;
5. une **demande** n'est pas `APPROVED` (ou appartient déjà à une autre tournée) ;
6. la **capacité des bennes** est inférieure au tonnage estimé ;
7. la **capacité restante du pressoir** ce jour-là est insuffisante ;
8. la **probabilité de pluie** dépasse le seuil (`app.tours.rain-risk-threshold`, 50 % par défaut) et le responsable n'a pas coché `rainWarningAcknowledged`.

Elle renvoie un `record Plan` qui regroupe tout ce qui a été validé.

### Réservation **datée** des ressources (`TourPlanningServiceImpl.availability`)

Le statut d'une ressource (`AVAILABLE`) **n'est pas modifié** quand elle est affectée à une tournée. On calcule plutôt, **pour un jour donné**, les ressources déjà utilisées par les tournées non annulées de ce jour (lecture de `tours_all` par plage de dates). Ainsi un tracteur pris le lundi reste disponible le mardi, et annuler une tournée libère automatiquement ses ressources.

### `TourProjectionWriter.save(tour, previous)`

```java
if (previous != null) deleteProjections(previous);   // ancienne date/chef → supprimer les anciennes lignes
Tour saved = tourRepository.save(tour);                // table par id
tourAllRepository.save(toAll(saved));                  // table par date
teamLeaderRepository.save(toTeamLeader(saved));        // table par chef
tracker.tourSaved(before, saved);                      // détection des transitions → notifications/journal
```

Toute écriture de tournée passe ici : c'est la garantie que les **3 projections** restent identiques.

### `TourPlanningServiceImpl.optimizeRoute(...)`

Cherche l'ordre de passage le plus court entre les vergers puis le pressoir (distance à vol d'oiseau entre coordonnées GPS). Avec 8 vergers ou moins (`EXACT_ROUTE_LIMIT = 8`), il teste toutes les possibilités (solution exacte) ; au-delà, il utilise une heuristique : **plus proche voisin** puis amélioration **2-opt**. Les vergers sans coordonnées sont placés à la fin.

### `TourServiceImpl.complete(...)` et `HarvestQuantities`

La quantité finale de la tournée est la **somme des saisies par verger** (`HarvestQuantities.recordedStopsKg`) ; le total tapé à la clôture ne sert que si aucune étape n'a été saisie.
