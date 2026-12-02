import { LocaleNumberPipe } from '../../i18n/i18n.pipes';
import { Component, DestroyRef, HostListener, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription } from 'rxjs';
import {
  ActivityEvent, ActivityLog, ActivityLogQuery, ActivityPeriodKey, ActivityPoint,
} from '../../models/activity-log.model';
import { ActivityLogService } from '../../services/activity-log.service';
import { hasKey, lang, locale, translate } from '../../i18n/i18n.service';
import { TranslatePipe } from '../../i18n/i18n.pipes';
import { DonutSlice, StatsDonut } from '../statistics/charts/donut-chart';
import { downloadCsv } from '../statistics/charts/orchard-ranking';
import { SERIES_COLORS, OTHERS_COLOR, bucketLabel, fmtDay, fmtInt, fmtSigned, linePath, niceMax } from '../statistics/stats-format';

const PAGE_SIZE = 10;
const EXPANDED_SIZE = 50;
const EXPORT_SIZE = 5000;
const W = 760;
const H = 220;
const TOP = 14;

const CATEGORY_COLORS: Record<string, string> = {
  HARVESTS: '#2f7d3c', REQUESTS: '#9cc46b', COLLECTES: '#6e963f', RECEPTIONS: '#e5a23a', PRESSOIRS: '#c2701c',
  ORCHARDS: '#3f8f6b', INCIDENTS: '#b5432f', RESOURCES: '#2f74c0', ACCOUNTS: '#8a5cc7', AUTH: '#5b7ba6', OTHER: OTHERS_COLOR,
};

@Component({
  selector: 'app-activity-log-page',
  imports: [LocaleNumberPipe, StatsDonut, TranslatePipe],
  templateUrl: './activity-log-page.html',
  styleUrls: ['../statistics/statistics-page.css', '../statistics/statistics-drawer.css', './activity-log-page.css'],
})
export class ActivityLogPage implements OnInit {
  private readonly api = inject(ActivityLogService);
  private subscription?: Subscription;

  readonly periodOptions: { value: ActivityPeriodKey; label: string; short: string }[] = [
    { value: '7d', label: 'activity.period.7d', short: 'activity.period.7dShort' },
    { value: '30d', label: 'activity.period.30d', short: 'activity.period.30dShort' },
    { value: '90d', label: 'activity.period.90d', short: 'activity.period.90dShort' },
    { value: '1y', label: 'activity.period.1y', short: 'activity.period.1yShort' },
  ];

  readonly period = signal<ActivityPeriodKey>('7d');
  readonly category = signal<string>('');
  readonly actorId = signal<string>('');
  readonly role = signal<string>('');
  readonly importance = signal<'' | 'true' | 'false'>('');
  readonly search = signal('');
  readonly page = signal(0);
  readonly pageSize = signal(PAGE_SIZE);
  readonly periodMenuOpen = signal(false);

  readonly data = signal<ActivityLog | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly exporting = signal(false);
  readonly exportMessage = signal('');
  readonly selected = signal<ActivityEvent | null>(null);
  readonly hover = signal<number | null>(null);

  readonly periodLabel = computed(() => translate(this.periodOptions.find((o) => o.value === this.period())?.label ?? ''));
  readonly hasFilters = computed(() => !!(this.category() || this.actorId() || this.role() || this.importance() || this.search().trim()));
  readonly activeFilters = computed(() => {
    const d = this.data();
    const chips: { key: 'category' | 'actorId' | 'role' | 'importance' | 'search'; label: string }[] = [];
    if (this.category()) chips.push({ key: 'category', label: this.categoryLabel(this.category()) });
    if (this.actorId()) chips.push({ key: 'actorId', label: d?.filters.users.find((u) => u.value === this.actorId())?.label ?? translate('activity.user') });
    if (this.role()) chips.push({ key: 'role', label: this.roleLabel(this.role()) });
    if (this.importance()) chips.push({ key: 'importance', label: this.importance() === 'true' ? translate('activity.important') : translate('activity.routine') });
    if (this.search().trim()) chips.push({ key: 'search', label: `« ${this.search().trim()} »` });
    return chips;
  });
  readonly pageCount = computed(() => {
    const d = this.data();
    return d ? Math.max(1, Math.ceil(d.events.total / d.events.size)) : 1;
  });

  /* ----- KPI ----- */
  readonly kpis = computed(() => {
    const d = this.data();
    if (!d) return [];
    const k = d.kpis;
    const counts = d.timeline.map((p) => p.count);
    const important = d.timeline.map((p) => p.important);
    return [
      { key: 'total', label: translate('activity.kpi.total'), hint: translate('activity.kpi.totalHint'), value: fmtInt(k.total),
        trend: this.trend(k.totalVariation, k.previousTotal), spark: this.spark(counts) },
      { key: 'users', label: translate('activity.kpi.users'), hint: translate('activity.kpi.usersHint'),
        value: fmtInt(k.activeUsers), trend: this.trend(k.activeUsersVariation, k.previousActiveUsers), spark: null },
      { key: 'important', label: translate('activity.kpi.important'),
        hint: translate('activity.kpi.importantHint'),
        value: fmtInt(k.important), trend: this.trend(k.importantVariation, k.previousImportant, false), spark: this.spark(important) },
    ];
  });
  readonly lastActivity = computed(() => {
    const k = this.data()?.kpis;
    if (!k?.lastActivityAt) return null;
    return { relative: this.relative(k.lastActivityAt), exact: this.dateTime(k.lastActivityAt), title: k.lastActivityTitle,
      actor: k.lastActivityActor };
  });

  /* ----- Évolution ----- */
  readonly chart = computed(() => {
    const points = this.data()?.timeline ?? [];
    const n = points.length;
    const max = niceMax(Math.max(1, ...points.map((p) => p.count)));
    const x = (i: number) => (n <= 1 ? W / 2 : (i / (n - 1)) * W);
    const y = (v: number) => H - (v / max) * (H - TOP);
    const coords = points.map((p, i) => ({ x: x(i), y: y(p.count) }));
    const line = linePath(coords);
    const area = coords.length > 1 ? `${line} L${coords.at(-1)!.x} ${H} L${coords[0].x} ${H} Z` : '';
    return {
      points, line, area, max,
      dots: coords.map((c) => ({ left: (c.x / W) * 100, top: (c.y / H) * 100 })),
      ticks: [1, 0.75, 0.5, 0.25, 0].map((t) => ({ value: Math.round(max * t), top: ((H - (H - TOP) * t) / H) * 100 })),
      labelEvery: Math.max(1, Math.ceil(n / 8)),
      empty: points.every((p) => p.count === 0),
    };
  });
  readonly hovered = computed(() => {
    const i = this.hover();
    const c = this.chart();
    return i === null || i >= c.points.length ? null : { point: c.points[i], dot: c.dots[i] };
  });

  /* ----- Répartition ----- */
  readonly slices = computed<DonutSlice[]>(() => (this.data()?.categories ?? []).map((c, i) => ({
    key: c.key, label: this.categoryLabel(c.key), value: c.count, percent: c.percent, color: CATEGORY_COLORS[c.key] ?? SERIES_COLORS[i % SERIES_COLORS.length],
    clickable: true,
  })));

  /* ----- Top utilisateurs ----- */
  readonly topUsers = computed(() => {
    const users = this.data()?.topUsers ?? [];
    const max = Math.max(1, ...users.map((u) => u.count));
    return users.map((u, i) => ({ ...u, rank: i + 1, initials: this.initials(u.name), width: (u.count / max) * 100 }));
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.subscription?.unsubscribe());
    let current = lang();
    effect(() => {
      const next = lang();
      if (next !== current) { current = next; untracked(() => { if (this.data()) this.load(); }); }
    });
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.subscription?.unsubscribe();
    this.loading.set(true);
    this.error.set('');
    this.subscription = this.api.load(this.query(this.page(), this.pageSize())).subscribe({
      next: (data) => { this.data.set(data); this.loading.set(false); },
      error: (error: HttpErrorResponse) => { this.data.set(null); this.loading.set(false); this.error.set(this.errorMessage(error)); },
    });
  }

  setPeriod(value: ActivityPeriodKey): void {
    this.periodMenuOpen.set(false);
    if (value === this.period()) return;
    this.period.set(value);
    this.page.set(0);
    this.load();
  }

  setFilter(key: 'category' | 'actorId' | 'role' | 'importance', value: string): void {
    switch (key) {
      case 'category': this.category.set(value); break;
      case 'actorId': this.actorId.set(value); break;
      case 'role': this.role.set(value); break;
      case 'importance': this.importance.set(value as '' | 'true' | 'false'); break;
    }
    this.page.set(0);
    this.load();
  }

  setSearch(value: string): void {
    this.search.set(value);
    this.page.set(0);
    this.load();
  }

  clearFilter(key: 'category' | 'actorId' | 'role' | 'importance' | 'search'): void {
    if (key === 'search') this.setSearch('');
    else this.setFilter(key, '');
  }

  resetFilters(): void {
    this.category.set('');
    this.actorId.set('');
    this.role.set('');
    this.importance.set('');
    this.search.set('');
    this.page.set(0);
    this.load();
  }

  goTo(page: number): void {
    if (page < 0 || page >= this.pageCount() || page === this.page()) return;
    this.page.set(page);
    this.load();
  }

  /** « Voir tout » : liste étendue (50 lignes par page) ; un second clic revient à l'aperçu. */
  toggleAll(): void {
    this.pageSize.set(this.pageSize() === PAGE_SIZE ? EXPANDED_SIZE : PAGE_SIZE);
    this.page.set(0);
    this.load();
  }

  filterCategory(slice: DonutSlice): void {
    this.setFilter('category', this.category() === slice.key ? '' : slice.key);
  }

  filterUser(actorId: string): void {
    this.setFilter('actorId', this.actorId() === actorId ? '' : actorId);
  }

  open(event: ActivityEvent): void {
    this.selected.set(event);
  }

  @HostListener('document:keydown.escape')
  close(): void {
    this.selected.set(null);
    this.periodMenuOpen.set(false);
  }

  /** Export CSV de tous les événements correspondant aux filtres (période, catégorie, utilisateur, rôle…). */
  exportCsv(): void {
    this.exporting.set(true);
    this.exportMessage.set('');
    this.api.load(this.query(0, EXPORT_SIZE)).subscribe({
      next: (data) => {
        const rows: (string | number)[][] = [[translate('activity.csv.title')], [translate('activity.csv.period'), `${data.period.from} → ${data.period.to}`], [],
          [translate('common.date'), translate('activity.col.action'), translate('activity.meta.category'), translate('activity.user'), translate('activity.meta.role'),
            translate('common.details'), translate('activity.col.entity'), translate('common.status'), translate('activity.csv.important'), translate('activity.csv.id')]];
        data.events.items.forEach((e) => rows.push([e.createdAt, this.title(e), this.categoryLabel(e.category), e.actorName ?? '',
          this.roleLabel(e.actorRole), e.description ?? '', this.entityLabel(e.entityType), this.statusLabel(e), translate(e.important ? 'common.yes' : 'common.no'), e.eventId]));
        downloadCsv(`${translate('activity.csv.file')}-${data.period.from}_${data.period.to}.csv`, rows);
        this.exporting.set(false);
        this.exportMessage.set(translate('activity.exported', { count: data.events.items.length })
          + (data.events.total > data.events.items.length ? translate('activity.exportedOf', { total: data.events.total }) : '') + '.');
      },
      error: (error: HttpErrorResponse) => { this.exporting.set(false); this.exportMessage.set(this.errorMessage(error)); },
    });
  }

  /* ----- Formatage ----- */

  roleLabel(role: string | null): string {
    return role ? this.lookup('activity.status.' + role, role) : '—';
  }

  entityLabel(type: string | null): string {
    return type ? this.lookup('activity.entity.' + type, type) : '—';
  }

  metaLabel(key: string): string {
    return this.lookup('activity.meta.' + key, key);
  }

  categoryLabel(key: string): string {
    return this.lookup('activity.category.' + key, key);
  }

  /** Titre : enregistré (français) ; en anglais, libellé du type d'événement s'il est connu. */
  title(e: ActivityEvent): string {
    if (lang() === 'en' && hasKey('activity.event.' + e.eventType)) return translate('activity.event.' + e.eventType);
    return e.title ?? this.lookup('activity.event.' + e.eventType, e.eventType);
  }

  private lookup(key: string, fallback: string): string {
    return hasKey(key) ? translate(key) : fallback;
  }

  /** Statut : nouvel état enregistré par la transition, sinon « Effectuée » (l'événement n'est historisé qu'en cas de succès). */
  statusLabel(e: ActivityEvent): string {
    if (e.newStatus) return this.lookup('activity.status.' + e.newStatus, e.newStatus);
    return e.eventType.endsWith('DELETED') ? translate('activity.deleted') : translate('activity.done');
  }

  statusTone(e: ActivityEvent): string {
    const s = e.newStatus ?? '';
    if (['CANCELLED', 'REJECTED', 'REFUSED', 'UNAVAILABLE', 'INACTIVE'].includes(s) || e.eventType.endsWith('DELETED')) return 'danger';
    if (['PENDING', 'IN_PROGRESS', 'MAINTENANCE', 'RECEIVED', 'OPEN'].includes(s)) return 'warn';
    if (['APPROVED', 'SCHEDULED', 'PLANNED', 'IN_TOUR'].includes(s)) return 'info';
    return 'ok';
  }

  transition(e: ActivityEvent): string | null {
    if (!e.oldStatus && !e.newStatus) return null;
    const label = (s: string | null) => s ? this.lookup('activity.status.' + s, s) : '—';
    return `${label(e.oldStatus)} → ${label(e.newStatus)}`;
  }

  metadata(e: ActivityEvent): [string, string][] {
    return Object.entries(e.metadata ?? {}).filter(([, v]) => v !== null && v !== '');
  }

  bucket(p: ActivityPoint, long = false): string {
    const g = this.data()?.period.granularity ?? 'DAY';
    if (g === 'DAY' && this.period() === '7d' && !long) {
      return new Intl.DateTimeFormat(locale(), { weekday: 'short' }).format(new Date(`${p.from}T12:00:00`)).replace('.', '');
    }
    return bucketLabel(p.from, p.to, g, long);
  }

  showLabel(index: number): boolean {
    const every = this.chart().labelEvery;
    return index % every === 0 || index === this.chart().points.length - 1;
  }

  dateTime(value: string | null): string {
    return value ? new Intl.DateTimeFormat(locale(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';
  }

  /** « Aujourd'hui, 14:32 », « Hier, 09:10 » ou date courte. */
  shortDate(value: string): string {
    const date = new Date(value);
    const time = new Intl.DateTimeFormat(locale(), { timeStyle: 'short' }).format(date);
    const today = new Date();
    const yesterday = new Date(today);
    yesterday.setDate(today.getDate() - 1);
    if (date.toDateString() === today.toDateString()) return translate('common.todayAt', { time });
    if (date.toDateString() === yesterday.toDateString()) return translate('common.yesterdayAt', { time });
    return translate('common.dateAt', { date: fmtDay(value.slice(0, 10)), time });
  }

  relative(value: string): string {
    const minutes = Math.max(0, Math.round((Date.now() - new Date(value).getTime()) / 60000));
    if (minutes < 1) return translate('common.justNow');
    if (minutes < 60) return translate('common.minutesAgo', { count: minutes });
    const hours = Math.round(minutes / 60);
    if (hours < 24) return translate('common.hoursAgo', { count: hours });
    const days = Math.round(hours / 24);
    return days < 31 ? translate('common.daysAgo', { count: days }) : this.dateTime(value);
  }

  initials(name: string | null): string {
    const parts = (name ?? '').trim().split(/\s+/).filter(Boolean);
    return parts.length ? parts.slice(0, 2).map((p) => p[0]).join('').toUpperCase() : '?';
  }

  actionIcon(e: ActivityEvent): string {
    return e.category;
  }

  /* ----- Outils ----- */

  private query(page: number, size: number): ActivityLogQuery {
    return {
      period: this.period(), category: this.category() || null, actorId: this.actorId() || null, role: this.role() || null,
      important: this.importance() === '' ? null : this.importance() === 'true', q: this.search() || null, page, size,
    };
  }

  /** Tendance vs période précédente ; null si non calculable (pas de % inventé). */
  private trend(variation: number | null, previous: number | null, higherIsGood = true) {
    if (variation === null || previous === null) return null;
    return { text: fmtSigned(variation), up: variation > 0, flat: variation === 0,
      good: variation === 0 ? null : (variation > 0) === higherIsGood, title: translate('common.previousPeriod', { value: fmtInt(previous) }) };
  }

  private spark(values: number[]): { line: string; area: string } | null {
    if (values.length < 2 || !values.some((v) => v > 0)) return null;
    const max = Math.max(...values);
    const coords = values.map((v, i) => ({ x: (i / (values.length - 1)) * 100, y: 30 - (v / max) * 26 }));
    const line = linePath(coords);
    return { line, area: `${line} L100 32 L0 32 Z` };
  }

  private errorMessage(error: HttpErrorResponse): string {
    if (error.status === 0) return 'common.errors.unreachable';
    if (error.status === 401) return 'common.errors.sessionExpired';
    if (error.status === 403) return 'common.errors.forbiddenAdmin';
    if ((error.status === 422 || error.status === 400) && typeof error.error?.error === 'string') return error.error.error;
    return 'activity.errLoad';
  }
}
