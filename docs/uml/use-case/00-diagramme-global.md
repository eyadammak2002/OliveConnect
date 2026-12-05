![Figure 1 : Diagramme de cas d'utilisation global du système OliveConnect](00-diagramme-global.png)

Figure 1 : Diagramme de cas d'utilisation global du système OliveConnect

# 00 — Diagramme de cas d'utilisation global

## 1. Objectif du diagramme

Ce diagramme donne la **vue d'ensemble** du système. Chacun des dix modules fonctionnels y figure comme un cas d'utilisation de synthèse (G01 à G10), placé directement dans le rectangle système, sans package ni relation `<<include>>`/`<<extend>>`. Chaque module est détaillé dans le diagramme qui porte son numéro.

Il couvre l'ensemble du cahier des charges :
- §I.3 : cycle déclaration → planification → tournée → pressoir ;
- §I.4 : acteurs du système ;
- §II : les cinq fonctionnalités proposées ;
- §III.2 : mise à jour des données ;
- §V : hébergement et supervision.

Chaque acteur n'est relié qu'à ses **responsabilités principales**, telles que les définissent le tableau des acteurs (§I.4) et le tableau des fonctionnalités (§II). Les accès secondaires (par exemple, la consultation de la carte par le responsable de collecte) sont montrés dans les diagrammes détaillés. Ce choix limite les croisements de traits et garde la figure lisible.

| Fonctionnalité du cahier des charges (§II) | Cas de synthèse | Diagramme détaillé |
|---|---|---|
| Plateforme de gestion des collectes et des vergers | G02, G03, G05, G07 | 02, 03, 05, 07 |
| Module de gestion des alertes terrain | G04 | 04 |
| Système de gestion des ressources | G06 | 06 |
| Carte interactive vergers / rendements | G02 | 02 |
| Tableau de bord des performances | G09 | 09 |
| Exigences transverses (sécurité, import, supervision) | G01, G08, G10 | 01, 08, 10 |

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Visiteur | principal | Consulte la carte publique, demande son inscription | §I.4 « internaute non authentifié » |
| Agriculteur | principal | Gère ses vergers, déclare ses récoltes, signale les alertes | §I.4 |
| Responsable de collecte | principal | Planifie les tournées, traite les alertes, consulte les indicateurs | §I.4, §II |
| Chef d'équipe de récolte | principal | Supervise la récolte sur le terrain | §I.3, §I.4 |
| Responsable logistique | principal | Gère les ressources et leur calendrier | §I.4 |
| Responsable du pressoir | principal | Réceptionne les olives, consulte les indicateurs | §I.4, §II |
| Administrateur | principal | Gère les comptes, administre la plateforme, consulte les indicateurs | §I.4, §II |

Les acteurs secondaires (Service météo / capteurs, Système du pressoir, Service de messagerie, Service de diagnostic IA) ne sont pas représentés ici. Ils n'interviennent que dans des cas précis et apparaissent dans les diagrammes détaillés 01, 04, 08 et 10. La hiérarchie des acteurs (généralisation vers « Utilisateur authentifié ») fait l'objet du diagramme 00b.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation (synthèse) | Acteur(s) | Priorité | Détail |
|---|---|---|---|---|
| G01 | Gérer les comptes utilisateurs | Visiteur, Administrateur | Haute | [01](01-authentification-et-comptes.md) |
| G02 | Gérer les vergers | Visiteur, Agriculteur | Haute | [02](02-vergers-et-carte-interactive.md) |
| G03 | Déclarer et suivre les récoltes | Agriculteur | Haute | [03](03-declaration-et-gestion-des-recoltes.md) |
| G04 | Gérer les alertes terrain | Agriculteur, Resp. collecte | Haute | [04](04-alertes-terrain.md) |
| G05 | Planifier les tournées | Resp. collecte | Haute | [05](05-planification-des-tournees.md) |
| G06 | Gérer les ressources | Resp. logistique | Haute | [06](06-gestion-des-ressources.md) |
| G07 | Superviser la récolte terrain | Chef d'équipe | Haute | [07](07-suivi-terrain-chef-equipe.md) |
| G08 | Réceptionner les olives au pressoir | Resp. pressoir | Haute | [08](08-reception-au-pressoir.md) |
| G09 | Consulter les indicateurs de performance | Resp. collecte, Resp. pressoir, Administrateur | Moyenne | [09](09-tableau-de-bord-performances.md) |
| G10 | Administrer la plateforme | Administrateur | Moyenne | [10](10-import-donnees-et-supervision.md) |

## 4. Relations et justification

- **Associations simples** (trait sans flèche) entre chaque acteur et les modules dont il est responsable.
- **Aucun `<<include>>` ni `<<extend>>`**. G01 à G10 sont des regroupements fonctionnels, pas des comportements exécutables : leurs relations internes sont modélisées dans les diagrammes détaillés.
- **Aucune généralisation**. La généralisation des six profils vers « Utilisateur authentifié » est présentée dans le diagramme 00b et rappelée dans le diagramme 01, afin de ne pas surcharger la vue globale.

## 5. Descriptions textuelles détaillées

Les descriptions complètes (préconditions, scénarios, règles de gestion) figurent dans chaque diagramme détaillé. On rappelle ici le **cycle métier principal** (§I.3) qui enchaîne les modules :

1. L'agriculteur déclare une récolte planifiée ou urgente (G03), ou signale une maturité (G04).
2. Le responsable de collecte valide la demande et planifie la tournée selon la maturité et les ressources disponibles (G05, G06).
3. L'agriculteur est notifié ; il peut modifier ou annuler la demande tant que la tournée n'a pas démarré (G03).
4. Le chef d'équipe exécute la tournée et met à jour l'avancement, les quantités et le statut du verger (G07).
5. Le responsable du pressoir réceptionne les olives, enregistre le poids et la qualité et communique la capacité restante (G08).
6. Les indicateurs (rendement, délais, taux de remplissage) sont recalculés (G09).

**Règles transverses**, valables pour tous les diagrammes :

- **RG-T1** : tout cas d'utilisation, hors ceux du Visiteur, a pour **précondition** que l'acteur soit authentifié (jeton JWT valide) avec le rôle requis. L'authentification n'est modélisée que dans le diagramme 01.
- **RG-T2** : un agriculteur ne voit que ses propres vergers, demandes, notifications et diagnostics (§III.1 Sécurité).
- **RG-T3** : une consultation de la carte ou une recherche répond en moins de 10 s (§III.1 Performance).
- **RG-T4** : toutes les interfaces sont utilisables sur téléphone (§III.1, §IV.3).
- **RG-T5** : chaque changement d'état important (demande, tournée, réception, incident) produit une **notification** en temps réel aux acteurs concernés. C'est un comportement interne du système, décrit dans les postconditions et non représenté comme un cas d'utilisation.

## 6. Traçabilité vers l'implémentation

| ID | Préfixe(s) REST (Spring Boot) | Contrôleur(s) | Tables Cassandra (+ cache Redis) |
|---|---|---|---|
| G01 | `/api/auth/**`, `/api/users/**`, `/api/farmers/**` | `AuthController`, `UserController`, `FarmerController` | `users`, `users_by_email`, `registration_requests`, `invitation_tokens`, `farmers` |
| G02 | `/api/public/**`, `/api/orchards/**`, `/api/olive-varieties/**` | `PublicController`, `OrchardController`, `OrchardMapController`, `OliveVarietyController` | `orchards`, `olive_varieties` ; Redis `publicOrchards`, `publicStats`, `oliveVarieties` |
| G03 | `/api/harvest-requests/**`, `/api/notifications/**`, `/api/dashboard/farmer` | `HarvestRequestController`, `NotificationController`, `FarmerDashboardController` | `harvest_requests`, `harvest_requests_queue`, `harvest_request_lookup`, `notifications` |
| G04 | `/api/diagnoses/**`, `/api/incidents/**`, `/api/weather/**` | `DiagnosisController`, `IncidentController`, `WeatherController` | `diagnoses`, `incidents`, `weather_data`, `weather_alerts` |
| G05 | `/api/harvest-requests/{id}/approve`, `/api/harvest-requests/{id}/reject`, `/api/tours/**` | `HarvestRequestController`, `TourController` | `tours`, `tours_all`, `tours_by_team_leader` |
| G06 | `/api/workers`, `/api/tractors`, `/api/bennes`, `/api/equipment` | `WorkerController`, `TractorController`, `BenneController`, `EquipmentController` | `resources` (partition `category`) |
| G07 | `/api/tours/my`, `/api/tours/{id}/start`, `/api/tours/{id}/complete`, `/api/harvest-monitoring` | `TourController`, `HarvestMonitoringController` | `tours_by_team_leader`, `tours_all`, `orchards` |
| G08 | `/api/receipts/**`, `/api/mills/**` | `ReceiptController`, `MillController` | `receipts_by_tour`, `receipts_by_mill_day`, `mills` |
| G09 | `/api/admin/stats`, `/api/stats/me`, `/api/business-events/**` | `AdminStatsController`, `UserStatsController`, `BusinessEventController` | `tours_all`, `receipts_by_mill_day`, `business_events_by_day` ; Redis `adminStats` |
| G10 | `/api/admin/activity-log`, `/api/admin/sharding`, `/actuator/**` ; import : à créer | `AdminActivityLogController`, `ShardingController` | `business_events_by_day` ; `import_jobs` (à créer) |

## 7. Hypothèses et propositions

- **Sept acteurs principaux** : la limite de six acteurs par diagramme est dépassée d'une unité. Les sept acteurs viennent tous du §I.4, et découper la vue globale lui ferait perdre sa fonction de synthèse.
- **Acteurs retirés** par rapport à la version précédente : « Horloge / planificateur » et « Outil de supervision », absents du cahier des charges. Les déclenchements périodiques et la supervision sont décrits comme comportements internes dans le diagramme 10.
- **Associations réduites aux responsabilités principales** : voir § 1.
