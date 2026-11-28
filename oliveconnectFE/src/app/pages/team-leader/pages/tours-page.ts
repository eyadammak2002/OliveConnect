import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { TeamLeaderStore } from '../team-leader.store';
import { TOUR_STATUS_LABEL } from '../team-leader.model';
import { TourCard } from '../shared/tour-card';
import { TlEmpty, TlStatus } from '../shared/ui';

@Component({
  selector: 'app-tl-tours',
  imports: [TourCard, TlEmpty, TlStatus],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Mes tournées</h1><p>Uniquement les tournées qui vous sont affectées.</p></div>
      <div class="seg" role="tablist">
        @for (f of filters; track f.key) {
          <button type="button" role="tab" [class.on]="filter() === f.key" (click)="filter.set(f.key)">{{ f.label }} ({{ count(f.key) }})</button>
        }
      </div>
    </div>
    <div class="btn-row" style="gap:16px">
      @for (k of legend; track k) { <tl-status [status]="k" [label]="label[k]" /> }
    </div>
    @if (store.loading()) {
      <div class="skeleton" style="height:300px"></div>
    } @else {
      @for (t of visible(); track t.id) { <tl-tour-card [tour]="t" /> }
      @empty { <div class="tl-card"><tl-empty icon="route" title="Aucune tournée">Aucune tournée ne correspond à ce filtre.</tl-empty></div> }
    }`,
})
export class ToursPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly label = TOUR_STATUS_LABEL;
  protected readonly legend = ['PENDING', 'IN_PROGRESS', 'SUSPENDED', 'COMPLETED', 'INCIDENT'] as const;
  protected readonly filters = [
    { key: 'all', label: 'Toutes' }, { key: 'open', label: 'À venir / en cours' }, { key: 'done', label: 'Terminées' },
  ] as const;
  protected readonly filter = signal<'all' | 'open' | 'done'>('all');
  protected readonly visible = computed(() => {
    const f = this.filter();
    return [...this.store.tours()]
      .filter((t) => (f === 'all' ? true : f === 'done' ? t.status === 'COMPLETED' : t.status !== 'COMPLETED'))
      .sort((a, b) => b.startsAt.localeCompare(a.startsAt));
  });

  protected count(k: 'all' | 'open' | 'done'): number {
    const t = this.store.tours();
    return k === 'all' ? t.length : k === 'done' ? t.filter((x) => x.status === 'COMPLETED').length : t.filter((x) => x.status !== 'COMPLETED').length;
  }
}
