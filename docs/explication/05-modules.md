# 05 — Les modules fonctionnels (vue d'ensemble)

Le prompt d'origine demandait un fichier sur **un** module ; tu as demandé **tous** les modules. Ils sont donc expliqués dans 9 fichiers (`05a` à `05i`), qui suivent tous le même plan :

1. le rôle fonctionnel du module ;
2. la liste complète de ses fichiers (back + front), avec une phrase par fichier ;
3. un schéma qui relie tous les fichiers (composant → service Angular → endpoint → Controller → Service → Repository → Entity → table) ;
4. un diagramme de séquence par fonctionnalité ;
5. l'explication pas à pas des méthodes importantes.

## 1. Liste des modules

| Fichier | Module | Acteurs principaux | Préfixe d'URL REST |
|---|---|---|---|
| [05a](05a-module-authentification-comptes.md) | Authentification, comptes et adhésions | Visiteur, Admin, tous | `/api/auth`, `/api/users`, `/api/farmers` |
| [05b](05b-module-vergers-carte-varietes.md) | Vergers, carte interactive, variétés, page publique | Agriculteur, Admin, Visiteur | `/api/orchards`, `/api/orchards/map`, `/api/olive-varieties`, `/api/public` |
| [05c](05c-module-demandes-recolte.md) ⭐ | Demandes de récolte (CRUD complet, **exemple de référence**) | Agriculteur, Responsable de collecte | `/api/harvest-requests` |
| [05d](05d-module-tournees.md) | Planification et exécution des tournées | Responsable de collecte, Chef d'équipe | `/api/tours` |
| [05e](05e-module-ressources.md) | Ressources logistiques (tracteurs, bennes, ouvriers, matériel) | Responsable logistique, Admin | `/api/tractors`, `/api/bennes`, `/api/workers`, `/api/equipment` |
| [05f](05f-module-pressoir-receptions.md) | Pressoirs et réceptions | Responsable du pressoir | `/api/mills`, `/api/receipts`, `/api/tours/{id}/pressoir-reception` |
| [05g](05g-module-terrain-diagnostic-meteo-incidents.md) | Diagnostic IA, météo, incidents terrain | Agriculteur, Chef d'équipe, Responsable de collecte | `/api/diagnoses`, `/api/weather`, `/api/incidents` |
| [05h](05h-module-notifications-evenements.md) | Notifications temps réel et événements métier | Tous | `/api/notifications`, `/ws`, `/api/business-events` |
| [05i](05i-module-statistiques-supervision.md) | Tableaux de bord, statistiques, supervision, journal | Admin et chaque rôle | `/api/admin/*`, `/api/stats/me`, `/api/dashboard/farmer`, `/api/harvest-monitoring`, `/api/collection-supervision` |

👉 **Si tu ne dois en lire qu'un : [05c — Demandes de récolte](05c-module-demandes-recolte.md).** C'est le module le plus complet pour un cours JEE : il montre un CRUD entier, la validation, la sécurité par rôle, les exceptions et la dénormalisation Cassandra, avec la trace d'une requête de bout en bout.

## 2. Le parcours métier complet (comment les modules s'enchaînent)

```mermaid
flowchart LR
    A["05a<br/>Visiteur demande l'adhésion<br/>→ Admin approuve<br/>→ compte FARMER"] --> B["05b<br/>Agriculteur enregistre<br/>ses vergers"]
    B --> C["05c<br/>Agriculteur déclare<br/>une récolte<br/>→ Responsable valide"]
    C --> D["05d<br/>Responsable planifie<br/>une tournée"]
    E["05e<br/>Ressources :<br/>tracteurs, bennes,<br/>ouvriers, matériel"] --> D
    D --> F["05d<br/>Chef d'équipe démarre,<br/>saisit les quantités,<br/>clôture"]
    F --> G["05f<br/>Pressoir pèse<br/>et note la qualité"]
    H["05g<br/>Météo, diagnostic IA,<br/>incidents"] -.-> D
    H -.-> F
    G --> I["05i<br/>Statistiques<br/>et supervision"]
    J["05h<br/>Notifications à chaque étape"] -.-> C & D & F & G
```

**Comment lire ce schéma :** on suit la vie d'une récolte de gauche à droite, de l'inscription de l'agriculteur jusqu'aux statistiques. Les flèches pleines sont l'enchaînement principal ; les pointillés montrent les modules « transverses » qui interviennent à plusieurs étapes.

## 3. Le cycle de vie d'une demande de récolte (fil rouge)

Les statuts viennent de `HarvestRequestStatus` et `TourStatus`.

```mermaid
stateDiagram-v2
    [*] --> PENDING : agriculteur déclare (05c)
    PENDING --> APPROVED : responsable valide (05c)
    PENDING --> CANCELLED : responsable refuse (05c)
    PENDING --> CANCELLED : agriculteur annule (05c)
    APPROVED --> SCHEDULED : ajoutée à une tournée (05d)
    APPROVED --> CANCELLED : agriculteur annule
    SCHEDULED --> APPROVED : retirée de la tournée / tournée annulée (05d)
    SCHEDULED --> CANCELLED : agriculteur annule avant le départ
    SCHEDULED --> COMPLETED : tournée clôturée (05d) ou réceptionnée au pressoir (05f)
    COMPLETED --> [*]
    CANCELLED --> [*]
```

**Comment lire ce schéma :** chaque boîte est un statut ; chaque flèche est une action qui fait passer d'un statut à un autre, avec entre parenthèses le module qui la réalise. Une fois la tournée **démarrée** (`TourStatus.IN_PROGRESS`), l'agriculteur ne peut plus modifier ni annuler (méthode `ensureEditable`).
