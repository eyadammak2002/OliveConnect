![Figure 10 : Diagramme de cas d'utilisation « Réception au pressoir »](08-reception-au-pressoir.png)

Figure 10 : Diagramme de cas d'utilisation « Réception au pressoir »

# 08 — Réception des olives au pressoir

## 1. Objectif du diagramme

Ce diagramme couvre la **dernière étape du cycle de collecte**, au pressoir :

- consulter les tournées attendues ;
- réceptionner les bennes en enregistrant le poids et la qualité ;
- valider, refuser ou corriger la réception ;
- communiquer la capacité de traitement disponible ;
- gérer le référentiel des pressoirs.

Sources dans le cahier des charges :

- §I.3 : « Les olives sont ensuite acheminées vers un pressoir, où un Responsable du pressoir confirme la réception, enregistre le poids et la qualité et communique la capacité de traitement disponible » ;
- §I.4 : Responsable du pressoir « réceptionne les bennes, enregistre le poids et la qualité, communique la capacité de traitement » ; Systèmes externes : « système du pressoir » ;
- §I.1 : « volume de données (… pesées au pressoir) » ;
- §III.2 : les pressoirs font partie des référentiels ; la capacité des pressoirs fait partie des données dynamiques.

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| Responsable du pressoir | principal | Réceptionne, pèse, note la qualité, statue sur la réception, met à jour la capacité, consulte sa synthèse | §I.3, §I.4 ; rôle `MILL_MANAGER` (droit `ResourceRoles.MILL_OPERATE`) |
| Administrateur | principal | Gère le référentiel des pressoirs ; consulte les synthèses | §I.4 « paramètre le système » ; §III.2 (référentiel) ; droit `MILL_MANAGE` |
| Système du pressoir | secondaire (système externe simulé) | Fournit la pesée (pont-bascule) et la capacité de traitement | §I.4 ; §III.2 « capacité des pressoirs » (donnée dynamique) |

## 3. Liste des cas d'utilisation

| ID | Cas d'utilisation | Acteur(s) | Priorité |
|---|---|---|---|
| UC72 | Consulter les tournées à réceptionner | Resp. pressoir | Haute |
| UC73 | Réceptionner les bennes | Resp. pressoir | Haute |
| UC74 | Enregistrer poids et qualité | (inclus dans UC73) ; Système du pressoir | Haute |
| UC77 | Communiquer la capacité de traitement | (extension de UC73) ; Système du pressoir | Haute |
| UC75 | Statuer sur une réception | Resp. pressoir | Haute |
| UC76 | Corriger une réception | (extension de UC75) | Moyenne |
| UC78 | Consulter la synthèse du pressoir | Resp. pressoir, Administrateur | Moyenne |
| UC79 | Gérer les pressoirs | Administrateur | Moyenne |

## 4. Relations et justification

- **`UC73 <<include>> UC74` (Enregistrer poids et qualité)**. Une réception sans pesée ni qualité n'a pas de sens : les deux sont exigées par le §I.3 et obligatoires dans la requête (`weightKg`, `quality`). Le cas est isolé parce que c'est lui qui dialogue avec le **Système du pressoir** (pesée simulée).
- **`UC77 <<extend>> UC73`** (point d'extension « capacité »). Pendant la réception, le responsable met à jour la capacité restante **seulement si** elle a changé (champ facultatif `availableCapacityKg`). Il peut aussi la communiquer hors réception depuis la fiche du pressoir (scénario alternatif de UC77) ; cette association directe n'est pas dessinée pour éviter un trait qui contourne le système.
- **`UC76 <<extend>> UC75`** (point d'extension « correction »). Corriger le poids ou la qualité n'est possible **que si** la réception est encore `RECEIVED`.
- **UC75 séparé de UC73**. La réception (pesée) et la **décision** (valider ou refuser) sont deux moments distincts du cycle de vie `RECEIVED → VALIDATED | REFUSED → CLOSED`.
- **Le Système du pressoir est relié à UC74 et UC77** : OliveConnect lit la pesée et la capacité fournies par ce système externe.
- **Incident à la réception** : le responsable du pressoir peut signaler une non-conformité (UC38, diagramme 04). Ce lien n'est pas redessiné ici.

## 5. Descriptions textuelles détaillées

### UC72 — Consulter les tournées à réceptionner

- **Acteur principal** : Responsable du pressoir
- **Préconditions** : responsable authentifié (RG-T1), rattaché à un pressoir.
- **Scénario nominal** :
  1. Le responsable ouvre l'écran « Arrivages ».
  2. Le système affiche les tournées destinées à son pressoir : date, chef d'équipe, tonnage estimé, quantité récoltée déclarée, statut, et la mention « déjà réceptionnée » le cas échéant.
- **Règles de gestion** :
  - RG80 : seule une tournée `IN_PROGRESS` ou `COMPLETED` est réceptionnable ; les autres sont affichées à titre indicatif.

### UC73 — Réceptionner les bennes

- **Acteur principal** : Responsable du pressoir
- **Acteurs secondaires** : Système du pressoir (via UC74)
- **Objectif** : confirmer l'arrivée des olives d'une tournée et enregistrer la pesée.
- **Préconditions** :
  - tournée destinée à ce pressoir, au statut `IN_PROGRESS` ou `COMPLETED` ;
  - aucune réception déjà enregistrée pour cette tournée ;
  - pressoir **actif**.
- **Postconditions** :
  - réception créée au statut `RECEIVED` dans `receipts_by_tour` et dans `receipts_by_mill_day` ;
  - si la tournée était `IN_PROGRESS`, elle passe à `COMPLETED` avec le poids reçu ;
  - le taux de remplissage des bennes est calculable ;
  - les acteurs sont notifiés (agriculteurs, responsable de collecte).
- **Scénario nominal** :
  1. Le responsable sélectionne la tournée arrivée (UC72).
  2. Le système affiche les bennes attendues et leur capacité.
  3. Le système récupère la pesée auprès du système du pressoir, et le responsable saisit la qualité (UC74).
  4. Point d'extension « capacité » : il peut mettre à jour la capacité restante (UC77).
  5. En cas de non-conformité, il peut signaler un incident (UC38, diagramme 04).
  6. Le système vérifie les règles et enregistre la réception.
  7. Le système clôture la tournée si nécessaire et notifie.
- **Scénarios alternatifs** :
  - 3a. Le système du pressoir est indisponible ou simulé hors ligne : le responsable **saisit le poids manuellement**.
  - 1a. Réception d'une benne isolée, hors tournée (`POST /api/receipts` avec `benneReference`) : même scénario, sans clôture de tournée.
- **Scénarios d'exception** :
  - 6a. Tournée ni `IN_PROGRESS` ni `COMPLETED` : « La tournée n'est pas encore arrivée ».
  - 6b. Aucun pressoir de destination défini : refus.
  - 6c. Réception déjà enregistrée : « La réception de cette tournée a déjà été enregistrée ».
  - 6d. Pressoir inactif : « Ce pressoir est inactif : réception impossible ».
- **Règles de gestion** :
  - RG81 : une seule réception par tournée.
  - RG82 : **taux de remplissage** = poids reçu / capacité cumulée des bennes de la tournée (capacités stockées en tonnes et converties en kg), plafonné à 150 % pour neutraliser les saisies aberrantes.
  - RG83 : la réception est écrite dans **deux tables** : par tournée, pour la traçabilité d'une collecte, et par pressoir et par jour, pour le tableau de bord et les agrégations journalières.

### UC74 — Enregistrer poids et qualité

- **Acteur principal** : Responsable du pressoir (via UC73)
- **Acteur secondaire** : Système du pressoir
- **Scénario nominal** :
  1. Le système obtient le poids net (kg) du système du pressoir.
  2. Le responsable choisit la qualité : `EXCELLENT`, `GOOD`, `AVERAGE` ou `POOR`.
  3. Il saisit l'acidité (%) si elle est mesurée, ainsi que des notes.
- **Scénarios d'exception** :
  - 1a. Poids ≤ 0 : erreur de validation.
  - 3a. Acidité hors de [0 ; 100] : erreur de validation.
- **Règles de gestion** :
  - RG84 : poids > 0 obligatoire ; qualité obligatoire ; acidité facultative, comprise entre 0 et 100 % ; notes de 500 caractères maximum.

### UC75 — Statuer sur une réception

- **Acteur principal** : Responsable du pressoir
- **Préconditions** : une réception existe pour la tournée et n'est pas `CLOSED`.
- **Postconditions** : réception `VALIDATED`, `REFUSED` (avec motif) ou `CLOSED`.
- **Scénario nominal** :
  1. Le responsable ouvre la réception.
  2. Il choisit l'action : valider, refuser (avec motif) ou clôturer.
  3. Le système vérifie que la transition est permise et enregistre.
- **Scénarios alternatifs** :
  - 2a. Point d'extension « correction » : la réception est `RECEIVED` et il corrige le poids, la qualité ou l'acidité (UC76).
- **Scénarios d'exception** :
  - 3a. Réception déjà `CLOSED` : « Cette réception est clôturée : elle ne peut plus être modifiée ».
  - 3b. Valider une réception déjà validée, ou refuser une réception déjà refusée : refus.
  - 2b. Refus sans motif : « Indiquez le motif du refus ».
  - 3c. Clôturer une réception qui n'est ni validée ni refusée : refus.
- **Règles de gestion** :
  - RG85 : cycle de vie `RECEIVED` (modifiable) `→ VALIDATED | REFUSED → CLOSED` (définitif).
  - RG86 : un refus exige un motif.

### UC77 — Communiquer la capacité de traitement

- **Acteur principal** : Responsable du pressoir (depuis UC73 ou depuis la fiche du pressoir)
- **Acteur secondaire** : Système du pressoir
- **Objectif** : informer la coopérative de ce que le pressoir peut encore traiter, afin que la planification n'envoie pas plus d'olives qu'il ne peut en absorber (RG57).
- **Préconditions** : responsable rattaché au pressoir.
- **Postconditions** : `mills.available_capacity_kg` est mis à jour et horodaté (`capacityUpdatedAt`).
- **Scénario nominal** :
  1. Le responsable ouvre la fiche de son pressoir et saisit la capacité restante (kg), ou la reprend du système du pressoir.
  2. Le système borne la valeur à la capacité journalière et l'enregistre.
  3. La nouvelle capacité est immédiatement prise en compte dans le contexte de planification (UC48).
- **Scénarios d'exception** :
  - 1a. Valeur négative : erreur de validation.
- **Règles de gestion** :
  - RG87 : 0 ≤ capacité disponible ≤ capacité journalière.
  - RG88 : la capacité peut aussi être alimentée automatiquement par l'import des données dynamiques (diagramme 10, UC91).

### UC79 — Gérer les pressoirs

- **Acteur principal** : Administrateur
- **Scénario nominal** :
  1. L'administrateur crée ou modifie un pressoir : nom (120 caractères max), localisation (200 max), capacité journalière (kg), état actif.
  2. Le système enregistre la fiche dans `mills` et la ressource « pressoir » associée **avec le même identifiant**, pour qu'un pressoir puisse être destination de tournée.
- **Scénarios alternatifs** :
  - 1a. Désactivation : le pressoir n'est plus proposé à la planification et refuse les réceptions.
- **Règles de gestion** :
  - RG89 : un pressoir existe dans deux tables (`mills` pour la fiche et la capacité, `resources` en partition `PRESSOIR` pour la destination des tournées), reliées par un UUID commun (`PressoirLinkService`).
  - RG90 : le référentiel initial est chargé au démarrage (`PressoirCatalogInitializer`).

## 6. Traçabilité vers l'implémentation

| ID | Endpoint REST (Spring Boot) | Contrôleur | Service | Table(s) Cassandra |
|---|---|---|---|---|
| UC72 | `GET /api/receipts/receivable-tours` ; `GET /api/mills/overview` | `ReceiptController`, `MillController` | `ReceiptService`, `MillService` | `tours_all`, `receipts_by_tour`, `mills`, `resources` (bennes) |
| UC73 | `PATCH /api/tours/{id}/pressoir-reception` (par tournée) ; `POST /api/receipts` (benne isolée) | `TourController`, `ReceiptController` | `ReceiptService.receiveTour`, `TourService.completeAtMill` | `receipts_by_tour` (partition `tour_id`), `receipts_by_mill_day` (partition `mill_id` + `receipt_day`), `tours*` |
| UC74 | champs `weightKg`, `quality` et `acidityPercent` des requêtes UC73 | idem | `ReceiptService` | `receipts_by_tour`, `receipts_by_mill_day` |
| UC75 | `PATCH /api/receipts/by-tour/{tourId}` (`action` : `VALIDATE`, `REFUSE` ou `CLOSE`) | `ReceiptController` | `ReceiptService` | `receipts_by_tour`, `receipts_by_mill_day` |
| UC76 | `PATCH /api/receipts/by-tour/{tourId}` (`action = UPDATE`) | `ReceiptController` | `ReceiptService` | idem |
| UC77 | `PUT /api/mills/{id}/capacity` ; champ `availableCapacityKg` de `…/pressoir-reception` | `MillController`, `TourController` | `MillService`, `ReceiptService` | `mills` |
| UC78 | `GET /api/mills/{id}/summary` ; `GET /api/receipts`, `GET /api/receipts/by-tour/{tourId}` | `MillController`, `ReceiptController` | `MillService`, `ReceiptService` | `receipts_by_mill_day`, `mills` |
| UC79 | `POST /api/mills`, `GET /api/mills`, `GET /api/mills/{id}`, `PUT /api/mills/{id}`, `DELETE /api/mills/{id}` | `MillController` | `MillService`, `PressoirLinkService` | `mills`, `resources` (`category = PRESSOIR`) |

## 7. Hypothèses et propositions

- **Système du pressoir** : simulé (§I.4). Dans l'implémentation actuelle, le poids et la capacité sont **saisis** par le responsable. L'intégration automatique relève de l'import des données dynamiques (diagramme 10).
- **Droits sur la fiche pressoir** : le droit `MILL_MANAGE` permet aussi au responsable du pressoir de modifier la fiche. Dans le diagramme, UC79 n'est associé qu'à l'administrateur, gardien du référentiel. À arbitrer.
- **Rattachement responsable ↔ pressoir** : on suppose qu'un responsable du pressoir gère **un** pressoir. Le lien est à formaliser dans le diagramme de classes.
- **Retirés par rapport à la version précédente** : l'extension UC38 → UC73 (UC38 reste dans les diagrammes 04 et 07) et l'association directe Responsable du pressoir – UC77 (décrite dans le scénario).
