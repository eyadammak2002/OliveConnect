import { Injectable, inject, signal } from '@angular/core';
import { Route, Router } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { Client, IMessage } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { Observable, tap } from 'rxjs';
import { NotificationItem } from '../models/notification.model';
import { AuthService } from './auth.service';
import { notificationRoute } from '../models/notification-display';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class NotificationsService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly apiUrl = environment.apiUrl + '/api/notifications/me';
  private client: Client | null = null;

  readonly items = signal<NotificationItem[]>([]);
  readonly unreadCount = signal(0);
  readonly connected = signal(false);
  /** Dernière notification reçue en temps réel : les pages s'y abonnent pour se rafraîchir sans F5. */
  readonly lastReceived = signal<NotificationItem | null>(null);

  connect(): void {
    const token = this.authService.token;
    if (!token || this.client?.active) return;

    this.loadUnreadCount().subscribe();
    const client = new Client({
      webSocketFactory: () => new SockJS(environment.apiUrl + '/ws') as unknown as WebSocket,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      onConnect: () => {
        this.connected.set(true);
        client.subscribe('/user/queue/notifications', (message: IMessage) => {
          this.receive(JSON.parse(message.body) as NotificationItem);
        });
      },
      onWebSocketClose: () => this.connected.set(false),
      onStompError: () => this.connected.set(false),
    });

    this.client = client;
    void client.activate();
  }

  disconnect(): void {
    const client = this.client;
    this.client = null;
    this.connected.set(false);
    if (client) void client.deactivate();
    this.items.set([]);
    this.unreadCount.set(0);
  }

  loadHistory(): Observable<NotificationItem[]> {
    return this.http.get<NotificationItem[]>(this.apiUrl).pipe(
      tap((items) => {
        this.items.set(items);
        this.unreadCount.set(items.filter((item) => !item.isRead).length);
      }),
    );
  }

  loadUnreadCount(): Observable<number> {
    return this.http.get<number>(`${this.apiUrl}/unread-count`).pipe(
      tap((count) => this.unreadCount.set(count)),
    );
  }

  markAllRead(): Observable<number> {
    return this.http.patch<number>(`${this.apiUrl}/read-all`, {}).pipe(
      tap(() => {
        this.items.update((items) => items.map((item) => ({ ...item, isRead: true })));
        this.unreadCount.set(0);
      }),
    );
  }

  /** Marque une notification comme lue en base et met à jour le compteur avec la valeur du serveur. */
  markRead(id: string): Observable<number> {
    return this.http.patch<number>(`${this.apiUrl}/${id}/read`, {}).pipe(
      tap((remaining) => {
        this.items.update((items) => items.map((item) => (item.id === id ? { ...item, isRead: true } : item)));
        this.unreadCount.set(remaining);
      }),
    );
  }

  /** Page à ouvrir pour une notification, si le rôle connecté y a accès (sinon null). */
  linkFor(item: NotificationItem): string | null {
    const role = this.authService.currentUser()?.role ?? null;
    const target = item.targetRoute || notificationRoute(item.type, role);
    return target && this.isAllowed(target, role) ? target : null;
  }

  /**
   * Clic sur une notification : 1) la marque comme lue en base, 2) actualise le compteur,
   * 3) ouvre la fiche exacte de l'objet, 4) uniquement si la page est autorisée au rôle connecté.
   */
  open(item: NotificationItem): void {
    const target = this.linkFor(item);
    const navigate = () => void this.router.navigateByUrl(target ?? '/notifications');
    if (item.isRead) {
      navigate();
      return;
    }
    this.markRead(item.id).subscribe({ next: navigate, error: navigate });
  }

  /** Vérifie la page cible avec les rôles déclarés dans la configuration des routes (comme authGuard). */
  private isAllowed(url: string, role: string | null): boolean {
    const path = url.split('?')[0].replace(/^\//, '');
    const route = this.findRoute(this.router.config, path);
    if (!route) return false;
    const roles = route.data?.['roles'] as string[] | undefined;
    return !roles || (role !== null && roles.includes(role));
  }

  private findRoute(routes: Route[], path: string): Route | undefined {
    const exact = routes.find((r) => r.path === path);
    if (exact) return exact;
    // Routes à enfants (ex. team-leader/tours) : le contrôle de rôle est porté par le parent.
    return routes.find((r) => r.path && r.path !== '**' && path.startsWith(r.path + '/'));
  }

  private receive(notification: NotificationItem): void {
    this.items.update((items) => [notification, ...items.filter((item) => item.id !== notification.id)]);
    if (!notification.isRead) this.unreadCount.update((count) => count + 1);
    this.lastReceived.set(notification);
  }
}