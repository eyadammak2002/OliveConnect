import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Client, IMessage } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { Observable, tap } from 'rxjs';
import { NotificationItem } from '../models/notification.model';
import { AuthService } from './auth.service';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class NotificationsService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly apiUrl = environment.apiUrl + '/api/notifications/me';
  private client: Client | null = null;

  readonly items = signal<NotificationItem[]>([]);
  readonly unreadCount = signal(0);
  readonly connected = signal(false);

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

  private receive(notification: NotificationItem): void {
    this.items.update((items) => [notification, ...items.filter((item) => item.id !== notification.id)]);
    if (!notification.isRead) this.unreadCount.update((count) => count + 1);
  }
}