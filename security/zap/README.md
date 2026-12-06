# OWASP ZAP — périmètre autorisé

Seules les URLs OliveConnect sont scannées (paramètre `ZAP_TARGETS` du Jenkinsfile) :

- Frontend Vercel : `https://olive-connect-m0epvxzcz-ing-f21a.vercel.app`
- API Render : `https://oliveconnect-api.onrender.com`

Mode : **baseline passif** (`zap-baseline.py`) : exploration + règles passives, **aucune attaque active**.
Un scan actif n'est autorisé que sur un environnement de test dédié (Kubernetes development), jamais sur Render/Vercel.
