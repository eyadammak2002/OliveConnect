![Figure 12 : Diagramme de cas d'utilisation « Import des données et supervision »](10-import-donnees-et-supervision.png)

Figure 12 : Diagramme de cas d'utilisation « Import des données et supervision »

# 10 — Import des données externes et supervision de la plateforme

## 1. Objectif du diagramme

Ce diagramme couvre les **fonctions d'exploitation** confiées à l'administrateur :

- import périodique des référentiels et des données dynamiques (JSON/CSV), avec contrôle de conformité ;
- paramétrage du système ;
- supervision du serveur (disponibilité, consommation de ressources, logs, cache) ;
- journal d'activité ;
- sauvegarde régulière des données.

Sources dans le cahier des charges :

- §III.2 « Mise à jour des données » : deux sources complémentaires, les **référentiels** (vergers, parcelles, variétés d'olives, ressources, pressoirs) et les **données dynamiques** (météo, niveaux de maturité, capacité des pressoirs) ; sources simulées (fichiers ou services JSON/CSV), « chargées automatiquement et périodiquement dans la base, après contrôle de conformité » ;
- §I.4 : Administrateur « paramètre le système, supervise l'import des données externes et la supervision du serveur » ;
- §V : « sauvegarde régulière des données » et « système de supervision pour suivre les performances du serveur : taux de disponibilité, consommation de ressources, gestion des logs, cache ».

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Administrateur | principal | Supervise et lance les imports, consulte les rapports, paramètre, supervise le serveur, consulte le journal, sauvegarde | §I.4 « paramètre le système, supervise l'import des données externes et la supervision du serveur » ; §V |
| Service météo / capteurs | secondaire (système externe simulé) | Source des données dynamiques météo et maturité | §I.4, §III.2 |
| Système du pressoir | secondaire (système externe simulé) | Source de la capacité des pressoirs | §I.4, §III.2 |

**Déclenchements périodiques.** Le §III.2 exige un chargement « automatique et périodique ». Ce déclenchement est un **comportement interne** du système (tâches planifiées `@Scheduled` de Spring), et non un acteur : le cahier des charges ne cite aucun acteur « horloge ». Chaque cas concerné décrit, dans son scénario, le déclenchement automatique **et** le lancement manuel par l'administrateur.

**Supervision.** Les métriques sont exposées par l'application (`/actuator/prometheus`) et lues par l'outillage d'exploitation. Cet outillage est un détail de déploiement (§V) ; seul l'administrateur, qui consulte la supervision, est un acteur.

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC91 | Importer les données dynamiques | Administrateur ; Service météo / capteurs, Système du pressoir | Haute |
| UC92 | Contrôler la conformité des données | (inclus dans UC90 et UC91) | Haute |
| UC90 | Importer les référentiels | Administrateur | Haute |
| UC93 | Consulter le rapport d'import | Administrateur | Moyenne |
| UC94 | Paramétrer le système | Administrateur | Moyenne |
| UC95 | Superviser le serveur | Administrateur | Haute |
| UC96 | Consulter le journal d'activité | Administrateur | Moyenne |
| UC97 | Sauvegarder les données | Administrateur | Haute |

## 4. Relations et justification

- **`UC90 <<include>> UC92` et `UC91 <<include>> UC92`**. Le §III.2 impose que les données soient chargées « **après** contrôle de conformité » : le contrôle est **obligatoire** à chaque import. Il est factorisé dans un cas unique, car les règles de validation (format, types, bornes, références, doublons) sont communes aux deux sources.
- **UC90 et UC91 sont deux cas distincts**. Le cahier des charges présente deux **sources complémentaires**, aux fréquences différentes (référentiels rarement modifiés, données dynamiques fréquentes), avec des acteurs secondaires et des tables cibles différents.
- **UC93 sans relation avec UC90**. Le rapport se consulte **après coup**, de façon asynchrone ; il ne s'insère pas dans le déroulement d'un import souvent automatique.
- **Acteurs secondaires reliés à UC91** : c'est OliveConnect qui **interroge** les sources (appel de service ou lecture de fichier).
- **Un croisement** subsiste entre le trait vers le Service météo et l'include de UC90.

## 5. Descriptions textuelles détaillées

### UC90 — Importer les référentiels

- **Acteur principal** : Administrateur (déclenchement manuel) ; déclenchement automatique périodique par le système
- **Objectif** : alimenter et mettre à jour les données de référence à partir de fichiers JSON/CSV simulés.
- **Préconditions** : fichiers déposés dans le répertoire d'import (ou URL de la source configurée) ; la périodicité est paramétrée (UC94).
- **Postconditions** :
  - les lignes conformes sont insérées ou mises à jour (*upsert* sur l'identifiant métier) dans les tables cibles ;
  - les lignes non conformes sont rejetées et tracées ;
  - un rapport d'import est enregistré ;
  - les caches concernés sont invalidés.
- **Scénario nominal** :
  1. La tâche planifiée déclenche l'import (par exemple une fois par jour, la nuit).
  2. Le système lit chaque fichier source : vergers, parcelles, variétés, ressources, pressoirs.
  3. Le système contrôle la conformité de chaque ligne (UC92).
  4. Le système écrit les lignes conformes, en respectant les **projections** (par exemple un pressoir dans `mills` et dans `resources`, avec le même UUID).
  5. Le système enregistre le rapport (nombres lus, importés, rejetés ; durée) et invalide les caches Redis (`publicOrchards`, `oliveVarieties`, `publicStats`).
  6. En cas de rejet, le système notifie l'administrateur.
- **Scénarios alternatifs** :
  - 1a. L'administrateur lance l'import manuellement depuis l'écran d'administration.
  - 2a. Aucun fichier nouveau depuis le dernier import (même empreinte) : import ignoré et consigné « rien à faire ».
- **Scénarios d'exception** :
  - 2b. Fichier illisible (encodage, JSON mal formé, en-têtes CSV inattendus) : fichier entier rejeté, rapport « échec », administrateur notifié.
  - 4a. Base indisponible : l'import est interrompu ; il reprendra au prochain déclenchement. L'import est idempotent grâce à l'*upsert*.
- **Règles de gestion** :
  - RG98 : import **idempotent** : réimporter le même fichier ne crée pas de doublon.
  - RG99 : une ligne rejetée ne bloque pas les autres. Seule une erreur de structure rejette le fichier entier.
  - RG100 : une ligne référençant une entité inconnue (par exemple un verger dont l'agriculteur n'existe pas) est rejetée.
  - RG101 : les données saisies manuellement dans l'application ne sont pas écrasées par l'import. Les champs importés et saisis sont distingués (champ `source`).

### UC91 — Importer les données dynamiques

- **Acteur principal** : Administrateur (supervision, lancement manuel) ; déclenchement automatique périodique par le système
- **Acteurs secondaires** : Service météo / capteurs, Système du pressoir
- **Objectif** : tenir à jour la météo, la maturité des vergers et la capacité des pressoirs.
- **Préconditions** : sources configurées.
- **Postconditions** :
  - relevés météo, alertes et recommandations enregistrés ;
  - `orchards.maturity_status` mis à jour ;
  - `mills.available_capacity_kg` mis à jour.
- **Scénario nominal** :
  1. La tâche planifiée déclenche l'import (météo toutes les 30 min par défaut), ou l'administrateur force un rafraîchissement.
  2. Le système interroge le service météo pour chaque verger géolocalisé et lit les relevés des capteurs de maturité.
  3. Le système lit la capacité de traitement publiée par chaque système de pressoir.
  4. Le système contrôle la conformité (UC92).
  5. Le système enregistre les relevés (séries temporelles), génère les **alertes météo** (pluie, gel, vent, chaleur…) et met à jour la maturité et la capacité.
  6. Si une maturité passe à `URGENT` ou si une alerte importante est générée, le système notifie l'agriculteur et le responsable de collecte.
- **Scénarios d'exception** :
  - 2a. Source indisponible ou délai dépassé : les dernières valeurs sont conservées avec leur horodatage, l'échec est consigné et une nouvelle tentative a lieu au cycle suivant.
  - 4a. Valeur hors bornes (par exemple une capacité négative, ou une capacité supérieure à la capacité journalière) : valeur rejetée ou bornée (RG87).
- **Règles de gestion** :
  - RG102 : les relevés sont des **séries temporelles** partitionnées par verger et triées par date. C'est le cas d'usage typique de Cassandra (écritures massives, lecture des derniers relevés).
  - RG103 : la donnée la plus récente fait foi. En cas de conflit entre la maturité signalée par l'agriculteur et celle d'un capteur, la source est conservée (RG37).

### UC92 — Contrôler la conformité des données

- **Acteur principal** : (inclus dans UC90 et UC91)
- **Scénario nominal** :
  1. Le système vérifie le **format** : JSON valide, ou CSV avec les en-têtes attendus.
  2. Il vérifie, ligne par ligne :
     - la présence des champs obligatoires et les **types** (nombre, date ISO, UUID) ;
     - les **bornes** (latitude entre -90 et 90, superficie > 0, capacité ≥ 0, acidité entre 0 et 100) ;
     - les **énumérations** (statut, maturité, catégorie de ressource) ;
     - les **références** (agriculteur, variété et pressoir existants) ;
     - les **doublons** dans le fichier.
  3. Il classe chaque ligne comme conforme ou rejetée, avec un motif.
- **Règles de gestion** :
  - RG104 : les mêmes règles de validation que l'API sont appliquées (Bean Validation) : une donnée importée respecte les mêmes contraintes qu'une donnée saisie.

### UC95 — Superviser le serveur

- **Acteur principal** : Administrateur
- **Objectif** : suivre la disponibilité et les performances de la plateforme en production (§V).
- **Préconditions** : application déployée ; métriques exposées.
- **Scénario nominal** :
  1. L'outillage de supervision collecte périodiquement les métriques de l'API : requêtes HTTP (latences, histogrammes), JVM, pool Cassandra, métriques métier (`OliveConnectBusinessMetrics`), requêtes en cours.
  2. L'administrateur consulte le tableau de supervision : taux de disponibilité (sonde `/actuator/health`), CPU et mémoire, temps de réponse, erreurs.
  3. Il consulte l'état du cluster de données (répartition des données et nœuds, rafraîchi toutes les 5 min) et l'état du cache Redis.
  4. Il consulte les logs applicatifs pour diagnostiquer un incident.
- **Scénarios alternatifs** :
  - 2a. Un seuil est dépassé (par exemple temps de réponse de la carte > 10 s) : l'outillage de supervision déclenche une alerte (**proposition** : règles d'alerte Prometheus).
- **Scénarios d'exception** :
  - 2b. L'API ne répond plus : la sonde de santé échoue et l'indisponibilité est comptabilisée.
- **Règles de gestion** :
  - RG105 : `/actuator/health` est public (sonde) ; `/actuator/prometheus` est réservé au rôle technique `METRICS`.
  - RG106 : Redis est un cache **optionnel**. Son indisponibilité n'affecte pas la santé de l'application (`management.health.redis.enabled=false`), qui revient alors à la base.

### UC97 — Sauvegarder les données

- **Acteur principal** : Administrateur (lancement manuel) ; déclenchement automatique périodique par le système
- **Préconditions** : stockage de sauvegarde disponible.
- **Postconditions** : instantané daté de la base (et des fichiers déposés : justificatifs, images de diagnostic) ; ancienne sauvegarde purgée selon la politique de rétention.
- **Scénario nominal** :
  1. La tâche planifiée déclenche la sauvegarde (par exemple chaque nuit), ou l'administrateur la lance.
  2. Le système réalise un instantané de l'espace de clés Cassandra et archive les répertoires de fichiers.
  3. Le système consigne le résultat dans le journal d'activité.
- **Scénarios d'exception** :
  - 2a. Échec : l'administrateur est notifié.
- **Règles de gestion** :
  - RG107 : rétention de 7 sauvegardes quotidiennes et de 4 hebdomadaires (**proposition**).
  - RG108 : une restauration est testée au moins une fois avant la mise en production (**proposition**).

### UC94 — Paramétrer le système

- **Acteur principal** : Administrateur
- **Objectif** : ajuster le comportement sans redéployer : périodicités d'import, seuil de risque de pluie, intervalle de détection des retards, dates de saison, seuil de saturation des pressoirs, seuil de confiance du diagnostic IA.
- **Scénario nominal** :
  1. L'administrateur ouvre les paramètres.
  2. Il modifie une valeur.
  3. Le système valide la valeur et l'applique.
- **Règles de gestion** :
  - RG109 : chaque modification de paramètre est journalisée (UC96).

### UC96 — Consulter le journal d'activité

- **Acteur principal** : Administrateur
- **Scénario nominal** :
  1. L'administrateur ouvre le journal d'activité.
  2. Le système affiche les actions des utilisateurs (création de compte, changement de rôle, imports, décisions), filtrables par période, type ou utilisateur.

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC90 | **À créer** : `POST /api/admin/imports/referentials` (manuel) + tâche `@Scheduled`. Existant partiel : `OliveVarietyCatalogInitializer`, `PressoirCatalogInitializer` (chargement au démarrage) | `ImportController` (à créer) | `ReferentialImportService` (à créer) | `orchards`, `olive_varieties`, `resources`, `mills` ; **à créer** : `import_jobs` (partition `import_day`) |
| UC91 | Existant : `WeatherServiceImpl` `@Scheduled` (toutes les 30 min, Open-Meteo) ; `POST /api/weather/refresh/{orchardId}`. **À créer** : import maturité et capacité | `WeatherController` ; `ImportController` (à créer) | `WeatherServiceImpl` ; `DynamicDataImportService` (à créer) | `weather_data`, `weather_alerts`, `agricultural_recommendations`, `orchards.maturity_status`, `mills.available_capacity_kg` |
| UC92 | interne | — | `ImportValidator` (à créer, réutilise Bean Validation) | `import_rejects_by_job` (à créer) |
| UC93 | **À créer** : `GET /api/admin/imports`, `GET /api/admin/imports/{id}/rejects` | `ImportController` (à créer) | `ImportService` (à créer) | `import_jobs`, `import_rejects_by_job` |
| UC94 | Actuel : `application.properties` (`app.weather.refresh-interval`, `app.tours.rain-risk-threshold`, `app.season.*`, `app.stats.*`, `app.diagnosis.confidence-threshold`). **À créer** : `GET /api/admin/settings`, `PUT /api/admin/settings` | `SettingsController` (à créer) | `SettingsService` (à créer) | `app_settings` (à créer) |
| UC95 | `GET /actuator/health`, `GET /actuator/prometheus` ; `GET /api/admin/sharding` | Spring Boot Actuator, `ShardingController` | `ShardingInfoService` (`@Scheduled` toutes les 5 min), `OliveConnectBusinessMetrics`, `InFlightHttpRequestsFilter` | métadonnées du cluster Cassandra |
| UC96 | `GET /api/admin/activity-log` | `AdminActivityLogController` | `ActivityLogService` | `business_events_by_day`, `business_events_by_entity` |
| UC97 | hors API : script de sauvegarde (`nodetool snapshot` ou export de la base gérée) + archivage de `./.data/` ; planification système (cron) | — | — | toutes |

## 7. Hypothèses et propositions

- **Écart principal** : l'import périodique **JSON/CSV des référentiels** avec contrôle de conformité (§III.2) n'est **pas encore implémenté**.
  - Seuls la météo (Open-Meteo, toutes les 30 min) et le chargement initial des variétés et des pressoirs existent.
  - Les cas UC90, UC92 et UC93 et leurs tables (`import_jobs`, `import_rejects_by_job`) sont la **conception cible** à réaliser.
- **Parcelles** : voir le diagramme 02, § 7 (pas d'entité dédiée aujourd'hui).
- **Saisie manuelle** : le §III.2 précise que « toutes les autres informations sont saisies manuellement à l'aide d'une petite application intranet ». Ces saisies sont les cas CRUD des diagrammes 02, 06 et 08 ; elles ne sont pas répétées ici.
- **Paramétrage via interface** (UC94) : aujourd'hui, le paramétrage se fait par la configuration (variables d'environnement). Un écran d'administration est une proposition.
- **Sauvegarde** (UC97) : relève du déploiement (§V). Elle est modélisée comme un cas d'utilisation, car le cahier des charges l'exige explicitement. Les règles RG107 et RG108 sont des propositions.
- **Outillage de supervision** (Prometheus, Grafana) : détail de déploiement, non représenté comme acteur.
- **Retirés par rapport à la version précédente** : les acteurs « Horloge / planificateur » et « Outil de supervision (Prometheus) », absents du cahier des charges. Le déclenchement périodique est décrit comme comportement interne (`@Scheduled`).
