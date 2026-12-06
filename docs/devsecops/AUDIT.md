# AUDIT — OliveConnect (Phase 1 DevSecOps)

- **Date de l'audit** : 2026-12-06
- **Périmètre** : monorepo local, branche `main`, commit `ffab500` (167 commits)
- **Méthode** : lecture du code et des configurations, puis exécutions réelles sur un **export propre du `HEAD`** (`git archive`), c'est-à-dire ce que Jenkins verra après un checkout. Les fichiers non suivis (`venv/`, `.env`, logs locaux) sont exclus.
- **Règle** : seuls les résultats réellement obtenus sont indiqués. Ce qui n'a pas été exécuté est marqué **NON EXÉCUTÉ**.
- **Aucun secret n'est reproduit dans ce document.**

---

## 1. Résumé exécutif

| # | Constat | Gravité | Source |
|---|---|---|---|
| 1 | `.env.example` contient une valeur pour `METRICS_PASSWORD` qui ressemble à un vrai mot de passe (et non à un placeholder). | **Élevée** | lecture du fichier |
| 2 | Vulnérabilités de dépendances npm : **1 CRITICAL, 13 HIGH** (Trivy, `package-lock.json`). `npm audit` (prod) : 1 critical, 4 high, 4 moderate. | **Élevée** | Trivy + npm audit |
| 3 | Dépendance Python `python-multipart==0.0.20` : **3 HIGH**. | **Élevée** | Trivy |
| 4 | Dockerfile backend : conteneur exécuté en **root** (DS-0002), sans `HEALTHCHECK`. | Moyenne | Trivy + lecture |
| 5 | Des données personnelles sont versionnées : 9 images de diagnostic et 2 pièces d'inscription dans `oliveconnectBE/.data/`, alors que `.data/` est dans `.gitignore`. Elles ont été ajoutées avant la règle. | **Élevée** (RGPD) | `git ls-files` |
| 6 | Le bundle Astra DB (`secure-connect-connectolive.zip`, avec `identity.jks`, `cert.pfx`, `trustStore.jks`) est versionné dans `src/main/resources`. | **Élevée** | `git ls-files` + `unzip -l` |
| 7 | 45 fichiers `hs_err_pid*.log` et `replay_pid*.log` (crashs JVM) étaient versionnés, certains de plus de 1 Mo. | Moyenne | `git ls-files` |
| 8 | Le test `OliveconnectBeApplicationTests` **échoue** sans `JWT_SECRET` : 117 tests, 1 erreur. Le build CI échouera tant qu'il n'y a pas de profil de test. | Moyenne | `mvn test` |
| 9 | `activity-log.service.ts` appelle `http://localhost:8080` en dur, donc ne fonctionnera pas en production (Vercel). | Moyenne | lecture du code |
| 10 | Le frontend appelle **directement** `oliveconnect-api.onrender.com` et contourne le gateway Nginx. | Moyenne (architecture) | `api.config.ts` |
| 11 | Une adresse e-mail personnelle est la valeur par défaut de `spring.mail.username`. | Faible | `application.properties` |
| 12 | `app.seed.demo-data` vaut `true` par défaut : des données de démonstration sont insérées en production si la variable n'est pas surchargée. | Moyenne | `application.properties` |
| 13 | CORS autorise `https://*.vercel.app`, donc n'importe quel projet Vercel peut appeler l'API avec `allowCredentials` côté WebSocket. | Moyenne | `application.properties`, `SecurityConfig` |
| 14 | Aucune config CI/CD, aucun `render.yaml` et aucun Dockerfile pour le frontend et l'IA dans le dépôt. | Info | `git ls-files` |

**Secrets** : le scan Trivy `secret` des fichiers suivis au `HEAD` ne remonte **aucun** secret. Les points 1 et 6 sont des risques à traiter, pas des secrets détectés par Trivy. L'historique Git n'a **pas** été scanné (voir §9).

---

## 2. Structure du monorepo

| Composant | Technologie | Version relevée | Fichiers suivis |
|---|---|---|---|
| `oliveconnectBE` | Spring Boot, Java, Maven | Spring Boot **4.2.0**, Java **21** | 308 fichiers Java dans `src/main` |
| `oliveconnectFE` | Angular, npm | Angular **^19.0.0** (lockfile : 19.2.25), TypeScript ~5.6.2 | 265 fichiers dans `src/` |
| `oliveconnect-ai` | Python, FastAPI | Python **3.11.9** (`.python-version`), FastAPI 0.141.1 | `app.py`, `download_model.py`, 1 test |

Autres dossiers : `.github/modernize/java-upgrade/` (scripts d'outil, pas de workflow CI), `.claude/settings.local.json`, `oliveconnectBE/monitoring/` (dashboard Grafana et règles d'alerte Prometheus).

Outils présents sur la machine d'audit : Docker 29.7.2 (**démon arrêté**, donc aucun build d'image n'a été fait), Java 21, Maven 3.9.11, Node 20.19.2, npm 10.8.2, Python 3.11.9, Trivy 0.77.0. **Absents** : Semgrep, Azure CLI, Helm, Kustomize, sonar-scanner, `gh`.

## 3. Dépendances et versions

### Backend (`pom.xml`)
- Parent `spring-boot-starter-parent` 4.2.0 ; starters actuator, data-cassandra, security, mail, validation, webmvc, websocket ; JJWT 0.12.6 ; Micrometer Prometheus ; driver Cassandra metrics 4.19.4.
- `spring-boot-devtools` (scope runtime, optional) et Lombok sont présents. Devtools est exclu du jar exécutable par le plugin Spring Boot par défaut.
- Trivy (`pom.xml`) : **0 vulnérabilité HIGH/CRITICAL** relevée. La couverture des dépendances transitives n'est pas garantie par ce mode d'analyse ; une analyse sur le jar ou un SBOM Maven résolu sera ajoutée en Phase 6.

### Frontend (`package-lock.json`, Trivy HIGH/CRITICAL)
| Paquet | Version installée | Nb | Sévérité max | Versions corrigées |
|---|---|---|---|---|
| `@angular/common` | 19.2.25 | 3 | HIGH | 20.3.x / 21.2.x / 22.x |
| `@angular/compiler` | 19.2.25 | 1 | HIGH | idem |
| `@angular/core` | 19.2.25 | 2 | HIGH | idem |
| `@angular/router` | 19.2.25 | 2 | HIGH | idem |
| `websocket-driver` | 0.7.5 | 6 | **CRITICAL** (1) + HIGH (5) | 0.8.0 à 0.8.2 |

Aucun correctif n'est disponible dans la branche 19.x : il faut passer à Angular 20 ou plus. `websocket-driver` est transitif (probablement via `sockjs`/dev-server) ; à vérifier s'il est livré dans le bundle de production ou seulement en outillage de développement.

`npm audit --omit=dev` : 4 moderate, 4 high, 1 critical (9 au total).

### Service IA (`requirements.txt`, Trivy)
- `python-multipart==0.0.20` : CVE-2026-24486, CVE-2026-42561, CVE-2026-53539 (HIGH). Corrections : 0.0.22, 0.0.27 et 0.0.30 ; la version 0.0.30 corrige les trois.
- `fastapi==0.141.1`, `uvicorn==0.34.0`, `Pillow>=13.0,<14`, `inference-sdk==1.8.6` : aucun finding HIGH/CRITICAL.
- Seul `python-multipart` est épinglé strictement ; `Pillow` est borné par une plage. Il n'y a pas de fichier de verrouillage avec hashes.

## 4. Tests existants — résultats réels

| Composant | Commande | Résultat |
|---|---|---|
| Backend | `mvn -B -ntp test` | **117 tests : 116 OK, 1 erreur**. Échec : `OliveconnectBeApplicationTests` (chargement du contexte Spring), cause : `Could not resolve placeholder 'JWT_SECRET'`. **BUILD FAILURE.** Les 16 autres classes de test passent. |
| Frontend | `npm ci` puis `npx ng build` | `npm ci` : OK (963 paquets). `ng build` : **OK**, bundle initial 1,27 Mo brut (291,85 Ko transférés). 2 avertissements : `leaflet` et `sockjs-client` ne sont pas ESM. |
| Frontend | `ng test` (Karma) | **NON EXÉCUTÉ** (aucun Chrome détecté). 7 fichiers `.spec.ts` existent. |
| Service IA | `pytest tests` (venv locale) | **1 test, 1 réussi.** Il ne couvre que `image_types_allowed()`. L'endpoint `/api/analyze` n'a aucun test. |

Couverture de code : **non mesurée** (aucun JaCoCo dans le `pom.xml`, aucune config de couverture côté Python). SonarQube Coverage sera vide tant que ce n'est pas ajouté.

## 5. Docker

| Composant | État | Remarques |
|---|---|---|
| Backend | `Dockerfile` multi-stage (`maven:3.9-eclipse-temurin-21` puis `eclipse-temurin:21-jre`) | Utilisateur **root** (Trivy DS-0002) ; pas de `HEALTHCHECK` ; tags non épinglés par digest ; `-DskipTests` ; `JAVA_OPTS` calibré pour 512 Mo (Render gratuit). `.dockerignore` présent. |
| Frontend | **Aucun Dockerfile** | Déployé par Vercel. `vercel.json` ne contient qu'une règle de réécriture vers `/index.html` (routage SPA). |
| IA | **Aucun Dockerfile** | Le déploiement Render de `oliveconnect-ai-prod` n'est pas décrit dans le dépôt. |

Le démon Docker n'était pas démarré : le Dockerfile existant n'a **pas** été construit, et aucun scan d'image n'a été fait.

## 6. Déploiement : Render et Vercel

- Le dépôt ne contient **ni `render.yaml`, ni configuration Render**. La configuration des services (commande de build, variables, plan) se trouve donc uniquement dans les tableaux de bord Render, et n'a pas pu être auditée.
- URLs fournies par vous : API `oliveconnect-api.onrender.com`, gateway `oliveconnect-gateway.onrender.com`, IA `oliveconnect-ai-prod.onrender.com`, frontend Vercel `olive-connect-m0epvxzcz-ing-f21a.vercel.app`. Elles seront le périmètre ZAP autorisé (Phase 9). Je n'ai envoyé **aucune requête** vers elles pendant cet audit.
- Le gateway Nginx décrit dans votre message **n'est pas dans le dépôt**. Sa configuration (HSTS, rate limiting, blocage de `.env`, gzip, `proxy_cache`) n'a donc pas été vérifiée.
- **Écart avec l'architecture décrite** : `api.config.ts` fixe `PROD_API_URL = 'https://oliveconnect-api.onrender.com'`. En production, le navigateur appelle donc l'API directement et **contourne le gateway**, ce qui annule les règles de sécurité du gateway. Le point est à corriger ou à confirmer.
- Le backend démarre le service IA lui-même en local (`app.diagnosis.auto-start` vaut `true` par défaut, avec `ai-directory=../oliveconnect-ai`). En production, il faut vérifier que `DIAGNOSIS_AI_AUTO_START=false` et que `DIAGNOSIS_AI_URL` pointe vers le service IA Render.

## 7. Variables d'environnement et secrets

Variables attendues (noms uniquement) : `ASTRA_DB_TOKEN`, `ASTRA_DB_REGION`, `JWT_SECRET`, `ROBOFLOW_API_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`, `APP_BASE_URL`, `CORS_ALLOWED_ORIGINS`, `DIAGNOSIS_AI_URL`, `METRICS_USER`, `METRICS_PASSWORD`, plus des options (`SEED_DEMO_DATA`, `DIAGNOSIS_*`, `WEATHER_*`, `SEASON_*`).

À traiter (par ordre de priorité) :
1. **`METRICS_PASSWORD` dans `.env.example`** a l'aspect d'un vrai mot de passe. Si c'est le mot de passe réellement utilisé pour `/actuator/prometheus` (Grafana Cloud), il faut le **considérer comme compromis, le changer sur Render et dans Grafana**, puis remplacer la valeur du fichier par un placeholder. Il restera dans l'historique Git.
2. **Paramètres SMTP Brevo collés dans la conversation** : ils ne sont pas dans le dépôt et n'ont pas été recopiés ici. Le mot de passe SMTP (clé Brevo) ne doit jamais être mis dans Git. Il ira dans Key Vault ou dans les variables Jenkins, et dans Render.
3. **`secure-connect-connectolive.zip`** est versionné. Il contient des keystores. Même si le jeton Astra n'est pas dedans, les certificats client sont des identifiants. Il faut le sortir du dépôt et régénérer le bundle depuis Astra.
4. **`.data/`** : 11 fichiers à retirer de l'index (`git rm --cached`) ; ils contiennent des photos et des pièces d'identité potentielles.
5. `.gitignore` racine ne contient que `.env`. Il manque `hs_err_pid*.log`, `replay_pid*.log`, `**/node_modules`, `**/dist`, `**/.angular`, `**/venv`, `__pycache__`.
6. `.claude/settings.local.json` n'est pas versionné (correction d'une erreur de la première version de ce rapport) ; il est maintenant ignoré par `.gitignore`.
7. Un fichier `.env` local existe probablement (non suivi) : il n'a pas été lu.

## 8. Risques de sécurité applicatifs (revue de configuration, pas un pentest)

- **Authentification** : JWT 24 h, sessions sans état, BCrypt, CSRF désactivé (cohérent pour une API à jeton). `SecurityConfig` utilise des règles par rôle avec des `denyAll()` de repli sur plusieurs préfixes, ce qui est une bonne pratique.
- **Actuator** : une chaîne de sécurité dédiée protège `/actuator/**` avec Basic auth ; seul `/actuator/health` est public. Bon point. Elle exige `METRICS_USER` et `METRICS_PASSWORD` **sans valeur par défaut**, donc l'application ne démarre pas sans eux.
- **WebSocket** : `/ws/**` est en `permitAll()` au niveau HTTP ; l'authentification se fait via un intercepteur STOMP (`JwtStompChannelInterceptor`). À valider par un test dynamique.
- **CORS** : le motif `https://*.vercel.app` est large (voir constat 13). Il vaut mieux lister les domaines exacts du projet.
- **Service IA** : taille d'image limitée à 5 Mo, types MIME contrôlés, image validée par Pillow. En revanche, **aucune authentification** sur `/api/analyze` et `/health` : toute personne connaissant l'URL `oliveconnect-ai-prod.onrender.com` peut consommer le quota Roboflow. À protéger (jeton partagé ou réseau privé).
- **Téléversements** : les fichiers sont écrits sur disque (`./.data/...`) ; sur Render gratuit, ce disque est éphémère.
- **Transport** : HSTS, en-têtes de sécurité et limitation de débit dépendent du gateway Nginx, non vérifiable ici.

## 9. Limites de cet audit

- **Historique Git non scanné** : le scan de secrets sur l'ensemble des commits a été interrompu à votre demande et n'a pas été relancé. Aucune conclusion n'est donc possible sur d'anciens secrets.
- **Semgrep, SonarQube, ZAP, Docker build, scan d'image** : non exécutés (outils absents, ou démon Docker arrêté). Ils relèvent des phases suivantes.
- **Karma** (tests frontend) : non exécuté.
- **Render, Vercel, gateway Nginx, Grafana Cloud, Astra DB, Brevo** : consoles non consultées ; aucune requête réseau envoyée à vos URLs.
- **Trivy `pom.xml`** : couverture transitive incertaine (voir §3).
- Les trois premiers scans (`vuln`, `secret`, `misconfig`) ont été limités à `HIGH,CRITICAL`.

## 10. Reproduire les mesures

```bash
git archive HEAD | tar -x -C /tmp/checkout
trivy fs /tmp/checkout --scanners vuln,secret,misconfig --severity HIGH,CRITICAL --format json --output trivy-fs.json
(cd /tmp/checkout/oliveconnectBE && mvn -B -ntp test)
(cd /tmp/checkout/oliveconnectFE && npm ci && npx ng build && npm audit --omit=dev)
(cd oliveconnect-ai && python -m pytest tests)
```

## 11. Actions recommandées avant la Phase 2

À faire **avec votre accord**, car elles modifient le dépôt ou des services en production :

| Priorité | Action | Impact sur Render/Vercel |
|---|---|---|
| P1 | Changer `METRICS_PASSWORD` (Render + Grafana) et remplacer la valeur dans `.env.example` | À coordonner : l'ordre évite une coupure du scraping |
| P1 | Sortir du suivi `.data/`, `secure-connect-*.zip`, `hs_err*`, `replay_*` et compléter `.gitignore` | Aucun, mais le bundle Astra doit être monté autrement sur Render (secret file) avant de le retirer |
| P1 | Mettre à jour `python-multipart` vers 0.0.30 | Redéploiement du service IA |
| P2 | Ajouter un profil de test (`JWT_SECRET`, etc.) pour que `mvn test` passe en CI | Aucun |
| P2 | Planifier la montée Angular 19 vers 20 ou plus (correctifs HIGH/CRITICAL) | Redéploiement Vercel, à tester |
| P2 | Remplacer l'URL en dur dans `activity-log.service.ts` par `API_BASE_URL` | Redéploiement Vercel |
| P2 | Restreindre CORS et décider si le frontend doit passer par le gateway | Oui, à valider |
| P3 | Ajouter JaCoCo et la couverture Python pour SonarQube | Aucun |

---

## 12. Corrections appliquées après l'audit (2026-12-06)

Aucun commit n'a été fait : les changements sont dans le répertoire de travail, et les retraits du suivi sont indexés (`git rm --cached`). Les fichiers restent sur le disque local.

| Changement | Fichiers | Effet sur Render / Vercel |
|---|---|---|
| `.gitignore` complété (secrets, dumps JVM, `.data/`, `node_modules`, `dist`, `venv`, `__pycache__`, rapports) | `.gitignore` | Aucun |
| Retrait du suivi Git de 45 logs JVM, 11 fichiers de `.data/`, 2 `.pyc` | index Git | Aucun : `.data/` est déjà exclu de l'image par `.dockerignore` |
| `METRICS_PASSWORD` remplacé par un placeholder | `oliveconnectBE/.env.example` | Aucun : ce fichier n'est lu par aucun code. **Le mot de passe d'origine reste dans l'historique Git et doit être changé s'il est utilisé en production.** |
| Dockerfile backend : utilisateur non-root (UID 10001), `HEALTHCHECK`, `exec java` | `oliveconnectBE/Dockerfile` | **À vérifier au prochain déploiement Render** (voir ci-dessous) |
| Nouveaux Dockerfiles et `.dockerignore` (frontend + Nginx non privilégié, service IA) | `oliveconnectFE/`, `oliveconnect-ai/` | Aucun : Vercel et le runtime Python de Render ignorent ces fichiers |

**Non modifié volontairement** : `secure-connect-connectolive.zip` reste suivi (le backend l'embarque dans le jar), et `application.properties` (modification locale préexistante).

### Vérifications réelles (Docker 29.7.2, build local, rien poussé)
| Image | Résultat |
|---|---|
| `oliveconnect-fe` | Build OK. Conteneur lancé : utilisateur 101 ; `/healthz` = 200 ; `/` = 200 ; route profonde (SPA) = 200 ; asset absent = 404 ; en-têtes `nosniff`, `X-Frame-Options`, `Referrer-Policy` présents. |
| `oliveconnect-ai` | Build OK. Utilisateur 10001 ; FastAPI, Uvicorn, Pillow et python-multipart importables. **Démarrage complet NON TESTÉ** : il exige une clé Roboflow valide. |
| `oliveconnect-be` | Build OK (162,9 Mo). Utilisateur 10001, `/app/.data` inscriptible, JVM 21 démarrée en PID 1 sans erreur de permission. **Démarrage complet NON TESTÉ** : avec un jeton Astra factice, la connexion à la base échoue (`AuthenticationException`), comme attendu. `/actuator/health` n'a donc pas pu être interrogé. |
