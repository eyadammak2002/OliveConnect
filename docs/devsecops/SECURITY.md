# SECURITY — Politique de sécurité du pipeline, exceptions et corrections

## 1. Ce qui bloque un build

Le **Security Quality Gate** (`security/quality_gate.py`, mode `enforce`) échoue si l'un de ces éléments est présent :

| Source | Bloquant |
|---|---|
| Trivy (dépendances, images) | vulnérabilité **HIGH ou CRITICAL corrigeable** (`--ignore-unfixed`) |
| Trivy (configuration) | mauvaise configuration HIGH/CRITICAL (Dockerfile, YAML) |
| Trivy (secrets) | tout secret détecté |
| Semgrep | résultat de sévérité ERROR |
| Rapport manquant | un rapport obligatoire absent = échec (jamais de « vert » par défaut) |

S'y ajoutent les tests unitaires et le Quality Gate SonarQube (voir `SONARQUBE.md`). Le mode `report` existe pour diagnostiquer, jamais par défaut.

## 2. Exceptions acceptées (`security/trivy/.trivyignore`)

Chaque exception a une **échéance** (`exp:`) : après cette date elle expire et le pipeline échoue de nouveau. Ne rien ajouter sans justification écrite.

| Cible | Identifiants | Justification | Échéance | Action de sortie |
|---|---|---|---|---|
| Angular 19.2.25 (frontend) | 7 CVE (`CVE-2026-54266` … `111752`) | Correctifs seulement dans Angular 20+ (montée majeure à planifier) | 2027-02-28 | Planifier et tester la migration Angular 20 |
| `websocket-driver` 0.7.5 (frontend) | `CVE-2026-140000`–`140005`, `144302`, `144303` | Dépendance transitive du serveur de développement ; **absente du bundle de production** (vérifié le 2026-12-06) | 2027-01-31 | Forcer 0.8.3 via `overrides` npm, après test de `ng serve` |
| `python-multipart` 0.0.20 (service IA) | `CVE-2026-24486`, `42561`, `53539` | Passer à 0.0.30 **redéploie le service IA sur Render** : validation du propriétaire requise | **2026-12-31** | Mettre à jour `oliveconnect-ai/requirements.txt` et tester sur Render |
| `oliveconnectBE/Dockerfile` (Render) | `AVD-DS-0002` (exécution en root) | Ce Dockerfile est utilisé par Render : conservé identique à `main`. La version durcie (`Dockerfile.hardened`) est construite et scannée par le pipeline | 2027-03-31 | Valider l'écriture dans `/app/.data` (disque persistant éventuel), puis faire pointer Render vers `Dockerfile.hardened` |

> **À traiter en priorité : l'exception `python-multipart` expire le 2026-12-31.** Passé cette date, le pipeline échouera tant que la dépendance n'est pas mise à jour.

## 3. Alertes Semgrep relues et supprimées dans le code

Trois alertes ont été analysées, corrigées ou durcies, puis justifiées par un `nosemgrep` placé juste avant la ligne visée. Elles sont listées à chaque exécution dans `reports/semgrep/semgrep.suppressed.json`.

| Fichier | Analyse | Mesure |
|---|---|---|
| `DiagnosisAiProcessManager.java` (`ProcessBuilder`) | Pas d'injection exploitable à distance : liste d'arguments (aucun shell), valeurs issues de la configuration du serveur, jamais d'une entrée utilisateur | Hôte d'écoute validé par liste blanche (sans `-` initial, ni espace ni caractère spécial), port borné 1–65535 ; 17 tests ; défaut corrigé : un port hors plage faisait lever une exception non gérée |
| `i18n.service.ts` (`lookup()`) | Pollution de prototype impossible (lecture seule) mais traversée trop permissive | Refus de `__proto__`, `constructor`, `prototype`, propriétés propres uniquement ; test dédié |
| `application.properties` (Actuator) | Exposition déjà limitée à `health,prometheus` ; `/prometheus` exige l'authentification Basic (`MonitoringSecurityConfig`) | `show-details` et `show-components` forcés à `never` ; 2 tests verrouillent la configuration |

La politique : un `nosemgrep` n'est admis qu'avec une explication écrite en commentaire et une revue ; il n'est jamais ajouté pour « faire passer » un build.

## 4. Secrets

- Aucun secret n'est stocké dans le dépôt, la documentation ou les journaux de CI ; les mots de passe de la pile éphémère sont aléatoires et masqués.
- `docker/.env.example` et `oliveconnectBE/.env.example` ne contiennent que des modèles.
- Fichiers sensibles retirés de l'index Git lors de l'audit (journaux JVM, données `.data/`, caches Python) : voir `AUDIT.md`. **L'historique Git conserve encore d'anciennes versions** (données personnelles, bundle de connexion Astra) : ne jamais rendre le dépôt public sans purge de l'historique et rotation des identifiants Astra.

## 5. Déploiements et production

Le pipeline ne déploie ni sur Render ni sur Vercel. Pour ne pas les casser : le `Dockerfile` de l'API est inchangé par rapport à `main` ; les Dockerfiles frontend et IA sont nouveaux et non utilisés par la production actuelle. Vercel bloque les commits d'auteurs hors de l'équipe du projet : la fusion dans `main` doit être faite par un compte autorisé.

## 6. Dette connue (non bloquante)

- 4 bugs SonarQube (fiabilité C) et couverture globale de 43 %.
- Le frontend appelle directement l'API Render, sans passer par la gateway (voir `AUDIT.md`).
- **En-têtes de sécurité du frontend absents** (constat ZAP réel du 2026-12-06 sur `https://olive-connect.vercel.app`, aucune alerte de risque élevé) : `Content-Security-Policy`, `X-Frame-Options`, `X-Content-Type-Options`, `Permissions-Policy`, COOP/COEP absents ; CORS `*` sur les fichiers statiques (réglage Vercel par défaut). Seul `Strict-Transport-Security` est présent. Correction possible dans `oliveconnectFE/vercel.json` (redéploie la production : accord préalable). La CSP doit d'abord être testée en mode « rapport seulement ».
- Scan ZAP de l'API Render peu parlant : l'API répond 401 sans connexion, le scan passif n'en voit que peu (1 remarque d'information).
- Une première exécution de ZAP visait l'URL de déploiement Vercel protégée par SSO (redirection vers la page de connexion) : résultat écarté, cible corrigée vers l'URL publique.
- Azure (ACR, AKS, Key Vault) et Kubernetes : non créés ; aucune ressource payante sans accord explicite.
