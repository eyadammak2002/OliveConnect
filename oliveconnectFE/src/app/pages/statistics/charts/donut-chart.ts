import { fmtPercent } from '../stats-format';
import { locale } from '../../../i18n/i18n.service';
import { Component, computed, input, output, signal } from '@angular/core';

export interface DonutSlice {
  key: string;
  label: string;
  value: number;
  percent: number;
  color: string;
  /** Lignes supplémentaires de l'infobulle et de la légende (ex. « 12 réceptions »). */
  details?: string[];
  /** Segment cliquable (ouvre le détail). */
  clickable?: boolean;
}

const R = 70;
const STROKE = 26;
const CIRC = 2 * Math.PI * R;
/** Liseré de surface entre deux segments (≈ 2 px). */
const GAP = 2.2;

/** Donut SVG : arcs proportionnels séparés d'un liseré, total au centre, infobulle et clic par segment. */
@Component({
  selector: 'app-stats-donut',
  template: `
    <div class="donut-wrap" [class.compact]="compact()">
      <div class="donut-figure">
        <svg viewBox="0 0 200 200" role="img" [attr.aria-label]="ariaLabel()">
          <circle class="donut-track" cx="100" cy="100" [attr.r]="r" [attr.stroke-width]="stroke"/>
          @for (arc of arcs(); track arc.slice.key) {
            <circle class="donut-arc" cx="100" cy="100" [attr.r]="r" [attr.stroke-width]="active() === arc.slice.key ? stroke + 6 : stroke"
                    [attr.stroke]="arc.slice.color" [attr.stroke-dasharray]="arc.dash" [attr.stroke-dashoffset]="arc.offset"
                    [class.dim]="active() !== null && active() !== arc.slice.key" [class.clickable]="arc.slice.clickable"
                    (pointerenter)="active.set(arc.slice.key)" (pointerleave)="active.set(null)"
                    (click)="select(arc.slice)"/>
          }
        </svg>
        <div class="donut-center" aria-hidden="true">
          @if (activeSlice(); as s) {
            <strong>{{ pct(s.percent) }}</strong>
            <span class="clamp">{{ s.label }}</span>
            <span class="center-value">{{ valueText(s) }}</span>
          } @else {
            <strong>{{ centerValue() }}</strong>
            <span>{{ centerLabel() }}</span>
          }
        </div>
      </div>
      <ul class="donut-legend">
        @for (s of slices(); track s.key) {
          <li>
            <button type="button" [class.on]="active() === s.key" [class.static]="!s.clickable"
                    (pointerenter)="active.set(s.key)" (pointerleave)="active.set(null)" (focus)="active.set(s.key)" (blur)="active.set(null)"
                    (click)="select(s)" [title]="(s.details ?? []).join(' · ')"
                    [attr.aria-label]="s.label + ' : ' + valueText(s) + ', ' + pct(s.percent) + ((s.details ?? []).length ? ', ' + (s.details ?? []).join(', ') : '')">
              <i [style.background]="s.color"></i>
              <span class="lg-name">{{ s.label }}@for (d of s.details ?? []; track $index) {<small>{{ d }}</small>}</span>
              <span class="lg-value">{{ valueText(s) }}</span>
              <strong class="lg-pct">{{ pct(s.percent) }}</strong>
            </button>
          </li>
        }
      </ul>
    </div>
  `,
  styleUrls: ['./charts.css'],
})
export class StatsDonut {
  readonly slices = input.required<DonutSlice[]>();
  readonly centerValue = input.required<string>();
  readonly centerLabel = input('');
  readonly unit = input('t');
  readonly compact = input(false);
  readonly sliceClick = output<DonutSlice>();

  /** Pourcentage selon la langue (« 12,5 % » / « 12.5% »). */
  pct(value: number): string {
    return fmtPercent(value);
  }

  readonly r = R;
  readonly stroke = STROKE;
  readonly active = signal<string | null>(null);
  readonly activeSlice = computed(() => this.slices().find((s) => s.key === this.active()) ?? null);

  readonly arcs = computed(() => {
    const total = this.slices().reduce((sum, s) => sum + s.value, 0);
    if (total <= 0) return [];
    const gap = this.slices().length > 1 ? GAP : 0;
    let cursor = 0;
    return this.slices().map((slice) => {
      const length = (slice.value / total) * CIRC;
      const visible = Math.max(0.5, length - gap);
      // Départ en haut (−90°), sens horaire.
      const arc = { slice, dash: `${visible} ${CIRC - visible}`, offset: CIRC / 4 - cursor };
      cursor += length;
      return arc;
    });
  });

  readonly ariaLabel = computed(() => `${this.centerLabel()} ${this.centerValue()} : `
    + this.slices().map((s) => `${s.label} ${fmtPercent(s.percent)}`).join(', '));

  valueText(slice: DonutSlice): string {
    const value = new Intl.NumberFormat(locale(), { maximumFractionDigits: 2 }).format(slice.value);
    return this.unit() ? `${value} ${this.unit()}` : value;
  }

  select(slice: DonutSlice): void {
    if (slice.clickable) this.sliceClick.emit(slice);
  }
}
