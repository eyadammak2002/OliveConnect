![Figure 4 : Diagramme de cas d'utilisation « Vergers et carte interactive »](02-vergers-et-carte-interactive.png)

Figure 4 : Diagramme de cas d'utilisation « Vergers et carte interactive »

# 02 — Vergers et carte interactive

## 1. Objectif du diagramme

Ce diagramme couvre :
- le **référentiel des vergers** : enregistrement et gestion par l'agriculteur, référentiel des variétés par l'administrateur ;
- la **carte interactive** : carte publique pour le visiteur, carte détaillée (maturité, variétés, statuts de récolte) pour les profils authentifiés.

Sources dans le cahier des charges :
- §I.4 : l'agriculteur « enregistre ses vergers » ; le visiteur « consulte la carte publique des vergers et les informations générales » ;
- §II, fonctionnalité « Carte interactive vergers / rendements » : « visualisation des vergers avec niveaux de maturité, types d'olives et statuts de récolte » (acteurs : Visiteur, Agriculteur, Responsable de collecte) ;
- §III.1 : performance inférieure à 10 s ;
- §III.2 : les variétés d'olives font partie des référentiels.

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Visiteur | principal | Consulte la carte publique et les informations générales | §I.4, §II |
| Agriculteur | principal | Enregistre et gère ses vergers ; consulte la carte détaillée de **ses** vergers | §I.4, §II, §III.1 Sécurité |
| Responsable de collecte | principal | Consulte la carte détaillée de **tous** les vergers et les statistiques | §II |
| Administrateur | principal | Gère les variétés d'olives ; consulte la carte et les statistiques | §I.4 « paramètre le système » ; §III.2 |

Les autres profils (chef d'équipe, responsables logistique et pressoir) ont aussi un accès en lecture à la carte détaillée (`SecurityConfig`). Ils ne sont pas dessinés, car ce n'est pas leur activité principale et la limite de six acteurs serait dépassée.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC12 | Consulter la carte publique | Visiteur | Haute |
| UC13 | Consulter les informations générales | Visiteur | Moyenne |
| UC14 | Enregistrer un verger | Agriculteur | Haute |
| UC15 | Localiser le verger | (inclus dans UC14) | Haute |
| UC16 | Gérer ses vergers | Agriculteur | Haute |
| UC18 | Consulter la carte détaillée | Agriculteur, Resp. collecte, Administrateur | Haute |
| UC19 | Filtrer les vergers | (extension de UC18) | Moyenne |
| UC17 | Consulter la fiche d'un verger | (extension de UC18) | Moyenne |
| UC20 | Consulter les statistiques cartographiques | Resp. collecte, Administrateur | Moyenne |
| UC21 | Gérer les variétés d'olives | Administrateur | Moyenne |

## 4. Relations et justification

- **`UC14 <<include>> UC15` (Localiser le verger)**. Sans coordonnées, un verger ne peut ni apparaître sur la carte ni entrer dans une tournée : la localisation est **obligatoire** à chaque enregistrement. La position GPS du téléphone est proposée automatiquement (§III.1), avec placement manuel du marqueur en repli.
- **`UC19 <<extend>> UC18` (Filtrer les vergers)**. Point d'extension « filtrage » : la carte s'affiche sans filtre. Le filtrage n'a lieu **que si** l'utilisateur saisit un critère (texte, agriculteur, variété, maturité, statut de récolte).
- **`UC17 <<extend>> UC18` (Consulter la fiche)**. Point d'extension « sélection » : la fiche détaillée (alertes récentes, demandes) ne s'ouvre **que si** l'utilisateur clique sur un marqueur.
- **UC12 et UC18 sont deux cas distincts**. La carte publique ne montre que des coordonnées approximatives, sans nom d'agriculteur ni maturité. La carte détaillée est soumise à authentification et le périmètre dépend du rôle. Ce sont deux écrans et deux endpoints différents.
- **Relation non dessinée** (limite de trois relations) : le choix des variétés lors de l'enregistrement se fait dans le référentiel actif (UC21). Il est décrit dans le scénario de UC14.

## 5. Descriptions textuelles détaillées

### UC12 — Consulter la carte publique
- **Acteur principal** : Visiteur.
- **Préconditions** : aucune (accès anonyme).
- **Postconditions** : aucune modification.
- **Scénario nominal** :
  1. Le visiteur ouvre la page « Carte ».
  2. Le système renvoie les vergers publics : nom, gouvernorat, délégation, variétés, coordonnées **approximatives**.
  3. Le système affiche les marqueurs.
- **Scénarios alternatifs** :
  - 2a. La liste est déjà en cache Redis (`publicOrchards`) : réponse immédiate.
- **Scénarios d'exception** :
  - 2b. Redis indisponible : lecture directe en base.
  - 3a. Fond de carte inaccessible : affichage sous forme de liste.
- **Règles de gestion** :
  - RG16 : la vue publique n'expose ni l'agriculteur, ni les coordonnées exactes, ni les quantités.
  - RG17 (proposition) : un verger `INACTIVE` n'est pas affiché.
- **Exigences non fonctionnelles** : réponse inférieure à 10 s (§III.1), en pratique inférieure à 1 s grâce au cache.

### UC14 — Enregistrer un verger
- **Acteur principal** : Agriculteur.
- **Préconditions** : agriculteur authentifié (RG-T1).
- **Postconditions** : verger créé dans `orchards` (partition `farmer_id`), statut `ACTIVE`, maturité `UNKNOWN` ; caches publics invalidés.
- **Scénario nominal** :
  1. L'agriculteur choisit « Ajouter un verger ».
  2. Il saisit le nom, la superficie, le nombre d'oliviers, le gouvernorat, la délégation et l'adresse.
  3. Il choisit la ou les variétés dans le référentiel actif.
  4. Le système localise le verger (UC15) : position GPS proposée, ou marqueur placé à la main.
  5. Le système valide, enregistre et affiche le verger sur la carte.
- **Scénarios alternatifs** :
  - 4a. Géolocalisation refusée par le navigateur : placement manuel du marqueur.
- **Scénarios d'exception** :
  - 5a. Coordonnées invalides, ou superficie ou nombre d'arbres ≤ 0 : erreur de validation.
- **Règles de gestion** :
  - RG18 : un verger appartient à un seul agriculteur ; `farmer_id` est la clé de partition.
  - RG19 : seules les variétés **actives** sont proposées.
  - RG20 : le nom de l'agriculteur et celui de la variété sont dupliqués dans la ligne du verger (dénormalisation), pour afficher la carte sans jointure.
- **Exigences non fonctionnelles** : formulaire en quelques saisies, utilisable au verger sur téléphone.

### UC16 — Gérer ses vergers
- **Acteur principal** : Agriculteur.
- **Préconditions** : l'agriculteur est propriétaire du verger.
- **Scénario nominal** :
  1. L'agriculteur liste ses vergers.
  2. Il en modifie un (caractéristiques, position, maturité) ou le supprime après confirmation.
  3. Le système enregistre et met à jour `updatedAt`.
- **Scénarios d'exception** :
  - 2a. Verger d'un autre agriculteur : introuvable dans sa partition (404).
  - 2b. Suppression d'un verger qui a une demande en cours : refus (proposition).
- **Règles de gestion** :
  - RG21 : un agriculteur ne modifie que ses vergers (RG-T2).

### UC18 — Consulter la carte détaillée
- **Acteurs principaux** : Agriculteur, Responsable de collecte, Administrateur.
- **Préconditions** : utilisateur authentifié avec un rôle autorisé.
- **Scénario nominal** :
  1. L'utilisateur ouvre la carte.
  2. Le système détermine le périmètre : ses vergers pour un agriculteur, tous les vergers pour un profil de la coopérative.
  3. Le système affiche les marqueurs colorés selon la maturité (`NOT_READY`, `OPTIMAL`, `URGENT`, `UNKNOWN`), avec le statut (`ACTIVE`, `HARVESTING`, `INACTIVE`) et les variétés.
  4. Point d'extension « filtrage » : UC19.
  5. Point d'extension « sélection » : UC17.
- **Scénarios d'exception** :
  - 2a. Rôle non autorisé : 403.
- **Règles de gestion** :
  - RG22 : le périmètre dépend du rôle (`OrchardMapServiceImpl.findMap`).
  - RG23 : un verger ayant une alerte récente est mis en évidence (UDT `recent_alerts`).
- **Exigences non fonctionnelles** : réponse inférieure à 10 s avec plusieurs centaines d'agriculteurs ; une seule table dénormalisée est lue.

### UC19 — Filtrer les vergers
- **Acteur principal** : utilisateur de UC18.
- **Scénario nominal** :
  1. L'utilisateur saisit un ou plusieurs critères.
  2. Le système renvoie les vergers correspondants.
  3. La carte se recentre sur le résultat.
- **Scénarios alternatifs** :
  - 2a. Aucun résultat : message « aucun verger ne correspond ».
- **Règles de gestion** :
  - RG24 : pour un agriculteur, le critère « agriculteur » est ignoré (toujours lui-même).

### UC21 — Gérer les variétés d'olives
- **Acteur principal** : Administrateur.
- **Postconditions** : variété créée ou modifiée ; cache `oliveVarieties` invalidé.
- **Scénario nominal** :
  1. L'administrateur liste les variétés.
  2. Il en ajoute une ou en modifie une (nom, description, état actif).
  3. Le système enregistre.
- **Scénarios d'exception** :
  - 2a. Nom déjà existant : refus.
- **Règles de gestion** :
  - RG25 : une variété utilisée par un verger est désactivée, jamais supprimée.
  - RG26 : le catalogue initial est chargé au démarrage (`OliveVarietyCatalogInitializer`).

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra / cache |
|---|---|---|---|---|
| UC12 | `GET /api/public/orchards` | `PublicController` | `OrchardService.findPublic` | `orchards` ; Redis `publicOrchards` |
| UC13 | `GET /api/public/stats` | `PublicController` | `PublicStatsService` | `orchards`, `farmers`, `tours_all` ; Redis `publicStats` |
| UC14 | `POST /api/orchards` ; `GET /api/olive-varieties/active` | `OrchardController`, `OliveVarietyController` | `OrchardService`, `OliveVarietyService` | `orchards`, `olive_varieties` |
| UC15 | champs `latitude` et `longitude` de `POST /api/orchards` | `OrchardController` | `OrchardService` | `orchards` |
| UC16 | `GET /api/orchards`, `GET /api/orchards/{id}`, `PUT /api/orchards/{id}`, `DELETE /api/orchards/{id}` | `OrchardController` | `OrchardService` | `orchards` |
| UC18 | `GET /api/orchards/map` | `OrchardMapController` | `OrchardMapService` | `orchards` |
| UC19 | `GET /api/orchards/map/search?query=&farmerId=&variety=&maturityStatus=&harvestStatus=` | `OrchardMapController` | `OrchardMapService` | `orchards`, `harvest_requests` |
| UC17 | `GET /api/orchards/map/{id}` | `OrchardMapController` | `OrchardMapService` | `orchards` (UDT `recent_alerts`) |
| UC20 | `GET /api/orchards/map/statistics` | `OrchardMapController` | `OrchardMapService` | `orchards` |
| UC21 | `GET /api/olive-varieties`, `POST /api/olive-varieties`, `PUT /api/olive-varieties/{id}` | `OliveVarietyController` | `OliveVarietyService` | `olive_varieties` ; Redis `oliveVarieties` |

## 7. Hypothèses et propositions

- **Parcelles** : le §III.2 cite « vergers, parcelles », mais le modèle actuel assimile la parcelle au verger. Une entité `Parcelle` dédiée (table `parcels_by_orchard`) est à arbitrer avec l'enseignant.
- **UC22 « Sélectionner les variétés »** et la généralisation UC18 → UC12 de la version précédente ont été retirés, pour respecter les limites de dix cas et de trois relations.
- **RG17, RG25 et le refus de suppression (UC16, 2b)** : règles proposées.
- **Rendement sur la carte** : calculé dans le tableau de bord (diagramme 09) ; il peut être affiché dans la fiche du verger (UC17).
