![Figure 6 : Diagramme de cas d'utilisation « Alertes terrain »](04-alertes-terrain.png)

Figure 6 : Diagramme de cas d'utilisation « Alertes terrain »

# 04 — Module de gestion des alertes terrain

## 1. Objectif du diagramme

Ce diagramme modélise le **module de gestion des alertes terrain** :

- le signalement par l'agriculteur d'une maturité optimale ou d'un problème (pluie, ravageurs), avec géolocalisation ;
- le signalement d'incidents pendant une tournée ou à la réception au pressoir ;
- le suivi en temps réel des alertes et leur traitement par le responsable de collecte ;
- les alertes météo produites à partir du service météo.

Sources dans le cahier des charges :

- §I.2 « Gestion des alertes vergers : les signalements de maturité optimale ou de problèmes (pluie, ravageurs) sont traités de manière désorganisée » ;
- §I.4 : Agriculteur « signale la maturité ou un problème avec géolocalisation » ; Responsable de collecte « traite les alertes » ;
- §II, fonctionnalité « Module de gestion des alertes terrain » : « formulaire de signalement avec géolocalisation du verger ; suivi en temps réel avec notifications » (acteurs : Agriculteur, Responsable de collecte) ;
- §I.5 « Améliorer la réactivité aux alertes terrain » ;
- §III.1 : « signalement d'alerte en quelques saisies, avec géolocalisation automatique proposée ».

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Agriculteur | principal | Signale maturité et problèmes, suit ses alertes, consulte la météo de ses vergers | §I.4, §II |
| Responsable de collecte | principal | Suit toutes les alertes en temps réel et les traite (affectation, priorité, résolution). Le risque de pluie lui parvient par le contexte de planification (diagramme 05, UC48). | §I.4 « traite les alertes » |
| Chef d'équipe de récolte | principal | Signale un incident survenu pendant la tournée (panne, accès impossible, ravageurs constatés) | **Complément** : le chef d'équipe est sur le terrain (§I.3) et c'est lui qui constate les problèmes en cours de collecte. Implémenté (`POST /api/tours/{id}/incidents`). |
| Responsable du pressoir | principal | Signale un incident à la réception (benne non conforme, olives abîmées) et met à jour le statut de ses incidents | **Complément** implémenté (`POST /api/incidents`, droits restreints sur `PATCH`) |
| Service météo / capteurs | secondaire (système) | Fournit les prévisions à partir desquelles sont générées les alertes météo (pluie, gel, vent…) | §I.4 ; §III.2 « données dynamiques (météo, niveaux de maturité) » |
| Service de diagnostic IA | secondaire (système) | Analyse la photo jointe et détecte une maladie ou un ravageur | **Proposition** implémentée (`oliveconnect-ai`, `DiagnosisAiClient`) |

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC34 | Signaler la maturité d'un verger | Agriculteur | Haute |
| UC35 | Signaler un problème au verger | Agriculteur | Haute |
| UC36 | Géolocaliser le signalement | (inclus dans UC34 et UC35) | Haute |
| UC37 | Joindre une photo de diagnostic | (extension de UC35) ; Service de diagnostic IA | Moyenne |
| UC42 | Consulter la météo du verger | Agriculteur ; Service météo / capteurs | Moyenne |
| UC39 | Suivre les alertes | Agriculteur, Resp. collecte | Haute |
| UC40 | Traiter une alerte | Resp. collecte, Resp. pressoir (limité) | Haute |
| UC38 | Signaler un incident de tournée | Resp. pressoir, Chef d'équipe | Haute |

## 4. Relations et justification

- **`UC34 <<include>> UC36` et `UC35 <<include>> UC36` (Géolocaliser)**. Le cahier des charges impose un signalement « avec géolocalisation ». Sans position, le responsable ne peut ni situer l'alerte sur la carte ni l'intégrer à une tournée : c'est **toujours** exécuté. Factoriser la géolocalisation évite de la décrire deux fois. La position est proposée automatiquement (GPS du téléphone), avec repli sur la position enregistrée du verger.
- **`UC37 <<extend>> UC35` (Joindre une photo)**. Point d'extension « preuve visuelle » : la photo n'est jointe **que si** l'agriculteur le souhaite (un signalement « pluie annoncée » n'en a pas besoin). Le cas de base est complet sans elle, d'où l'*extend*.
- **UC39 et UC40 sont deux cas séparés**. Suivre (lecture temps réel) et traiter (décision, affectation, résolution) sont deux objectifs distincts. Le responsable du pressoir traite ses incidents sans avoir le suivi global.
- **Pas de généralisation entre UC35 et UC38**. L'un est rattaché à un **verger**, l'autre à une **tournée** ; auteurs et données diffèrent.
- **Lien avec la déclaration urgente** : depuis un signalement de maturité `URGENT`, l'agriculteur peut enchaîner une demande urgente (UC26, diagramme 03). Ce lien n'est pas dessiné (limite de trois relations) ; il figure dans le scénario alternatif 3a de UC34.
- **Notifications** : chaque signalement notifie le responsable de collecte, chaque traitement notifie l'auteur (RG-T5, comportement interne).

## 5. Descriptions textuelles détaillées

### UC34 — Signaler la maturité d'un verger

- **Acteur principal** : Agriculteur
- **Acteurs secondaires** : aucun (le responsable de collecte est notifié)
- **Objectif** : informer la coopérative que les olives d'un verger atteignent la maturité optimale, ou qu'elle devient critique.
- **Préconditions** : agriculteur authentifié (RG-T1) ; le verger lui appartient.
- **Postconditions** :
  - `orchards.maturity_status` est mis à jour (`NOT_READY`, `OPTIMAL` ou `URGENT`) ;
  - le marqueur change de couleur sur la carte (diagramme 02) ;
  - le responsable de collecte est notifié.
- **Scénario nominal** :
  1. Depuis la fiche du verger ou depuis le terrain, l'agriculteur choisit « Signaler la maturité ».
  2. Le système propose la position GPS actuelle (UC36) et le verger le plus proche.
  3. L'agriculteur confirme le verger et choisit le niveau de maturité.
  4. Le système enregistre le niveau et la date du signalement.
  5. Le système notifie le responsable de collecte (RG-T5).
- **Scénarios alternatifs** :
  - 3a. Le niveau choisi est `URGENT` : le système propose « Déclarer une récolte urgente » (UC26, diagramme 03).
  - 2a. Le GPS est indisponible : la position enregistrée du verger est utilisée.
- **Scénarios d'exception** :
  - 3b. Le verger est `INACTIVE` : signalement refusé.
- **Règles de gestion** :
  - RG37 : la maturité du verger peut aussi être mise à jour automatiquement par les capteurs (import, diagramme 10) ; la dernière valeur reçue l'emporte, et sa source est tracée.
  - RG38 : un verger `OPTIMAL` ou `URGENT` est mis en évidence dans le contexte de planification (diagramme 05).
- **Exigences non fonctionnelles** : 2 à 3 saisies maximum, utilisable d'une main sur téléphone (§III.1).

### UC35 — Signaler un problème au verger

- **Acteur principal** : Agriculteur
- **Acteurs secondaires** : Service de diagnostic IA (si UC37)
- **Objectif** : alerter la coopérative d'un risque sur la récolte (pluie, gel, ravageurs, maladie, chute de fruits…).
- **Préconditions** : agriculteur authentifié ; verger lui appartenant.
- **Postconditions** :
  - une alerte est enregistrée et rattachée au verger (résumé ajouté dans `orchards.recent_alerts`) ;
  - le responsable de collecte est notifié ;
  - l'alerte apparaît dans le suivi (UC39).
- **Scénario nominal** :
  1. L'agriculteur choisit « Signaler un problème ».
  2. Le système géolocalise le signalement (UC36) et propose le verger.
  3. L'agriculteur choisit le type de problème (pluie, ravageurs, maladie, autre) et ajoute une courte description.
  4. Point d'extension « preuve visuelle » : il peut joindre une photo (UC37).
  5. Le système enregistre l'alerte et l'ajoute aux alertes récentes du verger.
  6. Le système notifie le responsable de collecte (RG-T5) et confirme à l'agriculteur.
- **Scénarios alternatifs** :
  - 4a. Avec photo : le Service IA renvoie un diagnostic (`DETECTED`, `NO_DETECTION` ou `UNCERTAIN`) et une description ; le résultat est joint à l'alerte.
- **Scénarios d'exception** :
  - 4b. Le service IA est indisponible ou dépasse son délai : l'alerte est enregistrée **sans** diagnostic, marquée « analyse en attente ».
  - 4c. Image trop lourde ou de format non pris en charge : erreur de validation ; l'agriculteur peut renvoyer sans photo.
- **Règles de gestion** :
  - RG39 : `recent_alerts` est une liste bornée (dernières alertes), stockée **dans** la ligne du verger (UDT figé). La carte les affiche sans requête supplémentaire.
  - RG40 : une alerte n'est visible que par son auteur et par les profils de la coopérative (RG-T2).

### UC37 — Joindre une photo de diagnostic

- **Acteur principal** : Agriculteur
- **Acteur secondaire** : Service de diagnostic IA
- **Préconditions** : UC35 en cours.
- **Scénario nominal** :
  1. L'agriculteur prend ou choisit une photo et indique son type : feuille (`LEAF`), branche (`BRANCH`) ou fruit (`FRUIT`).
  2. Le système stocke l'image et l'envoie au service IA.
  3. Le service renvoie le statut de détection et la maladie ou le ravageur probable.
  4. Le système enregistre le diagnostic (`diagnoses`, partition `farmer_id`) et met à jour l'alerte du verger.
- **Règles de gestion** :
  - RG41 : le diagnostic est une **aide** et non une décision. Le responsable de collecte reste maître du traitement (UC40).

### UC38 — Signaler un incident de tournée

- **Acteur principal** : Chef d'équipe de récolte (sur le terrain), Responsable du pressoir (à la réception)
- **Objectif** : remonter immédiatement un problème qui affecte une tournée : panne de tracteur, accès au verger impossible, ravageurs constatés, benne non conforme…
- **Préconditions** :
  - pour le chef d'équipe, la tournée lui est affectée et n'est ni `COMPLETED` ni `CANCELLED` ;
  - pour le responsable du pressoir, la tournée est destinée à son pressoir.
- **Postconditions** : incident `OPEN` enregistré dans `incidents` ; responsable de collecte notifié ; accusé de réception envoyé à l'auteur.
- **Scénario nominal** :
  1. L'acteur ouvre la tournée et choisit « Signaler un incident ».
  2. Il choisit l'étape (verger) concernée, si besoin.
  3. Il saisit le type (80 caractères max), la priorité (`LOW`, `MEDIUM` ou `HIGH`) et une description (10 à 1000 caractères).
  4. Le système valide et enregistre l'incident au statut `OPEN`.
  5. Le système notifie le responsable de collecte (RG-T5).
- **Scénarios d'exception** :
  - 4a. Tournée clôturée ou annulée : « Impossible de signaler un incident sur une tournée clôturée ».
  - 4b. Description trop courte ou priorité invalide : erreur de validation.
- **Règles de gestion** :
  - RG42 : priorité parmi `LOW`, `MEDIUM` et `HIGH` ; statut initial `OPEN`.

### UC39 — Suivre les alertes

- **Acteur principal** : Responsable de collecte (toutes les alertes), Agriculteur (ses propres signalements)
- **Objectif** : disposer d'une vue à jour de toutes les alertes ouvertes, pour réagir vite (§I.5).
- **Préconditions** : utilisateur authentifié.
- **Scénario nominal** :
  1. Le responsable ouvre le tableau des alertes.
  2. Le système affiche les incidents (les plus récents en premier) avec leur priorité et leur statut, les alertes de verger récentes et les alertes météo actives.
  3. Chaque nouvel événement est poussé en temps réel (notification WebSocket) et la liste se met à jour.
  4. Le responsable filtre par statut, par priorité ou par tournée, et ouvre une alerte pour la traiter (UC40).
- **Scénarios alternatifs** :
  - 1a. L'agriculteur consulte « Mes signalements » : le système n'affiche que les siens, avec leur statut de traitement.
- **Règles de gestion** :
  - RG43 : les incidents sont partitionnés par `scope` et triés par `created_at DESC`. Afficher les derniers incidents se fait en une seule lecture de partition.

### UC40 — Traiter une alerte

- **Acteur principal** : Responsable de collecte
- **Acteurs secondaires** : aucun
- **Objectif** : prendre en charge une alerte jusqu'à sa résolution.
- **Préconditions** : alerte au statut `OPEN` ou `IN_PROGRESS`.
- **Postconditions** : le statut, la priorité, la personne affectée et la note de résolution sont mis à jour ; l'auteur et la personne affectée sont notifiés.
- **Scénario nominal** :
  1. Le responsable ouvre l'alerte.
  2. Il ajuste la priorité si nécessaire.
  3. Il l'affecte à un membre de la coopérative : responsable de collecte, responsable logistique ou chef d'équipe. Le statut passe alors automatiquement à `IN_PROGRESS`.
  4. Une fois l'action menée (replanification, ressource de remplacement, traitement phytosanitaire…), il saisit une note de résolution et passe l'alerte à `RESOLVED`, puis à `CLOSED`.
  5. Le système notifie l'auteur et la personne affectée (RG-T5).
- **Scénarios alternatifs** :
  - 4a. L'alerte nécessite une collecte anticipée : le responsable planifie une tournée (UC47, diagramme 05).
  - 1a. Le responsable du pressoir traite **ses** incidents : il ne peut modifier que le statut et la note.
- **Scénarios d'exception** :
  - 3a. La personne choisie n'a pas un rôle affectable : refus.
  - 1b. Le responsable du pressoir tente de changer la priorité ou l'affectation : « Le responsable du pressoir peut modifier le statut et la note uniquement ».
- **Règles de gestion** :
  - RG44 : cycle de vie `OPEN → IN_PROGRESS → RESOLVED → CLOSED`.
  - RG45 : rôles affectables : `COLLECTION_MANAGER`, `LOGISTICS_MANAGER`, `TEAM_LEADER`.
  - RG46 : un `MILL_MANAGER` ne modifie que le statut et la note de résolution.

### UC42 — Consulter la météo du verger

- **Acteur principal** : Agriculteur
- **Acteur secondaire** : Service météo / capteurs
- **Objectif** : anticiper les aléas climatiques avant de planifier ou de récolter.
- **Scénario nominal** :
  1. L'utilisateur ouvre l'onglet météo d'un verger.
  2. Le système renvoie les conditions actuelles, les prévisions horaires et journalières, les alertes et les recommandations agricoles. Ces données sont rafraîchies périodiquement à partir du service météo.
  3. L'utilisateur peut forcer un rafraîchissement.
- **Scénarios d'exception** :
  - 2a. Le service météo est indisponible : le système affiche les dernières données stockées avec leur date.
- **Règles de gestion** :
  - RG47 : types d'alertes générées : `PLUIE_IMPORTANTE`, `GEL`, `VENT_FORT`, `CHALEUR`, `HUMIDITE_ELEVEE`, `VIGILANCE_SECHERESSE`.
  - RG48 : rafraîchissement automatique toutes les 30 min par défaut (`app.weather.refresh-interval`).

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC34 | Actuel : champ `maturityStatus` de `PUT /api/orchards/{id}`. **À créer** : `POST /api/orchards/{id}/maturity-reports` | `OrchardController` | `OrchardService` | `orchards.maturity_status` ; **à créer** : `maturity_reports_by_orchard` (historique) |
| UC35 | **À créer** : `POST /api/orchards/{id}/alerts` (type, description, latitude, longitude). Actuel : seul le signalement avec photo existe (UC37) | `OrchardController` (ou `FieldAlertController` à créer) | `OrchardService` / `FieldAlertService` à créer | `orchards.recent_alerts` (UDT `AlertSummary`) ; **à créer** : `field_alerts_by_scope` |
| UC36 | champs `latitude` et `longitude` du signalement (repli sur `orchards.latitude` et `orchards.longitude`) | — | — | `orchards` |
| UC37 | `POST /api/diagnoses/analyze` (multipart : `orchardId`, `imageType`, `image`) ; `GET /api/diagnoses`, `GET /api/diagnoses/orchard/{orchardId}`, `GET /api/diagnoses/{id}/image` | `DiagnosisController` | `DiagnosisService`, `DiagnosisAiClient`, `DiagnosisImageStorageService` | `diagnoses` (partition `farmer_id`), `orchards.recent_alerts` |
| UC38 | `POST /api/tours/{id}/incidents` (chef d'équipe) ; `POST /api/incidents` (resp. pressoir) | `TourController`, `IncidentController` | `TourService.reportIncident`, `IncidentService.report` | `incidents` (partition `scope`, tri `created_at DESC`) |
| UC39 | `GET /api/incidents`, `GET /api/incidents/tour/{tourId}` ; `GET /api/business-events/recent` ; WebSocket `/user/queue/notifications` | `IncidentController`, `BusinessEventController`, `NotificationController` | `IncidentService`, `ActivityService`, `NotificationService` | `incidents`, `business_events_by_day`, `notifications` |
| UC40 | `PATCH /api/incidents/{id}` ; `GET /api/incidents/assignees` | `IncidentController` | `IncidentService.update`, `IncidentService.assignees` | `incidents`, `users` |
| (RG-T5) | interne : `BusinessEventPublisher`, `NotificationService` | — | `NotificationService` | `notifications` |
| UC42 | `GET /api/weather/current/{orchardId}`, `…/hourly/{orchardId}`, `…/forecast/{orchardId}`, `…/alerts/{orchardId}`, `…/recommendations/{orchardId}` ; `POST /api/weather/refresh/{orchardId}` | `WeatherController` | `WeatherServiceImpl` | `weather_data`, `weather_alerts`, `agricultural_recommendations` |

## 7. Hypothèses et propositions

- **Écart à combler (important pour l'évaluation)** : le cahier des charges exige un **formulaire de signalement de problème avec géolocalisation** (UC35) et un **signalement de maturité** (UC34).
  - Aujourd'hui, seule l'analyse de photo (UC37) crée une alerte de verger, et la maturité se change en modifiant le verger.
  - Nous proposons deux endpoints dédiés (`…/maturity-reports`, `…/alerts`), qui historisent les signalements et notifient le responsable de collecte.
- **Chef d'équipe et responsable du pressoir comme émetteurs d'alertes** : compléments par rapport au §II, qui ne cite que l'agriculteur et le responsable de collecte. Ils sont justifiés par le terrain et déjà implémentés.
- **Service de diagnostic IA** : fonctionnalité hors cahier des charges (valeur ajoutée), modélisée en *extend* pour montrer qu'elle est optionnelle.
- **RG37** (dernière valeur de maturité l'emporte) : règle proposée, à arbitrer avec l'enseignant (priorité à l'agriculteur ou au capteur ?).
- **Rafraîchissement météo** : il est déclenché périodiquement par le système lui-même (`@Scheduled`, RG48). Ce déclenchement interne n'est pas un acteur.
- **Retirés par rapport à la version précédente** : l'extension UC26 → UC34 (décrite en scénario alternatif) et le cas partagé UC41 « Notifier les acteurs concernés » (devenu la règle RG-T5).
