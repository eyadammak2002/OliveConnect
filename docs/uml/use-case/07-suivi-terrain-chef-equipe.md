![Figure 9 : Diagramme de cas d'utilisation « Suivi terrain par le chef d'équipe »](07-suivi-terrain-chef-equipe.png)

Figure 9 : Diagramme de cas d'utilisation « Suivi terrain par le chef d'équipe »

# 07 — Suivi terrain par le chef d'équipe de récolte

## 1. Objectif du diagramme

Ce diagramme décrit l'**exécution d'une tournée sur le terrain** :

- le chef d'équipe consulte ses tournées et sa feuille de route ;
- il démarre la tournée, enregistre la quantité récoltée sur chaque verger, met à jour le statut du verger et clôture la tournée ;
- il signale les incidents ;
- le responsable de collecte et l'administrateur supervisent les collectes en cours.

Sources dans le cahier des charges :

- §I.3 : « Chaque tournée est pilotée par un Chef d'équipe de récolte chargé de la supervision sur le terrain, de la mise à jour de l'avancement et des quantités récoltées » ;
- §I.4 : Chef d'équipe « supervise la récolte sur le terrain, met à jour l'avancement, les quantités récoltées et le statut du verger » ;
- §I.2 « Surveillance et suivi des collectes : aucun système en temps réel ne permet de suivre l'avancement des récoltes » ;
- §III.1 : utilisation sur téléphone, au verger.

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Chef d'équipe de récolte | principal | Exécute la tournée et met à jour avancement, quantités et statut ; signale les incidents | §I.3, §I.4 ; rôle `TEAM_LEADER` |
| Responsable de collecte | principal | Supervise en temps réel l'avancement des collectes | §I.2 (suivi en temps réel), §I.4 (il « planifie » et doit donc suivre l'exécution) |
| Administrateur | principal | Supervise l'ensemble des collectes (vue de pilotage) | Implémenté : `/api/harvest-monitoring` et `/api/collection-supervision` sont réservés à `ADMIN` |

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC63 | Consulter ses tournées affectées | Chef d'équipe | Haute |
| UC65 | Consulter la feuille de route | (extension de UC63) | Haute |
| UC64 | Démarrer une tournée | Chef d'équipe | Haute |
| UC66 | Enregistrer la quantité récoltée | Chef d'équipe | Haute |
| UC67 | Actualiser le statut du verger | (inclus dans UC66) | Haute |
| UC69 | Clôturer une tournée | Chef d'équipe | Haute |
| UC38 | Signaler un incident de tournée | Chef d'équipe (cas défini dans le diagramme 04) | Haute |
| UC70 | Superviser les collectes en cours | Resp. collecte, Administrateur | Haute |

## 4. Relations et justification

- **`UC66 <<include>> UC67` (Actualiser le statut du verger)**. À chaque enregistrement de récolte sur une étape, le statut du verger **doit** suivre : `HARVESTING` pendant la cueillette, `ACTIVE` quand elle est terminée. C'est systématique, donc *include*. Le cas est isolé parce que le §I.4 cite cette responsabilité à part (« et le statut du verger »).
- **`UC65 <<extend>> UC63`** (point d'extension « détail »). La feuille de route (étapes, itinéraire, ressources) ne s'ouvre **que si** le chef d'équipe sélectionne une tournée.
- **UC64 et UC69 sont deux cas distincts**. « Mettre à jour l'avancement » (§I.4) se concrétise par deux transitions d'état : `PLANNED → IN_PROGRESS` au démarrage, `IN_PROGRESS → COMPLETED` à la clôture.
- **UC66 n'est pas inclus dans UC69**. Les quantités sont saisies **au fil des étapes**, verger par verger, et non à la clôture.
- **UC38** est réutilisé depuis le diagramme 04, avec le même identifiant.
- **UC70** est une vue de **pilotage** agrégée sur toutes les tournées, réservée à l'encadrement.

## 5. Descriptions textuelles détaillées

### UC63 — Consulter ses tournées affectées

- **Acteur principal** : Chef d'équipe
- **Préconditions** : chef d'équipe authentifié (RG-T1).
- **Postconditions** : aucune.
- **Scénario nominal** :
  1. Le chef d'équipe ouvre « Mes tournées ».
  2. Le système lit **sa** partition de `tours_by_team_leader` et affiche les tournées à venir, en cours et récentes.
  3. Point d'extension « détail » : il ouvre une tournée (UC65).
- **Règles de gestion** :
  - RG73 : un chef d'équipe ne voit que les tournées qui lui sont affectées. Toute autre tournée renvoie « Tournée introuvable pour ce chef d'équipe ».

### UC64 — Démarrer une tournée

- **Acteur principal** : Chef d'équipe
- **Préconditions** : tournée affectée au chef d'équipe, au statut `PLANNED`.
- **Postconditions** :
  - tournée `IN_PROGRESS` ;
  - demandes de la tournée marquées « tournée en cours », ce qui **verrouille** la modification et l'annulation par l'agriculteur (RG34) ;
  - agriculteurs notifiés « Collecte en cours ».
- **Scénario nominal** :
  1. Arrivé sur place, le chef d'équipe choisit « Démarrer la tournée ».
  2. Le système vérifie que la tournée est `PLANNED`.
  3. Le système passe la tournée à `IN_PROGRESS`, horodate le démarrage et met à jour les trois projections de la tournée ainsi que les demandes.
  4. Le système notifie chaque agriculteur concerné.
- **Scénarios d'exception** :
  - 2a. La tournée n'est pas `PLANNED` (déjà démarrée, clôturée ou annulée) : « Seule une tournée planifiée peut démarrer ».
- **Règles de gestion** :
  - RG74 : une tournée `PLANNED` non démarrée après son heure prévue est **détectée en retard** par une vérification périodique interne au système (toutes les 15 min, `TourDelayMonitor`), qui notifie l'encadrement.

### UC66 — Enregistrer la quantité récoltée

- **Acteur principal** : Chef d'équipe
- **Préconditions** : tournée `IN_PROGRESS` ; l'étape (demande) appartient à la tournée.
- **Postconditions** :
  - quantité de l'étape enregistrée ;
  - étape `COMPLETED` si elle est déclarée terminée, sinon toujours `SCHEDULED` ;
  - statut du verger mis à jour (UC67) ;
  - agriculteur notifié.
- **Scénario nominal** :
  1. Le chef d'équipe sélectionne l'étape (verger) en cours dans la feuille de route.
  2. Il saisit la quantité récoltée (kg) et indique si la cueillette du verger est terminée.
  3. Le système vérifie l'état de la tournée et la valeur saisie.
  4. Le système enregistre la quantité sur l'étape et met à jour le total de la tournée.
  5. Le système met à jour le statut du verger (UC67).
  6. Le système notifie l'agriculteur (par exemple « Récolte terminée » sur son verger).
- **Scénarios alternatifs** :
  - 2a. Cueillette partielle (`completed = false`) : l'étape reste ouverte ; le chef d'équipe pourra corriger la quantité plus tard.
  - 2b. Correction d'une étape déjà terminée : la nouvelle valeur remplace l'ancienne.
- **Scénarios d'exception** :
  - 3a. Tournée non démarrée : « La tournée doit être démarrée pour enregistrer une récolte ».
  - 3b. Quantité négative ou supérieure à 1 000 000 kg : erreur de validation.
- **Règles de gestion** :
  - RG75 : 0 ≤ quantité ≤ 1 000 000 kg.
  - RG76 : la quantité de la tournée est la somme des quantités de ses étapes. Elle sert au calcul du rendement par verger (diagramme 09).
- **Exigences non fonctionnelles** : deux champs, gros boutons, utilisable en plein air sur téléphone (§III.1). La saisie doit pouvoir être renvoyée si le réseau est faible (**proposition** : mise en file locale côté client).

### UC67 — Actualiser le statut du verger

- **Acteur principal** : Chef d'équipe (via UC66)
- **Scénario nominal** :
  1. Au premier enregistrement sur une étape, le système passe le verger à `HARVESTING`.
  2. Quand l'étape est déclarée terminée, le système repasse le verger à `ACTIVE` et remet sa maturité à `UNKNOWN` jusqu'au prochain relevé.
- **Règles de gestion** :
  - RG77 : statuts du verger : `ACTIVE`, `HARVESTING`, `INACTIVE`.
  - RG78 : la carte (diagramme 02) reflète immédiatement le nouveau statut.

### UC69 — Clôturer une tournée

- **Acteur principal** : Chef d'équipe
- **Préconditions** : tournée `IN_PROGRESS`.
- **Postconditions** :
  - tournée `COMPLETED` et quantité totale enregistrée ;
  - toutes les étapes et demandes passent à `COMPLETED` ;
  - agriculteurs notifiés ;
  - la tournée devient « réceptionnable » au pressoir (diagramme 08).
- **Scénario nominal** :
  1. Le chef d'équipe choisit « Clôturer la tournée ».
  2. Le système affiche le récapitulatif : étapes, quantités saisies, total.
  3. Le chef d'équipe confirme la quantité totale et ajoute des notes éventuelles (2000 caractères max).
  4. Le système passe la tournée et ses demandes à `COMPLETED`, puis notifie.
- **Scénarios alternatifs** :
  - 1a. La tournée est clôturée **directement par la réception au pressoir** (UC73) : même résultat.
- **Scénarios d'exception** :
  - 2a. Tournée non `IN_PROGRESS` : « Seule une tournée en cours peut être clôturée ».

### UC70 — Superviser les collectes en cours

- **Acteur principal** : Responsable de collecte, Administrateur
- **Objectif** : suivre en temps réel l'avancement de toutes les tournées (§I.2) : tournées en cours, retardées ou terminées, quantités récoltées, incidents ouverts.
- **Préconditions** : acteur authentifié avec un rôle d'encadrement.
- **Scénario nominal** :
  1. L'acteur ouvre le tableau de supervision et choisit une période (par défaut : saison oléicole en cours).
  2. Le système lit les tournées de la période dans `tours_all` (lecture par plage sur `scheduled_date`) et les vergers.
  3. Le système affiche les tournées par statut, l'avancement en kg par rapport au prévu, les retards détectés et les incidents ouverts.
  4. Les notifications temps réel (démarrage, retard, incident) mettent à jour la vue.
- **Scénarios d'exception** :
  - 1a. Période supérieure à environ 3 ans : refus (plage maximale).
- **Règles de gestion** :
  - RG79 : la saison oléicole est paramétrable (`app.season.start` = 09-01, `app.season.end` = 01-31 par défaut).

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC63 | `GET /api/tours/my` | `TourController` | `TourService` | `tours_by_team_leader` (partition `team_leader_id`) |
| UC65 | `GET /api/tours/my` (étapes et ressources imbriquées) | `TourController` | `TourService` | `tours_by_team_leader` (UDT `TourStop`, `ResourceSnapshot`) |
| UC64 | `PATCH /api/tours/{id}/start` | `TourController` | `TourService.start`, `TourProjectionWriter` | `tours`, `tours_all`, `tours_by_team_leader`, tables de demandes, `notifications` |
| UC66 | `PATCH /api/tours/{id}/stops/{requestId}/harvest` (`harvestedQuantityKg`, `completed`) | `TourController` | `TourService.recordStopHarvest` | `tours*` (UDT `TourStop`), `harvest_requests*` |
| UC67 | **À compléter** : mise à jour de `orchards.orchard_status` dans `TourService.start` et `TourService.recordStopHarvest` | `TourController` | `TourService` + `OrchardRepository` | `orchards` |
| UC69 | `PATCH /api/tours/{id}/complete` (`harvestedQuantityKg`, `notes`) | `TourController` | `TourService.complete` | `tours*`, `harvest_requests*`, `notifications` |
| UC38 | `POST /api/tours/{id}/incidents` | `TourController` | `TourService.reportIncident`, `IncidentService` | `incidents` |
| UC70 | `GET /api/harvest-monitoring` ; `GET /api/collection-supervision` ; `GET /api/stats/me` (périmètre resp. collecte) | `HarvestMonitoringController`, `CollectionSupervisionController`, `UserStatsController` | `HarvestMonitoringService`, `CollectionSupervisionService`, `UserStatsService` | `tours_all`, `orchards`, `incidents` |
| RG74 | tâche `@Scheduled` (aucun endpoint) | — | `TourDelayMonitor` | `tours_all`, `business_events_by_day` |

## 7. Hypothèses et propositions

- **Écart à combler** : le cahier des charges confie au chef d'équipe la mise à jour du **statut du verger**. Le code met à jour le statut de l'**étape** (`TourStop.status`), mais pas `orchards.orchard_status` : `HARVESTING` n'est jamais écrit. Il faut l'ajouter (UC67, RG77 et RG78) pour garder la carte cohérente.
- **Remise de la maturité à `UNKNOWN`** après récolte (UC67) : proposition.
- **Supervision par le responsable de collecte** : `/api/harvest-monitoring` et `/api/collection-supervision` sont aujourd'hui réservés à `ADMIN`. Le responsable de collecte dispose d'une vue via `/api/stats/me`. **Proposition** : ouvrir ces deux endpoints en lecture à `COLLECTION_MANAGER`, puisque le §I.2 vise d'abord l'encadrement des collectes.
- **Saisie hors ligne** (UC66) : proposition liée à l'usage au verger.
- **Retirés par rapport à la version précédente** : le cas abstrait UC68 « Mettre à jour l'avancement » et sa généralisation vers UC64 et UC69.
