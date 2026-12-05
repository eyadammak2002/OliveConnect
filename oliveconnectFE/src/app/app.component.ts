import { LanguageSwitcher } from './i18n/language-switcher';
import { TranslatePipe, TranslateEnumPipe } from './i18n/i18n.pipes';
import { Component, effect, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from './services/auth.service';
import { NotificationsService } from './services/notifications.service';
import { HeaderSearchService } from './services/header-search.service';
import { roleHomeRoute } from './services/role-home-route';
import { NotificationItem } from './models/notification.model';

@Component({
  selector: 'app-root',
  imports: [LanguageSwitcher, TranslatePipe, TranslateEnumPipe, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css',
})
export class AppComponent {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly notifications = inject(NotificationsService);

  readonly title = 'OliveConnect';
  readonly menuOpen = signal(false);
  readonly profileMenuOpen = signal(false);
  readonly notificationsOpen = signal(false);
  readonly isAuthPage = signal(this.isPublicRoute(this.router.url));
  readonly isFarmerDashboard = signal(this.router.url.split(/[?#]/, 1)[0] === '/dashboard/farmer');
  readonly isAdminDashboard = signal(this.router.url.split(/[?#]/, 1)[0] === '/dashboard/admin');
  readonly isUsersPage = signal(this.router.url.split(/[?#]/, 1)[0] === '/users');
  /** Pages au header « profil à gauche, notifications et déconnexion à droite » (carte, pressoirs). */
  readonly isOrchardMapPage = signal(this.isProfileHeaderRoute(this.router.url));
  readonly isAdminPage = signal(this.isAdminPageRoute(this.router.url));
  readonly headerSearch = inject(HeaderSearchService);
  readonly currentUser = this.authService.currentUser;
  readonly notificationState = this.notifications;

  constructor() {
    effect(() => {
      if (this.currentUser()) this.notifications.connect();
      else this.notifications.disconnect();
    });
    this.router.events.pipe(
      filter((event): event is NavigationEnd => event instanceof NavigationEnd),
    ).subscribe(({ urlAfterRedirects }) => {
      this.isAuthPage.set(this.isPublicRoute(urlAfterRedirects));
      this.isFarmerDashboard.set(urlAfterRedirects.split(/[?#]/, 1)[0] === '/dashboard/farmer');
      this.isAdminDashboard.set(urlAfterRedirects.split(/[?#]/, 1)[0] === '/dashboard/admin');
      this.isUsersPage.set(urlAfterRedirects.split(/[?#]/, 1)[0] === '/users');
      this.isOrchardMapPage.set(this.isProfileHeaderRoute(urlAfterRedirects));
      this.isAdminPage.set(this.isAdminPageRoute(urlAfterRedirects));
      this.headerSearch.query.set('');
      this.menuOpen.set(false);
      this.profileMenuOpen.set(false);
      this.notificationsOpen.set(false);
    });
  }

  logout(): void {
    this.authService.logout();
    void this.router.navigateByUrl('/login');
  }

  /** Page liée à une notification (fournie par le serveur, vérifiée pour le rôle connecté). */
  notificationLink(item: NotificationItem): string | null {
    return this.notifications.linkFor(item);
  }

  /** Clic : marque comme lue, actualise le compteur et ouvre la fiche exacte. */
  openNotification(event: Event, item: NotificationItem): void {
    event.preventDefault();
    this.notificationsOpen.set(false);
    this.notifications.open(item);
  }

  toggleNotifications(): void {
    const opening = !this.notificationsOpen();
    this.notificationsOpen.set(opening);
    if (opening) {
      this.notifications.loadHistory().subscribe({
        next: () => this.notifications.markAllRead().subscribe(),
      });
    }
  }

  toggleProfileMenu(): void {
    this.profileMenuOpen.update((open) => !open);
  }

  userInitials(): string {
    const name = this.currentUser()?.fullName?.trim();
    return name
      ? name.split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase()
      : 'OC';
  }

  homeRoute(): string {
    const role = this.currentUser()?.role;
    return role ? roleHomeRoute(role) : '/login';
  }

  private isPublicRoute(url: string): boolean {
    const path = url.split(/[?#]/, 1)[0];
    // L'espace Chef d'équipe possède sa propre coque (sidebar + header).
    return ['/', '/login', '/registration-request', '/accept-invitation'].includes(path) || path.startsWith('/team-leader');
  }

  private isAdminPageRoute(url: string): boolean {
    const path = url.split(/[?#]/, 1)[0];
    return path === '/dashboard/admin' || path === '/users' || this.isProfileHeaderRoute(url);
  }

  private isProfileHeaderRoute(url: string): boolean {
    const path = url.split(/[?#]/, 1)[0];
    if (['/dashboard/admin', '/users', '/orchard-map', '/mill', '/pressoirs', '/olive-varieties', '/notifications', '/harvest-monitoring', '/collection-supervision', '/statistics', '/activity-log'].includes(path)) return true;
    // Ressources (admin et responsable logistique) et profils agriculteurs : même coque claire.
    if (path.startsWith('/resources') || path === '/farmers') return true;
    // Responsable de collecte et responsable logistique : même coque claire sur leurs pages de travail.
    const role = this.authService.currentUser()?.role;
    if (role === 'COLLECTION_MANAGER') return ['/dashboard/collection', '/harvest-requests', '/tours'].includes(path);
    if (role === 'LOGISTICS_MANAGER') return path === '/tours';
    // L'agriculteur utilise la coque claire sur toutes ses pages.
    if (role === 'FARMER') return true;
    return false;
  }
}
