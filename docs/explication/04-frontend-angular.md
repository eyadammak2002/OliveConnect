# 04 — Le frontend Angular

## 1. Qu'est-ce qu'Angular ?

**Angular** est un framework de Google pour construire des **applications web d'une seule page** (*SPA, Single Page Application*) : le navigateur charge une seule page HTML, puis Angular change l'affichage sans recharger la page, en appelant l'API du backend en arrière-plan.

Le frontend est dans `oliveconnectFE/`, écrit en **TypeScript** (JavaScript avec des types) avec **Angular 19**.

## 2. Démarrage de l'application

```mermaid
flowchart LR
    I["index.html<br/>contient la balise app-root"] --> M["main.ts<br/>bootstrapApplication(...)"]
    M --> CFG["app.config.ts<br/>routeur, HttpClient + intercepteur, langue"]
    M --> R["AppComponent<br/>(app-root) : barre de navigation + router-outlet"]
    CFG --> RT["app.routes.ts<br/>URL → page"]
    R --> P["page affichée selon l'URL"]
```

**Comment lire ce schéma :** le navigateur ouvre `index.html`, qui lance `main.ts`. Ce dernier démarre le composant racine avec la configuration globale ; le routeur choisit ensuite quelle page afficher dans le `<router-outlet>`.

[main.ts](../../oliveconnectFE/src/main.ts) :

```ts
bootstrapApplication(AppComponent, appConfig)
  .catch((err) => console.error(err));
```

[app.config.ts](../../oliveconnectFE/src/app/app.config.ts) :

```ts
export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes),                                   // le routage
    provideHttpClient(withInterceptors([authInterceptor])),  // HttpClient + ajout auto du JWT
    provideAppInitializer(() => loadLanguage(lang())),       // charge la langue avant l'affichage
  ],
};
```

## 3. Arborescence

```text
oliveconnectFE/
├── angular.json          configuration du build (entrée main.ts, styles, remplacement des environments)
├── package.json          dépendances npm et scripts (npm start = ng serve)
├── nginx.conf, Dockerfile, vercel.json   déploiement
├── api/meteo.js          petite fonction serverless pour Vercel
└── src/
    ├── index.html, main.ts, styles.css
    ├── environments/     URL du backend (dev / prod)
    ├── image/            images (fond, logos)
    └── app/
        ├── app.component.*   composant racine (menu, en-tête, notifications)
        ├── app.config.ts     configuration globale
        ├── app.routes.ts     table de routage
        ├── api.config.ts     calcul de l'URL du backend selon l'adresse du site
        ├── models/       (25) interfaces TypeScript = forme des données JSON (≈ DTO côté front)
        ├── services/     (29) appels HTTP + garde + intercepteur + WebSocket
        ├── components/   composants réutilisables (sélecteur de position sur carte, carte Leaflet)
        ├── pages/        (≈ 25 dossiers) une page = un écran de l'application
        └── i18n/         traduction français / anglais (dictionnaires JSON + pipes)
```

| Dossier | Rôle | Exemple |
|---|---|---|
| `models/` | Décrit la forme des objets JSON reçus/envoyés | `harvest-request.model.ts` : `interface HarvestRequest { id: string; status: HarvestRequestStatus; ... }` |
| `services/` | Parle au backend (HttpClient), partage un état | `harvest-request.service.ts`, `auth.service.ts` |
| `pages/` | Les écrans | `pages/harvest-requests/harvest-requests-page.ts` |
| `components/` | Morceaux d'écran réutilisables | `location-picker` (choisir un point sur la carte) |
| `i18n/` | Traductions | `i18n/fr/requests.json`, pipe `t` |
| `environments/` | Paramètres selon l'environnement | `environment.ts` → `apiUrl: 'http://localhost:8080'` |

## 4. Les concepts Angular, avec le code du projet

### 4.1 Composant

Un **composant** est un morceau d'interface : une classe TypeScript (la logique) + un **template** HTML (l'affichage) + du CSS. Exemple : [harvest-requests-page.ts](../../oliveconnectFE/src/app/pages/harvest-requests/harvest-requests-page.ts)

```ts
@Component({
  selector: 'app-harvest-requests-page',            // nom de la balise HTML
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, ReactiveFormsModule],
  templateUrl: './harvest-requests-page.html',      // le template
  styleUrl: './harvest-requests-page.css',          // le style
})
export class HarvestRequestsPage implements OnInit { ... }
```

### 4.2 Module ou standalone ?

Les anciennes versions d'Angular regroupaient les composants dans des **`NgModule`**. Depuis Angular 15+, les composants peuvent être **standalone** (autonomes) : chacun déclare lui-même ce qu'il utilise dans `imports: [...]`.

👉 **OliveConnect est 100 % standalone** : il n'y a **aucun `@NgModule`** dans le projet. Le démarrage se fait avec `bootstrapApplication` au lieu de `platformBrowserDynamic().bootstrapModule(AppModule)`.

### 4.3 Template et data binding

Le **template** est le HTML du composant, enrichi d'une syntaxe Angular. Le **data binding** (liaison de données) relie la classe et l'affichage :

| Syntaxe | Nom | Sens | Exemple réel |
|---|---|---|---|
| `{{ valeur }}` | Interpolation | Afficher une valeur | `{{ 'requests.accept' \| t }}` |
| `[propriete]="expr"` | Property binding | Classe → HTML | `[disabled]="form.invalid \|\| saving()"` |
| `(evenement)="methode()"` | Event binding | HTML → classe | `(click)="approveRequest(request)"` |
| `[(ngModel)]="x"` | Two-way binding | Dans les deux sens | utilisé 12 fois (formulaires simples) |

Le projet utilise la **nouvelle syntaxe de contrôle** d'Angular 17+ : `@if` (528 fois), `@for` (225 fois), `@switch` (13 fois), au lieu des anciennes directives `*ngIf` / `*ngFor`.

```html
@for (request of filteredRequests(); track request.id) {
  ...
  <button type="button" class="text-button" (click)="approveRequest(request)">{{ 'requests.accept' | t }}</button>
}
```

### 4.4 Signals (état réactif)

Un **signal** est une variable « observable » : quand sa valeur change, Angular met à jour automatiquement l'affichage qui l'utilise. C'est la façon moderne (Angular 16+) de gérer l'état ; le projet l'utilise partout (`signal` ≈ 345 fois, `computed` ≈ 266 fois).

```ts
readonly requests = signal<HarvestRequest[]>([]);          // un état modifiable
readonly loading = signal(true);
readonly isManager = computed(() =>                         // une valeur dérivée, recalculée seule
    this.authService.currentUser()?.role === 'COLLECTION_MANAGER');
...
this.requests.set(requests);                               // modifier → l'écran se met à jour
```

### 4.5 Service et injection de dépendances

Un **service** est une classe qui contient une logique partagée (souvent les appels HTTP). On le marque `@Injectable({ providedIn: 'root' })` : Angular en crée **une seule instance** pour toute l'application (singleton), comme un bean Spring.

On le récupère dans un composant par **injection** :

```ts
private readonly service = inject(HarvestRequestService);   // style moderne (fonction inject)
```

ou par constructeur (style classique, utilisé dans `BenneService`) :

```ts
constructor(private http: HttpClient) {}
```

> C'est la même idée que l'injection de dépendances de Spring : le composant ne fait pas `new HarvestRequestService()`, Angular le lui fournit.

### 4.6 HttpClient et Observable / RxJS

**HttpClient** est le service Angular qui fait les requêtes HTTP. Il renvoie un **Observable** (bibliothèque **RxJS**) : un « flux » de données qui arrivera **plus tard** (la requête est asynchrone).

> Analogie : un Observable, c'est un **abonnement à un journal**. Tant qu'on ne s'abonne pas (`subscribe`), rien n'arrive. Quand le journal (la réponse) arrive, la fonction `next` est appelée ; s'il y a un problème, c'est `error`.

[harvest-request.service.ts](../../oliveconnectFE/src/app/services/harvest-request.service.ts) :

```ts
@Injectable({ providedIn: 'root' })
export class HarvestRequestService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiUrl + '/api/harvest-requests';

  create(request: HarvestRequestSubmission): Observable<HarvestRequest> {
    return this.http.post<HarvestRequest>(this.apiUrl, request);
  }
}
```

Et dans le composant :

```ts
operation.pipe(finalize(() => this.saving.set(false))).subscribe({
  next: () => { this.success.set('requests.sent'); this.load(); },
  error: (error) => this.showError(error),
});
```

`pipe(...)` applique des **opérateurs RxJS** au flux ; `finalize` s'exécute à la fin, succès ou erreur.

### 4.7 Routing

Le **routeur** associe une URL à une page. [app.routes.ts](../../oliveconnectFE/src/app/app.routes.ts) :

```ts
{ path: 'harvest-requests', component: HarvestRequestsPage,
  canActivate: [authGuard], data: { roles: ['FARMER', 'COLLECTION_MANAGER'] } },
{ path: 'weather', loadComponent: () => import('./pages/weather/weather-page').then((m) => m.WeatherPage),
  canActivate: [authGuard], data: { roles: ['FARMER'] } },
{ path: 'resources', loadChildren: () => import('./pages/resources/resources.routes').then((m) => m.RESOURCES_ROUTES), ... },
{ path: '**', redirectTo: 'login' },
```

- `component` : la page est chargée tout de suite.
- `loadComponent` / `loadChildren` : **chargement paresseux** (*lazy loading*) — le code de la page n'est téléchargé que si l'utilisateur y va. Plus rapide au démarrage.
- `data: { roles: [...] }` : les rôles autorisés, lus par le guard.
- `'**'` : toute URL inconnue renvoie vers `/login`.

Deux groupes de routes enfants : `resources.routes.ts` (ouvriers, tracteurs, bennes, matériel) et `team-leader.routes.ts` (espace du chef d'équipe, avec un layout commun).

### 4.8 Guard

Un **guard** (garde) décide si l'utilisateur **peut entrer** sur une route. [auth.guard.ts](../../oliveconnectFE/src/app/services/auth.guard.ts) :

```ts
export const authGuard: CanActivateFn = (route) => {
  const authService = inject(AuthService);
  const router = inject(Router);
  return authService.ensureAuthenticated().pipe(
    map((user) => {
      if (!user) return router.createUrlTree(['/login']);                 // pas connecté → login
      const allowedRoles = route.data['roles'] as Role[] | undefined;
      if (!allowedRoles || allowedRoles.includes(user.role)) return true; // rôle autorisé → OK
      return router.createUrlTree([roleHomeRoute(user.role)]);           // sinon → sa page d'accueil
    }),
    catchError(() => of(router.createUrlTree(['/login']))),
  );
};
```

> ⚠️ Le guard n'est qu'un **confort d'affichage** : un utilisateur malin peut le contourner dans son navigateur. La **vraie** sécurité est côté backend (Spring Security). Le projet a bien les deux.

### 4.9 Interceptor

Un **intercepteur** HTTP modifie **toutes** les requêtes sortantes (ou les réponses). [auth.interceptor.ts](../../oliveconnectFE/src/app/services/auth.interceptor.ts) ajoute le jeton et la langue, et déconnecte l'utilisateur si le serveur répond `401` :

```ts
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const token = authService.token;
  const headers: Record<string, string> = { 'Accept-Language': lang() };
  if (token && !isPublicAuthRequest) headers['Authorization'] = `Bearer ${token}`;
  return next(request.clone({ setHeaders: headers })).pipe(
    catchError((error) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !isLoginRequest) {
        authService.logout();
        router.navigate(['/login']);
      }
      return throwError(() => error);
    }),
  );
};
```

> Analogie : l'intercepteur est le **service courrier** de l'entreprise : il colle automatiquement le badge (JWT) sur chaque enveloppe avant l'envoi.

### 4.10 Formulaires

Le projet utilise surtout les **formulaires réactifs** (*Reactive Forms*) : le formulaire est décrit **dans la classe** avec ses règles, et relié au HTML par `[formGroup]` et `formControlName`.

```ts
readonly form = this.fb.nonNullable.group({
  orchardId: ['', Validators.required],
  requestType: ['PLANNED' as HarvestRequestType, Validators.required],
  preferredDate: [''],
  preferredHour: [null as number | null],
  ...
});
```

```html
<form class="card harvest-form" [formGroup]="form" (ngSubmit)="submit()">
```

Les **formulaires basés sur le template** (`FormsModule` + `[(ngModel)]`) sont aussi utilisés pour quelques champs simples (filtres, recherches).

### 4.11 Pipes

Un **pipe** transforme une valeur **à l'affichage**, avec la syntaxe `valeur | nomDuPipe`. Le projet définit 5 pipes dans [i18n.pipes.ts](../../oliveconnectFE/src/app/i18n/i18n.pipes.ts) :

| Pipe | Usage | Résultat |
|---|---|---|
| `t` | `{{ 'nav.dashboard' \| t }}` | Traduit une clé selon la langue |
| `tenum` | `{{ status \| tenum: 'requestStatus' }}` | Libellé lisible d'une valeur d'énumération (`PENDING` → « En attente ») |
| `ldate` | `{{ d \| ldate }}` | Date au format de la langue |
| `lnumber` | `{{ n \| lnumber }}` | Nombre au format de la langue |
| `lpercent` | `{{ p \| lpercent }}` | Pourcentage au format de la langue |

Ils sont **impurs** (`pure: false`) pour se mettre à jour instantanément quand on change de langue.

### 4.12 Directives

Une **directive** ajoute un comportement à un élément HTML. Le projet **ne crée aucune directive personnalisée** (`@Directive` absent). Il utilise celles d'Angular : `RouterLink`, `RouterLinkActive`, `formControlName`, `[formGroup]`, `ngModel`.

### 4.13 Communication parent / enfant : `input()` et `output()`

Pour passer des données **à** un composant enfant et recevoir ses **événements**, Angular moderne utilise les fonctions `input()` et `output()` (à la place des décorateurs `@Input` / `@Output`, **absents** du projet). Exemple : [location-picker.ts](../../oliveconnectFE/src/app/components/location-picker/location-picker.ts)

```ts
export class LocationPicker {
  readonly latitude = input<number | null>(null);         // donnée reçue du parent
  readonly longitude = input<number | null>(null);
  readonly positionChange = output<{ latitude: number; longitude: number }>();  // événement vers le parent
}
```

Utilisation dans la page des vergers :

```html
<app-location-picker
  [latitude]="form.controls.latitude.value"
  [longitude]="form.controls.longitude.value"
  (positionChange)="onPositionChange($event)" />
```

### 4.14 Temps réel : WebSocket / STOMP

[notifications.service.ts](../../oliveconnectFE/src/app/services/notifications.service.ts) ouvre une connexion WebSocket (via SockJS) et s'abonne à sa file personnelle de notifications :

```ts
const client = new Client({
  webSocketFactory: () => new SockJS(environment.apiUrl + '/ws') as unknown as WebSocket,
  connectHeaders: { Authorization: `Bearer ${token}` },
  ...
});
client.subscribe('/user/queue/notifications', (message: IMessage) => { ... });
```

## 5. Tableau des décorateurs Angular utilisés

| Décorateur / fonction | Rôle | Nombre | Exemple de fichier |
|---|---|---|---|
| `@Component` | Déclare un composant | 61 | `harvest-requests-page.ts`, `app.component.ts` |
| `@Injectable` | Déclare un service injectable | 28 | `auth.service.ts`, `harvest-request.service.ts`, `team-leader.store.ts` |
| `@Pipe` | Déclare un pipe | 5 | `i18n/i18n.pipes.ts` |
| `@HostListener` | Réagit à un événement du DOM (clic dehors, touche Échap…) | 7 | `i18n/language-switcher.ts`, `activity-log-page.ts`, `public-home-page.ts` |
| `@ViewChild` | Accède à un élément du template (ex. conteneur de la carte) | 7 | `tours-page.ts`, `tour-planner.ts`, `collection-supervision-page.ts` |
| `input()` / `input.required()` | Entrée d'un composant enfant (remplace `@Input`) | ≈ 48 | `location-picker.ts`, `statistics/charts/*.ts`, `team-leader/shared/tour-card.ts` |
| `output()` | Sortie (événement) d'un enfant (remplace `@Output`) | 5 | `location-picker.ts`, `tour-planner.ts` (`saved`) |
| `viewChild.required()` | Version signal de `@ViewChild` | 2 | `location-picker.ts` |
| `@Input`, `@Output`, `@NgModule`, `@Directive` | — | **0** | non utilisés (style moderne : `input()`, `output()`, standalone) |

## 6. Bibliothèques de `package.json`

| Bibliothèque | Rôle dans le projet |
|---|---|
| `@angular/core`, `common`, `compiler`, `platform-browser`, `platform-browser-dynamic` (^19) | Le cœur d'Angular |
| `@angular/router` | Routage entre les pages |
| `@angular/forms` | Formulaires réactifs et `ngModel` |
| `@angular/animations` | Animations (dépendance standard) |
| `rxjs` (~7.8) | Observables (réponses HTTP, flux) |
| `zone.js` (~0.15) | Détection automatique des changements d'Angular |
| `tslib` | Fonctions utilitaires générées par TypeScript |
| `leaflet` (1.9) + `@types/leaflet` | Cartes interactives (vergers, choix de position, tournées) |
| `@stomp/stompjs` (7.5) | Protocole STOMP pour les notifications temps réel |
| `sockjs-client` (1.6) + `@types/sockjs-client` | Transport WebSocket avec solution de secours |
| `lucide-angular` | Icônes |
| *dev* `@angular/cli`, `@angular-devkit/build-angular`, `@angular/compiler-cli` | Outils `ng serve`, `ng build` |
| *dev* `typescript` (~5.6) | Compilateur TypeScript |
| *dev* `jasmine-core`, `karma*`, `@types/jasmine` | Tests unitaires (`ng test`) |

## 7. Schéma des composants, services et routes

Découpé en trois schémas pour rester lisible.

### 7.1 Racine, routes et guard

```mermaid
flowchart TB
    APP["AppComponent (app-root)<br/>menu + notifications"] --> OUT["router-outlet"]
    APP --> LS["LanguageSwitcher"]
    OUT --> PUB["/ : PublicHomePage"]
    OUT --> LOG["/login : LoginPage"]
    OUT --> REG["/registration-request"]
    OUT --> INV["/accept-invitation"]
    OUT --> G{"authGuard<br/>+ data.roles"}
    G --> F["Pages FARMER<br/>/dashboard/farmer, /orchards, /weather,<br/>/diagnosis, /farmer/profile"]
    G --> CM["Pages COLLECTION_MANAGER<br/>/dashboard/collection, /harvest-requests, /tours"]
    G --> TL["/team-leader/** (TEAM_LEADER)<br/>TeamLeaderLayout + 9 sous-pages"]
    G --> RES["/resources/** (ADMIN, LOGISTICS)<br/>workers, tractors, bennes, equipment"]
    G --> MILL["/pressoirs, /mill<br/>(ADMIN, MILL_MANAGER, COLLECTION_MANAGER)"]
    G --> ADM["Pages ADMIN<br/>/dashboard/admin, /users, /farmers,<br/>/olive-varieties, /harvest-monitoring,<br/>/collection-supervision, /activity-log"]
    G --> COM["Pages communes<br/>/orchard-map, /statistics, /notifications"]
```

**Comment lire ce schéma :** `AppComponent` contient le `router-outlet` où s'affiche la page de l'URL courante. Les pages publiques sont accessibles directement ; toutes les autres passent par le losange `authGuard`, qui vérifie la connexion et le rôle.

### 7.2 Relations parent / enfant

```mermaid
flowchart LR
    OP["OrchardsPage"] -->|"[latitude] [longitude]<br/>(positionChange)"| LP["LocationPicker"]
    LP --> OM["olive-map.ts<br/>(fonctions Leaflet)"]
    TP["ToursPage"] -->|"(saved)"| TPL["TourPlanner"]
    TPL --> OM
    SP["StatisticsPage"] --> DC["StatsDonut"]
    SP --> AC["ActivityChart"]
    SP --> CC["CollectesChart"]
    SP --> QR["QualityTrend / QualityCompare"]
    SP --> OR["OrchardRanking"]
    SP --> PC["PressoirsChart"]
    SP --> ST["StatsTable"]
    TLL["TeamLeaderLayout"] --> TLP["Overview, Tours, Orchards,<br/>Harvests, Team, Alerts, History, Profile"]
    TLP --> TC["TourCard (tl-tour-card)"]
```

**Comment lire ce schéma :** une flèche va du composant **parent** vers le composant **enfant** qu'il affiche dans son template. Le texte sur la flèche montre les `input` (entre crochets) et les `output` (entre parenthèses) échangés.

### 7.3 Pages → services → API

```mermaid
flowchart LR
    subgraph Pages
      HRP["HarvestRequestsPage"]
      OP["OrchardsPage"]
      TP["ToursPage / TourPlanner"]
      BP["BennesPage"]
      APP["AppComponent"]
      TLS["TeamLeaderStore"]
    end
    subgraph Services
      HRS["HarvestRequestService"]
      OS["OrchardService"]
      TS["TourService"]
      BS["BenneService"]
      NS["NotificationsService"]
      AS["AuthService"]
    end
    HRP --> HRS & OS & NS & AS
    OP --> OS
    TP --> TS & HRS
    BP --> BS
    APP --> NS & AS
    TLS --> TS & NS
    HRS -->|HTTP| A1["/api/harvest-requests"]
    OS -->|HTTP| A2["/api/orchards"]
    TS -->|HTTP| A3["/api/tours"]
    BS -->|HTTP| A4["/api/bennes"]
    NS -->|"WebSocket + HTTP"| A5["/ws et /api/notifications"]
    AS -->|HTTP| A6["/api/auth"]
```

**Comment lire ce schéma :** chaque page (à gauche) utilise un ou plusieurs services (au milieu), qui appellent chacun une partie de l'API REST (à droite). Une page ne fait jamais d'appel HTTP elle-même : elle passe toujours par un service.
