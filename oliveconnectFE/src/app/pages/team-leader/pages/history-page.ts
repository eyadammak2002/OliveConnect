import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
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

@Component({
  selector: 'app-tl-history',
  imports: [DatePipe, DecimalPipe, FormsModule, TlIcon, TlStatus, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Historique des opérations</h1><p>Toutes vos interventions, datées et signées.</p></div>
      <button class="btn" type="button" [disabled]="rows().length === 0" (click)="store.exportOperationsCsv(rows())"><tl-icon name="download" [size]="16" /> Exporter en CSV</button>
    </div>
    <article class="tl-card">
      <div class="tl-filters">
        <div class="wide"><input type="search" placeholder="Rechercher (verger, tournée, observation)…" aria-label="Recherche" [ngModel]="q()" (ngModelChange)="q.set($event)"></div>
        <label class="field"><span class="lbl">Du</span><input type="date" [ngModel]="from()" (ngModelChange)="from.set($event)"></label>
        <label class="field"><span class="lbl">Au</span><input type="date" [ngModel]="to()" (ngModelChange)="to.set($event)"></label>
      </div>
      @if (store.loading()) {
        <div class="skeleton" style="height:220px"></div>
      } @else if (rows().length === 0) {
        <tl-empty icon="history" title="Aucune opération">Les récoltes que vous enregistrez apparaîtront ici.</tl-empty>
      } @else {
        <div class="tl-table-wrap stack">
          <table class="tl-table">
            <thead><tr><th>Date et heure</th><th>Tournée</th><th>Verger</th><th class="num">Quantité (kg)</th><th class="num">Ouvriers</th><th>Statut après</th><th>Observations</th><th>Auteur</th></tr></thead>
            <tbody>
              @for (r of rows(); track r.id) {
                <tr>
                  <td>{{ r.at | date: 'dd/MM/y HH:mm' }}</td><td>{{ r.tourRef }}</td><td><strong>{{ r.orchardName }}</strong></td>
                  <td class="num">{{ r.quantityKg | number: '1.0-0' : 'fr' }}</td><td class="num">{{ r.workers }}</td>
                  <td><tl-status [status]="r.statusAfter" [label]="label[r.statusAfter]" /></td>
                  <td style="max-width:260px">{{ r.observations || '—' }}</td><td>{{ r.author }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="tl-mobile-list">
          @for (r of rows(); track r.id) {
            <div class="o-item">
              <div class="o-top"><div><h3>{{ r.orchardName }}</h3><small style="color:var(--tl-soft)">{{ r.at | date: 'dd/MM/y HH:mm' }} · {{ r.tourRef }}</small></div><tl-status [status]="r.statusAfter" [label]="label[r.statusAfter]" /></div>
              <div class="o-facts"><span>Quantité<b>{{ r.quantityKg | number: '1.0-0' : 'fr' }} kg</b></span><span>Ouvriers<b>{{ r.workers }}</b></span></div>
              @if (r.observations) { <p style="font-size:13px;color:var(--tl-soft)">{{ r.observations }}</p> }
            </div>
          }
        </div>
        <p style="margin-top:10px;color:var(--tl-soft);font-size:12.5px">{{ rows().length }} opération(s) — total {{ total() | number: '1.0-0' : 'fr' }} kg.</p>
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
    return [...this.store.operations()]
      .filter((r) => (!q || norm(`${r.orchardName} ${r.tourRef} ${r.observations}`).includes(q))
        && (!this.from() || localDay(r.at) >= this.from()) && (!this.to() || localDay(r.at) <= this.to()))
      .sort((a, b) => b.at.localeCompare(a.at));
  });
  protected readonly total = computed(() => this.rows().reduce((s, r) => s + r.quantityKg, 0));
}
