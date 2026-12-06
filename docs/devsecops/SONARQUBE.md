# SONARQUBE — Configuration, Quality Gate et lecture des résultats

Édition : **SonarQube Community Build** (26.12), éphémère, créée à chaque exécution par `ci/github-actions/start-sonarqube.sh`. Projet : `oliveconnect` ([`sonar-project.properties`](../../sonar-project.properties)).

## 1. Ce qui est analysé

| Composant | Sources | Rapports de couverture |
|---|---|---|
| Backend (Java 21, Spring Boot) | `oliveconnectBE/src/main/java` | JaCoCo XML |
| Frontend (Angular 19) | `oliveconnectFE/src` | `coverage/lcov.info` |
| IA (FastAPI) | `oliveconnect-ai/*.py` | `coverage.xml` (chemins corrigés par `sed` dans l'étape de tests) |

Semgrep s'exécute **avant** SonarQube : son SARIF est importé comme « issues externes » (`sonar.sarifReportPaths`).

## 2. Quality Gate « OliveConnect » (seuil B depuis la correction des 4 bugs)

Défini dans `start-sonarqube.sh`. Notes SonarQube : 1 = A, 2 = B, 3 = C, 4 = D, 5 = E. « GT 2 » = échec si la note est **pire que B**.

| Condition | Seuil d'échec |
|---|---|
| Note de fiabilité (bugs) | pire que B |
| **Note de sécurité (vulnérabilités)** | pire que B |
| Densité de lignes dupliquées | > 20 % |

**Décision (2026-12-06)** : seuil C en phase 1 pour ne pas bloquer systématiquement les builds sur la dette existante, **sans cesser de corriger les vulnérabilités**. Le gate de **sécurité** (Trivy + Semgrep, voir `SECURITY.md`) reste, lui, strict : toute vulnérabilité HIGH/CRITICAL corrigeable bloque.

**Resserrement fait** : seuil C en phase 1, passé à B (« GT 2 ») après correction des 4 bugs (PR #55 : fiabilité A, sécurité A, 0 bug, 0 vulnérabilité mesurés). Prochaine étape possible : une condition de couverture sur le code nouveau (la couverture globale est de 43 %).

## 3. Résultat de référence (run n°6, 2026-12-06)

Gate **OK**. Vulnérabilités 0 (sécurité A) ; bugs 4 (fiabilité C) ; « code smells » 4 (maintenabilité A) ; doublons 2,0 % ; couverture 43,3 % ; environ 43 600 lignes.

Bugs ouverts (à corriger avant de passer à B) : `S6218` (tableaux dans `RegistrationDocumentDownload` et `TourPlanningServiceImpl`), `S9351` (`BigDecimal.equals` dans `BusinessEventTracker`), `S9383` (promesse non attendue dans `auth.interceptor.ts`).

## 4. Pièges rencontrés

1. **Webhook vers Jenkins refusé.** `waitForQualityGate` exige un webhook SonarQube → Jenkins. SonarQube 26.x refuse les adresses privées ; le paramètre `sonar.validateWebhooks` (camelCase) n'est pas réglable par variable d'environnement : le script le désactive par l'API. Vérifié avec une vraie analyse et un faux Jenkins (`status=SUCCESS`).
2. **Alertes supprimées dans le code réimportées.** Une alerte relue et justifiée par un commentaire `nosemgrep` n'est plus signalée par Semgrep, mais le SARIF la conserve avec `suppressions: inSource` et SonarQube **ignore cette marque**. `security/semgrep/filter_sarif.py` retire ces résultats avant l'import et les liste dans `reports/semgrep/semgrep.suppressed.json` (audit). Seules les suppressions écrites dans le code (visibles en revue) sont retirées ; une alerte nouvelle sans `nosemgrep` reste comptée.
3. **Mot de passe et jeton.** Le mot de passe admin est aléatoire et masqué ; le jeton d'analyse (`GLOBAL_ANALYSIS_TOKEN`) peut lire les mesures mais pas administrer.
4. **Pas d'analyse par branche ni par pull request** en Community Build : l'instance éphémère analyse toujours l'état complet du commit testé.

## 5. Lire les résultats

Chaque exécution publie l'artefact `rapports-devsecops` (14 jours) : `reports/sonar/{measures,quality-gate,issues}.json`, `reports/semgrep/*`, `reports/trivy/*`, `reports/security/security-gate.json`. SonarQube lui-même n'existe plus après le run ; pour une consultation permanente, voir l'option SonarQube Cloud dans `JENKINS.md` §5.
