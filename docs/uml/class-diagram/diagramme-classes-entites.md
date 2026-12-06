![Figure : Diagramme de classes des entités OliveConnect](diagramme-classes-entites.png)

Figure : Diagramme de classes des entités OliveConnect

# Diagramme de classes des entités — légende et conventions

| Fichier | Rôle |
|---|---|
| `diagramme-classes-entites.puml` | Source UML éditable (PlantUML), unique source du contenu |
| `diagramme-classes-entites.svg` | Version vectorielle |
| `diagramme-classes-entites.png` | Image haute résolution (6100 × 4150 px) pour le rapport |

Régénération : `python tools/render_class_diagram.py`. Le script lit le `.puml` et ne fixe que la mise en page. Il refuse de produire l'image si une relation du `.puml` n'a pas de tracé, ou si une classe déborde de son package. Il affiche aussi le nombre de croisements de relations et de traits qui traversent une classe (0 et 0 pour cette version).

## 1. Conventions graphiques

| Symbole | Signification |
|---|---|
| Pastille **C** (vert olive) | Classe : entité persistée dans Cassandra, ou classe Java |
| Pastille **A** (beige), nom en italique | Classe abstraite |
| Pastille **U**, stéréotype `«UDT»` | Type défini par l'utilisateur Cassandra, stocké *à l'intérieur* d'une autre ligne |
| Trait plein + triangle vide | Généralisation (héritage), triangle côté parent |
| Trait plein + losange plein | Composition : la partie est embarquée dans le tout, losange côté conteneur |
| Trait plein + flèche ouverte | Association orientée : la classe utilise une clé primaire composite |
| Trait pointillé + flèche ouverte | Dépendance : référence par identifiant UUID (pas de clé étrangère en NoSQL) |
| `1`, `0..1`, `0..*` | Cardinalités, placées à l'extrémité de la classe concernée |
| Texte en italique sur un trait | Nom de la relation |
| Package (onglet vert sauge) | Regroupement visuel par domaine fonctionnel, sans lien avec les packages Java |

Les **types techniques** ne sont pas traduits : `UUID`, `String`, `Boolean`, `Instant`, `LocalDate`, `Double`, `Integer`, `Map`. Les énumérations Java `UserRole`, `TourStatus`, `HarvestRequestType` et `HarvestRequestStatus` ne le sont pas non plus. Les types qui désignent une classe du diagramme (par exemple `clé : CléVerger`) suivent le nom traduit de cette classe.

## 2. Contenu (contrôle de fidélité)

| Élément | Nombre |
|---|---|
| Classes | 29, dont 1 abstraite et 3 «UDT» |
| Attributs | 87 |
| Relations | 32 : 2 généralisations, 6 compositions, 2 associations orientées, 22 dépendances |
| Cardinalités | 22 |
| Relations nommées | 25 |

## 3. Correspondance français ↔ noms d'origine (code source)

Les noms traduits servent à la documentation. Le code Java et les tables Cassandra gardent les noms d'origine, qui permettent de retrouver chaque élément dans le dépôt.

| Classe (FR) | Nom d'origine | Attributs traduits (FR → origine) |
|---|---|---|
| Utilisateur | User | courriel → email, nomComplet → fullName, rôle → role, actif → enabled |
| Agriculteur | Farmer | idUtilisateur → userId, téléphone → phone, adresse → address |
| Notification | Notification | idUtilisateur → userId, typeEntité → entityType, idEntité → entityId |
| DemandeInscription | RegistrationRequest | courriel → email, statut → status |
| JetonInvitation | InvitationToken | jeton → token, dateExpiration → expiresAt |
| Verger | Orchard | clé → key, nom → name, nomVariétéOlive → oliveVarietyName |
| CléVerger | OrchardKey | idAgriculteur → farmerId |
| VariétéOlive | OliveVariety | nom → name |
| Diagnostic | Diagnosis | idAgriculteur → farmerId, idVerger → orchardId, maladie → disease, confiance → confidence, dateCréation → createdAt |
| RésuméAlerte «UDT» | AlertSummary | idDiagnostic → diagnosisId, maladie → disease, dateCréation → createdAt |
| DemandeRécolte | HarvestRequest | clé → key, idVerger → orchardId, typeDemande → requestType, statut → status, datePréférée → preferredDate, quantitéEstiméeKg → estimatedQuantityKg, idTournée → tourId |
| CléDemandeRécolte | HarvestRequestKey | idAgriculteur → farmerId |
| Incident | Incident | idTournée → tourId, idDemande → requestId, priorité → priority, statut → status |
| Tournée | Tour | datePlanifiée → scheduledDate, statut → status, idChefÉquipe → teamLeaderId, idPressoir → pressoirId |
| ÉtapeTournée «UDT» | TourStop | idDemande → requestId, idVerger → orchardId, ordreÉtape → stopOrder, quantitéKg → quantityKg |
| Ressource | Resource | clé → key, statut → status |
| CléRessource | ResourceKey | catégorie → category |
| AttributsRessource | ResourceAttributes | attributs → attributes |
| InstantanéRessource «UDT» | ResourceSnapshot | idRessource → resourceId, catégorie → category, nomAffiché → displayName |
| Pressoir | Mill | nom → name, capacité → capacity, actif → active |
| RéceptionParTournée | ReceiptByTour | idTournée → tourId, idPressoir → millId, quantitéKg → quantityKg |
| RéceptionParPressoirJour | ReceiptByMillDay | clé → key, idTournée → tourId, quantitéKg → quantityKg |
| CléRéceptionPressoirJour | ReceiptByMillDayKey | idPressoir → millId, jourRéception → receiptDay |
| ÉvénementMétier (abstraite) | BusinessEventRecord | typeÉvénement → eventType, dateCréation → createdAt |
| ÉvénementMétierParJour | BusinessEventByDay | — |
| ÉvénementMétierParEntité | BusinessEventByEntity | — |
| RelevéMétéo | WeatherSnapshot | dateRelevé → recordedAt |
| AlerteMétéo | WeatherAlert | message (inchangé) |
| RecommandationAgricole | AgriculturalRecommendation | contenu → content |

Les attributs `id`, `latitude`, `longitude` et `message` sont identiques en français.

Les libellés de relations venant de noms d'attributs sont traduits de la même façon : `millId` → `idPressoir`, `tourId` → `idTournée`, `teamLeaderId` → `idChefÉquipe`, `requestId` → `idDemande`, `orchardId` → `idVerger`, `farmerId` → `idAgriculteur`, `userId` → `idUtilisateur`. Deux libellés changent davantage : « farmerId dans OrchardKey » devient « idAgriculteur dans CléVerger », et « stops embarqués » devient « étapes embarquées ».

## 4. Points de lecture de l'image source

- **Sens de « même UUID pour le pressoir »** : dans l'image source, la pointe de flèche de cette dépendance est peu lisible. Elle est modélisée de Pressoir vers Ressource, ce qui correspond au code : `PressoirLinkService` synchronise un `Mill` avec la `Resource` de catégorie PRESSOIR qui porte le même UUID.
- **Associations orientées vers les clés** (`Verger → CléVerger`, `DemandeRécolte → CléDemandeRécolte`) : dans la source, ces liens sont des traits pleins fléchés, sans losange. Ils restent des associations orientées et ne sont pas transformés en compositions.
- **Écarts avec le code** : ce diagramme reproduit fidèlement l'image fournie, qui est une vue simplifiée du modèle. Certains attributs diffèrent du code Java, par exemple `capacité` contre `dailyCapacityKg` / `availableCapacityKg` pour `Mill`, ou les colonnes de clé `receivedAt` / `receiptId` des réceptions et `scope` / `createdAt` des incidents, absentes de la vue simplifiée. Le modèle complet et conforme au code figure dans `docs/uml/class-diagram.puml`.
