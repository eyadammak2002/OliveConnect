# OliveConnect — Diagrammes de cas d'utilisation (analyse des besoins)

Ce dossier contient l'analyse des besoins du projet **OliveConnect**, sous forme de diagrammes de cas d'utilisation UML écrits en PlantUML, rendus au style « Enterprise Architect » académique. Chaque diagramme a :

- un fichier `.puml` : la source (acteurs, cas, relations) ;
- un fichier `.png` : le rendu, généré par `tools/render_uc_ea.py`, à insérer dans le rapport ;
- un fichier `.md` du même nom : l'image et sa légende « Figure N », puis l'explication (acteurs, relations justifiées, descriptions textuelles, traçabilité vers l'API Spring Boot et les tables Cassandra).

Source : cahier des charges `docs/specs/Projet_OliveConnect.pdf`.

## Index des diagrammes

| Figure | N° | Titre | Acteurs | Cas | Code | Explication |
|---|---|---|---|---|---|---|
| 1 | 00 | Diagramme global | 7 acteurs principaux + Utilisateur authentifié | 19 (G01, G05–G09, G11–G24) | [puml](00-diagramme-global.puml) | [md](00-diagramme-global.md) |
| 2 | 00b | Hiérarchie des acteurs | Utilisateur authentifié + 6 profils | 0 | [puml](00b-hierarchie-des-acteurs.puml) | [md](00b-hierarchie-des-acteurs.md) |
| 3 | 01 | Authentification et comptes | Visiteur, Utilisateur authentifié, Administrateur, Service de messagerie | 10 | [puml](01-authentification-et-comptes.puml) | [md](01-authentification-et-comptes.md) |
| 4 | 02 | Vergers et carte interactive | Visiteur, Agriculteur, Resp. collecte, Administrateur | 10 | [puml](02-vergers-et-carte-interactive.puml) | [md](02-vergers-et-carte-interactive.md) |
| 5 | 03 | Déclaration et gestion des récoltes | Agriculteur | 8 | [puml](03-declaration-et-gestion-des-recoltes.puml) | [md](03-declaration-et-gestion-des-recoltes.md) |
| 6 | 04 | Alertes terrain | Agriculteur, Resp. collecte, Resp. pressoir, Chef d'équipe, Service de diagnostic IA, Service météo / capteurs | 8 | [puml](04-alertes-terrain.puml) | [md](04-alertes-terrain.md) |
| 7 | 05 | Planification des tournées | Resp. collecte, Resp. logistique | 9 | [puml](05-planification-des-tournees.puml) | [md](05-planification-des-tournees.md) |
| 8 | 06 | Gestion des ressources | Resp. logistique, Resp. collecte | 7 | [puml](06-gestion-des-ressources.puml) | [md](06-gestion-des-ressources.md) |
| 9 | 07 | Suivi terrain (chef d'équipe) | Chef d'équipe, Resp. collecte, Administrateur | 8 | [puml](07-suivi-terrain-chef-equipe.puml) | [md](07-suivi-terrain-chef-equipe.md) |
| 10 | 08 | Réception au pressoir | Resp. pressoir, Administrateur, Système du pressoir | 8 | [puml](08-reception-au-pressoir.puml) | [md](08-reception-au-pressoir.md) |
| 11 | 09 | Tableau de bord des performances | Resp. collecte, Administrateur, Resp. pressoir | 6 | [puml](09-tableau-de-bord-performances.puml) | [md](09-tableau-de-bord-performances.md) |
| 12 | 10 | Import des données et supervision | Administrateur, Système du pressoir, Service météo / capteurs | 8 | [puml](10-import-donnees-et-supervision.puml) | [md](10-import-donnees-et-supervision.md) |

## Acteurs

Seuls les acteurs du cahier des charges (§I.4) et les quatre systèmes secondaires autorisés sont représentés.

| Acteur | Type | Rôle technique (`Role`) | Diagrammes |
|---|---|---|---|
| Visiteur | principal (non authentifié) | — | 00, 01, 02 |
| *Utilisateur authentifié* | principal **abstrait** (parent des 6 profils) | tous | 00b, 01 |
| Agriculteur | principal | `FARMER` | 00, 00b, 02, 03, 04 |
| Responsable de collecte | principal | `COLLECTION_MANAGER` | 00, 00b, 02, 04, 05, 06, 07, 09 |
| Chef d'équipe de récolte | principal | `TEAM_LEADER` | 00, 00b, 04, 07 |
| Responsable logistique | principal | `LOGISTICS_MANAGER` | 00, 00b, 05, 06 |
| Responsable du pressoir | principal | `MILL_MANAGER` | 00, 00b, 04, 08, 09 |
| Administrateur | principal | `ADMIN` | 00, 00b, 01, 02, 07, 08, 09, 10 |
| Service météo / capteurs | secondaire `<<système>>` (simulé) | — | 04, 10 |
| Système du pressoir | secondaire `<<système>>` (simulé) | — | 08, 10 |
| Service de messagerie | secondaire `<<système>>` | — | 01 |
| Service de diagnostic IA | secondaire `<<système>>` | — | 04 |

Les acteurs « Horloge / planificateur » et « Outil de supervision » de la version précédente ont été retirés : les déclenchements périodiques (`@Scheduled`) et la collecte des métriques sont des comportements internes, décrits dans les `.md` (règle RG-T5 et diagramme 10).

## Identifiants

Un même cas d'utilisation garde **le même identifiant et le même libellé** dans tous les diagrammes.

| Diagramme | Identifiants utilisés | Cas partagés |
|---|---|---|
| 00 | G01, G05 à G09, G11 à G24 (synthèse) ; G02, G03, G04, G10 retirés | — |
| 01 | UC01 à UC04, UC06 à UC11 | — |
| 02 | UC12 à UC21 | — |
| 03 | UC25 à UC31, UC33 | — |
| 04 | UC34 à UC40, UC42 | UC38 (aussi en 07) |
| 05 | UC43 à UC45, UC47 à UC49, UC51 à UC53 | — |
| 06 | UC54 à UC58, UC60, UC61 | — |
| 07 | UC63 à UC67, UC69, UC70 | UC38 (défini en 04) |
| 08 | UC72 à UC79 | — |
| 09 | UC80, UC83 à UC85, UC87, UC88 | — |
| 10 | UC90 à UC97 | — |

Identifiants retirés ou réservés, jamais réutilisés : UC05, UC22, UC23, UC24, UC32, UC41, UC46, UC50, UC59, UC62, UC68, UC71, UC81, UC82, UC86, UC89. Chaque `.md` précise, en section 7, ce que sont devenus ceux qu'il contenait.

**Règles de gestion** : RG-T1 à RG-T5 (transverses, diagramme 00), RG-H1 à RG-H3 (hiérarchie, diagramme 00b), puis RG01 à RG110, numérotées de façon continue sur tout le projet.

## Conventions de modélisation

- **Un seul rectangle** « OliveConnect » par diagramme, sans package. Pas de `title` ni de `note` : le titre devient la légende « Figure N » en première ligne du `.md`, et les explications sont dans le `.md`.
- **Au plus 6 acteurs, 10 cas et 3 relations `<<include>>`/`<<extend>>`** par diagramme. Exceptions : 00 et 00b (7 acteurs), inhérentes à leur objet.
- **Associations** acteur–cas : trait simple sans flèche. Acteurs principaux à gauche, acteurs secondaires `<<système>>` à droite.
- **Libellés** : verbe à l'infinitif + complément, 5 mots au maximum.
- **`<<include>>`** : comportement **toujours** exécuté ; flèche du cas de base vers le cas inclus.
- **`<<extend>>`** : comportement **optionnel ou conditionnel** ; flèche de l'extension vers le cas de base. La condition (point d'extension) est expliquée dans le `.md`.
- **Authentification** : modélisée uniquement dans le diagramme 01 (UC02). Ailleurs, c'est une **précondition** (RG-T1).
- **Généralisation des acteurs** : uniquement dans les diagrammes 00b et 01. Aucune généralisation entre cas d'utilisation.
- **Notifications** : comportement interne (RG-T5), décrit dans les postconditions, et non un cas d'utilisation.

## Générer les images

Les images du rapport sont produites par **`tools/render_uc_ea.py`**, et non par PlantUML. Le script lit chaque `.puml` (acteurs, stéréotype `<<système>>`, cas d'utilisation, rectangle système, associations, `<<include>>`, `<<extend>>`, généralisations) et écrit `NN-nom.png` (zoom 2,5, fond blanc) à côté du `.puml`.

```bash
python tools/render_uc_ea.py              # tous les diagrammes
python tools/render_uc_ea.py 04 07        # seulement ceux dont le nom contient 04 ou 07
```

- **Dépendances** : Python 3 avec Pillow (mesure du texte). Rendu PNG par `rsvg-convert`, sinon `cairosvg`, sinon Chrome / Edge en mode headless.
- **Style** : cadre UML avec onglet « uc *titre* », rectangle système avec nom en gras et ombre légère, ellipses crème en dégradé (#FFFFF4 → #F7EFC0, bordure #3A3A3A, ombre portée), bonhommes UML à tête dégradée, police Tahoma / Liberation Sans / Arial 14 px, associations en trait simple. Include et extend : trait pointillé, flèche ouverte, libellé en italique. Généralisation : triangle creux vers le parent.
- **Mise en page automatique** : cas principaux sur une colonne centrale, cas inclus ou d'extension sur une seconde colonne à droite, acteurs principaux à gauche, acteurs `<<système>>` à droite. Un acteur principal n'est placé à droite que si cela supprime des croisements. L'ordre est optimisé pour ne laisser aucun croisement ni aucun trait traversant une ellipse ou un acteur, avec au moins 140 px entre deux acteurs.
- Le titre de l'onglet vient du titre `# NN — …` du `.md`.

Les `.puml` restent compilables par PlantUML (aperçu rapide dans VS Code), mais ce rendu n'est pas celui du rapport.

> **StarUML** n'importe pas le PlantUML. Pour un rendu StarUML, reproduisez chaque diagramme à partir de son `.puml` : mêmes acteurs, mêmes identifiants, mêmes relations. Les `.md` restent valables tels quels.

## Écarts entre le cahier des charges et l'implémentation actuelle

Ces écarts sont relevés dans la section 7 de chaque fichier. Ils sont à traiter pour la **cohérence diagrammes ↔ classes ↔ NoSQL ↔ API** évaluée par le jury.

| Diagramme | Écart | Proposition |
|---|---|---|
| 04 | Pas de formulaire « signaler un problème » (pluie, ravageurs) avec géolocalisation ; la maturité passe par la modification du verger | Endpoints `POST /api/orchards/{id}/alerts` et `POST /api/orchards/{id}/maturity-reports` |
| 07 | `orchards.orchard_status` (`HARVESTING`) n'est jamais mis à jour par la tournée | Le mettre à jour dans `TourService.start` et `TourService.recordStopHarvest` |
| 07 | Supervision des collectes réservée à `ADMIN` | Ouvrir en lecture à `COLLECTION_MANAGER` |
| 05, 06 | Calendrier réservé au resp. collecte ; pas de calendrier **par ressource** | Ouvrir à `LOGISTICS_MANAGER` ; filtre `resourceId` ou table `tours_by_resource` |
| 09 | Délai demande → collecte et taux de remplissage moyen non agrégés | Ajouter ces deux indicateurs dans `AdminStatsService` |
| 10 | Import JSON/CSV des référentiels avec contrôle de conformité absent | `ImportController`, `ImportService`, tables `import_jobs` et `import_rejects_by_job` |
| 02, 10 | Pas d'entité `Parcelle` | À trancher : verger = parcelle, ou entité dédiée |

## Points à valider avec l'enseignant

1. L'authentification en précondition plutôt qu'en `<<include>>`.
2. Les systèmes secondaires Service de messagerie et Service de diagnostic IA, absents du §I.4 mais implémentés.
3. Le statut de UC11 (aide en ligne) : cas d'utilisation, ou exigence non fonctionnelle ?
4. Les 4 fonctionnalités minimum retenues (§II) : les diagrammes couvrent les 5 ; il faut indiquer dans le rapport lesquelles sont « choisies ».
