# JENKINS — Hébergement CI/CD en ligne (VM Azure for Students)

Objectif : Jenkins et SonarQube tournent **en ligne, sans votre PC**, et chaque `git push` sur GitHub déclenche le pipeline (webhook).

> **Choix d'hébergement** : Oracle Cloud Always Free (0 $) a été écarté car il exige une carte bancaire. Retenu : **VM Azure sur le crédit Azure for Students** (sans carte). Ce n'est **pas gratuit** : le crédit s'épuise (voir §5). Le code de `docker/` fonctionne aussi sur Oracle ARM64.

## 1. Architecture

```
GitHub ──push (webhook HTTPS)──▶ Caddy (80/443, TLS Let's Encrypt)
                                   ├─▶ Jenkins   (interne :8080)  ── docker.sock ──▶ conteneurs d'étape
                                   └─▶ SonarQube (interne :9000) ──▶ PostgreSQL (interne)
VM Azure Standard_B2as_v2 (2 vCPU, 8 Go) · Ubuntu 24.04 · x86_64 · identité managée système
```

Seuls les ports 80 et 443 sont publiés. SSH n'est ouvert que depuis votre IP.

| Fichier | Rôle |
|---|---|
| `docker/azure/create-vm.sh` | Crée la VM Azure (Cloud Shell) après confirmation du coût |
| `docker/vm-bootstrap.sh` | Prépare la VM (Docker, noyau, swap, pare-feu) |
| `docker/compose.yml`, `Caddyfile` | Pile Caddy + Jenkins + SonarQube Community Build + PostgreSQL |
| `docker/jenkins/` | Image Jenkins LTS (JDK 21), plugins, configuration JCasC |
| `docker/.env.example` | Modèle des variables (le vrai `.env` reste sur la VM) |

## 2. Ce qui a été vérifié, et ce qui ne l'a pas été

| Élément | Statut |
|---|---|
| Images (Jenkins, SonarQube, PostgreSQL, Caddy, Trivy, Semgrep, ZAP, Maven, Node, Python) disponibles en amd64 et arm64 | Vérifié |
| `compose.yml` et `Caddyfile` valides ; scripts shell sans erreur de syntaxe | Vérifié |
| Image Jenkins construite, plugins valides ; JCasC chargé : anonyme 403, admin 200, mauvais mot de passe 401, SonarQube configuré, 2 credentials et job multibranche créés | Vérifié sur un conteneur local jetable (supprimé) |
| Tarifs Azure | Lus dans le catalogue public `prices.azure.com` le 2026-12-06 |
| `create-vm.sh` (commandes `az`), `vm-bootstrap.sh` sur une vraie VM, démarrage de SonarQube, certificat HTTPS, webhook | **NON TESTÉ** : Azure CLI absent de ma machine et aucune VM créée |

## 3. Étapes pour vous

### 3.1 Obtenir Azure for Students (sans carte)
1. Allez sur [azure.microsoft.com/free/students](https://azure.microsoft.com/free/students/) et inscrivez-vous avec **l'e-mail de votre établissement**. Il faut être étudiant à temps plein ; selon la région, l'offre affichée peut différer (100 $ ou plus). Notez le montant exact affiché.
2. Ouvrez [portal.azure.com](https://portal.azure.com), puis **Cloud Shell** (icône `>_` en haut), mode **Bash**. Il n'y a rien à installer.

### 3.2 Créer la VM (après votre accord sur le coût, §5)
Dans Cloud Shell, récupérez le script (le dépôt doit être poussé sur GitHub) :
```bash
git clone https://github.com/<owner>/<repo>.git && cd <repo>/docker/azure
MY_IP=$(curl -s https://ifconfig.me) bash create-vm.sh
```
Le script affiche les ressources et le coût, puis **demande de taper `OUI`**. Sans cela, rien n'est créé. Il affiche ensuite l'IP et les deux noms de domaine à mettre dans `.env`.
- Si une région est refusée par votre abonnement étudiant : `LOCATION=northeurope MY_IP=... bash create-vm.sh`.
- Option : `AUTO_SHUTDOWN_UTC=2100` éteint la VM chaque soir (économise le crédit, mais le webhook ne fonctionne pas VM éteinte).

### 3.3 Jeton GitHub à permissions minimales
GitHub > Settings > Developer settings > *Fine-grained tokens* : limité à **ce seul dépôt**, **Contents : Read** et **Metadata : Read**, 90 jours. Il ira dans `.env` sur la VM, jamais dans Git, jamais dans un chat.

### 3.4 Installer la pile (sur la VM)
```bash
ssh azureuser@<IP>
git clone https://github.com/<owner>/<repo>.git && cd <repo>
sudo bash docker/vm-bootstrap.sh          # puis déconnexion/reconnexion SSH
cd docker && cp .env.example .env && nano .env
#  - JENKINS_DOMAIN / SONAR_DOMAIN : valeurs affichées par create-vm.sh
#  - DOCKER_GID : stat -c %g /var/run/docker.sock
#  - mots de passe : openssl rand -base64 24
docker compose up -d --build
```
Jenkins : `https://<JENKINS_DOMAIN>` (compte `admin`, mot de passe de `.env`). SonarQube : `https://<SONAR_DOMAIN>`. Si le dépôt est privé, le `git clone` demande le jeton GitHub.

### 3.5 Premier réglage de SonarQube
1. Connexion `admin` / `admin`, puis **changement immédiat du mot de passe**.
2. *My Account > Security* : créez un jeton d'analyse, mettez-le dans `.env` (`SONAR_TOKEN=`), puis `docker compose up -d`.

### 3.6 Webhook GitHub
Dépôt > Settings > Webhooks > *Add webhook* : **Payload URL** `https://<JENKINS_DOMAIN>/github-webhook/`, **Content type** `application/json`, **Events** *Push* et *Pull requests*.

### 3.7 Protection de la branche `main`
Dépôt > Settings > Branches : pull request obligatoire, statut Jenkins obligatoire, force-push interdit.

## 4. Risques et limites

- **Socket Docker** : Jenkins lance les étapes dans des conteneurs via `/var/run/docker.sock`, ce qui équivaut à root sur la VM. Mesures : HTTPS + authentification, inscription désactivée, SSH restreint à votre IP, et **ne pas construire les pull requests de forks**.
- **Mémoire** : 8 Go à partager entre Jenkins (3 Go max), SonarQube (3,5 Go max), PostgreSQL et les builds. Un swap de 4 Go est ajouté. Évitez deux builds en parallèle. C'est juste : si SonarQube est tué par manque de mémoire, passez à `Standard_B4as_v2` (16 Go, environ 2 fois plus cher).
- **SonarQube Community Build** : pas d'analyse de **branches** ni de **pull requests**. L'analyse SonarQube ne tourne que sur `main`. Semgrep et Trivy s'exécutent sur toutes les branches.
- **Identité Azure** : la VM a une identité managée système. En Phase 7, on lui donnera uniquement `AcrPush` sur le registre et les droits nécessaires sur AKS, **sans secret Azure** stocké dans Jenkins.
- **Domaine sslip.io** : service tiers gratuit. Pour la durée, prenez un nom de domaine à vous.
- **Sauvegarde** : aucune sauvegarde automatique de `/opt/jenkins/home` ni des volumes SonarQube.
- **Fin du crédit** : quand le crédit est épuisé, les ressources sont désactivées ; exportez ce qui compte avant.

## 5. Coût (tarifs publics Azure du 2026-12-06, région `francecentral`, USD)

| Ressource | Calcul | Mensuel |
|---|---|---|
| VM `Standard_B2as_v2` (Linux, 2 vCPU, 8 Go) | 0,0850 $/h × 730 h | **~62 $** |
| Disque Standard SSD E6 (64 Go) | 5,28 $/mois | ~5 $ |
| IP publique Standard statique | 0,005 $/h × 730 h | ~4 $ |
| Trafic sortant | non chiffré ici (faible attendu) | à vérifier |
| **Total, VM allumée 24 h/24** | | **~71 $/mois** |
| **VM éteinte** (`az vm deallocate`) | disque + IP | **~9 $/mois** |

Autres tailles relevées (Linux, par heure) : `Standard_B2s_v2` 0,0944 $ (8 Go) ; `Standard_B4as_v2` 0,1700 $ (16 Go) ; `Standard_B2s` 0,0472 $ (4 Go, **trop petit**). En `northeurope`, `Standard_B2as_v2` coûte 0,0816 $/h (~60 $/mois).

**Conséquence** : avec un crédit de 100 $, la VM allumée en continu dure environ **1,4 mois**. Pour durer plus longtemps, éteignez-la quand vous ne travaillez pas (environ 9 $/mois à l'arrêt). Les autres services Azure (ACR, AKS, Key Vault) seront chiffrés dans `COSTS.md` et **ne seront créés qu'avec votre accord explicite**.
