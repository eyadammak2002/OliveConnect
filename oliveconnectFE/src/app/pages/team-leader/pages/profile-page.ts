import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { AuthService } from '../../../services/auth.service';
import { TeamLeaderStore } from '../team-leader.store';
import { TlIcon } from '../shared/ui';

@Component({
  selector: 'app-tl-profile',
  imports: [DecimalPipe, TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title"><div><h1>Mon profil</h1><p>Informations de votre compte et périmètre de votre rôle.</p></div></div>
    <section class="tl-split" style="grid-template-columns:unset">
      <article class="tl-card" style="display:flex;gap:16px;align-items:center;flex-wrap:wrap">
        <span class="tl-avatar lg">{{ initials() }}</span>
        <div style="flex:1;min-width:200px">
          <h2 style="font-size:20px">{{ user()?.fullName }}</h2>
          <p style="color:var(--tl-soft)">Chef d’équipe de récolte</p>
          <p style="margin-top:6px;display:flex;gap:6px;align-items:center;font-size:13.5px"><tl-icon name="mail" [size]="15" /> {{ user()?.email }}</p>
        </div>
        <dl class="kv" style="grid-template-columns:auto auto;gap:6px 24px">
          <dt>Tournées</dt><dd>{{ store.stats().assigned }}</dd>
          <dt>Opérations</dt><dd>{{ store.operations().length }}</dd>
          <dt>Total récolté</dt><dd>{{ store.stats().totalKg | number: '1.0-0' : 'fr' }} kg</dd>
        </dl>
      </article>
    </section>
    <section class="cards-3" style="grid-template-columns:repeat(auto-fit,minmax(280px,1fr))">
      <article class="tl-card">
        <header><h2>Ce que vous pouvez faire</h2></header>
        <ul class="scope-list yes">
          @for (t of can; track t) { <li><tl-icon name="check" [size]="16" /><span>{{ t }}</span></li> }
        </ul>
      </article>
      <article class="tl-card">
        <header><h2>Hors de votre périmètre</h2></header>
        <ul class="scope-list no">
          @for (t of cannot; track t) { <li><tl-icon name="x" [size]="16" /><span>{{ t }}</span></li> }
        </ul>
      </article>
    </section>`,
})
export class ProfilePage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly user = inject(AuthService).currentUser;
  protected readonly initials = computed(() => (this.user()?.fullName ?? 'CE').split(/\s+/).slice(0, 2).map((p) => p[0]).join('').toUpperCase());
  protected readonly can = [
    'Consulter les tournées qui vous sont affectées',
    'Démarrer, suspendre, reprendre et terminer vos tournées',
    'Enregistrer les quantités récoltées et mettre à jour le statut des vergers',
    'Signaler une absence ou un incident au responsable de collecte',
    'Consulter et exporter l’historique de vos opérations',
  ];
  protected readonly cannot = [
    'Créer, modifier ou annuler une tournée (responsable de collecte)',
    'Modifier les affectations d’ouvriers, tracteurs, bennes ou matériel (responsable logistique)',
    'Traiter ou clôturer les alertes (responsable de collecte)',
    'Gérer les comptes, rôles et variétés (administrateur)',
  ];
}
