import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import { FieldOrchard, Maturity, ORCHARD_STATUS_LABEL, OrchardStatus, progressOf } from '../team-leader.model';
import { TlEmpty, TlIcon, TlProgress, TlStatus } from '../shared/ui';

const norm = (s: string): string => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

@Component({
  selector: 'app-tl-harvests',
  imports: [DecimalPipe, FormsModule, TlIcon, TlStatus, TlProgress, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Suivi des récoltes</h1><p>Vergers affectés, quantités et progression.</p></div>
      <button class="btn primary" type="button" (click)="store.harvestModal.set({})"><tl-icon name="scale" [size]="16" /> Enregistrer une récolte</button>
    </div>

    <article class="tl-card">
      <div class="tl-filters" role="search">
        <div class="wide"><input type="search" placeholder="Rechercher un verger ou un agriculteur…" aria-label="Recherche"
              [ngModel]="store.search()" (ngModelChange)="store.search.set($event)"></div>
        <select aria-label="Statut" [ngModel]="status()" (ngModelChange)="status.set($event)">
          <option value="">Tous les statuts</option>
          @for (s of statuses; track s) { <option [value]="s">{{ label[s] }}</option> }
        </select>
        <select aria-label="Maturité" [ngModel]="maturity()" (ngModelChange)="maturity.set($event)">
          <option value="">Toutes maturités</option>
          @for (m of maturities; track m) { <option [value]="m">{{ m }}</option> }
        </select>
        <select aria-label="Tournée" [ngModel]="tourId()" (ngModelChange)="tourId.set($event)">
          <option value="">Toutes les tournées</option>
          @for (t of store.tours(); track t.id) { <option [value]="t.id">{{ t.reference }}</option> }
        </select>
        <input type="date" aria-label="Date de la tournée" [ngModel]="date()" (ngModelChange)="date.set($event)">
      </div>

      @if (store.loading()) {
        <div class="skeleton" style="height:260px"></div>
      } @else if (rows().length === 0) {
        <tl-empty icon="search" title="Aucun verger trouvé">Modifiez vos filtres ou votre recherche.</tl-empty>
      } @else {
        <div class="tl-table-wrap stack">
          <table class="tl-table">
            <thead><tr>
              <th>Verger</th><th>Agriculteur</th><th class="num">Surface (ha)</th><th>Variété</th><th>Maturité</th>
              <th class="num">Estimé (kg)</th><th class="num">Récolté (kg)</th><th>Progression</th><th>Statut</th><th>Actions</th>
            </tr></thead>
            <tbody>
              @for (o of rows(); track o.id) {
                <tr>
                  <td><strong>{{ o.name }}</strong><small>{{ tourRef(o.tourId) }}</small></td>
                  <td>{{ o.farmer }}</td>
                  <td class="num">{{ o.areaHa !== null ? (o.areaHa | number: '1.0-1' : 'fr') : '—' }}</td><td>{{ o.variety }}</td>
                  <td><span class="tl-pill">{{ o.maturity }}</span></td>
                  <td class="num">{{ o.estimatedKg | number: '1.0-0' : 'fr' }}</td>
                  <td class="num">{{ o.harvestedKg | number: '1.0-0' : 'fr' }}</td>
                  <td style="min-width:130px"><tl-progress [value]="progress(o)" /></td>
                  <td><tl-status [status]="o.status" [label]="label[o.status]" /></td>
                  <td><div class="btn-row" style="flex-wrap:nowrap">
                    @if (canHarvest(o)) { <button class="btn sm primary" type="button" (click)="store.harvestModal.set({ orchardId: o.id })">Récolte</button> }
                    @if (store.tourOf(o.tourId)?.status !== 'COMPLETED') {
                      <button class="btn sm" type="button" aria-label="Signaler un incident" title="Signaler un incident" (click)="store.alertModal.set({ orchardId: o.id })"><tl-icon name="alert" [size]="15" /></button>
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
                <span>Surface<b>{{ o.areaHa !== null ? o.areaHa + ' ha' : '—' }}</b></span><span>Variété<b>{{ o.variety }}</b></span><span>Maturité<b>{{ o.maturity }}</b></span>
                <span>Estimé<b>{{ o.estimatedKg | number: '1.0-0' : 'fr' }} kg</b></span><span>Récolté<b>{{ o.harvestedKg | number: '1.0-0' : 'fr' }} kg</b></span>
              </div>
              <tl-progress [value]="progress(o)" />
              <div class="btn-row">
                @if (canHarvest(o)) { <button class="btn sm primary" type="button" (click)="store.harvestModal.set({ orchardId: o.id })">Enregistrer une récolte</button> }
                @if (store.tourOf(o.tourId)?.status !== 'COMPLETED') { <button class="btn sm" type="button" (click)="store.alertModal.set({ orchardId: o.id })">Incident</button> }
              </div>
            </div>
          }
        </div>
        <p class="table-note">{{ rows().length }} verger(s) — {{ totalKg() | number: '1.0-0' : 'fr' }} kg récoltés sur {{ totalEst() | number: '1.0-0' : 'fr' }} kg estimés.</p>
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
