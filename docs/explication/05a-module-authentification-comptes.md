# 05a — Module Authentification, comptes et adhésions

## 1. Rôle fonctionnel

Ce module répond à la question **« qui es-tu et qu'as-tu le droit de faire ? »** :

- **Connexion** avec e-mail + mot de passe → le serveur renvoie un **jeton JWT**.
- **Demande d'adhésion** : un visiteur (futur agriculteur) remplit un formulaire et joint un justificatif (PDF/image).
- **Validation par l'administrateur** : s'il approuve, un compte `FARMER` est créé et une **invitation par e-mail** est envoyée.
- **Activation** : l'utilisateur clique sur le lien reçu et choisit son mot de passe.
- **Gestion des comptes** par l'admin : créer directement, inviter, modifier le rôle, supprimer.
- **Profil agriculteur** : l'agriculteur complète ses informations d'exploitation.
- **Langue préférée** (fr / en) mémorisée dans le compte.

> Il n'y a **pas d'inscription libre** : personne ne choisit son propre rôle. Seul l'admin crée des comptes (directement ou après une demande d'adhésion).

## 2. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `controller/AuthController.java` | Endpoints publics et du compte connecté : `/login`, `/registration-requests`, `/accept-invitation`, `/me`, `/me/language` |
| `controller/UserController.java` | Gestion des comptes par l'admin + traitement des demandes d'adhésion |
| `controller/FarmerController.java` | Profil agriculteur : `/me` pour l'agriculteur, liste et modification pour l'admin |
| `service/interfaces/AuthService.java` + `impl/AuthServiceImpl.java` | Connexion, activation par invitation, utilisateur courant, langue |
| `service/interfaces/UserService.java` + `impl/UserServiceImpl.java` | Créer / inviter / lister / modifier / supprimer un compte |
| `service/interfaces/RegistrationRequestService.java` + `impl/RegistrationRequestServiceImpl.java` | Recevoir, lister, approuver, refuser une demande d'adhésion |
| `service/interfaces/FarmerService.java` + `impl/FarmerServiceImpl.java` | Lire / modifier le profil agriculteur |
| `service/interfaces/EmailService.java` + `impl/EmailServiceImpl.java` | Envoi de l'e-mail d'invitation (SMTP) |
| `service/impl/RegistrationDocumentStorageService.java` | Enregistre le justificatif sur disque et le relit |
| `security/JwtService.java` | Crée et vérifie les jetons JWT |
| `security/JwtAuthenticationFilter.java` | Lit le jeton de chaque requête et authentifie l'utilisateur |
| `security/SecurityConfig.java` | Règles d'accès par URL et par rôle, CORS, hachage des mots de passe |
| `dao/UserRepository.java` | Table `users` |
| `dao/UserByEmailRepository.java` | Table d'index `users_by_email` (e-mail → id) |
| `dao/InvitationTokenRepository.java` | Table `invitation_tokens` (+ marquage « utilisé » atomique) |
| `dao/RegistrationRequestRepository.java` | Table `registration_requests` |
| `dao/FarmerRepository.java` | Table `farmers` |
| `entities/User.java`, `UserByEmail.java`, `InvitationToken.java`, `RegistrationRequest.java`, `Farmer.java` | Les lignes des tables ci-dessus |
| `entities/enums/Role.java`, `RegistrationRequestStatus.java`, `AgriculturalStatus.java` | Valeurs autorisées |
| `dto/LoginRequest.java`, `AuthResponse.java`, `AuthUserResponse.java` | Entrée/sortie de la connexion |
| `dto/AcceptInvitationRequest.java` | Jeton d'invitation + mot de passe choisi |
| `dto/RegistrationRequestSubmission.java`, `RegistrationRequestResponse.java`, `RegistrationDocumentDownload.java`, `RegistrationApprovalRequest.java` | Demande d'adhésion |
| `dto/UserCreateRequest.java`, `UserInvitationRequest.java`, `UserUpdateRequest.java`, `UserResponse.java` | Gestion des comptes |
| `dto/FarmerProfileRequest.java`, `FarmerProfileResponse.java` | Profil agriculteur |
| `dto/MessageResponse.java` | Réponse simple `{ "message": "..." }` |
| `mapper/UserMapper.java` | `User` → `UserResponse` (sans le hash du mot de passe) |
| `events/AccountEventTracker.java` | Enregistre les événements de compte (connexion, création, activation…) dans le journal |
| `exception/InvalidCredentialsException.java` (401), `InvalidInvitationException.java` (400), `EmailAlreadyUsedException.java` (409), `DuplicateRegistrationRequestException.java` / `InvalidRegistrationRequestException.java` (409), `InvalidRegistrationDocumentException.java` (400), `RegistrationDocumentStorageException.java` (500), `InvitationDeliveryException.java` (502) | Erreurs du module |

### Frontend

| Fichier | Rôle |
|---|---|
| `pages/auth/login-page.ts/.html/.css` | Formulaire de connexion |
| `pages/auth/registration-request-page.*` | Formulaire de demande d'adhésion avec justificatif |
| `pages/auth/accept-invitation-page.*` | Choix du mot de passe à partir du lien reçu |
| `pages/users/users-page.*` | Écran admin : comptes + demandes d'adhésion en attente |
| `pages/farmers/farmers-page.*` | Profil agriculteur (`/farmer/profile`) et liste admin (`/farmers`) |
| `services/auth.service.ts` | Connexion, stockage du jeton, utilisateur courant (signal) |
| `services/auth.guard.ts` | Bloque les routes selon la connexion et le rôle |
| `services/auth.interceptor.ts` | Ajoute `Authorization: Bearer ...` à chaque requête, gère les 401 |
| `services/role-home-route.ts` | Page d'accueil de chaque rôle après connexion |
| `services/user.service.ts` | Appels `/api/users` |
| `services/farmer-profile.service.ts` | Appels `/api/farmers` |
| `models/auth.model.ts`, `user.model.ts`, `farmer.model.ts`, `farmer-profile.model.ts` | Types TypeScript des données |

## 3. Schéma des liens entre fichiers

```mermaid
flowchart LR
    subgraph Angular
      LP["login-page"] --> AS["auth.service"]
      RRP["registration-request-page"] --> AS
      AIP["accept-invitation-page"] --> AS
      UP["users-page"] --> US["user.service"]
      FP["farmers-page"] --> FPS["farmer-profile.service"]
      INT["auth.interceptor"] -.-> AS
      GRD["auth.guard"] -.-> AS
    end
    AS -->|"/api/auth/**"| AC["AuthController"]
    US -->|"/api/users/**"| UC["UserController"]
    FPS -->|"/api/farmers/**"| FC["FarmerController"]
    AC --> ASI["AuthServiceImpl"]
    AC --> RRS["RegistrationRequestServiceImpl"]
    UC --> USI["UserServiceImpl"]
    UC --> RRS
    FC --> FSI["FarmerServiceImpl"]
    ASI --> JWT["JwtService"]
    RRS --> USI
    USI --> EM["EmailServiceImpl"]
    RRS --> DOC["RegistrationDocumentStorageService"]
    ASI & USI --> UR["UserRepository"] --> T1[("users")]
    ASI & USI --> UER["UserByEmailRepository"] --> T2[("users_by_email")]
    ASI & USI --> ITR["InvitationTokenRepository"] --> T3[("invitation_tokens")]
    RRS --> RRR["RegistrationRequestRepository"] --> T4[("registration_requests")]
    FSI --> FR["FarmerRepository"] --> T5[("farmers")]
```

**Comment lire ce schéma :** à gauche les fichiers Angular, au milieu les Controllers et Services Spring, à droite les Repositories et les tables Cassandra (cylindres). Les flèches pointillées indiquent que le guard et l'intercepteur utilisent le service d'authentification sans être appelés par une page.

## 4. Diagrammes de séquence

### 4.1 Se connecter

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant LP as LoginPage
    participant AS as AuthService (Angular)
    participant F as JwtAuthenticationFilter
    participant AC as AuthController
    participant ASI as AuthServiceImpl
    participant UER as UserByEmailRepository
    participant UR as UserRepository
    participant DB as Cassandra
    participant JWT as JwtService

    U->>LP: saisit e-mail + mot de passe, clique « Se connecter »
    LP->>AS: login(form)
    AS->>F: POST /api/auth/login {email, password}
    Note over F: pas d'en-tête Bearer → laisse passer<br/>(route publique dans SecurityConfig)
    F->>AC: login(@Valid LoginRequest)
    AC->>ASI: login(request)
    ASI->>UER: findById(email en minuscules)
    UER->>DB: SELECT * FROM users_by_email WHERE email=?
    DB-->>ASI: userId
    ASI->>UR: findById(userId)
    UR->>DB: SELECT * FROM users WHERE id=?
    DB-->>ASI: User
    ASI->>ASI: compte activé ? rôle valide ?<br/>passwordEncoder.matches(mdp, hash BCrypt)
    alt mot de passe faux
        ASI-->>AC: throw InvalidCredentialsException
        AC-->>AS: 401 {"error": "..."}
        AS-->>LP: error → message « identifiants incorrects »
    else correct
        ASI->>JWT: generateToken(user, role)
        JWT-->>ASI: "eyJhbGciOi..."
        ASI-->>AC: AuthResponse(token, user)
        AC-->>AS: 200 {token, user}
        AS->>AS: sessionStorage.setItem(jeton)<br/>userState.set(user)
        AS-->>LP: next({user})
        LP->>LP: router.navigateByUrl(roleHomeRoute(role))
    end
```

**Comment lire ce schéma :** le temps s'écoule de haut en bas. Chaque flèche pleine est un appel, chaque flèche pointillée une réponse. Le bloc `alt / else` montre les deux issues possibles.

### 4.2 Demander une adhésion (visiteur)

```mermaid
sequenceDiagram
    actor V as Visiteur
    participant RP as RegistrationRequestPage
    participant AS as AuthService
    participant AC as AuthController
    participant RRS as RegistrationRequestServiceImpl
    participant DOC as RegistrationDocumentStorageService
    participant RRR as RegistrationRequestRepository
    participant NS as NotificationService

    V->>RP: remplit le formulaire + choisit un PDF
    RP->>AS: requestRegistration(data, fichier)
    AS->>AC: POST /api/auth/registration-requests (multipart : "request" JSON + "supportingDocument")
    AC->>RRS: submit(@Valid request, fichier)
    RRS->>RRS: e-mail déjà utilisé ? demande déjà PENDING ?
    RRS->>DOC: store(fichier)
    DOC-->>RRS: clé du document
    RRS->>RRR: save(RegistrationRequest status=PENDING)
    RRS->>NS: notifyRole(ADMIN, "Nouvelle demande d'inscription")
    RRS-->>AC: MessageResponse
    AC-->>AS: 202 Accepted
    AS-->>RP: affiche « demande transmise »
```

**Comment lire ce schéma :** le visiteur n'a pas de compte ; sa demande est enregistrée en attente et les administrateurs sont notifiés. Le code `202 Accepted` signifie « reçu, traitement plus tard ».

### 4.3 Approuver une adhésion puis activer le compte

```mermaid
sequenceDiagram
    actor A as Admin
    participant UP as UsersPage
    participant UC as UserController
    participant RRS as RegistrationRequestServiceImpl
    participant USI as UserServiceImpl
    participant DB as Cassandra
    participant EM as EmailServiceImpl
    actor F as Futur agriculteur
    participant AIP as AcceptInvitationPage
    participant ASI as AuthServiceImpl

    A->>UP: clique « Approuver »
    UP->>UC: POST /api/users/registration-requests/{email}/approve
    UC->>RRS: approve(email)
    RRS->>USI: invite(email, nom, Role.FARMER)
    USI->>DB: save User (enabled=false), UserByEmail
    USI->>USI: jeton aléatoire 32 octets → hash SHA-256
    USI->>DB: save InvitationToken(hash, expire dans 24 h)
    USI->>EM: sendInvitation(email, lien /accept-invitation?token=...)
    alt l'envoi SMTP échoue
        USI->>DB: supprime jeton, index e-mail et compte
        USI-->>UC: InvitationDeliveryException → 502
    end
    RRS->>DB: RegistrationRequest.status = APPROVED
    UC-->>UP: 201 + UserResponse
    F->>AIP: ouvre le lien reçu, choisit un mot de passe
    AIP->>ASI: POST /api/auth/accept-invitation {token, password}
    ASI->>DB: findById(hash(token)) : non utilisé ? non expiré ?
    ASI->>DB: UPDATE ... SET used=true IF used=false
    ASI->>DB: User.passwordHash = BCrypt(mdp), enabled = true
    ASI-->>AIP: "Compte activé avec succès"
```

**Comment lire ce schéma :** deux personnes interviennent à des moments différents : l'admin (en haut) puis le futur agriculteur (en bas), qui clique sur le lien de l'e-mail. Le bloc `alt` montre l'annulation propre si l'e-mail ne part pas.

### 4.4 Gérer les comptes (admin) — lister, modifier, supprimer

```mermaid
sequenceDiagram
    actor A as Admin
    participant UP as UsersPage
    participant US as user.service
    participant UC as UserController
    participant USI as UserServiceImpl
    participant DB as Cassandra

    A->>UP: ouvre /users
    UP->>US: findAll()
    US->>UC: GET /api/users (ROLE_ADMIN exigé)
    UC->>USI: findAll()
    USI->>DB: SELECT * FROM users
    USI-->>UP: liste de UserResponse (via UserMapper)
    A->>UP: modifie le rôle d'un compte
    UP->>UC: PUT /api/users/{id} {fullName, role}
    UC->>USI: update(id, req)
    USI->>DB: save(user)
    A->>UP: supprime un compte
    UP->>UC: DELETE /api/users/{id}
    UC->>USI: delete(id)
    USI->>DB: delete users_by_email puis users
    UC-->>UP: 204 No Content
```

**Comment lire ce schéma :** trois actions successives de l'admin sur la même page ; chacune descend jusqu'à la base et remonte.

## 5. Explication des méthodes importantes

### `AuthServiceImpl.login(LoginRequest)`

1. Met l'e-mail en minuscules et sans espaces.
2. Cherche l'id dans `users_by_email`, puis le compte dans `users`. Introuvable → `InvalidCredentialsException` (401).
3. Vérifie que le compte est **activé**, a un **rôle connu** et que le mot de passe correspond : `passwordEncoder.matches(...)` compare le mot de passe saisi au **hash BCrypt** stocké (on ne stocke jamais le mot de passe en clair).
4. Enregistre l'événement de connexion et un compteur Prometheus.
5. Génère un JWT et renvoie `AuthResponse(token, user)`.

> Le message d'erreur est **le même** que l'e-mail n'existe pas ou que le mot de passe soit faux : cela empêche un attaquant de deviner quels e-mails ont un compte.

### `JwtService.generateToken(User, Role)`

```java
return Jwts.builder()
        .subject(user.getId().toString())        // qui : l'UUID de l'utilisateur
        .claim("role", role.name())               // son rôle
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(expiration)))   // valable 24 h (app.jwt.expiration)
        .signWith(signingKey)                     // signature HMAC avec la clé secrète
        .compact();
```

Un **JWT** (*JSON Web Token*) est une chaîne en 3 parties `en-tête.contenu.signature`. Le contenu est lisible par tous, mais la **signature** prouve qu'il a été créé par le serveur : impossible de changer son rôle sans connaître la clé secrète. Le constructeur refuse une clé de moins de 32 octets.

### `JwtAuthenticationFilter.doFilterInternal(...)`

S'exécute **une fois par requête**, avant les controllers :
1. Pas d'en-tête `Authorization: Bearer ...` → on laisse passer **sans** identité (Spring Security refusera ensuite si la route est protégée).
2. Sinon, on vérifie le jeton (`jwtService.parse`). Invalide ou expiré → **401** immédiat.
3. Valide → on crée une `Authentication` avec `subject` = id utilisateur et l'autorité `ROLE_<rôle>`, et on la place dans le `SecurityContextHolder`. Les controllers la récupèrent avec le paramètre `Authentication authentication` (`authentication.getName()` = l'UUID).

### `UserServiceImpl.invite(UserInvitationRequest)`

1. Refuse si l'e-mail existe déjà (409).
2. Crée le `User` **désactivé** (`enabled=false`), sans mot de passe.
3. Génère un jeton aléatoire avec `SecureRandom`, n'enregistre que son **hash SHA-256** (si la base fuit, les liens restent inutilisables), valable 24 h.
4. Envoie l'e-mail. En cas d'échec SMTP, **supprime** tout ce qui vient d'être créé (compensation manuelle, puisqu'il n'y a pas de transaction).

### `AuthServiceImpl.acceptInvitation(...)`

Vérifie le jeton (existe, non utilisé, non expiré), puis appelle `invitationTokenRepository.markAsUsedIfUnused(hash)`, une requête CQL **conditionnelle** (`... IF used = false`). Si deux clics arrivent en même temps, un seul réussit. Ensuite : mot de passe haché en BCrypt, compte activé.

### `FarmerServiceImpl.findById / loadProfile`

Si l'agriculteur n'a pas encore de ligne dans `farmers`, son profil est **pré-rempli** à partir de sa demande d'adhésion (`fromRegistrationDetails`) : il n'a pas à tout ressaisir.

### Côté Angular : `AuthService.ensureAuthenticated()`

Appelé par le guard à chaque navigation :
- pas de jeton, ou jeton expiré (lu dans la partie `exp` du JWT) → session effacée, retour `null` ;
- utilisateur déjà en mémoire → renvoyé tout de suite ;
- sinon → `GET /api/auth/me` pour recharger l'utilisateur (après un rafraîchissement de page par exemple).

Le jeton est stocké dans **`sessionStorage`** : il disparaît quand on ferme l'onglet.
