import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { enumLabel, locale, translate } from '../../i18n/i18n.service';
import { Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { DatePipe, DecimalPipe, registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { HarvestRequestService } from '../../services/harvest-request.service';
import { OrchardService } from '../../services/orchard.service';
import { DayAvailability, DaySlot, HarvestRequest, HarvestRequestStatus, HarvestRequestType } from '../../models/harvest-request.model';

export interface PipelineStep { label: string; state: 'done' | 'active' | 'todo'; }
interface CalendarCell { date: string; day: number; available: boolean; freeSlots: number; past: boolean; }

const pad = (n: number): string => String(n).padStart(2, '0');
const isoDay = (d: Date): string => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const PIPELINE_LABELS = ['requests.step.s0', 'requests.step.s1', 'requests.step.s2', 'requests.step.s3', 'requests.step.s4'];
import { Orchard } from '../../models/orchard.model';
import { AuthService } from '../../services/auth.service';
import { NotificationsService } from '../../services/notifications.service';

/** Types de notification qui modifient l'état d'une demande ou de sa frise d'avancement. */
const LIVE_TYPES = /^(HARVEST_REQUEST_|TOUR_|RECEIPT_|ORCHARD_HARVEST_|FIELD_INCIDENT_FARMER)/;

@Component({
  selector: 'app-harvest-requests-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, ReactiveFormsModule],
  templateUrl: './harvest-requests-page.html',
  styleUrl: './harvest-requests-page.css',
})
export class HarvestRequestsPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(HarvestRequestService);
  private readonly orchardService = inject(OrchardService);
  private readonly authService = inject(AuthService);
  private readonly notifications = inject(NotificationsService);

  readonly requests = signal<HarvestRequest[]>([]);
  readonly orchards = signal<Orchard[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly editingId = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);
  readonly statusFilter = signal('');
  readonly urgentOnly = signal(false);
  readonly searchTerm = signal('');
  readonly isManager = computed(() => this.authService.currentUser()?.role === 'COLLECTION_MANAGER');
  readonly filteredRequests = computed(() => {
    const term = this.searchTerm().trim().toLocaleLowerCase();
    return this.requests().filter((request) =>
      (!this.urgentOnly() || request.requestType === 'URGENT')
      && (!term || `${request.farmerName} ${request.orchardName}`.toLocaleLowerCase().includes(term)));
  });

  readonly form = this.fb.nonNullable.group({
    orchardId: ['', Validators.required],
    requestType: ['PLANNED' as HarvestRequestType, Validators.required],
    preferredDate: [''],
    preferredHour: [null as number | null],
    urgencyReason: ['', Validators.maxLength(1000)],
    estimatedQuantityKg: [100, [Validators.required, Validators.min(1), Validators.max(1000000)]],
    notes: ['', Validators.maxLength(1000)],
  });

  /* ---------------------------------------------------------------- calendrier des créneaux */
  get weekDays(): string[] {
    return Array.from({ length: 7 }, (_, i) => {
      const label = new Intl.DateTimeFormat(locale(), { weekday: 'short' }).format(new Date(2024, 0, 1 + i)).replace('.', '');
      return label.charAt(0).toUpperCase() + label.slice(1);
    });
  }
  readonly calendarMonth = signal(new Date(new Date().getFullYear(), new Date().getMonth(), 1));
  readonly availability = signal<Map<string, DayAvailability>>(new Map());
  readonly calendarLoading = signal(false);
  readonly slotDate = signal<string | null>(null);
  readonly slots = signal<DaySlot[]>([]);
  readonly slotsLoading = signal(false);
  readonly selectedDate = signal('');
  readonly selectedHour = signal<number | null>(null);

  readonly monthLabel = computed(() =>
    this.calendarMonth().toLocaleDateString(locale(), { month: 'long', year: 'numeric' }));
  readonly canGoBack = computed(() => {
    const now = new Date();
    return this.calendarMonth() > new Date(now.getFullYear(), now.getMonth(), 1);
  });
  readonly cells = computed<(CalendarCell | null)[]>(() => {
    const first = this.calendarMonth();
    const days = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate();
    const offset = (first.getDay() + 6) % 7; // lundi = 0
    const today = isoDay(new Date());
    const cells: (CalendarCell | null)[] = Array.from({ length: offset }, () => null);
    for (let d = 1; d <= days; d++) {
      const date = isoDay(new Date(first.getFullYear(), first.getMonth(), d));
      const info = this.availability().get(date);
      const past = date < today;
      cells.push({ date, day: d, past, available: !past && !!info?.available, freeSlots: info?.freeSlots ?? 0 });
    }
    return cells;
  });

  ngOnInit(): void {
    this.load();
    if (!this.isManager()) this.loadAvailability();
  }

  loadAvailability(): void {
    const m = this.calendarMonth();
    this.calendarLoading.set(true);
    this.service.availability(`${m.getFullYear()}-${pad(m.getMonth() + 1)}`)
      .pipe(finalize(() => this.calendarLoading.set(false)))
      .subscribe({
        next: (days) => this.availability.set(new Map(days.map((d) => [d.date, d]))),
        error: (error) => this.showError(error),
      });
  }

  changeMonth(delta: number): void {
    const m = this.calendarMonth();
    this.calendarMonth.set(new Date(m.getFullYear(), m.getMonth() + delta, 1));
    this.loadAvailability();
  }

  /** Jour vert : ouvre l'emploi du temps 08:00-17:00 de la journée. */
  openDay(cell: CalendarCell): void {
    if (!cell.available && cell.date !== this.selectedDate()) return;
    this.slotDate.set(cell.date);
    this.slots.set([]);
    this.slotsLoading.set(true);
    this.service.daySchedule(cell.date)
      .pipe(finalize(() => this.slotsLoading.set(false)))
      .subscribe({ next: (slots) => this.slots.set(slots), error: (error) => this.showError(error) });
  }

  /** Un créneau libre, ou celui de la demande en cours de modification, peut être choisi. */
  canPick(slot: DaySlot): boolean {
    if (slot.past) return false;
    return slot.free || (!!this.editingId() && slot.requestId === this.editingId());
  }

  pickSlot(slot: DaySlot): void {
    if (!this.canPick(slot) || !this.slotDate()) return;
    this.selectedDate.set(this.slotDate()!);
    this.selectedHour.set(slot.hour);
    this.form.patchValue({ preferredDate: this.slotDate()!, preferredHour: slot.hour });
    this.slotDate.set(null);
  }

  closeSlots(): void {
    this.slotDate.set(null);
  }

  slotLabel(hour: number | null): string {
    return hour === null ? '' : `${pad(hour)}:00 – ${pad(hour + 1)}:00`;
  }

  /* ---------------------------------------------------------------- suivi en étapes */
  /** Annulée / refusée : pas d'étapes, un simple état final. */
  closedLabel(request: HarvestRequest): string | null {
    if (request.status !== 'CANCELLED') return null;
    return request.rejectionReason ? translate('requests.closedRejected') : translate('requests.closedCancelled');
  }

  pipeline(request: HarvestRequest): PipelineStep[] {
    let current = 0;
    if (request.status === 'APPROVED') current = 1;
    if (request.status === 'SCHEDULED') current = 2;
    if (request.tourStatus === 'IN_PROGRESS') current = 3;
    if (request.status === 'COMPLETED' || request.tourStatus === 'COMPLETED') current = 4;
    // Réception validée par le pressoir : « Livrée au pressoir » est franchie, toutes les étapes sont cochées.
    if (current === 4 && request.receiptValidated) current = PIPELINE_LABELS.length;
    // Étapes franchies en vert, étape courante lumineuse (« Livrée » reste en cours tant que le pressoir n'a pas validé).
    return PIPELINE_LABELS.map((label, i) => ({ label, state: i < current ? 'done' : i === current ? 'active' : 'todo' }));
  }

  /**
   * Temps réel : une notification qui touche une demande (validation, planification, récolte, réception au
   * pressoir…) recharge la liste sans F5, pour que la frise d'avancement suive l'état réel.
   */
  private readonly liveRefresh = effect(() => {
    const notification = this.notifications.lastReceived();
    if (!notification || !LIVE_TYPES.test(notification.type)) return;
    untracked(() => this.reloadRequests());
  });

  /** Recharge les demandes sans indicateur de chargement (mise à jour silencieuse). */
  private reloadRequests(): void {
    const requests$ = this.isManager()
      ? this.service.findQueue(this.statusFilter() || undefined, this.urgentOnly() ? 'URGENT' : undefined)
      : this.service.findMine();
    requests$.subscribe({ next: (requests) => this.requests.set(requests) });
  }

  load(): void {
    this.loading.set(true);
    const requests$ = this.isManager()
      ? this.service.findQueue(this.statusFilter() || undefined, this.urgentOnly() ? 'URGENT' : undefined)
      : this.service.findMine();
    requests$
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (requests) => this.requests.set(requests),
        error: (error) => this.showError(error),
      });
    if (!this.isManager()) {
      this.orchardService.findMine().subscribe({
        next: (orchards) => this.orchards.set(orchards),
        error: (error) => this.showError(error),
      });
    }
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    const raw = this.form.getRawValue();
    if (raw.requestType === 'PLANNED' && (!raw.preferredDate || raw.preferredHour === null)) {
      this.error.set('requests.errSlot');
      this.saving.set(false);
      return;
    }
    const request = {
      orchardId: raw.orchardId,
      requestType: raw.requestType,
      preferredDate: raw.requestType === 'PLANNED' && raw.preferredDate ? raw.preferredDate : null,
      preferredHour: raw.requestType === 'PLANNED' ? raw.preferredHour : null,
      estimatedQuantityKg: Number(raw.estimatedQuantityKg),
      notes: raw.notes.trim() || null,
      urgencyReason: raw.requestType === 'URGENT' ? raw.urgencyReason.trim() || null : null,
    };
    const id = this.editingId();
    const operation = id ? this.service.update(id, request) : this.service.create(request);
    operation.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.success.set(id
          ? 'requests.updated'
          : 'requests.sent');
        this.cancelEdit();
        this.load();
        this.loadAvailability();
      },
      error: (error) => this.showError(error),
    });
  }

  edit(request: HarvestRequest): void {
    if (!this.canEdit(request)) return;
    this.editingId.set(request.id);
    this.error.set(null);
    this.success.set(null);
    this.form.reset({
      orchardId: request.orchardId,
      requestType: request.requestType,
      preferredDate: request.preferredDate ?? '',
      preferredHour: request.preferredHour,
      estimatedQuantityKg: request.estimatedQuantityKg,
      notes: request.notes ?? '',
      urgencyReason: request.urgencyReason ?? '',
    });
    this.selectedDate.set(request.preferredDate ?? '');
    this.selectedHour.set(request.preferredHour);
    if (request.preferredDate) {
      const [y, m] = request.preferredDate.split('-').map(Number);
      this.calendarMonth.set(new Date(y, m - 1, 1));
      this.loadAvailability();
    }
  }

  cancelEdit(): void {
    this.editingId.set(null);
    this.selectedDate.set('');
    this.selectedHour.set(null);
    this.form.reset({
      orchardId: '',
      requestType: 'PLANNED',
      preferredDate: '',
      preferredHour: null,
      estimatedQuantityKg: 100,
      notes: '',
      urgencyReason: '',
    });
  }

  cancelRequest(request: HarvestRequest): void {
    if (!this.canEdit(request)) return;
    if (!confirm(translate('requests.confirmCancel', { name: request.orchardName }))) return;
    this.service.cancel(request.id).subscribe({
      next: () => {
        this.success.set('requests.cancelled');
        this.load();
        this.loadAvailability();
      },
      error: (error) => this.showError(error),
    });
  }

  typeLabel(type: HarvestRequestType): string {
    return enumLabel('requestTypeLong', type);
  }

  statusLabel(status: HarvestRequestStatus): string {
    return enumLabel('requestStatus', status);
  }

  canEdit(request: HarvestRequest): boolean {
    return ['PENDING', 'APPROVED', 'SCHEDULED'].includes(request.status)
      && !['IN_PROGRESS', 'COMPLETED', 'CANCELLED'].includes(request.tourStatus ?? '');
  }

  setStatusFilter(value: string): void {
    this.statusFilter.set(value);
    this.load();
  }

  setUrgentOnly(value: boolean): void {
    this.urgentOnly.set(value);
    this.load();
  }

  setSearch(value: string): void {
    this.searchTerm.set(value);
  }

  approveRequest(request: HarvestRequest): void {
    this.service.approve(request.id).subscribe({
      next: () => { this.success.set('requests.accepted'); this.load(); },
      error: (error) => this.showError(error),
    });
  }

  rejectRequest(request: HarvestRequest): void {
    const reason = prompt(translate('requests.rejectPrompt', { name: request.orchardName }));
    if (reason === null) return;
    this.service.reject(request.id, reason.trim() || null).subscribe({
      next: () => { this.success.set('requests.rejected'); this.load(); },
      error: (error) => this.showError(error),
    });
  }

  private showError(error: { status?: number; error?: { error?: string } }): void {
    if (error.status === 0) {
      this.error.set('common.errors.unreachable');
    } else {
      this.error.set(error.error?.error ?? 'requests.errProcess');
    }
  }
}
