import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { TeamLeaderStore } from '../team-leader.store';
import { TOUR_STATUS_LABEL } from '../team-leader.model';
import { TourCard } from '../shared/tour-card';
import { TlEmpty, TlStatus } from '../shared/ui';
import { TranslatePipe } from '../../../i18n/i18n.pipes';
import { translate } from '../../../i18n/i18n.service';

@Component({
  selector: 'app-tl-tours',
  imports: [TourCard, TlEmpty, TlStatus, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>{{ 'tl.nav.tours' | t }}</h1><p>{{ 'tl.tp.sub' | t }}</p></div>
      <div class="seg" role="tablist">
        @for (f of filters; track f.key) {
          <button type="button" role="tab" [class.on]="filter() === f.key" (click)="filter.set(f.key)">{{ f.label }} ({{ count(f.key) }})</button>
        }
      </div>
    </div>
    <div class="btn-row legend-row">
      @for (k of legend; track k) { <tl-status [status]="k" [label]="label[k]" /> }
    </div>
    @if (store.loading()) {
      <div class="skeleton" style="height:300px"></div>
    } @else {
      @for (t of visible(); track t.id) { <tl-tour-card [tour]="t" /> }
      @empty { <div class="tl-card"><tl-empty icon="route" [title]="'tl.tp.none' | t">{{ 'tl.tp.noneText' | t }}</tl-empty></div> }
    }`,
})
export class ToursPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly label = TOUR_STATUS_LABEL;
  protected readonly legend = ['PENDING', 'IN_PROGRESS', 'COMPLETED'] as const;
  protected readonly filters = [
    { key: 'all', get label() { return translate('tl.tp.all'); } },
    { key: 'open', get label() { return translate('tl.tp.open'); } },
    { key: 'done', get label() { return translate('tl.tp.done'); } },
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
