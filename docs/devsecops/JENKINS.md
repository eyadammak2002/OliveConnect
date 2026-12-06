# JENKINS — CI/CD DevSecOps (mode retenu : Jenkins éphémère sur GitHub Actions)

Le pipeline est décrit par le [`Jenkinsfile`](../../Jenkinsfile). À chaque push sur `main` ou pull request vers `main`, GitHub Actions démarre une pile **temporaire** (Jenkins + SonarQube + PostgreSQL), lance le pipeline, conserve les rapports en artefact puis détruit la pile. Coût : 0 $ (quota GitHub Actions), aucune VM à administrer.

> **Historique du choix** : Oracle Cloud Always Free écarté (carte bancaire exigée) ; VM Azure for Students tentée mais aucun abonnement actif ; **retenu : Jenkins éphémère sur GitHub Actions**. L'option « VM permanente » reste décrite en annexe (non testée).

## 1. Fonctionnement

```
push / pull request vers main
  └─▶ .github/workflows/jenkins-ci.yml  (runner GitHub ubuntu, 2 vCPU / 7 Go + 8 Go de swap)
        1. checkout + branche locale « ci-checkout » (voir §4, leçon 1)
        2. préparation (espace disque, swap, caches, mots de passe aléatoires masqués)
        3. SonarQube + PostgreSQL           ci/github-actions/start-sonarqube.sh
        4. Jenkins (JCasC, job oliveconnect-ci)   docker/compose.ci.yml
        5. déclenchement par l'API REST + flux de la console   ci/github-actions/run-pipeline.sh
        6. upload des rapports (artefact « rapports-devsecops », 14 jours)
        7. destruction de la pile
```

Aucun secret n'est à créer : les mots de passe Jenkins/SonarQube sont générés à chaque exécution et masqués dans les journaux ; le jeton d'analyse SonarQube est créé à la volée. Le `GITHUB_TOKEN` fourni par GitHub suffit.

| Fichier | Rôle |
|---|---|
| `.github/workflows/jenkins-ci.yml` | Orchestration GitHub Actions (déclencheurs `push`/`pull_request` sur `main` hors docs/*.md, et `workflow_dispatch` avec `run_zap` et `security_gate_mode`) |
| `Jenkinsfile` | Pipeline déclaratif |
| `docker/compose.ci.yml` | Pile éphémère (sonarqube-db, sonarqube, jenkins) |
| `docker/jenkins/` | Image Jenkins LTS (JDK 21), `plugins.txt`, configuration JCasC (`casc/ci.yaml`) |
| `docker/ci/Dockerfile.node-chrome` | Image des tests frontend (Node + Chrome headless) |
| `ci/github-actions/*.sh` | Amorçage SonarQube, déclenchement du pipeline |

## 2. Étapes du pipeline

| # | Étape | Rôle | Bloque le build ? |
|---|---|---|---|
| 1 | Checkout | Récupère le commit testé, prépare les caches | oui |
| 2–4 | Backend Build / Unit Tests, Frontend Build / Tests, AI Build / Tests | Maven + JaCoCo, Karma (Chrome headless), pytest + couverture | oui |
| 5 | Semgrep | Analyse statique (règles `p/default`, `owasp-top-ten`, `java`, `typescript`, `javascript`, `python`, `secrets`) → JSON + SARIF | non (alimente SonarQube et le gate) |
| 6 | SonarQube Analysis | Analyse + import du SARIF filtré (voir SONARQUBE.md) | oui |
| 7 | SonarQube Quality Gate | Attend le résultat par webhook, exporte les rapports | oui (mode `enforce`) |
| 8 | Trivy Filesystem Scan | Dépendances (pom, package-lock, requirements) + mauvaises configurations | via le gate de sécurité |
| 9 | Trivy Secret Scan | Secrets dans le dépôt | via le gate de sécurité |
| 10 | Docker Build | 3 images (le backend est construit depuis `Dockerfile.hardened`) | oui |
| 11 | Trivy Image Scan | Vulnérabilités des 3 images | via le gate de sécurité |
| 12 | Security Quality Gate | `security/quality_gate.py` agrège Trivy + Semgrep | oui (mode `enforce`) |
| 13–14 | Push to ACR, Deploy to AKS | **Désactivés** (aucun Azure créé), réservés à `main` | — |
| 15 | OWASP ZAP Scan | Passif uniquement (`zap-baseline.py`), paramètre `RUN_ZAP` (désactivé par défaut), sur des URL autorisées | non ; **exécuté pour de vrai le 2026-12-06** (voir SECURITY.md §6) |
| 16 | Publish Reports | Rapports HTML, JUnit, archivage | — |

**Exécution en deux phases parallèles** (depuis la PR #51) : phase 1 = Backend, Frontend, IA, Semgrep, Trivy secrets ; phase 2 = SonarQube (analyse puis Quality Gate), Trivy fichiers, construction des images puis Trivy images. Mesure réelle : partie Jenkins **7 min 10 s** contre 6 min 44 s en séquentiel — **pas plus rapide**, car le serveur gratuit n'a que 2 processeurs. La structure est conservée (les dépendances sont explicites) ; un gain réel viendrait plutôt de la préparation avant Jenkins (libération d'espace ≈ 2 min, démarrage de SonarQube puis Jenkins ≈ 1 min 45 s).

Paramètres : `GIT_REF`, `BRANCH_NAME_OVERRIDE`, `SECURITY_GATE_MODE` (`enforce`/`report`), `SONAR_GATE_MODE`, `RUN_ZAP`, `ZAP_TARGETS`, `PUSH_TO_ACR`, `DEPLOY_TO_AKS`.

**Aucune étape ne déploie sur Render ni Vercel.** Ces déploiements restent déclenchés par les plateformes elles-mêmes à chaque modification de `main`.

## 3. État vérifié (exécution réelle du 2026-12-06)

Pull request #50, run n°6 de GitHub Actions (commit `13e037e`) : **succès**.

| Contrôle | Résultat |
|---|---|
| Tests backend | 149 sur 149 (`OliveconnectBeApplicationTests` exclu : exige un vrai JWT et Astra) |
| Tests frontend | 52 sur 52 |
| Quality Gate SonarQube | OK (sécurité A, fiabilité C, doublons 2 %) |
| Gate de sécurité | OK : 0 finding bloquant, 0 secret, 3 images sans vulnérabilité HIGH/CRITICAL corrigeable |
| ZAP, Push ACR, Deploy AKS | **non exécutés** (désactivés) |

## 4. Leçons du premier déploiement (pour ne pas les revivre)

1. **Pull request : commit introuvable.** GitHub teste un commit de fusion temporaire rattaché à aucune branche, et Jenkins ne clone que `refs/heads/*`. Correction : `git branch -f ci-checkout HEAD` dans le workflow.
2. **Trivy : HTTP 429.** Trivy résolvait le `pom.xml` via Maven Central, qui limite les runners partagés. Correction : `--offline-scan` + cache Maven monté en lecture seule.
3. **Webhook SonarQube → Jenkins refusé.** SonarQube 26.x refuse les adresses privées et la variable d'environnement `SONAR_VALIDATE_WEBHOOKS` n'est pas lue (le paramètre est `sonar.validateWebhooks`, en camelCase). Correction : réglage par l'API dans `start-sonarqube.sh`. Symptôme sinon : `waitForQualityGate` expire après 5 min et le build passe `ABORTED`.
4. **Alertes déjà justifiées réimportées par SonarQube.** Voir `SONARQUBE.md` (filtre du SARIF).
5. **Python absent du shell Jenkins.** Tout script Python s'exécute dans une image `python:3.11-slim`.
6. **Images de base périmées.** Les images construites appliquent `apk upgrade` / `apt-get upgrade`.

## 5. Risques et limites

- **Éphémère** : SonarQube est détruit à la fin ; seuls les JSON exportés (artefact, 14 jours) subsistent. Pas d'historique ni d'analyse par branche (SonarQube Community Build). Alternative : SonarQube Cloud (offre gratuite jusqu'à 50 000 lignes ; le projet en compte environ 43 600), à envisager après stabilisation.
- **Socket Docker** : Jenkins pilote Docker par `docker.sock`, équivalent à root sur le runner. Acceptable car le runner est jetable ; à ne pas reproduire tel quel sur une VM permanente partagée.
- **Quota** : un run dure environ 12 à 25 minutes. Le quota gratuit des dépôts privés est à vérifier dans *Settings → Billing* (les sources divergent).
- **Premier run lent** : les caches Maven/npm/Trivy démarrent vides.

## 6. Annexe — VM permanente (non testée)

`docker/compose.yml`, `Caddyfile`, `docker/azure/create-vm.sh`, `docker/vm-bootstrap.sh` et `docker/.env.example` décrivent une installation permanente (Caddy HTTPS + Jenkins + SonarQube sur une VM). **Rien de cela n'a été exécuté** : aucune VM créée, aucune ressource payante. À n'utiliser qu'après accord explicite sur les coûts (voir `COSTS.md` à venir). `docker/.env.example` ne sert qu'à ce mode : ne rien y renseigner pour le mode GitHub Actions.
