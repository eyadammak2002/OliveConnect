import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { NotificationsService } from '../../services/notifications.service';

@Component({
  selector: 'app-notifications-page',
  imports: [DatePipe],
  templateUrl: './notifications-page.html',
  styleUrl: './notifications-page.css',
})
export class NotificationsPage {
  readonly notifications = inject(NotificationsService);
  readonly loading = signal(true);
  readonly error = signal('');

  constructor() {
    this.notifications.loadHistory().subscribe({
      next: () => this.loading.set(false),
      error: () => {
        this.error.set('Impossible de charger les notifications.');
        this.loading.set(false);
      },
    });
  }

  typeLabel(type: string): string {
    const labels: Record<string, string> = {
      HARVEST_REQUEST_CREATED: 'Nouvelle demande',
      HARVEST_REQUEST_UPDATED: 'Demande modifiée',
      HARVEST_REQUEST_CANCELLED: 'Demande annulée',
    };
    return labels[type] ?? 'Notification';
  }
}