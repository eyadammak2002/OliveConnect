# 05b — Module Vergers, carte interactive, variétés et page publique

## 1. Rôle fonctionnel

- L'**agriculteur** enregistre ses **vergers** (nom, gouvernorat, délégation, adresse, position GPS choisie sur une carte, surface, variétés d'olives, nombre d'arbres, statut, maturité). Il peut les lister, modifier, supprimer.
- La **carte interactive** (`/orchard-map`) affiche les vergers avec une couleur selon la **maturité** : l'agriculteur voit les siens, les autres rôles voient tous les vergers.
- L'**administrateur** gère le **catalogue des variétés d'olives** (Chemlali, Chetoui…) : un agriculteur ne peut choisir qu'une variété **active** du catalogue.
- Le **visiteur** (non connecté) voit sur la page d'accueil une carte publique des vergers avec une **position arrondie** (~1 km) et des chiffres clés.

## 2. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `controller/OrchardController.java` | CRUD des vergers de l'agriculteur connecté (`/api/orchards`) |
| `controller/OrchardMapController.java` | Carte, détail, statistiques et recherche (`/api/orchards/map`) |
| `controller/OliveVarietyController.java` | Catalogue des variétés (`/api/olive-varieties`) |
| `controller/PublicController.java` | Données publiques sans connexion (`/api/public/orchards`, `/api/public/stats`) |
| `service/interfaces/OrchardService.java` + `impl/OrchardServiceImpl.java` | Logique des vergers (création, contrôle de propriété, variétés, cache public) |
| `service/interfaces/OrchardMapService.java` + `impl/OrchardMapServiceImpl.java` | Vue « carte » selon le rôle, statistiques de maturité |
| `service/interfaces/OliveVarietyService.java` + `impl/OliveVarietyServiceImpl.java` | Catalogue des variétés, conversion id → libellé |
| `service/impl/OliveVarietyCatalogInitializer.java` | Crée le catalogue initial des variétés au démarrage s'il est vide |
| `service/impl/PublicStatsService.java` | Chiffres clés de la page d'accueil (mis en cache) |
| `dao/OrchardRepository.java` | Table `orchards` (`findByFarmerId`, `countByFarmerId`) |
| `dao/OliveVarietyRepository.java` | Table `olive_varieties` |
| `entities/Orchard.java`, `OrchardKey.java` | Ligne et clé composée (`farmer_id`, `id`) |
| `entities/OliveVariety.java` | Une variété (libellé, active ou non) |
| `entities/udt/AlertSummary.java` | Résumé d'alerte stocké dans le verger (`recent_alerts`) |
| `entities/enums/OrchardStatus.java`, `MaturityStatus.java` | Statut du verger, niveau de maturité |
| `dto/OrchardRequest.java`, `OrchardResponse.java`, `OrchardSummaryResponse.java` | Entrée/sortie des vergers (résumé pour le tableau de bord) |
| `dto/OrchardMapDTO.java`, `OrchardMapStatisticsDTO.java` | Données de carte et compteurs |
| `dto/PublicOrchardResponse.java`, `PublicStatsResponse.java` | Données publiques (sans identifiant ni position exacte) |
| `dto/OliveVarietyRequest.java`, `OliveVarietyResponse.java` | Catalogue |
| `exception/DuplicateOliveVarietyException.java` (409), `InvalidOliveVarietyException.java` (400) | Variété en double ou inconnue |

### Frontend

| Fichier | Rôle |
|---|---|
| `pages/orchards/orchards-page.*` | Liste + formulaire de verger (création / modification / suppression) |
| `components/location-picker/location-picker.ts` | Carte Leaflet où l'on clique pour choisir la position |
| `components/olive-map/olive-map.ts` | Fonctions communes de création de carte et de marqueurs colorés |
| `pages/orchard-map/orchard-map-page.*` | Carte interactive de tous les rôles |
| `pages/olive-varieties/olive-varieties-page.*` | Écran admin du catalogue |
| `pages/public/public-home-page.*` | Page d'accueil publique (carte + chiffres) |
| `services/orchard.service.ts`, `orchard-map.service.ts`, `olive-variety.service.ts`, `public.service.ts` | Appels HTTP correspondants |
| `models/orchard.model.ts`, `orchard-map.model.ts`, `olive-variety.model.ts`, `public-orchard.model.ts` | Types TypeScript |
| `styles/olive-map.css` | Style commun des cartes |

## 3. Schéma des liens entre fichiers

```mermaid
flowchart LR
    subgraph Angular
      OP["orchards-page"] --> OS["orchard.service"]
      OP --> LP["location-picker"] --> OMH["olive-map.ts"]
      OP --> OVS["olive-variety.service"]
      MP["orchard-map-page"] --> OMS["orchard-map.service"]
      MP --> OMH
      VP["olive-varieties-page"] --> OVS
      PH["public-home-page"] --> PS["public.service"]
    end
    OS -->|"/api/orchards"| OC["OrchardController"]
    OMS -->|"/api/orchards/map"| OMC["OrchardMapController"]
    OVS -->|"/api/olive-varieties"| OVC["OliveVarietyController"]
    PS -->|"/api/public"| PC["PublicController"]
    OC --> OSI["OrchardServiceImpl"]
    PC --> OSI
    PC --> PSS["PublicStatsService"]
    OMC --> OMSI["OrchardMapServiceImpl"]
    OVC --> OVSI["OliveVarietyServiceImpl"]
    OSI --> OVSI
    OSI --> OR["OrchardRepository"]
    OMSI --> OR
    OR --> T1[("orchards")]
    OVSI --> OVR["OliveVarietyRepository"] --> T2[("olive_varieties")]
    OSI -. "@Cacheable / @CacheEvict" .-> R[("Redis")]
```

**Comment lire ce schéma :** de gauche à droite, une page Angular appelle son service, qui appelle un endpoint, puis Controller → Service → Repository → table. `OrchardServiceImpl` utilise aussi le service des variétés pour transformer les identifiants choisis en libellés.

## 4. Diagrammes de séquence

### 4.1 Ajouter un verger

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant OP as OrchardsPage
    participant LP as LocationPicker
    participant OS as orchard.service
    participant OC as OrchardController
    participant OSI as OrchardServiceImpl
    participant OVS as OliveVarietyServiceImpl
    participant OR as OrchardRepository
    participant DB as Cassandra

    A->>LP: clique sur la carte
    LP-->>OP: (positionChange) {latitude, longitude}
    A->>OP: remplit le formulaire, clique « Enregistrer »
    OP->>OP: arrondit surface (2 décimales) et nombre d'arbres
    OP->>OS: create(request)
    OS->>OC: POST /api/orchards (JWT ROLE_FARMER)
    OC->>OC: @Valid OrchardRequest (latitude -90..90, area ≥ 0.01, ...)
    OC->>OSI: create(farmerId du JWT, request)
    OSI->>OVS: resolveActiveLabels(ids des variétés)
    OVS-->>OSI: ["Chemlali", "Chetoui"] ou erreur si inactive
    OSI->>OSI: new OrchardKey(farmerId, UUID.randomUUID()), dates, nom de l'agriculteur
    OSI->>OR: save(orchard)
    OR->>DB: INSERT INTO orchards ...
    OSI->>OSI: @CacheEvict vide les caches publics et admin
    OSI-->>OC: OrchardResponse
    OC-->>OS: 201 Created
    OS-->>OP: next → recharge la liste
```

**Comment lire ce schéma :** l'enfant `LocationPicker` renvoie la position au parent par un `output`. Ensuite la requête suit le chemin classique jusqu'à Cassandra. Le `farmerId` vient **du jeton**, jamais du formulaire : un agriculteur ne peut pas créer un verger au nom d'un autre.

### 4.2 Lister, modifier et supprimer ses vergers

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant OP as OrchardsPage
    participant OC as OrchardController
    participant OSI as OrchardServiceImpl
    participant DB as Cassandra

    A->>OP: ouvre /orchards
    OP->>OC: GET /api/orchards
    OC->>OSI: findMine(farmerId)
    OSI->>DB: SELECT * FROM orchards WHERE farmer_id=?
    OSI-->>OP: liste triée (plus récent d'abord)
    A->>OP: modifie un verger
    OP->>OC: PUT /api/orchards/{id}
    OC->>OSI: update(farmerId, id, request)
    OSI->>DB: findById(OrchardKey(farmerId, id))
    alt pas trouvé (verger d'un autre ou inexistant)
        OSI-->>OP: ResourceNotFoundException → 404
    else trouvé
        OSI->>DB: save(orchard modifié)
        OSI-->>OP: 200 OrchardResponse
    end
    A->>OP: supprime un verger
    OP->>OC: DELETE /api/orchards/{id}
    OC->>OSI: delete(farmerId, id)
    OSI->>DB: DELETE FROM orchards WHERE farmer_id=? AND id=?
    OC-->>OP: 204 No Content
```

**Comment lire ce schéma :** la clé contient `farmerId` ; chercher un verger avec **son propre** `farmerId` suffit donc à vérifier qu'il lui appartient.

### 4.3 Afficher la carte interactive

```mermaid
sequenceDiagram
    actor U as Utilisateur (tout rôle)
    participant MP as OrchardMapPage
    participant OMC as OrchardMapController
    participant OMS as OrchardMapServiceImpl
    participant DB as Cassandra

    U->>MP: ouvre /orchard-map
    MP->>OMC: GET /api/orchards/map
    OMC->>OMS: findMap(userId, rôle du JWT)
    alt rôle = FARMER
        OMS->>DB: SELECT ... WHERE farmer_id=? (ses vergers)
    else autre rôle autorisé
        OMS->>DB: SELECT * FROM orchards (tous)
    end
    OMS-->>MP: liste d'OrchardMapDTO
    MP->>MP: crée la carte Leaflet, un marqueur coloré par maturité
```

**Comment lire ce schéma :** le même endpoint renvoie un contenu différent selon le rôle lu dans le jeton (bloc `alt`).

### 4.4 Page publique (visiteur)

```mermaid
sequenceDiagram
    actor V as Visiteur
    participant PH as PublicHomePage
    participant PC as PublicController
    participant OSI as OrchardServiceImpl
    participant R as Redis
    participant DB as Cassandra

    V->>PH: ouvre la page d'accueil
    PH->>PC: GET /api/public/orchards (aucun jeton)
    PC->>OSI: findPublic()
    OSI->>R: cache "publicOrchards" présent ?
    alt présent
        R-->>OSI: liste en cache
    else absent
        OSI->>DB: SELECT * FROM orchards
        OSI->>OSI: retire les INACTIVE, arrondit lat/long à 2 décimales
        OSI->>R: met en cache
    end
    OSI-->>PH: PublicOrchardResponse (nom, région, maturité, position approximative)
```

**Comment lire ce schéma :** le cache évite de relire toute la table à chaque visite ; il est vidé (`@CacheEvict`) dès qu'un verger change.

### 4.5 Gérer le catalogue des variétés (admin)

```mermaid
sequenceDiagram
    actor Ad as Admin
    participant VP as OliveVarietiesPage
    participant OVC as OliveVarietyController
    participant OVS as OliveVarietyServiceImpl
    participant DB as Cassandra

    Ad->>VP: ajoute « Zalmati »
    VP->>OVC: POST /api/olive-varieties {label, active}
    OVC->>OVS: create(request)
    OVS->>DB: ensureUniqueLabel : libellé déjà présent ? (findAll)
    alt doublon (comparaison sans majuscules ni accents)
        OVS-->>VP: DuplicateOliveVarietyException → 409
    else nouveau
        OVS->>DB: save(OliveVariety)
        OVS->>OVS: @CacheEvict olive-varieties
        OVC-->>VP: 201 Created
    end
    Ad->>VP: désactive une variété
    VP->>OVC: PUT /api/olive-varieties/{id} {label, active=false}
    OVC->>OVS: update(id, request)
```

**Comment lire ce schéma :** une variété n'est jamais supprimée, seulement désactivée, pour ne pas casser les vergers qui l'utilisent déjà.

## 5. Explication des méthodes importantes

### `OrchardServiceImpl.apply(Orchard, OrchardRequest, String existingVarieties)`

Copie les champs du formulaire dans l'entité (avec `trim()` sur les textes). Pour les variétés :
1. `oliveVarietyService.resolveActiveLabels(ids)` transforme les UUID choisis en libellés et **refuse** une variété inactive ;
2. les anciennes variétés qui ne sont plus au catalogue (données historiques) sont **conservées** à la fin de la liste ;
3. le résultat est stocké en texte (`"Chemlali, Chetoui"`) et copié dans `oliveVarietyName` (référence étendue utilisée par les demandes de récolte).

### `OrchardServiceImpl.getOwned(farmerId, orchardId)`

```java
return orchardRepository.findById(new OrchardKey(farmerId, orchardId))
        .orElseThrow(() -> new ResourceNotFoundException("Verger introuvable."));
```

Une seule lecture fait deux choses : trouver le verger **et** vérifier la propriété (grâce à la clé composée).

### `OrchardServiceImpl.findPublic()` et `approximate(...)`

`@Cacheable(cacheNames = CacheConfig.PUBLIC_ORCHARDS, key = "'all'")` : le premier appel calcule et met en cache, les suivants lisent le cache. `approximate` arrondit les coordonnées à 2 décimales pour **protéger la vie privée** (on ne publie pas l'emplacement exact d'une parcelle).

### `OrchardMapServiceImpl.findMap(userId, role)`

`authorize(role)` vérifie que le rôle fait partie de la liste autorisée ; puis lecture **d'une partition** (agriculteur) ou de **toute la table** (autres rôles).

### `@CacheEvict` sur `create`, `update`, `delete`

Après chaque modification, les caches `PUBLIC_STATS`, `PUBLIC_ORCHARDS` et `ADMIN_STATS` sont vidés pour que la page publique et les statistiques ne montrent pas de données périmées.
