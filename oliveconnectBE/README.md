# OliveConnect backend

## Local configuration

Spring Boot automatically reads `oliveconnectBE/.env` when started with
`oliveconnectBE` as its working directory. Create it once by copying
`.env.example` to `.env`, then set:

- `MAIL_USERNAME`: the SMTP account used to send invitations.
- `MAIL_PASSWORD`: its SMTP app password (for Gmail, use a Google App Password).
- `JWT_SECRET`: a Base64-encoded random key of at least 32 bytes.
- `APP_BASE_URL`: the frontend URL; defaults to `http://localhost:4200`.

Keep `.env` local. It is ignored by Git and must never be committed. Each
developer needs their own local configuration; use a team-approved secret
manager to share credentials if a shared mail account is required.

After creating `.env`, start the backend normally from the IDE. No environment
commands are needed for subsequent starts.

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
