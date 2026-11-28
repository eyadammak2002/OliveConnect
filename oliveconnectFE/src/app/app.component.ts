import { Component, effect, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from './services/auth.service';
import { NotificationsService } from './services/notifications.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css',
})
export class AppComponent {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly notifications = inject(NotificationsService);

  readonly title = 'OliveConnect';
  readonly menuOpen = signal(false);
  readonly notificationsOpen = signal(false);
  readonly isAuthPage = signal(this.isPublicRoute(this.router.url));
  readonly isFarmerDashboard = signal(this.router.url.split(/[?#]/, 1)[0] === '/dashboard/farmer');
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
      this.menuOpen.set(false);
      this.notificationsOpen.set(false);
    });
  }

  logout(): void {
    this.authService.logout();
    void this.router.navigateByUrl('/login');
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

  userInitials(): string {
    const name = this.currentUser()?.fullName?.trim();
    return name
      ? name.split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase()
      : 'OC';
  }

  homeRoute(): string {
    const role = this.currentUser()?.role;
    if (role === 'FARMER') return '/dashboard/farmer';
    if (role === 'ADMIN') return '/users';
    if (role === 'LOGISTICS_MANAGER') return '/resources/workers';
    if (role === 'TEAM_LEADER') return '/team-leader/overview';
    return '/orchard-map';
  }

  private isPublicRoute(url: string): boolean {
    const path = url.split(/[?#]/, 1)[0];
    // L'espace Chef d'équipe possède sa propre coque (sidebar + header).
    return ['/', '/login', '/registration-request', '/accept-invitation'].includes(path) || path.startsWith('/team-leader');
  }
}
