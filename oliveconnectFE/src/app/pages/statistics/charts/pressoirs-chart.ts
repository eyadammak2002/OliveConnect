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
  selector: 'app-stats-pressoirs',
  template: `
    @if (!data().items.length) {
      <div class="chart-empty">
        <strong>Aucun pressoir à comparer</strong>
        <span>Aucun pressoir actif ni aucune réception sur la période.</span>
      </div>
    } @else {
      <div class="capacity-summary">
        <div><span>Poids reçu</span><strong>{{ t(data().totalReceivedTonnes) }}</strong></div>
        <div><span>Capacité de la période</span><strong>{{ t(data().totalCapacityTonnes) }}</strong></div>
        <div><span>Charge moyenne</span><strong>{{ pct(data().averageLoadPercent) }}</strong></div>
        <div><span>Réceptions</span><strong>{{ totalReceipts() }}</strong></div>
      </div>

      <div class="metric-bar">
        <div class="seg-control" role="group" aria-label="Métrique comparée">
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
            <span><i class="key-box track"></i>Capacité de la période</span>
          }
          @case ('received') {
            <span><i class="key-box" [style.background]="receivedColor"></i>Accepté</span>
            <span><i class="key-box" [style.background]="refusedColor"></i>Refusé</span>
          }
          @case ('receipts') {
            <span><i class="key-box" [style.background]="receivedColor"></i>Réceptions acceptées</span>
            <span><i class="key-box" [style.background]="refusedColor"></i>Réceptions refusées</span>
          }
          @default {
            <span><i class="key-box" [style.background]="levels.ok"></i>Capacité disponible déclarée</span>
            <span><i class="key-box track"></i>Capacité journalière</span>
          }
        }
      </div>

      <ul class="h-bars">
        @for (row of rows(); track row.item.id) {
          <li [class.active]="hover() === row.item.id" (pointerenter)="hover.set(row.item.id)" (pointerleave)="hover.set(null)"
              tabindex="0" (focus)="hover.set(row.item.id)" (blur)="hover.set(null)" [attr.aria-label]="row.item.name + ' : ' + row.value">
            <div class="h-head">
              <strong>{{ row.item.name }}</strong>
              @if (row.item.id === data().mostLoadedId) { <span class="badge warm">Le plus sollicité</span> }
              @if (row.item.id === data().mostAvailableId) { <span class="badge cool">Plus grande capacité disponible</span> }
              @if (!row.item.active) { <span class="badge muted">Inactif</span> }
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
                <span class="tt-row"><strong>{{ t(row.item.receivedTonnes) }}</strong>reçues (acceptées)</span>
                <span class="tt-row"><strong>{{ t(row.item.refusedTonnes) }}</strong>refusées</span>
                <span class="tt-row"><strong>{{ row.item.receipts }}</strong>réceptions dont {{ row.item.refusedReceipts }} refusée(s)</span>
                <span class="tt-row"><strong>{{ row.item.collectes }}</strong>collecte(s) destinée(s) au pressoir</span>
                <span class="tt-row"><strong>{{ t(row.item.capacityTonnes) }}</strong>capacité de la période ({{ t(row.item.dailyCapacityTonnes) }}/j)</span>
                <span class="tt-row"><strong>{{ pct(row.item.loadPercent) }}</strong>charge reçue</span>
                <span class="tt-row"><strong>{{ t(row.item.availableTonnes) }}</strong>disponible déclarée{{ row.item.capacityUpdatedAt ? ' le ' + date(row.item.capacityUpdatedAt) : '' }}</span>
                <span class="tt-row muted"><strong>{{ acid(row.item.averageAcidity) }}</strong>acidité moyenne</span>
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
    { value: 'load', label: 'Charge de capacité' },
    { value: 'received', label: 'Poids reçu' },
    { value: 'receipts', label: 'Réceptions' },
    { value: 'available', label: 'Capacité disponible' },
  ];
  readonly metric = signal<Metric>('load');
  readonly hover = signal<string | null>(null);

  readonly totalReceipts = computed(() => this.data().items.reduce((sum, p) => sum + p.receipts, 0));
  readonly note = computed(() => ({
    load: 'Poids reçu (non refusé) rapporté à la capacité journalière × jours de la période.',
    received: 'Poids des réceptions de la période, acceptées et refusées.',
    receipts: 'Nombre de réceptions de la période, acceptées et refusées.',
    available: 'Capacité disponible déclarée par chaque pressoir (valeur actuelle, indépendante de la période).',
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
          if (item.capacityTonnes <= 0) return { item, level, bars: [], track: null, value: '—', empty: 'Capacité non enregistrée' };
          const base = Math.max(item.capacityTonnes, item.receivedTonnes);
          return { item, level, track: (base / maxCapacity) * 100, value: this.pct(item.loadPercent), empty: null,
            bars: [{ key: 'received', label: 'Reçu', width: (item.receivedTonnes / base) * 100,
              color: this.levels[level === 'none' ? 'ok' : level], value: this.t(item.receivedTonnes) }] };
        }
        case 'received': {
          const total = item.receivedTonnes + item.refusedTonnes;
          return { item, level, track: null, value: this.t(item.receivedTonnes), empty: total ? null : 'Aucune réception sur la période',
            bars: [
              { key: 'ok', label: 'Accepté', width: (item.receivedTonnes / maxReceived) * 100, color: this.receivedColor, value: this.t(item.receivedTonnes) },
              { key: 'ko', label: 'Refusé', width: (item.refusedTonnes / maxReceived) * 100, color: REFUSED_COLOR, value: this.t(item.refusedTonnes) },
            ] };
        }
        case 'receipts': {
          const accepted = item.receipts - item.refusedReceipts;
          return { item, level, track: null, value: `${fmtInt(item.receipts)} réception${item.receipts > 1 ? 's' : ''}`,
            empty: item.receipts ? null : 'Aucune réception sur la période',
            bars: [
              { key: 'ok', label: 'Acceptées', width: (accepted / maxReceipts) * 100, color: this.receivedColor, value: `${accepted} acceptée${accepted > 1 ? 's' : ''}` },
              { key: 'ko', label: 'Refusées', width: (item.refusedReceipts / maxReceipts) * 100, color: REFUSED_COLOR, value: `${item.refusedReceipts} refusée${item.refusedReceipts > 1 ? 's' : ''}` },
            ] };
        }
        default: {
          if (item.dailyCapacityTonnes <= 0 && item.availableTonnes <= 0) {
            return { item, level, bars: [], track: null, value: '—', empty: 'Capacité non enregistrée' };
          }
          const base = Math.max(item.dailyCapacityTonnes, item.availableTonnes);
          return { item, level, track: (base / maxDaily) * 100, value: this.t(item.availableTonnes), empty: null,
            bars: [{ key: 'available', label: 'Disponible', width: (item.availableTonnes / base) * 100, color: this.levels.ok, value: this.t(item.availableTonnes) }] };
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
    return { ok: 'Disponible', high: 'Charge élevée', saturated: 'Saturation', none: 'Capacité non enregistrée' }[level];
  }

  t(value: number): string {
    return `${fmtTonnes(value)} t`;
  }

  pct(value: number | null): string {
    return fmtPercent(value);
  }

  acid(value: number | null): string {
    return value === null ? 'non mesurée' : fmtAcidity(value);
  }

  date(value: string): string {
    return new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(value));
  }
}
