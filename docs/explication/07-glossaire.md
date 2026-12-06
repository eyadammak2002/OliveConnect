# 07 — Glossaire

Tous les termes techniques rencontrés dans cette documentation, par ordre alphabétique, avec une définition simple et, quand c'est utile, l'endroit où on les trouve dans OliveConnect.

| Terme | Définition simple |
|---|---|
| **Actuator** | Module Spring Boot qui expose des points de supervision (`/actuator/health`, `/actuator/prometheus`). |
| **Agrégation** | Calculer un résultat à partir de nombreuses lignes (somme, moyenne, comptage). Faite en Java dans les services de statistiques. |
| **Angular** | Framework de Google pour construire des applications web d'une seule page, en TypeScript. Version 19 ici. |
| **Annotation** | Étiquette `@Quelquechose` posée sur une classe, une méthode ou un champ, qui donne une instruction au framework. |
| **API REST** | Ensemble d'URL que le frontend appelle avec des verbes HTTP pour lire ou modifier des données en JSON. |
| **ApplicationRunner** | Interface Spring : sa méthode `run()` s'exécute juste après le démarrage (ex. `CassandraModelMigration`). |
| **Astra DB** | Service cloud de DataStax qui héberge la base Cassandra du projet. |
| **Asynchrone** | Qui se termine plus tard, sans bloquer le reste (les requêtes HTTP d'Angular). |
| **Authentification** | Vérifier **qui** est l'utilisateur (e-mail + mot de passe, puis JWT). |
| **Autorisation** | Vérifier **ce que** l'utilisateur a le droit de faire (selon son rôle). |
| **Auto-configuration** | Mécanisme de Spring Boot qui configure automatiquement les composants selon les dépendances présentes. |
| **BCrypt** | Algorithme de hachage de mots de passe, lent et salé. Utilisé par `BCryptPasswordEncoder`. |
| **Bean** | Objet créé et géré par le conteneur Spring (`@Service`, `@Component`, `@Bean`…). |
| **Bean Validation** | Spécification Jakarta de validation par annotations (`@NotBlank`, `@Size`…). |
| **Benne** | Remorque qui transporte les olives récoltées ; ressource gérée par la logistique. |
| **Broker (de messages)** | Composant qui distribue les messages aux abonnés. Ici, un broker simple en mémoire pour STOMP. |
| **Builder** | Façon lisible de construire un objet étape par étape (`TourStop.builder()...build()`, via Lombok `@Builder`). |
| **Cache** | Copie temporaire d'un résultat pour éviter de le recalculer. Ici dans Redis (`@Cacheable`). |
| **Cassandra** | Base de données NoSQL distribuée, utilisée par le projet. Interrogée en CQL. |
| **Clé de partition** | Partie de la clé Cassandra qui décide où sont rangées les lignes ; obligatoire pour lire efficacement. |
| **Clustering (colonne de)** | Partie de la clé Cassandra qui trie les lignes à l'intérieur d'une partition. |
| **Code de statut HTTP** | Nombre qui résume le résultat d'une requête (200 OK, 201 créé, 400 invalide, 401, 403, 404…). |
| **Composant (Angular)** | Morceau d'interface : classe TypeScript + template HTML + CSS (`@Component`). |
| **Conteneur** | Programme qui héberge le code et gère le cycle de vie des objets (Tomcat, conteneur Spring). |
| **Controller** | Classe qui reçoit les requêtes HTTP et renvoie les réponses (`@RestController`). |
| **CORS** | Règle des navigateurs qui bloque les appels entre origines différentes, sauf autorisation explicite du serveur. |
| **CQL** | *Cassandra Query Language*, langage de requêtes de Cassandra, proche du SQL. |
| **CRUD** | *Create, Read, Update, Delete* : les quatre opérations de base sur des données. |
| **CSRF** | Attaque qui fait exécuter une action à un utilisateur connecté via ses cookies. Protection désactivée ici car on utilise un JWT en en-tête. |
| **DAO** | *Data Access Object* : objet d'accès aux données. Nom du dossier `dao/` qui contient les repositories. |
| **Data binding** | Liaison entre les données de la classe et l'affichage dans Angular (`{{ }}`, `[ ]`, `( )`). |
| **Dénormalisation** | Copier volontairement la même donnée dans plusieurs tables pour lire plus vite (pratique normale en Cassandra). |
| **Dépendance (Maven/npm)** | Bibliothèque externe utilisée par le projet, déclarée dans `pom.xml` ou `package.json`. |
| **Dépendance (injection)** | Objet dont une classe a besoin pour fonctionner (ex. le Repository pour un Service). |
| **Directive** | Instruction Angular qui ajoute un comportement à un élément HTML (`routerLink`, `formControlName`). |
| **DispatcherServlet** | Servlet unique de Spring MVC qui reçoit toutes les requêtes et les envoie au bon controller. |
| **DTO** | *Data Transfer Object* : objet qui transporte les données entre front et back (`OrchardRequest`). |
| **Endpoint** | Une URL + un verbe HTTP de l'API (ex. `POST /api/harvest-requests`). |
| **Entité** | Classe Java qui représente une ligne d'une table (`@Table`). |
| **Enum** | Type Java avec une liste fixe de valeurs (`HarvestRequestStatus`). |
| **Événement métier** | Changement important détecté par `BusinessEventTracker` (ex. demande validée), historisé et notifié. |
| **FastAPI** | Framework Python pour créer des API ; utilisé par le service IA `oliveconnect-ai`. |
| **Filtre (servlet)** | Objet qui examine chaque requête avant le controller (`JwtAuthenticationFilter`). |
| **Frozen** | Mot-clé Cassandra : un UDT stocké comme un bloc indivisible dans une collection. |
| **Guard** | Fonction Angular qui autorise ou non l'accès à une route (`authGuard`). |
| **Hachage (hash)** | Transformation à sens unique d'une donnée (mot de passe, jeton) ; on ne peut pas revenir au texte d'origine. |
| **Hibernate** | Implémentation la plus connue de JPA. **Non utilisé** dans ce projet. |
| **HttpClient** | Service Angular qui envoie des requêtes HTTP et renvoie des Observables. |
| **Idempotent** | Qu'on peut exécuter plusieurs fois avec le même résultat (ex. `PressoirLinkService.sync()`). |
| **Index secondaire** | Index Cassandra sur une colonne qui n'est pas dans la clé (`@Indexed status`). |
| **Injection de dépendances (DI)** | Le framework fournit à un objet les objets dont il a besoin, au lieu que l'objet les crée lui-même. |
| **Intercepteur (Angular)** | Fonction qui modifie toutes les requêtes HTTP sortantes (`authInterceptor`). |
| **Intercepteur (Spring MVC)** | Objet appelé avant/après chaque controller (`ActionScopeInterceptor`). |
| **IoC** | *Inversion of Control* : c'est le framework, et non ton code, qui crée et relie les objets. |
| **Jackson** | Bibliothèque qui convertit les objets Java en JSON et inversement. |
| **Jakarta EE (ex-Java EE)** | Ensemble de spécifications Java pour les applications d'entreprise (Servlet, Validation, Mail, JPA…). |
| **JPA** | *Jakarta Persistence API* : spécification d'accès aux bases relationnelles. **Non utilisée** ici. |
| **JSON** | Format texte d'échange de données `{ "cle": "valeur" }`. |
| **JWT** | *JSON Web Token* : jeton signé qui prouve l'identité et le rôle de l'utilisateur à chaque requête. |
| **Keyspace** | Équivalent Cassandra d'une base de données (`oliveconnect`). |
| **Lazy loading** | Chargement d'une page Angular seulement quand on y va (`loadComponent`, `loadChildren`). |
| **Leaflet** | Bibliothèque JavaScript de cartes interactives. |
| **Lombok** | Bibliothèque qui génère à la compilation getters, setters, constructeurs (`@Data`, `@Builder`). |
| **LWT** | *Lightweight Transaction* : écriture Cassandra conditionnelle (`... IF used = false`). |
| **Mapper** | Classe qui convertit une entité en DTO et inversement (`BenneMapper`). |
| **Maven** | Outil Java qui gère les dépendances et construit le projet (`pom.xml`, `mvnw`). |
| **Micrometer / Prometheus** | Outils de mesure : Micrometer produit des métriques, Prometheus les collecte. |
| **Multipart** | Format d'envoi HTTP qui combine des fichiers et des données (justificatif, photo). |
| **NgModule** | Ancien système de modules Angular. **Absent** du projet (tout est standalone). |
| **NoSQL** | Famille de bases de données non relationnelles (Cassandra, MongoDB, Redis…). |
| **Observable** | Flux de valeurs asynchrones (RxJS) auquel on s'abonne avec `subscribe`. |
| **ORM** | *Object-Relational Mapping* : outil qui traduit objets ⇄ tables (JPA/Hibernate ; ici l'équivalent est Spring Data Cassandra). |
| **Pipe (Angular)** | Transformation d'une valeur à l'affichage (`{{ date \| ldate }}`, `{{ key \| t }}`). |
| **Pipe (RxJS)** | Méthode `.pipe(...)` qui applique des opérateurs à un Observable (`finalize`, `catchError`). |
| **Projection** | Copie d'une même donnée dans une autre table, organisée pour une autre requête (`tours_all`). |
| **Record (Java)** | Classe courte et immuable (`public record OrchardRequest(...)`), utilisée pour les DTO. |
| **Redis** | Base clé-valeur en mémoire, utilisée ici comme cache. |
| **Repository** | Interface d'accès aux données d'une table (`OrchardRepository extends CassandraRepository`). |
| **REST** | Style d'API : ressources identifiées par des URL, verbes HTTP, JSON, sans état. |
| **Rôle** | Profil d'un utilisateur qui détermine ses droits (`ADMIN`, `FARMER`…). |
| **Route** | Association URL → page dans Angular (`app.routes.ts`). |
| **RxJS** | Bibliothèque de programmation réactive (Observables) utilisée par Angular. |
| **Service (Angular)** | Classe `@Injectable` qui contient une logique partagée, souvent des appels HTTP. |
| **Service (Spring)** | Classe `@Service` qui contient la logique métier. |
| **Servlet** | Classe Java (spécification Jakarta) qui reçoit une requête HTTP et produit une réponse. |
| **Signal** | Valeur réactive d'Angular : l'affichage se met à jour quand elle change (`signal()`, `computed()`). |
| **Singleton** | Objet dont il n'existe qu'une seule instance (beans Spring, services Angular `providedIn: 'root'`). |
| **SockJS** | Bibliothèque qui fournit une connexion de type WebSocket même quand le réseau la bloque. |
| **SPA** | *Single Page Application* : application web qui ne recharge jamais la page entière. |
| **Spécification** | Contrat (interfaces + règles) défini par Jakarta EE ; une implémentation le réalise. |
| **Spring Boot** | Surcouche de Spring qui simplifie la configuration (starters, auto-configuration, serveur embarqué). |
| **Spring Data Cassandra** | Module Spring qui mappe les classes Java sur les tables Cassandra et génère les repositories. |
| **Spring Security** | Module Spring qui gère authentification, autorisation, CORS, etc. |
| **Standalone (composant)** | Composant Angular autonome, qui déclare lui-même ses `imports`, sans NgModule. |
| **Starter** | Dépendance Spring Boot qui regroupe plusieurs bibliothèques compatibles (`spring-boot-starter-webmvc`). |
| **Stateless (sans état)** | Le serveur ne garde pas de session : chaque requête porte son JWT. |
| **STOMP** | Protocole de messagerie simple posé sur WebSocket (destinations, abonnements). |
| **Template** | HTML d'un composant Angular, enrichi de syntaxe (`@if`, `@for`, `{{ }}`). |
| **ThreadLocal** | Variable Java propre à chaque fil d'exécution ; utilisée par `ActionScope` pour avoir un panier par requête. |
| **Tomcat** | Serveur/conteneur de servlets, embarqué dans le `.jar` Spring Boot. |
| **Tournée** | Sortie d'une équipe de récolte, un jour donné, qui passe par plusieurs vergers puis va au pressoir. |
| **Transaction** | Groupe d'écritures « tout ou rien ». Cassandra n'en propose pas sur plusieurs tables. |
| **TypeScript** | JavaScript avec des types ; langage du frontend Angular. |
| **UDT** | *User Defined Type* : type composé Cassandra stocké dans une colonne (`tour_stop`). |
| **Upsert** | Écriture qui insère ou remplace selon que la ligne existe ; comportement normal de Cassandra. |
| **UUID** | Identifiant unique de 128 bits généré aléatoirement (`UUID.randomUUID()`). |
| **Validation** | Vérification que les données reçues respectent des règles (`@Valid`, `Validators.required`). |
| **Verger** | Parcelle d'oliviers appartenant à un agriculteur (`Orchard`). |
| **WebSocket** | Connexion permanente navigateur ⇄ serveur qui permet au serveur d'envoyer des messages à tout moment. |
| **Zone.js** | Bibliothèque qui permet à Angular de détecter automatiquement les changements après un événement. |
