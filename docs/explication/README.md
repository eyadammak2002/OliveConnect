# Comprendre OliveConnect : documentation pédagogique

Cette documentation explique **tout le projet OliveConnect** (backend Spring Boot + frontend Angular) pour un étudiant qui débute, à partir du **vrai code** du dépôt. Elle couvre **tous les modules** fonctionnels, avec un accent sur les notions d'un **cours JEE**.

> Tous les schémas sont en **Mermaid** : ils s'affichent directement sur GitHub et dans VS Code (avec une extension d'aperçu Markdown compatible Mermaid, par exemple « Markdown Preview Mermaid Support »).

## Table des matières et ordre de lecture conseillé

| Ordre | Fichier | Contenu | Durée indicative |
|---|---|---|---|
| 1 | [00-vue-ensemble.md](00-vue-ensemble.md) | À quoi sert le projet, rôles, technologies et versions, architecture globale | 10 min |
| 2 | [01-concepts-jee-spring.md](01-concepts-jee-spring.md) | Jakarta EE (servlet, conteneur, spécification), Spring (IoC, DI, beans), couches, DTO, REST | 30 min |
| 3 | [02-backend-architecture.md](02-backend-architecture.md) | Packages, diagrammes de classes, **tableau de toutes les annotations**, **tableau des dépendances Maven** | 30 min |
| 4 | [03-base-de-donnees.md](03-base-de-donnees.md) | Cassandra (NoSQL), les 25 tables, diagrammes ER, comparaison avec JPA/Hibernate | 30 min |
| 5 | [04-frontend-angular.md](04-frontend-angular.md) | Concepts Angular, décorateurs, bibliothèques npm, schémas des composants et routes | 30 min |
| 6 | [05-modules.md](05-modules.md) | Carte des modules et parcours métier complet | 5 min |
| 7 ⭐ | [05c-module-demandes-recolte.md](05c-module-demandes-recolte.md) | **Le module de référence** : CRUD complet suivi de bout en bout | 40 min |
| 8 | [05e-module-ressources.md](05e-module-ressources.md) | Le CRUD le plus simple (idéal pour réviser) | 20 min |
| 9 | [05a-module-authentification-comptes.md](05a-module-authentification-comptes.md) | Connexion JWT, adhésion, invitation, comptes | 25 min |
| 10 | [05b-module-vergers-carte-varietes.md](05b-module-vergers-carte-varietes.md) | Vergers, carte, variétés, page publique | 20 min |
| 11 | [05d-module-tournees.md](05d-module-tournees.md) | Planification et exécution des tournées | 30 min |
| 12 | [05f-module-pressoir-receptions.md](05f-module-pressoir-receptions.md) | Pressoirs et réceptions | 20 min |
| 13 | [05g-module-terrain-diagnostic-meteo-incidents.md](05g-module-terrain-diagnostic-meteo-incidents.md) | Diagnostic IA, météo, incidents | 20 min |
| 14 | [05h-module-notifications-evenements.md](05h-module-notifications-evenements.md) | Notifications temps réel (WebSocket) et événements métier | 25 min |
| 15 | [05i-module-statistiques-supervision.md](05i-module-statistiques-supervision.md) | Tableaux de bord, statistiques, journal | 15 min |
| 16 | [06-securite-et-config.md](06-securite-et-config.md) | Spring Security, JWT, CORS, erreurs, validation, **comment lancer le projet** | 30 min |
| — | [07-glossaire.md](07-glossaire.md) | Glossaire alphabétique (à garder ouvert pendant la lecture) | — |

**Parcours express (révision d'examen JEE)** : 00 → 01 → 02 (section 3) → 03 (sections 2 et 4.3) → 05c → 06.

## Ce qu'il faut retenir en 6 points

1. **Architecture en couches classique** côté backend : `Controller` → `Service` (interface + `Impl`) → `Repository` (dossier `dao`) → `Entity`, avec des **DTO** (`record` Java) et quelques **mappers** écrits à la main.
2. **Injection de dépendances uniquement par constructeur** : aucun `@Autowired` dans le projet.
3. **Base NoSQL Cassandra** (Astra DB) avec **Spring Data Cassandra**, et **pas JPA/Hibernate** : pas de `@Entity`, pas de `@OneToMany`, pas de `@Transactional`. Le modèle est **orienté requêtes** (une table par question, données copiées dans plusieurs tables).
4. **Sécurité sans état** : JWT signé (24 h) envoyé dans l'en-tête `Authorization`, vérifié par un filtre ; règles par URL dans `SecurityConfig` **et** `@PreAuthorize` sur certaines méthodes ; mots de passe en BCrypt.
5. **Frontend Angular 19 moderne** : 100 % composants **standalone**, **signals**, `input()`/`output()`, nouvelle syntaxe `@if`/`@for`, intercepteur et guard fonctionnels, chargement paresseux des pages.
6. **Temps réel** : les changements métier sont détectés automatiquement (`BusinessEventTracker`) et poussés aux bons utilisateurs par **WebSocket/STOMP**, uniquement si l'action a réussi.

## Code confus, mal organisé ou inutilisé (constats)

Ces remarques sont des **observations** issues de la lecture du code, classées de la plus importante à la moins importante. Elles ne sont pas corrigées dans le code (la mission était d'expliquer, pas de modifier).

### Sécurité / données sensibles

| Constat | Où | Pourquoi c'est un problème |
|---|---|---|
| Le **bundle de connexion Astra** (zip contenant des certificats) est **versionné dans Git** | `oliveconnectBE/src/main/resources/secure-connect-connectolive.zip` | Toute personne ayant accès au dépôt a ce fichier ; seul le jeton protège encore la base. À vérifier avec l'équipe et à sortir du dépôt si possible. |
| Une **adresse Gmail personnelle** est la valeur par défaut de l'expéditeur | `application.properties` : `spring.mail.username=${MAIL_USERNAME:eyaboussarsar3@...}` | Donnée personnelle dans le code ; une valeur par défaut neutre serait préférable. |
| Les **règles d'accès sont réparties en deux endroits** | `SecurityConfig` (URL) + `@PreAuthorize` via `ResourcesMethodSecurityConfig` | Le commentaire de `ResourcesMethodSecurityConfig` indique qu'il a été créé « sans modifier SecurityConfig (fichier d'Eya Boussarsar) ». Pour savoir qui peut appeler un endpoint, il faut lire les deux. |

### Code mort ou inutilisé

| Constat | Où |
|---|---|
| **Copie inutile de la classe principale** en dehors de `src/`, identique à l'originale et jamais compilée | `oliveconnectBE/oliveconnectBE/OliveconnectBeApplication.java` |
| **Classe vide** (0 ligne) | `config/DemoDataSeeder.java` |
| **Propriété jamais lue** par le code Java | `app.seed.demo-data` dans `application.properties` |
| **Page importée mais route commentée** (code mort, mais incluse dans le build car importée) | `CooperativeWorkspacePage` dans `app.routes.ts` + dossier `pages/cooperative/` |
| **Endpoints en double** gardés pour compatibilité | `DELETE /api/harvest-requests/{id}` (= `PATCH .../cancel`, méthode `legacyCancel`) ; `/api/notifications/me/...` qui doublent `/api/notifications/...` |
| **Fichiers système macOS** versionnés | 5 fichiers `.DS_Store` |

### Organisation / lisibilité

| Constat | Où | Remarque |
|---|---|---|
| **Deux catalogues de pressoirs** synchronisés en permanence | `resources` (catégorie `PRESSOIR`) et `mills`, reliés par `PressoirLinkService` | Source de complexité : la planification utilise l'un, les réceptions l'autre. |
| **Classes très longues** (plus de 900 lignes) | `UserStatsServiceImpl` (985), `AdminStatsServiceImpl` (951), `BusinessEventTracker` (931), et `TourServiceImpl` (682) | Difficiles à lire et à tester ; pourraient être découpées. |
| **Style d'architecture irrégulier** | `WeatherController` injecte `WeatherServiceImpl` (la classe concrète) ; `TourController` injecte `TourCalendarServiceImpl` ; `NotificationService`, `IncidentService`, `ActivityLogService`, `PublicStatsService` n'ont pas d'interface | Ailleurs, le projet suit la règle « le controller dépend d'une interface ». |
| **Noms de classes complets écrits dans le code** au lieu d'un `import` | ex. `oliveconnectBE.events.AccountEventTracker` dans `AuthServiceImpl`, `@org.springframework.web.bind.annotation.PutMapping` dans `AuthController`, `oliveconnectBE.dto.PressoirDtos` dans `MillController` | Rend le code plus difficile à lire. |
| **Commentaire et configuration contradictoires** | `application.properties` : `spring.cassandra.schema-action=none` ; `CassandraModelMigration` et `nosql-refactoring.cql` parlent de `create_if_not_exists` | On ne sait pas immédiatement qui crée les nouvelles tables. |
| **Lectures complètes pour trouver un seul élément** | `ReceiptServiceImpl.receiveTour` et `updateTourReceipt` appellent `tourService.findAll()` pour retrouver **une** tournée ; `IncidentService.update` lit tous les incidents ; `RegistrationRequestServiceImpl.findPending` fait `findAll()` puis filtre | Acceptable avec peu de données, mais coûteux quand elles grossissent (`tourRepository.findById` existe). |
| **Écritures multi-tables sans transaction** | `saveAndIndex`, `TourProjectionWriter`, réceptions (2 tables) | Inhérent à Cassandra ; bien centralisé, mais une panne entre deux écritures peut désynchroniser les tables. |
| **Styles Angular mélangés** | `BennesPage`/`BenneService` (propriétés simples + injection par constructeur) vs la plupart des pages (signals + `inject()`) | Fonctionne, mais deux façons de faire coexistent. |
| **Lombok utilisé de façon partielle** | `@Data` sur `Resource`, `Tour`, `Incident`… mais getters/setters écrits à la main dans `User`, `Orchard`, `HarvestRequest`… | Incohérence de style. |
| **Indentation irrégulière et commentaire nominatif** | `SecurityConfig` (ligne `.requestMatchers("/api/admin/**").denyAll()` non indentée, commentaire `//eyaboussarsar`) | Cosmétique. |
| **Nom de package racine non conventionnel** | `oliveconnectBE` au lieu de `com.oliveconnect...` (le `groupId` Maven est pourtant `com.oliveconnect`) | Convention Java non respectée ; sans conséquence fonctionnelle. |
