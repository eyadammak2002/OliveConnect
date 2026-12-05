![Figure 7 : Diagramme de cas d'utilisation « Planification des tournées »](05-planification-des-tournees.png)

Figure 7 : Diagramme de cas d'utilisation « Planification des tournées »

# 05 — Planification des tournées de collecte

## 1. Objectif du diagramme

Ce diagramme décrit le travail du **responsable de collecte** entre la demande de l'agriculteur et la sortie sur le terrain :

- examiner et valider (ou rejeter) les demandes ;
- planifier une tournée selon la maturité des vergers et la disponibilité des ressources ;
- constituer la tournée : vergers, ressources, chef d'équipe, pressoir ;
- la modifier ou l'annuler avant son démarrage.

Sources dans le cahier des charges :

- §I.3 : « Le Responsable de collecte examine la demande, puis planifie la tournée selon la maturité des vergers et la disponibilité des ressources (ouvriers, tracteurs, bennes). L'agriculteur est notifié de la collecte prévue » ;
- §I.4 : Responsable de collecte « valide les demandes, planifie les collectes selon la maturité et les disponibilités, constitue les tournées » ; Responsable logistique « tient le calendrier des tournées » ;
- §I.5 « Optimiser l'allocation des ressources » ;
- §II, fonctionnalité « Plateforme numérique… » : « planification selon la maturité et la disponibilité ».

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Responsable de collecte | principal | Valide ou rejette les demandes, planifie, modifie et annule les tournées | §I.3, §I.4 |
| Responsable logistique | principal | Consulte le calendrier des tournées pour préparer les ressources ; il est notifié de chaque tournée créée, modifiée ou annulée | §I.4 « tient le calendrier des tournées » ; §II « Système de gestion des ressources » (acteurs : logistique **et** collecte) |

L'agriculteur et le chef d'équipe ne sont pas des acteurs de ce diagramme : ils sont seulement **destinataires** des notifications (RG-T5) et n'agissent pas ici.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC43 | Consulter les demandes en attente | Resp. collecte | Haute |
| UC44 | Valider une demande de récolte | Resp. collecte | Haute |
| UC45 | Rejeter une demande de récolte | Resp. collecte | Haute |
| UC47 | Planifier une tournée | Resp. collecte | Haute |
| UC48 | Consulter le contexte de planification | (inclus dans UC47) | Haute |
| UC49 | Affecter les ressources | (inclus dans UC47) | Haute |
| UC51 | Optimiser l'itinéraire | (extension de UC47) | Basse |
| UC52 | Modifier ou annuler une tournée | Resp. collecte | Haute |
| UC53 | Consulter le calendrier des tournées | Resp. collecte, Resp. logistique | Moyenne |

## 4. Relations et justification

- **`UC47 <<include>> UC48` (Consulter le contexte)**. Une tournée ne peut être planifiée « selon la maturité des vergers et la disponibilité des ressources » (§I.3) qu'après lecture du contexte de la date : ressources et chefs d'équipe libres, capacité des pressoirs, risque de pluie, vergers mûrs. C'est **toujours** exécuté.
- **`UC47 <<include>> UC49` (Affecter les ressources)**. Une tournée n'est valide qu'avec au moins un tracteur, une capacité de bennes suffisante, un chef d'équipe et un pressoir de destination. L'affectation est **obligatoire** et assez riche (RG53 à RG57) pour être décrite à part. La désignation du chef d'équipe et du pressoir fait partie de ce cas.
- **`UC51 <<extend>> UC47` (Optimiser l'itinéraire)**. Point d'extension « ordre des étapes » : l'optimisation (plus proche voisin, puis amélioration 2-opt) n'est lancée **que si** le responsable la demande et que la tournée compte au moins deux vergers géolocalisés.
- **UC44 et UC45 reliés directement à l'acteur**. Valider et rejeter sont deux décisions à part entière, prises depuis la liste des demandes (UC43). Elles ne sont pas modélisées en *extend* pour respecter la limite de trois relations ; l'enchaînement figure dans le scénario de UC43.
- **UC53 séparé de UC47**. Le calendrier est une vue de **consultation** partagée par deux acteurs ; la planification est une **action** réservée au responsable de collecte.
- **Notifications** : chaque décision, création, modification ou annulation notifie l'agriculteur, le chef d'équipe et la logistique (RG-T5, comportement interne).

## 5. Descriptions textuelles détaillées

### UC43 — Consulter les demandes en attente

- **Acteur principal** : Responsable de collecte
- **Préconditions** : responsable authentifié (RG-T1).
- **Postconditions** : aucune.
- **Scénario nominal** :
  1. Le responsable ouvre la file des demandes.
  2. Le système lit la file globale (`harvest_requests_queue`), triée avec les **urgentes d'abord**, puis par date de création.
  3. Le système affiche, pour chaque demande, le verger, l'agriculteur, le type, la date et le créneau souhaités, la quantité estimée, la maturité du verger et le motif d'urgence.
  4. Depuis une demande, le responsable la valide (UC44) ou la rejette (UC45).
- **Règles de gestion** :
  - RG49 : les demandes `URGENT` sont affichées avant les `PLANNED` (RG32).

### UC44 — Valider une demande de récolte

- **Acteur principal** : Responsable de collecte
- **Préconditions** : demande au statut `PENDING`.
- **Postconditions** : statut `APPROVED` ; l'agriculteur est notifié « Demande de récolte validée » ; la demande devient sélectionnable pour une tournée (étape 3 de UC47).
- **Scénario nominal** :
  1. Le responsable sélectionne une demande et choisit « Valider ».
  2. Le système vérifie que la demande est `PENDING`.
  3. Le système passe la demande à `APPROVED`, met à jour les trois tables de demandes et notifie l'agriculteur (RG-T5).
- **Scénarios d'exception** :
  - 2a. La demande n'est plus en attente (annulée entre-temps par l'agriculteur) : « Seules les demandes en attente peuvent être validées ».

### UC45 — Rejeter une demande de récolte

- **Acteur principal** : Responsable de collecte
- **Préconditions** : demande `PENDING`.
- **Postconditions** : statut `CANCELLED` avec motif de refus ; créneau libéré ; agriculteur notifié, avec le motif s'il a été renseigné.
- **Scénario nominal** :
  1. Le responsable choisit « Rejeter » et saisit un motif (verger non mûr, doublon, hors zone…).
  2. Le système passe la demande à `CANCELLED`, enregistre le motif et notifie l'agriculteur (RG-T5).
- **Scénarios d'exception** :
  - 2a. La demande n'est plus en attente : « Seules les demandes en attente peuvent être refusées ».
- **Règles de gestion** :
  - RG50 : un rejet est stocké comme une annulation portant un `rejectionReason`, ce qui le distingue d'une annulation par l'agriculteur.
  - RG51 (**proposition**) : rendre le motif obligatoire. Il est aujourd'hui facultatif dans le code.

### UC47 — Planifier une tournée

- **Acteur principal** : Responsable de collecte
- **Acteurs secondaires** : aucun (agriculteurs, chef d'équipe et logistique sont notifiés)
- **Objectif** : constituer une tournée de collecte réalisable pour une date donnée.
- **Préconditions** : responsable authentifié ; au moins une demande `APPROVED`.
- **Postconditions** :
  - tournée créée au statut `PLANNED` dans les trois tables (`tours`, `tours_all`, `tours_by_team_leader`) ;
  - demandes passées à `SCHEDULED`, avec `tourId` et `scheduledDate` ;
  - ressources réservées pour la date ;
  - notifications envoyées.
- **Scénario nominal** :
  1. Le responsable choisit « Nouvelle tournée » et une date.
  2. Le système affiche le **contexte de planification** de la date (UC48) : bennes, tracteurs, ouvriers et chefs d'équipe libres ; capacité restante des pressoirs ; probabilité de pluie ; vergers à maturité `OPTIMAL` ou `URGENT`.
  3. Le responsable sélectionne les demandes validées à regrouper.
  4. Il affecte les ressources (UC49) : tracteurs, bennes, ouvriers, matériel, ainsi que le chef d'équipe et le pressoir de destination.
  5. Le système vérifie la disponibilité de chaque ressource à la date choisie.
  6. Point d'extension « ordre des étapes » : il peut demander l'optimisation de l'itinéraire (UC51).
  7. Le système contrôle l'ensemble des règles RG52 à RG58.
  8. Le système crée la tournée, met à jour les demandes, réserve les ressources et notifie (RG-T5).
- **Scénarios alternatifs** :
  - 2a. Le jour est **bloqué** (date passée, aucune benne, aucun tracteur ou aucun chef d'équipe libre) : le système le signale dans le calendrier et propose un autre jour.
  - 7a. Risque de pluie supérieur au seuil (50 % par défaut) : le système demande une **confirmation explicite**. Si le responsable confirme, la planification continue ; sinon, retour à l'étape 1.
- **Scénarios d'exception** :
  - 7b. Date non future : « La date de tournée doit être future ».
  - 7c. Jour saturé : « Le … est saturé ou indisponible (bennes libres : …) ».
  - 7d. Chef d'équipe déjà affecté ce jour-là : « … est déjà affecté(e) à une tournée le … ».
  - 7e. Aucun tracteur : « Sélectionnez au moins un tracteur ».
  - 7f. Capacité totale des bennes < tonnage estimé : refus, avec le détail chiffré.
  - 7g. Pressoir introuvable ou inactif, ou tonnage > capacité restante du pressoir : refus.
- **Règles de gestion** :
  - RG52 : la date de tournée est strictement future.
  - RG53 : un chef d'équipe ne peut avoir qu'une tournée par jour.
  - RG54 : une ressource (tracteur, benne, ouvrier) ne peut être affectée qu'à une tournée par jour.
  - RG55 : au moins un tracteur par tournée.
  - RG56 : la capacité cumulée des bennes est au moins égale au tonnage estimé des demandes.
  - RG57 : le tonnage est au plus égal à la capacité restante du pressoir de destination.
  - RG58 : un risque de pluie supérieur au seuil (`app.tours.rain-risk-threshold`) exige un acquittement explicite.
  - RG59 : les ressources affectées sont **copiées** dans la tournée (UDT `ResourceSnapshot`) : la tournée garde l'historique même si la ressource est modifiée plus tard.
- **Exigences non fonctionnelles** : contexte de planification calculé en moins de 10 s (§III.1) ; une tournée est lue en une seule requête grâce aux étapes et ressources imbriquées.

### UC48 — Consulter le contexte de planification

- **Acteur principal** : Responsable de collecte (via UC47)
- **Scénario nominal** :
  1. Le système calcule, pour la date, les ressources libres par catégorie, les chefs d'équipe libres, la capacité restante de chaque pressoir et la probabilité de pluie.
  2. Le système affiche une synthèse mensuelle (jours verts, orange ou bloqués) et le détail du jour.
- **Règles de gestion** :
  - RG60 : un jour est **bloqué** s'il est passé ou s'il n'a aucune benne, aucun tracteur ou aucun chef d'équipe disponible.

### UC52 — Modifier ou annuler une tournée

- **Acteur principal** : Responsable de collecte
- **Préconditions** : tournée au statut `PLANNED` (non démarrée).
- **Postconditions** :
  - en cas de modification, les étapes, ressources, chef d'équipe ou pressoir sont mis à jour et les agriculteurs retirés repassent à `APPROVED` ;
  - en cas d'annulation, la tournée passe à `CANCELLED` et ses demandes repassent à `APPROVED`, donc replanifiables ;
  - dans les deux cas, les notifications sont envoyées.
- **Scénario nominal** :
  1. Le responsable ouvre la tournée et choisit « Modifier » (ou « Annuler »).
  2. Le système vérifie que la tournée est `PLANNED`.
  3. Le système applique les mêmes contrôles que UC47 (en excluant la tournée elle-même du calcul des disponibilités).
  4. Le système enregistre, resynchronise les trois tables de tournées et notifie (RG-T5).
- **Scénarios d'exception** :
  - 2a. Tournée `IN_PROGRESS`, `COMPLETED` ou `CANCELLED` : refus.
- **Règles de gestion** :
  - RG61 : une tournée démarrée n'est plus modifiable par le responsable. Les ajustements passent alors par les incidents (diagramme 04).

### UC53 — Consulter le calendrier des tournées

- **Acteur principal** : Responsable de collecte, Responsable logistique
- **Scénario nominal** :
  1. L'acteur choisit une période.
  2. Le système affiche les tournées par jour, avec leur statut, leur chef d'équipe, leur pressoir et un résumé des ressources.
- **Règles de gestion** :
  - RG62 : la lecture par période utilise `tours_all` (partition `scope`, tri `scheduled_date`). Une seule partition est parcourue, sans balayage complet.

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC43 | `GET /api/harvest-requests` | `HarvestRequestController` | `HarvestRequestService` | `harvest_requests_queue` (partition `scope`) |
| UC44 | `PATCH /api/harvest-requests/{id}/approve` | `HarvestRequestController` | `HarvestRequestService.approve` | `harvest_request_lookup`, `harvest_requests`, `harvest_requests_queue`, `notifications` |
| UC45 | `PATCH /api/harvest-requests/{id}/reject` | `HarvestRequestController` | `HarvestRequestService.reject` | idem UC44 |
| UC47 (étape 3) | `GET /api/harvest-requests/approved` | `HarvestRequestController` | `HarvestRequestService` | `harvest_requests_queue` |
| UC48 | `GET /api/tours/planning-context?date=` ; `GET /api/tours/calendar-summary?month=` | `TourController` | `TourPlanningServiceImpl` | `tours_all`, `resources`, `mills`, `weather_data` |
| UC49 | champ ressources de `POST /api/tours` et `PUT /api/tours/{id}` ; lecture : `GET /api/workers`, `GET /api/tractors`, `GET /api/bennes`, `GET /api/equipment` | `TourController` (+ contrôleurs de ressources) | `TourService` | `resources` ; UDT `ResourceSnapshot` dans `tours` |
| UC49 (chef d'équipe, pressoir) | `GET /api/tours/team-leaders` ; `GET /api/mills` ; champs `teamLeaderId` et `pressoirId` de `POST /api/tours` | `TourController`, `MillController` | `TourService`, `MillService` | `users`, `mills`, `tours_by_team_leader` |
| UC47 | `POST /api/tours` | `TourController` | `TourService`, `TourProjectionWriter` | `tours`, `tours_all`, `tours_by_team_leader`, trois tables de demandes, `notifications` |
| UC51 | `POST /api/tours/optimize-route` | `TourController` | `TourPlanningServiceImpl.optimizeRoute` | aucune (calcul) ; lit `orchards` |
| UC52 | `PUT /api/tours/{id}` ; `PATCH /api/tours/{id}/cancel` | `TourController` | `TourService.update`, `TourService.cancel` | `tours`, `tours_all`, `tours_by_team_leader`, tables de demandes |
| UC53 | Resp. collecte : `GET /api/tours/calendar?from=&to=`. Resp. logistique : `GET /api/tours` | `TourController` | `TourCalendarServiceImpl`, `TourService` | `tours_all` |
| (RG-T5) | interne | — | `NotificationService` | `notifications` |

## 7. Hypothèses et propositions

- **Calendrier et responsable logistique** : `GET /api/tours/calendar` est aujourd'hui réservé à `COLLECTION_MANAGER`, alors que le §I.4 confie au responsable logistique la **tenue** du calendrier. Il consulte actuellement la liste `GET /api/tours`. **Proposition** : ouvrir `/api/tours/calendar` en lecture à `LOGISTICS_MANAGER`.
- **RG51** (motif de rejet obligatoire) : proposition.
- **Météo dans la planification** : le cahier des charges ne l'impose pas explicitement. Elle découle de « signalements […] de problèmes (pluie) » et constitue une valeur ajoutée.
- **Optimisation d'itinéraire** (UC51) : hors cahier des charges, modélisée en *extend*.
- **Retirés par rapport à la version précédente** : UC46 « Sélectionner les demandes validées » (devenu l'étape 3 de UC47), UC50 « Désigner le chef d'équipe et le pressoir » (fusionné dans UC49), les *extend* UC44/UC45 → UC43 et le cas partagé UC41 (devenu RG-T5).
