import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { TeamLeaderStore } from '../team-leader.store';
import { FieldTour, ORCHARD_STATUS_LABEL, TourAction, progressOf } from '../team-leader.model';
import { TlIcon, TlProgress, TlStatus, TlStatusFlow } from './ui';

/** Carte d'une tournée : frise des statuts, vergers en résumé et uniquement les actions possibles. */
@Component({
  selector: 'tl-tour-card',
  imports: [DatePipe, DecimalPipe, TlIcon, TlStatus, TlProgress, TlStatusFlow],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (tour(); as t) {
      <article class="tl-card" style="display:flex;flex-direction:column;gap:20px">
        <div class="tour-head">
          <div>
            <h2>{{ t.reference }}</h2>
            <div class="tour-meta">
              <span><tl-icon name="calendar" [size]="15" />{{ t.startsAt | date: 'EEEE d MMMM' : '' : 'fr' }}</span>
              <span><tl-icon name="clock" [size]="15" />{{ t.startsAt | date: 'HH:mm' }}</span>
              <span><tl-icon name="trees" [size]="15" />{{ orchards().length }} verger(s)</span>
            </div>
          </div>
          <button class="btn sm" type="button" (click)="store.tourDetailId.set(t.id)"><tl-icon name="eye" [size]="15" /> Détails</button>
        </div>

        <tl-status-flow [current]="t.status" />

        <div>
          <div style="display:flex;justify-content:space-between;font-weight:600;margin-bottom:6px">
            <span>Récolte</span>
            <span>{{ harvested() | number: '1.0-0' : 'fr' }} / {{ estimated() | number: '1.0-0' : 'fr' }} kg</span>
          </div>
          <tl-progress [value]="totalProgress()" />
        </div>

        <div class="tour-orchards">
          @for (o of orchards(); track o.id) {
            <div class="o-item">
              <div class="o-top">
                <div>
                  <h3>{{ o.name }}</h3>
                  <small style="color:var(--tl-soft)">{{ o.farmer }}</small>
                </div>
                <tl-status [status]="o.status" [label]="orchardLabel[o.status]" />
              </div>
              <tl-progress [value]="progress(o)" />
            </div>
          }
        </div>

        <div class="btn-row">
          @if (can('start')) {
            <button class="btn primary" type="button" [disabled]="store.busy()" (click)="run('start')"><tl-icon name="play" [size]="16" /> Démarrer la tournée</button>
          }
          @if (can('resume')) {
            <button class="btn primary" type="button" [disabled]="store.busy()" (click)="run('resume')"><tl-icon name="resume" [size]="16" /> Reprendre la tournée</button>
          }
          @if (t.status === 'IN_PROGRESS' && showHarvest()) {
            <button class="btn primary" type="button" (click)="store.harvestModal.set({})"><tl-icon name="scale" [size]="16" /> Enregistrer une récolte</button>
          }
          @if (can('pause')) {
            <button class="btn" type="button" [disabled]="store.busy()" (click)="run('pause')"><tl-icon name="pause" [size]="16" /> Pause</button>
          }
          @if (can('complete')) {
            <button class="btn danger" type="button" [disabled]="store.busy()" (click)="run('complete')"><tl-icon name="circle-check" [size]="16" /> Terminer</button>
          }
          @if (showHarvest() && t.status !== 'COMPLETED') {
            <button class="btn" type="button" (click)="store.alertModal.set({})"><tl-icon name="alert" [size]="16" /> Signaler un problème</button>
          }
        </div>
      </article>
    }`,
})
export class TourCard {
  protected readonly store = inject(TeamLeaderStore);
  readonly tour = input.required<FieldTour | null>();
  readonly showHarvest = input(true);
  protected readonly orchardLabel = ORCHARD_STATUS_LABEL;
  protected readonly progress = progressOf;
  protected readonly orchards = computed(() => (this.tour() ? this.store.orchardsOf(this.tour()!.id) : []));
  protected readonly harvested = computed(() => this.orchards().reduce((s, o) => s + o.harvestedKg, 0));
  protected readonly estimated = computed(() => this.orchards().reduce((s, o) => s + o.estimatedKg, 0));
  protected readonly totalProgress = computed(() => progressOf({ estimatedKg: this.estimated(), harvestedKg: this.harvested() }));

  protected can(a: TourAction): boolean {
    const t = this.tour();
    return !!t && this.store.canDo(t, a);
  }

  protected run(a: TourAction): void {
    void this.store.tourAction(this.tour()!.id, a);
  }
}
