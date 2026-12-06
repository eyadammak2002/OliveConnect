# 05g — Module Terrain : diagnostic IA, météo et incidents

Ce fichier regroupe trois petits modules qui informent sur **l'état du terrain**.

---

## A. Diagnostic des maladies par IA

### A.1 Rôle fonctionnel

L'**agriculteur** photographie une feuille ou un fruit d'olivier, choisit le verger concerné et envoie la photo. Un **modèle d'intelligence artificielle** (modèle de vision « olive-tree-diseases » hébergé via Roboflow) détecte une éventuelle maladie et renvoie un **niveau de confiance**. Le résultat est historisé ; si une maladie est détectée avec assez de confiance, une **alerte** est ajoutée au verger et le responsable de collecte est notifié.

### A.2 Fichiers

| Fichier | Rôle |
|---|---|
| `controller/DiagnosisController.java` | `/api/diagnoses` : analyser (multipart), lister, détail, image, supprimer (FARMER) |
| `service/interfaces/DiagnosisService.java` + `impl/DiagnosisServiceImpl.java` | Contrôle de l'image, appel de l'IA, statut, sauvegarde, alerte |
| `service/impl/DiagnosisAiClient.java` | Client HTTP (`RestClient`) vers le service Python `POST /api/analyze` |
| `service/impl/DiagnosisAiProcessManager.java` | Démarre automatiquement le service Python (`uvicorn`) au lancement du backend, l'arrête à la fin (`@PreDestroy`) |
| `service/impl/DiagnosisImageStorageService.java` | Range les images sur disque (`./.data/diagnoses`) |
| `dao/DiagnosisRepository.java`, `entities/Diagnosis.java`, `DiagnosisKey.java` | Table `diagnoses` (partition = agriculteur) |
| `entities/udt/AlertSummary.java` | Alerte résumée stockée dans le verger |
| `entities/enums/DiagnosisStatus.java` | `DETECTED`, `NO_DETECTION`, `UNCERTAIN` |
| `dto/AiAnalysisResponse.java`, `AiDetection.java` | Réponse du service Python (`@JsonProperty` pour le `snake_case`) |
| `dto/DiagnosisResponse.java`, `DiagnosisPageResponse.java`, `DiagnosisDetectionResponse.java`, `DiagnosisImageType.java` | Réponses et type d'image |
| `exception/InvalidDiagnosisImageException.java` (400), `DiagnosisAiUnavailableException.java` (502), `DiagnosisImageStorageException.java` (500) | Erreurs |
| `oliveconnect-ai/app.py` | Service **FastAPI** (Python) : `GET /health`, `POST /api/analyze` |
| Front : `pages/diagnosis/diagnosis-page.*`, `services/diagnosis.service.ts`, `models/diagnosis.model.ts` | Écran d'envoi et historique |

### A.3 Séquence : analyser une photo

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant DP as DiagnosisPage
    participant DC as DiagnosisController
    participant DS as DiagnosisServiceImpl
    participant AI as DiagnosisAiClient
    participant PY as Service Python FastAPI
    participant ST as DiagnosisImageStorageService
    participant DB as Cassandra
    participant TRK as BusinessEventTracker

    A->>DP: choisit verger + photo, clique « Analyser »
    DP->>DC: POST /api/diagnoses/analyze (multipart : image, orchardId, imageType)
    DC->>DS: analyze(farmerId, orchardId, imageType, image)
    DS->>DB: getOwnedOrchard (verger à lui ?)
    DS->>DS: validateAndReadImage (taille ≤ 5 Mo, format image réel)
    DS->>AI: analyze(octets, type MIME, imageType)
    AI->>PY: POST http://127.0.0.1:8000/api/analyze
    alt service IA injoignable
        AI-->>DC: DiagnosisAiUnavailableException → 502
    end
    PY-->>AI: prédictions + dimensions de l'image
    DS->>DS: meilleure détection → determineStatus :<br/>aucune → NO_DETECTION, confiance ≥ 0.65 → DETECTED, sinon UNCERTAIN
    DS->>ST: store(image) → clé du fichier
    DS->>DB: save(Diagnosis)
    DS->>DB: recordRecentAlert : ajoute un AlertSummary au verger
    opt DETECTED
        DS->>TRK: orchardAlert(...) → notifie le responsable de collecte
    end
    DS-->>DP: 201 DiagnosisResponse (maladie, confiance, message)
```

**Comment lire ce schéma :** le backend Java sert d'**intermédiaire** entre l'écran et le service Python : l'agriculteur ne parle jamais directement à l'IA. Le seuil de 0,65 vient de `app.diagnosis.confidence-threshold`.

---

## B. Météo par verger

### B.1 Rôle fonctionnel

Pour chacun de ses vergers, l'**agriculteur** voit la météo actuelle, heure par heure, les prévisions sur plusieurs jours, des **alertes** (gel, vent, forte pluie…) et des **recommandations agricoles**. Les données viennent de l'API gratuite **Open-Meteo**. Le module tournées utilise aussi ces prévisions pour signaler le **risque de pluie** à la planification.

### B.2 Fichiers

| Fichier | Rôle |
|---|---|
| `controller/WeatherController.java` | `/api/weather/current/{orchardId}` (+ `/hourly`, `/forecast`, `/alerts`, `/recommendations`), `/map/{farmerId}`, `POST /refresh/{orchardId}` (FARMER) |
| `service/impl/WeatherServiceImpl.java` | Appels Open-Meteo, cache mémoire (15 min), sauvegarde, alertes, recommandations, rafraîchissement planifié |
| `service/impl/WeatherTexts.java` | Libellés et textes météo (français, traduits à la lecture) |
| `config/WeatherSchedulingConfig.java` | `@EnableScheduling` |
| `dao/WeatherSnapshotRepository.java`, `WeatherAlertRepository.java`, `AgriculturalRecommendationRepository.java` | Tables `weather_data`, `weather_alerts`, `agricultural_recommendations` |
| `entities/WeatherSnapshot.java` (+Key), `WeatherAlert.java`, `AgriculturalRecommendation.java`, `WeatherRecordKey.java` | Lignes (le contenu est stocké en JSON dans `payload`) |
| `dto/WeatherDtos.java` | `Bundle`, `Hourly`, `Daily`, `Alert`, `Recommendation`, `OrchardWeather` |
| Front : `pages/weather/weather-page.*`, `services/weather.service.ts`, `models/weather.model.ts`, `api/meteo.js` (fonction Vercel) | Écran météo |

### B.3 Séquence : consulter la météo d'un verger

```mermaid
sequenceDiagram
    actor A as Agriculteur
    participant WP as WeatherPage
    participant WC as WeatherController
    participant WS as WeatherServiceImpl
    participant OM as API Open-Meteo
    participant DB as Cassandra

    A->>WP: choisit un verger
    WP->>WC: GET /api/weather/current/{orchardId}
    WC->>WS: getForFarmer(farmerId, orchardId, false)
    WS->>DB: le verger appartient-il à l'agriculteur ?
    alt donnée récente en cache mémoire ou en base
        WS-->>WP: Bundle (sans appel externe)
    else périmée
        WS->>OM: GET forecast?latitude=..&longitude=..
        OM-->>WS: JSON météo
        WS->>WS: calcule alertes et recommandations
        WS->>DB: save WeatherSnapshot, WeatherAlert, AgriculturalRecommendation
        WS-->>WP: Bundle
    end
    Note over WS: en parallèle, refreshStaleForecasts() (@Scheduled, toutes les 30 min)<br/>rafraîchit par lots les vergers périmés, et se met en pause si le quota Open-Meteo est atteint
```

**Comment lire ce schéma :** le service évite d'appeler l'API externe à chaque affichage (bloc `alt`) ; une tâche planifiée garde les données à jour en arrière-plan.

---

## C. Incidents terrain

### C.1 Rôle fonctionnel

- Le **chef d'équipe** signale un incident pendant une tournée (panne, accident, verger inaccessible…) avec un type, une priorité et une description, éventuellement lié à un verger.
- Le **responsable du pressoir** peut aussi signaler un incident de livraison.
- Le **responsable de collecte** suit les incidents : il les **assigne** à quelqu'un, change la **priorité** et le **statut** (`OPEN` → `IN_PROGRESS` → `RESOLVED` → `CLOSED`).

### C.2 Fichiers

| Fichier | Rôle |
|---|---|
| `controller/IncidentController.java` | `/api/incidents` : lister, par tournée, personnes assignables, signaler (pressoir), modifier |
| `controller/TourController.java` *(partagé)* | `POST /api/tours/{id}/incidents` : signalement par le chef d'équipe |
| `service/impl/IncidentService.java` | Création et cycle de vie (pas d'interface pour ce service) |
| `dao/IncidentRepository.java`, `entities/Incident.java` (clé imbriquée `Incident.Key`) | Table `incidents` (partition `"ALL"`, plus récents d'abord) |
| `entities/enums/IncidentStatus.java`, `IncidentPriority.java` | Statuts et priorités |
| `dto/IncidentDtos.java`, `FieldIncidentRequest.java` | Entrées/sorties |
| Front : `pages/team-leader/pages/alerts-page.ts`, `pages/pressoirs/pressoirs-page.*`, `pages/collection-dashboard/*` | Signalement et suivi |

### C.3 Séquence : signaler puis traiter un incident

```mermaid
sequenceDiagram
    actor CE as Chef d'équipe
    participant TC as TourController
    participant TS as TourServiceImpl
    participant IS as IncidentService
    participant DB as Cassandra
    participant N as Notifications
    actor R as Responsable de collecte
    participant IC as IncidentController

    CE->>TC: POST /api/tours/{id}/incidents {type, requestId, priority, description}
    TC->>TS: reportIncident(teamLeaderId, tourId, request)
    TS->>TS: tournée à lui et pas clôturée ? verger dans la tournée ?
    TS->>IS: report(...)
    IS->>DB: INSERT INTO incidents (status OPEN)
    TS->>N: confirmation au chef, information à l'agriculteur du verger
    N-->>R: alerte « incident terrain »
    R->>IC: PATCH /api/incidents/{id} {assigneeId, priority, status}
    IC->>IS: update(id, request, "COLLECTION_MANAGER")
    IS->>IS: assigné valide (collecte, logistique ou chef) ?<br/>assigner un incident OPEN ⇒ IN_PROGRESS
    IS->>DB: save(incident)
```

**Comment lire ce schéma :** deux personnes interviennent : le chef d'équipe crée l'incident, le responsable de collecte le prend en charge. Si c'est le responsable du pressoir qui modifie, il ne peut changer que le statut et la note.

---

## D. Méthodes importantes

- **`DiagnosisServiceImpl.determineStatus(topDetection)`** : pas de détection → `NO_DETECTION` ; confiance ≥ seuil → `DETECTED` ; sinon `UNCERTAIN`. Un résultat incertain n'est pas présenté comme un diagnostic sûr.
- **`DiagnosisServiceImpl.analyze`** : si l'enregistrement en base échoue après la sauvegarde de l'image, l'image est **supprimée** (nettoyage manuel, faute de transaction).
- **`DiagnosisAiProcessManager`** (`@EventListener(ApplicationReadyEvent.class)`) : quand Spring est prêt, lance `python -m uvicorn app:app` dans `../oliveconnect-ai` (si `app.diagnosis.auto-start=true`), attend que `/health` réponde, et l'arrête à l'extinction (`@PreDestroy`).
- **`WeatherServiceImpl.refreshStaleForecasts()`** (`@Scheduled(fixedDelayString = "${app.weather.refresh-interval:PT30M}")`) : rafraîchit par lots les vergers dont la météo n'est plus fraîche.
- **`IncidentService.update(id, request, actorRole)`** : applique les droits différents selon le rôle et la règle « assigner = prendre en charge ».
