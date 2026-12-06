# DEPLOYMENT — Comment le code arrive en production

## 1. Chaîne actuelle (vérifiée)

```
pull request ──▶ CI (GitHub Actions + Jenkins) ──▶ fusion par un compte autorisé ──▶ main
main ──▶ CI sur main ──▶ si « jenkins-pipeline » est vert ──▶ Render déploie l'API
main ──▶ Vercel déploie le frontend
```

| Plateforme | Ce qu'elle déploie | Déclencheur | Réglage important |
|---|---|---|---|
| **Render** | API Spring Boot (Docker) | Auto-Deploy **« After CI Checks Pass »** | **Root Directory = `oliveconnectBE`** |
| **Vercel** | Frontend Angular | Chaque commit sur `main` | Équipe « ing » : les auteurs hors équipe sont bloqués |

### Test d'auto-déploiement (réel, 2026-12-06)
- Un commit **hors** de `oliveconnectBE/` (à la racine) n'a déclenché **aucun** déploiement : c'est le comportement normal de Render avec un Root Directory.
- Un commit **dans** `oliveconnectBE/`, après un CI vert, a déclenché un déploiement automatique (constaté par l'équipe dans Render → Events).

**Conséquence** : modifier le pipeline, la documentation ou le frontend ne redéploie **pas** l'API.

## 2. Règles à respecter

1. **Ne jamais pousser directement sur `main`** sans accord : passer par une pull request.
2. Fusionner avec **« Create a merge commit »** et un compte autorisé sur Vercel (sinon « Deployment was blocked »).
3. Le `Dockerfile` de `oliveconnectBE` doit rester celui qui sert à Render ; la version durcie est `Dockerfile.hardened`.
4. Un changement dans `oliveconnectBE/` **redéploie la production** : le relire avant fusion.
5. Les documents (`docs/**`, `*.md`) ne lancent pas la CI.

## 3. Vérifier un déploiement

- `https://oliveconnect-api.onrender.com/actuator/health` doit répondre `200` et `{"status":"UP"}`.
- `/actuator/prometheus` et `/actuator/env` doivent répondre `401` (non exposés sans authentification).
- Render → Events indique le commit déployé et le déclencheur.

## 4. Retour arrière

- **Render** : Deploys → choisir un déploiement précédent → *Rollback*.
- **Vercel** : Deployments → *Promote to Production* sur un déploiement précédent.
- **Code** : créer une pull request qui annule le commit (`git revert`), la fusionner comme ci-dessus.

## 5. Non réalisé (volontairement)

- Étape de déploiement pilotée par Jenkins (par exemple un *deploy hook* Render) : possible plus tard, désactivée par défaut, avec accord préalable, car Render déploie déjà seul après le CI.
- Azure Container Registry et AKS : étapes écrites mais désactivées, faute d'abonnement (voir `COSTS.md`).
- Kubernetes : manifestes non encore écrits.
