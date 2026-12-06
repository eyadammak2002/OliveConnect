# 01 — Les concepts de base : JEE, Spring, couches, REST

Ce fichier explique les notions de ton cours JEE, chacune avec un exemple **tiré du vrai code** d'OliveConnect.

---

## 1. JEE / Jakarta EE

### 1.1 Qu'est-ce que c'est ?

**Java EE** (Java Enterprise Edition), renommé **Jakarta EE** en 2018, est un **ensemble de spécifications** : des règles écrites qui disent comment construire des applications serveur en Java (web, base de données, sécurité, e-mail…).

> **Spécification ou implémentation ?** Une *spécification* est un contrat (« voici les interfaces et le comportement attendu »). Une *implémentation* est le code qui respecte ce contrat.
> Analogie : la spécification, c'est le **code de la route** ; l'implémentation, c'est **une voiture** précise qui le respecte. Plusieurs marques de voitures respectent le même code de la route.

| Spécification Jakarta | Ce qu'elle définit | Implémentation utilisée dans OliveConnect |
|---|---|---|
| **Servlet** (`jakarta.servlet`) | Comment recevoir une requête HTTP et renvoyer une réponse | **Tomcat** embarqué (fourni par `spring-boot-starter-webmvc`) |
| **Bean Validation** (`jakarta.validation`) | Les annotations de validation `@NotBlank`, `@Size`… | **Hibernate Validator** (fourni par `spring-boot-starter-validation`) |
| **Jakarta Mail** (`jakarta.mail`) | L'envoi d'e-mails | Angus Mail (fourni par `spring-boot-starter-mail`) |
| **Annotations communes** (`jakarta.annotation`) | `@PostConstruct`, `@PreDestroy` | Le conteneur Spring |
| **JPA** (`jakarta.persistence`) | L'accès aux bases relationnelles | ❌ **Non utilisé** : le projet utilise Cassandra (voir fichier 03) |

On le vérifie dans les imports du projet : `jakarta.validation` (110 imports), `jakarta.servlet` (11), `jakarta.mail` (2), `jakarta.annotation` (2), et **aucun** `jakarta.persistence`.

### 1.2 La servlet

Une **servlet** est une classe Java qui reçoit une requête HTTP et produit une réponse. C'est la brique de base du web en Java.

Dans OliveConnect, on n'écrit **pas** de servlet à la main : Spring en fournit une seule, la **`DispatcherServlet`**, qui reçoit *toutes* les requêtes et les redistribue au bon Controller.

> Analogie : la `DispatcherServlet` est le **standard téléphonique** de l'entreprise. Tous les appels arrivent chez elle, puis elle transfère chaque appel au bon service.

On voit quand même l'API Servlet directement dans le filtre de sécurité [JwtAuthenticationFilter.java](../../oliveconnectBE/src/main/java/oliveconnectBE/security/JwtAuthenticationFilter.java) :

```java
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");   // lecture d'un en-tête HTTP (API Servlet)
        ...
        filterChain.doFilter(request, response);               // on laisse passer vers la suite
    }
}
```

`HttpServletRequest`, `HttpServletResponse`, `FilterChain` et `ServletException` viennent tous de `jakarta.servlet`.

### 1.3 Le conteneur

Un **conteneur** est le programme qui **héberge** ton code et gère son cycle de vie : il crée les objets, les relie entre eux et les détruit.

Dans OliveConnect il y a **deux conteneurs** imbriqués :
1. **Tomcat** (conteneur de servlets) : il écoute le port 8080 et gère les connexions HTTP.
2. **Le conteneur Spring** (appelé `ApplicationContext`) : il crée et relie tous les objets de l'application (controllers, services, repositories…).

Avec Spring Boot, Tomcat est **embarqué** dans l'application : on lance un simple `java -jar app.jar` (voir [oliveconnectBE/Dockerfile](../../oliveconnectBE/Dockerfile)), sans installer de serveur à part.

### 1.4 JPA (pour comparaison)

**JPA** (Jakarta Persistence API) est la spécification JEE qui transforme des objets Java en lignes de tables SQL (c'est un **ORM**, *Object-Relational Mapping*). Son implémentation la plus connue est **Hibernate**.

**OliveConnect n'utilise pas JPA.** À la place, il utilise **Spring Data Cassandra**, qui fait le même travail de « traduction objet ↔ table » mais pour Cassandra. Les idées sont très proches (une classe = une table, un champ = une colonne, un Repository pour lire/écrire). Les différences sont expliquées dans [03-base-de-donnees.md](03-base-de-donnees.md).

---

## 2. Spring et Spring Boot

### 2.1 Spring et l'IoC (Inversion de Contrôle)

**Spring** est un framework Java qui gère les objets de ton application à ta place.

**IoC — Inversion of Control (inversion de contrôle)** : normalement, c'est ton code qui crée les objets avec `new`. Avec l'IoC, c'est **le framework** qui les crée et te les donne. Le « contrôle » de la création est donc **inversé**.

> Analogie : au restaurant, tu ne vas pas en cuisine préparer ton plat (`new Plat()`). Tu commandes, et la cuisine (le conteneur Spring) te l'apporte prêt.

### 2.2 Les beans

Un **bean** est simplement **un objet créé et géré par Spring**. Pour que Spring crée un bean à partir d'une classe, on la marque avec une annotation :

| Annotation | Sens | Exemple dans le projet |
|---|---|---|
| `@Component` | « objet géré par Spring » (générique) | `ResourceStore`, `TourProjectionWriter`, `BenneMapper` |
| `@Service` | un `@Component` qui contient la logique métier | `HarvestRequestServiceImpl`, `AuthServiceImpl` |
| `@Repository` / interface Spring Data | accès aux données | `HarvestRequestRepository` (pas besoin d'annotation : Spring Data la détecte) |
| `@RestController` | un `@Component` qui répond aux requêtes HTTP | `HarvestRequestController` |
| `@Configuration` + `@Bean` | une méthode qui fabrique un bean « à la main » | `SecurityConfig.passwordEncoder()` |

Exemple de `@Bean` dans [SecurityConfig.java](../../oliveconnectBE/src/main/java/oliveconnectBE/security/SecurityConfig.java) :

```java
@Bean
public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
```

Spring appelle cette méthode une fois au démarrage et garde le `PasswordEncoder` obtenu. Tous ceux qui en ont besoin reçoivent **le même** objet (un bean est un *singleton* par défaut).

### 2.3 L'injection de dépendances (DI)

L'**injection de dépendances** est la façon dont Spring **donne** à un objet les autres objets dont il a besoin (ses *dépendances*).

Dans OliveConnect, elle se fait **toujours par le constructeur** : le projet n'utilise **aucun `@Autowired`**. Exemple dans [HarvestRequestController.java](../../oliveconnectBE/src/main/java/oliveconnectBE/controller/HarvestRequestController.java) :

```java
@RestController
@RequestMapping("/api/harvest-requests")
public class HarvestRequestController {
    private final HarvestRequestService service;

    public HarvestRequestController(HarvestRequestService service) {   // Spring passe le service ici
        this.service = service;
    }
}
```

Au démarrage, Spring voit que le constructeur demande un `HarvestRequestService`. Il cherche le bean qui implémente cette interface (`HarvestRequestServiceImpl`) et le passe en paramètre.

> **Pourquoi par constructeur plutôt qu'avec `@Autowired` sur un champ ?** Le champ peut être `final` (il ne changera jamais), la classe est facile à tester (on passe un faux service dans un test unitaire) et on voit tout de suite ses dépendances. Depuis Spring 4.3, quand une classe n'a qu'un constructeur, `@Autowired` est inutile.

### 2.4 Spring Boot et l'auto-configuration

**Spring Boot** est une surcouche de Spring qui évite presque toute la configuration manuelle :

- **Les starters** : une seule dépendance Maven en apporte beaucoup d'autres compatibles. Ex. `spring-boot-starter-webmvc` apporte Spring MVC, Tomcat et Jackson (JSON).
- **L'auto-configuration** : Spring Boot regarde ce qui est présent dans le projet et configure tout seul. Ex. il voit le driver Cassandra + les propriétés `spring.cassandra.*` → il crée la connexion (`CqlSession`) automatiquement.
- **Le serveur embarqué** : Tomcat est inclus dans le `.jar`.

Le point d'entrée du backend, [OliveconnectBeApplication.java](../../oliveconnectBE/src/main/java/oliveconnectBE/OliveconnectBeApplication.java) :

```java
@SpringBootApplication
public class OliveconnectBeApplication {
    public static void main(String[] args) {
        SpringApplication.run(OliveconnectBeApplication.class, args);
    }
}
```

`@SpringBootApplication` regroupe trois annotations :
- `@Configuration` : cette classe peut définir des beans ;
- `@EnableAutoConfiguration` : active l'auto-configuration ;
- `@ComponentScan` : cherche toutes les classes annotées (`@Service`, `@RestController`…) dans le package `oliveconnectBE` et ses sous-packages.

Les réglages se trouvent dans [application.properties](../../oliveconnectBE/src/main/resources/application.properties), par exemple :

```properties
server.port=${PORT:8080}                       # port HTTP (8080 par défaut)
spring.cassandra.keyspace-name=oliveconnect    # "base" Cassandra utilisée
app.jwt.expiration=PT24H                       # durée de validité d'un jeton : 24 h
```

La syntaxe `${PORT:8080}` veut dire : « prends la variable d'environnement `PORT`, sinon 8080 ».

On lit ces valeurs dans le code avec `@Value` :

```java
public JwtService(@Value("${app.jwt.secret}") String secret,
                  @Value("${app.jwt.expiration:PT24H}") Duration expiration) { ... }
```

---

## 3. L'architecture en couches

Le backend est découpé en **couches**. Chaque couche a **un seul rôle** et ne parle qu'à la couche juste en dessous.

> Analogie du restaurant : le **serveur** (Controller) prend la commande, le **cuisinier** (Service) prépare le plat selon la recette, le **magasinier** (Repository) va chercher les ingrédients dans la **chambre froide** (base de données). Le client ne parle jamais directement au magasinier.

```mermaid
flowchart TB
    FE["Angular<br/>(JSON)"] --> C
    subgraph Backend Spring Boot
      C["Controller<br/>reçoit HTTP, valide le DTO"] --> S["Service<br/>règles métier"]
      S --> M["Mapper<br/>Entity ⇄ DTO"]
      S --> R["Repository<br/>lecture / écriture"]
      R --> E["Entity<br/>= une ligne de table"]
    end
    R --> DB[("Cassandra")]
```

**Comment lire ce schéma :** une requête descend de haut en bas (Controller → Service → Repository → base), puis la réponse remonte. Le Mapper est un outil utilisé par le Service pour convertir les objets.

### 3.1 Controller

Reçoit la requête HTTP, lit les paramètres et le corps JSON, déclenche la validation, appelle le service et renvoie la réponse. **Aucune règle métier ici.**

```java
@PostMapping
public ResponseEntity<HarvestRequestResponse> create(
        Authentication authentication,
        @Valid @RequestBody HarvestRequestSubmission request) {
    return ResponseEntity.status(HttpStatus.CREATED)
            .body(service.create(farmerId(authentication), request));
}

private UUID farmerId(Authentication authentication) {
    return UUID.fromString(authentication.getName());   // l'identifiant de l'utilisateur, lu dans le JWT
}
```

### 3.2 Service

Contient la **logique métier** : vérifications, calculs, enchaînement des étapes. Chaque service a une **interface** (dans `service/interfaces`) et une **implémentation** (dans `service/impl`).

```java
public interface HarvestRequestService {               // le contrat
    HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request);
    ...
}

@Service
public class HarvestRequestServiceImpl implements HarvestRequestService {   // le code
    @Override
    public HarvestRequestResponse create(UUID farmerId, HarvestRequestSubmission request) {
        validateUrgencyReason(request);        // règle : une demande urgente doit avoir un motif
        Orchard orchard = getOrchard(farmerId, request.orchardId());  // le verger doit être à lui
        validatePreferredDate(request);        // règle : pas de date passée
        validateSlot(request, null);           // règle : créneau horaire libre
        ...
    }
}
```

> **Pourquoi une interface ?** Le Controller dépend du *contrat* (`HarvestRequestService`) et pas de la *classe concrète*. On peut changer l'implémentation ou la remplacer par un faux objet dans un test sans toucher au Controller.

### 3.3 Repository (dossier `dao`)

Interface qui donne accès à une table. On **n'écrit pas le code** : Spring Data le génère au démarrage.

```java
public interface HarvestRequestRepository extends CassandraRepository<HarvestRequest, HarvestRequestKey> {
    @Query("SELECT * FROM harvest_requests WHERE farmer_id = ?0")
    List<HarvestRequest> findByFarmerId(UUID farmerId);
}
```

En héritant de `CassandraRepository<Entité, TypeDeLaClé>`, on obtient gratuitement `save`, `findById`, `findAll`, `deleteById`, `existsById`… Ici le dossier s'appelle `dao` (**Data Access Object**, le nom JEE classique de cette couche).

### 3.4 Entity

Une classe Java qui **représente une ligne d'une table**. Exemple simplifié de [Orchard.java](../../oliveconnectBE/src/main/java/oliveconnectBE/entities/Orchard.java) :

```java
@Table("orchards")
public class Orchard {
    @PrimaryKey private OrchardKey key;           // clé (farmer_id + id)
    private String name;
    @Column("olive_tree_count") private Integer oliveTreeCount;
    ...
}
```

### 3.5 DTO (Data Transfer Object)

Un **DTO** est un objet qui sert **uniquement à transporter des données** entre le frontend et le backend. On ne renvoie jamais l'entité directement, pour :
- ne pas exposer de champs sensibles (ex. `passwordHash` de `User`) ;
- choisir exactement ce que le client envoie et reçoit ;
- porter les règles de validation de l'entrée.

Dans OliveConnect, les DTO sont des **`record` Java** (classes immuables très courtes), dans le package `dto` :

```java
public record OrchardRequest(
        @NotBlank @Size(max = 150) String name,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @NotNull @Min(1) @Max(10000000) Integer oliveTreeCount,
        ...) { }
```

Convention de nommage : `XxxRequest` / `XxxSubmission` = ce qui **entre**, `XxxResponse` = ce qui **sort**.

### 3.6 Mapper

Un **mapper** convertit une entité en DTO (et inversement). OliveConnect écrit ses mappers **à la main** (pas de bibliothèque comme MapStruct). Exemple, [BenneMapper.java](../../oliveconnectBE/src/main/java/oliveconnectBE/mapper/BenneMapper.java) :

```java
@Component
public class BenneMapper {
    public Resource toEntity(BenneRequest request) { ... }     // DTO d'entrée → entité
    public BenneResponse toResponse(Resource benne) { ... }    // entité → DTO de sortie
}
```

Seuls 8 mappers existent (`mapper/`) ; dans les autres modules, la conversion est faite par une méthode privée `toResponse(...)` dans le service lui-même (ex. `OrchardServiceImpl.toResponse`).

---

## 4. REST

### 4.1 Qu'est-ce qu'une API REST ?

**REST** est un style pour concevoir une API web :
- chaque **ressource** a une **URL** (ex. `/api/orchards/42`) ;
- on agit dessus avec un **verbe HTTP** ;
- les données circulent en **JSON** ;
- le serveur ne garde **pas de session** : chaque requête porte tout ce qu'il faut (ici, le jeton JWT). On dit que l'API est **sans état** (*stateless*).

### 4.2 Les verbes HTTP

| Verbe | Sens | Exemple réel dans OliveConnect |
|---|---|---|
| `GET` | Lire | `GET /api/orchards` → mes vergers |
| `POST` | Créer | `POST /api/harvest-requests` → déclarer une récolte |
| `PUT` | Remplacer / modifier entièrement | `PUT /api/orchards/{id}` → modifier un verger |
| `PATCH` | Modifier partiellement / déclencher une action | `PATCH /api/harvest-requests/{id}/approve` → valider |
| `DELETE` | Supprimer | `DELETE /api/bennes/{id}` → supprimer une benne |

### 4.3 Les codes de statut HTTP

| Code | Sens | Quand OliveConnect le renvoie |
|---|---|---|
| `200 OK` | Succès | Lecture ou modification réussie |
| `201 Created` | Ressource créée | `ResponseEntity.status(HttpStatus.CREATED)` après un `POST` |
| `204 No Content` | Succès sans corps | `@ResponseStatus(HttpStatus.NO_CONTENT)` après un `DELETE` |
| `400 Bad Request` | Données invalides | Validation `@Valid` échouée, `IllegalArgumentException` |
| `401 Unauthorized` | Non authentifié | Jeton absent, invalide ou expiré ; mauvais mot de passe |
| `403 Forbidden` | Authentifié mais pas le droit | Un agriculteur appelle une route `ADMIN` |
| `404 Not Found` | Introuvable | `ResourceNotFoundException` |
| `409 Conflict` | Conflit | `EmailAlreadyUsedException`, variété en double |
| `422 Unprocessable Content` | Requête de statistiques incohérente | `InvalidStatsQueryException` |
| `502 Bad Gateway` | Un service externe a échoué | Service IA indisponible, envoi d'e-mail impossible |

La traduction « exception Java → code HTTP » est centralisée dans [GlobalExceptionHandler.java](../../oliveconnectBE/src/main/java/oliveconnectBE/exception/GlobalExceptionHandler.java) (voir fichier 06).

### 4.4 JSON

**JSON** est le format texte des échanges. **Jackson** (inclus dans Spring Boot) convertit automatiquement les objets Java en JSON et inversement. Exemple de corps envoyé par Angular pour déclarer une récolte :

```json
{
  "orchardId": "6f1c...",
  "requestType": "PLANNED",
  "preferredDate": "2026-12-10",
  "preferredHour": 9,
  "estimatedQuantityKg": 1200,
  "notes": null,
  "urgencyReason": null
}
```

Jackson remplit automatiquement le record `HarvestRequestSubmission` avec ces valeurs.
