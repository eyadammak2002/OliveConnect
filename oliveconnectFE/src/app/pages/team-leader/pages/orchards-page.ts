import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { LocaleNumberPipe, TranslateEnumPipe, TranslatePipe } from '../../../i18n/i18n.pipes';
import { TeamLeaderStore } from '../team-leader.store';
import { ORCHARD_STATUS_LABEL, progressOf } from '../team-leader.model';
import { OrchardMap } from '../shared/orchard-map';
import { TlEmpty, TlIcon, TlProgress, TlStatus } from '../shared/ui';

@Component({
  selector: 'app-tl-orchards',
  imports: [LocaleNumberPipe, TranslatePipe, TranslateEnumPipe, OrchardMap, TlIcon, TlStatus, TlProgress, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>{{ 'tl.nav.orchards' | t }}</h1><p>{{ 'tl.orch.sub' | t }}</p></div>
      <div class="seg">
        <button type="button" [class.on]="tourId() === ''" (click)="tourId.set('')">{{ 'tl.orch.allTours' | t }}</button>
        @for (t of store.tours(); track t.id) { <button type="button" [class.on]="tourId() === t.id" (click)="tourId.set(t.id)">{{ t.reference.slice(-4) }}</button> }
      </div>
    </div>
    @if (store.loading()) {
      <div class="skeleton" style="height:420px"></div>
    } @else {
      <article class="tl-card"><tl-orchard-map [orchards]="visible()" [tall]="true" [focusId]="focusId()" /></article>
      <section class="cards-3">
        @for (o of visible(); track o.id) {
          <article class="tl-card orchard-card" [class.focused]="focusId() === o.id" (click)="focusId.set(o.id)">
            <div class="o-top">
              <div><h3>{{ o.name }}</h3><small class="muted">{{ o.farmer }}</small></div>
              <tl-status [status]="o.status" [label]="label[o.status]" />
            </div>
            <dl class="kv" style="grid-template-columns:100px 1fr">
              <dt>{{ 'tl.farmer' | t }}</dt><dd>{{ o.farmer }}</dd>
              <dt>{{ 'tl.area' | t }}</dt><dd>{{ o.areaHa !== null ? (o.areaHa | lnumber: '1.0-1') + ' ha' : '—' }}</dd>
              <dt>{{ 'tl.maturity' | t }}</dt><dd>{{ o.maturity | tenum: 'tlMaturity' }}</dd>
              <dt>{{ 'tl.variety' | t }}</dt><dd>{{ o.variety }}</dd>
              <dt>{{ 'tl.harvested' | t }}</dt><dd>{{ o.harvestedKg | lnumber: '1.0-0' }} / {{ o.estimatedKg | lnumber: '1.0-0' }} kg</dd>
            </dl>
            <tl-progress [value]="progress(o)" />
            <div class="btn-row">
              @if (canHarvest(o)) {
                <button class="btn sm primary" type="button" (click)="$event.stopPropagation(); store.harvestModal.set({ orchardId: o.id })"><tl-icon name="scale" [size]="15" /> {{ 'tl.harvestBtn' | t }}</button>
              }
              @if (store.tourOf(o.tourId)?.status !== 'COMPLETED') {
                <button class="btn sm" type="button" (click)="$event.stopPropagation(); store.alertModal.set({ orchardId: o.id })"><tl-icon name="alert" [size]="15" /> {{ 'tl.incident' | t }}</button>
              }
            </div>
          </article>
        } @empty { <div class="tl-card" style="grid-column:1/-1"><tl-empty icon="trees" [title]="'tl.orch.none' | t">{{ 'tl.orch.noneText' | t }}</tl-empty></div> }
      </section>
    }`,
})
export class OrchardsPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly label = ORCHARD_STATUS_LABEL;
  protected readonly progress = progressOf;
  protected readonly tourId = signal('');
  protected readonly focusId = signal<string | null>(null);
  protected readonly visible = computed(() =>
    this.store.orchards().filter((o) => !this.tourId() || o.tourId === this.tourId()));

  protected canHarvest(o: { tourId: string; status: string }): boolean {
    return this.store.tourOf(o.tourId)?.status === 'IN_PROGRESS' && o.status !== 'HARVESTED';
  }
}
