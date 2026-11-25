import { Routes } from '@angular/router';

// Routes du module Resources & Analytics (Nour). Chargées à la demande depuis app.routes.ts.
export const RESOURCES_ROUTES: Routes = [
  { path: '', redirectTo: 'workers', pathMatch: 'full' },
  {
    path: 'workers',
    loadComponent: () => import('./workers-page').then((m) => m.WorkersPage),
  },
  {
  path: 'tractors',
  loadComponent: () =>
    import('./tractors-page').then((m) => m.TractorsPage),
},
];
