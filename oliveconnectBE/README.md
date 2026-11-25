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

## Catalogue des variétés d'olivier

Les variétés sont conservées dans la table Cassandra `olive_varieties`.
`GET /api/olive-varieties/active` expose les variétés disponibles aux agriculteurs.
Les administrateurs gèrent le catalogue avec `GET /api/olive-varieties`,
`POST /api/olive-varieties` et `PUT /api/olive-varieties/{id}`. Une désactivation
masque une variété des nouvelles sélections sans supprimer son historique.
La création et la modification d'un verger reçoivent `oliveVarieties` comme
liste d'identifiants UUID. Le backend refuse les variétés absentes ou inactives.
Les valeurs historiques qui ne figurent plus dans le catalogue sont conservées
lors de la modification d'un verger. Au premier démarrage, les variétés
tunisiennes courantes sont ajoutées au catalogue si elles n'existent pas déjà.

## Profils agriculteurs

`GET /api/farmers/me` et `PUT /api/farmers/me` permettent à un agriculteur de
consulter et modifier sa fiche. Les administrateurs peuvent consulter les fiches
avec `GET /api/farmers` et les mettre à jour avec `GET/PUT /api/farmers/{id}`.
Les profils sont stockés dans `farmers`. Pour les adhérents existants, les
informations de `registration_request_details` servent de lecture de secours
jusqu'à leur première modification.

## Smart Orchard Map

Les endpoints authentifiés `GET /api/orchards/map`,
`GET /api/orchards/map/{id}`, `GET /api/orchards/map/statistics` et
`GET /api/orchards/map/search` alimentent la carte Leaflet. Un agriculteur ne
voit que ses oliveraies; l'administrateur et les rôles opérationnels voient les
données nécessaires à la carte. Les visiteurs restent limités aux informations
publiques exposées par `/api/public/orchards`; ils ne reçoivent ni coordonnées
GPS précises, ni identité d'agriculteur, ni statut opérationnel.

La carte réutilise le dernier statut non annulé d'une demande de récolte. Tant
qu'il n'existe pas d'entité `Alert` dans le module de récolte, les alertes
urgentes sont dérivées d'une maturité `URGENT` ou d'une demande de récolte
`URGENT`. Les vergers sans coordonnées sont affichés dans la liste mais ne
reçoivent pas de position approximative. Les fonds cartographiques utilisent
les tuiles OpenStreetMap; les déploiements manipulant des coordonnées sensibles
doivent valider ce fournisseur ou utiliser un service de tuiles auto-hébergé.

Les nouveaux vergers et les modifications doivent inclure une latitude et une
longitude valides. Depuis le formulaire, l'agriculteur peut saisir les
coordonnées ou les relever sur place avec le GPS du navigateur (permission
requise; HTTPS nécessaire en déploiement). La carte offre ensuite des liens
d'itinéraire Google Maps et Waze vers la position enregistrée. L'indication de
précision GPS est celle fournie par l'appareil et doit être vérifiée sur le
terrain avant d'envoyer une équipe.
