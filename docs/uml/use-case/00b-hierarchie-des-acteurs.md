![Figure 2 : Hiérarchie des acteurs du système OliveConnect](00b-hierarchie-des-acteurs.png)

Figure 2 : Hiérarchie des acteurs du système OliveConnect

# 00b — Hiérarchie des acteurs

## 1. Objectif du diagramme

Ce diagramme présente la **généralisation des acteurs**. Les six profils de la coopérative sont des spécialisations d'un même acteur abstrait, « Utilisateur authentifié ».

Il répond à deux exigences du cahier des charges :
- §III.1 Sécurité : « authentification et gestion des droits par profil » ;
- §V : « chaque utilisateur dispose d'un compte personnel lui permettant de se connecter selon son profil et ses droits d'accès ».

Le §I.4 demande aussi de compléter et justifier le tableau des acteurs. La généralisation n'apparaît que dans ce diagramme et dans le diagramme 01, où se trouvent les cas hérités (s'authentifier, gérer son profil).

## 2. Acteurs

| Acteur | Type | Rôle dans ce diagramme | Justification |
|---|---|---|---|
| *Utilisateur authentifié* | principal **abstrait** | Parent commun de tous les profils | Factorise les cas communs (UC02, UC03, UC11 du diagramme 01). Nom en italique : il n'est jamais instancié seul. |
| Agriculteur | principal | Spécialisation (`FARMER`) | §I.4 |
| Responsable de collecte | principal | Spécialisation (`COLLECTION_MANAGER`) | §I.4 |
| Chef d'équipe de récolte | principal | Spécialisation (`TEAM_LEADER`) | §I.4 |
| Responsable logistique | principal | Spécialisation (`LOGISTICS_MANAGER`) | §I.4 |
| Responsable du pressoir | principal | Spécialisation (`MILL_MANAGER`) | §I.4 |
| Administrateur | principal | Spécialisation (`ADMIN`) | §I.4 |

Le **Visiteur** n'apparaît pas dans ce diagramme : ce n'est pas un utilisateur authentifié. Il ne devient Agriculteur qu'au terme du processus d'inscription (diagramme 01), et non par héritage.

## 3. Liste des cas d'utilisation

Ce diagramme ne contient **aucun cas d'utilisation** : il ne représente que des relations entre acteurs. Les cas hérités par les six profils sont définis dans le diagramme 01 :

| ID | Cas d'utilisation hérité | Défini dans |
|---|---|---|
| UC02 | S'authentifier | 01 |
| UC03 | Gérer son profil | 01 |
| UC11 | Consulter l'aide en ligne | 01 |
| UC31 | Consulter ses notifications | 03 (porté par chaque profil) |

## 4. Relations et justification

- **Généralisation `Profil -up-|> Utilisateur authentifié`** (six relations). Chaque profil **est un** utilisateur authentifié. Il hérite de toutes ses associations et en ajoute de propres à son rôle. Sans cet acteur parent, les cas communs devraient être reliés six fois chacun.
- **Parent abstrait** : un compte a toujours exactement un rôle (`Role` est obligatoire dans `users`).
- **Pas de généralisation entre profils** : par exemple, l'Administrateur n'est pas un « super » Responsable de collecte. Ses droits élargis (gestion des ressources en secours, consultation des indicateurs globaux) sont modélisés par des associations explicites dans les diagrammes concernés.

## 5. Descriptions textuelles détaillées

Aucun cas d'utilisation propre. **Règles de gestion** associées à la hiérarchie :

- **RG-H1** : un compte possède exactement un profil parmi `ADMIN`, `FARMER`, `COLLECTION_MANAGER`, `TEAM_LEADER`, `LOGISTICS_MANAGER` et `MILL_MANAGER`.
- **RG-H2** : le profil est porté dans le jeton JWT. Chaque endpoint vérifie le rôle côté serveur (`@PreAuthorize`, `SecurityConfig`).
- **RG-H3** : un changement de profil par l'administrateur prend effet à la prochaine connexion et est journalisé.

## 6. Traçabilité vers l'implémentation

| Élément | Implémentation | Table Cassandra |
|---|---|---|
| Utilisateur authentifié | entité `User`, filtre `JwtAuthenticationFilter`, `JwtService` | `users`, `users_by_email` |
| Profils | énumération `Role` (6 valeurs), colonne `users.role` | `users` |
| Contrôle d'accès | `SecurityConfig` (règles par URL), `@PreAuthorize`, `ResourceRoles` | — |
| Données propres à l'agriculteur | entité `Farmer` | `farmers` |

## 7. Hypothèses et propositions

- **Sept acteurs** dans ce diagramme, soit un de plus que la limite de six. C'est inhérent à son objet : un parent et ses six spécialisations, tous issus du §I.4.
- Dans le diagramme de classes, la hiérarchie est représentée par **une seule classe `User` avec un attribut `role`**, et non par six sous-classes. Cette règle de transformation simplifie le schéma NoSQL : une seule table `users`.
