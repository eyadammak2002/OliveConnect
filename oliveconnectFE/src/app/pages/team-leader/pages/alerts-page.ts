import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import { ALERT_TYPES, AlertState } from '../team-leader.model';
import { TlEmpty, TlIcon } from '../shared/ui';

const ALERT_ICON: Record<string, string> = {
  'Pluie': 'cloud-rain', 'Conditions météorologiques défavorables': 'cloud', 'Panne d’équipement': 'wrench',
  'Manque de main-d’œuvre': 'users', 'Problème de maturité': 'leaf', 'Problème d’accès au verger': 'map-pin',
};

@Component({
  selector: 'app-tl-alerts',
  imports: [DatePipe, FormsModule, TlIcon, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Alertes terrain</h1><p>Problèmes signalés pendant la récolte.</p></div>
      <button class="btn primary" type="button" (click)="store.alertModal.set({})"><tl-icon name="plus" [size]="16" /> Signaler un problème</button>
    </div>
    <article class="tl-card">
      <div class="tl-filters">
        <select aria-label="Type" [ngModel]="type()" (ngModelChange)="type.set($event)">
          <option value="">Tous les types</option>@for (t of types; track t) { <option [value]="t">{{ t }}</option> }
        </select>
        <select aria-label="Traitement" [ngModel]="state()" (ngModelChange)="state.set($event)">
          <option value="">Tous les traitements</option>@for (s of states; track s) { <option [value]="s">{{ s }}</option> }
        </select>
        <select aria-label="Priorité" [ngModel]="priority()" (ngModelChange)="priority.set($event)">
          <option value="">Toutes priorités</option><option>Haute</option><option>Moyenne</option><option>Basse</option>
        </select>
      </div>
      @if (store.loading()) {
        <div class="skeleton" style="height:200px"></div>
      } @else {
        <div class="list">
          @for (a of rows(); track a.id) {
            <div class="row-item" style="align-items:flex-start;flex-wrap:wrap">
              <span class="tl-avatar sm" style="background:#fff1d6;color:#b45309"><tl-icon [name]="icon[a.type]" [size]="17" /></span>
              <div class="grow">
                <strong>{{ a.type }}</strong>
                <small>{{ store.orchardById(a.orchardId)?.name ?? '—' }} · {{ a.at | date: 'dd/MM/y HH:mm' }}</small>
                <p style="margin-top:4px;font-size:13.5px">{{ a.description }}</p>
              </div>
              <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap">
                <span [class]="'tl-pill prio ' + a.priority">{{ a.priority }}</span>
                <span class="tl-pill">{{ a.state }}</span>
                <button class="btn sm" type="button" (click)="store.alertDetailId.set(a.id)"><tl-icon name="eye" [size]="15" /> Consulter</button>
                @if (a.state === 'Nouvelle') {
                  <button class="btn sm primary" type="button" [disabled]="store.busy()" (click)="store.forwardAlert(a.id)"><tl-icon name="send" [size]="15" /> Transmettre</button>
                }
              </div>
            </div>
          } @empty { <tl-empty icon="circle-check" title="Aucune alerte">Aucune alerte ne correspond à ces filtres.</tl-empty> }
        </div>
      }
    </article>`,
})
export class AlertsPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly types = ALERT_TYPES;
  protected readonly states: AlertState[] = ['Nouvelle', 'Transmise', 'En traitement', 'Résolue'];
  protected readonly icon = ALERT_ICON;
  protected readonly type = signal('');
  protected readonly state = signal('');
  protected readonly priority = signal('');
  protected readonly rows = computed(() =>
    [...this.store.alerts()]
      .filter((a) => (!this.type() || a.type === this.type()) && (!this.state() || a.state === this.state()) && (!this.priority() || a.priority === this.priority()))
      .sort((a, b) => b.at.localeCompare(a.at)));
}
