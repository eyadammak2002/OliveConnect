import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { LocaleNumberPipe, TranslatePipe } from '../../../i18n/i18n.pipes';
import { AuthService } from '../../../services/auth.service';
import { TeamLeaderStore } from '../team-leader.store';
import { TlIcon } from '../shared/ui';

@Component({
  selector: 'app-tl-profile',
  imports: [LocaleNumberPipe, TranslatePipe, TlIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title"><div><h1>{{ 'tl.profile' | t }}</h1><p>{{ 'tl.pr.sub' | t }}</p></div></div>
    <section class="tl-split" style="grid-template-columns:unset">
      <article class="tl-card" style="display:flex;gap:16px;align-items:center;flex-wrap:wrap">
        <span class="tl-avatar lg">{{ initials() }}</span>
        <div style="flex:1;min-width:200px">
          <h2 style="font-size:20px">{{ user()?.fullName }}</h2>
          <p class="muted">{{ 'tl.pr.role' | t }}</p>
          <p style="margin-top:6px;display:flex;gap:6px;align-items:center;font-size:13.5px"><tl-icon name="mail" [size]="15" /> {{ user()?.email }}</p>
        </div>
        <dl class="kv" style="grid-template-columns:auto auto;gap:6px 24px">
          <dt>{{ 'tl.tours' | t }}</dt><dd>{{ store.stats().assigned }}</dd>
          <dt>{{ 'tl.harvestedOrchards' | t }}</dt><dd>{{ store.stats().harvestedOrchards }}</dd>
          <dt>{{ 'tl.pr.total' | t }}</dt><dd>{{ store.stats().totalKg | lnumber: '1.0-0' }} kg</dd>
        </dl>
      </article>
    </section>
    <section class="cards-3" style="grid-template-columns:repeat(auto-fit,minmax(280px,1fr))">
      <article class="tl-card">
        <header><h2>{{ 'tl.pr.can' | t }}</h2></header>
        <ul class="scope-list yes">
          @for (t of can; track t) { <li><tl-icon name="check" [size]="16" /><span>{{ t | t }}</span></li> }
        </ul>
      </article>
      <article class="tl-card">
        <header><h2>{{ 'tl.pr.cannotTitle' | t }}</h2></header>
        <ul class="scope-list no">
          @for (t of cannot; track t) { <li><tl-icon name="x" [size]="16" /><span>{{ t | t }}</span></li> }
        </ul>
      </article>
    </section>`,
})
export class ProfilePage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly user = inject(AuthService).currentUser;
  protected readonly initials = computed(() => (this.user()?.fullName ?? 'CE').split(/\s+/).slice(0, 2).map((p) => p[0]).join('').toUpperCase());
  protected readonly can = [0, 1, 2, 3, 4].map((i) => `tl.pr.can${i}`);
  protected readonly cannot = [0, 1, 2, 3].map((i) => `tl.pr.cannot${i}`);
}
