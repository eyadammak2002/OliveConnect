![Figure 3 : Diagramme de cas d'utilisation « Authentification et gestion des comptes »](01-authentification-et-comptes.png)

Figure 3 : Diagramme de cas d'utilisation « Authentification et gestion des comptes »

# 01 — Authentification et gestion des comptes

## 1. Objectif du diagramme

Ce diagramme décrit l'**accès à la plateforme** et le **cycle de vie des comptes** :
- la demande d'inscription du visiteur et son traitement par l'administrateur ;
- la création des comptes, par saisie directe ou par invitation ;
- l'activation du compte ;
- la connexion et la gestion des profils.

C'est le **seul** diagramme où l'authentification apparaît comme cas d'utilisation. Partout ailleurs, elle est une précondition (RG-T1).

Sources : §I.4 (« Visiteur […] peut demander son inscription » ; « Administrateur gère les comptes et les droits ») ; §III.1 Sécurité et Aide en ligne ; §V (« chaque utilisateur dispose d'un compte personnel »).

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Visiteur | principal | Demande son inscription, active son compte, consulte l'aide | §I.4 ; tant que le compte n'est pas activé, la personne n'est pas authentifiée |
| *Utilisateur authentifié* | principal abstrait | S'authentifie, gère son profil, consulte l'aide | Parent des six profils (diagramme 00b) |
| Administrateur | principal | Traite les demandes, crée et gère les comptes | §I.4 ; spécialise Utilisateur authentifié |
| Service de messagerie | secondaire (système) | Achemine le lien d'invitation par e-mail | Intervient réellement dans UC08 (`EmailService`, SMTP) |

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC01 | Demander son inscription | Visiteur | Haute |
| UC10 | Activer son compte | Visiteur | Haute |
| UC11 | Consulter l'aide en ligne | Visiteur, Utilisateur authentifié | Basse |
| UC02 | S'authentifier | Utilisateur authentifié | Haute |
| UC03 | Gérer son profil | Utilisateur authentifié | Moyenne |
| UC04 | Traiter une demande d'inscription | Administrateur | Haute |
| UC06 | Créer un compte utilisateur | Administrateur | Haute |
| UC07 | Attribuer un profil | (inclus dans UC06) | Haute |
| UC08 | Inviter par e-mail | (inclus dans UC04, extension de UC06) ; Service de messagerie | Haute |
| UC09 | Gérer les comptes utilisateurs | Administrateur | Haute |

## 4. Relations et justification

- **Généralisation `Administrateur -up-|> Utilisateur authentifié`**. L'administrateur hérite de UC02, UC03 et UC11. Seule cette spécialisation est dessinée ici, parce que l'administrateur a aussi ses propres cas dans ce diagramme. La hiérarchie complète des six profils est dans le diagramme 00b.
- **`UC04 <<include>> UC08`**. Approuver une demande crée **toujours** un compte Agriculteur provisoire et envoie **toujours** un lien d'invitation (`RegistrationRequestServiceImpl`). C'est un comportement systématique, d'où l'*include*.
- **`UC08 <<extend>> UC06`**. Point d'extension « mode de création ». L'administrateur choisit soit de saisir un mot de passe initial, soit d'**inviter** l'utilisateur, qui choisira lui-même son mot de passe. L'invitation est **optionnelle** lors d'une création directe, d'où l'*extend*. Le même cas UC08 est inclus dans UC04 et étend UC06 : UML l'autorise, car la nature de la relation dépend du cas de base.
- **`UC06 <<include>> UC07`**. Un compte n'existe pas sans profil : le choix du rôle est obligatoire à chaque création.
- **Relations non dessinées**, pour respecter la limite de trois relations par diagramme :
  - l'approbation (UC04) attribue aussi le profil `FARMER`, ce qui est décrit dans le scénario ;
  - la consultation du justificatif d'adhésion est une étape facultative de UC04 (étape 3).

## 5. Descriptions textuelles détaillées

### UC01 — Demander son inscription
- **Acteur principal** : Visiteur.
- **Objectif** : demander l'ouverture d'un compte d'agriculteur adhérent.
- **Préconditions** : le visiteur n'est pas connecté ; l'e-mail n'est lié à aucun compte.
- **Postconditions** : une `RegistrationRequest` est enregistrée au statut `PENDING` avec son justificatif ; les administrateurs sont notifiés.
- **Scénario nominal** :
  1. Le visiteur ouvre le formulaire d'inscription.
  2. Il saisit son nom, son e-mail, son téléphone et son statut agricole (`OWNER` ou `OPERATOR`), puis joint son justificatif d'adhésion.
  3. Le système vérifie le format des champs, l'unicité de l'e-mail et l'absence de demande en cours.
  4. Le système enregistre la demande, stocke le justificatif, notifie les administrateurs et confirme l'envoi.
- **Scénarios alternatifs** :
  - 2a. Le visiteur abandonne : rien n'est enregistré.
- **Scénarios d'exception** :
  - 3a. E-mail déjà utilisé : `EmailAlreadyUsedException`.
  - 3b. Demande déjà en attente : `DuplicateRegistrationRequestException`.
  - 3c. Justificatif absent ou de format refusé : erreur de validation.
- **Règles de gestion** :
  - RG01 : une seule demande `PENDING` par e-mail.
  - RG02 : seule l'inscription d'un agriculteur peut être demandée ; les autres profils sont créés par l'administrateur (UC06).
  - RG03 : le justificatif n'est visible que par l'administrateur.
- **Exigences non fonctionnelles** : formulaire court, utilisable sur mobile (§III.1).

### UC02 — S'authentifier
- **Acteur principal** : Utilisateur authentifié (tout profil).
- **Préconditions** : compte existant et activé.
- **Postconditions** : un jeton JWT signé, portant l'identifiant et le rôle, est remis au client.
- **Scénario nominal** :
  1. L'utilisateur saisit son e-mail et son mot de passe.
  2. Le système retrouve le compte (`users_by_email`) et vérifie le mot de passe haché (BCrypt) ainsi que l'activation.
  3. Le système émet le JWT (valable 24 h) et renvoie le profil.
  4. Le client affiche le menu propre au rôle.
- **Scénarios alternatifs** :
  - 4a. Première connexion : la visite guidée est proposée (UC11).
- **Scénarios d'exception** :
  - 2a. Identifiants invalides ou compte désactivé : message générique (`InvalidCredentialsException`).
  - 3a. Jeton expiré lors d'un appel ultérieur : réponse 401, retour à la connexion.
- **Règles de gestion** :
  - RG04 : tout endpoint, sauf `/api/public/**`, l'inscription et l'activation, exige un JWT valide.
  - RG05 : les droits sont vérifiés côté serveur (`@PreAuthorize`, `SecurityConfig`).
  - RG06 : aucun mot de passe n'est stocké en clair.
- **Exigences non fonctionnelles** : HTTPS en production ; une centaine de connexions simultanées (§III.1).

### UC04 — Traiter une demande d'inscription
- **Acteur principal** : Administrateur. **Acteur secondaire** : Service de messagerie (via UC08).
- **Préconditions** : au moins une demande `PENDING`.
- **Postconditions** :
  - en cas d'acceptation : demande `APPROVED`, compte `FARMER` désactivé créé, invitation envoyée ;
  - en cas de refus : demande `REJECTED`.
- **Scénario nominal** :
  1. L'administrateur affiche les demandes en attente, les plus récentes en premier.
  2. Il sélectionne une demande.
  3. Il peut consulter le justificatif joint (facultatif).
  4. Il approuve la demande.
  5. Le système crée le compte avec le profil Agriculteur et envoie l'invitation (UC08).
  6. Le système marque la demande `APPROVED` et journalise l'action.
- **Scénarios alternatifs** :
  - 4a. Refus : l'administrateur saisit un motif ; la demande passe à `REJECTED`.
- **Scénarios d'exception** :
  - 5a. Demande déjà traitée : `InvalidRegistrationRequestException`.
  - 5b. Échec SMTP : le compte provisoire est supprimé (`InvitationDeliveryException`) et la demande reste `PENDING`.
- **Règles de gestion** :
  - RG07 : une demande n'est traitée qu'une fois.
  - RG08 : un refus exige un motif.
  - RG09 : un compte n'est utilisable qu'après activation (UC10).

### UC06 — Créer un compte utilisateur
- **Acteur principal** : Administrateur.
- **Objectif** : créer les comptes du personnel de la coopérative.
- **Préconditions** : administrateur authentifié (RG-T1).
- **Postconditions** : le compte est créé avec un profil (UC07). Il est actif s'il a été créé avec un mot de passe, en attente d'activation s'il a été créé par invitation.
- **Scénario nominal** :
  1. L'administrateur saisit le nom et l'e-mail.
  2. Il choisit le profil (UC07).
  3. Il saisit un mot de passe initial.
  4. Le système vérifie l'unicité de l'e-mail, hache le mot de passe et enregistre le compte dans `users` et `users_by_email`.
- **Scénarios alternatifs** :
  - 3a. Point d'extension « mode de création » : l'administrateur choisit d'inviter (UC08). Le compte est créé désactivé et un lien valable 24 h est envoyé.
- **Scénarios d'exception** :
  - 4a. E-mail déjà utilisé : `EmailAlreadyUsedException`.
- **Règles de gestion** :
  - RG10 : un compte a exactement un profil parmi les six rôles.
  - RG11 : l'e-mail est unique et normalisé.

### UC08 — Inviter par e-mail
- **Acteur principal** : Administrateur (via UC04 ou UC06). **Acteur secondaire** : Service de messagerie.
- **Scénario nominal** :
  1. Le système génère un jeton aléatoire et n'en stocke que l'empreinte SHA-256, avec une expiration à 24 h.
  2. Il transmet au service de messagerie un e-mail contenant le lien d'activation.
- **Scénarios d'exception** :
  - 2a. Échec d'envoi : le compte provisoire et le jeton sont supprimés, et une erreur est affichée.
- **Règles de gestion** :
  - RG14 : une invitation est valable 24 h et ne sert qu'une fois.
  - RG15 : seule l'empreinte du jeton est stockée.

### UC10 — Activer son compte
- **Acteur principal** : Visiteur titulaire d'une invitation.
- **Préconditions** : lien d'invitation reçu.
- **Postconditions** : compte activé, mot de passe défini, jeton marqué « utilisé ».
- **Scénario nominal** :
  1. Le visiteur ouvre le lien.
  2. Il choisit son mot de passe et sa langue (fr ou en).
  3. Le système vérifie le jeton.
  4. Le système active le compte et connecte l'utilisateur (UC02).
- **Scénarios d'exception** :
  - 3a. Jeton expiré, déjà utilisé ou inconnu : `InvalidInvitationException`.

### UC09 — Gérer les comptes utilisateurs
- **Acteur principal** : Administrateur.
- **Scénario nominal** :
  1. L'administrateur liste les comptes.
  2. Il en modifie un (informations, profil) ou le supprime après confirmation.
  3. Le système enregistre la modification et la journalise (`AccountEventTracker`).
- **Règles de gestion** :
  - RG12 : tout changement de rôle est tracé.
  - RG13 (proposition) : au moins un administrateur actif doit toujours exister.

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC01 | `POST /api/auth/registration-requests` (multipart) | `AuthController` | `RegistrationRequestService` | `registration_requests` |
| UC10 | `POST /api/auth/accept-invitation` | `AuthController` | `AuthService` | `invitation_tokens`, `users` |
| UC11 | aucun (contenu statique du frontend) | — | — | — |
| UC02 | `POST /api/auth/login`, `GET /api/auth/me` | `AuthController` | `AuthService`, `JwtService` | `users_by_email`, `users` |
| UC03 | `GET /api/farmers/me`, `PUT /api/farmers/me`, `PUT /api/auth/me/language` | `FarmerController`, `AuthController` | `FarmerService`, `AuthService` | `users`, `farmers` |
| UC04 | `GET /api/users/registration-requests`, `GET /api/users/registration-requests/{email}/document`, `POST /api/users/registration-requests/{email}/approve`, `POST /api/users/registration-requests/{email}/reject` | `UserController` | `RegistrationRequestService`, `UserService` | `registration_requests`, `users`, `users_by_email`, `invitation_tokens` |
| UC06 | `POST /api/users` | `UserController` | `UserService` | `users`, `users_by_email` |
| UC07 | champ `role` de `POST /api/users` et `PUT /api/users/{id}` | `UserController` | `UserService` | `users.role` |
| UC08 | `POST /api/users/invitations` | `UserController` | `UserService`, `EmailService` | `users`, `invitation_tokens` |
| UC09 | `GET /api/users`, `GET /api/users/{id}`, `PUT /api/users/{id}`, `DELETE /api/users/{id}` | `UserController` | `UserService` | `users`, `users_by_email` |

## 7. Hypothèses et propositions

- **Service de messagerie** : acteur absent du §I.4, conservé parce qu'il intervient réellement dans l'envoi des invitations (déjà implémenté).
- **UC05 « Consulter le justificatif »** de la version précédente est devenu une étape du scénario de UC04, pour respecter les limites de dix cas et de trois relations.
- **UC11** : il peut aussi être considéré comme une exigence non fonctionnelle (§III.1). Point à valider avec l'enseignant.
- **RG13** : règle proposée.
