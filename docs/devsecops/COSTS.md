# COSTS — Coûts du pipeline DevSecOps

**Budget : 0 $ par mois. Aucune ressource payante n'est créée sans accord explicite, coûts présentés avant.**

## 1. Coûts actuels

| Élément | Coût | Remarque |
|---|---|---|
| GitHub Actions (dépôt privé) | 0 $ dans le quota du compte | ≈ 10 à 14 min par exécution ; surveiller le quota mensuel |
| Jenkins, SonarQube, Semgrep, Trivy, ZAP | 0 $ | Conteneurs éphémères sur la machine de la CI |
| Render (plan gratuit) | 0 $ | Mise en veille après inactivité (≈ 50 s de délai au réveil), 512 Mo de mémoire |
| Vercel | selon le plan de l'équipe | Non modifié par ce projet |
| Azure | **0 $ — rien n'est créé** | Pas d'abonnement ni de carte |

## 2. Pourquoi pas de SonarQube permanent

SonarQube a besoin de 2 à 3 Go de mémoire : l'offre gratuite de Render (512 Mo) ne suffit pas. Un serveur permanent suppose une machine payante (Azure ou autre), exclue tant qu'il n'y a ni abonnement ni accord.

**Option gratuite à étudier : SonarQube Cloud** (offre gratuite pour dépôts privés jusqu'à 50 000 lignes ; le projet en compte environ 43 600). Elle exige que le **propriétaire du dépôt** installe l'application GitHub de Sonar et crée le secret `SONAR_TOKEN` : non fait à ce jour.

## 3. Coûts potentiels si un abonnement Azure est obtenu (à valider avant toute création)

Ordres de grandeur **indicatifs, à vérifier sur le calculateur Azure avant tout engagement** :

| Ressource | Usage | Risque de coût |
|---|---|---|
| Azure Container Registry (Basic) | Stocker les 3 images | Faible, facturé au mois |
| VM pour Jenkins/SonarQube permanents | Remplacer la pile éphémère | **Le poste le plus cher** (de l'ordre de dizaines de dollars par mois) |
| AKS | Exécuter Kubernetes | Nœuds facturés en continu |
| Key Vault | Secrets | Très faible |

Règle : toute ressource est présentée avec son coût estimé, **créée seulement après accord écrit**, et supprimée si elle n'est plus utilisée.

## 4. Garde-fous

- Aucune étape Azure n'est exécutée : `PUSH_TO_ACR` et `DEPLOY_TO_AKS` valent `false` et exigent la branche `main`.
- Aucun identifiant Azure n'est stocké dans le dépôt ni dans Jenkins.
- Les artefacts de CI expirent après 14 jours.
