import { TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, LocaleDatePipe } from '../../../i18n/i18n.pipes';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, effect, inject, output, signal } from '@angular/core';
import { locale, translate } from '../../../i18n/i18n.service';
import { FormsModule } from '@angular/forms';
import { Subscription, finalize } from 'rxjs';
import * as L from 'leaflet';
import { OC_MAP_COLORS, createOliveMap, ocMarkerIcon } from '../../../components/olive-map/olive-map';
import { TourService } from '../../../services/tour.service';
import {
  AvailableResource, CalendarDaySummary, OptimizedRoute, PlanningContext, PlanningRequest, PressoirCapacity, ResourceCategory, Tour,
  TourSubmission,
} from '../../../models/tour.model';

interface CalendarCell {
  date: string;
  day: number;
  info: CalendarDaySummary | null;
  kind: 'normal' | 'rain' | 'blocked' | 'loading';
}

type MultiCategory = 'TRACTOR' | 'BENNE' | 'WORKER' | 'EQUIPMENT';

/** Rendement moyen d'un ouvrier saisonnier (kg d'olives récoltés par jour). */
const KG_PER_WORKER_PER_DAY = 300;

@Component({
  selector: 'app-tour-planner',
  imports: [TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, LocaleDatePipe, FormsModule],
  templateUrl: './tour-planner.html',
  styleUrl: './tour-planner.css',
})
export class TourPlanner implements OnInit, OnDestroy {
  private readonly service = inject(TourService);

  /** Émis après création/modification d'une tournée, pour rafraîchir la liste de la page. */
  readonly saved = output<void>();

  get weekDays(): string[] {
    return Array.from({ length: 7 }, (_, i) => {
      const label = new Intl.DateTimeFormat(locale(), { weekday: 'short' }).format(new Date(2024, 0, 1 + i)).replace('.', '');
      return label.charAt(0).toUpperCase() + label.slice(1);
    });
  }
  readonly month = signal(this.startOfMonth(new Date()));
  readonly days = signal<CalendarDaySummary[]>([]);
  readonly calendarLoading = signal(false);
  readonly calendarError = signal<string | null>(null);

  readonly selectedDate = signal<string | null>(null);
  readonly context = signal<PlanningContext | null>(null);
  readonly contextLoading = signal(false);
  readonly editingTour = signal<Tour | null>(null);

  // Sélections du formulaire
  readonly pressoirId = signal('');
  readonly orderedRequestIds = signal<string[]>([]);
  readonly teamLeaderId = signal('');
  readonly selected = signal<Record<MultiCategory, string[]>>({ TRACTOR: [], BENNE: [], WORKER: [], EQUIPMENT: [] });
  readonly rainAcknowledged = signal(false);
  departureTime = '07:00';
  notes = '';

  readonly optimizing = signal(false);
  readonly routeDistanceKm = signal<number | null>(null);
  /** Dernier itinéraire optimisé, affiché tant que l'ordre n'est pas modifié à la main. */
  readonly optimizedRoute = signal<OptimizedRoute | null>(null);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly toast = signal<string | null>(null);

  private calendarSub?: Subscription;
  private contextSub?: Subscription;
  private toastTimer?: ReturnType<typeof setTimeout>;
  private map?: L.Map;
  private mapLayer?: L.LayerGroup;

  @ViewChild('mapElement') set mapElement(element: ElementRef<HTMLDivElement> | undefined) {
    if (element && !this.map) {
      this.map = createOliveMap(element.nativeElement, {
        center: [34.7406, 10.7603],
        zoom: 9,
        recenter: { title: () => translate('planner.recenter'), onClick: () => this.fitRoute() },
      });
      this.mapLayer = L.layerGroup().addTo(this.map);
      setTimeout(() => { this.map?.invalidateSize(); this.renderMap(); });
    } else if (!element && this.map) {
      this.map.remove();
      this.map = undefined;
      this.mapLayer = undefined;
    }
  }

  // ------------------------------------------------------------------ calendrier

  readonly monthLabel = computed(() => this.month().toLocaleDateString(locale(), { month: 'long', year: 'numeric' }));
  readonly canGoBack = computed(() => this.month() > this.startOfMonth(new Date()));
  readonly cells = computed<(CalendarCell | null)[]>(() => {
    const month = this.month();
    const byDate = new Map(this.days().map((day) => [day.date, day]));
    const leading = (month.getDay() + 6) % 7;
    const count = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
    const cells: (CalendarCell | null)[] = Array.from({ length: leading }, () => null);
    for (let day = 1; day <= count; day++) {
      const date = this.isoDate(new Date(month.getFullYear(), month.getMonth(), day));
      const info = byDate.get(date) ?? null;
      const kind = !info ? 'loading' : info.isBlocked || info.isPast ? 'blocked' : info.isRainWarning ? 'rain' : 'normal';
      cells.push({ date, day, info, kind });
    }
    return cells;
  });

  // ------------------------------------------------------------------ données dérivées du formulaire

  readonly requestsById = computed(() => new Map((this.context()?.requests ?? []).map((r) => [r.requestId, r])));
  readonly orderedRequests = computed<PlanningRequest[]>(() =>
    this.orderedRequestIds().map((id) => this.requestsById().get(id)).filter((r): r is PlanningRequest => !!r));
  readonly tonnageKg = computed(() =>
    this.orderedRequests().reduce((sum, request) => sum + (request.estimatedQuantityKg ?? 0), 0));
  readonly pressoir = computed<PressoirCapacity | null>(() =>
    this.context()?.pressoirs.find((p) => p.pressoirId === this.pressoirId()) ?? null);
  readonly benneCapacityKg = computed(() => {
    const ids = new Set(this.selected().BENNE);
    return this.resources('BENNE').filter((b) => ids.has(b.id)).reduce((sum, b) => sum + (b.capacityKg ?? 0), 0);
  });
  readonly benneRatio = computed(() => this.ratio(this.tonnageKg(), this.benneCapacityKg()));
  readonly pressoirRatio = computed(() => this.ratio(this.tonnageKg(), this.pressoir()?.remainingCapacityKg ?? 0));
  readonly recommendedWorkers = computed(() =>
    this.tonnageKg() > 0 ? Math.ceil(this.tonnageKg() / KG_PER_WORKER_PER_DAY) : 0);
  readonly rainWarning = computed(() => !!this.context()?.weather.isRainWarning);

  readonly blockingReasons = computed<string[]>(() => {
    const reasons: string[] = [];
    if (!this.orderedRequestIds().length) reasons.push(translate('planner.r.orchard'));
    if (!this.pressoirId()) reasons.push(translate('planner.r.mill'));
    if (!this.teamLeaderId()) reasons.push(translate('planner.r.leader'));
    if (!this.selected().TRACTOR.length) reasons.push(translate('planner.r.tractor'));
    if (!this.selected().BENNE.length) reasons.push(translate('planner.r.benne'));
    else if (this.benneRatio() > 1) reasons.push(translate('planner.r.benneCap'));
    if (this.pressoir() && this.pressoirRatio() > 1) reasons.push(translate('planner.r.millCap'));
    if (this.rainWarning() && !this.rainAcknowledged()) reasons.push(translate('planner.r.rain'));
    return reasons;
  });
  readonly canSubmit = computed(() => !this.blockingReasons().length && !this.saving());

  constructor() {
    effect(() => {
      // Redessine la carte quand l'ordre des étapes ou le pressoir changent.
      this.orderedRequests();
      this.pressoir();
      this.renderMap();
    });
  }

  ngOnInit(): void { this.loadCalendar(); }

  ngOnDestroy(): void {
    this.calendarSub?.unsubscribe();
    this.contextSub?.unsubscribe();
    clearTimeout(this.toastTimer);
    this.map?.remove();
  }

  loadCalendar(): void {
    const month = this.month();
    const key = `${month.getFullYear()}-${String(month.getMonth() + 1).padStart(2, '0')}`;
    this.calendarSub?.unsubscribe();
    this.calendarLoading.set(true);
    this.calendarError.set(null);
    this.calendarSub = this.service.calendarSummary(key, this.editingTour()?.id ?? null)
      .pipe(finalize(() => this.calendarLoading.set(false)))
      .subscribe({
        next: (days) => this.days.set(days),
        error: (error) => this.calendarError.set(this.message(error, 'planner.errCalendar')),
      });
  }

  changeMonth(offset: number): void {
    const current = this.month();
    const next = new Date(current.getFullYear(), current.getMonth() + offset, 1);
    if (next < this.startOfMonth(new Date())) return;
    this.month.set(next);
    this.loadCalendar();
  }

  selectDay(cell: CalendarCell): void {
    if (cell.kind === 'blocked' || cell.kind === 'loading') return;
    this.openDate(cell.date);
  }

  dayTitle(cell: CalendarCell): string {
    const info = cell.info;
    if (!info) return translate('common.loading');
    if (info.isPast) return translate('requests.pastDate');
    const resources = translate('planner.dayResources',
      { bennes: info.availableBennesCount, tractors: info.availableTractorsCount, leaders: info.availableTeamLeadersCount });
    if (info.isBlocked) return translate('planner.dayBlocked', { resources });
    const rain = info.weatherAvailable ? translate('planner.dayRain', { pct: info.rainProbability }) : '';
    return translate('planner.dayTours', { count: info.toursCount, rain, resources });
  }

  // ------------------------------------------------------------------ panneau de planification

  /** Ouvre le panneau en mode modification d'une tournée planifiée. */
  edit(tour: Tour): void {
    if (tour.status !== 'PLANNED') return;
    const date = this.isoDate(new Date(tour.scheduledDate));
    const time = new Date(tour.scheduledDate).toTimeString().slice(0, 5);
    this.editingTour.set(tour);
    this.month.set(this.startOfMonth(new Date(`${date}T00:00`)));
    this.loadCalendar();
    this.openDate(date, () => {
      const stops = [...(tour.stops ?? [])].sort((a, b) => a.stopOrder - b.stopOrder).map((s) => s.requestId);
      this.orderedRequestIds.set(stops.length ? stops : [...tour.harvestRequestIds]);
      this.pressoirId.set(tour.pressoirId ?? '');
      this.teamLeaderId.set(tour.teamLeaderId);
      this.selected.set({
        TRACTOR: [...(tour.tractorIds ?? [])],
        BENNE: [...tour.benneIds],
        WORKER: [...tour.workerIds],
        EQUIPMENT: [...(tour.equipmentIds ?? [])],
      });
      this.departureTime = time;
      this.notes = tour.notes ?? '';
    });
    document.getElementById('tour-planner')?.scrollIntoView({ behavior: 'smooth' });
  }

  closePanel(): void {
    const wasEditing = !!this.editingTour();
    this.contextSub?.unsubscribe();
    this.selectedDate.set(null);
    this.context.set(null);
    this.editingTour.set(null);
    this.resetSelections();
    if (wasEditing) this.loadCalendar();
  }

  togglePressoir(id: string): void {
    this.pressoirId.set(id);
    this.routeDistanceKm.set(null);
    this.optimizedRoute.set(null);
  }

  toggleRequest(id: string, checked: boolean): void {
    this.orderedRequestIds.update((ids) => checked ? [...ids.filter((x) => x !== id), id] : ids.filter((x) => x !== id));
    this.routeDistanceKm.set(null);
    this.optimizedRoute.set(null);
  }

  isRequestSelected(id: string): boolean { return this.orderedRequestIds().includes(id); }

  stopNumber(id: string): number { return this.orderedRequestIds().indexOf(id) + 1; }

  move(index: number, offset: -1 | 1): void {
    this.setRank(this.orderedRequestIds()[index], index + offset + 1);
  }

  /** Rangs proposés dans le menu de priorité (1 à N). */
  readonly ranks = computed(() => this.orderedRequestIds().map((_, i) => i + 1));

  /**
   * Place l'étape au rang choisi ; les autres étapes se décalent, sans doublon.
   * Toute modification manuelle annule l'itinéraire optimisé affiché.
   */
  setRank(requestId: string, rank: number): void {
    this.orderedRequestIds.update((ids) => {
      const from = ids.indexOf(requestId);
      const to = Math.min(Math.max(rank, 1), ids.length) - 1;
      if (from < 0 || from === to) return ids;
      const next = ids.filter((id) => id !== requestId);
      next.splice(to, 0, requestId);
      return next;
    });
    this.routeDistanceKm.set(null);
    this.optimizedRoute.set(null);
  }

  optimize(): void {
    if (!this.pressoirId() || !this.orderedRequestIds().length || this.optimizing()) return;
    this.optimizing.set(true);
    this.error.set(null);
    this.service.optimizeRoute(this.orderedRequestIds(), this.pressoirId())
      .pipe(finalize(() => this.optimizing.set(false)))
      .subscribe({
        next: (route) => {
          // Réordonne réellement les étapes (menus de rang, carte et enregistrement suivent cet ordre).
          const optimized = route.stops.map((stop) => stop.requestId);
          const unlocated = this.orderedRequestIds().filter((id) => !optimized.includes(id));
          this.orderedRequestIds.set([...optimized, ...unlocated]);
          this.routeDistanceKm.set(route.totalDistanceKm);
          this.optimizedRoute.set(route);
          if (route.unlocatedRequestIds.length) {
            this.error.set(translate('planner.unlocated', { count: route.unlocatedRequestIds.length }));
          }
        },
        error: (error) => this.error.set(this.message(error, 'planner.errOptimize')),
      });
  }

  resources(category: ResourceCategory): AvailableResource[] {
    return this.context()?.resources[category] ?? [];
  }

  isSelected(category: MultiCategory, id: string): boolean { return this.selected()[category].includes(id); }

  toggleResource(category: MultiCategory, id: string, checked: boolean): void {
    this.selected.update((current) => ({
      ...current,
      [category]: checked ? [...new Set([...current[category], id])] : current[category].filter((x) => x !== id),
    }));
  }

  submit(): void {
    const date = this.selectedDate();
    if (!date || !this.canSubmit()) return;
    const payload: TourSubmission = {
      harvestRequestIds: this.orderedRequestIds(),
      scheduledDate: new Date(`${date}T${this.departureTime || '07:00'}`).toISOString(),
      teamLeaderId: this.teamLeaderId(),
      pressoirId: this.pressoirId(),
      tractorIds: this.selected().TRACTOR,
      benneIds: this.selected().BENNE,
      workerIds: this.selected().WORKER,
      equipmentIds: this.selected().EQUIPMENT,
      rainWarningAcknowledged: this.rainAcknowledged(),
      resourcesSummary: null,
      notes: this.notes.trim() || null,
    };
    const editing = this.editingTour();
    this.saving.set(true);
    this.error.set(null);
    const request$ = editing ? this.service.update(editing.id, payload) : this.service.create(payload);
    request$.pipe(finalize(() => this.saving.set(false))).subscribe({
      next: () => {
        this.showToast(editing
          ? translate('planner.updated')
          : translate('planner.planned', { date: new Date(`${date}T00:00`).toLocaleDateString(locale()) }));
        this.closePanel();
        this.loadCalendar();
        this.saved.emit();
      },
      error: (error) => this.error.set(this.message(error, 'planner.errSave')),
    });
  }

  gaugeWidth(ratio: number): number { return Math.min(100, Math.round(ratio * 100)); }

  // ------------------------------------------------------------------ privé

  private openDate(date: string, afterLoad?: () => void): void {
    this.selectedDate.set(date);
    this.context.set(null);
    this.resetSelections();
    this.contextLoading.set(true);
    this.contextSub?.unsubscribe();
    this.contextSub = this.service.planningContext(date, this.editingTour()?.id ?? null)
      .pipe(finalize(() => this.contextLoading.set(false)))
      .subscribe({
        next: (context) => {
          this.context.set(context);
          if (context.pressoirs.length === 1) this.pressoirId.set(context.pressoirs[0].pressoirId);
          afterLoad?.();
        },
        error: (error) => this.error.set(this.message(error, 'planner.errDate')),
      });
  }

  private resetSelections(): void {
    this.pressoirId.set('');
    this.orderedRequestIds.set([]);
    this.teamLeaderId.set('');
    this.selected.set({ TRACTOR: [], BENNE: [], WORKER: [], EQUIPMENT: [] });
    this.rainAcknowledged.set(false);
    this.routeDistanceKm.set(null);
    this.optimizedRoute.set(null);
    this.departureTime = '07:00';
    this.notes = '';
    this.error.set(null);
  }

  /** Points de l'itinéraire affiché (vergers dans l'ordre, puis pressoir), pour le recentrage. */
  private routePath: L.LatLngExpression[] = [];

  private renderMap(): void {
    if (!this.map || !this.mapLayer) return;
    this.mapLayer.clearLayers();
    const path: L.LatLngExpression[] = [];
    this.orderedRequests().forEach((request, index) => {
      if (request.latitude === null || request.longitude === null) return;
      const position: L.LatLngExpression = [request.latitude, request.longitude];
      path.push(position);
      const urgent = request.requestType === 'URGENT';
      L.marker(position, {
        icon: ocMarkerIcon({ color: urgent ? OC_MAP_COLORS.red : OC_MAP_COLORS.forest, text: String(index + 1), size: 32 }),
        riseOnHover: true,
      }).bindTooltip(`${index + 1}. ${request.orchardName ?? translate('map.orchard')} — ${request.estimatedQuantityKg ?? 0} kg`)
        .addTo(this.mapLayer!);
    });
    const pressoir = this.pressoir();
    if (pressoir?.latitude != null && pressoir.longitude != null) {
      const position: L.LatLngExpression = [pressoir.latitude, pressoir.longitude];
      path.push(position);
      L.marker(position, {
        icon: ocMarkerIcon({ color: OC_MAP_COLORS.violet, text: 'P', size: 34, shape: 'square' }),
        riseOnHover: true,
      }).bindTooltip(pressoir.pressoirName).addTo(this.mapLayer);
    }
    if (path.length > 1) {
      // Liseré blanc sous le tracé : reste lisible sur l'imagerie satellite.
      L.polyline(path, { color: '#ffffff', weight: 6, opacity: .85, interactive: false }).addTo(this.mapLayer);
      L.polyline(path, { color: OC_MAP_COLORS.forest, weight: 3, dashArray: '6 6', interactive: false }).addTo(this.mapLayer);
    }
    this.routePath = path;
    this.fitRoute();
  }

  private fitRoute(): void {
    if (this.map && this.routePath.length) {
      this.map.fitBounds(L.latLngBounds(this.routePath), { padding: [40, 40], maxZoom: 15 });
    }
  }

  private ratio(value: number, capacity: number): number {
    if (value <= 0) return 0;
    return capacity <= 0 ? Number.POSITIVE_INFINITY : value / capacity;
  }

  private showToast(message: string): void {
    clearTimeout(this.toastTimer);
    this.toast.set(message);
    this.toastTimer = setTimeout(() => this.toast.set(null), 5000);
  }

  private message(error: { status?: number; error?: { error?: string } }, fallback: string): string {
    return error.status === 0 ? 'common.errors.unreachable' : error.error?.error ?? fallback;
  }

  private startOfMonth(date: Date): Date { return new Date(date.getFullYear(), date.getMonth(), 1); }

  private isoDate(date: Date): string {
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }
}
