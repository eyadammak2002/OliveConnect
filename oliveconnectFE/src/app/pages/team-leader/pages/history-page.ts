import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { LocaleDatePipe, LocaleNumberPipe, TranslatePipe } from '../../../i18n/i18n.pipes';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import { ORCHARD_STATUS_LABEL } from '../team-leader.model';
import { TlEmpty, TlIcon, TlStatus } from '../shared/ui';

const norm = (s: string): string => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
const localDay = (iso: string): string => {
  const d = new Date(iso);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
};

/** Quantités récoltées enregistrées par verger, telles que stockées dans les tournées. */
@Component({
  selector: 'app-tl-history',
  imports: [LocaleDatePipe, LocaleNumberPipe, TranslatePipe, FormsModule, TlIcon, TlStatus, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>{{ 'tl.nav.history' | t }}</h1><p>{{ 'tl.hi.sub' | t }}</p></div>
      <button class="btn" type="button" [disabled]="rows().length === 0" (click)="store.exportRecordsCsv(rows())"><tl-icon name="download" [size]="16" /> {{ 'common.exportCsv' | t }}</button>
    </div>
    <article class="tl-card">
      <div class="tl-filters">
        <div class="wide"><input type="search" [placeholder]="'tl.hi.searchPh' | t" [attr.aria-label]="'tl.hv.search' | t" [ngModel]="q()" (ngModelChange)="q.set($event)"></div>
        <label class="field"><span class="lbl">{{ 'diagnosis.from' | t }}</span><input type="date" [ngModel]="from()" (ngModelChange)="from.set($event)"></label>
        <label class="field"><span class="lbl">{{ 'diagnosis.to' | t }}</span><input type="date" [ngModel]="to()" (ngModelChange)="to.set($event)"></label>
      </div>
      @if (store.loading()) {
        <div class="skeleton" style="height:220px"></div>
      } @else if (rows().length === 0) {
        <tl-empty icon="history" [title]="'tl.hi.none' | t">{{ 'tl.hi.noneText' | t }}</tl-empty>
      } @else {
        <div class="tl-table-wrap stack">
          <table class="tl-table">
            <thead><tr><th>{{ 'tl.lastUpdate' | t }}</th><th>{{ 'tl.tour' | t }}</th><th>{{ 'map.orchard' | t }}</th><th>{{ 'tl.farmer' | t }}</th><th class="num">{{ 'tl.harvestedKg' | t }}</th><th class="num">{{ 'tl.estimatedKg' | t }}</th><th>{{ 'common.status' | t }}</th></tr></thead>
            <tbody>
              @for (r of rows(); track r.id) {
                <tr>
                  <td>{{ r.at | ldate: 'dd/MM/y HH:mm' }}</td><td>{{ r.tourRef }}</td><td><strong>{{ r.orchardName }}</strong></td><td>{{ r.farmer }}</td>
                  <td class="num">{{ r.quantityKg | lnumber: '1.0-0' }}</td><td class="num">{{ r.estimatedKg | lnumber: '1.0-0' }}</td>
                  <td><tl-status [status]="r.status" [label]="label[r.status]" /></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="tl-mobile-list">
          @for (r of rows(); track r.id) {
            <div class="o-item">
              <div class="o-top"><div><h3>{{ r.orchardName }}</h3><small class="muted">{{ r.at | ldate: 'dd/MM/y HH:mm' }} · {{ r.tourRef }}</small></div><tl-status [status]="r.status" [label]="label[r.status]" /></div>
              <div class="o-facts"><span>{{ 'tl.harvested' | t }}<b>{{ r.quantityKg | lnumber: '1.0-0' }} kg</b></span><span>{{ 'tl.estimated' | t }}<b>{{ r.estimatedKg | lnumber: '1.0-0' }} kg</b></span></div>
            </div>
          }
        </div>
        <p class="table-note">{{ 'tl.hi.note' | t: { count: rows().length, kg: (total() | lnumber: '1.0-0') } }}</p>
      }
    </article>`,
})
export class HistoryPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly label = ORCHARD_STATUS_LABEL;
  protected readonly q = signal('');
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly rows = computed(() => {
    const q = norm(this.q().trim());
    return this.store.records()
      .filter((r) => (!q || norm(`${r.orchardName} ${r.farmer} ${r.tourRef}`).includes(q))
        && (!this.from() || localDay(r.at) >= this.from()) && (!this.to() || localDay(r.at) <= this.to()));
  });
  protected readonly total = computed(() => this.rows().reduce((s, r) => s + r.quantityKg, 0));
}
