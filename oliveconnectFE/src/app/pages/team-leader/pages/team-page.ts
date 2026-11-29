import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { TeamLeaderStore } from '../team-leader.store';
import { RESOURCE_LABEL, ResourceKind, TourResource } from '../team-leader.model';
import { TlEmpty, TlIcon } from '../shared/ui';

const ICON: Record<ResourceKind, string> = { WORKER: 'users', TRACTOR: 'truck', BENNE: 'database', EQUIPMENT: 'wrench', PRESSOIR: 'truck' };

/** Équipe et moyens affectés à une tournée par le responsable logistique (lecture seule). */
@Component({
  selector: 'app-tl-team',
  imports: [TlIcon, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Équipe et moyens</h1><p>Ouvriers, tracteurs, bennes et matériel affectés à votre tournée.</p></div>
      @if (store.tours().length) {
        <select class="tl-select" aria-label="Tournée" [value]="effectiveTour()" (change)="tourId.set($any($event.target).value)">
          @for (t of store.tours(); track t.id) { <option [value]="t.id">{{ t.reference }}</option> }
        </select>
      }
    </div>
    <div class="msg info"><tl-icon name="shield" [size]="16" /><span>Les affectations sont gérées par le <b>responsable logistique</b>. En cas d’absence ou de panne, signalez un incident au responsable de collecte.</span></div>

    @if (store.loading()) {
      <div class="skeleton" style="height:240px"></div>
    } @else if (groups().length === 0) {
      <div class="tl-card"><tl-empty icon="users" title="Aucune ressource affectée">Aucune ressource n’est enregistrée pour cette tournée.</tl-empty></div>
    } @else {
      <section class="cards-3">
        @for (g of groups(); track g.kind) {
          <article class="tl-card">
            <header><h2><tl-icon [name]="icon[g.kind]" [size]="17" /> {{ label[g.kind] }}</h2><span class="tl-count-pill">{{ g.items.length }}</span></header>
            <ul class="resource-list">
              @for (r of g.items; track r.id) { <li>{{ r.name }}</li> }
            </ul>
          </article>
        }
      </section>
      <div class="btn-row">
        <button class="btn" type="button" (click)="store.alertModal.set({ tourId: effectiveTour() })"><tl-icon name="alert" [size]="15" /> Signaler une absence ou une panne</button>
      </div>
    }`,
})
export class TeamPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly label = RESOURCE_LABEL;
  protected readonly icon = ICON;
  protected readonly tourId = signal('');
  protected readonly effectiveTour = computed(() => this.tourId() || this.store.todayTour()?.id || '');
  protected readonly groups = computed(() => {
    const res: TourResource[] = this.store.tourOf(this.effectiveTour())?.resources ?? [];
    const kinds: ResourceKind[] = ['WORKER', 'TRACTOR', 'BENNE', 'EQUIPMENT', 'PRESSOIR'];
    return kinds.map((kind) => ({ kind, items: res.filter((r) => r.kind === kind) })).filter((g) => g.items.length);
  });
}
