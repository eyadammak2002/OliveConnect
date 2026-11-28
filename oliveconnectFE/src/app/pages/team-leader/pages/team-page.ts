import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { TeamLeaderStore } from '../team-leader.store';
import { CrewMember } from '../team-leader.model';
import { TlEmpty, TlIcon } from '../shared/ui';

@Component({
  selector: 'app-tl-team',
  imports: [TlIcon, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Équipe de récolte</h1><p>Consultation de l’équipe affectée à chaque tournée.</p></div>
      <select class="btn" style="min-height:42px" aria-label="Tournée" [value]="effectiveTour()" (change)="tourId.set($any($event.target).value)">
        @for (t of store.tours(); track t.id) { <option [value]="t.id">{{ t.reference }}</option> }
      </select>
    </div>
    <div class="msg info"><tl-icon name="shield" [size]="16" /><span>Les affectations (ouvriers, tracteurs, matériel) sont gérées par le <b>responsable logistique</b>. Vous pouvez seulement signaler une absence ou un problème.</span></div>

    @if (store.loading()) {
      <div class="skeleton" style="height:240px"></div>
    } @else if (members().length === 0) {
      <div class="tl-card"><tl-empty icon="users" title="Aucun ouvrier affecté">Aucun membre n’est affecté à cette tournée{{ store.source() === 'api' ? ' (l’API ne fournit pas la composition des équipes au chef d’équipe).' : '.' }}</tl-empty></div>
    } @else {
      <section class="tl-grid" style="grid-template-columns:repeat(auto-fill,minmax(270px,1fr))">
        @for (m of members(); track m.id) {
          <article class="tl-card" style="display:flex;flex-direction:column;gap:10px">
            <div style="display:flex;gap:12px;align-items:center">
              <span class="tl-avatar" [style.background]="color(m)">{{ m.firstName[0] }}{{ m.lastName[0] }}</span>
              <div style="min-width:0"><strong>{{ m.firstName }} {{ m.lastName }}</strong><div style="color:var(--tl-soft);font-size:13px">{{ m.role }}</div></div>
            </div>
            <dl class="kv" style="grid-template-columns:110px 1fr">
              <dt>Disponibilité</dt><dd>{{ m.availability }}</dd>
              <dt>Présence</dt>
              <dd><span class="tl-pill" [style.background]="m.presence === 'PRESENT' ? '#dcf5e3' : m.presence === 'ABSENT' ? '#fdecec' : '#eef1ec'" [style.color]="m.presence === 'PRESENT' ? '#166534' : m.presence === 'ABSENT' ? '#b91c1c' : '#475569'">{{ m.presence === 'PRESENT' ? 'Présent' : m.presence === 'ABSENT' ? 'Absent' : 'Non pointé' }}</span></dd>
              <dt>Heures</dt><dd>{{ m.hoursWorked }} h</dd>
            </dl>
            @if (m.issue) { <div class="msg warn"><tl-icon name="info" [size]="16" /><span>{{ m.issue }}</span></div> }
            <div class="btn-row" style="margin-top:auto">
              @if (m.presence !== 'PRESENT') { <button class="btn sm" type="button" (click)="store.markPresent(m.id)"><tl-icon name="check" [size]="15" /> Confirmer présent</button> }
              @if (m.presence !== 'ABSENT') { <button class="btn sm" type="button" (click)="store.absenceModalId.set(m.id)"><tl-icon name="user-x" [size]="15" /> Signaler une absence</button> }
              <button class="btn sm" type="button" (click)="store.alertModal.set({})"><tl-icon name="alert" [size]="15" /> Problème</button>
            </div>
          </article>
        }
      </section>
      <p style="color:var(--tl-soft);font-size:13px">{{ present() }} présent(s) sur {{ members().length }} · {{ hours() }} h travaillées au total.</p>
    }`,
})
export class TeamPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly tourId = signal('');
  protected readonly effectiveTour = computed(() => this.tourId() || this.store.todayTour()?.id || '');
  protected readonly members = computed(() => this.store.crew().filter((c) => c.tourId === this.effectiveTour()));
  protected readonly present = computed(() => this.members().filter((m) => m.presence === 'PRESENT').length);
  protected readonly hours = computed(() => this.members().reduce((s, m) => s + m.hoursWorked, 0));

  protected color(m: CrewMember): string {
    const palette = ['#2f6b3a', '#2563eb', '#b45309', '#7c3aed', '#0f766e', '#be185d'];
    return palette[(m.firstName.charCodeAt(0) + m.lastName.charCodeAt(0)) % palette.length];
  }
}
