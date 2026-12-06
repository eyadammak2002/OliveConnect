# --- Build (Angular, production) ---
FROM node:25-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# --- Run (Nginx sans privilèges, port 8080) ---
# Utilisé pour Kubernetes / tests locaux. Le déploiement Vercel actuel n'utilise PAS ce fichier.
FROM nginxinc/nginx-unprivileged:1.27-alpine
# Correctifs de sécurité des paquets Alpine publiés depuis la construction de l'image de base.
USER root
RUN apk upgrade --no-cache
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/oliveconnect-fe/browser /usr/share/nginx/html
EXPOSE 8080
USER 101
HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1
