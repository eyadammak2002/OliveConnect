# 06 — Sécurité, configuration, erreurs et lancement du projet

## 1. Authentification et autorisation : les deux questions

- **Authentification** = « **qui es-tu ?** » → prouvé par l'e-mail + mot de passe, puis par le **jeton JWT**.
- **Autorisation** = « **as-tu le droit ?** » → décidé d'après le **rôle** contenu dans le jeton.

> Analogie : à l'entrée d'un festival, on vérifie ta pièce d'identité une fois (authentification) et on te donne un **bracelet** (le JWT). Ensuite, chaque scène regarde seulement la couleur du bracelet (autorisation) pour te laisser entrer ou non.

## 2. Vue d'ensemble de la sécurité

```mermaid
flowchart TB
    REQ["Requête HTTP"] --> CH{"URL commence par<br/>/actuator ?"}
    CH -- oui --> ACT["Chaîne 1 : MonitoringSecurityConfig<br/>/actuator/health : public<br/>le reste : HTTP Basic, rôle METRICS"]
    CH -- non --> CORS["Chaîne 2 : SecurityConfig<br/>1. CORS"]
    CORS --> JWTF["2. JwtAuthenticationFilter<br/>lit Authorization: Bearer ..."]
    JWTF -->|"jeton invalide / expiré"| E401["401"]
    JWTF --> RULES["3. Règles d'URL<br/>authorizeHttpRequests(...)"]
    RULES -->|"rôle insuffisant"| E403["403"]
    RULES --> CTRL["Controller"]
    CTRL --> PRE["4. @PreAuthorize sur la méthode<br/>(ressources, pressoirs, incidents, journal)"]
    PRE -->|"rôle insuffisant"| E403
    PRE --> SVC["5. Contrôles métier dans le service<br/>(ex. le verger appartient-il à cet agriculteur ?)"]
    SVC -->|"pas à lui"| E404["404"]
```

**Comment lire ce schéma :** une requête traverse plusieurs « portes » successives, de haut en bas. Elle peut être arrêtée à chaque porte avec le code indiqué. Les portes 3 et 4 sont deux mécanismes Spring Security différents ; la porte 5 est écrite à la main dans les services.

### 2.1 Spring Security et la chaîne de filtres

**Spring Security** est la bibliothèque qui protège l'application. Elle fonctionne comme une **chaîne de filtres** (des objets qui examinent chaque requête avant le controller, voir les servlets au fichier 01).

Le projet définit **deux** chaînes (`SecurityFilterChain`) :
1. `MonitoringSecurityConfig.actuatorSecurityChain` (`@Order(HIGHEST_PRECEDENCE)`, ne concerne que `/actuator/**`) : identifiant/mot de passe (`METRICS_USER`, `METRICS_PASSWORD`) pour Prometheus ;
2. `SecurityConfig.filterChain` : tout le reste de l'API.

### 2.2 `SecurityConfig.filterChain` expliqué ligne par ligne

```java
http.cors(Customizer.withDefaults())                 // applique la config CORS (section 3)
    .csrf(csrf -> csrf.disable())                     // CSRF inutile : pas de cookie de session (voir encadré)
    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // aucune session serveur
    .authorizeHttpRequests(auth -> auth
        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()   // les pages d'erreur internes
        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()     // requêtes « preflight » CORS
        .requestMatchers("/ws", "/ws/**").permitAll()               // WebSocket (sécurisé à part, STOMP)
        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/accept-invitation",
                "/api/auth/registration-requests").permitAll()     // routes publiques
        .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
        .requestMatchers("/api/orchards/**").hasRole("FARMER")
        .requestMatchers(HttpMethod.PATCH, "/api/harvest-requests/*/approve",
                "/api/harvest-requests/*/reject").hasRole("COLLECTION_MANAGER")
        .requestMatchers("/api/harvest-requests/**").denyAll()      // tout le reste de ce préfixe : refusé
        ...
        .anyRequest().authenticated())                              // par défaut : être connecté
    .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
```

Points clés :
- Les règles sont lues **dans l'ordre** : la **première** qui correspond gagne. Les règles précises doivent donc venir avant les générales.
- `hasRole("FARMER")` vérifie l'autorité `ROLE_FARMER` créée par le filtre JWT.
- Le projet suit le principe du **refus par défaut** : après les règles autorisées d'un préfixe, un `denyAll()` ferme tout le reste (ex. `/api/harvest-requests/**`, `/api/tours/**`, `/api/admin/**`).
- Pour `/api/admin/**` et `/api/stats/**`, un appel **sans jeton** renvoie **401** ; ailleurs, la réponse par défaut est **403**.

> **Pourquoi désactiver CSRF ?** L'attaque CSRF exploite le fait que le navigateur envoie **automatiquement** les cookies. Ici, le jeton est stocké dans `sessionStorage` et envoyé **manuellement** dans l'en-tête `Authorization` par l'intercepteur Angular : un site pirate ne peut pas le faire envoyer. La protection CSRF n'est donc pas nécessaire.

### 2.3 `@PreAuthorize` : la sécurité au niveau des méthodes

Activée par `@EnableMethodSecurity` dans `ResourcesMethodSecurityConfig`. Utilisée par les controllers des ressources, pressoirs, réceptions, incidents, événements et journal, avec des constantes de `ResourceRoles` :

```java
@PostMapping
@PreAuthorize("hasRole('MILL_MANAGER')")
public IncidentResponse report(...) { ... }
```

### 2.4 JWT

| Étape | Où | Détail |
|---|---|---|
| Création | `JwtService.generateToken` | `subject` = UUID, `role`, date d'émission, expiration **24 h** (`app.jwt.expiration=PT24H`), signature **HMAC** avec `app.jwt.secret` (Base64, ≥ 32 octets) |
| Envoi | `auth.interceptor.ts` | `Authorization: Bearer <jeton>` sur chaque requête |
| Vérification HTTP | `JwtAuthenticationFilter` | signature + expiration + rôle présent ; sinon 401 JSON |
| Vérification WebSocket | `WebSocketConfig.JwtStompChannelInterceptor` | à la trame `CONNECT` |
| Stockage côté client | `AuthService` | `sessionStorage` (effacé à la fermeture de l'onglet) |
| Déconnexion | `AuthService.logout()` | supprime le jeton localement (il n'y a pas de liste noire côté serveur : le jeton reste techniquement valide jusqu'à son expiration) |

### 2.5 Mots de passe

Hachés avec **BCrypt** (`SecurityConfig.passwordEncoder()` → `BCryptPasswordEncoder`). BCrypt ajoute un **sel** aléatoire et est volontairement lent, ce qui rend les attaques par force brute coûteuses. Les jetons d'invitation sont, eux, stockés sous forme de **hash SHA-256**.

### 2.6 Côté Angular : guard et intercepteur

- `authGuard` (fichier 04) : empêche **d'afficher** une page sans être connecté ou avec un mauvais rôle → redirection vers `/login` ou vers la page d'accueil du rôle.
- `authInterceptor` : ajoute le jeton ; sur une réponse **401**, déconnecte et renvoie à `/login`.

Ces protections améliorent l'expérience, mais **la vraie sécurité est côté serveur**.

## 3. CORS

**CORS** (*Cross-Origin Resource Sharing*) : par défaut, un navigateur **interdit** à une page venant de `http://localhost:4200` (Angular) d'appeler `http://localhost:8080` (Spring), car ce sont deux « origines » différentes. Le serveur doit dire explicitement quelles origines il accepte.

Configuration dans `SecurityConfig.corsConfigurationSource()` :

```java
config.setAllowedOriginPatterns(allowedOrigins);   // app.cors.allowed-origins
config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
config.setAllowedHeaders(List.of("*"));
config.setExposedHeaders(List.of("Content-Disposition"));   // pour télécharger un fichier avec son nom
```

```properties
app.cors.allowed-origins=${CORS_ALLOWED_ORIGINS:http://localhost:4200,https://*.vercel.app}
```

Une configuration séparée, limitée à `GET`/`POST`/`OPTIONS`, s'applique à `/ws`. Il n'y a aucun `@CrossOrigin` dans les controllers : tout est centralisé.

En production derrière la passerelle Nginx, Angular appelle une URL **relative** (`''`, même origine) : plus besoin de CORS (voir `api.config.ts`).

## 4. Validation des données

1. **Côté Angular** : `Validators.required`, etc., dans les formulaires réactifs (confort de l'utilisateur).
2. **Côté Spring** : annotations Bean Validation sur les DTO + `@Valid` dans le controller. Si une règle échoue, Spring lève `MethodArgumentNotValidException` **avant** d'appeler le service.
3. **Règles métier** dans les services (créneau libre, capacité suffisante, statut compatible…) → `IllegalArgumentException` ou exception métier.

## 5. Gestion centralisée des erreurs (`@RestControllerAdvice`)

[GlobalExceptionHandler.java](../../oliveconnectBE/src/main/java/oliveconnectBE/exception/GlobalExceptionHandler.java) est annoté `@RestControllerAdvice` : c'est un « filet » sous **tous** les controllers. Chaque méthode `@ExceptionHandler` transforme une exception en réponse JSON avec le bon code HTTP.

```java
@ExceptionHandler(ResourceNotFoundException.class)
public ResponseEntity<Map<String, String>> notFound(ResourceNotFoundException ex) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
}

@ExceptionHandler(MethodArgumentNotValidException.class)
public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException ex) {
    // { "nomDuChamp": "message", ... } pour chaque champ invalide
}
```

| Exception | Code HTTP |
|---|---|
| `ResourceNotFoundException` | 404 |
| `EmailAlreadyUsedException`, `DuplicateOliveVarietyException`, `DuplicateRegistrationRequestException`, `InvalidRegistrationRequestException` | 409 |
| `IllegalArgumentException`, `HarvestRequestNotEditableException`, `InvalidOliveVarietyException`, `InvalidDiagnosisImageException`, `InvalidInvitationException`, `InvalidRegistrationDocumentException`, `MethodArgumentNotValidException` | 400 |
| `InvalidCredentialsException` | 401 |
| `InvalidStatsQueryException` | 422 |
| `DiagnosisAiUnavailableException`, `InvitationDeliveryException` | 502 |
| `DiagnosisImageStorageException`, `RegistrationDocumentStorageException` | 500 |

Grâce à ce format commun (`{ "error": "message" }`), Angular affiche toujours le message avec `error.error.error` (voir `showError` dans `HarvestRequestsPage`).

> Avantage : les services se contentent de `throw new ResourceNotFoundException("Verger introuvable.")` sans se soucier du HTTP. C'est la **séparation des responsabilités**.

## 6. Autres éléments de configuration

| Élément | Fichier | Rôle |
|---|---|---|
| Variables d'environnement | `oliveconnectBE/.env` (non versionné), modèle `.env.example` | Secrets : `ASTRA_DB_TOKEN`, `JWT_SECRET`, `MAIL_*`, `ROBOFLOW_API_KEY`, `METRICS_*` |
| Import du `.env` | `spring.config.import=optional:file:../.env[.properties],optional:file:./.env[.properties]` | Spring lit le `.env` comme un fichier de propriétés |
| Cache Redis | `CacheConfig` | Facultatif : si Redis est indisponible, l'application lit directement la base |
| Langue | `Lang` (`AcceptHeaderLocaleResolver`) | Les textes calculés par le serveur suivent l'en-tête `Accept-Language` (fr par défaut) |
| Fuseau horaire | `ResourceTime.ZONE = Africa/Tunis` | Découpage des jours (réceptions, statistiques) |
| Taille des fichiers | `spring.servlet.multipart.max-file-size=5MB` | Justificatifs et photos |
| Actuator | `management.endpoints.web.exposure.include=health,prometheus` | Seulement deux points de supervision exposés |

## 7. Comment lancer le projet (étape par étape)

### 7.1 Prérequis

| Outil | Version | Pour |
|---|---|---|
| JDK | **21** | Backend |
| Maven | fourni (`mvnw` / `mvnw.cmd`) | Construire le backend |
| Node.js + npm | 20 (version de l'image Docker du front) | Frontend |
| Python | 3.x (facultatif) | Service de diagnostic IA |
| Accès Astra DB | jeton + bundle `secure-connect-connectolive.zip` | Base de données |
| Redis | facultatif | Cache |

### 7.2 Backend

1. Aller dans `oliveconnectBE/`.
2. Copier `.env.example` en `.env` et remplir **au minimum** :
   - `ASTRA_DB_TOKEN` (jeton Astra) et `ASTRA_DB_REGION` ;
   - `JWT_SECRET` : une clé aléatoire d'au moins 32 octets encodée en Base64 (par ex. générée avec `openssl rand -base64 48`) ;
   - `METRICS_USER` et `METRICS_PASSWORD` : **obligatoires**, sans valeur par défaut le backend ne démarre pas (`@Value("${METRICS_USER}")`) ;
   - `MAIL_USERNAME` / `MAIL_PASSWORD` si l'on veut envoyer des invitations ;
   - `ROBOFLOW_API_KEY` si l'on veut le diagnostic IA (sinon mettre `DIAGNOSIS_AI_AUTO_START=false`).
3. Lancer, **depuis le dossier `oliveconnectBE`** (pour que `./.env` soit trouvé) :
   ```bash
   # Windows
   mvnw.cmd spring-boot:run
   # Linux / macOS / Git Bash
   ./mvnw spring-boot:run
   ```
4. Vérifier : `http://localhost:8080/actuator/health` doit répondre `{"status":"UP"}`.

Au démarrage, plusieurs classes `ApplicationRunner` s'exécutent dans l'ordre : migration du modèle Cassandra, initialisation des demandes de récolte, catalogues de variétés et de pressoirs, synchronisation des pressoirs, puis lancement du service IA (si activé).

### 7.3 Frontend

```bash
cd oliveconnectFE
npm install        # une seule fois : télécharge les dépendances
npm start          # = ng serve
```

Ouvrir `http://localhost:4200`. En local, `api.config.ts` envoie les appels vers `http://localhost:8080`.

### 7.4 Service IA (facultatif)

Le backend le démarre **tout seul** (`DiagnosisAiProcessManager`) si `app.diagnosis.auto-start=true` et si Python et les dépendances sont installés dans `oliveconnect-ai/` :

```bash
cd oliveconnect-ai
python -m venv venv
venv\Scripts\activate          # Windows (source venv/bin/activate sous Linux/macOS)
pip install -r requirements.txt
```

### 7.5 Tests

```bash
cd oliveconnectBE && mvnw.cmd test     # 20 fichiers de tests backend
cd oliveconnectFE && npm test          # tests Angular (Karma + Jasmine)
```

### 7.6 Déploiement (pour information)

- Backend : image Docker (`oliveconnectBE/Dockerfile`, `eclipse-temurin:21-jre`), hébergé sur Render.
- Frontend : image Nginx (`oliveconnectFE/Dockerfile`) ou Vercel (`vercel.json`).
- Intégration continue et contrôles de sécurité : `Jenkinsfile`, `.github/workflows/`, `security/`, documentés dans `docs/devsecops/`.
