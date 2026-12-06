# 02 — Architecture du backend (Spring Boot)

## 1. Arborescence des packages

Tout le code Java est dans `oliveconnectBE/src/main/java/oliveconnectBE/`. Le package racine s'appelle simplement `oliveconnectBE`.

```text
oliveconnectBE/
├── OliveconnectBeApplication.java   ← point d'entrée (main + @SpringBootApplication)
├── config/        (14 fichiers) configuration technique : Cassandra, cache Redis, langue, migrations, rôles
├── security/      (4)  Spring Security, JWT, WebSocket sécurisé
├── controller/    (27) les endpoints REST : reçoivent les requêtes HTTP
├── service/
│   ├── interfaces/ (22) les contrats des services
│   └── impl/       (43) les implémentations : la logique métier
├── dao/           (25) les repositories Spring Data Cassandra (accès aux tables)
├── entities/      (39) les classes mappées sur les tables et leurs clés
│   ├── enums/     (17) les valeurs fixes : statuts, rôles, types
│   └── udt/       (3)  les « User Defined Types » Cassandra (objets imbriqués)
├── dto/           (72) les objets échangés en JSON avec le frontend
├── mapper/        (8)  conversion Entity ⇄ DTO
├── exception/     (17) exceptions métier + gestionnaire global d'erreurs
├── events/        (15) suivi des événements métier, notifications, retards
└── monitoring/    (2)  métriques Prometheus
```

| Package | Rôle | Exemple de classe |
|---|---|---|
| `config` | Réglages techniques qui ne sont pas du métier | `CacheConfig` (Redis), `AstraConfig` (connexion Astra), `ResourceRoles` (règles d'accès) |
| `security` | Qui a le droit de faire quoi | `SecurityConfig`, `JwtService`, `JwtAuthenticationFilter`, `WebSocketConfig` |
| `controller` | Couche « web » : URL → méthode Java | `OrchardController` (`/api/orchards`) |
| `service.interfaces` | Contrats (ce que le service sait faire) | `OrchardService` |
| `service.impl` | Logique métier | `OrchardServiceImpl` |
| `dao` | Accès à Cassandra (*Data Access Object*) | `OrchardRepository` |
| `entities` | Une classe = une table | `Orchard` → table `orchards` |
| `entities.enums` | Listes de valeurs autorisées | `HarvestRequestStatus { PENDING, APPROVED, SCHEDULED, CANCELLED, COMPLETED }` |
| `entities.udt` | Petits objets stockés *à l'intérieur* d'une ligne | `TourStop` (une étape de tournée) |
| `dto` | Entrées/sorties JSON (`record` Java) | `OrchardRequest`, `OrchardResponse` |
| `mapper` | Conversion entité ⇄ DTO | `BenneMapper`, `UserMapper` |
| `exception` | Erreurs métier et leur code HTTP | `ResourceNotFoundException` → 404 |
| `events` | Détection des changements d'état et envoi des notifications | `BusinessEventTracker`, `TourDelayMonitor` |
| `monitoring` | Compteurs techniques et métier | `OliveConnectBusinessMetrics` |

## 2. Diagrammes de classes

### 2.1 Les couches sur un exemple : le module « Vergers »

```mermaid
classDiagram
    direction LR
    class OrchardController {
        -OrchardService orchardService
        +findMine(Authentication) List~OrchardResponse~
        +create(Authentication, OrchardRequest) ResponseEntity
        +update(Authentication, UUID, OrchardRequest) OrchardResponse
        +delete(Authentication, UUID) ResponseEntity
    }
    class OrchardService {
        <<interface>>
        +findMine(UUID farmerId)
        +create(UUID farmerId, OrchardRequest)
        +update(UUID, UUID, OrchardRequest)
        +delete(UUID, UUID)
        +findPublic()
    }
    class OrchardServiceImpl {
        -OrchardRepository orchardRepository
        -OliveVarietyService oliveVarietyService
        -UserRepository userRepository
        -BusinessEventTracker tracker
        -apply(Orchard, OrchardRequest, String)
        -toResponse(Orchard) OrchardResponse
    }
    class OrchardRepository {
        <<interface>>
        +findByFarmerId(UUID) List~Orchard~
        +countByFarmerId(UUID) long
    }
    class CassandraRepository {
        <<interface>>
        +save(T) T
        +findById(ID) Optional~T~
        +findAll() List~T~
        +delete(T)
    }
    class Orchard {
        -OrchardKey key
        -String name
        -Double latitude
        -Double longitude
        -MaturityStatus maturityStatus
    }
    class OrchardKey {
        -UUID farmerId
        -UUID id
    }
    OrchardController --> OrchardService : utilise
    OrchardServiceImpl ..|> OrchardService : implémente
    OrchardServiceImpl --> OrchardRepository : utilise
    OrchardRepository --|> CassandraRepository : hérite (T=Orchard, ID=OrchardKey)
    OrchardRepository ..> Orchard : gère
    Orchard *-- OrchardKey : clé primaire
```

**Comment lire ce schéma :** une flèche pleine `-->` signifie « utilise » ; une flèche en pointillés avec un triangle `..|>` signifie « implémente l'interface » ; un triangle plein `--|>` signifie « hérite de » ; le losange plein `*--` signifie « contient ». Le Controller ne connaît que l'**interface** `OrchardService` ; Spring lui injecte l'implémentation.

Tous les autres modules suivent exactement le même schéma (`XxxController` → `XxxService` → `XxxServiceImpl` → `XxxRepository` → `Xxx`).

### 2.2 Les classes métier principales et leurs liens logiques

```mermaid
classDiagram
    class User {
        UUID id
        String email
        String role
        boolean enabled
    }
    class Farmer {
        UUID userId
        String farmName
        BigDecimal totalAreaHectares
    }
    class Orchard {
        OrchardKey key
        String name
        MaturityStatus maturityStatus
    }
    class HarvestRequest {
        HarvestRequestKey key
        HarvestRequestStatus status
        Integer estimatedQuantityKg
    }
    class Tour {
        UUID id
        TourStatus status
        Instant scheduledDate
    }
    class TourStop {
        UUID requestId
        UUID orchardId
        Double harvestedQuantity
    }
    class ResourceSnapshot {
        UUID resourceId
        ResourceCategory category
    }
    class Resource {
        ResourceKey key
        String nameOrMatricule
        String status
        Map attributes
    }
    class Mill {
        UUID id
        double dailyCapacityKg
        double availableCapacityKg
    }
    class ReceiptByTour {
        ReceiptByTourKey key
        double weightKg
        ReceiptQuality quality
    }
    class Notification {
        NotificationKey key
        String title
        boolean isRead
    }
    class Diagnosis {
        DiagnosisKey key
        String diseaseName
        Double confidence
    }

    User "1" -- "0..1" Farmer : profil agriculteur
    User "1" -- "*" Orchard : farmer_id
    Orchard "1" -- "*" HarvestRequest : orchard_id
    User "1" -- "*" HarvestRequest : farmer_id
    Tour "1" *-- "*" TourStop : stops
    TourStop "*" -- "1" HarvestRequest : request_id
    Tour "1" *-- "*" ResourceSnapshot : assignedResources
    ResourceSnapshot "*" -- "1" Resource : resource_id
    Tour "*" -- "1" Mill : pressoir_id
    Tour "1" -- "*" ReceiptByTour : tour_id
    User "1" -- "*" Notification : user_id
    Orchard "1" -- "*" Diagnosis : orchard_id
```

**Comment lire ce schéma :** chaque trait relie deux classes ; les nombres (`1`, `*`, `0..1`) indiquent combien d'objets de chaque côté. Le libellé est le **nom de la colonne** qui fait le lien. Attention : ces liens sont **logiques** (un simple identifiant UUID stocké dans une colonne). Cassandra n'a **pas** de clés étrangères ni de jointures ; c'est le code Java qui suit ces identifiants. Le losange `*--` indique un objet **imbriqué** dans la ligne (UDT).

## 3. Tableau de toutes les annotations utilisées

Inventaire obtenu en parcourant tout le code Java (hors tests). Le nombre entre parenthèses est le nombre d'occurrences.

### 3.1 Spring Boot / Spring Framework (cœur)

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@SpringBootApplication` (1) | Spring Boot | Active configuration, auto-configuration et scan des composants | `OliveconnectBeApplication.java` |
| `@Configuration` (10) | Spring Framework | Classe qui déclare des beans / de la configuration | `SecurityConfig`, `CacheConfig`, `AstraConfig`, `WebSocketConfig`, `Lang` |
| `@Bean` (10) | Spring Framework | La méthode fabrique un objet géré par Spring | `SecurityConfig.passwordEncoder()`, `AstraConfig.astraCustomizer()`, `Lang.localeResolver()` |
| `@Component` (29) | Spring Framework | Bean générique | `ResourceStore`, `TourProjectionWriter`, `BenneMapper`, `JwtAuthenticationFilter`, `BusinessEventTracker` |
| `@Service` (36) | Spring Framework | Bean de logique métier | `HarvestRequestServiceImpl`, `AuthServiceImpl`, `JwtService`, `NotificationService` |
| `@Value` (39) | Spring Framework | Injecte une valeur de `application.properties` | `JwtService` (`app.jwt.secret`), `UserServiceImpl` (`app.base-url`), `SecurityConfig` (`app.cors.allowed-origins`) |
| `@Order` (5) | Spring Framework | Fixe l'ordre d'exécution entre plusieurs beans du même type | `CassandraModelMigration` (en premier), `HarvestRequestSchemaInitializer`, `MonitoringSecurityConfig`, `PressoirLinkService` |
| `@EventListener` (2) | Spring Framework | Méthode appelée lors d'un événement Spring (ex. application prête) | `CassandraConsistencyConfig`, `DiagnosisAiProcessManager` |
| `@Scheduled` (4) | Spring Framework | Exécute une méthode périodiquement | `WeatherServiceImpl` (toutes les 30 min), `TourDelayMonitor`, `ShardingInfoService` (5 min) |
| `@EnableScheduling` (1) | Spring Framework | Active `@Scheduled` | `WeatherSchedulingConfig` |
| `@Cacheable` (6) | Spring Framework (cache) | Met le résultat en cache ; le prochain appel identique ne recalcule pas | `OrchardServiceImpl.findPublic()`, `PublicStatsService`, `AdminStatsServiceImpl`, `OliveVarietyServiceImpl` |
| `@CacheEvict` (16) | Spring Framework (cache) | Vide un cache après une modification | `OrchardServiceImpl.create/update/delete`, `MillServiceImpl`, `ReceiptServiceImpl`, `TourProjectionWriter.save` |
| `@EnableCaching` (1) | Spring Framework (cache) | Active `@Cacheable` / `@CacheEvict` | `CacheConfig` |

### 3.2 Spring Web MVC (couche REST)

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@RestController` (27) | Spring Web MVC | Controller dont les méthodes renvoient du JSON | Tous les fichiers de `controller/` |
| `@RequestMapping` (27) | Spring Web MVC | Préfixe d'URL commun à la classe | `HarvestRequestController` → `/api/harvest-requests` |
| `@GetMapping` (73) | Spring Web MVC | Méthode appelée pour un `GET` | `OrchardController.findMine()` |
| `@PostMapping` (23) | Spring Web MVC | … pour un `POST` | `AuthController.login()`, `TourController.create()` |
| `@PutMapping` (13) | Spring Web MVC | … pour un `PUT` | `OrchardController.update()` |
| `@PatchMapping` (14) | Spring Web MVC | … pour un `PATCH` | `HarvestRequestController.approve()`, `TourController.start()` |
| `@DeleteMapping` (10) | Spring Web MVC | … pour un `DELETE` | `BenneController.delete()` |
| `@PathVariable` (64) | Spring Web MVC | Lit une partie de l'URL (`/{id}`) | `OrchardController.findOne(..., @PathVariable UUID id)` |
| `@RequestParam` (75) | Spring Web MVC | Lit un paramètre `?cle=valeur` | `HarvestRequestController.findQueue(@RequestParam(required=false) status, ...)` |
| `@RequestBody` (38) | Spring Web MVC | Convertit le JSON du corps en objet Java | `HarvestRequestController.create(@Valid @RequestBody HarvestRequestSubmission)` |
| `@RequestPart` (2) | Spring Web MVC | Lit une partie d'un envoi `multipart` (fichier + JSON) | `AuthController.requestRegistration()` (justificatif PDF) |
| `@ResponseStatus` (3) | Spring Web MVC | Fixe le code HTTP de la réponse | `BenneController` (`201 CREATED`, `204 NO_CONTENT`), `OliveVarietyController` |
| `@RestControllerAdvice` (1) | Spring Web MVC | Classe qui intercepte les exceptions de tous les controllers | `GlobalExceptionHandler` |
| `@ExceptionHandler` (17) | Spring Web MVC | « Si telle exception survient, renvoyer telle réponse » | `GlobalExceptionHandler` |
| `@DateTimeFormat` (11) | Spring Framework (format) | Dit comment lire une date passée en paramètre | `TourController.calendar(@DateTimeFormat(iso = DATE) LocalDate from, ...)`, `MillController`, `ReceiptController` |

### 3.3 Spring Security et WebSocket

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@PreAuthorize` (30) | Spring Security | Vérifie le rôle **avant** d'exécuter la méthode | `BenneController` (`ResourceRoles.MANAGE`), `IncidentController`, `MillController`, `AdminActivityLogController` |
| `@EnableMethodSecurity` (1) | Spring Security | Active `@PreAuthorize` | `ResourcesMethodSecurityConfig` |
| `@EnableWebSocketMessageBroker` (1) | Spring WebSocket | Active la messagerie STOMP sur WebSocket | `WebSocketConfig` |

### 3.4 Spring Data Cassandra (persistance)

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@Table` (25) | Spring Data Cassandra | La classe correspond à une table | `Orchard` → `orchards`, `User` → `users`, `Tour` → `tours` |
| `@PrimaryKey` (25) | Spring Data Cassandra | Le champ est la clé primaire (simple ou composée) | `User.id`, `Orchard.key` |
| `@PrimaryKeyClass` (15) | Spring Data Cassandra | Classe qui représente une clé **composée** | `OrchardKey`, `HarvestRequestKey`, `NotificationKey` |
| `@PrimaryKeyColumn` (40) | Spring Data Cassandra | Une colonne de la clé : **partition** ou **clustering**, avec ordre et tri | `OrchardKey.farmerId` (`PARTITIONED`), `OrchardKey.id` (`CLUSTERED`) |
| `@Column` (179) | Spring Data Cassandra | Nom de la colonne si différent du champ | `@Column("olive_tree_count") Integer oliveTreeCount` |
| `@Query` (23) | Spring Data Cassandra | Requête CQL écrite à la main dans un repository | `OrchardRepository.findByFarmerId` |
| `@UserDefinedType` (3) | Spring Data Cassandra | Type composé stocké dans une colonne | `TourStop`, `ResourceSnapshot`, `AlertSummary` |
| `@Frozen` (7) | Spring Data Cassandra | Stocke un UDT dans une liste comme un bloc indivisible | `Tour.stops`, `Tour.assignedResources`, `Orchard.recentAlerts` |
| `@Indexed` (1) | Spring Data Cassandra | Index secondaire pour filtrer sur une colonne non-clé | `Resource.status` |

### 3.5 Jakarta Bean Validation (spécification JEE)

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@Valid` (38) | Jakarta Validation | Déclenche la validation du DTO reçu | Paramètres des controllers (`@Valid @RequestBody`) |
| `@NotNull` (45) | Jakarta Validation | Valeur obligatoire | `HarvestRequestSubmission.orchardId` |
| `@NotBlank` (47) | Jakarta Validation | Texte obligatoire et non vide | `OrchardRequest.name`, `BenneRequest.reference` |
| `@NotEmpty` (4) | Jakarta Validation | Liste non vide | `TourCreateRequest.harvestRequestIds`, `OrchardRequest.oliveVarieties` |
| `@Size` (52) | Jakarta Validation | Longueur min/max | `@Size(max = 150) String name` |
| `@Min` / `@Max` (12 / 7) | Jakarta Validation | Bornes d'un entier | `@Min(8) @Max(16) Integer preferredHour` |
| `@DecimalMin` / `@DecimalMax` (11 / 5) | Jakarta Validation | Bornes d'un décimal | Latitude entre -90 et 90 (`OrchardRequest`) |
| `@Digits` (5) | Jakarta Validation | Nombre de chiffres avant/après la virgule | `OrchardRequest.area` |
| `@Email` (4) | Jakarta Validation | Format d'adresse e-mail | `LoginRequest`, `UserCreateRequest` |
| `@Pattern` (3) | Jakarta Validation | Respect d'une expression régulière | `BenneRequest.type` (liste de types autorisés) |
| `@Positive` / `@PositiveOrZero` (1 / 3) | Jakarta Validation | Nombre > 0 / ≥ 0 | `BenneRequest.capacity`, `MillRequest` |

### 3.6 Lombok (génération de code)

**Lombok** écrit à ta place, à la compilation, le code répétitif (getters, setters, constructeurs…).

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@Data` (16) | Lombok | Génère getters, setters, `equals`, `hashCode`, `toString` | `Resource`, `Tour`, `Incident`, `RegistrationRequest`, `BusinessEventRecord` |
| `@NoArgsConstructor` (13) | Lombok | Constructeur sans paramètre (exigé par Spring Data) | `Resource`, `Tour`, `ResourceKey` |
| `@AllArgsConstructor` (7) | Lombok | Constructeur avec tous les champs | `ResourceKey`, `TourStop`, `AlertSummary` |
| `@Builder` (3) | Lombok | Construction lisible `TourStop.builder().orchardId(..).build()` | `TourStop`, `ResourceSnapshot`, `AlertSummary` |
| `@EqualsAndHashCode` (2) | Lombok | Personnalise `equals`/`hashCode` (ici : inclure la classe parente) | `BusinessEventByDay`, `BusinessEventByEntity` |

> Remarque : Lombok n'est utilisé que dans une partie des classes. D'autres entités (`User`, `Orchard`, `HarvestRequest`…) ont leurs getters/setters **écrits à la main**. Les deux styles cohabitent.

### 3.7 Autres

| Annotation | Bibliothèque d'origine | Ce qu'elle fait | Où on l'utilise (fichier) |
|---|---|---|---|
| `@JsonProperty` (7) | Jackson | Nom du champ JSON si différent du nom Java | `AiAnalysisResponse`, `AiDetection` (réponse du service IA Python en `snake_case`) |
| `@PostConstruct` (1) | Jakarta Annotations | Méthode exécutée juste après la création du bean | `ShardingInfoService` |
| `@PreDestroy` (1) | Jakarta Annotations | Méthode exécutée juste avant l'arrêt | `DiagnosisAiProcessManager` (arrête le processus Python) |
| `@Override` (137) | Java (langage) | Indique qu'une méthode redéfinit celle d'une interface/classe parente | Toutes les classes `*ServiceImpl` |

### 3.8 Annotations classiques **absentes** du projet

Pour un cours JEE, il est utile de savoir ce qui **n'est pas** utilisé, et pourquoi :

| Annotation attendue | Pourquoi elle n'apparaît pas |
|---|---|
| `@Entity`, `@Id`, `@GeneratedValue` (JPA) | Pas de JPA : remplacées par `@Table`, `@PrimaryKey` (Cassandra). Les identifiants sont des `UUID.randomUUID()` créés en Java. |
| `@OneToMany`, `@ManyToOne`, `@ManyToMany`, `@JoinColumn` (JPA) | Cassandra n'a pas de jointures : les liens sont des UUID stockés en colonne, ou des objets imbriqués (UDT). |
| `@Transactional` | Spring Data Cassandra ne gère pas les transactions multi-tables. Le projet écrit plusieurs tables à la suite (voir fichier 03). |
| `@Autowired` | Toute l'injection se fait par **constructeur**, sans annotation. |
| `@Repository` | Les interfaces qui héritent de `CassandraRepository` sont détectées automatiquement. |
| `@CrossOrigin` | Le CORS est configuré **une seule fois**, globalement, dans `SecurityConfig.corsConfigurationSource()`. |
| `@Getter`, `@Setter`, `@Slf4j`, `@RequiredArgsConstructor` (Lombok) | Non utilisées : le projet utilise `@Data` ou du code manuel, et `LoggerFactory.getLogger(...)` pour les logs. |

## 4. Tableau des dépendances du `pom.xml`

**Maven** est l'outil qui télécharge les bibliothèques (dépendances) et construit le projet. Elles sont listées dans [pom.xml](../../oliveconnectBE/pom.xml). Le **parent** `spring-boot-starter-parent` 4.2.0 fixe les versions compatibles de toutes les dépendances Spring : c'est pour cela que la plupart n'ont pas de `<version>`.

| Dépendance | Rôle | Pourquoi on en a besoin ici |
|---|---|---|
| `spring-boot-starter-webmvc` | Spring MVC + Tomcat embarqué | Exposer l'API REST `/api/**` |
| `spring-boot-starter-jackson` | Conversion Java ⇄ JSON | Lire les corps de requête, écrire les réponses |
| `spring-boot-starter-validation` | Bean Validation (Hibernate Validator) | Valider les DTO avec `@Valid`, `@NotBlank`… |
| `spring-boot-starter-data-cassandra` | Spring Data Cassandra + driver | Lire et écrire dans la base Cassandra (Astra DB) |
| `spring-boot-starter-data-redis` | Client Redis | Stocker le cache (statistiques, vergers publics) |
| `spring-boot-starter-cache` | Abstraction de cache Spring | Faire fonctionner `@Cacheable` / `@CacheEvict` |
| `spring-boot-starter-security` | Spring Security | Authentification JWT, contrôle des rôles, CORS |
| `jjwt-api` / `jjwt-impl` / `jjwt-jackson` (0.12.6) | Bibliothèque JWT | Créer et vérifier les jetons de connexion (`JwtService`) |
| `spring-boot-starter-mail` | Envoi d'e-mails (Jakarta Mail) | Envoyer les invitations de création de compte (`EmailServiceImpl`) |
| `spring-boot-starter-websocket` | WebSocket + STOMP | Pousser les notifications en temps réel (`WebSocketConfig`) |
| `spring-boot-starter-actuator` | Points de supervision `/actuator/*` | `/actuator/health` (santé) pour l'hébergeur, `/actuator/prometheus` |
| `micrometer-registry-prometheus` | Export des métriques au format Prometheus | Graphiques Grafana (`OliveConnectBusinessMetrics`) |
| `java-driver-metrics-micrometer` (4.19.4) | Métriques du driver Cassandra | Mesurer les requêtes vers la base |
| `lombok` (optional) | Génération de code à la compilation | `@Data`, `@Builder`… |
| `spring-boot-devtools` (runtime, optional) | Redémarrage auto en développement | Confort de développement (désactivé : `spring.devtools.restart.enabled=false`) |
| `spring-boot-starter-actuator-test` (test) | Outils de test Actuator | Test qui vérifie que seuls `health` et `prometheus` sont exposés |
| `spring-boot-starter-data-cassandra-test` (test) | Outils de test Cassandra | Tests des repositories / services |
| `spring-boot-starter-security-test` (test) | Outils de test Spring Security | Simuler un utilisateur connecté dans les tests |
| `spring-boot-starter-validation-test` (test) | Outils de test de validation | Tester les règles des DTO |
| `spring-boot-starter-webmvc-test` (test) | `MockMvc` et outils de test web | Tester les controllers sans lancer de vrai serveur |

Plugins de construction :

| Plugin | Rôle |
|---|---|
| `spring-boot-maven-plugin` | Produit un `.jar` exécutable qui contient Tomcat (`java -jar`) |
| `maven-compiler-plugin` | Compile le Java ; configuré pour lancer le **processeur d'annotations Lombok** |
