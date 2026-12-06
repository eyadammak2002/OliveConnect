# 05h — Module Notifications temps réel et événements métier

## 1. Rôle fonctionnel

Chaque acteur doit être **prévenu** quand quelque chose le concerne : l'agriculteur quand sa demande est validée, le chef d'équipe quand une tournée lui est assignée, le responsable de collecte quand un incident est signalé… Ce module :

- **détecte** automatiquement les changements importants (« la demande X est passée de PENDING à APPROVED ») ;
- les **historise** (journal d'activité, historique d'un objet) ;
- crée des **notifications** en base pour les bons destinataires ;
- les **pousse en temps réel** dans le navigateur (WebSocket), avec un compteur de non-lues ;
- permet de les lire, marquer lues, supprimer.

## 2. Concepts utiles

- **WebSocket** : une connexion qui **reste ouverte** entre le navigateur et le serveur, pour que le serveur puisse **envoyer** des messages sans attendre une requête. (En HTTP classique, c'est toujours le navigateur qui demande.)
- **STOMP** : un petit protocole de messagerie posé sur le WebSocket, avec des « destinations » (comme des boîtes aux lettres) : ici `/user/queue/notifications`.
- **SockJS** : une bibliothèque qui simule un WebSocket si le réseau le bloque.

> Analogie : HTTP, c'est **envoyer une lettre et attendre la réponse**. Le WebSocket, c'est **un appel téléphonique qui reste ouvert** : le serveur peut parler quand il veut.

## 3. Liste des fichiers

### Backend

| Fichier | Rôle |
|---|---|
| `security/WebSocketConfig.java` | Active STOMP sur `/ws` (+ SockJS), broker simple `/topic` `/queue`, et **vérifie le JWT** à la connexion (`JwtStompChannelInterceptor`) |
| `controller/NotificationController.java` | `/api/notifications` : pages, non-lues, compteur, détail, marquer lue(s), supprimer |
| `controller/BusinessEventController.java` | `/api/business-events` : événements récents, historique d'un objet, résumé (responsable de collecte, admin) |
| `service/impl/NotificationService.java` | Crée, lit, marque, supprime ; `notifyUser` / `notifyRole` ; `deliver` = enregistre puis **pousse** via `SimpMessagingTemplate` |
| `service/impl/ActivityService.java` | Historique et indicateurs pour le tableau de bord du responsable de collecte |
| `events/BusinessEventTracker.java` | Compare l'état **avant** / **après** de chaque objet écrit et en déduit un événement + ses destinataires |
| `events/AccountEventTracker.java` | Événements liés aux comptes (sans notification, journal seulement) |
| `events/BusinessEvent.java`, `BusinessEntityType.java` | Un événement métier et le type d'objet concerné |
| `events/BusinessEventPublisher.java` | Point d'entrée : ne retient un événement que s'il a un acteur (utilisateur ou tâche système) |
| `events/ActionScope.java` | « Panier » par requête (`ThreadLocal`) où s'accumulent événements et notifications |
| `events/ActionScopeInterceptor.java` + `config/ActionScopeWebConfig.java` | Ouvre le panier au début de chaque requête API, le ferme à la fin |
| `events/ActionScopeFlusher.java` | À la fin : si la requête a **réussi**, émet les événements puis les notifications ; sinon jette tout |
| `events/BusinessEventDispatcher.java` | Supprime les doublons, historise, puis transforme en notifications |
| `events/BusinessEventStore.java` | Écrit/lit l'historique (`business_events_by_day`, `business_events_by_entity`) |
| `events/NotificationCatalog.java` | Registre des types de notification : sens, priorité, action attendue selon le rôle |
| `events/NotificationRoutes.java` | Calcule la page à ouvrir au clic, selon le rôle du destinataire |
| `events/NotificationDetails.java`, `PendingNotification.java` | Contexte d'une notification, notification en attente |
| `dao/NotificationRepository.java`, `entities/Notification.java`, `NotificationKey.java` | Table `notifications` (partition = utilisateur, plus récentes d'abord) |
| `dao/BusinessEventByDayRepository.java`, `BusinessEventByEntityRepository.java`, `entities/BusinessEventByDay/ByEntity/Record.java` | Tables d'historique |
| `entities/enums/NotificationDirection.java`, `NotificationPriority.java` | `FORWARD`/`BACKWARD`, `LOW`…`URGENT` |
| `dto/NotificationResponse.java`, `NotificationPageResponse.java`, `BusinessEventDtos.java` | Réponses |

### Frontend

| Fichier | Rôle |
|---|---|
| `services/notifications.service.ts` | Connexion STOMP/SockJS, abonnement `/user/queue/notifications`, compteur, historique, marquer lu, ouvrir |
| `pages/notifications/notifications-page.*` | Page de toutes les notifications (filtres) |
| `app.component.*` | Cloche + compteur dans l'en-tête, connexion au WebSocket après login |
| `models/notification.model.ts`, `notification-display.ts` | Types et affichage |

## 4. Schéma des liens

```mermaid
flowchart LR
    subgraph Angular
      APP["AppComponent<br/>(cloche)"] --> NSF["notifications.service"]
      NP["notifications-page"] --> NSF
      PAGES["autres pages<br/>(rechargement live)"] --> NSF
    end
    NSF -->|"STOMP CONNECT + JWT<br/>/ws"| WSC["WebSocketConfig<br/>JwtStompChannelInterceptor"]
    NSF -->|"HTTP /api/notifications"| NC["NotificationController"]
    NC --> NS["NotificationService"]
    subgraph Production des événements
      SVC["Services métier<br/>(saveAndIndex, TourProjectionWriter,<br/>ResourceStore, ...)"] --> TRK["BusinessEventTracker"]
      TRK --> PUB["BusinessEventPublisher"] --> SCOPE["ActionScope<br/>(panier par requête)"]
      SVC -->|"notifyUser / notifyRole"| SCOPE
      INT["ActionScopeInterceptor"] --> FL["ActionScopeFlusher"]
      FL --> DIS["BusinessEventDispatcher"] --> STORE["BusinessEventStore"]
      DIS --> CAT["NotificationCatalog<br/>NotificationRoutes"]
      FL --> NS
    end
    NS --> NR["NotificationRepository"] --> T1[("notifications")]
    STORE --> T2[("business_events_by_day<br/>business_events_by_entity")]
    NS -->|"convertAndSendToUser"| WSC
    WSC -.->|"/user/queue/notifications"| NSF
```

**Comment lire ce schéma :** en bas, les services métier remplissent un **panier** (`ActionScope`) pendant la requête. À la fin de la requête, l'intercepteur déclenche le `Flusher`, qui historise les événements et fait enregistrer + pousser les notifications. La flèche pointillée finale est le message poussé par le serveur dans le navigateur.

## 5. Diagrammes de séquence

### 5.1 Se connecter au flux temps réel

```mermaid
sequenceDiagram
    participant APP as AppComponent
    participant NS as notifications.service
    participant WS as /ws (SockJS + STOMP)
    participant INT as JwtStompChannelInterceptor
    participant API as NotificationController

    APP->>NS: connect() après la connexion
    NS->>API: GET /api/notifications/unread-count
    NS->>WS: CONNECT (en-tête Authorization: Bearer JWT)
    WS->>INT: preSend(CONNECT)
    INT->>INT: jwtService.parse(token) → utilisateur + rôle
    alt jeton invalide
        INT-->>NS: AccessDeniedException (connexion refusée)
    end
    NS->>WS: SUBSCRIBE /user/queue/notifications
    WS->>INT: preSend(SUBSCRIBE) : seule cette destination est autorisée
    Note over NS,INT: tout SEND du navigateur est refusé :<br/>le canal sert uniquement du serveur vers le client
```

**Comment lire ce schéma :** la sécurité du WebSocket est vérifiée **à part** du filtre HTTP : l'intercepteur STOMP relit le JWT au `CONNECT` et limite les abonnements.

### 5.2 D'une action métier à la notification affichée

```mermaid
sequenceDiagram
    actor R as Responsable de collecte
    participant INT as ActionScopeInterceptor
    participant C as HarvestRequestController
    participant S as HarvestRequestServiceImpl
    participant SC as ActionScope
    participant FL as ActionScopeFlusher
    participant D as BusinessEventDispatcher
    participant NS as NotificationService
    participant DB as Cassandra
    participant B as Navigateur de l'agriculteur

    R->>INT: PATCH /api/harvest-requests/{id}/approve
    INT->>SC: begin() (ouvre le panier)
    INT->>C: approve(id)
    C->>S: approve(id)
    S->>S: saveAndIndex → tracker compare avant/après → événement « APPROVED »
    S->>SC: addEvent(...)
    S->>SC: notifyUser(agriculteur, "Demande de récolte validée") → addNotification
    S-->>C: réponse
    C-->>INT: 200
    INT->>FL: afterCompletion → complete(success = statut < 400)
    alt succès
        FL->>D: dispatch(événements) → dédoublonnage + historique
        D->>DB: INSERT business_events_by_day / by_entity
        FL->>NS: deliver(notifications en attente)
        NS->>DB: INSERT INTO notifications (user_id, ...)
        NS->>B: convertAndSendToUser(userId, "/queue/notifications", ...)
        B->>B: compteur +1, toast, la page se recharge si concernée
    else échec (exception, 4xx, 5xx)
        FL->>FL: tout est abandonné : aucune notification d'une action ratée
    end
```

**Comment lire ce schéma :** les notifications ne partent **qu'après** la réussite de toute l'action. C'est une forme de « transaction maison » : on évite d'annoncer à quelqu'un une action qui a finalement échoué.

### 5.3 Lire et marquer comme lues

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant NP as NotificationsPage
    participant NC as NotificationController
    participant NS as NotificationService
    participant DB as Cassandra

    U->>NP: ouvre /notifications
    NP->>NC: GET /api/notifications?page=0&size=...
    NC->>NS: page(userId, filtres)
    NS->>DB: SELECT * FROM notifications WHERE user_id=?
    NS-->>NP: page de résultats (plus récentes d'abord)
    U->>NP: clique une notification
    NP->>NC: PATCH /api/notifications/{id}/read
    NP->>NP: navigue vers targetRoute (calculée par NotificationRoutes)
    U->>NP: « Tout marquer comme lu »
    NP->>NC: PATCH /api/notifications/read-all
```

**Comment lire ce schéma :** chaque utilisateur ne lit que **sa** partition (`user_id` du JWT) : impossible de lire les notifications d'un autre.

## 6. Explication des méthodes importantes

- **`BusinessEventTracker.requestSaved(before, after)`** (et `tourSaved`, `resourceSaved`, `orchardSaved`, `receiptRecorded`…) : compare l'ancien et le nouvel état ; si le statut change ou si un champ important change, crée un `BusinessEvent` avec ses destinataires (par exemple le responsable de collecte pour toute nouvelle demande). C'est pour cela que `create()` d'une demande n'appelle pas directement le service de notification pour le responsable : le tracker s'en charge.
- **`ActionScope`** : utilise un `ThreadLocal` (une variable propre à chaque fil d'exécution). Comme Tomcat traite chaque requête dans un fil, chaque requête a son propre panier. Hors requête (tâche `@Scheduled`), `runAsSystem(...)` permet d'émettre quand même.
- **`NotificationService.deliver(pending)`** : résout les destinataires (un utilisateur, ou tous les utilisateurs **actifs** d'un rôle), complète chaque notification avec le catalogue (priorité, action attendue, page à ouvrir), l'**enregistre** puis la **pousse**. Si l'envoi WebSocket échoue, la notification reste en base et apparaîtra au prochain chargement.
- **`WebSocketConfig.configureMessageBroker`** : `enableSimpleBroker("/topic", "/queue")` (broker en mémoire), `setUserDestinationPrefix("/user")` pour que `convertAndSendToUser(id, "/queue/notifications")` atteigne uniquement cet utilisateur.
