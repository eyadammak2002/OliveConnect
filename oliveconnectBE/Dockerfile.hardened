# --- Build ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
# Les tests sont exécutés par le pipeline Jenkins (stage « Backend Unit Tests »).
RUN mvn -q -B -DskipTests package

# --- Run ---
FROM eclipse-temurin:21-jre
WORKDIR /app

# Utilisateur non-root (UID/GID fixes, utiles pour Kubernetes runAsUser/fsGroup).
# /app lui appartient : l'application écrit ses fichiers dans ./.data (photos, pièces d'inscription).
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app \
 && mkdir -p /app/.data \
 && chown -R app:app /app

COPY --from=build --chown=app:app /app/target/*.jar app.jar

# Offre gratuite Render : 512 Mo de RAM
ENV JAVA_OPTS="-Xmx300m -Xss512k -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC"
EXPOSE 8080
USER 10001:10001

# /actuator/health est public (voir MonitoringSecurityConfig). PORT est injecté par Render ; 8080 par défaut.
# start-period large : le démarrage Spring + connexion Astra DB peut dépasser 60 s sur une petite instance.
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
  CMD curl -fsS "http://127.0.0.1:${PORT:-8080}/actuator/health" || exit 1

# exec : java devient le PID 1 et reçoit SIGTERM (arrêt propre).
CMD ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
