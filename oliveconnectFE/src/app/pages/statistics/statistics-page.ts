import { TranslatePipe, TranslateEnumPipe } from '../../i18n/i18n.pipes';
import { Component, DestroyRef, HostListener, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Insight, InsightSeverity, OrchardRank, StatsPeriodParam, StatsQuery } from '../../models/admin-stats.model';
import { HarvestGranularity } from '../../models/harvest-monitoring.model';
import {
  HarvestRequestStatus, KpiCard as KpiData, ReceiptStatus, StatsSection, UserStats,
} from '../../models/user-stats.model';
import { UserStatsService } from '../../services/user-stats.service';
import { enumLabel, lang, locale, translate } from '../../i18n/i18n.service';
import { StatsActivityChart } from './charts/activity-chart';
import { StatsCollectesChart } from './charts/collectes-chart';
import { DonutSlice, StatsDonut } from './charts/donut-chart';
import { StatsOrchardRanking, downloadCsv, num } from './charts/orchard-ranking';
import { StatsPressoirs } from './charts/pressoirs-chart';
import { QualityMetric, StatsQualityCompare } from './charts/quality-compare-chart';
import { StatsQualityTrend } from './charts/quality-trend-chart';
import { StatsTable, StatsTableColumn, StatsTableRow } from './charts/stats-table';
import {
  OTHERS_COLOR, QUALITY_COLORS, SERIES_COLORS, SEVERITY_LABELS, fmtAcidity, fmtDay, fmtDuration,
  fmtInt, fmtPercent, fmtSigned, fmtTonnes, linePath, parseDay, trendDirection,
} from './stats-format';

const REQUEST_COLORS: Record<HarvestRequestStatus, string> = {
  PENDING: '#e08a1c', APPROVED: '#2f74c0', SCHEDULED: '#8a5cc7', COMPLETED: '#2f7d3c', CANCELLED: '#a3aba0',
};
/** Statut métier → style de pastille existant (charts.css). */
const REQUEST_CHIPS: Record<HarvestRequestStatus, string> = {
  PENDING: 'IN_PROGRESS', APPROVED: 'PLANNED', SCHEDULED: 'PLANNED', COMPLETED: 'COMPLETED', CANCELLED: 'CANCELLED',
};
const requestStatus = (s: HarvestRequestStatus) => enumLabel('requestStatus', s);
const receiptStatus = (s: ReceiptStatus) => enumLabel('receiptStatus', s);
const RECEIPT_CHIPS: Record<ReceiptStatus, string> = { RECEIVED: 'PLANNED', VALIDATED: 'COMPLETED', REFUSED: 'CANCELLED', CLOSED: 'COMPLETED' };
const resourceStatus = (s: string | null) => enumLabel('resourceStatus', s);
const RESOURCE_CHIPS: Record<string, string> = { AVAILABLE: 'COMPLETED', IN_TOUR: 'PLANNED', MAINTENANCE: 'IN_PROGRESS', UNAVAILABLE: 'CANCELLED' };
const RESOURCE_ROUTES: Record<string, string> = {
  TRACTOR: '/resources/tractors', BENNE: '/resources/bennes', WORKER: '/resources/workers', EQUIPMENT: '/resources/equipment',
};
const quality = (q: string | null) => enumLabel('receiptQuality', q);

interface KpiCard {
  key: string;
  label: string;
  hint: string;
  value: string;
  /** Valeur non renseignée (indépendant de la langue d'affichage). */
  unknown: boolean;
  unit: string | null;
  sub: string | null;
  /** Avertissement de complétude (donnée partiellement renseignée). */
  coverage: string | null;
  trend: { text: string; direction: 'up' | 'down' | 'flat' | 'na'; good: boolean | null; title: string };
  spark: { line: string; area: string } | null;
}

const DEFAULT_PERIOD: StatsPeriodParam = 'season';
const TOP_ORCHARDS = 5;
const SEVERITY_ORDER: Record<InsightSeverity, number> = { CRITICAL: 0, WARNING: 1, SUCCESS: 2, INFO: 3 };
const MAX_DAY_GRANULARITY = 92;

@Component({
  selector: 'app-statistics-page',
  imports: [TranslatePipe, TranslateEnumPipe, RouterLink, StatsActivityChart, StatsDonut, StatsPressoirs, StatsCollectesChart, StatsQualityTrend, StatsQualityCompare,
    StatsOrchardRanking, StatsTable],
  templateUrl: './statistics-page.html',
  styleUrls: ['./statistics-page.css', './statistics-drawer.css'],
})
export class StatisticsPage implements OnInit {
  private readonly api = inject(UserStatsService);
  private subscription?: Subscription;

  readonly periodOptions: { value: StatsPeriodParam; label: string }[] = [
    { value: 'week', label: 'stats.period.week' },
    { value: 'month', label: 'stats.period.month' },
    { value: 'season', label: 'stats.period.season' },
    { value: 'year', label: 'stats.period.year' },
    { value: 'custom', label: 'stats.period.custom' },
  ];
  readonly granularityOptions: { value: HarvestGranularity; label: string }[] = [
    { value: 'DAY', label: 'enums.granularity.DAY' },
    { value: 'WEEK', label: 'enums.granularity.WEEK' },
    { value: 'MONTH', label: 'enums.granularity.MONTH' },
  ];
  readonly severityLabels = SEVERITY_LABELS;

  readonly period = signal<StatsPeriodParam>(DEFAULT_PERIOD);
  readonly customFrom = signal('');
  readonly customTo = signal('');
  readonly granularity = signal<HarvestGranularity | null>(null);
  readonly millId = signal<string | null>(null);
  readonly data = signal<UserStats | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly selectedOrchard = signal<OrchardRank | null>(null);
  readonly qualityMetric = signal<QualityMetric>('weight');

  readonly isDefault = computed(() => this.period() === DEFAULT_PERIOD && !this.granularity() && !this.millId());
  /** Aucune activité sur la période : tous les indicateurs de période sont vides ou nuls (états actuels exclus). */
  readonly noActivity = computed(() => {
    const periodKpis = this.data()?.kpis.filter((k) => !k.snapshot) ?? [];
    return periodKpis.length > 0 && periodKpis.every((k) => !k.value);
  });
  readonly periodDays = computed(() => {
    const d = this.data();
    return d ? Math.round((parseDay(d.period.to).getTime() - parseDay(d.period.from).getTime()) / 86400000) + 1 : 0;
  });
  readonly selectedMillName = computed(() => this.data()?.filters?.mills.find((m) => m.id === this.millId())?.name ?? null);
  /** Profil statistique renvoyé par le serveur (rôle, périmètre, sections). */
  readonly scope = computed(() => this.data()?.scope ?? null);

  /* ----- KPI ----- */
  readonly kpis = computed<KpiCard[]>(() => (this.data()?.kpis ?? []).map((k) => this.card(k)));

  /* ----- Donuts ----- */
  /** Répartition de la quantité récoltée saisie par verger (seule quantité attribuable à un verger). */
  readonly orchardSlices = computed<DonutSlice[]>(() => {
    const orchards = this.data()?.orchards;
    const total = orchards?.totalTonnes ?? null;
    if (!orchards || total === null || total <= 0) return [];
    const producing = orchards.ranking.filter((o) => (o.harvestedTonnes ?? 0) > 0);
    const top = producing.length <= TOP_ORCHARDS + 1 ? producing : producing.slice(0, TOP_ORCHARDS);
    const slices: DonutSlice[] = top.map((o, i) => ({
      key: o.orchardId, label: o.name ?? translate('stats.unnamedOrchard'), value: o.harvestedTonnes ?? 0, percent: o.contributionPercent ?? 0,
      color: SERIES_COLORS[i], clickable: true,
      details: [[translate('stats.donut.collectesDone', { done: o.completedCollectes, total: o.collectes }), o.region,
        o.estimatedTonnes !== null ? translate('stats.donut.estimated', { value: fmtTonnes(o.estimatedTonnes) }) : null].filter((v): v is string => !!v).join(' · ')],
    }));
    const others = producing.slice(top.length);
    if (others.length) {
      const value = Math.round(others.reduce((sum, o) => sum + (o.harvestedTonnes ?? 0), 0) * 100) / 100;
      slices.push({ key: 'others', label: translate('stats.donut.others', { count: others.length }), value, percent: this.share(value, total), color: OTHERS_COLOR,
        details: [others.map((o) => o.name ?? translate('stats.unnamedOrchard')).join(', ')] });
    }
    return slices;
  });
  readonly producingOrchards = computed(() => this.data()?.orchards?.orchardsWithHarvest ?? 0);

  /** Catégories enregistrées sur la période ; part en poids ou en nombre de réceptions. */
  readonly qualitySlices = computed<DonutSlice[]>(() => {
    const q = this.data()?.quality;
    if (!q) return [];
    const lots = this.qualityMetric() === 'lots';
    return q.items.filter((i) => i.lots > 0).map((i) => ({
      key: i.quality, label: quality(i.quality), value: lots ? i.lots : i.tonnes, percent: lots ? i.lotsPercent : i.percent,
      color: QUALITY_COLORS[i.quality],
      details: [lots ? `${fmtTonnes(i.tonnes)} t` : translate('stats.receiptsCount', { count: i.lots })],
    }));
  });
  /** Écart du taux de réalisation avec la période précédente (points). */
  readonly rateDelta = computed(() => {
    const c = this.data()?.collectes;
    return c && c.completionRatePercent !== null && c.previousCompletionRatePercent !== null
      ? Math.round((c.completionRatePercent - c.previousCompletionRatePercent) * 10) / 10 : null;
  });
  readonly hasPreviousQuality = computed(() => (this.data()?.quality?.previousTotalLots ?? 0) > 0);
  readonly qualityAnalysis = computed(() => {
    const q = this.data()?.quality;
    if (!q || !q.totalLots) return null;
    const dominant = q.items.find((i) => i.quality === q.dominant) ?? null;
    const goodDelta = q.goodSharePercent !== null && q.previousGoodSharePercent !== null
      ? Math.round((q.goodSharePercent - q.previousGoodSharePercent) * 10) / 10 : null;
    const acidityDelta = q.averageAcidity !== null && q.previousAverageAcidity !== null
      ? Math.round((q.averageAcidity - q.previousAverageAcidity) * 100) / 100 : null;
    const attention = q.items.filter((i) => (i.quality === 'AVERAGE' || i.quality === 'POOR') && i.lots > 0);
    return { dominant, goodDelta, acidityDelta, attention };
  });

  /* ----- Demandes de récolte ----- */
  readonly requestSlices = computed<DonutSlice[]>(() => {
    const r = this.data()?.requests;
    if (!r || !r.total) return [];
    return r.byStatus.filter((s) => s.count > 0).map((s) => ({
      key: s.status, label: enumLabel('requestStatusPlural', s.status), value: s.count, percent: this.share(s.count, r.total), color: REQUEST_COLORS[s.status],
      details: [s.previousCount !== null ? translate('common.previousPeriod', { value: s.previousCount }) : translate('stats.noPreviousRequests')],
    }));
  });
  readonly requestColumns = computed<StatsTableColumn[]>(() => [
    { key: 'submitted', label: translate('stats.col.submitted') },
    { key: 'orchard', label: translate('stats.col.orchard'), wrap: true },
    ...(this.data()?.requests?.items.some((i) => i.farmerName) ? [{ key: 'farmer', label: translate('stats.col.farmer') }] : []),
    { key: 'type', label: translate('stats.col.type') },
    { key: 'status', label: translate('common.status'), chip: true },
    { key: 'preferred', label: translate('stats.col.preferred') },
    { key: 'scheduled', label: translate('stats.col.scheduled') },
    { key: 'estimated', label: translate('stats.col.estimated'), num: true },
  ]);
  readonly requestRows = computed<StatsTableRow[]>(() => (this.data()?.requests?.items ?? []).map((i) => ({
    id: i.id,
    cells: {
      submitted: fmtDay(i.submittedOn), orchard: i.orchardName ?? '—', farmer: i.farmerName ?? '—',
      type: enumLabel('requestType', i.type), status: requestStatus(i.status),
      preferred: fmtDay(i.preferredDate), scheduled: fmtDay(i.scheduledDay), estimated: this.t(i.estimatedTonnes),
    },
    chips: { status: REQUEST_CHIPS[i.status] },
    flags: i.type === 'URGENT' && i.status === 'PENDING' ? { type: translate('stats.toHandle') } : undefined,
  })));

  /* ----- Ressources logistiques ----- */
  readonly resourceSlices = computed<DonutSlice[]>(() => {
    const r = this.data()?.resources;
    if (!r || !r.total) return [];
    return r.categories.filter((c) => c.total > 0).map((c, i) => ({
      key: c.category, label: enumLabel('resourceCategory', c.category), value: c.total, percent: this.share(c.total, r.total), color: SERIES_COLORS[i],
      details: [translate('stats.donut.resourceDetail', { available: c.available, inTour: c.inTour, maintenance: c.maintenance })],
    }));
  });
  readonly categoryColumns = computed<StatsTableColumn[]>(() => [
    { key: 'category', label: translate('stats.col.category') }, { key: 'total', label: translate('stats.col.registered'), num: true },
    { key: 'available', label: translate('stats.col.available'), num: true }, { key: 'inTour', label: enumLabel('resourceStatus', 'IN_TOUR'), num: true },
    { key: 'maintenance', label: enumLabel('resourceStatus', 'MAINTENANCE'), num: true }, { key: 'unavailable', label: translate('stats.col.unavailable'), num: true },
    { key: 'used', label: translate('stats.col.used'), num: true }, { key: 'assignments', label: translate('stats.col.assignments'), num: true },
    { key: 'rate', label: translate('stats.col.rate'), num: true },
  ]);
  readonly categoryRows = computed<StatsTableRow[]>(() => (this.data()?.resources?.categories ?? []).map((c) => ({
    id: c.category,
    cells: {
      category: enumLabel('resourceCategory', c.category), total: fmtInt(c.total), available: fmtInt(c.available), inTour: fmtInt(c.inTour),
      maintenance: fmtInt(c.maintenance), unavailable: fmtInt(c.unavailable), used: fmtInt(c.usedInPeriod),
      assignments: fmtInt(c.assignments), rate: fmtPercent(c.utilisationPercent),
    },
  })));
  readonly usageColumns = computed<StatsTableColumn[]>(() => [
    { key: 'name', label: translate('stats.col.resource'), wrap: true }, { key: 'category', label: translate('stats.col.category') },
    { key: 'status', label: translate('stats.col.currentState'), chip: true }, { key: 'collectes', label: translate('stats.col.collectesPeriod'), num: true },
    { key: 'completed', label: translate('stats.col.completed'), num: true }, { key: 'previous', label: translate('stats.col.previous'), num: true },
    { key: 'last', label: translate('stats.col.lastUsed') },
  ]);
  readonly usageRows = computed<StatsTableRow[]>(() => {
    const r = this.data()?.resources;
    if (!r) return [];
        return r.usage.map((u) => ({
      id: u.id,
      cells: {
        name: u.name ?? '—', category: enumLabel('resourceCategory', u.category), status: resourceStatus(u.status),
        collectes: fmtInt(u.collectes), completed: fmtInt(u.completedCollectes), previous: fmtInt(u.previousCollectes),
        last: fmtDay(u.lastUsedDay),
      },
      chips: { status: RESOURCE_CHIPS[u.status ?? ''] ?? 'CANCELLED' },
    }));
  });

  /* ----- Réceptions ----- */
  readonly receiptColumns = computed<StatsTableColumn[]>(() => [
    { key: 'at', label: translate('stats.col.receivedAt') }, { key: 'pressoir', label: translate('stats.col.mill') }, { key: 'benne', label: translate('stats.col.benne') },
    { key: 'weight', label: translate('stats.col.weight'), num: true }, { key: 'quality', label: translate('stats.col.quality') },
    { key: 'acidity', label: translate('stats.col.acidity'), num: true }, { key: 'status', label: translate('common.status'), chip: true },
  ]);
  readonly receiptRows = computed<StatsTableRow[]>(() => (this.data()?.receipts?.items ?? []).map((r) => ({
    id: r.id,
    cells: {
      at: this.dateTime(r.receivedAt), pressoir: r.pressoirName ?? '—', benne: r.benneReference ?? '—',
      weight: this.t(r.weightTonnes), quality: quality(r.quality),
      acidity: r.acidityPercent === null ? '—' : fmtAcidity(r.acidityPercent), status: receiptStatus(r.status),
    },
    chips: { status: RECEIPT_CHIPS[r.status] },
  })));

  /** Liens du tiroir « verger » : uniquement les pages accessibles au rôle, sans doublon. */
  readonly drawerLinks = computed(() => {
    const links = this.scope()?.links ?? {};
    const seen = new Set<string>();
    return [{ key: 'orchards', label: translate('stats.drawer.orchards') }, { key: 'harvests', label: translate('nav.harvestMonitoring') }, { key: 'collectes', label: translate('stats.drawer.collectes') }]
      .filter((l) => links[l.key] && !seen.has(links[l.key]) && !!seen.add(links[l.key]))
      .map((l) => ({ label: l.label, route: links[l.key] }));
  });

  readonly insights = computed(() => [...(this.data()?.insights ?? [])]
    .sort((a, b) => SEVERITY_ORDER[a.severity] - SEVERITY_ORDER[b.severity]));

  readonly exportName = computed(() => {
    const d = this.data();
    return d ? `${d.period.from}_${d.period.to}` : '';
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.subscription?.unsubscribe());
    // Les libellés calculés par le serveur (KPI, insights, périmètre) suivent la langue : rechargement, filtres conservés.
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
    const query: StatsQuery = { period: this.period(), granularity: this.granularity(), millId: this.millId() };
    if (query.period === 'custom') {
      if (!this.customFrom() || !this.customTo()) return;
      if (this.customTo() < this.customFrom()) {
        this.error.set('stats.errEndBeforeStart');
        this.data.set(null);
        this.loading.set(false);
        return;
      }
      query.from = this.customFrom();
      query.to = this.customTo();
    }
    this.subscription?.unsubscribe();
    this.loading.set(true);
    this.error.set('');
    this.subscription = this.api.load(query).subscribe({
      next: (data) => {
        this.data.set(data);
        this.loading.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.data.set(null);
        this.loading.set(false);
        this.error.set(this.errorMessage(error));
      },
    });
  }

  setPeriod(value: StatsPeriodParam): void {
    if (value === 'custom' && !this.customFrom()) {
      const d = this.data();
      if (d) { this.customFrom.set(d.period.from); this.customTo.set(d.period.to); }
    }
    this.period.set(value);
    this.granularity.set(null);
    this.load();
  }

  setCustom(field: 'from' | 'to', value: string): void {
    (field === 'from' ? this.customFrom : this.customTo).set(value);
    this.granularity.set(null);
    this.load();
  }

  setGranularity(value: HarvestGranularity): void {
    if (value === this.data()?.period.granularity && this.granularity() === value) return;
    this.granularity.set(value);
    this.load();
  }

  setMill(value: string): void {
    this.millId.set(value || null);
    this.load();
  }

  reset(): void {
    this.period.set(DEFAULT_PERIOD);
    this.granularity.set(null);
    this.millId.set(null);
    this.load();
  }

  granularityDisabled(value: HarvestGranularity): boolean {
    return value === 'DAY' && this.periodDays() > MAX_DAY_GRANULARITY;
  }

  openOrchard(row: OrchardRank): void {
    this.selectedOrchard.set(row);
  }

  openOrchardSlice(slice: DonutSlice): void {
    const row = this.data()?.orchards?.ranking.find((o) => o.orchardId === slice.key);
    if (row) this.selectedOrchard.set(row);
  }

  @HostListener('document:keydown.escape')
  closeOrchard(): void {
    this.selectedOrchard.set(null);
  }

  /** Rapport complet du périmètre et des filtres courants (CSV « ; », UTF-8, lisible dans Excel). */
  exportReport(): void {
    const d = this.data();
    if (!d) return;
    const rows: (string | number)[][] = [];
    const section = (title: string, header: string[]) => { rows.push([], [title], header); };
    rows.push([translate('stats.csv.title')]);
    rows.push([translate('stats.csv.profile'), enumLabel('role', d.scope.role)], [translate('stats.csv.perimeter'), d.scope.perimeter]);
    rows.push([translate('stats.csv.period'), `${d.period.from} → ${d.period.to}`], [translate('stats.csv.comparison'), `${d.period.previousFrom} → ${d.period.previousTo}`]);
    if (d.filters) rows.push([translate('stats.col.mill'), this.selectedMillName() ?? translate('stats.allMills')]);
    rows.push([translate('stats.csv.granularity'), this.granularityLabel(d.period.granularity)]);
    rows.push([translate('stats.csv.generated'), d.period.generatedAt], [translate('stats.csv.updated'), d.period.dataUpdatedAt ?? '']);

    section(translate('stats.csv.kpis'), [translate('stats.csv.kpi'), translate('stats.csv.value'), translate('stats.csv.total'), translate('stats.csv.previous'), translate('stats.csv.change')]);
    d.kpis.forEach((k) => rows.push([`${k.label}${this.unitSuffix(k)}`, num(k.value), num(k.total), num(k.previous),
      k.variation === null ? '' : `${num(k.variation)}${k.unit === 'PERCENT' ? ' pt' : ' %'}`]));

    if (d.activity && this.has('activity')) {
      const labels: Record<string, string> = { harvested: translate('stats.csv.harvestedT'), received: translate('stats.csv.receivedT'), completed: translate('stats.csv.completedCollectes') };
      const value = (p: NonNullable<UserStats['activity']>[number], key: string, previous: boolean) => {
        switch (key) {
          case 'harvested': return previous ? p.previousHarvestedTonnes : p.harvestedTonnes;
          case 'received': return previous ? p.previousReceivedTonnes : p.receivedTonnes;
          default: return previous ? p.previousCompletedCollectes : p.completedCollectes;
        }
      };
      section(translate('stats.csv.activity'), [translate('stats.csv.start'), translate('stats.csv.end'), ...d.activitySeries.map((k) => labels[k]), ...d.activitySeries.map((k) => translate('stats.csv.prev', { label: labels[k] }))]);
      d.activity.forEach((p) => rows.push([p.from, p.to, ...d.activitySeries.map((k) => num(value(p, k, false))),
        ...d.activitySeries.map((k) => num(value(p, k, true)))]));
    }

    if (d.orchards && this.has('orchardRanking')) {
      section(translate('stats.csv.ranking'), [translate('stats.csv.rank'), translate('stats.col.orchard'), translate('stats.col.farmer'), translate('stats.csv.region'), translate('stats.csv.harvestedT'), translate('stats.csv.estimatedT'), translate('stats.drawer.collectes'),
        translate('stats.col.completed'), translate('stats.csv.contribution'), translate('stats.csv.changePct'), translate('common.status')]);
      d.orchards.ranking.forEach((o, i) => rows.push([i + 1, o.name ?? '', o.farmerName ?? '', o.region ?? '', num(o.harvestedTonnes),
        num(o.estimatedTonnes), o.collectes, o.completedCollectes, num(o.contributionPercent), num(o.variationPercent),
        o.status === 'ACTIVE' ? translate('stats.csv.active') : translate('stats.csv.inactive')]));
    }

    if (d.pressoirs && this.has('pressoirs')) {
      section(translate('stats.csv.mills'), [translate('stats.col.mill'), translate('stats.csv.destined'), translate('stats.csv.receipts'), translate('stats.csv.refused'), translate('stats.csv.receivedTonnes'), translate('stats.csv.refusedT'), translate('stats.csv.capacity'),
        translate('stats.csv.load'), translate('stats.csv.remaining'), translate('stats.csv.declared'), translate('stats.csv.acidity')]);
      d.pressoirs.items.forEach((p) => rows.push([p.name, p.collectes, p.receipts, p.refusedReceipts, num(p.receivedTonnes),
        num(p.refusedTonnes), num(p.capacityTonnes), num(p.loadPercent), num(p.remainingTonnes), num(p.availableTonnes),
        num(p.averageAcidity)]));
    }

    if (d.quality && this.has('quality')) {
      section(translate('stats.col.quality'), [translate('stats.col.quality'), translate('stats.csv.receipts'), translate('stats.csv.tonnes'), translate('stats.csv.weightShare'), translate('stats.csv.countShare'), translate('stats.csv.weightSharePrev'),
        translate('stats.csv.countSharePrev')]);
      d.quality.items.forEach((q) => rows.push([quality(q.quality), q.lots, num(q.tonnes), num(q.percent), num(q.lotsPercent),
        num(q.previousPercent), num(q.previousLotsPercent)]));
      rows.push([translate('stats.csv.goodShare'), '', '', num(d.quality.goodSharePercent), '', num(d.quality.previousGoodSharePercent)]);
    }

    if (d.collectes && this.has('collectes')) {
      const c = d.collectes;
      const header = [translate('stats.csv.total'), enumLabel('tourStatusPlural', 'COMPLETED'), enumLabel('tourStatusPlural', 'IN_PROGRESS'),
        enumLabel('tourStatusPlural', 'PLANNED'), enumLabel('tourStatusPlural', 'CANCELLED'), translate('stats.csv.overdue'), translate('stats.csv.completionRate'),
        translate('stats.csv.completionRatePrev'), translate('stats.csv.avgDuration'), translate('stats.csv.measured'), translate('stats.csv.harvestedQty'), translate('stats.csv.withoutQty')];
      const line: (string | number)[] = [c.total, c.completed, c.inProgress, c.planned, c.cancelled, c.overdue, num(c.completionRatePercent),
        num(c.previousCompletionRatePercent), num(c.averageDurationMinutes), c.measuredDurations, num(c.harvestedTonnes),
        c.completedWithoutQuantity];
      section(translate('stats.drawer.collectes'), header);
      rows.push(line);
      rows.push([], [translate('stats.csv.start'), translate('stats.csv.end'), enumLabel('tourStatusPlural', 'COMPLETED'), enumLabel('tourStatusPlural', 'IN_PROGRESS'), enumLabel('tourStatusPlural', 'PLANNED'), enumLabel('tourStatusPlural', 'CANCELLED')]);
      c.buckets.forEach((b) => rows.push([b.from, b.to, b.completed, b.inProgress, b.planned, b.cancelled]));
    }

    if (d.requests && this.has('requests')) {
      const r = d.requests;
      section(translate('nav.harvestRequests'), [translate('common.status'), translate('stats.csv.requests'), translate('stats.csv.previous')]);
      r.byStatus.forEach((s) => rows.push([enumLabel('requestStatusPlural', s.status), s.count, num(s.previousCount)]));
      rows.push([translate('stats.csv.total'), r.total, num(r.previousTotal)], [translate('stats.csv.urgent'), r.urgent], [translate('stats.csv.estimatedQty'), num(r.estimatedTonnes)],
        [translate('stats.csv.scheduledRate'), num(r.scheduledRatePercent)]);
      rows.push([], [translate('stats.col.submitted'), translate('stats.col.orchard'), translate('stats.col.farmer'), translate('stats.col.type'), translate('common.status'), translate('stats.col.preferred'), translate('stats.csv.estimatedT')]);
      r.items.forEach((i) => rows.push([i.submittedOn, i.orchardName ?? '', i.farmerName ?? '', enumLabel('requestType', i.type),
        requestStatus(i.status), i.preferredDate ?? '', num(i.estimatedTonnes)]));
    }

    if (d.resources && this.has('resources')) {
      section(translate('stats.csv.resources'), this.categoryColumns().map((c) => c.label));
      d.resources.categories.forEach((c) => rows.push([enumLabel('resourceCategory', c.category), c.total, c.available, c.inTour, c.maintenance, c.unavailable,
        c.usedInPeriod, c.assignments, num(c.utilisationPercent)]));
      rows.push([], this.usageColumns().map((c) => c.label));
      d.resources.usage.forEach((u) => rows.push([u.name ?? '', enumLabel('resourceCategory', u.category), resourceStatus(u.status),
        u.collectes, u.completedCollectes, u.previousCollectes, u.lastUsedDay ?? '']));
    }

    if (d.receipts && this.has('receipts')) {
      section(translate('stats.csv.receipts'), this.receiptColumns().map((c) => c.label));
      d.receipts.items.forEach((r) => rows.push([r.receivedAt ?? '', r.pressoirName ?? '', r.benneReference ?? '', num(r.weightTonnes),
        r.quality ? quality(r.quality) : '', num(r.acidityPercent), receiptStatus(r.status)]));
    }

    section(translate('stats.csv.insights'), [translate('stats.col.type'), translate('stats.csv.insightTitle'), translate('stats.csv.description'), translate('stats.csv.value')]);
    d.insights.forEach((i) => rows.push([SEVERITY_LABELS[i.severity], i.title, i.message, i.value ?? '']));

    downloadCsv(`${translate('stats.csv.file')}-${this.exportName()}.csv`, rows);
  }

  /* ----- Profil ----- */

  /** Section incluse dans le périmètre du rôle connecté. */
  has(section: StatsSection): boolean {
    return this.data()?.scope.sections.includes(section) ?? false;
  }

  /** Route accessible au rôle pour une section (null : pas de lien). */
  link(key: string): string | null {
    return this.scope()?.links[key] ?? null;
  }

  /** Sous-titre du graphique d'évolution selon les séries du profil. */
  activityText(): string {
    const series = this.data()?.activitySeries ?? [];
    const tonnes = series.filter((s) => s !== 'completed');
    const text = tonnes.length === 2 ? translate('stats.activity.both') : tonnes[0] === 'received' ? translate('stats.activity.received') : tonnes.length ? translate('stats.activity.harvested') : '';
    return series.includes('completed') ? translate('stats.activity.withCount', { text }) : `${text}.`;
  }

  resourceRoute(category: string): string | null {
    return this.link('resources') ? RESOURCE_ROUTES[category] ?? null : null;
  }

  /* ----- Formatage ----- */

  periodText(): string {
    const d = this.data();
    return d ? `${fmtDay(d.period.from)} → ${fmtDay(d.period.to)}` : '';
  }

  comparisonText(): string {
    const d = this.data();
    return d ? `${fmtDay(d.period.previousFrom)} → ${fmtDay(d.period.previousTo)}` : '';
  }

  dateTime(value: string | null): string {
    return value ? new Intl.DateTimeFormat(locale(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';
  }

  granularityLabel(value: HarvestGranularity): string {
    return enumLabel('granularity', value);
  }

  t(value: number | null): string {
    return value === null ? '—' : `${fmtTonnes(value)} t`;
  }

  pct(value: number | null): string {
    return fmtPercent(value);
  }

  signed(value: number | null, unit = ' %'): string {
    return fmtSigned(value, unit, 2);
  }

  direction(value: number | null): string {
    return trendDirection(value);
  }

  duration(value: number | null): string {
    return fmtDuration(value);
  }

  day(value: string | null): string {
    return fmtDay(value);
  }

  acid(value: number | null): string {
    return value === null ? translate('stats.notMeasured') : fmtAcidity(value);
  }

  attentionText(items: { label: string; lots: number; percent: number }[]): string {
    return items.map((a) => `${a.label} : ${translate('stats.receiptsCount', { count: a.lots })} (${fmtPercent(a.percent)})`).join(' · ');
  }

  insightTrack(insight: Insight): string {
    return insight.code + insight.title + (insight.value ?? '');
  }

  /* ----- Utilitaires ----- */

  private card(k: KpiData): KpiCard {
    const v = k.variation;
    const points = k.unit === 'PERCENT';
    const value = k.unit === 'TONNES' ? this.tonnesValue(k.value)
      : k.value === null ? translate('common.notProvided')
      : points ? fmtPercent(k.value).replace(/\s?%$/, '') : fmtInt(k.value);
    const unit = k.value === null ? null : k.unit === 'TONNES' ? 't' : points ? '%' : k.total !== null ? `/ ${fmtInt(k.total)}` : null;
    const previous = k.previous === null ? '' : k.unit === 'TONNES' ? this.t(k.previous) : points ? fmtPercent(k.previous) : fmtInt(k.previous);
    let trend: KpiCard['trend'];
    if (k.snapshot) {
      trend = { text: translate('stats.col.currentState'), direction: 'na', good: null, title: translate('stats.snapshotHint') };
    } else if (v !== null && k.previous !== null) {
      const good = v === 0 || k.higherIsBetter === null ? null : (v > 0) === k.higherIsBetter;
      trend = { text: points ? fmtSigned(v, ' pt') : fmtSigned(v), direction: trendDirection(v), good, title: translate('common.previousPeriod', { value: previous }) };
    } else {
      trend = { text: translate('common.notComparable'), direction: 'na', good: null,
        title: k.value === null ? translate('stats.noDataPeriod') : translate('stats.noDataPrevious') };
    }
    return { key: k.key, label: k.label, hint: k.hint, value, unknown: k.value === null, unit, sub: k.sub, coverage: k.coverage, trend,
      spark: this.spark(k.sparkline ?? [], !points) };
  }

  private unitSuffix(k: KpiData): string {
    return k.unit === 'TONNES' ? ' (t)' : k.unit === 'PERCENT' ? ' (%)' : '';
  }

  private tonnesValue(value: number | null): string {
    return value === null ? translate('common.notProvided') : fmtTonnes(value);
  }

  /** Volume : aire depuis zéro ; niveau (acidité) : ligne seule sur l'échelle min–max mesurée. */
  private spark(values: (number | null)[], volume = true): KpiCard['spark'] {
    const numeric = values.filter((v): v is number => v !== null);
    if (values.length < 2 || numeric.length < 2 || !numeric.some((v) => v > 0)) return null;
    const max = Math.max(...numeric);
    const min = volume ? Math.min(0, ...numeric) : Math.min(...numeric);
    const range = max - min || 1;
    const coords = values.map((v, i) => v === null ? null : { x: (i / (values.length - 1)) * 100, y: 30 - ((v - min) / range) * 26 });
    const line = linePath(coords);
    const first = coords.find((c) => c);
    const last = [...coords].reverse().find((c) => c);
    const continuous = values.every((v) => v !== null);
    return { line, area: volume && continuous && first && last ? `${line} L${last.x} 32 L${first.x} 32 Z` : '' };
  }

  private share(value: number, total: number): number {
    return total > 0 ? Math.round((value / total) * 1000) / 10 : 0;
  }

  private errorMessage(error: HttpErrorResponse): string {
    if (error.status === 0) return 'common.errors.unreachable';
    if (error.status === 401) return 'common.errors.sessionExpired';
    if (error.status === 403) return 'common.errors.forbidden';
    if ((error.status === 422 || error.status === 400) && typeof error.error?.error === 'string') return error.error.error;
    return 'stats.errLoad';
  }
}
