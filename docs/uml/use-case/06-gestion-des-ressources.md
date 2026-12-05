![Figure 8 : Diagramme de cas d'utilisation « Gestion des ressources »](06-gestion-des-ressources.png)

Figure 8 : Diagramme de cas d'utilisation « Gestion des ressources »

# 06 — Système de gestion des ressources

## 1. Objectif du diagramme

Ce diagramme couvre la **gestion des ressources** de la coopérative :

- ouvriers saisonniers, tracteurs, bennes et matériel (filets, vibrateurs) ;
- l'approvisionnement en matériel ;
- la consultation des disponibilités et du calendrier par ressource, qui alimentent la planification des tournées (diagramme 05).

Sources dans le cahier des charges :

- §I.1 : « forte pression sur les ressources (travailleurs saisonniers, tracteurs, bennes) » ;
- §I.4 : Responsable logistique « gère les ouvriers saisonniers, les tracteurs, les bennes et le matériel (filets, vibrateurs) ; tient le calendrier des tournées » ;
- §II, fonctionnalité « Système de gestion des ressources » : « calendrier des tournées par ressource (ouvriers, tracteurs, bennes) ; outil logistique pour les approvisionnements (filets, vibrateurs) » (acteurs : Resp. logistique, Resp. collecte) ;
- §VI : « gestion […] des ressources (équipements et employés saisonniers) et leur affectation aux tournées ».

L'**affectation** des ressources à une tournée est modélisée dans le diagramme 05 (UC49) : c'est le responsable de collecte qui l'effectue.

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Responsable logistique | principal | Crée, modifie et retire les ressources ; réapprovisionne le matériel ; consulte disponibilités et calendrier | §I.4 ; droits `ResourceRoles.MANAGE` |
| Responsable de collecte | principal | Consulte les ressources, leur disponibilité et leur calendrier pour planifier | §II (acteur cité) ; droits `ResourceRoles.READ` |

L'**Administrateur** dispose aussi des droits de gestion (`ResourceRoles.MANAGE` = `ADMIN` + `LOGISTICS_MANAGER`), à titre de secours. Il n'est pas dessiné : ce n'est pas sa responsabilité au sens du §I.4.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC54 | Gérer les ouvriers saisonniers | Resp. logistique | Haute |
| UC55 | Gérer les tracteurs | Resp. logistique | Haute |
| UC56 | Gérer les bennes | Resp. logistique | Haute |
| UC57 | Gérer le matériel agricole | Resp. logistique | Haute |
| UC58 | Réapprovisionner le matériel | (extension de UC57) | Moyenne |
| UC61 | Consulter la disponibilité des ressources | Resp. logistique, Resp. collecte | Haute |
| UC60 | Consulter le calendrier par ressource | Resp. logistique, Resp. collecte | Moyenne |

## 4. Relations et justification

- **`UC58 <<extend>> UC57`** (point d'extension « stock »). Le réapprovisionnement n'a lieu **que si** le stock d'un matériel passe sous son seuil d'alerte (`lowStockThreshold`) ou est insuffisant pour les tournées à venir. C'est « l'outil logistique pour les approvisionnements » du §II.
- **Quatre cas de gestion distincts (UC54 à UC57)**, sans cas parent abstrait. Ils suivent le même schéma CRUD (créer, consulter, modifier, changer de statut, retirer), décrit une seule fois en § 5, et ne diffèrent que par leurs attributs. Côté données, ils partagent **une seule table** `resources`, partitionnée par `category` (`WORKER`, `TRACTOR`, `BENNE`, `EQUIPMENT`).
- **UC61 et UC60 sont séparés**. UC61 est une vue **instantanée** (liste et statut) ; UC60 est une vue **temporelle** (jours et tournées où une ressource est engagée).
- **Un croisement** subsiste entre les traits des deux acteurs vers UC60 et UC61 : deux acteurs partageant les deux mêmes cas produisent nécessairement un croisement.

## 5. Descriptions textuelles détaillées

### Scénario commun de UC54 à UC57 — Gérer une ressource

- **Acteur principal** : Responsable logistique (l'administrateur a les mêmes droits)
- **Objectif** : maintenir à jour l'inventaire des moyens de récolte et de transport.
- **Préconditions** : acteur authentifié (RG-T1), avec le rôle `LOGISTICS_MANAGER` ou `ADMIN`.
- **Postconditions** : ressource créée, modifiée ou retirée dans `resources` ; l'action est journalisée.
- **Scénario nominal** :
  1. L'acteur ouvre l'onglet de la catégorie (ouvriers, tracteurs, bennes ou matériel).
  2. Le système liste les ressources de la catégorie : **une seule lecture de partition**.
  3. L'acteur choisit « Ajouter » et saisit les attributs propres à la catégorie.
  4. Le système valide les champs et enregistre la ressource au statut `AVAILABLE`.
- **Scénarios alternatifs** :
  - 3a. **Modifier** : l'acteur sélectionne une ressource, modifie ses attributs ou son statut (par exemple `MAINTENANCE` pour un tracteur en panne), et le système enregistre.
  - 3b. **Retirer** : l'acteur supprime la ressource après confirmation.
- **Scénarios d'exception** :
  - 4a. Champ obligatoire manquant ou trop long (par exemple une référence de plus de 50 caractères) : erreur de validation.
  - 3c. Ressource introuvable : `ResourceNotFoundException`.
  - 3d. Rôle insuffisant (le responsable de collecte tente d'écrire) : 403.
- **Règles de gestion** :
  - RG63 : statuts possibles : `AVAILABLE`, `MAINTENANCE`, `UNAVAILABLE`. Seule une ressource `AVAILABLE` est proposée à la planification.
  - RG64 : une ressource en `MAINTENANCE` ou `UNAVAILABLE` reste **dans** les tournées passées : leur historique est figé par copie (RG59).
  - RG65 (**proposition**) : interdire la suppression d'une ressource affectée à une tournée `PLANNED` ou `IN_PROGRESS`. Il faut la passer en `UNAVAILABLE` à la place.
  - RG66 : le statut porte un index secondaire **toujours combiné** à la clé de partition `category`, jamais utilisé seul (bonne pratique Cassandra).

### UC54 — Gérer les ouvriers saisonniers

- Attributs : nom complet (120 caractères max), téléphone, compétence (par exemple cueillette, conduite de vibreur), disponibilité.
- RG67 : un ouvrier n'est affecté qu'à une tournée par jour (RG54).

### UC56 — Gérer les bennes

- Attributs : référence, type, **capacité (tonnes, attribut `capacity_tons`)**, immatriculation.
- RG68 : la capacité sert au contrôle « capacité des bennes ≥ tonnage » (RG56) et au calcul du **taux de remplissage** à la réception (diagramme 08).

### UC57 — Gérer le matériel agricole

- Attributs : type (`NET` = filet, `SHAKER` = vibreur), référence, **quantité en stock**, **seuil d'alerte**.
- Point d'extension « stock » : UC58.

### UC58 — Réapprovisionner le matériel

- **Acteur principal** : Responsable logistique
- **Préconditions** : le matériel existe ; son stock est sous le seuil d'alerte, ou un besoin est anticipé.
- **Postconditions** : la quantité en stock est augmentée ; le mouvement est journalisé.
- **Scénario nominal** :
  1. Le système signale les matériels dont la quantité est ≤ au seuil d'alerte.
  2. Le responsable sélectionne un matériel et choisit « Réapprovisionner ».
  3. Il saisit la quantité reçue.
  4. Le système ajoute la quantité au stock et enregistre.
- **Scénarios d'exception** :
  - 3a. Quantité ≤ 0 : erreur de validation.
- **Règles de gestion** :
  - RG69 : la quantité et le seuil sont ≥ 0.
  - RG70 : le réapprovisionnement est un **ajout** au stock, pas un remplacement de la valeur.

### UC61 — Consulter la disponibilité des ressources

- **Acteur principal** : Responsable logistique, Responsable de collecte
- **Scénario nominal** :
  1. L'acteur ouvre la vue des ressources, éventuellement pour une date.
  2. Le système affiche, par catégorie, les ressources, leur statut et, pour une date donnée, celles qui sont déjà engagées.
- **Règles de gestion** :
  - RG71 : le responsable de collecte a un accès **en lecture seule**.

### UC60 — Consulter le calendrier par ressource

- **Acteur principal** : Responsable logistique, Responsable de collecte
- **Objectif** : savoir quels jours une ressource (un tracteur, une benne, un ouvrier) est engagée, et dans quelle tournée.
- **Scénario nominal** :
  1. L'acteur sélectionne une ressource et une période.
  2. Le système parcourt les tournées de la période (`tours_all`) et retient celles dont les ressources affectées contiennent la ressource choisie.
  3. Le système affiche un calendrier : jours occupés, tournée, statut et chef d'équipe.
- **Scénarios alternatifs** :
  - 1a. Sans ressource sélectionnée : calendrier global des tournées (UC53).
- **Règles de gestion** :
  - RG72 : seules les tournées `PLANNED` et `IN_PROGRESS` bloquent une ressource ; les tournées `CANCELLED` sont ignorées.

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC54 à UC57 (socle commun) | CRUD par catégorie ci-dessous | — | `ResourceStore` (socle commun) | `resources` (partition `category`, clustering `id` ; index secondaire `status`) |
| UC54 | `POST /api/workers`, `GET /api/workers`, `GET /api/workers/{id}`, `PUT /api/workers/{id}`, `DELETE /api/workers/{id}` | `WorkerController` | `WorkerService` | `resources` (`category = WORKER`) |
| UC55 | `POST /api/tractors`, `GET /api/tractors`, `GET /api/tractors/{id}`, `PUT /api/tractors/{id}`, `DELETE /api/tractors/{id}` | `TractorController` | `TractorService` | `resources` (`category = TRACTOR`) |
| UC56 | `POST /api/bennes`, `GET /api/bennes`, `GET /api/bennes/{id}`, `PUT /api/bennes/{id}`, `DELETE /api/bennes/{id}` | `BenneController` | `BenneService` | `resources` (`category = BENNE`) |
| UC57 | `POST /api/equipment`, `GET /api/equipment`, `GET /api/equipment/{id}`, `PUT /api/equipment/{id}`, `DELETE /api/equipment/{id}` | `EquipmentController` | `EquipmentService` | `resources` (`category = EQUIPMENT`) |
| UC58 | `POST /api/equipment/{id}/restock` | `EquipmentController` | `EquipmentService` | `resources` (`attributes['quantity']`) |
| UC61 | `GET` des quatre contrôleurs (droit `ResourceRoles.READ`) ; disponibilité datée : `GET /api/tours/planning-context?date=` | contrôleurs de ressources, `TourController` | services de ressources, `TourPlanningServiceImpl` | `resources`, `tours_all` |
| UC60 | Actuel : `GET /api/tours` et `GET /api/tours/calendar` (vue par tournée). **À créer** : paramètre `resourceId` sur `/api/tours/calendar`, ou `GET /api/resources/{id}/calendar` | `TourController` | `TourCalendarServiceImpl` | `tours_all` (UDT `ResourceSnapshot`) ; **option** : table `tours_by_resource` (partition `resource_id`, clustering `scheduled_date`) |

## 7. Hypothèses et propositions

- **Calendrier par ressource** (§II) : non implémenté tel quel. Le calendrier actuel est organisé par tournée. Deux options :
  - **Option A**, simple : filtrer `tours_all` par `resourceId` côté service. La partition est unique et bornée par la période.
  - **Option B**, conforme à la modélisation Cassandra « une table par requête » : écrire une projection `tours_by_resource` lors de la création ou de la modification de la tournée, comme `tours_by_team_leader`.
- **RG65** (suppression interdite si la ressource est engagée) : proposition.
- **Pressoirs** : `ResourceCategory` contient aussi `PRESSOIR`, mais la gestion des pressoirs relève du diagramme 08 (UC79), car un pressoir est géré par l'administrateur et le responsable du pressoir, et non par la logistique.
- **Alerte de stock bas** : le seuil existe dans le modèle. Notifier automatiquement le responsable logistique quand il est franchi est une **proposition**.
- **Retirés par rapport à la version précédente** : le cas abstrait UC59 « Gérer une ressource », la généralisation des quatre gestions et l'association de l'Administrateur (droit de secours décrit au § 2).
