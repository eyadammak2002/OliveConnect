import { TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, LocaleDatePipe, LocalePercentPipe } from '../../i18n/i18n.pipes';
import { Component, DestroyRef, ElementRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { enumLabel, locale, translate } from '../../i18n/i18n.service';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, forkJoin, of } from 'rxjs';
import { MillService } from '../../services/mill.service';
import { AuthService } from '../../services/auth.service';
import { ActivityService } from '../../services/activity.service';
import { NotificationsService } from '../../services/notifications.service';
import {
  PressoirOverview, PressoirTour, ReceiptQuality, ReceiptStatus, ReceiptUpdateRequest,
} from '../../models/mill.model';
import { Incident, IncidentPriority, IncidentStatus } from '../../models/activity.model';

interface ReceptionDraft {
  pressoir: PressoirOverview;
  tour: PressoirTour;
  weightKg: number | null;
  quality: ReceiptQuality;
  acidityPercent: number | null;
  notes: string;
  availableCapacityKg: number | null;
}

/** Correction d'une réception existante, ou refus motivé. */
interface ReceiptDraft {
  mode: 'UPDATE' | 'REFUSE';
  pressoir: PressoirOverview;
  tour: PressoirTour;
  weightKg: number | null;
  quality: ReceiptQuality;
  acidityPercent: number | null;
  notes: string;
  reason: string;
}

interface IncidentDraft {
  pressoir: PressoirOverview;
  tour: PressoirTour;
  type: string;
  priority: IncidentPriority;
  description: string;
}

/**
 * Liste des pressoirs : une carte par pressoir avec ses livraisons (tournées), la réception et son cycle de vie
 * (réceptionnée → validée | refusée → clôturée) et les incidents de livraison.
 * Les liens des notifications ouvrent directement l'objet : ?tour=…, ?pressoir=…, ?incident=….
 */
@Component({
  selector: 'app-pressoirs-page',
  imports: [TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, LocaleDatePipe, FormsModule, LocalePercentPipe],
  templateUrl: './pressoirs-page.html',
  styleUrl: './pressoirs-page.css',
})
export class PressoirsPage {
  private readonly api = inject(MillService);
  private readonly auth = inject(AuthService);
  private readonly activity = inject(ActivityService);
  private readonly notifications = inject(NotificationsService);
  private readonly route = inject(ActivatedRoute);
  private readonly host = inject(ElementRef<HTMLElement>);

  readonly pressoirs = signal<PressoirOverview[]>([]);
  readonly incidents = signal<Incident[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);
  readonly draft = signal<ReceptionDraft | null>(null);
  readonly receiptDraft = signal<ReceiptDraft | null>(null);
  readonly incidentDraft = signal<IncidentDraft | null>(null);
  readonly modalError = signal<string | null>(null);
  /** Objet ciblé par le lien d'une notification (mis en évidence). */
  readonly focus = signal<{ kind: 'tour' | 'pressoir' | 'incident'; id: string } | null>(null);
  /** Seul le responsable du pressoir enregistre et fait évoluer les réceptions (règle du backend). */
  readonly canReceive = computed(() => this.auth.currentUser()?.role === 'MILL_MANAGER');

  /** Incidents liés aux livraisons des pressoirs affichés (ouverts d'abord). */
  readonly deliveryIncidents = computed(() => {
    const tourIds = new Set(this.pressoirs().flatMap((p) => p.tours.map((t) => t.tourId)));
    const rank = (s: IncidentStatus) => ({ OPEN: 0, IN_PROGRESS: 1, RESOLVED: 2, CLOSED: 3 }[s]);
    return this.incidents().filter((i) => tourIds.has(i.tourId))
      .sort((a, b) => rank(a.status) - rank(b.status) || b.createdAt.localeCompare(a.createdAt));
  });

  readonly qualities: { value: ReceiptQuality; label: string }[] = [
    { value: 'EXCELLENT', get label() { return translate('pressoirs.q.excellent'); } },
    { value: 'GOOD', get label() { return translate('pressoirs.q.good'); } },
    { value: 'AVERAGE', get label() { return translate('pressoirs.q.average'); } },
    { value: 'POOR', get label() { return translate('pressoirs.q.poor'); } },
  ];
  readonly incidentTypes = [
    'Olives abîmées ou fermentées', 'Écart de poids important', 'Retard de livraison',
    'Benne non conforme', 'Capacité du pressoir dépassée', 'Autre',
  ];
  readonly incidentStatuses: IncidentStatus[] = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'];

  /** Libellé affiché d'un type d'incident (la valeur enregistrée reste inchangée). */
  incidentTypeLabel(type: string): string {
    const index = this.incidentTypes.indexOf(type);
    return index >= 0 ? translate('pressoirs.type.t' + index) : type;
  }

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed(inject(DestroyRef))).subscribe((params) => {
      const tour = params.get('tour');
      const pressoir = params.get('pressoir');
      const incident = params.get('incident');
      this.focus.set(tour ? { kind: 'tour', id: tour } : pressoir ? { kind: 'pressoir', id: pressoir }
        : incident ? { kind: 'incident', id: incident } : null);
      this.scrollToFocus();
    });
    this.load();
    // Une notification reçue en temps réel peut concerner une livraison affichée : on actualise.
    let lastCount = -1;
    effect(() => {
      const count = this.notifications.items().length;
      if (lastCount >= 0 && count > lastCount) untracked(() => this.load(true));
      lastCount = count;
    });
  }

  load(silent = false): void {
    if (!silent) this.loading.set(true);
    forkJoin({
      pressoirs: this.api.overview(),
      incidents: this.activity.incidents().pipe(catchError(() => of([] as Incident[]))),
    }).pipe(finalize(() => this.loading.set(false))).subscribe({
      next: ({ pressoirs, incidents }) => {
        this.pressoirs.set(pressoirs);
        this.incidents.set(incidents);
        this.error.set(null);
        this.scrollToFocus();
      },
      error: (e) => this.error.set(this.message(e, 'pressoirs.errLoad')),
    });
  }

  isFocused(kind: 'tour' | 'pressoir' | 'incident', id: string): boolean {
    const f = this.focus();
    return !!f && f.kind === kind && f.id === id;
  }

  /** Fait défiler jusqu'à l'objet ciblé une fois la liste affichée. */
  private scrollToFocus(): void {
    const f = this.focus();
    if (!f) return;
    setTimeout(() => {
      const el = (this.host.nativeElement as HTMLElement).querySelector(`#${f.kind}-${CSS.escape(f.id)}`);
      el?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 50);
  }

  // ------------------------------------------------------------------ livraisons

  statusLabel(t: PressoirTour): string {
    if (t.received) return this.receiptLabel(t.receiptStatus ?? 'RECEIVED');
    return { PLANNED: enumLabel('tourStatus', 'PLANNED'), IN_PROGRESS: translate('pressoirs.onRoute'), COMPLETED: translate('pressoirs.arrived'), CANCELLED: enumLabel('tourStatus', 'CANCELLED') }[t.status];
  }

  receiptLabel(s: ReceiptStatus): string {
    return { RECEIVED: enumLabel('receiptStatus', 'RECEIVED'), VALIDATED: translate('pressoirs.validated'), REFUSED: translate('pressoirs.refused'), CLOSED: enumLabel('receiptStatus', 'CLOSED') }[s];
  }

  /** La réception est possible pour une tournée en cours (en route) ou terminée, pas encore réceptionnée. */
  canReceiveTour(t: PressoirTour): boolean {
    return this.canReceive() && !t.received && (t.status === 'IN_PROGRESS' || t.status === 'COMPLETED');
  }

  /** Actions disponibles sur une réception existante, selon son statut. */
  receiptActions(t: PressoirTour): { edit: boolean; validate: boolean; refuse: boolean; close: boolean } {
    const s = t.receiptStatus ?? 'RECEIVED';
    const open = this.canReceive() && t.received && s !== 'CLOSED';
    return {
      edit: open && s !== 'REFUSED',
      validate: open && s !== 'VALIDATED',
      refuse: open && s !== 'REFUSED',
      close: open && (s === 'VALIDATED' || s === 'REFUSED'),
    };
  }

  canReportIncident(t: PressoirTour): boolean {
    return this.canReceive() && t.status !== 'PLANNED' && t.status !== 'CANCELLED';
  }

  capacityRate(p: PressoirOverview): number {
    return p.dailyCapacityKg > 0 ? Math.round((p.availableCapacityKg / p.dailyCapacityKg) * 100) : 0;
  }

  // ------------------------------------------------------------------ première réception

  openReception(pressoir: PressoirOverview, tour: PressoirTour): void {
    const weight = tour.harvestedKg ?? (tour.estimatedKg || null);
    this.modalError.set(null);
    this.draft.set({
      pressoir, tour, weightKg: weight, quality: 'GOOD', acidityPercent: null, notes: '',
      availableCapacityKg: weight !== null ? Math.max(0, Math.round(pressoir.availableCapacityKg - weight)) : pressoir.availableCapacityKg,
    });
  }

  closeReception(): void {
    if (!this.saving()) this.draft.set(null);
  }

  /** Recalcule la capacité restante proposée quand le poids pesé change. */
  onWeightChange(weight: number | null): void {
    const d = this.draft();
    if (!d) return;
    this.draft.set({
      ...d, weightKg: weight,
      availableCapacityKg: weight !== null && weight > 0 ? Math.max(0, Math.round(d.pressoir.availableCapacityKg - weight)) : d.availableCapacityKg,
    });
  }

  patch(p: Partial<ReceptionDraft>): void {
    const d = this.draft();
    if (d) this.draft.set({ ...d, ...p });
  }

  submitReception(): void {
    const d = this.draft();
    if (!d) return;
    if (!d.weightKg || d.weightKg <= 0) return this.modalError.set('pressoirs.errWeight');
    if (d.acidityPercent !== null && (d.acidityPercent < 0 || d.acidityPercent > 100)) return this.modalError.set('pressoirs.errAcidity');
    if (d.availableCapacityKg !== null && d.availableCapacityKg < 0) return this.modalError.set('pressoirs.errCapacity');
    this.saving.set(true);
    this.modalError.set(null);
    this.api.receiveTour(d.tour.tourId, {
      weightKg: Number(d.weightKg), quality: d.quality,
      acidityPercent: this.num(d.acidityPercent),
      notes: d.notes.trim() || null,
      availableCapacityKg: this.num(d.availableCapacityKg),
    }).pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(translate('pressoirs.recorded', { kg: Number(d.weightKg).toLocaleString(locale()), mill: d.pressoir.name }));
        this.draft.set(null);
        this.load(true);
      },
      error: (e) => this.modalError.set(this.message(e, 'pressoirs.errRecord')),
    });
  }

  // ------------------------------------------------------------------ cycle de vie de la réception

  openReceiptEdit(pressoir: PressoirOverview, tour: PressoirTour, mode: 'UPDATE' | 'REFUSE'): void {
    this.modalError.set(null);
    this.receiptDraft.set({
      mode, pressoir, tour, weightKg: tour.receivedKg || null, quality: tour.receiptQuality ?? 'GOOD',
      acidityPercent: tour.receiptAcidity, notes: '', reason: '',
    });
  }

  patchReceipt(p: Partial<ReceiptDraft>): void {
    const d = this.receiptDraft();
    if (d) this.receiptDraft.set({ ...d, ...p });
  }

  closeReceiptDraft(): void {
    if (!this.saving()) this.receiptDraft.set(null);
  }

  submitReceiptDraft(): void {
    const d = this.receiptDraft();
    if (!d) return;
    let request: ReceiptUpdateRequest;
    if (d.mode === 'REFUSE') {
      if (!d.reason.trim()) return this.modalError.set('pressoirs.errReason');
      request = { action: 'REFUSE', reason: d.reason.trim() };
    } else {
      if (!d.weightKg || d.weightKg <= 0) return this.modalError.set('pressoirs.errWeight');
      request = {
        action: 'UPDATE', weightKg: Number(d.weightKg), quality: d.quality,
        acidityPercent: this.num(d.acidityPercent), notes: d.notes.trim() || null,
      };
    }
    this.sendReceipt(d.tour, request, d.mode === 'REFUSE' ? translate('pressoirs.doneRefused') : translate('pressoirs.doneCorrected'), () => this.receiptDraft.set(null));
  }

  validateReceipt(tour: PressoirTour): void {
    this.sendReceipt(tour, { action: 'VALIDATE' }, translate('pressoirs.doneValidated'));
  }

  closeReceipt(tour: PressoirTour): void {
    if (!confirm(translate('pressoirs.confirmClose'))) return;
    this.sendReceipt(tour, { action: 'CLOSE' }, translate('pressoirs.doneClosed'));
  }

  private sendReceipt(tour: PressoirTour, request: ReceiptUpdateRequest, done: string, after?: () => void): void {
    this.saving.set(true);
    this.modalError.set(null);
    this.error.set(null);
    this.api.updateReceipt(tour.tourId, request).pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(`${done} TRN-${tour.tourId.slice(0, 8).toUpperCase()}`);
        after?.();
        this.load(true);
      },
      error: (e) => {
        const text = this.message(e, 'pressoirs.errUpdate');
        if (after) this.modalError.set(text); else this.error.set(text);
      },
    });
  }

  // ------------------------------------------------------------------ incidents de livraison

  openIncident(pressoir: PressoirOverview, tour: PressoirTour): void {
    this.modalError.set(null);
    this.incidentDraft.set({ pressoir, tour, type: this.incidentTypes[0], priority: 'MEDIUM', description: '' });
  }

  patchIncident(p: Partial<IncidentDraft>): void {
    const d = this.incidentDraft();
    if (d) this.incidentDraft.set({ ...d, ...p });
  }

  closeIncident(): void {
    if (!this.saving()) this.incidentDraft.set(null);
  }

  submitIncident(): void {
    const d = this.incidentDraft();
    if (!d) return;
    if (d.description.trim().length < 10) return this.modalError.set('pressoirs.errDescription');
    this.saving.set(true);
    this.activity.reportIncident({ tourId: d.tour.tourId, type: d.type, priority: d.priority, description: d.description.trim() })
      .pipe(finalize(() => this.saving.set(false))).subscribe({
        next: () => {
          this.success.set(translate('pressoirs.incidentSent'));
          this.incidentDraft.set(null);
          this.load(true);
        },
        error: (e) => this.modalError.set(this.message(e, 'pressoirs.errIncident')),
      });
  }

  changeIncidentStatus(incident: Incident, status: IncidentStatus, note?: string): void {
    this.saving.set(true);
    this.activity.updateIncident(incident.id, { status, resolutionNote: note?.trim() || undefined })
      .pipe(finalize(() => this.saving.set(false))).subscribe({
        next: () => { this.success.set(translate('pressoirs.incidentUpdated')); this.load(true); },
        error: (e) => this.error.set(this.message(e, 'pressoirs.errIncidentUpdate')),
      });
  }

  incidentStatusLabel(s: IncidentStatus): string {
    return s === 'IN_PROGRESS' ? translate('pressoirs.takenOver') : enumLabel('incidentStatus', s);
  }

  priorityLabel(p: IncidentPriority): string {
    return enumLabel('incidentPriority', p);
  }

  // ------------------------------------------------------------------ utilitaires

  private num(value: number | null): number | null {
    return value === null || (value as unknown) === '' ? null : Number(value);
  }

  private message(e: unknown, fallback: string): string {
    if (e instanceof HttpErrorResponse) {
      if (e.status === 0) return 'common.errors.unreachable';
      const body = e.error as { error?: string; message?: string } | null;
      return body?.error || body?.message || fallback;
    }
    return fallback;
  }
}
