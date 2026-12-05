import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { LocaleDatePipe, LocaleNumberPipe, TranslateEnumPipe, TranslatePipe } from '../../../i18n/i18n.pipes';
import { RouterLink } from '@angular/router';
import { TeamLeaderStore } from '../team-leader.store';
import { TourCard } from '../shared/tour-card';
import { TlEmpty, TlIcon } from '../shared/ui';

/** Vue d'ensemble volontairement sobre : 4 chiffres clés, la tournée du jour, les dernières alertes. */
@Component({
  selector: 'app-tl-overview',
  imports: [LocaleDatePipe, LocaleNumberPipe, TranslatePipe, TranslateEnumPipe, RouterLink, TourCard, TlIcon, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>{{ 'tl.nav.overview' | t }}</h1><p>{{ 'tl.ov.sub' | t }}</p></div>
    </div>

    @if (store.loading()) {
      <div class="tl-grid tl-stats">@for (i of [1,2,3,4]; track i) { <div class="skeleton" style="height:112px"></div> }</div>
      <div class="skeleton" style="height:340px"></div>
    } @else {
      <section class="tl-grid tl-stats" [attr.aria-label]="'tl.ov.kpis' | t">
        <article class="tl-card tl-stat">
          <div class="top"><span>{{ 'tl.tours' | t }}</span><span class="ico"><tl-icon name="route" /></span></div>
          <div class="value">{{ s().assigned }}</div>
          <span class="tl-trend">{{ 'tl.ov.activePending' | t: { active: s().active, pending: s().pending } }}</span>
        </article>
        <article class="tl-card tl-stat">
          <div class="top"><span>{{ 'tl.harvestedOrchards' | t }}</span><span class="ico green"><tl-icon name="circle-check" /></span></div>
          <div class="value">{{ s().harvestedOrchards }}<small> / {{ s().totalOrchards }}</small></div>
          <span class="tl-trend">{{ 'tl.ov.donePct' | t: { pct: s().totalOrchards ? (s().harvestedOrchards / s().totalOrchards * 100 | lnumber: '1.0-0') : 0 } }}</span>
        </article>
        <article class="tl-card tl-stat">
          <div class="top"><span>{{ 'tl.harvestedQty' | t }}</span><span class="ico orange"><tl-icon name="scale" /></span></div>
          <div class="value">{{ s().totalKg | lnumber: '1.0-0' }}<small> kg</small></div>
          <span class="tl-trend">{{ 'tl.ov.ofEstimated' | t: { kg: (s().estimatedKg | lnumber: '1.0-0') } }}</span>
        </article>
        <article class="tl-card tl-stat">
          <div class="top"><span>{{ 'tl.todayTour' | t }}</span><span class="ico blue"><tl-icon name="gauge" /></span></div>
          <div class="value">{{ s().dailyProgress }}<small> %</small></div>
          <span class="tl-trend">{{ 'tl.ov.todayOf' | t: { kg: (s().todayKg | lnumber: '1.0-0'), target: (s().dailyTargetKg | lnumber: '1.0-0') } }}</span>
        </article>
      </section>

      <section class="tl-stack">
        <h2 class="section-title">{{ 'tl.myTodayTour' | t }}</h2>
        @if (store.todayTour(); as t) {
          <tl-tour-card [tour]="t" />
        } @else {
          <div class="tl-card"><tl-empty icon="route" [title]="'tl.noTour' | t">{{ 'tl.noTourText' | t }}</tl-empty></div>
        }
      </section>

      <article class="tl-card">
        <header><h2>{{ 'tl.recentIncidents' | t }}</h2><a class="btn sm ghost" routerLink="../alerts">{{ 'tl.seeAll' | t }}</a></header>
        <div class="list">
          @for (a of recentAlerts(); track a.id) {
            <div class="row-item">
              <span class="tl-avatar sm warn"><tl-icon name="alert" [size]="16" /></span>
              <span class="grow"><strong>{{ a.type | tenum: 'tlAlertType' }}</strong><small>{{ a.message }}</small></span>
              <time class="muted">{{ a.at | ldate: 'dd/MM HH:mm' }}</time>
            </div>
          } @empty { <tl-empty icon="circle-check" [title]="'tl.nothing' | t">{{ 'tl.noIncidentSent' | t }}</tl-empty> }
        </div>
      </article>
    }`,
})
export class OverviewPage {
  protected readonly store = inject(TeamLeaderStore);
  protected readonly s = this.store.stats;
  protected readonly recentAlerts = computed(() =>
    [...this.store.alerts()].sort((a, b) => b.at.localeCompare(a.at)).slice(0, 3));
}
