import { Routes } from '@angular/router';
import { UsersPage } from './pages/users/users-page';
import { AcceptInvitationPage } from './pages/auth/accept-invitation-page';
import { RegistrationRequestPage } from './pages/auth/registration-request-page';
import { OrchardsPage } from './pages/orchards/orchards-page';
import { FarmerDashboardPage } from './pages/dashboard/farmer-dashboard-page';
import { OliveVarietiesPage } from './pages/olive-varieties/olive-varieties-page';
import { CooperativeWorkspacePage } from './pages/cooperative/cooperative-workspace-page';
import { authGuard } from './services/auth.guard';
import { PublicHomePage } from './pages/public/public-home-page';
import { HarvestRequestsPage } from './pages/harvest-requests/harvest-requests-page';
import { FarmersPage } from './pages/farmers/farmers-page';
import { ToursPage } from './pages/harvest-requests/tours-page';
import { AdminDashboardPage } from './pages/admin-dashboard/admin-dashboard-page';

export const routes: Routes = [
  { path: '', component: PublicHomePage },
  { path: 'login', loadComponent: () => import('./pages/auth/login-page').then((module) => module.LoginPage) },
  { path: 'accept-invitation', component: AcceptInvitationPage },
  { path: 'registration-request', component: RegistrationRequestPage },
  { path: 'dashboard/farmer', component: FarmerDashboardPage, canActivate: [authGuard], data: { roles: ['FARMER'] } },
  { path: 'dashboard/admin', component: AdminDashboardPage, canActivate: [authGuard], data: { roles: ['ADMIN'] } },
  {
    path: 'weather',
    loadComponent: () => import('./pages/weather/weather-page')
      .then((module) => module.WeatherPage),
    canActivate: [authGuard],
    data: { roles: ['FARMER'] },
  },
  { path: 'orchards', component: OrchardsPage, canActivate: [authGuard], data: { roles: ['FARMER'] } },
  { path: 'farmer/profile', component: FarmersPage, canActivate: [authGuard], data: { roles: ['FARMER'] } },
  { path: 'farmers', component: FarmersPage, canActivate: [authGuard], data: { roles: ['ADMIN'] } },
  {
    path: 'orchard-map',
    loadComponent: () => import('./pages/orchard-map/orchard-map-page')
      .then((module) => module.OrchardMapPage),
    canActivate: [authGuard],
    data: { roles: ['FARMER', 'ADMIN', 'COLLECTION_MANAGER', 'TEAM_LEADER', 'LOGISTICS_MANAGER', 'MILL_MANAGER'] },
  },
  {
    path: 'dashboard/collection',
    loadComponent: () => import('./pages/collection-dashboard/collection-dashboard-page')
      .then((module) => module.CollectionDashboardPage),
    canActivate: [authGuard],
    data: { roles: ['COLLECTION_MANAGER'] },
  },
  { path: 'harvest-requests', component: HarvestRequestsPage, canActivate: [authGuard], data: { roles: ['FARMER', 'COLLECTION_MANAGER'] } },
  { path: 'tours', component: ToursPage, canActivate: [authGuard], data: { roles: ['COLLECTION_MANAGER', 'TEAM_LEADER', 'LOGISTICS_MANAGER'] } },
  {
    path: 'diagnosis',
    loadComponent: () => import('./pages/diagnosis/diagnosis-page')
      .then((module) => module.DiagnosisPage),
    canActivate: [authGuard],
    data: { roles: ['FARMER'] },
  },
  {
    path: 'team-leader',
    canActivate: [authGuard],
    data: { roles: ['TEAM_LEADER'] },
    loadChildren: () => import('./pages/team-leader/team-leader.routes').then((m) => m.TEAM_LEADER_ROUTES),
  },
  {
    path: 'harvest-monitoring',
    loadComponent: () => import('./pages/harvest-monitoring/harvest-monitoring-page')
      .then((module) => module.HarvestMonitoringPage),
    canActivate: [authGuard],
    data: { roles: ['ADMIN'] },
  },
  {
    path: 'collection-supervision',
    loadComponent: () => import('./pages/collection-supervision/collection-supervision-page')
      .then((module) => module.CollectionSupervisionPage),
    canActivate: [authGuard],
    data: { roles: ['ADMIN'] },
  },
  {
    path: 'statistics',
    loadComponent: () => import('./pages/statistics/statistics-page')
      .then((module) => module.StatisticsPage),
    canActivate: [authGuard],
    // Périmètre des données calculé côté serveur selon le rôle (le chef d'équipe y accède depuis son espace).
    data: { roles: ['ADMIN', 'FARMER', 'COLLECTION_MANAGER', 'TEAM_LEADER', 'LOGISTICS_MANAGER', 'MILL_MANAGER'] },
  },
  {
    path: 'activity-log',
    loadComponent: () => import('./pages/activity-log/activity-log-page')
      .then((module) => module.ActivityLogPage),
    canActivate: [authGuard],
    data: { roles: ['ADMIN'] },
  },
  { path: 'users', component: UsersPage, canActivate: [authGuard], data: { roles: ['ADMIN'] } },
  {
    path: 'notifications',
    loadComponent: () => import('./pages/notifications/notifications-page')
      .then((module) => module.NotificationsPage),
    canActivate: [authGuard],
  },
  { path: 'olive-varieties', component: OliveVarietiesPage, canActivate: [authGuard], data: { roles: ['ADMIN'] } },
  /*{
    path: 'dashboard/cooperative',
    component: CooperativeWorkspacePage,
    canActivate: [authGuard],
    data: { roles: ['ADMIN', 'FARMER'] },
  },*/
  { path: 'resources', canActivate: [authGuard], data: { roles: ['ADMIN', 'LOGISTICS_MANAGER'] }, loadChildren: () => import('./pages/resources/resources.routes').then((m) => m.RESOURCES_ROUTES) },
  { path: 'pressoirs', canActivate: [authGuard], data: { roles: ['ADMIN', 'MILL_MANAGER', 'COLLECTION_MANAGER'] }, loadComponent: () => import('./pages/pressoirs/pressoirs-page').then((m) => m.PressoirsPage) },
  { path: 'mill', canActivate: [authGuard], data: { roles: ['ADMIN', 'MILL_MANAGER', 'COLLECTION_MANAGER'] }, loadComponent: () => import('./pages/mill/mill-page').then((m) => m.MillPage) },
  { path: '**', redirectTo: 'login' },
];
