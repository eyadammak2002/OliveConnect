import { TranslatePipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NotificationsService } from '../../services/notifications.service';
import { NotificationItem } from '../../models/notification.model';
import {
  notificationCategory,
  notificationIcon,
  notificationLabel,
} from '../../models/notification-display';

@Component({
  selector: 'app-notifications-page',
  imports: [TranslatePipe, LocaleDatePipe, NgTemplateOutlet],
  templateUrl: './notifications-page.html',
  styleUrl: './notifications-page.css',
})
export class NotificationsPage {
  readonly notifications = inject(NotificationsService);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly markingRead = signal(false);
  readonly unread = computed(() => this.notifications.items().filter((item) => !item.isRead).length);

  constructor() {
    this.refresh();
  }

  /** Recharge l'historique depuis l'API (bouton « Actualiser »). */
  refresh(): void {
    this.loading.set(true);
    this.error.set('');
    this.notifications.loadHistory().subscribe({
      next: () => this.loading.set(false),
      error: () => {
        this.error.set('notif.errLoad');
        this.loading.set(false);
      },
    });
  }

  /** Utilise l'endpoint existant « tout marquer comme lu ». */
  markAllRead(): void {
    this.markingRead.set(true);
    this.notifications.markAllRead().subscribe({
      next: () => this.markingRead.set(false),
      error: () => {
        this.error.set('notif.errRead');
        this.markingRead.set(false);
      },
    });
  }

  /** Catégorie visuelle du badge, déduite du type renvoyé par l'API. */
  typeCategory(type: string): string {
    return notificationCategory(type);
  }

  typeLabel(type: string): string {
    return notificationLabel(type);
  }

  typeIcon(type: string): string {
    return notificationIcon(type);
  }

  /** Page liée à la notification (fournie par le serveur, vérifiée pour le rôle connecté). */
  route(notification: NotificationItem): string | null {
    return this.notifications.linkFor(notification);
  }

  /** Clic : marque comme lue, actualise le compteur et ouvre la fiche exacte. */
  open(event: Event, notification: NotificationItem): void {
    event.preventDefault();
    this.notifications.open(notification);
  }
}
