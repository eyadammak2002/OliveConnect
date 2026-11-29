import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, interval } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TourService } from '../../services/tour.service';
import { HarvestRequestService } from '../../services/harvest-request.service';
import { Tour, TourStatus } from '../../models/tour.model';
import { HarvestRequest, HarvestRequestStatus } from '../../models/harvest-request.model';

type Tab = 'tours' | 'requests';
type RequestBadge = HarvestRequestStatus | 'REJECTED';

/** Suivi global du responsable de collecte : toutes les tournées et toutes les demandes (rafraîchi toutes les 30 s). */
@Component({
  selector: 'app-collection-dashboard-page',
  imports: [DatePipe, DecimalPipe, RouterLink],
  templateUrl: './collection-dashboard-page.html',
  styleUrl: './collection-dashboard-page.css',
})
export class CollectionDashboardPage {
  private readonly tourApi = inject(TourService);
  private readonly requestApi = inject(HarvestRequestService);

  readonly tab = signal<Tab>('tours');
  readonly tours = signal<Tour[]>([]);
  readonly requests = signal<HarvestRequest[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly lastUpdate = signal<Date | null>(null);
  readonly tourFilter = signal<TourStatus | ''>('');
  readonly requestFilter = signal<RequestBadge | ''>('');

  readonly tourStatuses: TourStatus[] = ['PLANNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];
  readonly requestStatuses: RequestBadge[] = ['PENDING', 'APPROVED', 'SCHEDULED', 'COMPLETED', 'REJECTED', 'CANCELLED'];

  readonly kpis = computed(() => {
    const tours = this.tours();
    const requests = this.requests();
    return {
      pending: requests.filter((r) => r.status === 'PENDING').length,
      urgent: requests.filter((r) => r.status === 'PENDING' && r.requestType === 'URGENT').length,
      planned: tours.filter((t) => t.status === 'PLANNED').length,
      running: tours.filter((t) => t.status === 'IN_PROGRESS').length,
      completed: tours.filter((t) => t.status === 'COMPLETED').length,
    };
  });

  readonly visibleTours = computed(() =>
    [...this.tours()]
      .filter((t) => !this.tourFilter() || t.status === this.tourFilter())
      .sort((a, b) => b.scheduledDate.localeCompare(a.scheduledDate)));

  readonly visibleRequests = computed(() =>
    [...this.requests()]
      .filter((r) => !this.requestFilter() || this.badge(r) === this.requestFilter())
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt)));

  constructor() {
    this.load();
    interval(30_000).pipe(takeUntilDestroyed(inject(DestroyRef))).subscribe(() => this.load(true));
  }

  load(silent = false): void {
    if (!silent) this.loading.set(true);
    forkJoin({ tours: this.tourApi.findAll(), requests: this.requestApi.findQueue() }).subscribe({
      next: ({ tours, requests }) => {
        this.tours.set(tours);
        this.requests.set(requests);
        this.error.set(null);
        this.lastUpdate.set(new Date());
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger le suivi des tournées et des demandes.');
        this.loading.set(false);
      },
    });
  }

  /** Étapes récoltées / total (toutes récoltées une fois la tournée terminée). */
  progress(tour: Tour): { done: number; total: number; pct: number } {
    const stops = tour.stops?.length ? tour.stops : null;
    const total = stops ? stops.length : tour.harvestRequestIds.length;
    let done = 0;
    if (tour.status === 'COMPLETED') done = total;
    else if (stops) done = stops.filter((s) => s.status === 'COMPLETED' || (s.harvestedQuantity ?? 0) > 0).length;
    return { done, total, pct: total ? Math.round((done / total) * 100) : 0 };
  }

  tourLabel(status: TourStatus): string {
    return { PLANNED: 'Planifiée', IN_PROGRESS: 'En cours', COMPLETED: 'Terminée', CANCELLED: 'Annulée' }[status];
  }

  badge(request: HarvestRequest): RequestBadge {
    return request.status === 'CANCELLED' && request.rejectionReason ? 'REJECTED' : request.status;
  }

  requestLabel(status: RequestBadge): string {
    return {
      PENDING: 'En attente', APPROVED: 'Validée', SCHEDULED: 'Planifiée', COMPLETED: 'Terminée',
      REJECTED: 'Refusée', CANCELLED: 'Annulée',
    }[status];
  }

  countTours(status: TourStatus | ''): number {
    return status ? this.tours().filter((t) => t.status === status).length : this.tours().length;
  }

  countRequests(status: RequestBadge | ''): number {
    return status ? this.requests().filter((r) => this.badge(r) === status).length : this.requests().length;
  }
}
