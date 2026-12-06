![Figure 1 : Diagramme de cas d'utilisation global du système OliveConnect](00-diagramme-global.png)

Figure 1 : Diagramme de cas d'utilisation global du système OliveConnect

# 00 — Diagramme de cas d'utilisation global

## 1. Objectif du diagramme

Vue d'ensemble du système : chaque acteur y est relié aux cas d'utilisation qui lui apportent une **valeur métier directe**. Le détail de chaque module figure dans les diagrammes 01 à 10.

Couverture du cahier des charges : §I.3 (cycle déclaration → planification → tournée → pressoir), §I.4 (acteurs), §II (fonctionnalités), §III.2 et §V (administration).

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Visiteur | principal | Consulte la carte publique, demande son inscription | §I.4 ; endpoints publics `GET /api/public/orchards`, `GET /api/public/stats`, `POST /api/auth/registration-requests` |
| *Utilisateur authentifié* (abstrait) | principal | Socle commun : s'authentifier, consulter les indicateurs de son périmètre | Généralisation des six profils (diagramme 00b) ; `POST /api/auth/login`, `GET /api/stats/me` |
| Agriculteur | principal | Gère ses vergers, déclare et suit ses récoltes, signale les alertes | §I.4 |
| Responsable de collecte | principal | Valide les demandes, planifie les tournées, traite les alertes | §I.4, §II |
| Chef d'équipe de récolte | principal | Supervise la récolte sur le terrain | §I.3, §I.4 |
| Responsable du pressoir | principal | Réceptionne les olives | §I.4 |
| Responsable logistique | principal | Gère les ressources (ouvriers, tracteurs, bennes, matériel) | §I.4 |
| Administrateur | principal | Gère les comptes, le référentiel des variétés, consulte le journal | §I.4 |

Les acteurs secondaires (messagerie, météo, diagnostic IA, système du pressoir) ne sont pas dessinés dans la vue globale : ils apparaissent dans les diagrammes détaillés 01, 04, 08 et 10.

**Exception à la limite de 6 acteurs** : les sept acteurs du §I.4 et l'acteur abstrait sont nécessaires pour une vue de synthèse.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité | Détail |
|---|---|---|---|---|
| G11 | Consulter la carte publique | Visiteur | Moyenne | [02](02-vergers-et-carte-interactive.md) |
| G12 | Demander son inscription | Visiteur | Haute | [01](01-authentification-et-comptes.md) |
| G13 | S'authentifier | Utilisateur authentifié | Haute | [01](01-authentification-et-comptes.md) |
| G09 | Consulter les indicateurs de performance | Utilisateur authentifié | Moyenne | [09](09-tableau-de-bord-performances.md) |
| G15 | Gérer ses vergers | Agriculteur | Haute | [02](02-vergers-et-carte-interactive.md) |
| G16 | Déclarer une récolte | Agriculteur | Haute | [03](03-declaration-et-gestion-des-recoltes.md) |
| G17 | Suivre ses demandes de récolte | Agriculteur | Haute | [03](03-declaration-et-gestion-des-recoltes.md) |
| G18 | Signaler une alerte terrain | Agriculteur | Haute | [04](04-alertes-terrain.md) |
| G20 | Valider les demandes de récolte | Resp. collecte | Haute | [05](05-planification-des-tournees.md) |
| G05 | Planifier les tournées | Resp. collecte | Haute | [05](05-planification-des-tournees.md) |
| G24 | Affecter les ressources | (inclus dans G05) | Haute | [05](05-planification-des-tournees.md) |
| G19 | Traiter les alertes terrain | Resp. collecte | Haute | [04](04-alertes-terrain.md) |
| G07 | Superviser la récolte terrain | Chef d'équipe | Haute | [07](07-suivi-terrain-chef-equipe.md) |
| G21 | Signaler un incident terrain | (extension de G07 et G08) | Moyenne | [04](04-alertes-terrain.md) |
| G08 | Réceptionner les olives au pressoir | Resp. pressoir | Haute | [08](08-reception-au-pressoir.md) |
| G06 | Gérer les ressources | Resp. logistique | Haute | [06](06-gestion-des-ressources.md) |
| G01 | Gérer les comptes utilisateurs | Administrateur | Haute | [01](01-authentification-et-comptes.md) |
| G22 | Gérer les variétés d'olives | Administrateur | Basse | [02](02-vergers-et-carte-interactive.md) |
| G23 | Consulter le journal d'activité | Administrateur | Moyenne | [10](10-import-donnees-et-supervision.md) |

## 4. Relations et justification

- **Généralisation d'acteurs** : les six profils héritent de *Utilisateur authentifié*. Ils héritent ainsi de G13 et G09, ce qui évite six associations identiques. Le Visiteur n'en hérite pas : il n'est pas authentifié.
- **`<<include>>` G05 → G24** : toute tournée créée affecte obligatoirement un chef d'équipe et un pressoir (`TourCreateRequest` : `teamLeaderId` et `pressoirId` en `@NotNull`) ; l'affectation est donc toujours exécutée.
- **`<<extend>>` G21 → G07** : point d'extension « problème rencontré pendant la tournée » (`POST /api/tours/{id}/incidents`).
- **`<<extend>>` G21 → G08** : point d'extension « anomalie à la livraison » (`POST /api/incidents`, rôle MILL_MANAGER).
- **Pas d'`<<include>>` vers « S'authentifier »** : l'authentification est une **précondition** (RG-T1). L'inclure dans chaque cas serait une décomposition fonctionnelle, que UML déconseille.
- Diagramme sans croisement de traits.

## 5. Descriptions textuelles détaillées

Les descriptions complètes figurent dans les diagrammes détaillés. Cycle métier principal (§I.3) :

1. L'agriculteur déclare une récolte (G16) ou signale une alerte (G18).
2. Le responsable de collecte valide la demande (G20), puis planifie la tournée en affectant les ressources (G05, G24).
3. L'agriculteur suit l'état de sa demande (G17).
4. Le chef d'équipe exécute la tournée (G07) et signale un incident si besoin (G21).
5. Le responsable du pressoir réceptionne les olives (G08).
6. Chaque profil consulte les indicateurs de son périmètre (G09).

**Règles transverses :**

- **RG-T1** : tout cas, hors ceux du Visiteur, a pour précondition un jeton JWT valide avec le rôle requis.
- **RG-T2** : un agriculteur ne voit que ses propres données.
- **RG-T3** : une consultation de carte ou une recherche répond en moins de 10 s.
- **RG-T4** : les interfaces sont utilisables sur téléphone.
- **RG-T5** : chaque changement d'état important produit une notification en temps réel. C'est un comportement interne, non représenté comme cas d'utilisation.
- **RG-T6** : le périmètre de G09 dépend du rôle (`/api/stats/me`) ; l'administrateur dispose en plus de la vue globale (`/api/admin/stats`).

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST | Contrôleur | Tables Cassandra / cache |
|---|---|---|---|
| G11 | `GET /api/public/orchards`, `/api/public/stats` | `PublicController` | `orchards`, `receipts_by_mill_day` ; Redis `publicOrchards`, `publicStats` |
| G12 | `POST /api/auth/registration-requests` | `AuthController` | `registration_requests` |
| G13 | `POST /api/auth/login` | `AuthController` | `users_by_email`, `users` |
| G09 | `GET /api/stats/me`, `GET /api/admin/stats` | `UserStatsController`, `AdminStatsController` | `tours_all`, `tours_by_team_leader`, `receipts_by_mill_day` ; Redis `adminStats` |
| G15 | `/api/orchards/**` | `OrchardController` | `orchards` |
| G16 | `POST /api/harvest-requests` | `HarvestRequestController` | `harvest_requests`, `harvest_requests_queue`, `harvest_request_lookup` |
| G17 | `GET /api/harvest-requests/my`, `PUT`, `PATCH …/cancel` | `HarvestRequestController` | `harvest_requests` |
| G18 | `/api/diagnoses/**`, `/api/weather/**` | `DiagnosisController`, `WeatherController` | `diagnoses`, `weather_alerts` |
| G20 | `PATCH /api/harvest-requests/{id}/approve`, `…/reject` | `HarvestRequestController` | `harvest_requests_queue` |
| G05, G24 | `POST /api/tours`, `GET /api/tours/planning-context` | `TourController` | `tours`, `tours_all`, `tours_by_team_leader`, `resources` |
| G19 | `GET`, `PATCH /api/incidents/**` | `IncidentController` | `incidents` |
| G07 | `/api/tours/my`, `…/start`, `…/stops/…`, `…/complete` | `TourController` | `tours_by_team_leader`, `tours_all` |
| G21 | `POST /api/tours/{id}/incidents`, `POST /api/incidents` | `TourController`, `IncidentController` | `incidents` |
| G08 | `/api/receipts/**`, `/api/mills/**` | `ReceiptController`, `MillController` | `receipts_by_tour`, `receipts_by_mill_day`, `mills` |
| G06 | `/api/workers`, `/api/tractors`, `/api/bennes`, `/api/equipment` | `WorkerController`, `TractorController`, `BenneController`, `EquipmentController` | `resources` |
| G01 | `/api/users/**` | `UserController` | `users`, `users_by_email`, `invitation_tokens`, `registration_requests` |
| G22 | `/api/olive-varieties/**` | `OliveVarietyController` | `olive_varieties` ; Redis `oliveVarieties` |
| G23 | `GET /api/admin/activity-log` | `AdminActivityLogController` | `business_events_by_day` |

## 7. Hypothèses et propositions

- **Corrections par rapport à la version précédente :**
  - le lien Visiteur → « Gérer les comptes utilisateurs » est remplacé par G12 « Demander son inscription » ;
  - le Visiteur n'est relié à aucun cas privé ;
  - G10 « Administrer la plateforme » est retiré : trop vague et redondant avec G01, il est remplacé par G22 et G23 ;
  - G03 est scindé en G16 et G17 ;
  - G04 est scindé en G18 (signaler) et G19 (traiter) ;
  - G02 devient G15 « Gérer ses vergers » (périmètre de l'agriculteur) ;
  - G09 est rattaché à l'acteur abstrait au lieu de trois associations.
- **Identifiants retirés, jamais réutilisés** : G02, G03, G04, G10.
- **Écart avec la règle « vue globale sans include/extend ni généralisation »** : elle est volontairement levée ici, à la demande de correction UML. Les relations sont limitées à trois et toutes sont justifiées au § 4.
- **Rendu** : `python tools/render_uc_global.py` produit `00-diagramme-global.png` et `00-diagramme-global.svg` au même style que les autres diagrammes. La mise en page est fixée à la main, car `tools/render_uc_ea.py` dessine les généralisations multiples comme une chaîne verticale entre acteurs. Les 6 généralisations sont tracées en arbre vers une seule flèche triangulaire. Contrôle automatique : 0 croisement, 0 trait traversant une ellipse ou un acteur.
- **Supervision technique** (sharding, Prometheus, sauvegardes) et **paramétrage** : non montrés ici, voir le diagramme 10.
