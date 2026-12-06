# ARCHITECTURE — Vue d'ensemble du pipeline DevSecOps

Tout est **en ligne, sans serveur à administrer, pour 0 $ par mois**. Rien ne tourne sur un poste local.

## 1. Schéma

```
Développeur ── git push / pull request vers main ──▶ GitHub (dépôt privé)
                                                         │
                                                         ▼
                         GitHub Actions : machine temporaire (Ubuntu, 2 CPU)
                          ├─ 1. démarre SonarQube (Docker Compose) + script d'amorçage
                          ├─ 2. démarre Jenkins (Docker)
                          ├─ 3. déclenche le job Jenkins « oliveconnect-ci » par l'API REST
                          │        └─ Jenkins exécute le Jenkinsfile
                          │             Phase 1 (parallèle) : Backend, Frontend, IA, Semgrep, Trivy secrets
                          │             Phase 2 (parallèle) : SonarQube + Quality Gate, Trivy fichiers,
                          │                                   construction des images puis Trivy images
                          │             Puis : Security Quality Gate (bloque si HIGH/CRITICAL corrigeable)
                          │             Optionnel : OWASP ZAP (passif) sur les URL publiques
                          ├─ 4. publie l'artefact « rapports-devsecops » (14 jours)
                          └─ 5. détruit toute la pile (SonarQube compris)

main + check « jenkins-pipeline » vert ──▶ Render (Auto-Deploy « After CI Checks Pass ») ──▶ API
main ──▶ Vercel ──▶ Frontend Angular
```

## 2. Rôle de chaque composant

| Composant | Rôle | Où il tourne | Configuration |
|---|---|---|---|
| GitHub Actions | Déclencheur et support gratuit | Machine GitHub temporaire | `.github/workflows/jenkins-ci.yml` |
| Jenkins | Orchestrateur obligatoire du projet | Conteneur, sur cette machine | `Jenkinsfile`, `docker/jenkins/` |
| SonarQube Community | Qualité, bugs, couverture, Quality Gate | Conteneur éphémère | `sonar-project.properties`, `ci/github-actions/start-sonarqube.sh` |
| Semgrep | Analyse statique de sécurité (SAST) | Conteneur lancé par Jenkins | étape `Semgrep` du Jenkinsfile |
| Trivy | Dépendances, configurations, secrets, images | Conteneur lancé par Jenkins | `security/trivy/.trivyignore`, étapes Trivy |
| OWASP ZAP | Scan **passif** des sites publics | Conteneur lancé par Jenkins | `security/zap/baseline.conf`, paramètre `ZAP_TARGETS` |
| Security Quality Gate | Verdict unique sur Trivy + Semgrep | Python, dans Jenkins | `security/quality_gate.py` |
| Docker | Construction des 3 images | Sur la machine de la CI | `Dockerfile` de chaque composant |

## 3. Les trois applications

| Application | Technologie | Production | Image du pipeline |
|---|---|---|---|
| `oliveconnectBE` | Spring Boot 4.2, Java 21, Maven | Render (Docker, `oliveconnectBE/Dockerfile`) | `Dockerfile.hardened` (utilisateur non-root, HEALTHCHECK) |
| `oliveconnectFE` | Angular 19 | Vercel | `Dockerfile` (Nginx sans privilèges) — non utilisé par la production |
| `oliveconnect-ai` | FastAPI, Python 3.11 | Render | `Dockerfile` (utilisateur non-root) |

Le `Dockerfile` de l'API utilisé par Render n'a **pas** été modifié : le pipeline construit une version durcie à part pour ne pas risquer la production.

## 4. Ce que le pipeline ne fait pas

- Il **ne déploie rien** lui-même sur Render ni Vercel : ce sont les plateformes qui déploient (voir `DEPLOYMENT.md`).
- Azure (registre, Kubernetes) : étapes écrites mais **désactivées**, aucune ressource créée (voir `COSTS.md`).
- SonarQube n'est pas permanent : il disparaît à la fin de chaque exécution ; les résultats restent dans l'artefact.

## 5. Principes de sécurité retenus

1. **Moindre privilège** : jetons à portée minimale, mots de passe de la pile générés aléatoirement et masqués, aucun secret dans le dépôt.
2. **Pas de déploiement sans CI vert** : Render attend le check `jenkins-pipeline`.
3. **Exceptions écrites et datées** : chaque exception Trivy porte une date d'expiration et une raison (voir `SECURITY.md`).
4. **Rien n'est caché** : les alertes Semgrep supprimées dans le code sont listées dans `reports/semgrep/semgrep.suppressed.json`.
