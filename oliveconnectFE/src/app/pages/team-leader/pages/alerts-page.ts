import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import { ALERT_TYPES } from '../team-leader.model';
import { TlEmpty, TlIcon } from '../shared/ui';

/** Incidents transmis au responsable de collecte (enregistrés côté serveur sous forme de notifications). */
@Component({
  selector: 'app-tl-alerts',
  imports: [DatePipe, FormsModule, TlIcon, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Incidents terrain</h1><p>Problèmes signalés au responsable de collecte pendant vos tournées.</p></div>
      <button class="btn primary" type="button" (click)="store.alertModal.set({})"><tl-icon name="plus" [size]="16" /> Signaler un incident</button>
    </div>
    <article class="tl-card">
      <div class="tl-filters">
        <select aria-label="Type" [ngModel]="type()" (ngModelChange)="type.set($event)">
          <option value="">Tous les types</option>@for (t of types; track t) { <option [value]="t">{{ t }}</option> }
        </select>
        <select aria-label="Tournée" [ngModel]="tourId()" (ngModelChange)="tourId.set($event)">
          <option value="">Toutes les tournées</option>@for (t of store.tours(); track t.id) { <option [value]="t.id">{{ t.reference }}</option> }
        </select>
      </div>
      @if (store.loading()) {
        <div class="skeleton" style="height:200px"></div>
      } @else {
        <div class="list">
          @for (a of rows(); track a.id) {
            <div class="row-item">
              <span class="tl-avatar sm warn"><tl-icon name="alert" [size]="16" /></span>
              <div class="grow">
                <strong>{{ a.type }}</strong>
                <small>{{ a.message }}</small>
              </div>
              <div class="row-meta">
                <span class="tl-pill">Transmis</span>
                <time class="muted">{{ a.at | date: 'dd/MM/y HH:mm' }}</time>
              </div>
            </div>
          } @empty { <tl-empty icon="circle-check" title="Aucun incident">Aucun incident ne correspond à ces filtres.</tl-empty> }
        </div>
      }
    </article>`,
})
export class AlertsPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly types = ALERT_TYPES;
  protected readonly type = signal('');
  protected readonly tourId = signal('');
  protected readonly rows = computed(() =>
    [...this.store.alerts()]
      .filter((a) => (!this.type() || a.type === this.type()) && (!this.tourId() || a.tourId === this.tourId()))
      .sort((a, b) => b.at.localeCompare(a.at)));
}
