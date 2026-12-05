import { TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, DestroyRef, ElementRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { enumLabel, hasKey, lang, translate } from '../../i18n/i18n.service';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, interval, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TourService } from '../../services/tour.service';
import { HarvestRequestService } from '../../services/harvest-request.service';
import { ActivityService } from '../../services/activity.service';
import { NotificationsService } from '../../services/notifications.service';
import { Tour, TourStatus } from '../../models/tour.model';
import { HarvestRequest, HarvestRequestStatus } from '../../models/harvest-request.model';
import {
  Assignee, BusinessEvent, CollectionSummary, Incident, IncidentPriority, IncidentStatus, IncidentUpdate,
} from '../../models/activity.model';
import {
  notificationCategory, notificationIcon, notificationLabel, notificationRoute,
} from '../../models/notification-display';

type Tab = 'tours' | 'requests';
type RequestBadge = HarvestRequestStatus | 'REJECTED';

/**
 * Suivi global du responsable de collecte : indicateurs, activité récente (événements métier), incidents,
 * toutes les tournées et toutes les demandes. Rafraîchi toutes les 30 s et à chaque notification reçue.
 */
@Component({
  selector: 'app-collection-dashboard-page',
  imports: [TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, LocaleDatePipe, RouterLink],
  templateUrl: './collection-dashboard-page.html',
  styleUrl: './collection-dashboard-page.css',
})
export class CollectionDashboardPage {
  private readonly tourApi = inject(TourService);
  private readonly requestApi = inject(HarvestRequestService);
  private readonly activityApi = inject(ActivityService);
  private readonly notificationsApi = inject(NotificationsService);
  private readonly route = inject(ActivatedRoute);
  private readonly host = inject(ElementRef<HTMLElement>);
  /** Incident ciblé par le lien d'une notification (?incident=…). */
  readonly focusIncident = signal<string | null>(null);

  readonly tab = signal<Tab>('tours');
  readonly tours = signal<Tour[]>([]);
  readonly requests = signal<HarvestRequest[]>([]);
  readonly summary = signal<CollectionSummary | null>(null);
  readonly events = signal<BusinessEvent[]>([]);
  readonly incidents = signal<Incident[]>([]);
  readonly assignees = signal<Assignee[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly incidentError = signal<string | null>(null);
  readonly savingIncident = signal<string | null>(null);
  readonly lastUpdate = signal<Date | null>(null);
  readonly tourFilter = signal<TourStatus | ''>('');
  readonly requestFilter = signal<RequestBadge | ''>('');
  readonly showClosedIncidents = signal(false);

  /** Chronologie ouverte dans le panneau latéral. */
  readonly timelineFor = signal<BusinessEvent | null>(null);
  readonly timeline = signal<BusinessEvent[]>([]);
  readonly timelineLoading = signal(false);

  readonly tourStatuses: TourStatus[] = ['PLANNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];
  readonly requestStatuses: RequestBadge[] = ['PENDING', 'APPROVED', 'SCHEDULED', 'COMPLETED', 'REJECTED', 'CANCELLED'];
  readonly incidentStatuses: IncidentStatus[] = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'];
  readonly priorities: IncidentPriority[] = ['HIGH', 'MEDIUM', 'LOW'];

  readonly visibleIncidents = computed(() => this.incidents()
    .filter((i) => this.showClosedIncidents() || i.status === 'OPEN' || i.status === 'IN_PROGRESS'
      || i.id === this.focusIncident()));

  readonly visibleTours = computed(() =>
    [...this.tours()]
      .filter((t) => !this.tourFilter() || t.status === this.tourFilter())
      .sort((a, b) => b.scheduledDate.localeCompare(a.scheduledDate)));

  readonly visibleRequests = computed(() =>
    [...this.requests()]
      .filter((r) => !this.requestFilter() || this.badge(r) === this.requestFilter())
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt)));

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed(inject(DestroyRef))).subscribe((params) => {
      this.focusIncident.set(params.get('incident'));
      this.scrollToIncident();
    });
    this.load();
    this.activityApi.assignees().pipe(catchError(() => of([]))).subscribe((list) => this.assignees.set(list));
    interval(30_000).pipe(takeUntilDestroyed(inject(DestroyRef))).subscribe(() => this.load(true));
    // Une notification reçue en temps réel signale un changement : on rafraîchit sans attendre.
    let lastCount = -1;
    effect(() => {
      const count = this.notificationsApi.items().length;
      if (lastCount >= 0 && count > lastCount) untracked(() => this.load(true));
      lastCount = count;
    });
  }

  load(silent = false): void {
    if (!silent) this.loading.set(true);
    forkJoin({
      tours: this.tourApi.findAll(),
      requests: this.requestApi.findQueue(),
      summary: this.activityApi.summary().pipe(catchError(() => of(null))),
      events: this.activityApi.recent(30).pipe(catchError(() => of([] as BusinessEvent[]))),
      incidents: this.activityApi.incidents().pipe(catchError(() => of([] as Incident[]))),
    }).subscribe({
      next: ({ tours, requests, summary, events, incidents }) => {
        this.tours.set(tours);
        this.requests.set(requests);
        this.summary.set(summary);
        this.events.set(events);
        this.incidents.set(incidents);
        this.error.set(null);
        this.lastUpdate.set(new Date());
        this.loading.set(false);
        if (!silent) this.scrollToIncident();
      },
      error: () => {
        this.error.set('cmDash.errLoad');
        this.loading.set(false);
      },
    });
  }

  // ------------------------------------------------------------------ activité récente

  eventLabel(type: string): string { return notificationLabel(type); }
  eventCategory(type: string): string { return notificationCategory(type); }
  eventIcon(type: string): string { return notificationIcon(type); }
  eventLink(event: BusinessEvent): string | null { return notificationRoute(event.eventType, 'COLLECTION_MANAGER'); }

  actorLabel(event: BusinessEvent): string {
    const role = event.actorRole ? enumLabel('role', event.actorRole, event.actorRole).toLowerCase() : '';
    return [event.actorName, role ? `(${role})` : ''].filter(Boolean).join(' ');
  }

  relative(iso: string): string {
    const minutes = Math.round((Date.now() - new Date(iso).getTime()) / 60_000);
    if (minutes < 1) return translate('common.justNow').toLowerCase();
    if (minutes < 60) return translate('common.minutesAgo', { count: minutes }).toLowerCase();
    const hours = Math.round(minutes / 60);
    if (hours < 24) return translate('common.hoursAgo', { count: hours }).toLowerCase();
    return translate('common.daysAgo', { count: Math.round(hours / 24) }).toLowerCase();
  }

  openTimeline(event: BusinessEvent): void {
    this.timelineFor.set(event);
    this.timeline.set([]);
    this.timelineLoading.set(true);
    // Pour un verger récolté dans une tournée, la chronologie utile est celle de la tournée.
    const id = event.entityType === 'ORCHARD' && event.metadata?.['tourId'] ? event.metadata['tourId'] : event.entityId;
    this.activityApi.timeline(id).subscribe({
      next: (events) => { this.timeline.set(events); this.timelineLoading.set(false); },
      error: () => this.timelineLoading.set(false),
    });
  }

  closeTimeline(): void { this.timelineFor.set(null); }

  entityLabel(type: string): string {
    return hasKey('activity.entity.' + type) ? translate('activity.entity.' + type) : type;
  }

  /** Titre d'un événement : enregistré (français) ; en anglais, libellé de son type s'il est connu. */
  eventTitle(event: BusinessEvent): string {
    if (lang() === 'en' && hasKey('activity.event.' + event.eventType)) return translate('activity.event.' + event.eventType);
    return event.title ?? event.eventType;
  }

  // ------------------------------------------------------------------ incidents

  private scrollToIncident(): void {
    const id = this.focusIncident();
    if (!id) return;
    setTimeout(() => (this.host.nativeElement as HTMLElement).querySelector(`#incident-${CSS.escape(id)}`)
      ?.scrollIntoView({ behavior: 'smooth', block: 'center' }), 50);
  }

  incidentStatusLabel(s: IncidentStatus): string {
    return s === 'IN_PROGRESS' ? translate('pressoirs.takenOver') : enumLabel('incidentStatus', s);
  }

  priorityLabel(p: IncidentPriority): string {
    return enumLabel('incidentPriority', p);
  }

  updateIncident(incident: Incident, change: IncidentUpdate): void {
    this.savingIncident.set(incident.id);
    this.incidentError.set(null);
    this.activityApi.updateIncident(incident.id, change).subscribe({
      next: (updated) => {
        this.incidents.update((list) => list.map((i) => (i.id === updated.id ? updated : i)));
        this.savingIncident.set(null);
        this.load(true);
      },
      error: (e) => {
        this.incidentError.set(e?.error?.message ?? 'pressoirs.errIncidentUpdate');
        this.savingIncident.set(null);
      },
    });
  }

  resolve(incident: Incident, note: string): void {
    this.updateIncident(incident, { status: 'RESOLVED', resolutionNote: note.trim() || undefined });
  }

  // ------------------------------------------------------------------ tournées et demandes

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
    return enumLabel('tourStatus', status);
  }

  badge(request: HarvestRequest): RequestBadge {
    return request.status === 'CANCELLED' && request.rejectionReason ? 'REJECTED' : request.status;
  }

  requestLabel(status: RequestBadge): string {
    return status === 'REJECTED' ? enumLabel('registrationStatus', 'REJECTED') : enumLabel('requestStatus', status);
  }

  countTours(status: TourStatus | ''): number {
    return status ? this.tours().filter((t) => t.status === status).length : this.tours().length;
  }

  countRequests(status: RequestBadge | ''): number {
    return status ? this.requests().filter((r) => this.badge(r) === status).length : this.requests().length;
  }
}
