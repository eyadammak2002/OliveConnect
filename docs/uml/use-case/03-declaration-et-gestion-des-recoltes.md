![Figure 5 : Diagramme de cas d'utilisation « Déclaration et gestion des récoltes »](03-declaration-et-gestion-des-recoltes.png)

Figure 5 : Diagramme de cas d'utilisation « Déclaration et gestion des récoltes »

# 03 — Déclaration et gestion des récoltes

## 1. Objectif du diagramme

Ce diagramme couvre le **point de départ du cycle métier** : l'agriculteur déclare une récolte, planifiée ou urgente, puis la suit. Avant le démarrage de la tournée, il peut la consulter, la modifier ou l'annuler. Il reçoit des notifications à chaque étape.

Sources dans le cahier des charges :

- §I.3 : « Tout commence par l'inscription d'une récolte (planifiée ou urgente) […] L'agriculteur est notifié de la collecte prévue dans son verger et peut, avant le démarrage de la tournée, la consulter, la modifier ou l'annuler » ;
- §I.4 : Agriculteur « déclare des récoltes planifiées ou urgentes, […] reçoit des notifications et suit l'avancement » ;
- §II, fonctionnalité « Plateforme numérique de gestion des collectes et des vergers » : « inscription des récoltes planifiées ou urgentes ; […] notifications aux agriculteurs » ;
- §III.1 : « déclaration de récolte […] en quelques saisies ».

La validation des demandes par le responsable de collecte est traitée dans le diagramme 05.

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Agriculteur | principal | Déclare, consulte, modifie ou annule ses demandes ; suit ses collectes | §I.3, §I.4 |

Le cas UC31 « Consulter ses notifications » est disponible pour **tous les profils** (le chef d'équipe reçoit « Tournée assignée », le responsable logistique « Nouvelle tournée planifiée »…). Il est relié ici à l'agriculteur, principal destinataire. La généralisation vers « Utilisateur authentifié » n'est dessinée que dans les diagrammes 00b et 01.

Le responsable de collecte n'est pas dessiné : il ne fait que **recevoir** la notification d'une nouvelle demande et traite celle-ci dans le diagramme 05.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC25 | Déclarer une récolte planifiée | Agriculteur | Haute |
| UC27 | Choisir un créneau disponible | (inclus dans UC25) | Haute |
| UC26 | Déclarer une récolte urgente | Agriculteur | Haute |
| UC28 | Consulter ses demandes de récolte | Agriculteur | Haute |
| UC29 | Modifier une demande de récolte | (extension de UC28) | Haute |
| UC30 | Annuler une demande de récolte | (extension de UC28) | Haute |
| UC33 | Suivre l'avancement des collectes | Agriculteur | Moyenne |
| UC31 | Consulter ses notifications | Agriculteur (et tous les profils) | Haute |

## 4. Relations et justification

- **`UC25 <<include>> UC27` (Choisir un créneau)**. Une demande planifiée n'est valide qu'avec un créneau libre entre 08:00 et 17:00 : le comportement est **toujours** exécuté. La demande urgente (UC26) n'a pas de créneau ; elle n'a donc pas cet include.
- **`UC29 <<extend>> UC28` et `UC30 <<extend>> UC28`** (point d'extension « action sur la demande »). La modification et l'annulation se font **depuis** la consultation d'une demande, et seulement **si** la tournée n'a pas démarré (§I.3 « avant le démarrage de la tournée »). Cette condition justifie l'*extend*.
- **UC25 et UC26 sont deux cas distincts**, sans cas parent abstrait. Ils traduisent « planifiée **ou** urgente » du cahier des charges et ont des règles différentes (créneau obligatoire d'un côté, motif d'urgence et priorité de l'autre). Côté code : `HarvestRequestType { PLANNED, URGENT }`.
- **UC33 distinct de UC28**. UC28 est une liste de demandes avec actions ; UC33 est un tableau de bord de synthèse (prochaines collectes, quantités récoltées, historique).
- **Notifications** : chaque création, modification ou annulation notifie les acteurs concernés. C'est un comportement interne (RG-T5, diagramme 00), décrit dans les postconditions et non comme un cas d'utilisation.

## 5. Descriptions textuelles détaillées

### UC25 — Déclarer une récolte planifiée

- **Acteur principal** : Agriculteur
- **Acteurs secondaires** : aucun (le responsable de collecte est notifié)
- **Objectif** : demander à la coopérative de récolter un verger à une date et une heure choisies.
- **Préconditions** : agriculteur authentifié (RG-T1) ; au moins un verger enregistré (UC14).
- **Postconditions** :
  - une demande `PLANNED` au statut `PENDING` est enregistrée dans les trois tables de demandes ;
  - le créneau est réservé ;
  - le responsable de collecte est notifié.
- **Scénario nominal** :
  1. L'agriculteur choisit « Déclarer une récolte », puis le type « Planifiée ».
  2. Il sélectionne l'un de ses vergers.
  3. Le système affiche le calendrier du mois avec les créneaux libres (UC27).
  4. L'agriculteur choisit une date et une heure.
  5. Il saisit la quantité estimée (kg) et d'éventuelles notes.
  6. Le système vérifie le verger, la date, le créneau et la quantité.
  7. Le système enregistre la demande (`PENDING`) en y recopiant le nom du verger, la variété et les coordonnées.
  8. Le système notifie le responsable de collecte (RG-T5) et confirme à l'agriculteur.
- **Scénarios alternatifs** :
  - 4a. Le créneau choisi vient d'être pris par un autre agriculteur : le système l'indique et réaffiche les créneaux (retour à 3).
- **Scénarios d'exception** :
  - 6a. Date passée : « La date prévue doit être aujourd'hui ou ultérieure ».
  - 6b. Pas d'heure choisie : « Choisissez un créneau horaire entre 08:00 et 17:00 ».
  - 6c. Créneau déjà passé aujourd'hui : « Ce créneau est déjà passé ».
  - 6d. Créneau déjà réservé : « Ce créneau est déjà réservé ».
  - 6e. Le verger n'appartient pas à l'agriculteur : 404 ou 403.
- **Règles de gestion** :
  - RG27 : neuf créneaux d'une heure par jour, de 08:00 à 17:00 (dernier créneau 16:00-17:00).
  - RG28 : un créneau est occupé par une demande planifiée tant qu'elle n'est ni `CANCELLED` ni `COMPLETED`.
  - RG29 : une demande planifiée a une date ≥ aujourd'hui et un créneau non passé.
  - RG30 : statut initial `PENDING` ; cycle de vie `PENDING → APPROVED → SCHEDULED → COMPLETED`, avec `CANCELLED` possible avant le démarrage de la tournée.
- **Exigences non fonctionnelles** : formulaire en quelques saisies, utilisable sur téléphone (§III.1).

### UC26 — Déclarer une récolte urgente

- **Acteur principal** : Agriculteur
- **Objectif** : demander une collecte rapide quand la maturité est critique ou qu'un aléa menace la récolte (pluie annoncée, ravageurs).
- **Préconditions** : agriculteur authentifié ; au moins un verger.
- **Postconditions** : demande `URGENT`, statut `PENDING`, placée **en tête** de la file du responsable de collecte ; notification envoyée.
- **Scénario nominal** :
  1. L'agriculteur choisit « Déclarer une récolte », puis le type « Urgente ».
  2. Il sélectionne le verger et saisit le **motif d'urgence**.
  3. Il saisit la quantité estimée (facultatif) et des notes.
  4. Le système vérifie et enregistre la demande.
  5. Le système notifie le responsable de collecte (RG-T5).
- **Scénarios alternatifs** :
  - 1a. L'agriculteur arrive depuis un signalement de maturité « URGENT » (UC34, diagramme 04) : le verger et le motif sont pré-remplis.
- **Scénarios d'exception** :
  - 4a. Motif vide : « Le motif est obligatoire pour une demande urgente ».
- **Règles de gestion** :
  - RG31 : une demande urgente n'occupe pas de créneau ; c'est le responsable qui fixera la date lors de la planification.
  - RG32 : dans la file du responsable, les demandes urgentes sont triées avant les planifiées.

### UC28 — Consulter ses demandes de récolte

- **Acteur principal** : Agriculteur
- **Objectif** : connaître l'état de ses demandes et, une fois planifiée, la date et la tournée de collecte.
- **Préconditions** : agriculteur authentifié.
- **Postconditions** : aucune.
- **Scénario nominal** :
  1. L'agriculteur ouvre « Mes demandes ».
  2. Le système lit **sa** partition de la table `harvest_requests` (clé de partition `farmer_id`), les plus récentes en premier.
  3. Pour chaque demande, il affiche le verger, le type, le statut, la date souhaitée et, si elle est planifiée, la date de collecte et le statut de la tournée.
  4. Point d'extension « action sur la demande » : modifier (UC29) ou annuler (UC30).
- **Règles de gestion** :
  - RG33 : l'agriculteur ne voit que ses propres demandes (RG-T2).

### UC29 — Modifier une demande de récolte

- **Acteur principal** : Agriculteur
- **Préconditions** : la demande lui appartient ; statut `PENDING`, `APPROVED` ou `SCHEDULED` ; la tournée associée n'est ni `IN_PROGRESS`, ni `COMPLETED`, ni `CANCELLED`.
- **Postconditions** :
  - demande mise à jour dans les tables `harvest_requests`, `harvest_requests_queue` et `harvest_request_lookup` ;
  - si elle était planifiée dans une tournée, le chef d'équipe est notifié.
- **Scénario nominal** :
  1. Depuis UC28, l'agriculteur choisit « Modifier ».
  2. Il change la date, le créneau, la quantité ou les notes.
  3. Le système vérifie l'éditabilité, puis les mêmes règles qu'en UC25 et UC26.
  4. Le système enregistre et notifie les acteurs concernés (RG-T5).
- **Scénarios d'exception** :
  - 3a. Tournée déjà démarrée ou demande clôturée : « Modification/annulation impossible : la tournée a déjà démarré ou la demande est clôturée » (`HarvestRequestNotEditableException`).
- **Règles de gestion** :
  - RG34 : modification et annulation sont interdites dès que la tournée est `IN_PROGRESS` (§I.3).

### UC30 — Annuler une demande de récolte

- **Acteur principal** : Agriculteur
- **Préconditions** : mêmes conditions d'éditabilité qu'UC29 (RG34).
- **Postconditions** :
  - demande `CANCELLED` et créneau libéré ;
  - si la demande était intégrée à une tournée planifiée, l'étape correspondante est **retirée** de la tournée et les tables de tournées sont resynchronisées ;
  - chef d'équipe et responsable notifiés.
- **Scénario nominal** :
  1. Depuis UC28, l'agriculteur choisit « Annuler » et confirme.
  2. Le système vérifie l'éditabilité.
  3. Le système passe la demande à `CANCELLED`, retire l'étape de la tournée le cas échéant et notifie les acteurs concernés (RG-T5).
- **Scénarios d'exception** :
  - 2a. Tournée démarrée : `HarvestRequestNotEditableException`.
- **Règles de gestion** :
  - RG35 : l'annulation est logique (changement de statut) et non une suppression, pour conserver l'historique.

### UC31 — Consulter ses notifications

- **Acteur principal** : Agriculteur (cas disponible pour tous les profils)
- **Objectif** : être informé en temps réel des événements le concernant : demande validée ou refusée, collecte planifiée, collecte en cours, récolte terminée, tournée assignée, incident…
- **Préconditions** : utilisateur authentifié.
- **Postconditions** : les notifications ouvertes peuvent être marquées comme lues.
- **Scénario nominal** :
  1. Le système pousse chaque nouvelle notification en temps réel (WebSocket `/user/queue/notifications`) et met à jour le compteur de non-lues.
  2. L'utilisateur ouvre le centre de notifications.
  3. Le système affiche ses notifications, les plus récentes en premier, avec un lien vers l'objet concerné.
  4. L'utilisateur peut marquer une notification, ou toutes, comme lues.
- **Scénarios alternatifs** :
  - 1a. La connexion WebSocket est indisponible : le compteur est rafraîchi par interrogation (`GET …/unread-count`).
- **Règles de gestion** :
  - RG36 : notifications partitionnées par `user_id` et triées par `created_at DESC` ; un utilisateur ne lit que sa partition.

### UC33 — Suivre l'avancement des collectes

- **Acteur principal** : Agriculteur
- **Objectif** : disposer d'une synthèse : prochaines collectes, collectes en cours, quantités récoltées par verger, historique.
- **Préconditions** : agriculteur authentifié.
- **Scénario nominal** :
  1. L'agriculteur ouvre son tableau de bord.
  2. Le système agrège ses vergers, ses demandes et les étapes de collecte de ses vergers (sur la période choisie), puis affiche les indicateurs.

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC25, UC26 | `POST /api/harvest-requests` (champ `requestType` : `PLANNED` ou `URGENT`) | `HarvestRequestController` | `HarvestRequestService` | `harvest_requests` (partition `farmer_id`), `harvest_requests_queue` (partition `scope`), `harvest_request_lookup` (par `id`) |
| UC27 | `GET /api/harvest-requests/availability?month=` ; `GET /api/harvest-requests/day-schedule?date=` | `HarvestRequestController` | `HarvestRequestService.availability` | `harvest_requests_queue` |
| UC28 | `GET /api/harvest-requests/my` | `HarvestRequestController` | `HarvestRequestService` | `harvest_requests` |
| UC29 | `PUT /api/harvest-requests/{id}` | `HarvestRequestController` | `HarvestRequestService` (`ensureEditable`) | les trois tables de demandes ; `tours*` si planifiée |
| UC30 | `PATCH /api/harvest-requests/{id}/cancel` | `HarvestRequestController` | `HarvestRequestService` | les trois tables de demandes ; `tours`, `tours_all`, `tours_by_team_leader` |
| UC33 | `GET /api/dashboard/farmer` ; `GET /api/stats/me` (périmètre agriculteur) | `FarmerDashboardController`, `UserStatsController` | `FarmerDashboardService`, `UserStatsService` | `orchards`, `harvest_requests`, `harvest_requests_queue` |
| UC31 | `GET /api/notifications/me`, `GET /api/notifications/me/unread-count`, `PATCH /api/notifications/me/{id}/read`, `PATCH /api/notifications/me/read-all` ; WebSocket `/user/queue/notifications` | `NotificationController` | `NotificationService` | `notifications` (partition `user_id`) |
| (RG-T5) | interne : `BusinessEventPublisher` vers `BusinessEventDispatcher`, puis `NotificationService.notifyUser` ou `notifyRole` | — | `NotificationService`, `ActivityService` | `notifications`, `business_events_by_day`, `business_events_by_entity` |

> **Cohérence NoSQL** : une même demande est écrite dans **trois tables**, une par requête d'accès (modélisation Cassandra « une table par requête ») :
> - par agriculteur pour UC28 ;
> - en file globale triée par date pour le responsable (diagramme 05) ;
> - par identifiant pour UC29 et UC30.
>
> Le diagramme de classes n'a qu'**une** classe `HarvestRequest` ; les deux autres tables sont des **projections** (règle de transformation à documenter dans le rapport).

## 7. Hypothèses et propositions

- **`DELETE /api/harvest-requests/{id}`** existe dans le code, mais n'est pas modélisé côté agriculteur : l'annulation (UC30) conserve l'historique. Il faudra vérifier quel rôle peut supprimer physiquement une demande.
- **Pré-remplissage depuis un signalement urgent** (UC26, 1a) : proposition ergonomique qui relie les diagrammes 03 et 04.
- **Notifications par e-mail ou SMS** : non demandées ; seules les notifications dans l'application (temps réel) sont modélisées.
- **Retirés par rapport à la version précédente** : le cas abstrait UC24 « Déclarer une récolte » et sa généralisation, UC32 « Marquer les notifications comme lues » (devenu l'étape 4 de UC31) et le cas partagé UC41 « Notifier les acteurs concernés » (devenu la règle RG-T5).
