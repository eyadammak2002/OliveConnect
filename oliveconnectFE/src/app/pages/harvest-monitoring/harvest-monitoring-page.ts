import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { enumLabel, locale, translate } from '../../i18n/i18n.service';
import { HttpErrorResponse } from '@angular/common/http';
import {
  HarvestGranularity, HarvestMonitoring, HarvestOperation, HarvestPeriod, OrchardHarvestProgress,
} from '../../models/harvest-monitoring.model';
import { TourStatus } from '../../models/tour.model';
import { HarvestMonitoringService } from '../../services/harvest-monitoring.service';

type RangeKey = 'SEASON' | 'YEAR' | 'LAST_YEAR' | 'CUSTOM';
type ProgressView = 'ORCHARD' | 'PERIOD';

interface DonutSegment {
  key: string;
  label: string;
  kg: number;
  percent: number;
  color: string;
}

/** Couleurs du donut (ordre fixe, validé daltonisme) ; gris réservés aux regroupements. */
const SHARE_COLORS = ['#2a6b3c', '#8db85a', '#4a8a35', '#a5c35a', '#5e7f22'];
const OTHERS_COLOR = '#9aa79c';
const UNALLOCATED_COLOR = '#d3d8d0';
const MAX_SHARES = SHARE_COLORS.length;
const RECENT_PREVIEW = 4;

@Component({
  selector: 'app-harvest-monitoring-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe],
  templateUrl: './harvest-monitoring-page.html',
  // Styles du tableau de bord administrateur réutilisés tels quels, puis spécificités de la page.
  styleUrls: ['../admin-dashboard/admin-dashboard-page.css', './harvest-monitoring-page.css'],
})
export class HarvestMonitoringPage implements OnInit {
  private readonly api = inject(HarvestMonitoringService);

  readonly rangeOptions: { value: RangeKey; label: string }[] = [
    { value: 'SEASON', label: 'stats.period.season' },
    { value: 'YEAR', label: 'stats.period.year' },
    { value: 'LAST_YEAR', label: 'monitoring.lastYear' },
    { value: 'CUSTOM', label: 'stats.period.custom' },
  ];
  readonly granularityOptions: { value: HarvestGranularity; label: string }[] = [
    { value: 'DAY', label: 'monitoring.byDay' },
    { value: 'WEEK', label: 'monitoring.byWeek' },
    { value: 'MONTH', label: 'monitoring.byMonth' },
  ];

  readonly range = signal<RangeKey>('SEASON');
  readonly customFrom = signal('');
  readonly customTo = signal('');
  readonly granularity = signal<HarvestGranularity | null>(null);
  readonly view = signal<ProgressView>('ORCHARD');
  readonly data = signal<HarvestMonitoring | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly selected = signal<OrchardHarvestProgress | null>(null);
  readonly showAllOperations = signal(false);
  readonly hoverIndex = signal<number | null>(null);
  private requestId = 0;

  readonly bounds = computed(() => this.rangeBounds(this.range()));
  readonly rangeDays = computed(() => {
    const { from, to } = this.bounds();
    return from && to ? Math.round((this.parseDay(to).getTime() - this.parseDay(from).getTime()) / 86400000) + 1 : 0;
  });

  /* ----- KPI ----- */
  readonly summary = computed(() => this.data()?.summary ?? null);
  readonly completedTrend = computed(() => {
    const summary = this.summary();
    return summary ? this.trend(summary.completedCount, summary.previousCompletedCount) : null;
  });
  readonly quantityTrend = computed(() => {
    const summary = this.summary();
    return summary ? this.trend(summary.totalHarvestedKg, summary.previousHarvestedKg) : null;
  });
  readonly orchardCoverage = computed(() => {
    const summary = this.summary();
    return summary && summary.totalOrchards > 0
      ? Math.min(100, Math.round(summary.orchardsWithActivity / summary.totalOrchards * 100)) : null;
  });

  /* ----- Avancement ----- */
  readonly orchards = computed(() => this.data()?.orchards ?? []);
  readonly activePeriods = computed(() => (this.data()?.evolution ?? []).filter((period) => period.toursCount > 0 || period.harvestedKg > 0));
  readonly periodTotal = computed(() => this.data()?.summary.totalHarvestedKg ?? 0);

  /* ----- Répartition ----- */
  readonly donut = computed(() => {
    const distribution = this.data()?.distribution;
    const total = distribution?.totalKg ?? 0;
    if (!distribution || total <= 0) return { total: 0, segments: [] as DonutSegment[], background: 'conic-gradient(#edf1ec 0% 100%)' };
    const shares = distribution.shares;
    const segments: DonutSegment[] = shares.slice(0, MAX_SHARES).map((share, index) => ({
      key: share.orchardId,
      label: share.orchardName ?? translate('stats.unnamedOrchard'),
      kg: share.harvestedKg,
      percent: share.percent,
      color: SHARE_COLORS[index],
    }));
    const others = shares.slice(MAX_SHARES);
    if (others.length) {
      const kg = others.reduce((sum, share) => sum + share.harvestedKg, 0);
      segments.push({ key: 'others', label: translate('stats.donut.others', { count: others.length }), kg, percent: this.percent(kg, total), color: OTHERS_COLOR });
    }
    if (distribution.unallocatedKg > 0) {
      segments.push({
        key: 'unallocated', label: translate('monitoring.unallocated'), kg: distribution.unallocatedKg,
        percent: this.percent(distribution.unallocatedKg, total), color: UNALLOCATED_COLOR,
      });
    }
    // Arcs proportionnels aux quantités, séparés par un fin liseré blanc.
    const gap = segments.length > 1 ? .6 : 0;
    let cursor = 0;
    const stops = segments.map((segment) => {
      const from = cursor;
      cursor += segment.kg / total * 100;
      const to = Math.max(from, cursor - gap);
      return `${segment.color} ${from.toFixed(2)}% ${to.toFixed(2)}%, #fff ${to.toFixed(2)}% ${cursor.toFixed(2)}%`;
    });
    return { total, segments, background: `conic-gradient(${stops.join(', ')})` };
  });

  /* ----- Évolution (quantité cumulée, arrêtée à aujourd'hui ou à la dernière récolte enregistrée) ----- */
  readonly chartTicks = [1, .75, .5, .25, 0];
  readonly evolution = computed(() => {
    const all = this.data()?.evolution ?? [];
    const today = this.isoDay(new Date());
    const lastWithData = all.filter((period) => period.harvestedKg > 0).at(-1)?.start ?? '';
    const cutoff = lastWithData > today ? lastWithData : today;
    const periods = all.filter((period) => period.start <= cutoff);
    let cumulative = 0;
    return periods.map((period) => {
      cumulative += period.harvestedKg;
      return { period, cumulative };
    });
  });
  readonly evolutionTotal = computed(() => this.evolution().at(-1)?.cumulative ?? 0);
  readonly chartMax = computed(() => this.niceMax(this.evolutionTotal()));
  readonly chart = computed(() => {
    const points = this.evolution();
    const width = 700;
    const top = 10;
    const bottom = 190;
    const max = this.chartMax();
    const step = points.length > 1 ? width / (points.length - 1) : 0;
    const coords = points.map((point, index) => ({
      x: points.length > 1 ? index * step : width / 2,
      y: bottom - point.cumulative / max * (bottom - top),
      ...point,
    }));
    const line = coords.map((point, index) => `${index ? 'L' : 'M'} ${point.x.toFixed(1)} ${point.y.toFixed(1)}`).join(' ');
    const area = coords.length ? `${line} L ${coords.at(-1)!.x.toFixed(1)} ${bottom} L ${coords[0].x.toFixed(1)} ${bottom} Z` : '';
    const labelEvery = Math.max(1, Math.ceil(coords.length / 8));
    return { coords, line, area, labelEvery, step };
  });
  readonly hovered = computed(() => {
    const index = this.hoverIndex();
    return index === null ? null : this.chart().coords[index] ?? null;
  });

  /* ----- Dernières opérations ----- */
  readonly operations = computed(() => {
    const all = this.data()?.recentOperations ?? [];
    return this.showAllOperations() ? all : all.slice(0, RECENT_PREVIEW);
  });
  readonly hasMoreOperations = computed(() => (this.data()?.recentOperations.length ?? 0) > RECENT_PREVIEW);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    const { from, to } = this.bounds();
    if (!from || !to) return;
    if (to < from) {
      this.error.set('stats.errEndBeforeStart');
      return;
    }
    const id = ++this.requestId;
    this.loading.set(true);
    this.error.set('');
    this.api.load(from, to, this.granularity()).subscribe({
      next: (data) => {
        if (id !== this.requestId) return;
        this.data.set(data);
        this.loading.set(false);
        this.hoverIndex.set(null);
      },
      error: (error: HttpErrorResponse) => {
        if (id !== this.requestId) return;
        this.loading.set(false);
        this.error.set(error.status === 0
          ? 'common.errors.unreachable'
          : error.error?.error ?? 'monitoring.errLoad');
      },
    });
  }

  setRange(value: RangeKey): void {
    if (value === 'CUSTOM' && !this.customFrom()) {
      const { from, to } = this.rangeBounds('SEASON');
      this.customFrom.set(from);
      this.customTo.set(to);
    }
    this.range.set(value);
    this.granularity.set(null);
    this.load();
  }

  setCustom(field: 'from' | 'to', value: string): void {
    (field === 'from' ? this.customFrom : this.customTo).set(value);
    this.granularity.set(null);
    this.load();
  }

  setGranularity(value: string): void {
    this.granularity.set(value as HarvestGranularity);
    this.load();
  }

  setView(value: ProgressView): void {
    this.view.set(value);
  }

  openDetails(orchard: OrchardHarvestProgress): void {
    this.selected.set(orchard);
  }

  closeDetails(): void {
    this.selected.set(null);
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeDetails();
  }

  hoverAt(event: MouseEvent, plot: HTMLElement): void {
    const coords = this.chart().coords;
    if (!coords.length) return;
    const rect = plot.getBoundingClientRect();
    const x = (event.clientX - rect.left) / rect.width * 700;
    const index = this.chart().step ? Math.round(x / this.chart().step) : 0;
    this.hoverIndex.set(Math.min(Math.max(index, 0), coords.length - 1));
  }

  /* ----- Formatage ----- */

  kg(value: number | null | undefined): string {
    return value === null || value === undefined ? '—'
      : new Intl.NumberFormat(locale(), { maximumFractionDigits: value < 100 ? 1 : 0 }).format(value);
  }

  area(value: number | null): string {
    return value === null ? '—' : `${new Intl.NumberFormat(locale(), { maximumFractionDigits: 2 }).format(value)} ha`;
  }

  axisLabel(value: number): string {
    return new Intl.NumberFormat(locale(), { notation: value >= 100000 ? 'compact' : 'standard', maximumFractionDigits: 1 }).format(value);
  }

  periodLabel(period: HarvestPeriod, short = false): string {
    const start = this.parseDay(period.start);
    const granularity = this.data()?.granularity ?? 'DAY';
    if (granularity === 'MONTH') {
      return new Intl.DateTimeFormat(locale(), short ? { month: 'short' } : { month: 'long', year: 'numeric' }).format(start);
    }
    const day = new Intl.DateTimeFormat(locale(), { day: 'numeric', month: 'short' }).format(start);
    if (granularity === 'DAY' || short) return day;
    const last = this.parseDay(period.end);
    last.setDate(last.getDate() - 1);
    return `${day} – ${new Intl.DateTimeFormat(locale(), { day: 'numeric', month: 'short' }).format(last)}`;
  }

  statusLabel(status: TourStatus | string | null): string {
    if (!status) return '—';
    const tour = enumLabel('tourStatus', status, status);
    return tour !== status ? tour : enumLabel('requestStatus', status, status);
  }

  operationTitle(operation: HarvestOperation): string {
    const verb = operation.status === 'COMPLETED' ? translate('monitoring.op.done')
      : operation.status === 'IN_PROGRESS' ? (operation.quantityKg ? translate('monitoring.op.recorded') : translate('monitoring.op.started'))
        : translate('monitoring.op.planned');
    const names = operation.orchardNames;
    const place = names.length > 2 ? `${names.slice(0, 2).join(', ')} +${names.length - 2}` : names.join(', ');
    return place ? `${verb} — ${place}` : verb;
  }

  relativeTime(date: string | null): string {
    if (!date) return '—';
    const minutes = Math.round((Date.now() - new Date(date).getTime()) / 60000);
    if (minutes < 0) return translate('monitoring.plannedOn', { date: new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(date)) });
    if (minutes < 1) return translate('common.justNow');
    if (minutes < 60) return translate('common.minutesAgo', { count: minutes });
    const hours = Math.round(minutes / 60);
    if (hours < 24) return translate('common.hoursAgo', { count: hours });
    const days = Math.round(hours / 24);
    if (days < 30) return translate('common.daysAgo', { count: days });
    return new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(date));
  }

  barWidth(percent: number): number {
    return Math.min(100, Math.max(0, percent));
  }

  sharePercent(kg: number): number {
    return this.percent(kg, this.periodTotal());
  }

  /* ----- Utilitaires ----- */

  private trend(current: number, previous: number | null): number | null {
    return previous && previous > 0 ? Math.round((current - previous) / previous * 100) : null;
  }

  private percent(value: number, total: number): number {
    return total > 0 ? Math.round(value / total * 1000) / 10 : 0;
  }

  private niceMax(value: number): number {
    if (value <= 0) return 1000;
    const step = Math.pow(10, Math.floor(Math.log10(value)));
    for (const factor of [1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10]) {
      if (factor * step >= value * 1.05) return factor * step;
    }
    return 10 * step;
  }

  /** Mêmes bornes que le serveur : la saison va de septembre à février inclus. */
  private rangeBounds(range: RangeKey): { from: string; to: string } {
    const now = new Date();
    const year = now.getFullYear();
    switch (range) {
      case 'SEASON': {
        const seasonYear = now.getMonth() >= 8 ? year : year - 1;
        return { from: this.isoDay(new Date(seasonYear, 8, 1)), to: this.isoDay(new Date(seasonYear + 1, 2, 0)) };
      }
      case 'YEAR':
        return { from: `${year}-01-01`, to: `${year}-12-31` };
      case 'LAST_YEAR':
        return { from: `${year - 1}-01-01`, to: `${year - 1}-12-31` };
      default:
        return { from: this.customFrom(), to: this.customTo() };
    }
  }

  private isoDay(date: Date): string {
    const pad = (value: number) => value.toString().padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
  }

  private parseDay(value: string): Date {
    const [year, month, day] = value.split('-').map(Number);
    return new Date(year, month - 1, day);
  }
}
