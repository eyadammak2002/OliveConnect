import { Component, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from './services/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css',
})
export class AppComponent {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);

  readonly title = 'OliveConnect';
  readonly menuOpen = signal(false);
  readonly isAuthPage = signal(this.isPublicRoute(this.router.url));
  readonly currentUser = this.authService.currentUser;

  constructor() {
    this.router.events.pipe(
      filter((event): event is NavigationEnd => event instanceof NavigationEnd),
    ).subscribe(({ urlAfterRedirects }) => {
      this.isAuthPage.set(this.isPublicRoute(urlAfterRedirects));
      this.menuOpen.set(false);
    });
  }

  logout(): void {
    this.authService.logout();
    void this.router.navigateByUrl('/login');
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
    return '/orchard-map';
  }

  private isPublicRoute(url: string): boolean {
    const path = url.split(/[?#]/, 1)[0];
    return ['/', '/login', '/registration-request', '/accept-invitation'].includes(path);
  }
}
