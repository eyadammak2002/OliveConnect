import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { Component, computed, effect, input, signal, untracked } from '@angular/core';

export interface StatsTableColumn {
  key: string;
  label: string;
  num?: boolean;
  /** Cellule affichée en pastille de statut (valeur de data-status : {@link StatsTableRow.chips}). */
  chip?: boolean;
  wrap?: boolean;
}

export interface StatsTableRow {
  id: string;
  cells: Record<string, string>;
  /** Statut technique de chaque cellule « pastille » (style des pastilles de collectes). */
  chips?: Record<string, string>;
  /** Pastille d'alerte affichée après la cellule (ex. « En retard », « Stock bas »). */
  flags?: Record<string, string>;
}

const PAGE = 10;

/** Tableau de détail au style des tableaux du tableau de bord (charts.css), paginé par 10 lignes. */
@Component({
  selector: 'app-stats-table',
  imports: [TranslatePipe],
  template: `
    @if (!rows().length) {
      <div class="chart-empty"><strong>{{ emptyTitle() | t }}</strong><span>{{ emptyText() | t }}</span></div>
    } @else {
      <div class="table-scroll">
        <table class="data-table">
          <thead><tr>@for (c of columns(); track c.key) { <th [class.num]="c.num">{{ c.label }}</th> }</tr></thead>
          <tbody>
            @for (row of visible(); track row.id) {
              <tr>
                @for (c of columns(); track c.key) {
                  <td [class.num]="c.num" [class.wrap]="c.wrap">
                    @if (c.chip) {
                      <span class="status-chip" [attr.data-status]="row.chips?.[c.key] ?? null">{{ row.cells[c.key] }}</span>
                    } @else { {{ row.cells[c.key] }} }
                    @if (row.flags?.[c.key]; as flag) { <span class="overdue-chip">{{ flag }}</span> }
                  </td>
                }
              </tr>
            }
          </tbody>
        </table>
      </div>
      @if (rows().length > page) {
        <div class="table-foot">
          <span>{{ 'charts.statsTable.shown' | t: { shown: visible().length, total: rows().length } }}</span>
          <button type="button" class="ghost-btn" (click)="expanded.set(!expanded())">{{ (expanded() ? 'common.collapse' : 'charts.statsTable.showAll') | t }}</button>
        </div>
      }
    }
  `,
  styleUrls: ['./charts.css'],
  styles: [`.table-foot { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding-top: 10px; color: var(--muted, #6b7a6e); font-size: 12px; }`],
})
export class StatsTable {
  readonly columns = input.required<StatsTableColumn[]>();
  readonly rows = input.required<StatsTableRow[]>();
  readonly emptyTitle = input('charts.statsTable.empty');
  readonly emptyText = input('charts.statsTable.emptyText');

  readonly page = PAGE;
  readonly expanded = signal(false);
  readonly visible = computed(() => this.expanded() ? this.rows() : this.rows().slice(0, PAGE));

  constructor() {
    effect(() => {
      this.rows();
      untracked(() => this.expanded.set(false));
    });
  }
}
