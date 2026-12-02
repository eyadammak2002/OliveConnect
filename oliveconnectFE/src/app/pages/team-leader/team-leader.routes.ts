import { Routes } from '@angular/router';
import { TeamLeaderLayout } from './team-leader-layout';

export const TEAM_LEADER_ROUTES: Routes = [
  {
    path: '',
    component: TeamLeaderLayout,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      { path: 'overview', loadComponent: () => import('./pages/overview-page').then((m) => m.OverviewPage) },
      { path: 'tours', loadComponent: () => import('./pages/tours-page').then((m) => m.ToursPage) },
      { path: 'orchards', loadComponent: () => import('./pages/orchards-page').then((m) => m.OrchardsPage) },
      { path: 'harvests', loadComponent: () => import('./pages/harvests-page').then((m) => m.HarvestsPage) },
      { path: 'team', loadComponent: () => import('./pages/team-page').then((m) => m.TeamPage) },
      { path: 'alerts', loadComponent: () => import('./pages/alerts-page').then((m) => m.AlertsPage) },
      { path: 'history', loadComponent: () => import('./pages/history-page').then((m) => m.HistoryPage) },
      // Même page que les autres rôles : le périmètre (ses seules tournées) est fixé par le serveur.
      { path: 'statistics', loadComponent: () => import('../statistics/statistics-page').then((m) => m.StatisticsPage) },
      { path: 'profile', loadComponent: () => import('./pages/profile-page').then((m) => m.ProfilePage) },
      { path: '**', redirectTo: 'overview' },
    ],
  },
];
