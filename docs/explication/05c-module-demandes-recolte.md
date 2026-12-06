# 05c — Module Demandes de récolte ⭐ (exemple de référence)

C'est le module le plus représentatif d'une application JEE / Spring : **CRUD complet** (créer, lire, modifier, annuler), **validation**, **sécurité par rôle**, **gestion d'erreurs**, et les particularités de **Cassandra**. Il est expliqué en détail, de bout en bout.

## 1. Rôle fonctionnel

- L'**agriculteur** déclare qu'un de ses vergers est prêt à être récolté :
  - **planifiée** (`PLANNED`) : il choisit une **date** et un **créneau horaire** d'une heure entre 08:00 et 17:00 (un seul verger par créneau dans toute la coopérative) ;
  - **urgente** (`URGENT`) : pas de date, mais un **motif obligatoire** (pluie annoncée, ravageurs…).
- Il indique la **quantité estimée** (kg) et peut ajouter des notes.
- Il peut **modifier** ou **annuler** sa demande **tant que la tournée n'a pas démarré**.
- Le **responsable de collecte** voit la **file** de toutes les demandes (urgentes en premier), et les **valide** ou les **refuse** (avec motif).
- Une demande validée peut ensuite être placée dans une tournée (module [05d](05d-module-tournees.md)).

## 2. Liste complète des fichiers

### Backend (`oliveconnectBE/src/main/java/oliveconnectBE/`)

| Fichier | Rôle (une phrase) |
|---|---|
| `controller/HarvestRequestController.java` | Expose les 10 endpoints `/api/harvest-requests/**` et transmet au service l'id de l'utilisateur lu dans le JWT. |
| `service/interfaces/HarvestRequestService.java` | Le contrat : liste des opérations possibles sur une demande. |
| `service/impl/HarvestRequestServiceImpl.java` | Toute la logique métier : validations, créneaux, statuts, écriture dans 3 tables, notifications. |
| `dao/HarvestRequestRepository.java` | Accès à la table principale `harvest_requests` (partition = agriculteur). |
| `dao/HarvestRequestLookupRepository.java` | Accès à la table d'index `harvest_request_lookup` (id de demande → id d'agriculteur). |
| `dao/HarvestRequestQueueRepository.java` | Accès à la file `harvest_requests_queue` (toutes les demandes, les plus récentes d'abord). |
| `entities/HarvestRequest.java` | Une demande (verger, type, statut, date, créneau, quantité, tournée, copies du nom du verger…). |
| `entities/HarvestRequestKey.java` | Clé composée : `farmer_id` (partition) + `id` (clustering, décroissant). |
| `entities/HarvestRequestLookup.java` | Ligne d'index `request_id → farmer_id`. |
| `entities/HarvestRequestQueue.java` | Copie de la demande dans la file du responsable. |
| `entities/HarvestRequestQueueKey.java` | Clé de la file : `scope="ALL"` + `created_at` ↓ + `request_id`. |
| `entities/enums/HarvestRequestStatus.java` | `PENDING`, `APPROVED`, `SCHEDULED`, `CANCELLED`, `COMPLETED`. |
| `entities/enums/HarvestRequestType.java` | `PLANNED`, `URGENT`. |
| `dto/HarvestRequestSubmission.java` | Ce que l'agriculteur envoie (avec règles `@NotNull`, `@Min(8) @Max(16)`…). |
| `dto/HarvestRequestResponse.java` | Ce que le serveur renvoie. |
| `dto/HarvestRequestDecision.java` | Corps du refus : `{ "reason": "..." }`. |
| `dto/HarvestSlotDtos.java` | Disponibilités du mois (`DayAvailability`) et créneaux d'un jour (`DaySlot`). |
| `exception/HarvestRequestNotEditableException.java` | Levée si on modifie/annule après le départ de la tournée (→ 400). |
| `config/HarvestRequestSchemaInitializer.java` | Au démarrage, ajoute les colonnes manquantes de la file (`urgency_reason`, `preferred_hour`) et reconstruit l'index et la file à partir de la table principale. |
| `security/SecurityConfig.java` *(partagé)* | Règles d'accès par verbe HTTP et par rôle pour `/api/harvest-requests/**`. |
| `exception/GlobalExceptionHandler.java` *(partagé)* | Transforme les exceptions en réponses JSON `{ "error": ... }`. |
| `dao/OrchardRepository.java` *(utilisé)* | Vérifie que le verger appartient à l'agriculteur et récupère ses infos. |
| `dao/TourRepository.java`, `service/impl/TourProjectionWriter.java` *(utilisés)* | Retirent la demande de la tournée quand elle est annulée. |
| `service/impl/NotificationService.java` *(utilisé)* | Notifie l'agriculteur (validation/refus) et le chef d'équipe (modification/annulation). |
| `events/BusinessEventTracker.java` *(utilisé)* | Détecte les changements de statut, notifie le responsable et alimente le journal. |

### Frontend (`oliveconnectFE/src/app/`)

| Fichier | Rôle (une phrase) |
|---|---|
| `pages/harvest-requests/harvest-requests-page.ts` | Composant de la page : formulaire, calendrier des créneaux, liste, actions (agriculteur **et** responsable). |
| `pages/harvest-requests/harvest-requests-page.html` | Template : formulaire réactif, calendrier, tableau des demandes, frise d'avancement. |
| `pages/harvest-requests/harvest-requests-page.css` | Style de la page. |
| `services/harvest-request.service.ts` | Les 10 appels HTTP vers `/api/harvest-requests`. |
| `services/orchard.service.ts` *(utilisé)* | Charge les vergers de l'agriculteur pour la liste déroulante. |
| `services/notifications.service.ts` *(utilisé)* | Recharge la liste quand une notification liée arrive en temps réel. |
| `services/auth.service.ts` *(utilisé)* | Donne le rôle courant (agriculteur ou responsable). |
| `models/harvest-request.model.ts` | Types : `HarvestRequest`, `HarvestRequestSubmission`, `DayAvailability`, `DaySlot`, statuts. |
| `i18n/fr/requests.json`, `i18n/en/requests.json` | Textes de la page en français / anglais. |
| `app.routes.ts` *(partagé)* | Route `harvest-requests` réservée à `FARMER` et `COLLECTION_MANAGER`. |

## 3. Les endpoints et qui peut les appeler

Règles déclarées dans `SecurityConfig` :

| Verbe + URL | Méthode du Controller | Rôle(s) autorisé(s) | Effet |
|---|---|---|---|
| `GET /api/harvest-requests/my` | `findMine` | FARMER | Mes demandes |
| `GET /api/harvest-requests?status=&type=` | `findQueue` | COLLECTION_MANAGER, ADMIN | File de toutes les demandes |
| `GET /api/harvest-requests/approved` | `findApproved` | COLLECTION_MANAGER, ADMIN | Demandes validées (pour planifier) |
| `GET /api/harvest-requests/availability?month=2026-12` | `availability` | FARMER, COLLECTION_MANAGER, ADMIN | Créneaux libres par jour |
| `GET /api/harvest-requests/day-schedule?date=2026-12-10` | `daySchedule` | FARMER, COLLECTION_MANAGER, ADMIN | Créneaux d'une journée |
| `POST /api/harvest-requests` | `create` | FARMER | Déclarer |
| `PUT /api/harvest-requests/{id}` | `update` | FARMER | Modifier |
| `PATCH /api/harvest-requests/{id}/cancel` | `cancel` | FARMER | Annuler |
| `DELETE /api/harvest-requests/{id}` | `legacyCancel` | FARMER | Ancienne façon d'annuler (fait la même chose) |
| `PATCH /api/harvest-requests/{id}/approve` | `approve` | COLLECTION_MANAGER | Valider |
| `PATCH /api/harvest-requests/{id}/reject` | `reject` | COLLECTION_MANAGER | Refuser |
| tout autre `/api/harvest-requests/**` | — | personne (`denyAll()`) | Refusé par sécurité |

## 4. Schéma qui relie tous les fichiers du module

```mermaid
flowchart LR
    subgraph FRONT["Angular"]
      HTML["harvest-requests-page.html"] --- PAGE["HarvestRequestsPage<br/>(.ts)"]
      PAGE --> HRS["HarvestRequestService"]
      PAGE --> OS["OrchardService"]
      PAGE --> NS["NotificationsService"]
      PAGE --> AUS["AuthService"]
      HRS --> MOD["harvest-request.model.ts"]
      INT["auth.interceptor"]
    end
    HRS -->|"HTTP JSON<br/>/api/harvest-requests/**"| INT
    INT -->|"+ Bearer JWT"| FIL
    subgraph BACK["Spring Boot"]
      FIL["JwtAuthenticationFilter<br/>+ SecurityConfig"] --> CTRL["HarvestRequestController"]
      CTRL -->|"@Valid"| DTO["HarvestRequestSubmission<br/>HarvestRequestDecision"]
      CTRL --> IF["HarvestRequestService<br/>(interface)"]
      IMPL["HarvestRequestServiceImpl"] -.->|implémente| IF
      IMPL --> R1["HarvestRequestRepository"]
      IMPL --> R2["HarvestRequestLookupRepository"]
      IMPL --> R3["HarvestRequestQueueRepository"]
      IMPL --> OR["OrchardRepository"]
      IMPL --> TPW["TourProjectionWriter"]
      IMPL --> NOT["NotificationService"]
      IMPL --> TRK["BusinessEventTracker"]
      IMPL -.->|throw| EX["HarvestRequestNotEditableException<br/>ResourceNotFoundException<br/>IllegalArgumentException"]
      EX -.-> GEH["GlobalExceptionHandler"]
      R1 --> E1["HarvestRequest + HarvestRequestKey"]
      R2 --> E2["HarvestRequestLookup"]
      R3 --> E3["HarvestRequestQueue + QueueKey"]
    end
    E1 --> T1[("harvest_requests")]
    E2 --> T2[("harvest_request_lookup")]
    E3 --> T3[("harvest_requests_queue")]
    OR --> T4[("orchards")]
```

**Comment lire ce schéma :** de gauche à droite, on suit le chemin d'une requête. Le template HTML est lié à sa classe ; la classe appelle le service Angular ; l'intercepteur ajoute le jeton ; côté serveur, le filtre de sécurité laisse passer vers le Controller, qui valide le DTO et appelle l'interface du service. L'implémentation utilise 3 repositories (un par table) et d'autres services. En pointillés : les exceptions remontent au `GlobalExceptionHandler`.

## 5. Diagrammes de séquence (un par fonctionnalité)

### 5.1 Déclarer une récolte (CREATE) — trace complète de bout en bout

```mermaid
sequenceDiagram
    autonumber
    actor A as Agriculteur
    participant P as HarvestRequestsPage
    participant S as HarvestRequestService (Angular)
    participant I as authInterceptor
    participant F as JwtAuthenticationFilter
    participant SC as SecurityConfig (règles)
    participant C as HarvestRequestController
    participant V as Bean Validation
    participant SI as HarvestRequestServiceImpl
    participant OR as OrchardRepository
    participant QR as QueueRepository
    participant HR as HarvestRequestRepository
    participant LR as LookupRepository
    participant DB as Cassandra

    A->>P: choisit verger, type PLANNED, jour + créneau 09:00, 1200 kg, clique « Envoyer »
    P->>P: submit() : form.markAllAsTouched(), form.invalid ? créneau choisi ?
    P->>S: create(request)
    S->>I: http.post("/api/harvest-requests", request)
    I->>F: ajoute Authorization: Bearer JWT et Accept-Language
    F->>F: jwtService.parse(token) → subject = farmerId, ROLE_FARMER
    F->>SC: POST /api/harvest-requests → hasRole("FARMER") ?
    SC->>C: autorisé
    C->>V: @Valid HarvestRequestSubmission
    alt champ invalide (ex. heure 20)
        V-->>A: 400 {"preferredHour": "message de l'erreur"} via GlobalExceptionHandler
    end
    C->>SI: create(farmerId, request)
    SI->>SI: validateUrgencyReason (URGENT ⇒ motif obligatoire)
    SI->>OR: findById(OrchardKey(farmerId, orchardId))
    OR->>DB: SELECT ... FROM orchards WHERE farmer_id=? AND id=?
    DB-->>SI: Orchard (sinon 404 « Verger introuvable »)
    SI->>SI: validatePreferredDate (pas dans le passé)
    SI->>QR: validateSlot → findByScope("ALL")
    QR->>DB: SELECT * FROM harvest_requests_queue WHERE scope='ALL'
    DB-->>SI: demandes existantes
    SI->>SI: créneau 09:00 du jour déjà pris ? passé ?
    SI->>SI: new HarvestRequest, apply(), applyExtendedReference(), status = PENDING
    SI->>HR: saveAndIndex → save(entity)
    HR->>DB: INSERT INTO harvest_requests ...
    SI->>QR: save(queueEntity(entity))
    QR->>DB: INSERT INTO harvest_requests_queue ...
    SI->>SI: tracker.requestSaved(null, saved) → événement « demande créée »
    SI->>LR: save(HarvestRequestLookup(id, farmerId))
    LR->>DB: INSERT INTO harvest_request_lookup ...
    SI-->>C: HarvestRequestResponse
    C-->>S: 201 Created + JSON
    S-->>P: next()
    P->>P: success.set("requests.sent"), cancelEdit(), load(), loadAvailability()
    P-->>A: message de succès + liste mise à jour
    Note over SI,DB: à la fin de la requête réussie, ActionScopeInterceptor<br/>envoie les notifications au responsable de collecte (05h)
```

**Comment lire ce schéma :** les numéros (`autonumber`) donnent l'ordre exact des étapes. Les étapes 1 à 4 se passent dans le navigateur ; 5 à 8 sont la sécurité ; 9 à 10 la validation automatique ; ensuite le service vérifie les règles métier, écrit dans **trois tables** et renvoie la réponse qui remonte jusqu'à l'écran.

### 5.2 Lister les demandes (READ)

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant P as HarvestRequestsPage
    participant C as HarvestRequestController
    participant SI as HarvestRequestServiceImpl
    participant DB as Cassandra

    U->>P: ouvre /harvest-requests
    P->>P: ngOnInit → load()
    alt isManager() = false (agriculteur)
        P->>C: GET /api/harvest-requests/my
        C->>SI: findMine(farmerId)
        SI->>DB: SELECT * FROM harvest_requests WHERE farmer_id=?
        SI-->>P: ses demandes, plus récentes d'abord
        P->>C: GET /api/orchards (pour la liste déroulante)
    else responsable de collecte
        P->>C: GET /api/harvest-requests?status=PENDING&type=URGENT
        C->>SI: findQueue(status, type)
        SI->>DB: SELECT * FROM harvest_requests_queue WHERE scope='ALL'
        SI->>SI: filtre statut/type, URGENT en premier puis par date
        SI-->>P: la file
    end
    P->>P: requests.set(liste) → @for affiche le tableau
```

**Comment lire ce schéma :** la **même page** sert aux deux rôles ; le signal `isManager()` choisit l'appel. Chaque rôle lit la table conçue pour sa question (partition de l'agriculteur, ou file globale).

### 5.3 Consulter les créneaux libres

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant P as HarvestRequestsPage
    participant C as HarvestRequestController
    participant SI as HarvestRequestServiceImpl
    participant DB as Cassandra

    A->>P: change de mois dans le calendrier
    P->>C: GET /api/harvest-requests/availability?month=2026-12
    C->>SI: availability(YearMonth.parse("2026-12"))
    SI->>DB: file des demandes (scope ALL)
    SI->>SI: garde les PLANNED non annulées/terminées du mois,<br/>compte pour chaque jour les heures 8..16 libres et non passées
    SI-->>P: [{date, freeSlots, totalSlots: 9, available}]
    A->>P: clique sur le 10/12
    P->>C: GET /api/harvest-requests/day-schedule?date=2026-12-10
    C->>SI: daySchedule(date, viewerId, manager?)
    SI-->>P: 9 créneaux : libre / passé / « à moi » / occupé (nom du verger visible seulement si à moi ou responsable)
```

**Comment lire ce schéma :** deux appels successifs : la vue « mois » puis la vue « jour ». Le serveur masque les détails des créneaux des autres agriculteurs (confidentialité).

### 5.4 Modifier une demande (UPDATE)

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant P as HarvestRequestsPage
    participant C as HarvestRequestController
    participant SI as HarvestRequestServiceImpl
    participant DB as Cassandra
    participant N as NotificationService

    A->>P: clique « Modifier » → edit(request) remplit le formulaire
    A->>P: change la quantité, clique « Enregistrer »
    P->>C: PUT /api/harvest-requests/{id}
    C->>SI: update(farmerId, id, request)
    SI->>DB: getOwned : findById(HarvestRequestKey(farmerId, id))
    SI->>SI: ensureEditable : statut PENDING/APPROVED/SCHEDULED<br/>et tournée ni démarrée, ni terminée, ni annulée
    alt plus modifiable
        SI-->>P: HarvestRequestNotEditableException → 400
    else modifiable
        SI->>SI: validations (verger, date, créneau en s'ignorant soi-même)
        SI->>DB: saveAndIndex (harvest_requests + queue)
        SI->>N: notifyTeamLeader(tourId, "Demande modifiée dans votre tournée")
        SI-->>P: 200 HarvestRequestResponse
    end
```

**Comment lire ce schéma :** la modification réutilise les mêmes contrôles que la création, plus `ensureEditable`. Si la demande est déjà dans une tournée planifiée, le chef d'équipe est prévenu.

### 5.5 Annuler une demande (« DELETE » logique)

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant P as HarvestRequestsPage
    participant C as HarvestRequestController
    participant SI as HarvestRequestServiceImpl
    participant TR as TourRepository
    participant TPW as TourProjectionWriter
    participant DB as Cassandra
    participant N as NotificationService

    A->>P: clique « Annuler » puis confirme (confirm())
    P->>C: PATCH /api/harvest-requests/{id}/cancel
    C->>SI: cancel(farmerId, id)
    SI->>SI: getOwned + ensureEditable
    SI->>SI: detachFromTour(entity)
    opt la demande est dans une tournée PLANNED
        SI->>TR: findById(tourId)
        SI->>SI: retire l'étape et renumérote les autres (stopOrder 1, 2, 3...)
        SI->>TPW: save(tour) → tours, tours_all, tours_by_team_leader
    end
    SI->>SI: tourId = null, status = CANCELLED
    SI->>DB: saveAndIndex
    SI->>N: notifyTeamLeader("Verger retiré de votre tournée")
    SI-->>P: 200 (la demande, statut CANCELLED)
```

**Comment lire ce schéma :** on ne supprime **jamais** la ligne : on passe le statut à `CANCELLED` (suppression **logique**), ce qui garde l'historique. Le bloc `opt` (optionnel) ne s'exécute que si la demande était déjà planifiée dans une tournée.

### 5.6 Valider ou refuser (responsable de collecte)

```mermaid
sequenceDiagram
    actor R as Responsable de collecte
    participant P as HarvestRequestsPage
    participant C as HarvestRequestController
    participant SI as HarvestRequestServiceImpl
    participant LR as LookupRepository
    participant DB as Cassandra
    participant N as NotificationService
    actor A as Agriculteur

    alt Valider
        R->>P: clique « Accepter »
        P->>C: PATCH /api/harvest-requests/{id}/approve
        C->>SI: approve(id)
        SI->>LR: findById(id) → farmerId
        SI->>DB: findById(HarvestRequestKey(farmerId, id))
        SI->>SI: statut doit être PENDING (sinon 400)
        SI->>DB: status = APPROVED → saveAndIndex
        SI->>N: notifyUser(farmerId, "Demande de récolte validée")
    else Refuser
        R->>P: clique « Refuser », saisit un motif (prompt())
        P->>C: PATCH /api/harvest-requests/{id}/reject {"reason": "..."}
        C->>SI: reject(id, reason)
        SI->>DB: status = CANCELLED, rejectionReason → saveAndIndex
        SI->>N: notifyUser(farmerId, "Demande de récolte refusée. Motif : ...")
    end
    N-->>A: notification en temps réel (WebSocket)
    SI-->>P: 200 → load()
```

**Comment lire ce schéma :** le responsable ne connaît que l'**id** de la demande, pas l'agriculteur. Or la table principale est partitionnée par agriculteur : on passe donc d'abord par la table d'index `harvest_request_lookup` pour retrouver le `farmerId`. C'est un exemple typique de conception Cassandra.

## 6. Explication pas à pas des méthodes importantes

### 6.1 Le DTO d'entrée `HarvestRequestSubmission`

```java
public record HarvestRequestSubmission(
        @NotNull UUID orchardId,
        @NotNull HarvestRequestType requestType,
        LocalDate preferredDate,
        @Min(8) @Max(16) Integer preferredHour,          // créneau 08:00 … 16:00-17:00
        @NotNull @Min(1) @Max(1000000) Integer estimatedQuantityKg,
        @Size(max = 1000) String notes,
        @Size(max = 1000) String urgencyReason) { }
```

Les règles **simples** (un champ seul) sont des annotations Bean Validation, vérifiées automatiquement grâce à `@Valid`. Les règles **qui dépendent de plusieurs champs** (« si URGENT alors motif obligatoire ») sont dans le service.

### 6.2 `HarvestRequestServiceImpl.create(farmerId, request)`

```java
validateUrgencyReason(request);                         // 1. URGENT ⇒ motif
Orchard orchard = getOrchard(farmerId, request.orchardId());   // 2. verger à lui (sinon 404)
validatePreferredDate(request);                         // 3. PLANNED ⇒ date ≥ aujourd'hui
validateSlot(request, null);                            // 4. créneau libre et non passé
HarvestRequest entity = new HarvestRequest();
entity.setKey(new HarvestRequestKey(farmerId, UUID.randomUUID()));   // 5. nouvelle clé
apply(entity, request);                                 // 6. copie les champs du DTO
applyExtendedReference(entity, orchard, farmerName(farmerId, null)); // 7. copie nom du verger, GPS…
entity.setStatus(HarvestRequestStatus.PENDING);         // 8. statut initial
entity = saveAndIndex(entity);                          // 9. écrit dans 2 tables + événement
lookupRepository.save(new HarvestRequestLookup(entity.getKey().getId(), farmerId)); // 10. index
return toResponse(entity);                              // 11. entité → DTO
```

À l'étape 6, `apply` met `preferredHour` à `null` si la demande est urgente, et `urgencyReason` à `null` si elle est planifiée : les données restent cohérentes avec le type.

### 6.3 `validateSlot(request, currentRequestId)`

- Ne s'applique qu'aux demandes `PLANNED`.
- Refuse un créneau **passé** (`isPast` : date passée, ou aujourd'hui et heure atteinte).
- Lit toutes les demandes qui **occupent** un créneau (`occupies` : planifiée, avec date et heure, ni annulée ni terminée) et refuse si une **autre** demande (`!= currentRequestId`) a la même heure ce jour-là.
- Le paramètre `currentRequestId` permet, lors d'une **modification**, de ne pas se considérer soi-même comme un conflit.

### 6.4 `saveAndIndex(entity)` — le point d'écriture unique

```java
HarvestRequest before = tracker.isTracking() && entity.getKey() != null
        ? harvestRequestRepository.findById(entity.getKey()).orElse(null) : null;   // état AVANT
HarvestRequest saved = harvestRequestRepository.save(entity);                        // table principale
queueRepository.save(queueEntity(saved));                                            // copie dans la file
tracker.requestSaved(before, saved);                                                 // compare avant/après
return saved;
```

Comme Cassandra n'a pas de transaction multi-tables, **toutes** les écritures (création, modification, validation, annulation, et aussi le module tournées) passent par cette méthode publique. Ainsi les deux tables restent synchronisées et le `BusinessEventTracker` voit **chaque** changement de statut (pour les notifications et le journal).

### 6.5 `ensureEditable(entity)`

Autorise la modification/annulation seulement si le statut est `PENDING`, `APPROVED` ou `SCHEDULED` **et** si la tournée associée n'est pas `IN_PROGRESS`, `COMPLETED` ou `CANCELLED`. Sinon : `HarvestRequestNotEditableException` → **400** avec le message « Modification/annulation impossible : la tournée a déjà démarré ou la demande est clôturée. »

Le frontend applique la **même règle** dans `canEdit(request)` pour cacher les boutons, mais c'est le backend qui fait foi.

### 6.6 `getByRequestId(requestId)`

```java
UUID farmerId = lookupRepository.findById(requestId)
        .orElseThrow(() -> new ResourceNotFoundException("Demande de récolte introuvable."))
        .getFarmerId();
return getOwned(farmerId, requestId);
```

Deux lectures par clé (rapides) au lieu d'un parcours de toute la table.

### 6.7 `findQueue(status, type)`

Lit la partition `"ALL"` de la file, filtre en Java selon les paramètres optionnels, puis trie : **urgentes d'abord**, puis **plus récentes d'abord**.

### 6.8 Côté Angular : `HarvestRequestsPage.submit()`

1. `form.markAllAsTouched()` affiche les erreurs de tous les champs ; si le formulaire est invalide ou déjà en cours d'envoi (`saving()`), on s'arrête.
2. Pour une demande planifiée, on vérifie qu'un jour **et** un créneau ont été choisis.
3. On construit l'objet `request` en mettant à `null` les champs qui ne correspondent pas au type.
4. `editingId()` dit si on crée (`service.create`) ou si on modifie (`service.update`).
5. `.pipe(finalize(...))` remet `saving` à `false` dans tous les cas ; `next` affiche le succès et recharge ; `error` affiche le message renvoyé par le serveur (`error.error.error`, c'est-à-dire le champ `error` du JSON produit par `GlobalExceptionHandler`), ou « serveur injoignable » si `status === 0`.

### 6.9 Mise à jour en temps réel

La page s'abonne aux notifications : quand une notification dont le type correspond à `LIVE_TYPES` (`HARVEST_REQUEST_*`, `TOUR_*`, `RECEIPT_*`…) arrive, la liste est rechargée. L'agriculteur voit donc sa demande passer à « Validée » sans rafraîchir la page.
