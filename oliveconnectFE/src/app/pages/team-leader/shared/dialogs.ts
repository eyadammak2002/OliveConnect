import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { LocaleDatePipe, LocaleNumberPipe, TranslateEnumPipe, TranslatePipe } from '../../../i18n/i18n.pipes';
import { FormsModule } from '@angular/forms';
import { TeamLeaderStore } from '../team-leader.store';
import {
  ALERT_TYPES, AlertPriority, AlertType, HarvestFormValue, ORCHARD_STATUS_LABEL, PRIORITY_LABEL, RESOURCE_LABEL,
  ResourceKind, TOUR_STATUS_LABEL, progressOf,
} from '../team-leader.model';
import { TlIcon, TlModal, TlProgress, TlStatus } from './ui';
import { translate } from '../../../i18n/i18n.service';

/* ------------------------------------------------------------------ Enregistrer une récolte */
@Component({
  selector: 'tl-harvest-dialog',
  imports: [FormsModule, LocaleNumberPipe, TranslatePipe, TlModal, TlIcon, TlProgress],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <tl-modal [title]="'tl.recordHarvest' | t" [subtitle]="'tl.dlg.hvSub' | t" (closed)="close()">
      <form (ngSubmit)="submit()" novalidate>
        <div class="form-grid">
          <div class="field">
            <label for="h-orchard">{{ 'tl.dlg.hvOrchard' | t }} *</label>
            <select id="h-orchard" name="orchardId" [ngModel]="form().orchardId" (ngModelChange)="patch({ orchardId: $event })">
              <option value="">{{ 'tl.dlg.choose' | t }}</option>
              @for (o of selectable(); track o.id) {
                <option [value]="o.id">{{ o.name }} · {{ o.farmer }}</option>
              }
            </select>
            @if (selectable().length === 0) { <small class="hint">{{ 'tl.dlg.startFirst' | t }}</small> }
          </div>
          @if (orchard(); as o) {
            <div class="preview">
              <span>{{ 'tl.estimated' | t }} <b>{{ o.estimatedKg | lnumber: '1.0-0' }} kg</b></span>
              <span>{{ 'tl.dlg.already' | t }} <b>{{ o.harvestedKg | lnumber: '1.0-0' }} kg</b></span>
              <span>{{ 'tl.dlg.remaining' | t }} <b>{{ Math.max(0, o.estimatedKg - o.harvestedKg) | lnumber: '1.0-0' }} kg</b></span>
            </div>
          }
          <div class="form-grid two">
            <div class="field">
              <label for="h-qty">{{ 'tl.dlg.qty' | t }} *</label>
              <input id="h-qty" name="quantityKg" type="number" inputmode="numeric" min="1" step="1" [placeholder]="'tl.dlg.qtyPh' | t"
                     [ngModel]="form().quantityKg" (ngModelChange)="patch({ quantityKg: $event })">
            </div>
            <div class="field">
              <label for="h-st">{{ 'tl.dlg.after' | t }} *</label>
              <select id="h-st" name="statusAfter" [ngModel]="form().statusAfter" (ngModelChange)="patch({ statusAfter: $event })">
                <option value="PARTIAL">{{ statusLabel.PARTIAL }}</option>
                <option value="HARVESTED">{{ statusLabel.HARVESTED }}</option>
              </select>
            </div>
          </div>

          @if (orchard() && evaluation().newTotalKg > 0) {
            <div class="preview" aria-live="polite">
              <span>{{ 'tl.dlg.totalAfter' | t }} <b>{{ evaluation().newTotalKg | lnumber: '1.0-0' }} kg</b></span>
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
          <button type="button" class="btn" (click)="close()">{{ 'common.cancel' | t }}</button>
          <button type="submit" class="btn primary" [disabled]="store.busy()">
            @if (store.busy()) { <span class="spin"></span> } {{ 'tl.dlg.save' | t }}
          </button>
        </div>
      </form>
    </tl-modal>`,
})
export class HarvestDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly Math = Math;
  protected readonly statusLabel = ORCHARD_STATUS_LABEL;
  protected readonly submitted = signal(false);

  /** Seuls les vergers d'une tournée en cours peuvent être récoltés. */
  protected readonly selectable = computed(() =>
    this.store.orchards().filter((o) => this.store.tourOf(o.tourId)?.status === 'IN_PROGRESS' && o.status !== 'HARVESTED'));

  protected readonly form = signal<Partial<HarvestFormValue>>(this.initialForm());

  private initialForm(): Partial<HarvestFormValue> {
    const open = this.store.orchards().filter((o) => this.store.tourOf(o.tourId)?.status === 'IN_PROGRESS' && o.status !== 'HARVESTED');
    const id = this.store.harvestModal()?.orchardId ?? (open.length === 1 ? open[0].id : '');
    return { orchardId: id, statusAfter: 'PARTIAL' };
  }

  protected readonly orchard = computed(() => (this.form().orchardId ? this.store.orchardById(this.form().orchardId!) : undefined));
  protected readonly evaluation = computed(() => this.store.evaluateHarvest(this.form()));
  protected readonly visibleErrors = computed(() => {
    const errs = this.evaluation().errors;
    const missing = this.evaluation().missing;
    return this.submitted() ? errs : errs.filter((e) => !missing.includes(e));
  });

  protected patch(p: Partial<HarvestFormValue>): void {
    this.form.update((f) => ({ ...f, ...p }));
  }

  protected close(): void {
    this.store.harvestModal.set(null);
  }

  protected async submit(): Promise<void> {
    this.submitted.set(true);
    if (this.evaluation().errors.length) return;
    const f = this.form();
    const ok = await this.store.recordHarvest({
      orchardId: f.orchardId!, quantityKg: Number(f.quantityKg), statusAfter: f.statusAfter ?? 'PARTIAL',
    });
    if (ok) this.close();
  }
}

/* ------------------------------------------------------------------ Signaler un incident */
@Component({
  selector: 'tl-alert-dialog',
  imports: [FormsModule, TranslatePipe, TranslateEnumPipe, TlModal, TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <tl-modal [title]="'tl.hv.report' | t" [subtitle]="'tl.dlg.alSub' | t" (closed)="close()">
      <form (ngSubmit)="submit()" novalidate>
        <div class="form-grid">
          <div class="field">
            <label for="a-type">{{ 'tl.dlg.alType' | t }} *</label>
            <select id="a-type" name="type" [(ngModel)]="type">
              @for (t of types; track t) { <option [value]="t">{{ t | tenum: 'tlAlertType' }}</option> }
            </select>
          </div>
          <div class="form-grid two">
            <div class="field">
              <label for="a-tour">{{ 'tl.tour' | t }} *</label>
              <select id="a-tour" name="tourId" [ngModel]="tourId()" (ngModelChange)="tourId.set($event); orchardId = ''">
                <option value="">{{ 'tl.dlg.chooseShort' | t }}</option>
                @for (t of openTours(); track t.id) { <option [value]="t.id">{{ t.reference }}</option> }
              </select>
            </div>
            <div class="field">
              <label for="a-or">{{ 'tl.dlg.orchardConcerned' | t }}</label>
              <select id="a-or" name="orchardId" [(ngModel)]="orchardId">
                <option value="">{{ 'tl.dlg.wholeTour' | t }}</option>
                @for (o of tourOrchards(); track o.id) { <option [value]="o.id">{{ o.name }}</option> }
              </select>
            </div>
          </div>
          <div class="field">
            <label for="a-pr">{{ 'tl.dlg.priority' | t }} *</label>
            <select id="a-pr" name="priority" [(ngModel)]="priority">
              @for (p of priorities; track p) { <option [value]="p">{{ priorityLabel[p] }}</option> }
            </select>
          </div>
          <div class="field">
            <label for="a-d">{{ 'tl.dlg.description' | t }} * <small style="font-weight:400">({{ description.length }}/400)</small></label>
            <textarea id="a-d" name="description" maxlength="400" [(ngModel)]="description" [placeholder]="'tl.dlg.descPh' | t"></textarea>
          </div>
          @if (openTours().length === 0) { <div class="msg info"><tl-icon name="info" [size]="16" /><span>{{ 'tl.dlg.noOpen' | t }}</span></div> }
          @if (error()) { <div class="msg err"><tl-icon name="alert" [size]="16" /><span>{{ error() }}</span></div> }
        </div>
        <div class="modal-actions">
          <button type="button" class="btn" (click)="close()">{{ 'common.cancel' | t }}</button>
          <button type="submit" class="btn primary" [disabled]="store.busy() || openTours().length === 0">
            @if (store.busy()) { <span class="spin"></span> } {{ 'tl.dlg.send' | t }}
          </button>
        </div>
      </form>
    </tl-modal>`,
})
export class AlertDialog {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly types = ALERT_TYPES;
  protected readonly priorities: AlertPriority[] = ['LOW', 'MEDIUM', 'HIGH'];
  protected readonly priorityLabel = PRIORITY_LABEL;
  protected readonly openTours = computed(() => this.store.tours().filter((t) => t.status !== 'COMPLETED'));
  protected type: AlertType = 'Panne d’équipement';
  protected readonly tourId = signal(this.initialTour());
  protected orchardId = this.store.alertModal()?.orchardId ?? '';
  protected priority: AlertPriority = 'MEDIUM';
  protected description = '';
  protected readonly error = signal('');
  protected readonly tourOrchards = computed(() => this.store.orchardsOf(this.tourId()));

  private initialTour(): string {
    const m = this.store.alertModal();
    const fromOrchard = m?.orchardId ? this.store.orchardById(m.orchardId)?.tourId : undefined;
    const today = this.store.todayTour();
    return m?.tourId ?? fromOrchard ?? (today && today.status !== 'COMPLETED' ? today.id : '');
  }

  protected close(): void {
    this.store.alertModal.set(null);
  }

  protected async submit(): Promise<void> {
    this.error.set('');
    if (!this.tourId()) return this.error.set(translate('tl.chooseTour'));
    if (this.description.trim().length < 10) return this.error.set(translate('tl.describe'));
    const ok = await this.store.createAlert({
      type: this.type, tourId: this.tourId(), orchardId: this.orchardId, description: this.description, priority: this.priority,
    });
    if (ok) this.close();
  }
}

/* ------------------------------------------------------------------ Détails d'une tournée */
@Component({
  selector: 'tl-tour-detail-dialog',
  imports: [LocaleDatePipe, LocaleNumberPipe, TranslatePipe, TlModal, TlStatus, TlProgress],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (tour(); as t) {
      <tl-modal [title]="t.reference" [subtitle]="'tl.dlg.tourDetail' | t" [wide]="true" (closed)="close()">
        <dl class="kv">
          <dt>{{ 'common.status' | t }}</dt><dd><tl-status [status]="t.status" [label]="tourLabel[t.status]" /></dd>
          <dt>{{ 'tl.dlg.planned' | t }}</dt><dd>{{ t.startsAt | ldate: 'EEEE d MMMM y, HH:mm' }}</dd>
          <dt>{{ 'tl.resource.PRESSOIR' | t }}</dt><dd>{{ t.pressoirName ?? '—' }}</dd>
          <dt>{{ 'tl.dlg.estQty' | t }}</dt><dd>{{ t.dailyTargetKg | lnumber: '1.0-0' }} kg</dd>
          <dt>{{ 'tl.harvested' | t }}</dt><dd>{{ store.tourHarvestedKg(t.id) | lnumber: '1.0-0' }} kg</dd>
          @for (g of groups(); track g.kind) {
            <dt>{{ resourceLabel[g.kind] }}</dt><dd>{{ g.names }}</dd>
          }
          @if (t.notes) { <dt>{{ 'tl.dlg.notes' | t }}</dt><dd style="font-weight:400">{{ t.notes }}</dd> }
        </dl>
        <h3 class="dialog-subtitle">{{ 'tl.dlg.orchards' | t: { count: orchards().length } }}</h3>
        <div class="list">
          @for (o of orchards(); track o.id) {
            <div class="row-item">
              <div class="grow"><strong>{{ o.name }}</strong><small>{{ o.farmer }}{{ o.areaHa ? ' · ' + o.areaHa + ' ha' : '' }} · {{ o.variety }}</small></div>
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
  protected readonly resourceLabel = RESOURCE_LABEL;
  protected readonly progress = progressOf;
  protected readonly tour = computed(() => this.store.tourOf(this.store.tourDetailId()));
  protected readonly orchards = computed(() => this.store.orchardsOf(this.store.tourDetailId() ?? ''));
  protected readonly groups = computed(() => {
    const res = (this.tour()?.resources ?? []).filter((r) => r.kind !== 'PRESSOIR');
    const kinds: ResourceKind[] = ['WORKER', 'TRACTOR', 'BENNE', 'EQUIPMENT'];
    return kinds
      .map((kind) => ({ kind, names: res.filter((r) => r.kind === kind).map((r) => r.name).join(', ') }))
      .filter((g) => g.names);
  });

  protected close(): void {
    this.store.tourDetailId.set(null);
  }
}
