import { ChangeDetectionStrategy, Component, ViewEncapsulation, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { TeamLeaderStore } from './team-leader.store';
import { AlertDialog, HarvestDialog, TourDetailDialog } from './shared/dialogs';
import { TlIcon } from './shared/ui';
import { NotificationItem } from '../../models/notification.model';
import { NotificationsService } from '../../services/notifications.service';
import { translate } from '../../i18n/i18n.service';
import { LocaleDatePipe, TranslatePipe } from '../../i18n/i18n.pipes';
import { LanguageSwitcher } from '../../i18n/language-switcher';

/** Coque de l'espace Chef d'équipe : sidebar, header, notifications, toasts et fenêtres modales. */
@Component({
  selector: 'app-team-leader-layout',
  imports: [
    RouterOutlet, RouterLink, RouterLinkActive, LocaleDatePipe, TranslatePipe, LanguageSwitcher, TlIcon,
    HarvestDialog, AlertDialog, TourDetailDialog,
  ],
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './team-leader.css',
  template: `
    <div class="tl-app">
      @if (menuOpen()) { <div class="tl-backdrop" (click)="menuOpen.set(false)"></div> }

      <aside class="tl-side" [class.open]="menuOpen()" [attr.aria-label]="'nav.mainNav' | t">
        <a class="tl-brand" routerLink="/team-leader/overview">
          <svg class="tl-brand-mark" viewBox="0 0 48 48" fill="none" aria-hidden="true">
            <circle cx="24" cy="24" r="23" stroke="currentColor" stroke-width="1.6"/>
            <path d="M14 33c8-1 15-8 20-19" stroke="#fff" stroke-width="1.8" stroke-linecap="round"/>
            <ellipse cx="19" cy="27" rx="5" ry="2.4" transform="rotate(-35 19 27)" fill="currentColor"/>
            <ellipse cx="25" cy="21" rx="5" ry="2.4" transform="rotate(-45 25 21)" fill="currentColor"/>
            <ellipse cx="31" cy="16" rx="4.4" ry="2.1" transform="rotate(-55 31 16)" fill="currentColor"/>
          </svg>
          <span class="tl-brand-copy">OliveConnect<small>{{ 'tl.space' | t }}</small></span>
        </a>
        <nav class="tl-nav">
          @for (item of nav; track item.path) {
            <a [routerLink]="item.path" routerLinkActive="active" (click)="menuOpen.set(false)">
              <tl-icon [name]="item.icon" />
              <span>{{ item.label }}</span>
            </a>
          }
          <a routerLink="profile" routerLinkActive="active" (click)="menuOpen.set(false)"><tl-icon name="user" /><span>{{ 'tl.profile' | t }}</span></a>
        </nav>
        <div class="tl-quote">
          <tl-icon name="leaf" [size]="22" />
          <p>{{ 'tl.quote1' | t }}<br>{{ 'tl.quote2' | t }}</p>
        </div>
      </aside>

      <div class="tl-main">
        <header class="tl-header">
          <button class="tl-burger" type="button" [attr.aria-label]="'common.openMenu' | t" (click)="menuOpen.set(true)"><tl-icon name="menu" /></button>
          <a class="tl-user" routerLink="profile" [attr.aria-label]="'tl.profile' | t">
            <span class="tl-avatar">{{ initials() }}</span>
            <span class="tl-user-copy"><strong>{{ store.leaderName() }}</strong><span>{{ 'tl.role' | t }}</span></span>
          </a>
          <div class="tl-header-actions">
            <app-language-switcher [compact]="true" />
            <div class="tl-notif-center">
              <button class="tl-icon-btn" type="button" (click)="toggleNotifs()" [attr.aria-expanded]="notifsOpen()"
                      [attr.aria-label]="'tl.notifAria' | t: { count: store.unreadCount() }" title="Notifications">
                <tl-icon name="bell" [size]="21" />
                @if (store.unreadCount() > 0) { <span class="tl-badge">{{ store.unreadCount() > 99 ? '99+' : store.unreadCount() }}</span> }
              </button>
              @if (notifsOpen()) {
                <section class="tl-popover" aria-label="Notifications">
                  <header><strong>Notifications</strong>
                    <button type="button" (click)="store.markAllNotificationsRead()" [disabled]="store.unreadCount() === 0">{{ 'tl.markAll' | t }}</button>
                  </header>
                  <div class="tl-notif-list">
                    @for (n of store.notifications().slice(0, 20); track n.id) {
                      @if (notifLink(n); as link) {
                        <a class="tl-notif linked" [class.unread]="!n.isRead || freshIds().has(n.id)" [attr.href]="link"
                           (click)="openNotif($event, n)"
                           [attr.aria-label]="n.title + ' — ' + ('notif.openLinked' | t)">
                          <span class="ic"><tl-icon [name]="n.type.startsWith('FIELD_INCIDENT') ? 'alert' : 'route'" [size]="16" /></span>
                          <span><b>{{ n.title }}</b><p>{{ n.message }}</p><time>{{ n.createdAt | ldate: 'dd/MM HH:mm' }}</time></span>
                        </a>
                      } @else {
                        <div class="tl-notif" [class.unread]="!n.isRead || freshIds().has(n.id)">
                          <span class="ic"><tl-icon [name]="n.type.startsWith('FIELD_INCIDENT') ? 'alert' : 'route'" [size]="16" /></span>
                          <span><b>{{ n.title }}</b><p>{{ n.message }}</p><time>{{ n.createdAt | ldate: 'dd/MM HH:mm' }}</time></span>
                        </div>
                      }
                    } @empty {
                      <p class="tl-notif-empty">{{ 'tl.noNotif' | t }}</p>
                    }
                  </div>
                </section>
              }
            </div>
            <button class="tl-icon-btn" type="button" (click)="logout()" [attr.aria-label]="'tl.logout' | t" [title]="'tl.logout' | t"><tl-icon name="logout" [size]="21" /></button>
          </div>
        </header>

        @if (store.loadError(); as err) {
          <div class="tl-banner" role="alert">{{ err | t }} <button type="button" (click)="store.load()">{{ 'common.retry' | t }}</button></div>
        }

        <main class="tl-page"><router-outlet /></main>
      </div>

      @if (store.harvestModal()) { <tl-harvest-dialog /> }
      @if (store.alertModal()) { <tl-alert-dialog /> }
      @if (store.tourDetailId()) { <tl-tour-detail-dialog /> }

      @if (store.confirmRequest(); as c) {
        <div class="confirm-overlay" (click)="store.answerConfirm(false)">
          <div class="confirm-box" role="alertdialog" aria-modal="true" (click)="$event.stopPropagation()">
            <h2>{{ c.title }}</h2>
            <p>{{ c.message }}</p>
            <div class="modal-actions">
              <button class="btn" type="button" (click)="store.answerConfirm(false)">{{ 'common.cancel' | t }}</button>
              <button class="btn" [class.danger]="c.tone === 'danger'" [class.primary]="c.tone === 'primary'" type="button" (click)="store.answerConfirm(true)">{{ c.confirmLabel }}</button>
            </div>
          </div>
        </div>
      }

      <div class="tl-toasts" aria-live="polite">
        @for (t of store.toasts(); track t.id) {
          <div class="tl-toast" [class]="'tl-toast ' + t.tone" role="status">
            <p>{{ t.text }}</p>
            <button type="button" [attr.aria-label]="'common.close' | t" (click)="store.dismissToast(t.id)"><tl-icon name="x" [size]="16" /></button>
          </div>
        }
      </div>
    </div>`,
})
export class TeamLeaderLayout {
  protected readonly store = inject(TeamLeaderStore);
  private readonly notificationsApi = inject(NotificationsService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly menuOpen = signal(false);
  protected readonly notifsOpen = signal(false);
  /** Notifications non lues au moment de l'ouverture du panneau (restent surlignées jusqu'à sa fermeture). */
  protected readonly freshIds = signal<ReadonlySet<string>>(new Set());
  protected readonly nav = [
    { path: 'overview', get label() { return translate('tl.nav.overview'); }, icon: 'dashboard' },
    { path: 'tours', get label() { return translate('tl.nav.tours'); }, icon: 'route' },
    { path: 'orchards', get label() { return translate('tl.nav.orchards'); }, icon: 'trees' },
    { path: 'harvests', get label() { return translate('tl.nav.harvests'); }, icon: 'scale' },
    { path: 'team', get label() { return translate('tl.nav.team'); }, icon: 'users' },
    { path: 'alerts', get label() { return translate('tl.nav.alerts'); }, icon: 'alert' },
    { path: 'history', get label() { return translate('tl.nav.history'); }, icon: 'history' },
    { path: 'statistics', get label() { return translate('tl.nav.statistics'); }, icon: 'trend-up' },
  ];
  protected readonly initials = computed(() =>
    this.store.leaderName().trim().split(/\s+/).slice(0, 2).map((p) => p[0]).join('').toUpperCase() || 'CE');

  constructor() {
    this.store.init();
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => {
      this.menuOpen.set(false);
      this.notifsOpen.set(false);
      this.freshIds.set(new Set());
    });
  }

  /**
   * Ouvrir la cloche vaut lecture : les notifications sont marquées lues côté serveur et le badge
   * retombe à zéro. Les nouvelles restent surlignées tant que le panneau est ouvert.
   */
  /** Page de l'espace chef d'équipe liée à une notification (fournie par le serveur et vérifiée), ou null. */
  protected notifLink(n: NotificationItem): string | null {
    return this.notificationsApi.linkFor(n);
  }

  protected openNotif(event: Event, n: NotificationItem): void {
    event.preventDefault();
    this.notifsOpen.set(false);
    this.notificationsApi.open(n);
  }

  protected toggleNotifs(): void {
    const opening = !this.notifsOpen();
    this.notifsOpen.set(opening);
    if (!opening) {
      this.freshIds.set(new Set());
      return;
    }
    this.freshIds.set(new Set(this.store.notifications().filter((n) => !n.isRead).map((n) => n.id)));
    if (this.store.unreadCount() > 0) this.store.markAllNotificationsRead();
  }

  protected logout(): void {
    this.auth.logout();
    void this.router.navigateByUrl('/login');
  }
}
