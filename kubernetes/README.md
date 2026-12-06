# Kubernetes — manifestes OliveConnect (Kustomize)

**Aucun cluster n'existe et rien n'est déployé par ces fichiers.** Ils décrivent comment faire tourner les trois applications ; ils sont validés automatiquement (voir « Ce qui est vérifié »). Les domaines `*.invalid` et le registre `registry.invalid` sont des **emplacements volontairement faux** à remplacer.

```
kubernetes/
  base/                 ce qui est commun : 3 déploiements + services, ingress, règles réseau
  overlays/
    dev/                namespace oliveconnect-dev
    staging/            namespace oliveconnect-staging
    prod/               namespace oliveconnect-prod (frontend à 2 répliques + PodDisruptionBudget)
```

## Sécurité intégrée
- Utilisateur non-root, `runAsNonRoot`, `seccomp: RuntimeDefault`, `allowPrivilegeEscalation: false`, capacités Linux retirées, système de fichiers en lecture seule (seuls `/tmp` et `/app/.data` sont inscriptibles).
- Namespaces en profil Pod Security **« restricted »**.
- Pas de jeton de compte de service monté dans les pods.
- **NetworkPolicy** : tout interdit par défaut ; DNS, contrôleur Ingress → frontend et backend, backend → IA, sorties Internet limitées (IA : HTTPS seulement).
- Limites de mémoire sur chaque conteneur.

## Secrets (jamais dans le dépôt)
Créer les deux secrets dans le namespace cible, avec les vraies valeurs, **hors du dépôt** :

```
kubectl -n oliveconnect-dev create secret generic oliveconnect-be-secrets \
  --from-literal=ASTRA_DB_TOKEN=... --from-literal=JWT_SECRET=... \
  --from-literal=MAIL_USERNAME=... --from-literal=MAIL_PASSWORD=... \
  --from-literal=METRICS_USER=... --from-literal=METRICS_PASSWORD=...
kubectl -n oliveconnect-dev create secret generic oliveconnect-ai-secrets \
  --from-literal=ROBOFLOW_API_KEY=...
```

Pour la production, préférer un gestionnaire de secrets (Azure Key Vault avec le pilote CSI, External Secrets…) plutôt que des secrets saisis à la main.

## Utiliser
```
kubectl kustomize kubernetes/overlays/dev            # afficher le résultat
kubectl apply -k kubernetes/overlays/dev             # appliquer (cluster requis)
```
La CI remplace le registre et l'étiquette des images (`registry.invalid/...:dev`) par les vraies.

## Ce qui est vérifié (workflow `kubernetes.yml`)
1. `kubectl kustomize` construit les trois overlays sans erreur.
2. `kubeconform` valide chaque ressource contre le schéma Kubernetes.
3. Trivy (`config`) ne signale aucune mauvaise configuration HIGH ou CRITICAL.
4. Un cluster **kind éphémère** reçoit l'overlay `dev` avec les vraies images : le **frontend doit devenir prêt**, et les conteneurs du **backend et de l'IA doivent démarrer** (sans erreur de configuration, de droits ou d'image).

## Ce qui n'est PAS vérifié
- Le backend et l'IA ne peuvent pas devenir « prêts » en CI : ils exigent une vraie base Astra DB et une vraie clé Roboflow, absentes de la CI (valeurs factices).
- Aucun déploiement sur un cluster réel (AKS ou autre) : pas d'abonnement.
- Les `NetworkPolicy` ne sont pas appliquées par le réseau par défaut de kind : leur effet réel n'est pas testé.
- Les limites de mémoire de l'IA (2 Gi) sont une estimation à mesurer.

## À prévoir avant une vraie production
- **Stockage persistant** : le backend écrit photos et pièces d'inscription dans `/app/.data` (volume éphémère ici). Il faut un volume persistant ou un stockage objet, et **ne pas dépasser une réplique** tant que ce n'est pas fait.
- **TLS** : activer la section `tls` de l'Ingress (cert-manager ou secret existant) et remplacer les domaines `*.invalid`.
- **Contrôleur Ingress NGINX** installé dans le namespace `ingress-nginx`, et un plugin réseau qui applique les `NetworkPolicy`.
- **Registre d'images** réel (Azure Container Registry) : les étapes `Push to ACR` / `Deploy to AKS` du Jenkinsfile restent désactivées (aucun Azure, voir `docs/devsecops/COSTS.md`).
