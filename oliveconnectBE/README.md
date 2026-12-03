# OliveConnect backend

## Local configuration

Spring Boot automatically reads `oliveconnectBE/.env` when started with
`oliveconnectBE` as its working directory. Create it once by copying
`.env.example` to `.env`, then set:

- `MAIL_USERNAME`: the SMTP account used to send invitations.
- `MAIL_PASSWORD`: its SMTP app password (for Gmail, use a Google App Password).
- `ASTRA_DB_TOKEN`: the Astra DB application token for the database in the bundled secure-connect file. Cassandra uses the literal username `token` and this value as its password.
- `JWT_SECRET`: a Base64-encoded random key of at least 32 bytes.
- `APP_BASE_URL`: the frontend URL; defaults to `http://localhost:4200`.

Keep `.env` local. It is ignored by Git and must never be committed. Each
developer needs their own local configuration; use a team-approved secret
manager to share credentials if a shared mail account is required.

Spring loads `oliveconnectBE/.env` when the backend's working directory is
`oliveconnectBE`. A process environment variable named `ASTRA_DB_TOKEN` can
also be used and takes precedence over the file. Do not rely on the repository
root `.env`; it may contain a token for a different database.

After creating `.env`, start the backend with `oliveconnectBE` as its working
directory. If Astra rejects authentication, verify that the token is current,
belongs to the database selected by `secure-connect-connectolive.zip`, and has
permissions to access that database.

## Prometheus and Grafana

The backend exposes Prometheus metrics at `/actuator/prometheus`. The endpoint
is protected by HTTP Basic authentication; configure `METRICS_USER` and
`METRICS_PASSWORD` as deployment secrets. Configure Grafana Cloud Prometheus
to scrape this endpoint with those credentials. Do not put credentials in the
dashboard or commit them to the repository.

Import `monitoring/grafana/oliveconnect-overview.json` into Grafana and select
the Prometheus data source during import. The dashboard includes target
availability, HTTP traffic and 5xx errors, request latency, JVM resources, and
Cassandra driver telemetry. All panels query live scraped metrics; they do not
contain sample or seeded values. Cassandra panels remain empty until the
metrics-enabled application version is deployed and real Cassandra requests
have been made.

## Demande d'adhésion agricole

1. Le visiteur soumet ses coordonnées, son statut de propriétaire/exploitant et
   les informations de son exploitation : localisation, superficie, vergers,
   variétés et nombre approximatif d'oliviers.
2. Un justificatif PDF, JPG ou PNG (5 Mo maximum) est obligatoire. Il est
   conservé hors de Cassandra dans le répertoire local `.data/registration-documents`
   (modifiable avec `REGISTRATION_DOCUMENTS_DIRECTORY`) et son téléchargement
   est réservé aux administrateurs.
3. La demande reste `PENDING` jusqu'à sa décision. L'administrateur peut examiner
   les informations et le justificatif, puis accepter ou refuser la demande.
4. L'acceptation crée un compte `FARMER` désactivé et conserve la demande pour
   l'historique. Le backend envoie l'invitation Gmail existante avec un lien
   permettant à l'agriculteur de choisir son mot de passe et d'activer son compte.

Les nouveaux champs sont conservés dans la table Cassandra
`registration_request_details`, sans modifier ni supprimer la table des demandes
existante. Le stockage local du justificatif convient au développement ; un
déploiement partagé doit utiliser un stockage de fichiers privé et persistant.
