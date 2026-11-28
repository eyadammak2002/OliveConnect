import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import {
  ALERT_TYPES, AlertPriority, AlertType, EQUIPMENTS, HarvestFormValue, ORCHARD_STATUS_LABEL, OrchardStatus,
  TOUR_STATUS_LABEL, progressOf,
} from '../team-leader.model';
import { TlIcon, TlModal, TlProgress, TlStatus } from './ui';

const toLocalInput = (d = new Date()): string => {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
};

/* ------------------------------------------------------------------ Enregistrer une récolte */
@Component({
  selector: 'tl-harvest-dialog',
  imports: [FormsModule, DecimalPipe, TlModal, TlIcon, TlProgress],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <tl-modal title="Enregistrer une récolte" subtitle="Quantités en kilogrammes" (closed)="close()">
      <form (ngSubmit)="submit()" #f="ngForm" novalidate>
        <div class="form-grid">
          <div class="field">
            <label for="h-orchard">Demande de récolte *</label>
            <select id="h-orchard" name="orchardId" [ngModel]="form().orchardId" (ngModelChange)="patch({ orchardId: $event })">
              <option value="">— Choisir la demande à récolter —</option>
              @for (o of selectable(); track o.id) {
                <option [value]="o.id">{{ o.name }} · {{ o.farmer }}</option>
              }
            </select>
          </div>
          @if (orchard(); as o) {
            <div class="preview">
              <span>Demandé <b>{{ o.estimatedKg | number: '1.0-0' : 'fr' }} kg</b></span>
              <span>Déjà récolté <b>{{ o.harvestedKg | number: '1.0-0' : 'fr' }} kg</b></span>
              <span>Reste <b>{{ Math.max(0, o.estimatedKg - o.harvestedKg) | number: '1.0-0' : 'fr' }} kg</b></span>
            </div>
          }
          <div class="form-grid two">
            <div class="field">
              <label for="h-at">Date et heure *</label>
              <input id="h-at" name="at" type="datetime-local" [max]="maxAt" [ngModel]="form().at" (ngModelChange)="patch({ at: $event })">
            </div>
            <div class="field">
              <label for="h-qty">Quantité récoltée (kg) *</label>
              <input id="h-qty" name="quantityKg" type="number" inputmode="decimal" min="0" step="10" placeholder="ex. 1250"
                     [ngModel]="form().quantityKg" (ngModelChange)="patch({ quantityKg: $event })">
            </div>
            <div class="field">
              <label for="h-w">Nombre d’ouvriers mobilisés *</label>
              <input id="h-w" name="workers" type="number" inputmode="numeric" min="1" step="1"
                     [ngModel]="form().workers" (ngModelChange)="patch({ workers: $event })">
            </div>
            <div class="field">
              <label for="h-st">Statut du verger après l’opération *</label>
              <select id="h-st" name="statusAfter" [ngModel]="form().statusAfter" (ngModelChange)="patch({ statusAfter: $event })">
                @for (s of statusChoices; track s) { <option [value]="s">{{ statusLabel[s] }}</option> }
              </select>
            </div>
          </div>
          <div class="field">
            <span class="lbl">Équipements utilisés</span>
            <div class="chips">
              @for (e of equipments; track e) {
                <button type="button" class="chip" [class.on]="form().equipment?.includes(e)" (click)="toggleEquipment(e)">{{ e }}</button>
              }
            </div>
          </div>
          <div class="field">
            <label for="h-obs">Observations</label>
            <textarea id="h-obs" name="observations" maxlength="500" placeholder="Qualité des olives, météo, difficultés…"
                      [ngModel]="form().observations" (ngModelChange)="patch({ observations: $event })"></textarea>
          </div>

          @if (orchard() && evaluation().newTotalKg > 0) {
            <div class="preview" aria-live="polite">
              <span>Total après opération <b>{{ evaluation().newTotalKg | number: '1.0-0' : 'fr' }} kg</b></span>
              <tl-progress style="flex:1;min-width:160px" [value]="evaluation().newProgress" />
            </div>
          }
          @if (submitted() || form().quantityKg !== undefined) {
            <div class="msgs">
              @for (e of visibleErrors(); track e) { <div class="msg err"><tl-icon name="alert" [size]="16" /><span>{{ e }}</span></div> }
              @for (w of evaluation().warnings; track w) { <div class="msg warn"><tl-icon name="info" [size]="16" /><span>{{ w }}</span></div> }
            </div>
          }
        </div>
        <div class="modal-actions">
          <button type="button" class="btn" (click)="close()">Annuler</button>
          <button type="submit" class="btn primary" [disabled]="store.busy()">
            @if (store.busy()) { <span class="spin"></span> } Enregistrer la récolte
          </button>
        </div>
      </form>
    </tl-modal>`,
})
export class HarvestDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly Math = Math;
  protected readonly equipments = EQUIPMENTS;
  protected readonly statusLabel = ORCHARD_STATUS_LABEL;
  protected readonly statusChoices: OrchardStatus[] = ['IN_PROGRESS', 'PARTIAL', 'HARVESTED', 'INCIDENT'];
  protected readonly maxAt = toLocalInput();
  protected readonly submitted = signal(false);

  protected readonly form = signal<Partial<HarvestFormValue>>(this.initialForm());

  private initialForm(): Partial<HarvestFormValue> {
    const open = this.store.orchards().filter((x) => this.store.tourOf(x.tourId)?.status === 'IN_PROGRESS');
    // Une seule demande à récolter : elle est présélectionnée.
    const id = this.store.harvestModal()?.orchardId ?? (open.length === 1 ? open[0].id : '');
    const o = this.store.orchardById(id);
    return {
      orchardId: id, at: toLocalInput(), workers: 8, equipment: [], observations: '',
      statusAfter: o && o.status !== 'TO_HARVEST' ? o.status : 'IN_PROGRESS',
    };
  }

  /** Demandes de la tournée en cours : seules celles-ci peuvent être récoltées. */
  protected readonly selectable = computed(() =>
    this.store.orchards().filter((o) => this.store.tourOf(o.tourId)?.status === 'IN_PROGRESS'));
  protected readonly orchard = computed(() => (this.form().orchardId ? this.store.orchardById(this.form().orchardId!) : undefined));
  protected readonly evaluation = computed(() => this.store.evaluateHarvest(this.form()));
  protected readonly visibleErrors = computed(() => {
    const errs = this.evaluation().errors;
    return this.submitted() ? errs : errs.filter((e) => !e.startsWith('Sélectionnez') && !e.startsWith('Saisissez'));
  });

  protected patch(p: Partial<HarvestFormValue>): void {
    this.form.update((f) => ({ ...f, ...p }));
  }

  protected toggleEquipment(e: string): void {
    const cur = this.form().equipment ?? [];
    this.patch({ equipment: cur.includes(e) ? cur.filter((x) => x !== e) : [...cur, e] });
  }

  protected close(): void {
    this.store.harvestModal.set(null);
  }

  protected async submit(): Promise<void> {
    this.submitted.set(true);
    if (this.evaluation().errors.length) return;
    const f = this.form();
    const ok = await this.store.recordHarvest({
      orchardId: f.orchardId!, at: f.at!, quantityKg: Number(f.quantityKg), workers: Number(f.workers),
      equipment: f.equipment ?? [], observations: f.observations ?? '', statusAfter: f.statusAfter!,
    });
    if (ok) this.close();
  }
}

/* ------------------------------------------------------------------ Signaler un problème */
@Component({
  selector: 'tl-alert-dialog',
  imports: [FormsModule, TlModal, TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <tl-modal title="Signaler un problème" subtitle="L’alerte pourra ensuite être transmise au responsable de collecte" (closed)="close()">
      <form (ngSubmit)="submit()" novalidate>
        <div class="form-grid">
          <div class="field">
            <label for="a-type">Type d’alerte *</label>
            <select id="a-type" name="type" [(ngModel)]="type">
              @for (t of types; track t) { <option [value]="t">{{ t }}</option> }
            </select>
          </div>
          <div class="form-grid two">
            <div class="field">
              <label for="a-or">Verger concerné *</label>
              <select id="a-or" name="orchardId" [(ngModel)]="orchardId">
                <option value="">— Choisir —</option>
                @for (o of store.orchards(); track o.id) { <option [value]="o.id">{{ o.name }}</option> }
              </select>
            </div>
            <div class="field">
              <label for="a-pr">Niveau de priorité *</label>
              <select id="a-pr" name="priority" [(ngModel)]="priority">
                @for (p of priorities; track p) { <option [value]="p">{{ p }}</option> }
              </select>
            </div>
          </div>
          <div class="field">
            <label for="a-d">Description * <small style="font-weight:400">({{ description.length }}/400)</small></label>
            <textarea id="a-d" name="description" maxlength="400" [(ngModel)]="description" placeholder="Décrivez la situation sur le terrain…"></textarea>
          </div>
          <label style="display:flex;gap:8px;align-items:center">
            <input type="checkbox" name="flag" [(ngModel)]="flagOrchard" style="width:18px;height:18px">
            <span>Marquer le verger (et la tournée en cours) en « Problème signalé »</span>
          </label>
          @if (error()) { <div class="msg err"><tl-icon name="alert" [size]="16" /><span>{{ error() }}</span></div> }
        </div>
        <div class="modal-actions">
          <button type="button" class="btn" (click)="close()">Annuler</button>
          <button type="submit" class="btn primary" [disabled]="store.busy()">
            @if (store.busy()) { <span class="spin"></span> } Enregistrer l’alerte
          </button>
        </div>
      </form>
    </tl-modal>`,
})
export class AlertDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly types = ALERT_TYPES;
  protected readonly priorities: AlertPriority[] = ['Basse', 'Moyenne', 'Haute'];
  protected type: AlertType = 'Panne d’équipement';
  protected orchardId = this.store.alertModal()?.orchardId ?? this.store.todayTour()?.orchardIds[0] ?? '';
  protected priority: AlertPriority = 'Moyenne';
  protected description = '';
  protected flagOrchard = false;
  protected readonly error = signal('');

  protected close(): void {
    this.store.alertModal.set(null);
  }

  protected async submit(): Promise<void> {
    this.error.set('');
    if (!this.orchardId) return this.error.set('Choisissez le verger concerné.');
    if (this.description.trim().length < 10) return this.error.set('Décrivez le problème (10 caractères minimum).');
    const ok = await this.store.createAlert({
      type: this.type, orchardId: this.orchardId, description: this.description, priority: this.priority, flagOrchard: this.flagOrchard,
    });
    if (ok) this.close();
  }
}

/* ------------------------------------------------------------------ Absence d'un ouvrier */
@Component({
  selector: 'tl-absence-dialog',
  imports: [FormsModule, TlModal, TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <tl-modal title="Signaler une absence" [subtitle]="worker()?.firstName + ' ' + worker()?.lastName" (closed)="close()">
      <form (ngSubmit)="submit()" novalidate>
        <div class="form-grid">
          <div class="field">
            <label for="ab-r">Motif / problème opérationnel *</label>
            <textarea id="ab-r" name="reason" [(ngModel)]="reason" maxlength="250" placeholder="Absence non justifiée, retard, blessure…"></textarea>
          </div>
          <label style="display:flex;gap:8px;align-items:center">
            <input type="checkbox" name="fw" [(ngModel)]="forward" style="width:18px;height:18px">
            <span>Informer le responsable de collecte (alerte « Manque de main-d’œuvre »)</span>
          </label>
          <div class="msg info"><tl-icon name="info" [size]="16" /><span>Vous signalez l’absence mais ne modifiez pas les affectations, gérées par le responsable logistique.</span></div>
          @if (error()) { <div class="msg err"><tl-icon name="alert" [size]="16" /><span>{{ error() }}</span></div> }
        </div>
        <div class="modal-actions">
          <button type="button" class="btn" (click)="close()">Annuler</button>
          <button type="submit" class="btn primary" [disabled]="store.busy()">@if (store.busy()) { <span class="spin"></span> } Enregistrer</button>
        </div>
      </form>
    </tl-modal>`,
})
export class AbsenceDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly worker = computed(() => this.store.crew().find((c) => c.id === this.store.absenceModalId()));
  protected reason = '';
  protected forward = true;
  protected readonly error = signal('');

  protected close(): void {
    this.store.absenceModalId.set(null);
  }

  protected async submit(): Promise<void> {
    if (this.reason.trim().length < 5) return this.error.set('Précisez le motif (5 caractères minimum).');
    const ok = await this.store.reportAbsence(this.store.absenceModalId()!, this.reason, this.forward);
    if (ok) this.close();
  }
}

/* ------------------------------------------------------------------ Détails d'une tournée */
@Component({
  selector: 'tl-tour-detail-dialog',
  imports: [DatePipe, DecimalPipe, TlModal, TlStatus, TlProgress],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (tour(); as t) {
      <tl-modal [title]="t.reference" subtitle="Détail de la tournée" [wide]="true" (closed)="close()">
        <dl class="kv">
          <dt>Statut</dt><dd><tl-status [status]="t.status" [label]="tourLabel[t.status]" /></dd>
          <dt>Départ prévu</dt><dd>{{ t.startsAt | date: 'EEEE d MMMM y, HH:mm' : '' : 'fr' }}</dd>
          <dt>Objectif du jour</dt><dd>{{ t.dailyTargetKg | number: '1.0-0' : 'fr' }} kg</dd>
          <dt>Récolté</dt><dd>{{ store.tourHarvestedKg(t.id) | number: '1.0-0' : 'fr' }} kg</dd>
          <dt>Équipe</dt><dd>{{ crewCount() }} ouvrier(s) affecté(s)</dd>
        </dl>
        <h3 style="margin:16px 0 8px;font-size:15px">Vergers ({{ orchards().length }})</h3>
        <div class="list">
          @for (o of orchards(); track o.id) {
            <div class="row-item">
              <div class="grow"><strong>{{ o.name }}</strong><small>{{ o.farmer }} · {{ o.location }} · {{ o.areaHa }} ha · {{ o.variety }}</small></div>
              <div style="min-width:130px"><tl-progress [value]="progress(o)" /></div>
              <tl-status [status]="o.status" [label]="orchardLabel[o.status]" />
            </div>
          }
        </div>
      </tl-modal>
    }`,
})
export class TourDetailDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly tourLabel = TOUR_STATUS_LABEL;
  protected readonly orchardLabel = ORCHARD_STATUS_LABEL;
  protected readonly progress = progressOf;
  protected readonly tour = computed(() => this.store.tourOf(this.store.tourDetailId() ?? ''));
  protected readonly orchards = computed(() => this.store.orchardsOf(this.store.tourDetailId() ?? ''));
  protected readonly crewCount = computed(() => this.store.crew().filter((c) => c.tourId === this.store.tourDetailId()).length);

  protected close(): void {
    this.store.tourDetailId.set(null);
  }
}

/* ------------------------------------------------------------------ Détails d'une alerte */
@Component({
  selector: 'tl-alert-detail-dialog',
  imports: [DatePipe, TlModal, TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (alert(); as a) {
      <tl-modal [title]="a.type" subtitle="Alerte terrain" (closed)="close()">
        <dl class="kv">
          <dt>Verger</dt><dd>{{ store.orchardById(a.orchardId)?.name ?? '—' }}</dd>
          <dt>Date et heure</dt><dd>{{ a.at | date: 'dd/MM/y HH:mm' }}</dd>
          <dt>Priorité</dt><dd><span [class]="'tl-pill prio ' + a.priority">{{ a.priority }}</span></dd>
          <dt>Traitement</dt><dd>{{ a.state }}</dd>
          <dt>Description</dt><dd style="font-weight:400">{{ a.description }}</dd>
        </dl>
        <div class="modal-actions">
          <button class="btn" type="button" (click)="close()">Fermer</button>
          @if (a.state === 'Nouvelle') {
            <button class="btn primary" type="button" [disabled]="store.busy()" (click)="forward(a.id)"><tl-icon name="send" [size]="16" /> Transmettre au responsable de collecte</button>
          }
        </div>
      </tl-modal>
    }`,
})
export class AlertDetailDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly alert = computed(() => this.store.alerts().find((a) => a.id === this.store.alertDetailId()));

  protected close(): void {
    this.store.alertDetailId.set(null);
  }

  protected async forward(id: string): Promise<void> {
    await this.store.forwardAlert(id);
  }
}
