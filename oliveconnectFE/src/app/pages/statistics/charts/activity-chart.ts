import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { Component, computed, effect, input, signal, untracked } from '@angular/core';
import { ActivityPoint } from '../../../models/admin-stats.model';
import { HarvestGranularity } from '../../../models/harvest-monitoring.model';
import { enumLabel, locale, translate } from '../../../i18n/i18n.service';
import { SERIES_COLORS, bucketLabel, fmtInt, fmtTonnes, linePath, niceMax } from '../stats-format';

type SeriesKey = 'harvested' | 'received' | 'completed';

interface TonnesSeries {
  key: Exclude<SeriesKey, 'completed'>;
  label: string;
  hint: string;
  color: string;
  value: (p: ActivityPoint) => number | null;
  previous: (p: ActivityPoint) => number | null;
}

const W = 760;
const H = 240;
const TOP = 16;
export const COUNT_COLOR = '#6e963f';

/**
 * Évolution de l'activité. Graphique principal en tonnes (axe unique) : récolté (terrain), réceptionné (pressoir), avec la
 * période précédente en pointillés ; un intervalle sans donnée crée une rupture (jamais un faux zéro). Petit
 * multiple aligné en dessous : nombre de collectes terminées (autre unité, autre axe).
 */
@Component({
  imports: [TranslatePipe],
  selector: 'app-stats-activity-chart',
  templateUrl: './activity-chart.html',
  styleUrls: ['./charts.css'],
})
export class StatsActivityChart {
  readonly points = input.required<ActivityPoint[]>();
  readonly granularity = input.required<HarvestGranularity>();
  /** Séries pertinentes pour le profil connecté (les autres ne sont ni tracées ni proposées). */
  readonly seriesKeys = input<readonly string[]>(['harvested', 'received', 'completed']);

  private readonly allSeries: TonnesSeries[] = [
    { key: 'harvested', get label() { return translate('charts.series.harvested'); }, get hint() { return translate('charts.series.harvestedHint'); }, color: SERIES_COLORS[0],
      value: (p) => p.harvestedTonnes, previous: (p) => p.previousHarvestedTonnes },
    { key: 'received', get label() { return translate('charts.series.received'); }, get hint() { return translate('charts.series.receivedHint'); }, color: SERIES_COLORS[2],
      value: (p) => p.receivedTonnes, previous: (p) => p.previousReceivedTonnes },
  ];
  readonly series = computed(() => this.allSeries.filter((s) => this.seriesKeys().includes(s.key)));
  readonly hasCount = computed(() => this.seriesKeys().includes('completed'));
  readonly countColor = COUNT_COLOR;
  readonly hidden = signal<ReadonlySet<SeriesKey>>(new Set());
  readonly compare = signal(true);
  readonly showTable = signal(false);
  /** Plage zoomée [début, fin] en indices de la série complète. */
  readonly zoom = signal<[number, number] | null>(null);
  readonly hover = signal<number | null>(null);
  readonly drag = signal<{ start: number; end: number } | null>(null);

  readonly view = computed(() => {
    const all = this.points();
    const zoom = this.zoom();
    return { offset: zoom ? zoom[0] : 0, points: zoom ? all.slice(zoom[0], zoom[1] + 1) : all };
  });
  readonly hasPrevious = computed(() => this.points().some((p) => this.series().some((s) => s.previous(p) !== null)));
  readonly isEmpty = computed(() => this.points().every((p) => this.series().every((s) => !s.value(p))
    && (!this.hasCount() || !p.completedCollectes)));
  readonly visibleSeries = computed(() => this.series().filter((s) => !this.hidden().has(s.key)));
  readonly showCount = computed(() => this.hasCount() && !this.hidden().has('completed'));
  /** Totaux de la vue ; null si la série n'a aucune donnée (affiché « non renseigné »). */
  readonly totals = computed(() => {
    const points = this.view().points;
    const total = (fn: (p: ActivityPoint) => number | null) => {
      const values = points.map(fn).filter((v): v is number => v !== null);
      return values.length ? Math.round(values.reduce((a, b) => a + b, 0) * 100) / 100 : null;
    };
    return {
      harvested: total((p) => p.harvestedTonnes), received: total((p) => p.receivedTonnes), completed: points.reduce((a, p) => a + p.completedCollectes, 0),
    };
  });

  readonly chart = computed(() => {
    const points = this.view().points;
    const n = points.length;
    const showPrevious = this.compare() && this.hasPrevious();
    let maxValue = 0;
    for (const s of this.visibleSeries()) {
      for (const p of points) maxValue = Math.max(maxValue, s.value(p) ?? 0, showPrevious ? s.previous(p) ?? 0 : 0);
    }
    const max = niceMax(maxValue);
    // Colonnes centrées : alignées avec les barres du multiple inférieur.
    const x = (i: number) => ((i + 0.5) / n) * W;
    const y = (v: number) => H - (v / max) * (H - TOP);
    const lines = this.visibleSeries().map((s) => {
      const coords = points.map((p, i) => { const v = s.value(p); return v === null ? null : { x: x(i), y: y(v) }; });
      const previousPath = showPrevious
        ? linePath(points.map((p, i) => { const v = s.previous(p); return v === null ? null : { x: x(i), y: y(v) }; })) : '';
      return { ...s, line: linePath(coords), area: s.key === 'harvested' ? this.areaPath(coords) : '', previousPath,
        dots: coords.map((c, i) => this.isolated(coords, i) ? c : null) };
    });
    let peak: { index: number; value: number } | null = null;
    if (this.visibleSeries().some((s) => s.key === 'harvested')) {
      points.forEach((p, i) => {
        const v = p.harvestedTonnes;
        if (v !== null && v > 0 && (!peak || v > peak.value)) peak = { index: i, value: v };
      });
    }
    const countMax = niceMax(Math.max(1, ...points.map((p) => Math.max(p.completedCollectes, showPrevious ? p.previousCompletedCollectes ?? 0 : 0))));
    const ticks = [1, 0.75, 0.5, 0.25, 0].map((t) => ({ value: max * t, top: ((H - (H - TOP) * t) / H) * 100 }));
    return {
      lines, ticks, n, peak: peak as { index: number; value: number } | null, countMax,
      xs: points.map((_, i) => (x(i) / W) * 100),
      y: (v: number) => (y(v) / H) * 100,
      labelEvery: Math.max(1, Math.ceil(n / 8)),
    };
  });

  readonly hovered = computed(() => {
    const index = this.hover();
    const view = this.view();
    if (index === null || index >= view.points.length) return null;
    return { index, point: view.points[index], left: this.chart().xs[index] };
  });

  readonly dragBox = computed(() => {
    const drag = this.drag();
    if (!drag || drag.start === drag.end) return null;
    const step = 100 / Math.max(1, this.view().points.length);
    const a = Math.min(drag.start, drag.end);
    const b = Math.max(drag.start, drag.end);
    return { left: a * step, width: (b - a + 1) * step };
  });

  constructor() {
    effect(() => {
      this.points();
      untracked(() => { this.zoom.set(null); this.hover.set(null); });
    });
  }

  toggle(key: SeriesKey): void {
    const next = new Set(this.hidden());
    const available = this.series().length + (this.hasCount() ? 1 : 0);
    if (next.has(key)) next.delete(key); else if (next.size < available - 1) next.add(key);
    this.hidden.set(next);
  }

  /** Un libellé sur « labelEvery » ; le dernier point est toujours libellé s'il ne touche pas le précédent. */
  showLabel(index: number): boolean {
    const every = this.chart().labelEvery;
    const last = this.view().points.length - 1;
    if (index % every === 0) return true;
    return index === last && index % every >= every / 2;
  }

  ariaLabel(): string {
    const totals = this.totals();
    const parts = this.series().map((s) => `${this.t(totals[s.key])} ${s.label.toLowerCase()}`);
    if (this.hasCount()) parts.push(translate('charts.aria.completed', { count: totals.completed }));
    return translate('charts.aria.activity', { parts: parts.join(', ') });
  }

  label(point: ActivityPoint, long = false): string {
    return bucketLabel(point.from, point.to, this.granularity(), long);
  }

  t(value: number | null): string {
    return value === null ? translate('charts.notRecorded') : `${fmtTonnes(value)} t`;
  }

  count(value: number | null): string {
    return value === null ? '—' : fmtInt(value);
  }

  countHeight(value: number | null): number {
    return value === null ? 0 : (value / this.chart().countMax) * 100;
  }

  indexAt(event: PointerEvent, plot: HTMLElement): number {
    const n = this.view().points.length;
    const rect = plot.getBoundingClientRect();
    const ratio = Math.min(0.9999, Math.max(0, (event.clientX - rect.left) / rect.width));
    return Math.floor(ratio * n);
  }

  onPointerDown(event: PointerEvent, plot: HTMLElement): void {
    if (event.button !== 0) return;
    const index = this.indexAt(event, plot);
    this.drag.set({ start: index, end: index });
    plot.setPointerCapture?.(event.pointerId);
  }

  onPointerMove(event: PointerEvent, plot: HTMLElement): void {
    const index = this.indexAt(event, plot);
    this.hover.set(index);
    const drag = this.drag();
    if (drag) this.drag.set({ ...drag, end: index });
  }

  onPointerUp(): void {
    const drag = this.drag();
    this.drag.set(null);
    if (!drag || Math.abs(drag.end - drag.start) < 1) return;
    const offset = this.view().offset;
    this.zoom.set([offset + Math.min(drag.start, drag.end), offset + Math.max(drag.start, drag.end)]);
    this.hover.set(null);
  }

  onKey(event: KeyboardEvent): void {
    const n = this.view().points.length;
    if (!n) return;
    const current = this.hover() ?? -1;
    if (event.key === 'ArrowRight') this.hover.set(Math.min(n - 1, current + 1));
    else if (event.key === 'ArrowLeft') this.hover.set(Math.max(0, current < 0 ? n - 1 : current - 1));
    else if (event.key === 'Escape') this.hover.set(null);
    else return;
    event.preventDefault();
  }

  /** Aire sous chaque segment continu (un intervalle sans donnée interrompt l'aire). */
  private areaPath(coords: ({ x: number; y: number } | null)[]): string {
    const parts: string[] = [];
    let run: { x: number; y: number }[] = [];
    const flush = () => {
      if (run.length > 1) parts.push(`${linePath(run)} L${run.at(-1)!.x.toFixed(1)} ${H} L${run[0].x.toFixed(1)} ${H} Z`);
      run = [];
    };
    coords.forEach((c) => { if (c) run.push(c); else flush(); });
    flush();
    return parts.join(' ');
  }

  /** Point isolé (voisins sans donnée) : marqué d'un point, sinon il serait invisible. */
  private isolated(coords: ({ x: number; y: number } | null)[], i: number): boolean {
    return coords[i] !== null && !coords[i - 1] && !coords[i + 1];
  }
}
