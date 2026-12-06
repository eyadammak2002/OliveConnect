# 00 — Vue d'ensemble du projet OliveConnect

## 1. À quoi sert le projet ?

**OliveConnect** est une plateforme web pour une **coopérative oléicole de Sfax** (Tunisie). Elle organise toute la chaîne de la récolte des olives :

1. Un **agriculteur** demande son adhésion, puis enregistre ses **vergers** (parcelles d'oliviers).
2. Il **déclare une récolte** (planifiée ou urgente) pour un verger.
3. Le **responsable de collecte** valide la demande et **planifie une tournée** : un chef d'équipe, des tracteurs, des bennes, des ouvriers, du matériel et un pressoir de destination.
4. Le **chef d'équipe** démarre la tournée, saisit les quantités récoltées verger par verger et signale les incidents.
5. Le **responsable du pressoir** pèse la livraison et note la qualité des olives.
6. L'**administrateur** gère les comptes et consulte des statistiques et un journal d'activité.

S'y ajoutent une **carte interactive** des vergers, la **météo** par verger, un **diagnostic des maladies par IA** (photo d'une feuille) et des **notifications en temps réel**.

> Analogie : OliveConnect est la « tour de contrôle » de la coopérative. Chaque acteur a son écran, et la plateforme fait circuler l'information entre eux.

## 2. Les 6 rôles (acteurs)

Ils sont définis dans l'énumération `Role` ([Role.java](../../oliveconnectBE/src/main/java/oliveconnectBE/entities/enums/Role.java)) :

```java
public enum Role { ADMIN, FARMER, COLLECTION_MANAGER, TEAM_LEADER, LOGISTICS_MANAGER, MILL_MANAGER }
```

| Rôle | En français | Ce qu'il fait surtout |
|---|---|---|
| `ADMIN` | Administrateur | Comptes, adhésions, variétés d'olives, statistiques, journal |
| `FARMER` | Agriculteur | Vergers, demandes de récolte, météo, diagnostic IA |
| `COLLECTION_MANAGER` | Responsable de collecte | Valide les demandes, planifie les tournées, suit les incidents |
| `TEAM_LEADER` | Chef d'équipe | Exécute les tournées sur le terrain |
| `LOGISTICS_MANAGER` | Responsable logistique | Gère les ressources : tracteurs, bennes, ouvriers, matériel |
| `MILL_MANAGER` | Responsable du pressoir | Réceptionne les livraisons et annonce la capacité restante |

## 3. Structure du dépôt

| Dossier | Contenu |
|---|---|
| `oliveconnectBE/` | **Backend** : API REST en Java / Spring Boot |
| `oliveconnectFE/` | **Frontend** : application Angular (ce que voit l'utilisateur) |
| `oliveconnect-ai/` | Petit service **Python FastAPI** qui analyse les photos (diagnostic IA) |
| `docker/`, `ci/`, `Jenkinsfile`, `security/`, `.github/` | Déploiement, intégration continue, contrôles de sécurité (DevSecOps) |
| `docs/` | Cahier des charges, diagrammes UML, documentation DevSecOps et cette explication |

## 4. Technologies et versions (lues dans le code)

| Couche | Technologie | Version | Où c'est écrit |
|---|---|---|---|
| Langage backend | Java | **21** | `pom.xml` → `<java.version>21</java.version>` |
| Framework backend | Spring Boot | **4.2.0** | `pom.xml` → `spring-boot-starter-parent` |
| Spécification d'entreprise | Jakarta EE (imports `jakarta.servlet`, `jakarta.validation`, `jakarta.mail`, `jakarta.annotation`) | celle que Spring Boot 4 embarque | imports Java |
| Base de données | **Apache Cassandra** (NoSQL), hébergée sur **DataStax Astra DB** | driver 4.19.x | `spring-boot-starter-data-cassandra`, `AstraConfig.java` |
| Cache | Redis | optionnel | `spring-boot-starter-data-redis`, `CacheConfig.java` |
| Sécurité | Spring Security + JWT (bibliothèque jjwt) | jjwt **0.12.6** | `pom.xml` |
| Temps réel | WebSocket + STOMP + SockJS | — | `WebSocketConfig.java` |
| Frontend | Angular | **19** | `package.json` → `@angular/core ^19.0.0` |
| Langage frontend | TypeScript | **5.6** | `package.json` |
| Carte | Leaflet | 1.9 | `package.json` |
| Service IA | Python + FastAPI + modèle Roboflow | — | `oliveconnect-ai/app.py` |
| Monitoring | Actuator + Micrometer + Prometheus | — | `pom.xml`, `application.properties` |

> ⚠️ **Point important pour un cours JEE** : le projet **n'utilise pas de base relationnelle (SQL)** ni **JPA/Hibernate**. Il utilise **Cassandra**, une base NoSQL, via **Spring Data Cassandra**. Les classes « entités » portent donc `@Table` et `@PrimaryKey` (de Spring Data Cassandra) et **pas** `@Entity` et `@Id` (de JPA). Le fichier [03-base-de-donnees.md](03-base-de-donnees.md) compare les deux approches.

## 5. Architecture globale

```mermaid
flowchart LR
    U(["👤 Utilisateur"]) --> B["Navigateur web"]
    B --> A["Application Angular 19<br/>(oliveconnectFE)"]
    A -- "HTTP + JSON<br/>en-tête Authorization: Bearer JWT" --> API["API REST /api/**<br/>Spring Boot 4.2 (oliveconnectBE)"]
    A <-. "WebSocket STOMP /ws<br/>notifications temps réel" .-> API
    API --> SEC["Spring Security<br/>+ filtre JWT"]
    SEC --> C["Controllers"] --> S["Services"] --> R["Repositories<br/>Spring Data Cassandra"]
    R --> DB[("Cassandra<br/>Astra DB")]
    S -. "cache facultatif" .-> RD[("Redis")]
    S -- "HTTP" --> AI["Service IA Python<br/>FastAPI (oliveconnect-ai)"]
    S -- "HTTP" --> MET["API météo<br/>Open-Meteo"]
    S -- "SMTP" --> MAIL["Serveur e-mail<br/>(invitations)"]
```

**Comment lire ce schéma :** on suit les flèches de gauche à droite. L'utilisateur agit dans le navigateur ; Angular envoie des requêtes HTTP au backend Spring Boot ; chaque requête traverse d'abord la sécurité, puis descend les couches Controller → Service → Repository jusqu'à Cassandra. Les flèches en pointillés sont facultatives ou bidirectionnelles (le WebSocket pousse les notifications du serveur vers le navigateur).

## 6. Le chemin d'une requête en une phrase

> L'utilisateur clique → un **composant Angular** appelle un **service Angular** → le service fait un appel **HTTP** (ex. `POST /api/harvest-requests`) → le **filtre JWT** vérifie qui appelle → le **Controller** reçoit le JSON et le valide → le **Service** applique les règles métier → le **Repository** lit/écrit dans **Cassandra** → la réponse JSON revient → Angular met à jour l'écran.

Le fichier [05c-module-demandes-recolte.md](05c-module-demandes-recolte.md) suit ce chemin en détail avec un vrai exemple.

## 7. Chiffres clés du code

| Élément | Nombre |
|---|---|
| Fichiers Java (backend, hors tests) | ≈ 300 (≈ 21 000 lignes) |
| Controllers REST | 27 |
| Tables Cassandra (classes `@Table`) | 25 |
| Fichiers de test backend | 20 |
| Composants Angular (`@Component`) | 61 |
| Services Angular (`@Injectable`) | 28 |
