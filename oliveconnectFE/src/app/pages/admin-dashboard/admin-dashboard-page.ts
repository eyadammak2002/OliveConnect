import { TranslatePipe, LocaleNumberPipe, LocaleDatePipe } from '../../i18n/i18n.pipes';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PublicOrchard } from '../../models/public-orchard.model';
import { Mill } from '../../models/mill.model';
import { RegistrationRequest, Role, User } from '../../models/user.model';
import { HeaderSearchService } from '../../services/header-search.service';
import { HarvestRequest } from '../../models/harvest-request.model';
import { OrchardMapItem } from '../../models/orchard-map.model';
import { Tour } from '../../models/tour.model';
import { HarvestRequestService } from '../../services/harvest-request.service';
import { MillService } from '../../services/mill.service';
import { OrchardMapService } from '../../services/orchard-map.service';
import { TourService } from '../../services/tour.service';
import { PublicService } from '../../services/public.service';
import { UserService } from '../../services/user.service';
import { enumLabel, locale, translate } from '../../i18n/i18n.service';

type Period = 'WEEK' | 'MONTH' | 'SEASON' | 'YEAR';
type StatusFilter = 'ALL' | 'ACTIVE' | 'PENDING';

interface Activity {
  id: string;
  title: string;
  detail: string;
  date: string;
  kind: 'harvest' | 'collection' | 'alert' | 'account';
}

interface ChartPoint {
  label: string;
  /** Quantité récoltée (tonnes) sur les tournées terminées. */
  tonnes: number;
  /** Rendement moyen (kg/arbre) ; null si aucun nombre d’arbres connu. */
  yieldKg: number | null;
}

@Component({
  selector: 'app-admin-dashboard-page',
  imports: [TranslatePipe, LocaleNumberPipe, LocaleDatePipe, RouterLink],
  templateUrl: './admin-dashboard-page.html',
  styleUrl: './admin-dashboard-page.css',
})
export class AdminDashboardPage implements OnInit {
  private readonly usersService = inject(UserService);
  private readonly publicService = inject(PublicService);
  private readonly millService = inject(MillService);
  private readonly headerSearch = inject(HeaderSearchService);
  private readonly tourService = inject(TourService);
  private readonly harvestService = inject(HarvestRequestService);
  private readonly orchardMapService = inject(OrchardMapService);

  readonly pageSize = 5;
  readonly period = signal<Period>('WEEK');
  readonly users = signal<User[]>([]);
  readonly requests = signal<RegistrationRequest[]>([]);
  readonly orchards = signal<PublicOrchard[]>([]);
  readonly mills = signal<Mill[]>([]);
  readonly usersLoading = signal(true);
  readonly requestsLoading = signal(true);
  readonly orchardsLoading = signal(true);
  readonly millsLoading = signal(true);
  readonly tours = signal<Tour[]>([]);
  readonly harvests = signal<HarvestRequest[]>([]);
  readonly mapOrchards = signal<OrchardMapItem[]>([]);
  readonly toursLoading = signal(true);
  readonly harvestsLoading = signal(true);
  readonly mapLoading = signal(true);
  readonly toursAvailable = signal(false);
  readonly error = signal('');
  readonly roleFilter = signal<'ALL' | Role>('ALL');
  readonly statusFilter = signal<StatusFilter>('ALL');
  private readonly requestedPage = signal(1);

  readonly roles: Role[] = ['FARMER', 'COLLECTION_MANAGER', 'TEAM_LEADER', 'LOGISTICS_MANAGER', 'MILL_MANAGER', 'ADMIN'];
  readonly periodOptions: { value: Period; label: string }[] = [
    { value: 'WEEK', label: 'stats.period.week' },
    { value: 'MONTH', label: 'stats.period.month' },
    { value: 'SEASON', label: 'stats.period.season' },
    { value: 'YEAR', label: 'stats.period.year' },
  ];
  private readonly roleSegments: { label: string; roles: string[]; color: string }[] = [
    { get label() { return translate('adminDash.seg.farmers'); }, roles: ['FARMER'], color: '#1f8a3b' },
    { get label() { return translate('adminDash.seg.managers'); }, roles: ['COLLECTION_MANAGER', 'MILL_MANAGER'], color: '#3b82f6' },
    { get label() { return translate('adminDash.seg.leaders'); }, roles: ['TEAM_LEADER'], color: '#f5a524' },
    { get label() { return translate('adminDash.seg.logistics'); }, roles: ['LOGISTICS_MANAGER'], color: '#9b51e0' },
    { get label() { return translate('adminDash.seg.others'); }, roles: ['ADMIN'], color: '#c9ced3' },
  ];

  readonly farmers = computed(() => this.users().filter((user) => user.role === 'FARMER'));
  readonly activeMills = computed(() => this.mills().filter((mill) => mill.active).length);
  readonly statusKnown = computed(() => this.users().some((user) => typeof user.enabled === 'boolean'));
  readonly farmerTrend = computed(() => this.trend(this.farmers().map((user) => user.createdAt)));
  readonly farmerSpark = computed(() => this.sparkline(this.farmers().map((user) => user.createdAt)));
  readonly orchardCount = computed(() => this.mapOrchards().length || this.orchards().length);
  readonly orchardSpark = computed(() => this.sparkline(this.harvests().map((harvest) => harvest.createdAt)));
  /** Collectes planifiées ou en cours (tournées non terminées). */
  readonly activeTours = computed(() => this.tours().filter((tour) => tour.status === 'PLANNED' || tour.status === 'IN_PROGRESS'));
  readonly tourTrend = computed(() => this.trend(this.tours().map((tour) => tour.createdAt)));
  readonly tourSpark = computed(() => this.sparkline(this.tours().map((tour) => tour.createdAt)));
  readonly millSpark = computed(() => this.sparkline(this.mills().map(() => '')));
  readonly accountSpark = computed(() => this.sparkline(this.users().map((user) => user.createdAt)));

  readonly activities = computed<Activity[]>(() => [
    ...this.harvests().map((harvest) => harvest.requestType === 'URGENT'
      ? {
        id: `alert-${harvest.id}`,
        title: translate('adminDash.act.urgent'),
        detail: translate('adminDash.act.on', { name: harvest.orchardName }),
        date: harvest.createdAt,
        kind: 'alert' as const,
      }
      : {
        id: `harvest-${harvest.id}`,
        title: translate('adminDash.act.request', { name: harvest.farmerName }),
        detail: `(${harvest.orchardName})`,
        date: harvest.createdAt,
        kind: 'harvest' as const,
      }),
    ...this.tours().map((tour) => ({
      id: `tour-${tour.id}`,
      title: translate('adminDash.act.tour', { date: this.shortDate(tour.scheduledDate) }),
      detail: tour.teamLeaderName ? translate('adminDash.act.team', { name: tour.teamLeaderName }) : '',
      date: tour.createdAt,
      kind: 'collection' as const,
    })),
    ...this.users().map((user) => ({
      id: `account-${user.id}`,
      title: translate('adminDash.act.account', { role: this.roleLabel(user.role) }),
      detail: '',
      date: user.createdAt,
      kind: 'account' as const,
    })),
  ].filter((item) => !!item.date)
    .sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime())
    .slice(0, 4));

  readonly roleDistribution = computed(() => {
    const total = this.users().length;
    let accumulated = 0;
    const segments = this.roleSegments.map((segment) => {
      const count = this.users().filter((user) => segment.roles.includes(user.role)).length;
      const from = accumulated;
      accumulated += total ? count / total * 100 : 0;
      return { ...segment, count, percent: total ? Math.round(count / total * 100) : 0, from, to: accumulated };
    });
    const background = total
      ? `conic-gradient(${segments.map((item) => `${item.color} ${item.from}% ${item.to}%`).join(', ')})`
      : 'conic-gradient(#edf1ec 0% 100%)';
    return { total, segments, background };
  });

  /* ----- Graphique ----- */
  readonly chartPoints = computed(() => this.makeChartPoints());
  readonly barMax = computed(() => this.niceMax(Math.max(...this.chartPoints().map((point) => point.tonnes), 0)));
  readonly lineMax = computed(() => this.niceMax(Math.max(...this.chartPoints().map((point) => point.yieldKg ?? 0), 0)));
  readonly ticks = [1, .667, .333, 0];
  readonly chartGeometry = computed(() => {
    const points = this.chartPoints();
    const width = 700;
    const slot = width / Math.max(points.length, 1);
    const barWidth = Math.min(46, slot * .5);
    const bars = points.map((point, index) => {
      const height = point.tonnes / this.barMax() * 170;
      return {
        label: point.label,
        value: point.tonnes,
        valueLabel: point.tonnes >= 10 ? point.tonnes.toFixed(0) : point.tonnes.toFixed(1).replace('.', ','),
        hasYield: point.yieldKg !== null,
        x: slot * index + (slot - barWidth) / 2,
        y: 190 - height,
        width: barWidth,
        height,
        cx: slot * index + slot / 2,
        cy: 190 - (point.yieldKg ?? 0) / this.lineMax() * 170,
      };
    });
    const line = bars.filter((bar) => bar.hasYield)
      .map((bar, index) => `${index ? 'L' : 'M'} ${bar.cx.toFixed(1)} ${bar.cy.toFixed(1)}`).join(' ');
    return { bars, line };
  });

  /* ----- Tableau utilisateurs ----- */
  readonly filteredUsers = computed(() => {
    const query = this.headerSearch.query().trim().toLocaleLowerCase(locale());
    const role = this.roleFilter();
    const status = this.statusFilter();
    return this.users().filter((user) =>
      (role === 'ALL' || user.role === role)
      && (status === 'ALL' || (status === 'ACTIVE' ? user.enabled === true : user.enabled === false))
      && (!query || [user.fullName, user.email, this.roleLabel(user.role)]
        .some((value) => value.toLocaleLowerCase(locale()).includes(query))));
  });
  readonly totalPages = computed(() => Math.max(1, Math.ceil(this.filteredUsers().length / this.pageSize)));
  readonly currentPage = computed(() => Math.min(this.requestedPage(), this.totalPages()));
  readonly pageUsers = computed(() => {
    const start = (this.currentPage() - 1) * this.pageSize;
    return this.filteredUsers().slice(start, start + this.pageSize);
  });
  readonly rangeStart = computed(() => this.filteredUsers().length ? (this.currentPage() - 1) * this.pageSize + 1 : 0);
  readonly rangeEnd = computed(() => Math.min(this.currentPage() * this.pageSize, this.filteredUsers().length));
  readonly pages = computed<(number | null)[]>(() => {
    const total = this.totalPages();
    const current = this.currentPage();
    if (total <= 5) return Array.from({ length: total }, (_, index) => index + 1);
    const start = Math.min(Math.max(1, current - 1), total - 3);
    const pages: (number | null)[] = [];
    if (start > 1) pages.push(1);
    if (start > 2) pages.push(null);
    pages.push(start, start + 1, start + 2);
    if (start + 2 < total - 1) pages.push(null);
    pages.push(total);
    return pages;
  });

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.error.set('');
    this.usersLoading.set(true);
    this.usersService.findAll().subscribe({
      next: (users) => { this.users.set(users); this.usersLoading.set(false); },
      error: (error) => { this.usersLoading.set(false); this.reportError(error); },
    });
    this.requestsLoading.set(true);
    this.usersService.findPendingRegistrationRequests().subscribe({
      next: (requests) => { this.requests.set(requests); this.requestsLoading.set(false); },
      error: (error) => { this.requestsLoading.set(false); this.reportError(error); },
    });
    this.orchardsLoading.set(true);
    this.publicService.findOrchards().subscribe({
      next: (orchards) => { this.orchards.set(orchards); this.orchardsLoading.set(false); },
      error: (error) => { this.orchardsLoading.set(false); this.reportError(error); },
    });
    this.millsLoading.set(true);
    this.millService.findAll().subscribe({
      next: (mills) => { this.mills.set(mills); this.millsLoading.set(false); },
      error: (error) => { this.millsLoading.set(false); this.reportError(error); },
    });
    this.toursLoading.set(true);
    this.tourService.findAll().subscribe({
      next: (tours) => { this.tours.set(tours); this.toursAvailable.set(true); this.toursLoading.set(false); },
      error: (error) => { this.toursAvailable.set(false); this.toursLoading.set(false); this.reportError(error); },
    });
    this.harvestsLoading.set(true);
    this.harvestService.findQueue().subscribe({
      next: (harvests) => { this.harvests.set(harvests); this.harvestsLoading.set(false); },
      error: (error) => { this.harvestsLoading.set(false); this.reportError(error); },
    });
    this.mapLoading.set(true);
    this.orchardMapService.findAll().subscribe({
      next: (orchards) => { this.mapOrchards.set(orchards); this.mapLoading.set(false); },
      error: (error) => { this.mapLoading.set(false); this.reportError(error); },
    });
  }

  setPeriod(value: Period): void {
    this.period.set(value);
  }

  setRoleFilter(value: string): void {
    this.roleFilter.set(value as 'ALL' | Role);
    this.requestedPage.set(1);
  }

  setStatusFilter(value: string): void {
    this.statusFilter.set(value as StatusFilter);
    this.requestedPage.set(1);
  }

  setSearch(value: string): void {
    this.headerSearch.query.set(value);
    this.requestedPage.set(1);
  }

  searchQuery(): string {
    return this.headerSearch.query();
  }

  goToPage(page: number): void {
    this.requestedPage.set(Math.min(Math.max(1, page), this.totalPages()));
  }

  relativeTime(date: string): string {
    const minutes = Math.max(0, Math.round((Date.now() - new Date(date).getTime()) / 60000));
    if (minutes < 1) return translate('common.justNow');
    if (minutes < 60) return translate('common.minutesAgo', { count: minutes });
    const hours = Math.round(minutes / 60);
    if (hours < 24) return translate('common.hoursAgo', { count: hours });
    const days = Math.round(hours / 24);
    if (days < 30) return translate('common.daysAgo', { count: days });
    return new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(date));
  }

  axisLabel(value: number): string {
    return Number.isInteger(value) || value >= 10 ? Math.round(value).toString() : value.toLocaleString(locale(), { maximumFractionDigits: 1 });
  }

  roleLabel(role: string): string {
    return enumLabel('role', role, role);
  }

  private shortDate(date: string | null): string {
    return date ? new Intl.DateTimeFormat(locale(), { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(date)) : '—';
  }

  private niceMax(value: number): number {
    if (value <= 0) return 3;
    if (value <= 3) return Math.ceil(value * 1.2 * 10) / 10 || 3;
    const step = Math.pow(10, Math.floor(Math.log10(value)));
    return Math.ceil(value / step * 1.1) * step;
  }

  private trend(dates: string[]): number | null {
    const limit = Date.now() - 30 * 86400000;
    const before = dates.filter((date) => new Date(date).getTime() < limit).length;
    const recent = dates.length - before;
    if (!before) return recent ? 100 : null;
    return Math.round(recent / before * 100);
  }

  /** Courbe cumulée sur 8 semaines ; sans date, une courbe plate. */
  private sparkline(dates: string[]): { line: string; area: string } {
    const now = Date.now();
    const values = Array.from({ length: 8 }, (_, index) => {
      const limit = now - (7 - index) * 7 * 86400000;
      return dates.filter((date) => !date || new Date(date).getTime() <= limit).length;
    });
    const min = Math.min(...values);
    const max = Math.max(...values);
    const points = values.map((value, index) => {
      const y = max === min ? 30 : 40 - (value - min) / (max - min) * 32;
      return `${(index * 120 / 7).toFixed(1)} ${y.toFixed(1)}`;
    });
    const line = `M ${points.join(' L ')}`;
    return { line, area: `${line} L 120 48 L 0 48 Z` };
  }

  private makeChartPoints(): ChartPoint[] {
    const now = new Date();
    const startOfDay = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const period = this.period();
    let buckets: { label: string; start: Date; end: Date }[];
    if (period === 'WEEK') {
      const monday = new Date(startOfDay);
      monday.setDate(monday.getDate() - ((monday.getDay() + 6) % 7));
      const labels = Array.from({ length: 7 }, (_, i) => {
        const day = new Date(2024, 0, 1 + i);   // lundi 1er janvier 2024
        const label = new Intl.DateTimeFormat(locale(), { weekday: 'short' }).format(day).replace('.', '');
        return label.charAt(0).toUpperCase() + label.slice(1);
      });
      buckets = labels.map((label, index) => {
        const start = new Date(monday);
        start.setDate(start.getDate() + index);
        const end = new Date(start);
        end.setDate(end.getDate() + 1);
        return { label, start, end };
      });
    } else if (period === 'MONTH') {
      const startMonth = new Date(now.getFullYear(), now.getMonth(), 1);
      const endMonth = new Date(now.getFullYear(), now.getMonth() + 1, 1);
      buckets = Array.from({ length: Math.ceil((endMonth.getTime() - startMonth.getTime()) / 604800000) }, (_, index) => {
        const start = new Date(startMonth);
        start.setDate(index * 7 + 1);
        const end = new Date(start);
        end.setDate(end.getDate() + 7);
        return { label: translate('adminDash.weekShort', { n: index + 1 }), start, end: end < endMonth ? end : endMonth };
      });
    } else if (period === 'SEASON') {
      const year = now.getMonth() >= 8 ? now.getFullYear() : now.getFullYear() - 1;
      buckets = Array.from({ length: 6 }, (_, index) => {
        const start = new Date(year, 8 + index, 1);
        return { label: this.monthLabel(start), start, end: new Date(year, 9 + index, 1) };
      });
    } else {
      buckets = Array.from({ length: 12 }, (_, index) => {
        const start = new Date(now.getFullYear(), index, 1);
        return { label: this.monthLabel(start), start, end: new Date(now.getFullYear(), index + 1, 1) };
      });
    }
    // Nombre d’arbres par verger (vergers publics, rapprochés par nom).
    const treesByOrchard = new Map(this.orchards().map((orchard) => [orchard.name.trim().toLowerCase(), orchard.oliveTreeCount || 0]));
    const completed = this.tours()
      .filter((tour) => tour.status === 'COMPLETED' && (tour.harvestedKg ?? 0) > 0)
      .map((tour) => {
        const names = new Set((tour.harvestRequests ?? []).map((request) => request.orchardName?.trim().toLowerCase())
          .filter((name): name is string => name !== undefined)
          .concat((tour.stops ?? []).map((stop) => stop.orchardName?.trim().toLowerCase())
            .filter((name): name is string => name !== undefined)));
        const trees = [...names].reduce((sum, name) => sum + (name ? treesByOrchard.get(name) ?? 0 : 0), 0);
        return { date: new Date(tour.scheduledDate), kg: tour.harvestedKg ?? 0, trees };
      });
    return buckets.map((bucket) => {
      const inBucket = completed.filter((tour) => tour.date >= bucket.start && tour.date < bucket.end);
      const kg = inBucket.reduce((sum, tour) => sum + tour.kg, 0);
      const withTrees = inBucket.filter((tour) => tour.trees > 0);
      const trees = withTrees.reduce((sum, tour) => sum + tour.trees, 0);
      const kgWithTrees = withTrees.reduce((sum, tour) => sum + tour.kg, 0);
      return {
        label: bucket.label,
        tonnes: Math.round(kg / 100) / 10,
        yieldKg: trees ? Math.round(kgWithTrees / trees * 10) / 10 : null,
      };
    });
  }

  private monthLabel(date: Date): string {
    const label = new Intl.DateTimeFormat(locale(), { month: 'short' }).format(date).replace('.', '');
    return label.charAt(0).toUpperCase() + label.slice(1);
  }

  private reportError(error: { status?: number }): void {
    this.error.set(error.status === 0
      ? 'common.errors.unreachable'
      : 'adminDash.errPartial');
  }
}
