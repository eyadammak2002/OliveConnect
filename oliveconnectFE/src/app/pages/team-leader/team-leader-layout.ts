import { ChangeDetectionStrategy, Component, ViewEncapsulation, computed, inject, signal } from '@angular/core';
import { DatePipe, registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { FormsModule } from '@angular/forms';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { TeamLeaderStore } from './team-leader.store';
import { AbsenceDialog, AlertDetailDialog, AlertDialog, HarvestDialog, TourDetailDialog } from './shared/dialogs';
import { TlIcon } from './shared/ui';

registerLocaleData(localeFr, 'fr');

const NOTIF_ICON: Record<string, string> = {
  'tour-assigned': 'route', 'tour-changed': 'route', 'tour-cancelled': 'route', alert: 'alert', priority: 'flag', receipt: 'circle-check',
};

/** Coque de l'espace Chef d'équipe : sidebar, header, notifications, toasts et fenêtres modales. */
@Component({
  selector: 'app-team-leader-layout',
  imports: [
    RouterOutlet, RouterLink, RouterLinkActive, FormsModule, DatePipe, TlIcon,
    HarvestDialog, AlertDialog, AbsenceDialog, TourDetailDialog, AlertDetailDialog,
  ],
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './team-leader.css',
  template: `
    <div class="tl-app">
      @if (menuOpen()) { <div class="tl-backdrop" (click)="menuOpen.set(false)"></div> }

      <aside class="tl-side" [class.open]="menuOpen()" aria-label="Navigation principale">
        <a class="tl-brand" routerLink="/team-leader/overview">
          <span class="tl-brand-mark"><tl-icon name="leaf" [size]="20" /></span>
          <span>OliveConnect<small>Espace chef d’équipe</small></span>
        </a>
        <nav class="tl-nav">
          @for (item of nav; track item.path) {
            <a [routerLink]="item.path" routerLinkActive="active" (click)="menuOpen.set(false)">
              <tl-icon [name]="item.icon" />
              <span>{{ item.label }}</span>
              @if (item.path === 'alerts' && openAlerts() > 0) { <span class="tl-count">{{ openAlerts() }}</span> }
            </a>
          }
          <div class="tl-nav-sep"></div>
          <a routerLink="profile" routerLinkActive="active" (click)="menuOpen.set(false)"><tl-icon name="user" /><span>Mon profil</span></a>
          <button class="tl-link" type="button" (click)="logout()"><tl-icon name="logout" /><span>Déconnexion</span></button>
        </nav>
      </aside>

      <div class="tl-main">
        <header class="tl-header">
          <button class="tl-burger" type="button" aria-label="Ouvrir le menu" (click)="menuOpen.set(true)"><tl-icon name="menu" /></button>
          <div class="tl-hello">
            <strong>Bonjour, {{ store.leaderName() }}</strong>
            <span>{{ today | date: 'EEEE d MMMM y' : '' : 'fr' }}</span>
          </div>
          <form class="tl-search" role="search" (submit)="$event.preventDefault(); goSearch()">
            <tl-icon name="search" [size]="17" />
            <input type="search" name="q" placeholder="Rechercher un verger, un agriculteur…" aria-label="Rechercher"
                   [ngModel]="store.search()" (ngModelChange)="store.search.set($event)">
          </form>
          <div style="position:relative">
            <button class="tl-icon-btn" type="button" (click)="toggleNotifs()" [attr.aria-expanded]="notifsOpen()"
                    [attr.aria-label]="'Notifications, ' + store.unreadCount() + ' non lues'">
              <tl-icon name="bell" />
              @if (store.unreadCount() > 0) { <span class="tl-badge">{{ store.unreadCount() }}</span> }
            </button>
            @if (notifsOpen()) {
              <section class="tl-popover" aria-label="Notifications">
                <header><strong>Notifications</strong>
                  <button type="button" (click)="store.markAllNotificationsRead()" [disabled]="store.unreadCount() === 0">Tout marquer comme lu</button>
                </header>
                <div class="tl-notif-list">
                  @for (n of store.notifications(); track n.id) {
                    <button type="button" class="tl-notif" [class.unread]="!n.read" (click)="store.markNotificationRead(n.id)">
                      <span class="ic"><tl-icon [name]="notifIcon[n.kind]" [size]="17" /></span>
                      <span><b>{{ n.title }}</b><p>{{ n.message }}</p><time>{{ n.at | date: 'dd/MM HH:mm' }}</time></span>
                    </button>
                  } @empty {
                    <p style="padding:24px;text-align:center;color:var(--tl-soft)">Aucune notification.</p>
                  }
                </div>
              </section>
            }
          </div>
          <a class="tl-user" routerLink="profile" aria-label="Mon profil">
            <span class="tl-user-copy"><strong>{{ store.leaderName() }}</strong><span>Chef d’équipe</span></span>
            <span class="tl-avatar">{{ initials() }}</span>
          </a>
        </header>

        @if (store.loadError(); as err) { <div class="tl-banner" role="alert">{{ err }}</div> }

        <main class="tl-page"><router-outlet /></main>
      </div>

      @if (store.harvestModal()) { <tl-harvest-dialog /> }
      @if (store.alertModal()) { <tl-alert-dialog /> }
      @if (store.absenceModalId()) { <tl-absence-dialog /> }
      @if (store.tourDetailId()) { <tl-tour-detail-dialog /> }
      @if (store.alertDetailId()) { <tl-alert-detail-dialog /> }

      @if (store.confirmRequest(); as c) {
        <div class="confirm-overlay" (click)="store.answerConfirm(false)">
          <div class="confirm-box" role="alertdialog" aria-modal="true" (click)="$event.stopPropagation()">
            <h2>{{ c.title }}</h2>
            <p>{{ c.message }}</p>
            <div class="modal-actions">
              <button class="btn" type="button" (click)="store.answerConfirm(false)">Annuler</button>
              <button class="btn" [class.danger]="c.tone === 'danger'" [class.primary]="c.tone === 'primary'" type="button" (click)="store.answerConfirm(true)">{{ c.confirmLabel }}</button>
            </div>
          </div>
        </div>
      }

      <div class="tl-toasts" aria-live="polite">
        @for (t of store.toasts(); track t.id) {
          <div class="tl-toast" [class]="'tl-toast ' + t.tone" role="status">
            <p>{{ t.text }}</p>
            <button type="button" aria-label="Fermer" (click)="store.dismissToast(t.id)"><tl-icon name="x" [size]="16" /></button>
          </div>
        }
      </div>
    </div>`,
})
export class TeamLeaderLayout {
  protected readonly store = inject(TeamLeaderStore);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly today = new Date();
  protected readonly menuOpen = signal(false);
  protected readonly notifsOpen = signal(false);
  protected readonly notifIcon = NOTIF_ICON;
  protected readonly nav = [
    { path: 'overview', label: 'Vue d’ensemble', icon: 'dashboard' },
    { path: 'tours', label: 'Mes tournées', icon: 'route' },
    { path: 'orchards', label: 'Mes vergers', icon: 'trees' },
    { path: 'harvests', label: 'Suivi des récoltes', icon: 'scale' },
    { path: 'team', label: 'Équipe de récolte', icon: 'users' },
    { path: 'alerts', label: 'Alertes terrain', icon: 'alert' },
    { path: 'history', label: 'Historique des opérations', icon: 'history' },
  ];
  protected readonly openAlerts = computed(() => this.store.alerts().filter((a) => a.state !== 'Résolue').length);
  protected readonly initials = computed(() =>
    this.store.leaderName().trim().split(/\s+/).slice(0, 2).map((p) => p[0]).join('').toUpperCase() || 'CE');

  constructor() {
    this.store.init();
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => {
      this.menuOpen.set(false);
      this.notifsOpen.set(false);
    });
  }

  protected toggleNotifs(): void {
    this.notifsOpen.update((v) => !v);
  }

  protected goSearch(): void {
    void this.router.navigate(['/team-leader/harvests']);
  }

  protected logout(): void {
    this.auth.logout();
    void this.router.navigateByUrl('/login');
  }
}
