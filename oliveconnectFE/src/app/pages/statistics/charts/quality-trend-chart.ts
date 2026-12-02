import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { enumLabel, locale, translate } from '../../../i18n/i18n.service';
import { Component, computed, input, signal } from '@angular/core';
import { QualityPoint } from '../../../models/admin-stats.model';
import { HarvestGranularity } from '../../../models/harvest-monitoring.model';
import { QUALITY_COLORS, SERIES_COLORS, bucketLabel, fmtAcidity, fmtPercent, fmtTonnes, linePath, niceMax } from '../stats-format';

const W = 600;
const H = 100;

/**
 * Volume reçu et qualité par période : deux petits multiples alignés sur le même axe des temps
 * (barres en tonnes, ligne en % de bonne qualité) — jamais deux échelles sur un même graphique.
 */
@Component({
  imports: [TranslatePipe],
  selector: 'app-stats-quality-trend',
  template: `
    @if (isEmpty()) {
      <div class="chart-empty">
        <strong>{{ 'charts.quality.empty' | t }}</strong>
        <span>{{ 'charts.quality.emptyText' | t }}</span>
      </div>
    } @else {
      <div class="multiples" (pointerleave)="hover.set(null)">
        <div class="multiple">
          <span class="multiple-title"><i class="key-box" [style.background]="volumeColor"></i>{{ 'charts.quality.volume' | t }}<em>{{ 'charts.quality.max' | t }} {{ t(chart().maxVolume) }}</em></span>
          <div class="plot bar-plot small">
            <div class="grid-line" style="top:0"></div><div class="grid-line" style="top:100%"></div>
            <div class="bar-row">
              @for (p of points(); track p.from; let i = $index) {
                <span class="bar-col static" [class.dim]="hover() !== null && hover() !== i" (pointerenter)="hover.set(i)">
                  <span class="seg" [style.bottom.%]="0" [style.height.%]="chart().volume[i]" [style.background]="volumeColor"></span>
                </span>
              }
            </div>
          </div>
        </div>
        <div class="multiple">
          <span class="multiple-title"><i class="key-line" [style.background]="goodColor"></i>{{ 'charts.quality.goodShare' | t }}</span>
          <div class="plot small" #plot (pointermove)="move($event, plot)">
            <svg viewBox="0 0 600 100" preserveAspectRatio="none" aria-hidden="true">
              <line class="grid" x1="0" x2="600" y1="50" y2="50"/>
              <path class="line" [attr.d]="chart().line" [style.stroke]="goodColor"/>
            </svg>
            @for (dot of chart().dots; track $index) {
              @if (dot) { <span class="dot small" [style.left.%]="dot.left" [style.top.%]="dot.top" [style.border-color]="goodColor"></span> }
            }
            <span class="axis-note top">100 %</span><span class="axis-note bottom">0 %</span>
          </div>
        </div>
        @if (hovered(); as h) {
          <div class="tooltip column-tip" role="status" [style.left.%]="h.left" [class.flip]="h.left > 60">
            <span class="tt-title">{{ label(h.point, true) }}</span>
            <span class="tt-row"><i [style.background]="volumeColor"></i><strong>{{ t(h.point.receivedTonnes) }}</strong>{{ 'charts.quality.received' | t }}</span>
            <span class="tt-row"><i [style.background]="goodColor"></i><strong>{{ pct(h.point.goodSharePercent) }}</strong>{{ 'stats.quality.centerGood' | t }}</span>
            <span class="tt-row muted"><strong>{{ acid(h.point.averageAcidity) }}</strong>{{ 'charts.avgAcidity' | t }}</span>
            <span class="tt-row muted"><strong>{{ h.point.lots }}</strong>{{ 'charts.quality.lots' | t }}</span>
          </div>
        }
        <div class="x-axis static" aria-hidden="true">
          @for (p of points(); track p.from; let i = $index) { <span>{{ i % chart().labelEvery === 0 ? label(p) : '' }}</span> }
        </div>
      </div>
    }
  `,
  styleUrls: ['./charts.css'],
})
export class StatsQualityTrend {
  readonly points = input.required<QualityPoint[]>();
  readonly granularity = input.required<HarvestGranularity>();

  readonly volumeColor = SERIES_COLORS[1];
  readonly goodColor = QUALITY_COLORS.EXCELLENT;
  readonly hover = signal<number | null>(null);

  readonly isEmpty = computed(() => this.points().every((p) => !p.lots && !p.receivedTonnes));
  readonly chart = computed(() => {
    const points = this.points();
    const maxVolume = niceMax(Math.max(0, ...points.map((p) => p.receivedTonnes)));
    const n = points.length;
    // Centres de colonnes : alignés avec les barres du multiple supérieur.
    const center = (i: number) => ((i + 0.5) / n) * 100;
    const coords = points.map((p, i) => p.goodSharePercent === null ? null : { x: (center(i) / 100) * W, y: H - p.goodSharePercent });
    return {
      maxVolume,
      volume: points.map((p) => (p.receivedTonnes / maxVolume) * 100),
      line: linePath(coords),
      dots: points.map((p, i) => p.goodSharePercent === null ? null : { left: center(i), top: 100 - p.goodSharePercent }),
      labelEvery: Math.max(1, Math.ceil(n / 8)),
      center,
    };
  });
  readonly hovered = computed(() => {
    const index = this.hover();
    const point = index === null ? null : this.points()[index];
    return point ? { point, left: this.chart().center(index!) } : null;
  });

  move(event: PointerEvent, plot: HTMLElement): void {
    const rect = plot.getBoundingClientRect();
    const n = this.points().length;
    this.hover.set(Math.min(n - 1, Math.max(0, Math.floor(((event.clientX - rect.left) / rect.width) * n))));
  }

  label(point: QualityPoint, long = false): string {
    return bucketLabel(point.from, point.to, this.granularity(), long);
  }

  t(value: number): string {
    return `${fmtTonnes(value)} t`;
  }

  pct(value: number | null): string {
    return value === null ? translate('charts.notMeasured') : fmtPercent(value);
  }

  acid(value: number | null): string {
    return value === null ? translate('charts.notMeasured') : fmtAcidity(value);
  }
}
