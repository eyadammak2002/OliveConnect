# 05e — Module Ressources logistiques (tracteurs, bennes, ouvriers, matériel)

## 1. Rôle fonctionnel

Le **responsable logistique** (et l'administrateur) gère le parc de la coopérative :

| Ressource | Ce qu'on enregistre | URL front | URL API |
|---|---|---|---|
| **Tracteur** | Matricule, marque, modèle, puissance, disponibilité | `/resources/tractors` | `/api/tractors` |
| **Benne** (remorque) | Référence, type, capacité (tonnes), immatriculation, disponibilité | `/resources/bennes` | `/api/bennes` |
| **Ouvrier** saisonnier | Nom, téléphone, spécialité, disponibilité | `/resources/workers` | `/api/workers` |
| **Matériel** | Type (filet `NET` ou vibreur `SHAKER`), nom, quantité, seuil de stock bas | `/resources/equipment` | `/api/equipment` (+ réapprovisionner) |

Le **responsable de collecte** peut **consulter** ces ressources (pour planifier les tournées) mais pas les modifier.

C'est le **CRUD le plus simple** du projet : il est idéal pour réviser les bases (Controller → Service → Mapper → Repository).

## 2. Particularité : une seule table pour 5 types (table polymorphe)

Au lieu d'une table par type, **toutes** les ressources sont dans la table `resources` :

```java
@Table("resources")
@Data
@NoArgsConstructor
public class Resource {
    @PrimaryKey private ResourceKey key;                    // (category, id)
    @Column("name_or_matricule") private String nameOrMatricule;
    @Indexed private String status;                         // AVAILABLE, IN_TOUR, MAINTENANCE, UNAVAILABLE
    private Map<String, String> attributes = new HashMap<>();   // attributs propres au type
    @Column("created_at") private Instant createdAt;
}
```

- La **clé de partition** est la **catégorie** (`TRACTOR`, `BENNE`, `WORKER`, `EQUIPMENT`, `PRESSOIR`) : « toutes les bennes » = une seule partition.
- Les champs spécifiques (capacité d'une benne, puissance d'un tracteur, téléphone d'un ouvrier) sont rangés dans la **map `attributes`**, avec des noms définis une fois dans `ResourceAttributes` (`CAPACITY_TONS = "capacityTons"`, `POWER_HP = "powerHp"`…).
- Ce sont les **mappers** qui font le pont entre cette table générique et des DTO bien typés (`BenneResponse`, `TractorResponse`…). Le frontend ne voit donc jamais la map.

> Analogie : un seul grand entrepôt avec des rayons étiquetés « tracteurs », « bennes »… Chaque objet a une **fiche** commune (nom, statut) et une **pochette** (la map) pour ses caractéristiques propres.

## 3. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `controller/TractorController.java`, `BenneController.java`, `WorkerController.java`, `EquipmentController.java` | Un controller CRUD par type ; écriture `ResourceRoles.MANAGE`, lecture `ResourceRoles.READ` |
| `config/ResourceRoles.java` | Les expressions de rôles en **un seul endroit** (`MANAGE`, `READ`, `ASSIGN`, `MILL_*`) |
| `config/ResourcesMethodSecurityConfig.java` | `@EnableMethodSecurity` : active `@PreAuthorize` |
| `service/interfaces/TractorService.java`, `BenneService.java`, `WorkerService.java`, `EquipmentService.java` | Contrats |
| `service/impl/TractorServiceImpl.java`, `BenneServiceImpl.java`, `WorkerServiceImpl.java`, `EquipmentServiceImpl.java` | Logique (courte) de chaque type |
| `service/impl/ResourceStore.java` | **Point d'accès commun** à la table `resources` (lecture par catégorie, création, sauvegarde avec suivi des changements, suppression) |
| `mapper/TractorMapper.java`, `BenneMapper.java`, `WorkerMapper.java`, `EquipmentMapper.java` | DTO ⇄ `Resource` (remplissent et lisent la map `attributes`) |
| `mapper/ResourceStatusMapper.java` | Convertit le booléen `available` de l'API en statut texte (`AVAILABLE` / `UNAVAILABLE`) |
| `dao/ResourceRepository.java` | `findByCategory`, `findByCategoryAndStatus` |
| `entities/Resource.java`, `ResourceKey.java`, `ResourceAttributes.java` | Ligne, clé, noms des attributs |
| `entities/enums/ResourceCategory.java`, `EquipmentType.java` | Catégories, types de matériel |
| `dto/TractorRequest/Response`, `BenneRequest/Response`, `WorkerRequest/Response`, `EquipmentRequest/Response`, `EquipmentRestockRequest` | Entrées/sorties typées |
| `service/impl/PressoirCatalogInitializer.java` | Crée le catalogue initial des pressoirs (catégorie `PRESSOIR`) s'il est vide |

### Frontend

| Fichier | Rôle |
|---|---|
| `pages/resources/resources.routes.ts` | Routes enfants : `workers`, `tractors`, `bennes`, `equipment` (chargées à la demande) |
| `pages/resources/tractors-page.*`, `bennes-page.*`, `workers-page.*`, `equipment-page.*` | Une page liste + formulaire par type |
| `pages/resources/resources-shared.css` | Style commun |
| `services/tractor.service.ts`, `benne.service.ts`, `worker.service.ts`, `equipment.service.ts` | Appels HTTP |
| `models/tractor.model.ts`, `benne.model.ts`, `worker.model.ts`, `equipment.model.ts` | Types |

## 4. Schéma des liens entre fichiers (exemple des bennes, identique pour les 4 types)

```mermaid
flowchart LR
    RR["resources.routes.ts"] --> BP["BennesPage"]
    BP --> BS["benne.service.ts"]
    BS -->|"/api/bennes"| BC["BenneController<br/>@PreAuthorize(ResourceRoles.*)"]
    BC -->|"@Valid"| DTO["BenneRequest"]
    BC --> BSI["BenneServiceImpl"]
    BSI --> BM["BenneMapper"]
    BM --> RSM["ResourceStatusMapper"]
    BSI --> RS["ResourceStore"]
    RS --> RR2["ResourceRepository"]
    RS --> TRK["BusinessEventTracker"]
    RR2 --> E["Resource<br/>(category = BENNE)"]
    E --> T[("resources")]
```

**Comment lire ce schéma :** remplace « Benne » par « Tractor », « Worker » ou « Equipment » : le chemin est le même. Tous les types partagent `ResourceStore`, `ResourceRepository` et la table `resources`.

## 5. Diagrammes de séquence (CRUD des bennes)

### 5.1 Ajouter une benne

```mermaid
sequenceDiagram
    actor L as Responsable logistique
    participant BP as BennesPage
    participant BS as benne.service
    participant BC as BenneController
    participant BSI as BenneServiceImpl
    participant BM as BenneMapper
    participant RS as ResourceStore
    participant DB as Cassandra

    L->>BP: remplit référence, type, capacité, clique « Ajouter »
    BP->>BP: submit() : form.invalid ? → markAllAsTouched
    BP->>BS: create(request)
    BS->>BC: POST /api/bennes
    BC->>BC: @PreAuthorize(MANAGE) : ADMIN ou LOGISTICS_MANAGER ?
    alt rôle refusé
        BC-->>BP: 403 Forbidden
    end
    BC->>BC: @Valid BenneRequest (@NotBlank, @Pattern type, @Positive capacité)
    BC->>BSI: create(request)
    BSI->>BM: toEntity(request)
    BM->>BM: new Resource(BENNE, UUID.randomUUID()), status, attributs type / capacityTons / registrationNumber
    BSI->>RS: create(resource)
    RS->>DB: INSERT INTO resources (category='BENNE', id, ...)
    RS->>RS: tracker.resourceSaved(null, saved)
    BSI->>BM: toResponse(saved)
    BC-->>BS: 201 Created + BenneResponse
    BS-->>BP: next → message « ajoutée », loadBennes()
```

**Comment lire ce schéma :** deux contrôles automatiques avant le service : le **rôle** (`@PreAuthorize`) puis les **données** (`@Valid`). Le mapper construit l'entité générique `Resource` à partir du DTO typé.

### 5.2 Lister les bennes

```mermaid
sequenceDiagram
    actor U as Logistique ou Collecte
    participant BP as BennesPage
    participant BC as BenneController
    participant BSI as BenneServiceImpl
    participant RS as ResourceStore
    participant DB as Cassandra

    U->>BP: ouvre /resources/bennes → ngOnInit → loadBennes()
    BP->>BC: GET /api/bennes
    BC->>BC: @PreAuthorize(READ) : + COLLECTION_MANAGER autorisé
    BC->>BSI: findAll(available = null)
    BSI->>RS: findAll(BENNE, null)
    RS->>DB: SELECT * FROM resources WHERE category='BENNE'
    BSI->>BSI: tri par référence, toResponse pour chacune
    BSI-->>BP: liste de BenneResponse
```

**Comment lire ce schéma :** le paramètre facultatif `?available=true` ferait lire `findByCategoryAndStatus(BENNE, AVAILABLE)`, qui utilise l'index secondaire sur `status`.

### 5.3 Modifier / supprimer une benne

```mermaid
sequenceDiagram
    actor L as Responsable logistique
    participant BP as BennesPage
    participant BC as BenneController
    participant BSI as BenneServiceImpl
    participant RS as ResourceStore
    participant DB as Cassandra

    L->>BP: « Modifier » → editBenne() remplit le formulaire, puis « Enregistrer »
    BP->>BC: PUT /api/bennes/{id}
    BC->>BSI: update(id, request)
    BSI->>RS: getOrThrow(BENNE, id) (sinon 404 « Benne introuvable »)
    BSI->>BSI: benneMapper.apply(benne, request)
    BSI->>RS: save(benne) → relit l'état avant, écrit, signale le changement
    RS->>DB: INSERT (upsert) INTO resources ...
    BC-->>BP: 200 BenneResponse
    L->>BP: « Supprimer » + confirm()
    BP->>BC: DELETE /api/bennes/{id}
    BC->>BSI: delete(id)
    BSI->>RS: delete(getOrThrow(BENNE, id))
    RS->>DB: DELETE FROM resources WHERE category='BENNE' AND id=?
    BC-->>BP: 204 No Content
```

**Comment lire ce schéma :** deux actions indépendantes à la suite. `getOrThrow` garantit un 404 propre si l'id n'existe pas.

### 5.4 Réapprovisionner du matériel

```mermaid
sequenceDiagram
    actor L as Responsable logistique
    participant EP as EquipmentPage
    participant EC as EquipmentController
    participant ESI as EquipmentServiceImpl
    participant EM as EquipmentMapper
    participant RS as ResourceStore

    L->>EP: saisit la quantité reçue (ex. 20 filets)
    EP->>EC: POST /api/equipment/{id}/restock {quantity: 20}
    EC->>ESI: restock(id, request)
    ESI->>EM: restock(equipment, 20) → quantity += 20, lastRestockedAt = maintenant
    ESI->>RS: save(equipment)
    ESI-->>EP: EquipmentResponse (avec lowStock = quantité ≤ seuil)
```

**Comment lire ce schéma :** une action métier (« réapprovisionner ») est exposée comme un `POST` sur une sous-ressource `/restock`, plutôt que de laisser le client calculer la nouvelle quantité lui-même.

## 6. Explication des méthodes importantes

### `ResourceRoles` + `@PreAuthorize`

```java
public static final String MANAGE = "hasAnyRole('ADMIN','LOGISTICS_MANAGER')";
public static final String READ   = "hasAnyRole('ADMIN','LOGISTICS_MANAGER','COLLECTION_MANAGER')";
```

```java
@RestController
@RequestMapping("/api/bennes")
@PreAuthorize(ResourceRoles.MANAGE)          // par défaut, toutes les méthodes : gestion
public class BenneController {
    @GetMapping
    @PreAuthorize(ResourceRoles.READ)          // la lecture est plus ouverte
    public List<BenneResponse> findAll(@RequestParam(required = false) Boolean available) { ... }
}
```

L'annotation sur la **classe** s'applique à toutes les méthodes ; une annotation sur une **méthode** la remplace. Les rôles sont des **constantes** : si l'équipe change les droits, on ne modifie qu'un fichier.

### `ResourceStore.save(resource)`

```java
Resource before = tracker.isTracking() && resource.getKey() != null
        ? repository.findById(resource.getKey()).map(ResourceStore::copy).orElse(null) : null;
Resource saved = repository.save(resource);
tracker.resourceSaved(before, saved);
```

Relit l'état **avant** modification pour que le `BusinessEventTracker` puisse détecter, par exemple, qu'un tracteur est passé « indisponible » et prévenir le responsable de collecte.

### `BenneMapper.toEntity / apply / toResponse`

- `toEntity` crée une `Resource` de catégorie `BENNE` avec un nouvel UUID, puis appelle `apply`.
- `apply` copie référence, type, capacité et immatriculation dans `nameOrMatricule` et la map `attributes` (`putAttribute` supprime la clé si la valeur est `null`).
- `toResponse` fait l'inverse : relit la map et convertit `capacityTons` en `Double`.

### Côté Angular : `BennesPage.submit()`

Construit un `BenneRequest` depuis le formulaire réactif, puis appelle `update` si `editingId` est défini, sinon `create`. En cas de succès : message, réinitialisation du formulaire, rechargement de la liste. Remarque : cette page utilise des **propriétés simples** (`this.saving = true`) et l'injection **par constructeur**, alors que d'autres pages utilisent des **signals** et `inject()`. Les deux styles fonctionnent ; c'est une différence d'auteur.
