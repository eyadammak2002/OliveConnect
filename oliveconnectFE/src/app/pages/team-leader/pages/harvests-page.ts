import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { LocaleNumberPipe, TranslateEnumPipe, TranslatePipe } from '../../../i18n/i18n.pipes';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import { FieldOrchard, Maturity, ORCHARD_STATUS_LABEL, OrchardStatus, progressOf } from '../team-leader.model';
import { TlEmpty, TlIcon, TlProgress, TlStatus } from '../shared/ui';

const norm = (s: string): string => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

@Component({
  selector: 'app-tl-harvests',
  imports: [LocaleNumberPipe, TranslatePipe, TranslateEnumPipe, FormsModule, TlIcon, TlStatus, TlProgress, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>{{ 'tl.nav.harvests' | t }}</h1><p>{{ 'tl.hv.sub' | t }}</p></div>
      <button class="btn primary" type="button" (click)="store.harvestModal.set({})"><tl-icon name="scale" [size]="16" /> {{ 'tl.recordHarvest' | t }}</button>
    </div>

    <article class="tl-card">
      <div class="tl-filters" role="search">
        <div class="wide"><input type="search" [placeholder]="'tl.hv.searchPh' | t" [attr.aria-label]="'tl.hv.search' | t"
              [ngModel]="store.search()" (ngModelChange)="store.search.set($event)"></div>
        <select [attr.aria-label]="'common.status' | t" [ngModel]="status()" (ngModelChange)="status.set($event)">
          <option value="">{{ 'tl.hv.allStatuses' | t }}</option>
          @for (s of statuses; track s) { <option [value]="s">{{ label[s] }}</option> }
        </select>
        <select [attr.aria-label]="'tl.maturity' | t" [ngModel]="maturity()" (ngModelChange)="maturity.set($event)">
          <option value="">{{ 'tl.hv.allMaturities' | t }}</option>
          @for (m of maturities; track m) { <option [value]="m">{{ m | tenum: 'tlMaturity' }}</option> }
        </select>
        <select [attr.aria-label]="'tl.tour' | t" [ngModel]="tourId()" (ngModelChange)="tourId.set($event)">
          <option value="">{{ 'tl.orch.allTours' | t }}</option>
          @for (t of store.tours(); track t.id) { <option [value]="t.id">{{ t.reference }}</option> }
        </select>
        <input type="date" [attr.aria-label]="'tl.hv.tourDate' | t" [ngModel]="date()" (ngModelChange)="date.set($event)">
      </div>

      @if (store.loading()) {
        <div class="skeleton" style="height:260px"></div>
      } @else if (rows().length === 0) {
        <tl-empty icon="search" [title]="'tl.hv.noneFound' | t">{{ 'tl.hv.noneText' | t }}</tl-empty>
      } @else {
        <div class="tl-table-wrap stack">
          <table class="tl-table">
            <thead><tr>
              <th>{{ 'map.orchard' | t }}</th><th>{{ 'tl.farmer' | t }}</th><th class="num">{{ 'tl.hv.areaHa' | t }}</th><th>{{ 'tl.variety' | t }}</th><th>{{ 'tl.maturity' | t }}</th>
              <th class="num">{{ 'tl.estimatedKg' | t }}</th><th class="num">{{ 'tl.harvestedKg' | t }}</th><th>{{ 'tl.hv.progress' | t }}</th><th>{{ 'common.status' | t }}</th><th>{{ 'common.actions' | t }}</th>
            </tr></thead>
            <tbody>
              @for (o of rows(); track o.id) {
                <tr>
                  <td><strong>{{ o.name }}</strong><small>{{ tourRef(o.tourId) }}</small></td>
                  <td>{{ o.farmer }}</td>
                  <td class="num">{{ o.areaHa !== null ? (o.areaHa | lnumber: '1.0-1') : '—' }}</td><td>{{ o.variety }}</td>
                  <td><span class="tl-pill">{{ o.maturity | tenum: 'tlMaturity' }}</span></td>
                  <td class="num">{{ o.estimatedKg | lnumber: '1.0-0' }}</td>
                  <td class="num">{{ o.harvestedKg | lnumber: '1.0-0' }}</td>
                  <td style="min-width:130px"><tl-progress [value]="progress(o)" /></td>
                  <td><tl-status [status]="o.status" [label]="label[o.status]" /></td>
                  <td><div class="btn-row" style="flex-wrap:nowrap">
                    @if (canHarvest(o)) { <button class="btn sm primary" type="button" (click)="store.harvestModal.set({ orchardId: o.id })">{{ 'tl.harvestBtn' | t }}</button> }
                    @if (store.tourOf(o.tourId)?.status !== 'COMPLETED') {
                      <button class="btn sm" type="button" [attr.aria-label]="'tl.hv.report' | t" [title]="'tl.hv.report' | t" (click)="store.alertModal.set({ orchardId: o.id })"><tl-icon name="alert" [size]="15" /></button>
                    }
                  </div></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="tl-mobile-list">
          @for (o of rows(); track o.id) {
            <div class="o-item">
              <div class="o-top"><div><h3>{{ o.name }}</h3><small class="muted">{{ o.farmer }}</small></div><tl-status [status]="o.status" [label]="label[o.status]" /></div>
              <div class="o-facts">
                <span>{{ 'tl.area' | t }}<b>{{ o.areaHa !== null ? (o.areaHa | lnumber: '1.0-1') + ' ha' : '—' }}</b></span><span>{{ 'tl.variety' | t }}<b>{{ o.variety }}</b></span><span>{{ 'tl.maturity' | t }}<b>{{ o.maturity | tenum: 'tlMaturity' }}</b></span>
                <span>{{ 'tl.estimated' | t }}<b>{{ o.estimatedKg | lnumber: '1.0-0' }} kg</b></span><span>{{ 'tl.harvested' | t }}<b>{{ o.harvestedKg | lnumber: '1.0-0' }} kg</b></span>
              </div>
              <tl-progress [value]="progress(o)" />
              <div class="btn-row">
                @if (canHarvest(o)) { <button class="btn sm primary" type="button" (click)="store.harvestModal.set({ orchardId: o.id })">{{ 'tl.recordHarvest' | t }}</button> }
                @if (store.tourOf(o.tourId)?.status !== 'COMPLETED') { <button class="btn sm" type="button" (click)="store.alertModal.set({ orchardId: o.id })">{{ 'tl.incident' | t }}</button> }
              </div>
            </div>
          }
        </div>
        <p class="table-note">{{ 'tl.hv.note' | t: { count: rows().length, kg: (totalKg() | lnumber: '1.0-0'), est: (totalEst() | lnumber: '1.0-0') } }}</p>
      }
    </article>`,
})
export class HarvestsPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly label = ORCHARD_STATUS_LABEL;
  protected readonly progress = progressOf;
  protected readonly statuses: OrchardStatus[] = ['TO_HARVEST', 'IN_PROGRESS', 'PARTIAL', 'HARVESTED'];
  protected readonly maturities: Maturity[] = ['Faible', 'Optimale', 'Avancée', 'Non renseignée'];
  protected readonly status = signal('');
  protected readonly maturity = signal('');
  protected readonly tourId = signal('');
  protected readonly date = signal('');

  protected readonly rows = computed<FieldOrchard[]>(() => {
    const q = norm(this.store.search().trim());
    return this.store.orchards().filter((o) => {
      const tour = this.store.tourOf(o.tourId);
      return (!q || norm(o.name).includes(q) || norm(o.farmer).includes(q))
        && (!this.status() || o.status === this.status())
        && (!this.maturity() || o.maturity === this.maturity())
        && (!this.tourId() || o.tourId === this.tourId())
        && (!this.date() || this.sameLocalDay(tour?.startsAt));
    });
  });
  protected readonly totalKg = computed(() => this.rows().reduce((s, o) => s + o.harvestedKg, 0));
  protected readonly totalEst = computed(() => this.rows().reduce((s, o) => s + o.estimatedKg, 0));

  protected canHarvest(o: FieldOrchard): boolean {
    return this.store.tourOf(o.tourId)?.status === 'IN_PROGRESS' && o.status !== 'HARVESTED';
  }

  protected tourRef(id: string): string {
    return this.store.tourOf(id)?.reference ?? '';
  }

  private sameLocalDay(iso?: string): boolean {
    if (!iso || !this.date()) return false;
    const d = new Date(iso);
    const p = (n: number) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}` === this.date();
  }
}
