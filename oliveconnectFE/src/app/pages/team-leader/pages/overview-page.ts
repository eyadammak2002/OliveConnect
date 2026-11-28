import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TeamLeaderStore } from '../team-leader.store';
import { TourCard } from '../shared/tour-card';
import { TlEmpty, TlIcon } from '../shared/ui';

/** Vue d'ensemble volontairement sobre : 4 chiffres clés, la tournée du jour, les dernières alertes. */
@Component({
  selector: 'app-tl-overview',
  imports: [DatePipe, DecimalPipe, RouterLink, TourCard, TlIcon, TlEmpty],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-title">
      <div><h1>Vue d’ensemble</h1><p>Votre journée sur le terrain en un coup d’œil.</p></div>
    </div>

    @if (store.loading()) {
      <div class="tl-grid tl-stats">@for (i of [1,2,3,4]; track i) { <div class="skeleton" style="height:112px"></div> }</div>
      <div class="skeleton" style="height:340px"></div>
    } @else {
      <section class="tl-grid tl-stats" aria-label="Indicateurs">
        <article class="tl-card tl-stat">
          <div class="top"><span>Tournées</span><span class="ico"><tl-icon name="route" /></span></div>
          <div class="value">{{ s().assigned }}</div>
          <span class="tl-trend">{{ s().active }} en cours · {{ s().pending }} en attente</span>
        </article>
        <article class="tl-card tl-stat">
          <div class="top"><span>Vergers récoltés</span><span class="ico green"><tl-icon name="circle-check" /></span></div>
          <div class="value">{{ s().harvestedOrchards }}<small> / {{ s().totalOrchards }}</small></div>
          <span class="tl-trend">{{ s().totalOrchards ? (s().harvestedOrchards / s().totalOrchards * 100 | number: '1.0-0') : 0 }} % terminés</span>
        </article>
        <article class="tl-card tl-stat">
          <div class="top"><span>Quantité récoltée</span><span class="ico orange"><tl-icon name="scale" /></span></div>
          <div class="value">{{ s().totalKg | number: '1.0-0' : 'fr' }}<small> kg</small></div>
          <span class="tl-trend">{{ s().todayKg | number: '1.0-0' : 'fr' }} kg aujourd’hui</span>
        </article>
        <article class="tl-card tl-stat">
          <div class="top"><span>Objectif du jour</span><span class="ico blue"><tl-icon name="gauge" /></span></div>
          <div class="value">{{ s().dailyProgress }}<small> %</small></div>
          <span class="tl-trend">sur {{ s().dailyTargetKg | number: '1.0-0' : 'fr' }} kg</span>
        </article>
      </section>

      <section style="display:flex;flex-direction:column;gap:14px">
        <h2 style="font-size:16px">Ma tournée du jour</h2>
        @if (store.todayTour(); as t) {
          <tl-tour-card [tour]="t" />
        } @else {
          <div class="tl-card"><tl-empty icon="route" title="Aucune tournée affectée">Le responsable de collecte ne vous a pas encore affecté de tournée.</tl-empty></div>
        }
      </section>

      <article class="tl-card">
        <header><h2>Alertes récentes</h2><a class="btn sm ghost" routerLink="../alerts">Tout voir</a></header>
        <div class="list">
          @for (a of recentAlerts(); track a.id) {
            <button type="button" class="row-item" style="border:0;background:transparent;text-align:left;cursor:pointer;width:100%;border-bottom:1px solid #eef1ec" (click)="store.alertDetailId.set(a.id)">
              <span class="tl-avatar sm" style="background:#fff1d6;color:#b45309"><tl-icon name="alert" [size]="16" /></span>
              <span class="grow"><strong>{{ a.type }}</strong><small>{{ store.orchardById(a.orchardId)?.name }} · {{ a.at | date: 'dd/MM HH:mm' }}</small></span>
              <span [class]="'tl-pill prio ' + a.priority">{{ a.priority }}</span>
            </button>
          } @empty { <tl-empty icon="circle-check" title="Rien à signaler">Aucune alerte récente.</tl-empty> }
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
