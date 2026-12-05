![Figure 11 : Diagramme de cas d'utilisation « Tableau de bord des performances »](09-tableau-de-bord-performances.png)

Figure 11 : Diagramme de cas d'utilisation « Tableau de bord des performances »

# 09 — Tableau de bord des performances

## 1. Objectif du diagramme

Ce diagramme modélise le **suivi et l'évaluation des performances** :

- indicateurs de rendement par verger ;
- délais de collecte ;
- taux de remplissage des bennes ;
- charge des pressoirs.

Ces indicateurs sont calculés par agrégation sur les données massives (tournées, pesées, relevés) et consultés par l'encadrement selon son périmètre.

Sources dans le cahier des charges :

- §I.2 « Absence de données de performance : aucun mécanisme centralisé ne mesure l'efficacité des tournées » ;
- §I.5 « Suivre et évaluer les performances : tableau de bord avec indicateurs clés (rendements, délais, taux de remplissage des bennes) » ;
- §II, fonctionnalité « Tableau de bord des performances » : « indicateurs de rendement par verger, délais de collecte et taux de remplissage des bennes, calculés par agrégation sur les données massives » (acteurs : Resp. collecte, Resp. pressoir, Administrateur) ;
- §III.1 Performance (< 10 s) et choix d'indexation et de modélisation NoSQL.

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Responsable de collecte | principal | Consulte les indicateurs des collectes (vergers, tournées, délais, remplissage) ; consulte le journal des événements | §II (acteur cité) |
| Responsable du pressoir | principal | Consulte les indicateurs de son pressoir (réceptions, remplissage, charge, qualité) | §II (acteur cité) |
| Administrateur | principal | Consulte le tableau de bord **global** (tous pressoirs, tous vergers) et le journal des événements | §II (acteur cité) |

L'agriculteur dispose de son propre tableau de bord (UC33, diagramme 03) ; le chef d'équipe et le responsable logistique ont des statistiques de périmètre via `/api/stats/me`. Ils ne sont pas dessinés ici, car le §II ne les cite pas pour cette fonctionnalité.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC87 | Consulter le journal des événements | Resp. collecte, Administrateur | Basse |
| UC80 | Consulter le tableau de bord | Resp. collecte, Resp. pressoir, Administrateur | Haute |
| UC83 | Consulter le rendement par verger | (inclus dans UC80) | Haute |
| UC84 | Consulter les délais de collecte | (inclus dans UC80) | Haute |
| UC85 | Consulter le taux de remplissage | (inclus dans UC80) | Haute |
| UC88 | Consulter la charge des pressoirs | Resp. pressoir, Administrateur | Moyenne |

## 4. Relations et justification

- **`UC80` inclut `UC83`, `UC84` et `UC85`**. Le cahier des charges nomme **explicitement** les trois indicateurs du tableau de bord (rendement par verger, délais de collecte, taux de remplissage des bennes) : ils sont **toujours** calculés et affichés. Chacun est isolé parce qu'il a sa propre règle de calcul (RG91 à RG93) et sa propre source de données.
- **Un seul cas UC80 pour les trois acteurs**. Le contenu est le même ; seul le **périmètre** change selon le rôle (RG110) : tous les vergers et tournées pour le responsable de collecte, son pressoir pour le responsable du pressoir, toute la coopérative pour l'administrateur.
- **UC88 associé directement** au responsable du pressoir (son pressoir) et à l'administrateur (comparaison de tous les pressoirs).
- **UC87 indépendant**. Le journal des événements est une vue chronologique (traçabilité), pas un indicateur agrégé.
- **Filtres** (période, pressoir, granularité) : étape du scénario de UC80, pas un cas séparé.
- **Deux croisements** subsistent : l'administrateur est relié aux trois cas de premier niveau, placés de part et d'autre des deux autres acteurs.

## 5. Descriptions textuelles détaillées

### UC80 — Consulter le tableau de bord des performances

- **Acteur principal** : Responsable de collecte, Responsable du pressoir, Administrateur
- **Objectif** : mesurer l'efficacité des collectes pour optimiser rendements et coûts (§I.2).
- **Préconditions** : acteur authentifié (RG-T1) avec un rôle d'encadrement.
- **Postconditions** : aucune (lecture seule).
- **Scénario nominal** :
  1. L'acteur ouvre le tableau de bord.
  2. Le système détermine le **périmètre** selon le rôle : tous les vergers et toutes les tournées pour le responsable de collecte, son pressoir pour le responsable du pressoir, toute la coopérative pour l'administrateur.
  3. Le système détermine la période par défaut (saison oléicole en cours, paramétrable : du 1er septembre au 31 janvier par défaut).
  4. Le système calcule et affiche :
     - les KPI (quantité récoltée, quantité reçue, nombre de collectes, vergers actifs), avec leur variation par rapport à la période précédente et une courbe de tendance ;
     - le rendement par verger (UC83) ;
     - les délais (UC84) ;
     - le taux de remplissage (UC85).
  5. L'acteur peut changer la période (`week`, `month`, `season`, `year`, `30d`, `custom`), le pressoir ou la granularité ; le système recalcule.
- **Scénarios alternatifs** :
  - 4a. Aucune donnée sur la période : chaque indicateur affiche « non renseigné » au lieu de 0, pour ne pas fausser l'interprétation.
- **Scénarios d'exception** :
  - 2a. Rôle non autorisé : 403.
  - 3a. Période personnalisée invalide (début postérieur à la fin, ou plage trop longue) : erreur de validation.
- **Règles de gestion** :
  - RG110 : le périmètre des données dépend du rôle ; l'administrateur voit en plus la comparaison des pressoirs (UC88).
  - RG94 : toute variation est calculée par rapport à la période précédente de même durée ; elle n'est pas affichée si la période précédente est vide.
  - RG95 : les agrégats sont calculés à partir des tables **dénormalisées par période** (`tours_all` lu par plage sur `scheduled_date`, `receipts_by_mill_day` lu par jour) : jamais de balayage complet.
- **Exigences non fonctionnelles** : réponse < 10 s (§III.1). Le résultat global est mis en cache Redis (`adminStats`) avec une clé contenant le jour et la langue.

### UC83 — Consulter le rendement par verger

- **Acteur principal** : via UC80
- **Scénario nominal** :
  1. Le système agrège, par verger, les quantités récoltées saisies sur les étapes de tournée de la période.
  2. Il classe les vergers par quantité récoltée et affiche :
     - la quantité estimée ;
     - le nombre de collectes réalisées ;
     - la contribution en % du total ;
     - la variation par rapport à la période précédente ;
     - la date de la dernière collecte.
- **Règles de gestion** :
  - RG91 : **rendement d'un verger** = quantité récoltée sur la période (t). Le **rendement surfacique** = quantité / superficie (t/ha) se calcule à partir de `orchards.area`.
  - RG96 : l'écart entre quantité estimée et quantité récoltée est affiché pour évaluer la qualité des déclarations.

### UC84 — Consulter les délais de collecte

- **Acteur principal** : via UC80
- **Scénario nominal** :
  1. Le système calcule, sur la période, la **durée moyenne des tournées** (du démarrage à la clôture) et le nombre de mesures.
  2. Il calcule le **délai moyen de prise en charge** (de la création de la demande à la collecte), en distinguant demandes urgentes et planifiées.
  3. Il signale les tournées en retard (RG74).
- **Règles de gestion** :
  - RG92 : délai de prise en charge = date de collecte effective − date de création de la demande. Durée de tournée = clôture − démarrage.

### UC85 — Consulter le taux de remplissage

- **Acteur principal** : via UC80
- **Scénario nominal** :
  1. Pour chaque tournée réceptionnée, le système calcule le rapport entre le poids reçu et la capacité des bennes affectées (RG82).
  2. Il affiche le taux par tournée et le taux moyen de la période.
- **Règles de gestion** :
  - RG93 : taux de remplissage = poids reçu au pressoir / capacité cumulée des bennes (plafonné à 150 %). Un taux faible signale des bennes sous-utilisées ; un taux supérieur à 100 % signale un tonnage sous-estimé à la planification.

### UC88 — Consulter la charge des pressoirs

- **Acteur principal** : Responsable du pressoir (son pressoir), Administrateur (tous)
- **Scénario nominal** :
  1. Le système affiche, par pressoir :
     - le nombre de collectes et de réceptions ;
     - les tonnes reçues et refusées ;
     - la capacité et le taux de charge ;
     - la capacité restante et sa date de mise à jour ;
     - l'acidité moyenne et la répartition des qualités.
  2. Pour l'administrateur, le système met en évidence le pressoir le plus chargé et le plus disponible.

### UC87 — Consulter le journal des événements

- **Acteur principal** : Responsable de collecte, Administrateur
- **Scénario nominal** :
  1. L'acteur ouvre le journal.
  2. Le système affiche les événements récents (demandes, tournées, réceptions, incidents), les plus récents en premier, avec un résumé par type.
  3. L'acteur peut afficher l'historique complet d'une entité, par exemple une tournée.
- **Règles de gestion** :
  - RG97 : deux tables de journal : **par jour**, pour le flux récent, et **par entité**, pour l'historique d'un objet. Chaque lecture touche une seule partition.

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra / cache |
|---|---|---|---|---|
| UC80 | `GET /api/stats/me?period=&from=&to=&granularity=&millId=` (périmètre selon le rôle) ; administrateur : `GET /api/admin/stats` | `UserStatsController` | `UserStatsService` (délègue à `AdminStatsService`) | `tours_all`, `receipts_by_mill_day`, `orchards`, `mills` |
| UC83 | section `orchards` (`OrchardRankDTO`) de `/api/admin/stats` ; `GET /api/harvest-monitoring` (`OrchardHarvestProgressDTO`, superficie) | `AdminStatsController`, `HarvestMonitoringController` | `AdminStatsService`, `HarvestMonitoringService` | `tours_all` (UDT `TourStop`), `orchards` |
| UC84 | `GET /api/collection-supervision` (`averageDurationMinutes`) ; délai de prise en charge : **à ajouter** | `CollectionSupervisionController` | `CollectionSupervisionService` | `tours_all`, `harvest_requests_queue` (`created_at`) |
| UC85 | `GET /api/mills/overview` (`benneFillRate` par tournée) ; moyenne : **à ajouter** dans `AdminStatsService` | `MillController` | `ReceiptService`, `MillService` | `receipts_by_tour`, `resources` (bennes) |
| UC88 | section `pressoirs` (`PressoirStatsDTO`) de `/api/admin/stats` ; `GET /api/mills/{id}/summary` | `AdminStatsController`, `MillController` | `AdminStatsService`, `MillService` | `receipts_by_mill_day`, `mills` |
| UC87 | `GET /api/business-events/recent`, `GET /api/business-events/entity/{id}`, `GET /api/business-events/summary` | `BusinessEventController` | `ActivityService` | `business_events_by_day` (partition `event_day`), `business_events_by_entity` (partition `timeline_id`) |

## 7. Hypothèses et propositions

- **Délai de prise en charge** (UC84, RG92) : seule la **durée des tournées** est calculée aujourd'hui. Le délai entre la demande et la collecte (indicateur le plus parlant pour les demandes urgentes) est une **proposition** à implémenter.
- **Taux de remplissage moyen** (UC85) : calculé par tournée, mais pas encore agrégé dans le tableau de bord global. À ajouter dans `AdminStatsService`.
- **Agrégation sur données massives** : avec Cassandra, les agrégations se font côté service sur des partitions bornées. Un pré-calcul périodique (table `kpi_by_day`, mise à jour à chaque réception) est une piste si le volume augmente.
- **Accès** : `/api/admin/stats` est réservé à `ADMIN` ; les autres rôles passent par `/api/stats/me`, qui réutilise `AdminStatsService` en restreignant le périmètre (RG110).
- **Retirés par rapport à la version précédente** : UC89 « Tableau de bord global » et sa généralisation vers UC80 (devenu la règle de périmètre RG110), UC82 « Filtrer » (devenu l'étape 5 de UC80). UC81 et UC86 restent non utilisés.
