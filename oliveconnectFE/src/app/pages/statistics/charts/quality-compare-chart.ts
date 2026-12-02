import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { enumLabel, locale, translate } from '../../../i18n/i18n.service';
import { Component, computed, input } from '@angular/core';
import { QualityShare } from '../../../models/admin-stats.model';
import { QUALITY_COLORS, fmtPercent, fmtSigned } from '../stats-format';

export type QualityMetric = 'weight' | 'lots';

/** Barres groupées : part de chaque catégorie de qualité, période actuelle vs période précédente. */
@Component({
  imports: [TranslatePipe],
  selector: 'app-stats-quality-compare',
  template: `
    <div class="compare-legend" aria-hidden="true">
      <span><i class="key-box current"></i>{{ 'charts.quality.current' | t }}</span>
      <span><i class="key-box previous"></i>{{ 'charts.previous' | t }}</span>
    </div>
    <ul class="compare">
      @for (row of rows(); track row.quality) {
        <li [attr.aria-label]="'charts.quality.compareAria' | t: { label: row.label, current: pct(row.current), previous: pct(row.previous) }">
          <span class="c-label">{{ row.label }}</span>
          <div class="c-bars">
            <div class="c-row"><i class="c-bar" [style.width.%]="row.current" [style.background]="row.color"></i><span>{{ pct(row.current) }}</span></div>
            <div class="c-row"><i class="c-bar previous" [style.width.%]="row.previous ?? 0"></i><span>{{ pct(row.previous) }}</span></div>
          </div>
          <span class="c-delta" [attr.data-good]="row.good">{{ row.delta === null ? '—' : signed(row.delta) }}</span>
        </li>
      }
    </ul>
  `,
  styleUrls: ['./charts.css'],
  styles: [`
    .compare-legend { display: flex; flex-wrap: wrap; gap: 6px 14px; margin-bottom: 8px; color: var(--muted, #6b7a6e); font-size: 11.5px; }
    .compare-legend span { display: inline-flex; align-items: center; gap: 6px; }
    .key-box.current { background: #1f6b3a; }
    .key-box.previous { background: repeating-linear-gradient(135deg, #c3ccbf 0 3px, #e4e9e1 3px 6px); }
    .compare { display: grid; gap: 10px; margin: 0; padding: 0; list-style: none; }
    .compare li { display: grid; grid-template-columns: 82px minmax(0, 1fr) 62px; align-items: center; gap: 10px; }
    .c-label { font-size: 12.5px; font-weight: 600; }
    .c-bars { display: grid; gap: 3px; }
    .c-row { display: flex; align-items: center; gap: 7px; color: var(--muted, #6b7a6e); font-size: 11.5px; font-variant-numeric: tabular-nums; }
    .c-bar { display: block; height: 10px; min-width: 2px; border-radius: 0 4px 4px 0; }
    .c-bar.previous { background: repeating-linear-gradient(135deg, #c3ccbf 0 3px, #e4e9e1 3px 6px); }
    .c-delta { color: var(--muted, #6b7a6e); font-size: 12px; font-weight: 700; text-align: right; font-variant-numeric: tabular-nums; }
    .c-delta[data-good='true'] { color: #2f7d3c; }
    .c-delta[data-good='false'] { color: #a85d0c; }
  `],
})
export class StatsQualityCompare {
  readonly items = input.required<QualityShare[]>();
  readonly metric = input<QualityMetric>('weight');

  /** Une hausse est favorable pour Excellente/Bonne, défavorable pour Moyenne/Faible. */
  readonly rows = computed(() => this.items().map((item) => {
    const lots = this.metric() === 'lots';
    const current = lots ? item.lotsPercent : item.percent;
    const previous = lots ? item.previousLotsPercent : item.previousPercent;
    const delta = previous === null ? null : Math.round((current - previous) * 10) / 10;
    const positive = item.quality === 'EXCELLENT' || item.quality === 'GOOD';
    return {
      quality: item.quality, label: enumLabel('receiptQuality', item.quality), color: QUALITY_COLORS[item.quality], current, previous, delta,
      good: delta === null || delta === 0 ? null : (delta > 0) === positive,
    };
  }));

  pct(value: number | null): string {
    return value === null ? '—' : fmtPercent(value);
  }

  signed(value: number): string {
    return fmtSigned(value, ' pt');
  }
}
