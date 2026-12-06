# 05f — Module Pressoirs et réceptions

## 1. Rôle fonctionnel

Le **pressoir** (ou moulin, *mill*) est l'usine qui transforme les olives en huile. Chaque tournée y livre sa récolte.

- Le **responsable du pressoir** (`MILL_MANAGER`) :
  - voit les tournées qui arrivent vers son pressoir ;
  - **réceptionne** une tournée : il saisit le **poids pesé**, la **qualité** (`EXCELLENT`, `GOOD`, `AVERAGE`, `POOR`) et l'**acidité** ; si la tournée était encore en cours, elle est **clôturée** automatiquement ;
  - fait évoluer la réception : `RECEIVED` (modifiable) → `VALIDATED` ou `REFUSED` → `CLOSED` (définitive) ;
  - annonce la **capacité disponible** restante du jour ;
  - peut **signaler un incident** sur une livraison.
- L'**administrateur** gère les **fiches** des pressoirs (créer, modifier, supprimer).
- Le **responsable de collecte** consulte capacités et réceptions (pour planifier).

## 2. Particularité : deux catalogues de pressoirs reliés

Il existe **deux** représentations d'un pressoir :
1. une ressource de catégorie `PRESSOIR` dans la table `resources` (utilisée par la **planification** des tournées : capacité journalière, coordonnées GPS) ;
2. une fiche dans la table `mills` (utilisée par les **réceptions** : capacité disponible, actif ou non).

[PressoirLinkService.java](../../oliveconnectBE/src/main/java/oliveconnectBE/service/impl/PressoirLinkService.java) les **synchronise** au démarrage et avant certaines lectures : chaque pressoir existe dans les deux tables **avec le même UUID**, si bien qu'une tournée vers le pressoir X est réceptionnée dans la fiche `mills` X. (C'est une source de complexité signalée dans le README.)

## 3. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `controller/MillController.java` | `/api/mills` : fiches, vue d'ensemble, capacité, résumé du jour |
| `controller/ReceiptController.java` | `/api/receipts` : enregistrer une réception, lister par pressoir/jour ou par tournée, mettre à jour, tournées « réceptionnables » |
| `controller/TourController.java` *(partagé)* | `PATCH /api/tours/{id}/pressoir-reception` : réception d'une tournée depuis la vue d'ensemble |
| `controller/IncidentController.java` *(partagé)* | `POST /api/incidents` : incident signalé par le pressoir |
| `service/interfaces/MillService.java` + `impl/MillServiceImpl.java` | CRUD des fiches, capacité, résumé journalier par qualité |
| `service/interfaces/ReceiptService.java` + `impl/ReceiptServiceImpl.java` | Enregistrer / modifier une réception, mettre à jour la capacité, clôturer la tournée, notifier |
| `service/impl/PressoirLinkService.java` | Synchronise `resources` (PRESSOIR) et `mills` |
| `service/impl/PressoirCatalogInitializer.java` | Crée le catalogue initial de pressoirs s'il est vide |
| `dao/MillRepository.java`, `ReceiptByMillDayRepository.java`, `ReceiptByTourRepository.java` | Tables `mills`, `receipts_by_mill_day`, `receipts_by_tour` |
| `entities/Mill.java` | Fiche du pressoir |
| `entities/ReceiptByMillDay.java` + `ReceiptByMillDayKey.java` | Réception rangée par (pressoir, jour) |
| `entities/ReceiptByTour.java` + `ReceiptByTourKey.java` | La même réception rangée par tournée |
| `entities/enums/ReceiptQuality.java`, `ReceiptStatus.java` | Qualité et cycle de vie |
| `mapper/MillMapper.java`, `ReceiptMapper.java` | Conversions |
| `dto/MillRequest/Response`, `MillCapacityRequest`, `MillDaySummary`, `ReceiptRequest/Response`, `ReceivableTourResponse`, `ReceivableBenneResponse`, `PressoirDtos` | Entrées/sorties |
| `config/ResourceRoles.java` | `MILL_MANAGE`, `MILL_OPERATE`, `MILL_READ` |
| `config/ResourceTime.java` | Fuseau `Africa/Tunis` pour découper les réceptions par jour |

### Frontend

| Fichier | Rôle |
|---|---|
| `pages/pressoirs/pressoirs-page.*` | Vue d'ensemble : chaque pressoir, ses tournées, réception, incidents |
| `pages/mill/mill-page.*` | Fiche d'un pressoir : capacité, réception manuelle, résumé du jour, gestion des fiches |
| `services/mill.service.ts` | `/api/mills`, réception de tournée, mise à jour d'une réception |
| `services/receipt.service.ts` | `/api/receipts` |
| `models/mill.model.ts` | Types `Mill`, `PressoirOverview`, `Receipt`… |

## 4. Schéma des liens entre fichiers

```mermaid
flowchart LR
    PP["pressoirs-page"] --> MS["mill.service"]
    MP["mill-page"] --> MS
    MP --> RS["receipt.service"]
    MS -->|"/api/mills"| MC["MillController"]
    MS -->|"/api/tours/{id}/pressoir-reception"| TC["TourController"]
    MS -->|"/api/receipts/by-tour/{id}"| RC["ReceiptController"]
    RS -->|"/api/receipts"| RC
    MC --> MSI["MillServiceImpl"]
    MC --> RSI["ReceiptServiceImpl"]
    TC --> RSI
    RC --> RSI
    RSI --> PLS["PressoirLinkService"]
    RSI --> TSI["TourServiceImpl<br/>(completeAtMill)"]
    PLS --> RST["ResourceStore"] --> T0[("resources (PRESSOIR)")]
    MSI --> MR["MillRepository"] --> T1[("mills")]
    RSI --> MR
    RSI --> R2["ReceiptByMillDayRepository"] --> T2[("receipts_by_mill_day")]
    RSI --> R3["ReceiptByTourRepository"] --> T3[("receipts_by_tour")]
```

**Comment lire ce schéma :** une réception est écrite dans **deux** tables (par pressoir/jour et par tournée) et met à jour la fiche `mills`. `PressoirLinkService` garde le lien avec la catégorie `PRESSOIR` de `resources`.

## 5. Diagrammes de séquence

### 5.1 Réceptionner une tournée

```mermaid
sequenceDiagram
    actor M as Responsable du pressoir
    participant PP as PressoirsPage
    participant TC as TourController
    participant RSI as ReceiptServiceImpl
    participant DB as Cassandra
    participant TSI as TourServiceImpl
    participant N as NotificationService

    M->>PP: ouvre /pressoirs
    PP->>DB: GET /api/mills/overview (via MillController → pressoirOverview)
    M->>PP: « Réceptionner » une tournée, saisit poids, qualité, acidité, capacité restante
    PP->>TC: PATCH /api/tours/{id}/pressoir-reception
    TC->>RSI: receiveTour(tourId, request, millManagerId)
    RSI->>RSI: tournée IN_PROGRESS ou COMPLETED ? pressoir défini ? pas déjà réceptionnée ?
    RSI->>RSI: store(...)
    RSI->>DB: INSERT receipts_by_mill_day
    RSI->>DB: INSERT receipts_by_tour
    RSI->>DB: mills.available_capacity_kg -= poids (jamais < 0)
    opt la tournée était encore IN_PROGRESS
        RSI->>TSI: completeAtMill(tourId, kg, notes) → tournée et demandes COMPLETED
    end
    RSI->>N: agriculteurs « Olives réceptionnées au pressoir », chef d'équipe « Livraison réceptionnée »
    RSI-->>PP: ReceiptResponse
```

**Comment lire ce schéma :** une seule action du pressoir enchaîne plusieurs effets : 2 écritures de réception, mise à jour de la capacité, clôture éventuelle de la tournée et notifications. Le bloc `opt` ne s'exécute que si le chef d'équipe n'avait pas encore clôturé.

### 5.2 Valider, refuser ou clôturer une réception

```mermaid
sequenceDiagram
    actor M as Responsable du pressoir
    participant PP as PressoirsPage
    participant RC as ReceiptController
    participant RSI as ReceiptServiceImpl
    participant DB as Cassandra

    M->>PP: choisit une action : UPDATE (corriger), VALIDATE, REFUSE (avec motif) ou CLOSE
    PP->>RC: PATCH /api/receipts/by-tour/{tourId} (ReceiptUpdateRequest avec action)
    RC->>RSI: updateTourReceipt(tourId, request, actorId)
    RSI->>DB: findByTour(tourId) (sinon 404)
    RSI->>RSI: déjà CLOSED ? → 400. switch(action) :<br/>VALIDATE, REFUSE (motif obligatoire),<br/>CLOSE seulement après VALIDATED ou REFUSED
    RSI->>DB: met à jour receipts_by_tour puis syncMillDay (receipts_by_mill_day)
    RSI->>DB: si le poids change : ajuste la capacité du pressoir
    RSI-->>PP: ReceiptResponse
```

**Comment lire ce schéma :** comme la réception existe dans deux tables, toute modification doit être appliquée aux deux.

### 5.3 Annoncer la capacité disponible

```mermaid
sequenceDiagram
    actor M as Responsable du pressoir
    participant MP as MillPage
    participant MC as MillController
    participant MSI as MillServiceImpl
    participant DB as Cassandra

    M->>MP: saisit la capacité restante (kg)
    MP->>MC: PUT /api/mills/{id}/capacity {availableCapacityKg}
    MC->>MC: @PreAuthorize(MILL_OPERATE) : MILL_MANAGER uniquement
    MC->>MSI: updateCapacity(id, request)
    MSI->>DB: save(mill)
    MSI->>MSI: @CacheEvict statistiques
    MSI-->>MP: MillResponse
```

**Comment lire ce schéma :** même un administrateur ne peut pas annoncer la capacité : c'est une information opérationnelle réservée au pressoir (`MILL_OPERATE`).

### 5.4 Gérer les fiches des pressoirs (CRUD admin)

```mermaid
sequenceDiagram
    actor Ad as Admin
    participant MP as MillPage
    participant MC as MillController
    participant MSI as MillServiceImpl
    participant DB as Cassandra

    Ad->>MP: crée une fiche (nom, lieu, capacité journalière)
    MP->>MC: POST /api/mills (@PreAuthorize MILL_MANAGE)
    MC->>MSI: create(request) (après @Valid MillRequest)
    MSI->>DB: INSERT INTO mills
    MC-->>MP: 201 Created
    Ad->>MP: modifie / supprime
    MP->>MC: PUT /api/mills/{id} ou DELETE /api/mills/{id}
    MC->>MSI: update(...) / delete(id)
    MC-->>MP: 200 / 204
```

**Comment lire ce schéma :** un CRUD classique, protégé par `MILL_MANAGE` (admin et responsable du pressoir).

## 6. Explication des méthodes importantes

### `ReceiptServiceImpl.store(request, receivedBy)` (privée)

1. Charge la fiche `Mill` (404 si absente), refuse si elle est **inactive**.
2. Génère `receiptId` et `receivedAt` ; calcule le **jour** dans le fuseau de la coopérative (`ResourceTime.ZONE`).
3. Écrit la réception dans `receipts_by_mill_day` (clé de partition **composée** `(mill_id, receipt_day)`) et, si une tournée est liée, dans `receipts_by_tour`.
4. Diminue la capacité disponible : `Math.max(0, capacité - poids)`.

### `ReceiptServiceImpl.receiveTour(...)`

Ajoute à `store` les contrôles propres à une tournée (statut, pressoir de destination, pas de double réception), la clôture éventuelle de la tournée (`tourService.completeAtMill`), l'éventuelle capacité annoncée en même temps, un **seul** événement métier (`tracker.receiptRecorded`) et les notifications.

### `ReceiptByTour.deliveryValidated()`

Méthode métier **dans l'entité** : une livraison est considérée validée si son statut est `VALIDATED`, ou `CLOSED` sans motif de refus. `effectiveStatus()` traite une ancienne réception sans statut comme `RECEIVED` (compatibilité avec les données historiques).

### `MillServiceImpl.summary(id, date)` → `MillDaySummary`

Lit la partition `(mill_id, jour)` et calcule le total reçu et la répartition par qualité (`EnumMap<ReceiptQuality, ...>`).
