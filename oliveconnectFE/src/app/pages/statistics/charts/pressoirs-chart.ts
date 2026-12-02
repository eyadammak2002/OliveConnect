import { enumLabel, locale, translate } from '../../../i18n/i18n.service';
import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { Component, computed, input, signal } from '@angular/core';
import { PressoirStats, PressoirsStats } from '../../../models/admin-stats.model';
import { LEVEL_COLORS, SERIES_COLORS, fmtAcidity, fmtInt, fmtPercent, fmtTonnes } from '../stats-format';

type Metric = 'load' | 'received' | 'receipts' | 'available';
type Level = 'ok' | 'high' | 'saturated' | 'none';

/** Seuils d'affichage de la charge (identiques à l'insight serveur : 90 %). */
const HIGH = 70;
const SATURATED = 90;
const REFUSED_COLOR = '#8f2f4a';

interface Row {
  item: PressoirStats;
  level: Level;
  /** Barres en % de la largeur disponible ; libellé de la valeur affichée. */
  bars: { key: string; label: string; width: number; color: string; value: string }[];
  track: number | null;
  value: string;
  empty: string | null;
}

/** Pressoirs : barres horizontales comparatives sur une métrique réellement enregistrée, au choix. */
@Component({
  imports: [TranslatePipe],
  selector: 'app-stats-pressoirs',
  template: `
    @if (!data().items.length) {
      <div class="chart-empty">
        <strong>{{ 'charts.mills.empty' | t }}</strong>
        <span>{{ 'charts.mills.emptyText' | t }}</span>
      </div>
    } @else {
      <div class="capacity-summary">
        <div><span>{{ 'charts.mills.mReceived' | t }}</span><strong>{{ t(data().totalReceivedTonnes) }}</strong></div>
        <div><span>{{ 'charts.mills.capacity' | t }}</span><strong>{{ t(data().totalCapacityTonnes) }}</strong></div>
        <div><span>{{ 'charts.mills.avgLoad' | t }}</span><strong>{{ pct(data().averageLoadPercent) }}</strong></div>
        <div><span>{{ 'charts.mills.mReceipts' | t }}</span><strong>{{ totalReceipts() }}</strong></div>
      </div>

      <div class="metric-bar">
        <div class="seg-control" role="group" [attr.aria-label]="'charts.mills.metric' | t">
          @for (m of metrics; track m.value) {
            <button type="button" [class.on]="metric() === m.value" [attr.aria-pressed]="metric() === m.value" (click)="metric.set(m.value)">{{ m.label }}</button>
          }
        </div>
        <p class="metric-note">{{ note() }}</p>
      </div>

      <div class="h-legend" aria-hidden="true">
        @switch (metric()) {
          @case ('load') {
            <span><i class="key-box" [style.background]="levels.ok"></i>&lt; 70 %</span>
            <span><i class="key-box" [style.background]="levels.high"></i>70 – 90 %</span>
            <span><i class="key-box" [style.background]="levels.saturated"></i>&gt; 90 %</span>
            <span><i class="key-box track"></i>{{ 'charts.mills.capacity' | t }}</span>
          }
          @case ('received') {
            <span><i class="key-box" [style.background]="receivedColor"></i>{{ 'charts.mills.accepted' | t }}</span>
            <span><i class="key-box" [style.background]="refusedColor"></i>{{ 'charts.mills.refused' | t }}</span>
          }
          @case ('receipts') {
            <span><i class="key-box" [style.background]="receivedColor"></i>{{ 'charts.mills.receiptsAccepted' | t }}</span>
            <span><i class="key-box" [style.background]="refusedColor"></i>{{ 'charts.mills.receiptsRefused' | t }}</span>
          }
          @default {
            <span><i class="key-box" [style.background]="levels.ok"></i>{{ 'charts.mills.declared' | t }}</span>
            <span><i class="key-box track"></i>{{ 'charts.mills.daily' | t }}</span>
          }
        }
      </div>

      <ul class="h-bars">
        @for (row of rows(); track row.item.id) {
          <li [class.active]="hover() === row.item.id" (pointerenter)="hover.set(row.item.id)" (pointerleave)="hover.set(null)"
              tabindex="0" (focus)="hover.set(row.item.id)" (blur)="hover.set(null)" [attr.aria-label]="row.item.name + ' : ' + row.value">
            <div class="h-head">
              <strong>{{ row.item.name }}</strong>
              @if (row.item.id === data().mostLoadedId) { <span class="badge warm">{{ 'charts.mills.mostLoaded' | t }}</span> }
              @if (row.item.id === data().mostAvailableId) { <span class="badge cool">{{ 'charts.mills.mostAvailable' | t }}</span> }
              @if (!row.item.active) { <span class="badge muted">{{ 'enums.orchardStatus.INACTIVE' | t }}</span> }
              <span class="h-value">
                @if (metric() === 'load') { <span class="level" [attr.data-level]="row.level">{{ levelLabel(row.level) }}</span> }
                <strong>{{ row.value }}</strong>
              </span>
            </div>
            @if (row.empty) {
              <span class="h-missing">{{ row.empty }}</span>
            } @else if (metric() === 'receipts') {
              <div class="grouped">
                @for (bar of row.bars; track bar.key) {
                  <div class="g-row"><i class="g-bar" [style.width.%]="bar.width" [style.background]="bar.color"></i><span>{{ bar.value }}</span></div>
                }
              </div>
            } @else {
              <div class="h-track" [class.no-track]="row.track === null" [style.width.%]="row.track ?? 100">
                @for (bar of row.bars; track bar.key; let i = $index) {
                  <i class="h-fill" [style.left.%]="offset(row, i)" [style.width.%]="bar.width" [style.background]="bar.color"></i>
                }
              </div>
            }
            @if (hover() === row.item.id) {
              <div class="tooltip row-tip" role="status">
                <span class="tt-title">{{ row.item.name }}</span>
                <span class="tt-row"><strong>{{ t(row.item.receivedTonnes) }}</strong>{{ 'charts.mills.tipReceived' | t }}</span>
                <span class="tt-row"><strong>{{ t(row.item.refusedTonnes) }}</strong>{{ 'charts.mills.tipRefused' | t }}</span>
                <span class="tt-row"><strong>{{ row.item.receipts }}</strong>{{ 'charts.mills.tipReceipts' | t: { count: row.item.refusedReceipts } }}</span>
                <span class="tt-row"><strong>{{ row.item.collectes }}</strong>{{ 'charts.mills.tipCollectes' | t }}</span>
                <span class="tt-row"><strong>{{ t(row.item.capacityTonnes) }}</strong>{{ 'charts.mills.tipCapacity' | t: { daily: t(row.item.dailyCapacityTonnes) } }}</span>
                <span class="tt-row"><strong>{{ pct(row.item.loadPercent) }}</strong>{{ 'charts.mills.tipLoad' | t }}</span>
                <span class="tt-row"><strong>{{ t(row.item.availableTonnes) }}</strong>{{ (row.item.capacityUpdatedAt ? 'charts.mills.tipAvailableOn' : 'charts.mills.tipAvailable') | t: { date: row.item.capacityUpdatedAt ? date(row.item.capacityUpdatedAt) : '' } }}</span>
                <span class="tt-row muted"><strong>{{ acid(row.item.averageAcidity) }}</strong>{{ 'charts.avgAcidity' | t }}</span>
              </div>
            }
          </li>
        }
      </ul>
    }
  `,
  styleUrls: ['./charts.css', './pressoirs-chart.css'],
})
export class StatsPressoirs {
  readonly data = input.required<PressoirsStats>();
  readonly levels = LEVEL_COLORS;
  readonly receivedColor = SERIES_COLORS[1];
  readonly refusedColor = REFUSED_COLOR;
  readonly metrics: { value: Metric; label: string }[] = [
    { value: 'load', get label() { return translate('charts.mills.mLoad'); } },
    { value: 'received', get label() { return translate('charts.mills.mReceived'); } },
    { value: 'receipts', get label() { return translate('charts.mills.mReceipts'); } },
    { value: 'available', get label() { return translate('charts.mills.mAvailable'); } },
  ];
  readonly metric = signal<Metric>('load');
  readonly hover = signal<string | null>(null);

  readonly totalReceipts = computed(() => this.data().items.reduce((sum, p) => sum + p.receipts, 0));
  readonly note = computed(() => ({
    load: translate('charts.mills.nLoad'),
    received: translate('charts.mills.nReceived'),
    receipts: translate('charts.mills.nReceipts'),
    available: translate('charts.mills.nAvailable'),
  })[this.metric()]);

  readonly rows = computed<Row[]>(() => {
    const items = [...this.data().items];
    const metric = this.metric();
    const sortKey: Record<Metric, (p: PressoirStats) => number> = {
      load: (p) => p.loadPercent ?? -1,
      received: (p) => p.receivedTonnes + p.refusedTonnes,
      receipts: (p) => p.receipts,
      available: (p) => p.availableTonnes,
    };
    items.sort((a, b) => sortKey[metric](b) - sortKey[metric](a));
    const maxCapacity = Math.max(1e-9, ...items.map((p) => Math.max(p.capacityTonnes, p.receivedTonnes)));
    const maxReceived = Math.max(1e-9, ...items.map((p) => p.receivedTonnes + p.refusedTonnes));
    const maxReceipts = Math.max(1, ...items.map((p) => Math.max(p.receipts - p.refusedReceipts, p.refusedReceipts)));
    const maxDaily = Math.max(1e-9, ...items.map((p) => Math.max(p.dailyCapacityTonnes, p.availableTonnes)));
    return items.map((item) => {
      const level = this.level(item);
      switch (metric) {
        case 'load': {
          if (item.capacityTonnes <= 0) return { item, level, bars: [], track: null, value: '—', empty: translate('charts.mills.noCapacity') };
          const base = Math.max(item.capacityTonnes, item.receivedTonnes);
          return { item, level, track: (base / maxCapacity) * 100, value: this.pct(item.loadPercent), empty: null,
            bars: [{ key: 'received', label: translate('charts.mills.received'), width: (item.receivedTonnes / base) * 100,
              color: this.levels[level === 'none' ? 'ok' : level], value: this.t(item.receivedTonnes) }] };
        }
        case 'received': {
          const total = item.receivedTonnes + item.refusedTonnes;
          return { item, level, track: null, value: this.t(item.receivedTonnes), empty: total ? null : translate('charts.mills.noReceipts'),
            bars: [
              { key: 'ok', label: translate('charts.mills.accepted'), width: (item.receivedTonnes / maxReceived) * 100, color: this.receivedColor, value: this.t(item.receivedTonnes) },
              { key: 'ko', label: translate('charts.mills.refused'), width: (item.refusedTonnes / maxReceived) * 100, color: REFUSED_COLOR, value: this.t(item.refusedTonnes) },
            ] };
        }
        case 'receipts': {
          const accepted = item.receipts - item.refusedReceipts;
          return { item, level, track: null, value: translate('stats.receiptsCount', { count: item.receipts }),
            empty: item.receipts ? null : translate('charts.mills.noReceipts'),
            bars: [
              { key: 'ok', label: translate('charts.mills.acceptedPl'), width: (accepted / maxReceipts) * 100, color: this.receivedColor, value: translate('charts.mills.acceptedCount', { count: accepted }) },
              { key: 'ko', label: translate('charts.mills.refusedPl'), width: (item.refusedReceipts / maxReceipts) * 100, color: REFUSED_COLOR, value: translate('charts.mills.refusedCount', { count: item.refusedReceipts }) },
            ] };
        }
        default: {
          if (item.dailyCapacityTonnes <= 0 && item.availableTonnes <= 0) {
            return { item, level, bars: [], track: null, value: '—', empty: translate('charts.mills.noCapacity') };
          }
          const base = Math.max(item.dailyCapacityTonnes, item.availableTonnes);
          return { item, level, track: (base / maxDaily) * 100, value: this.t(item.availableTonnes), empty: null,
            bars: [{ key: 'available', label: enumLabel('resourceStatus', 'AVAILABLE'), width: (item.availableTonnes / base) * 100, color: this.levels.ok, value: this.t(item.availableTonnes) }] };
        }
      }
    });
  });

  /** Barres empilées horizontalement (poids accepté puis refusé). */
  offset(row: Row, index: number): number {
    return row.bars.slice(0, index).reduce((sum, bar) => sum + bar.width, 0);
  }

  level(item: PressoirStats): Level {
    const rate = item.loadPercent;
    if (rate === null) return 'none';
    return rate > SATURATED ? 'saturated' : rate >= HIGH ? 'high' : 'ok';
  }

  levelLabel(level: Level): string {
    return { ok: enumLabel('resourceStatus', 'AVAILABLE'), high: translate('charts.mills.high'), saturated: translate('charts.mills.saturated'), none: translate('charts.mills.noCapacity') }[level];
  }

  t(value: number): string {
    return `${fmtTonnes(value)} t`;
  }

  pct(value: number | null): string {
    return fmtPercent(value);
  }

  acid(value: number | null): string {
    return value === null ? translate('charts.notMeasured') : fmtAcidity(value);
  }

  date(value: string): string {
    return new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(value));
  }
}
