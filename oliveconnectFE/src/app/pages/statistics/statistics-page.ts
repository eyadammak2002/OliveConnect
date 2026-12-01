import { Component, DestroyRef, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import {
  AdminStats, Insight, InsightSeverity, Kpi, OrchardRank, StatsPeriodParam, StatsQuery,
} from '../../models/admin-stats.model';
import { HarvestGranularity } from '../../models/harvest-monitoring.model';
import { AdminStatsService } from '../../services/admin-stats.service';
import { StatsActivityChart } from './charts/activity-chart';
import { StatsCollectesChart } from './charts/collectes-chart';
import { DonutSlice, StatsDonut } from './charts/donut-chart';
import { StatsOrchardRanking, downloadCsv, num } from './charts/orchard-ranking';
import { StatsPressoirs } from './charts/pressoirs-chart';
import { QualityMetric, StatsQualityCompare } from './charts/quality-compare-chart';
import { StatsQualityTrend } from './charts/quality-trend-chart';
import {
  OTHERS_COLOR, QUALITY_COLORS, SERIES_COLORS, SEVERITY_LABELS, fmtAcidity, fmtDay, fmtDuration,
  fmtInt, fmtPercent, fmtSigned, fmtTonnes, linePath, parseDay, trendDirection,
} from './stats-format';

interface KpiCard {
  key: string;
  label: string;
  hint: string;
  value: string;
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
  imports: [RouterLink, StatsActivityChart, StatsDonut, StatsPressoirs, StatsCollectesChart, StatsQualityTrend, StatsQualityCompare,
    StatsOrchardRanking],
  templateUrl: './statistics-page.html',
  styleUrls: ['./statistics-page.css', './statistics-drawer.css'],
})
export class StatisticsPage implements OnInit {
  private readonly api = inject(AdminStatsService);
  private subscription?: Subscription;

  readonly periodOptions: { value: StatsPeriodParam; label: string }[] = [
    { value: 'week', label: 'Cette semaine' },
    { value: 'month', label: 'Ce mois' },
    { value: 'season', label: 'Cette saison' },
    { value: 'year', label: 'Cette année' },
    { value: 'custom', label: 'Personnalisée' },
  ];
  readonly granularityOptions: { value: HarvestGranularity; label: string }[] = [
    { value: 'DAY', label: 'Jour' },
    { value: 'WEEK', label: 'Semaine' },
    { value: 'MONTH', label: 'Mois' },
  ];
  readonly severityLabels = SEVERITY_LABELS;

  readonly period = signal<StatsPeriodParam>(DEFAULT_PERIOD);
  readonly customFrom = signal('');
  readonly customTo = signal('');
  readonly granularity = signal<HarvestGranularity | null>(null);
  readonly millId = signal<string | null>(null);
  readonly data = signal<AdminStats | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly selectedOrchard = signal<OrchardRank | null>(null);
  readonly qualityMetric = signal<QualityMetric>('weight');

  readonly isDefault = computed(() => this.period() === DEFAULT_PERIOD && !this.granularity() && !this.millId());
  readonly periodDays = computed(() => {
    const d = this.data();
    return d ? Math.round((parseDay(d.period.to).getTime() - parseDay(d.period.from).getTime()) / 86400000) + 1 : 0;
  });
  readonly selectedMillName = computed(() => this.data()?.filters.mills.find((m) => m.id === this.millId())?.name ?? null);

  /* ----- KPI ----- */
  readonly kpis = computed<KpiCard[]>(() => {
    const d = this.data();
    if (!d) return [];
    const k = d.kpis;
    const receipts = d.pressoirs.items.reduce((sum, p) => sum + p.receipts, 0);
    return [
      this.card('harvested', 'Production récoltée', 'Somme des quantités saisies par verger par les chefs d’équipe.',
        k.harvested, this.tonnesValue(k.harvested.value), k.harvested.value === null ? null : 't',
        d.orchards.orchardsWithHarvest ? `${d.orchards.orchardsWithHarvest} verger(s) avec saisie` : null),
      this.card('collected', 'Quantité collectée', 'Quantités déclarées à la clôture des collectes terminées.',
        k.collected, this.tonnesValue(k.collected.value), k.collected.value === null ? null : 't', null),
      this.card('received', 'Réceptionné au pressoir', 'Poids des réceptions au pressoir non refusées.',
        k.received, this.tonnesValue(k.received.value), 't', receipts ? `${receipts} réception${receipts > 1 ? 's' : ''}` : null),
      this.card('collectes', 'Collectes terminées', 'Collectes terminées sur les collectes non annulées de la période.',
        k.collectes, fmtInt(k.collectes.value), `/ ${fmtInt(k.collectes.total)}`,
        d.collectes.completionRatePercent !== null ? `Taux de réalisation ${fmtPercent(d.collectes.completionRatePercent)}` : null),
      this.card('orchards', 'Vergers actifs', 'Vergers ayant au moins une collecte non annulée sur la période, sur le total des vergers enregistrés.',
        k.orchards, fmtInt(k.orchards.value), `/ ${fmtInt(k.orchards.total)}`, null),
    ];
  });

  /* ----- Donuts ----- */
  /** Répartition de la quantité récoltée saisie par verger (seule quantité attribuable à un verger). */
  readonly orchardSlices = computed<DonutSlice[]>(() => {
    const d = this.data();
    const total = d?.orchards.totalTonnes ?? null;
    if (!d || total === null || total <= 0) return [];
    const producing = d.orchards.ranking.filter((o) => (o.harvestedTonnes ?? 0) > 0);
    const top = producing.length <= TOP_ORCHARDS + 1 ? producing : producing.slice(0, TOP_ORCHARDS);
    const slices: DonutSlice[] = top.map((o, i) => ({
      key: o.orchardId, label: o.name ?? 'Verger sans nom', value: o.harvestedTonnes ?? 0, percent: o.contributionPercent ?? 0,
      color: SERIES_COLORS[i], clickable: true,
      details: [[`${o.completedCollectes}/${o.collectes} collecte(s) terminée(s)`, o.region,
        o.estimatedTonnes !== null ? `estimé ${fmtTonnes(o.estimatedTonnes)} t` : null].filter((v): v is string => !!v).join(' · ')],
    }));
    const others = producing.slice(top.length);
    if (others.length) {
      const value = Math.round(others.reduce((sum, o) => sum + (o.harvestedTonnes ?? 0), 0) * 100) / 100;
      slices.push({ key: 'others', label: `Autres vergers (${others.length})`, value, percent: this.share(value, total), color: OTHERS_COLOR,
        details: [others.map((o) => o.name ?? 'Verger sans nom').join(', ')] });
    }
    return slices;
  });
  readonly producingOrchards = computed(() => this.data()?.orchards.orchardsWithHarvest ?? 0);

  /** Catégories enregistrées sur la période ; part en poids ou en nombre de réceptions. */
  readonly qualitySlices = computed<DonutSlice[]>(() => {
    const q = this.data()?.quality;
    if (!q) return [];
    const lots = this.qualityMetric() === 'lots';
    return q.items.filter((i) => i.lots > 0).map((i) => ({
      key: i.quality, label: i.label, value: lots ? i.lots : i.tonnes, percent: lots ? i.lotsPercent : i.percent,
      color: QUALITY_COLORS[i.quality],
      details: [lots ? `${fmtTonnes(i.tonnes)} t` : `${i.lots} réception${i.lots > 1 ? 's' : ''}`],
    }));
  });
  /** Écart du taux de réalisation avec la période précédente (points). */
  readonly rateDelta = computed(() => {
    const c = this.data()?.collectes;
    return c && c.completionRatePercent !== null && c.previousCompletionRatePercent !== null
      ? Math.round((c.completionRatePercent - c.previousCompletionRatePercent) * 10) / 10 : null;
  });
  readonly hasPreviousQuality = computed(() => (this.data()?.quality.previousTotalLots ?? 0) > 0);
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

  readonly insights = computed(() => [...(this.data()?.insights ?? [])]
    .sort((a, b) => SEVERITY_ORDER[a.severity] - SEVERITY_ORDER[b.severity]));

  readonly exportName = computed(() => {
    const d = this.data();
    return d ? `${d.period.from}_${d.period.to}` : '';
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.subscription?.unsubscribe());
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    const query: StatsQuery = { period: this.period(), granularity: this.granularity(), millId: this.millId() };
    if (query.period === 'custom') {
      if (!this.customFrom() || !this.customTo()) return;
      if (this.customTo() < this.customFrom()) {
        this.error.set('La date de fin doit être postérieure ou égale à la date de début.');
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
    const row = this.data()?.orchards.ranking.find((o) => o.orchardId === slice.key);
    if (row) this.selectedOrchard.set(row);
  }

  @HostListener('document:keydown.escape')
  closeOrchard(): void {
    this.selectedOrchard.set(null);
  }

  /** Rapport complet des filtres courants (CSV « ; », UTF-8, lisible dans Excel). */
  exportReport(): void {
    const d = this.data();
    if (!d) return;
    const rows: (string | number)[][] = [];
    const section = (title: string, header: string[]) => { rows.push([], [title], header); };
    rows.push(['Rapport OliveConnect — Statistiques & Analyses']);
    rows.push(['Période', `${d.period.from} → ${d.period.to}`], ['Comparaison', `${d.period.previousFrom} → ${d.period.previousTo}`]);
    rows.push(['Pressoir', this.selectedMillName() ?? 'Tous les pressoirs'], ['Granularité', this.granularityLabel(d.period.granularity)]);
    rows.push(['Généré le', d.period.generatedAt], ['Données mises à jour le', d.period.dataUpdatedAt ?? '']);

    section('Indicateurs', ['Indicateur', 'Valeur', 'Total', 'Période précédente', 'Évolution (%)']);
    const k = d.kpis;
    ([['Production récoltée (t)', k.harvested], ['Quantité collectée (t)', k.collected], ['Réceptionné au pressoir (t)', k.received],
      ['Collectes terminées', k.collectes], ['Vergers actifs', k.orchards]] as [string, Kpi][])
      .forEach(([label, kpi]) => rows.push([label, num(kpi.value), num(kpi.total), num(kpi.previous), num(kpi.variationPercent)]));

    section('Activité par période', ['Début', 'Fin', 'Récolté (t)', 'Collecté (t)', 'Réceptionné (t)', 'Collectes terminées',
      'Récolté préc. (t)', 'Collecté préc. (t)', 'Réceptionné préc. (t)', 'Collectes terminées préc.']);
    d.activity.forEach((p) => rows.push([p.from, p.to, num(p.harvestedTonnes), num(p.collectedTonnes), num(p.receivedTonnes),
      p.completedCollectes, num(p.previousHarvestedTonnes), num(p.previousCollectedTonnes), num(p.previousReceivedTonnes),
      num(p.previousCompletedCollectes)]));

    section('Production récoltée par verger', ['Rang', 'Verger', 'Agriculteur', 'Région', 'Récolté (t)', 'Estimé (t)', 'Collectes',
      'Terminées', 'Contribution (%)', 'Évolution (%)', 'Statut']);
    d.orchards.ranking.forEach((o, i) => rows.push([i + 1, o.name ?? '', o.farmerName ?? '', o.region ?? '', num(o.harvestedTonnes),
      num(o.estimatedTonnes), o.collectes, o.completedCollectes, num(o.contributionPercent), num(o.variationPercent),
      o.status === 'ACTIVE' ? 'Actif' : 'Sans activité']));

    section('Pressoirs', ['Pressoir', 'Collectes destinées', 'Réceptions', 'Refusées', 'Reçu (t)', 'Refusé (t)', 'Capacité période (t)',
      'Charge (%)', 'Restant (t)', 'Capacité disponible déclarée (t)', 'Acidité moyenne (%)']);
    d.pressoirs.items.forEach((p) => rows.push([p.name, p.collectes, p.receipts, p.refusedReceipts, num(p.receivedTonnes),
      num(p.refusedTonnes), num(p.capacityTonnes), num(p.loadPercent), num(p.remainingTonnes), num(p.availableTonnes),
      num(p.averageAcidity)]));

    section('Qualité', ['Qualité', 'Réceptions', 'Tonnes', 'Part en poids (%)', 'Part en nombre (%)', 'Part en poids préc. (%)',
      'Part en nombre préc. (%)']);
    d.quality.items.forEach((q) => rows.push([q.label, q.lots, num(q.tonnes), num(q.percent), num(q.lotsPercent),
      num(q.previousPercent), num(q.previousLotsPercent)]));
    rows.push(['Part excellente + bonne en poids (%)', '', '', num(d.quality.goodSharePercent), '', num(d.quality.previousGoodSharePercent)]);

    section('Collectes', ['Total', 'Terminées', 'En cours', 'Planifiées', 'Annulées', 'En retard', 'Taux de réalisation (%)',
      'Taux préc. (%)', 'Durée moyenne (min)', 'Durées mesurées', 'Quantité collectée (t)', 'Terminées sans quantité']);
    const c = d.collectes;
    rows.push([c.total, c.completed, c.inProgress, c.planned, c.cancelled, c.overdue, num(c.completionRatePercent),
      num(c.previousCompletionRatePercent), num(c.averageDurationMinutes), c.measuredDurations, num(c.collectedTonnes),
      c.completedWithoutQuantity]);
    rows.push([], ['Début', 'Fin', 'Terminées', 'En cours', 'Planifiées', 'Annulées']);
    c.buckets.forEach((b) => rows.push([b.from, b.to, b.completed, b.inProgress, b.planned, b.cancelled]));

    section('Insights', ['Type', 'Titre', 'Description', 'Valeur']);
    d.insights.forEach((i) => rows.push([SEVERITY_LABELS[i.severity], i.title, i.message, i.value ?? '']));

    downloadCsv(`rapport-statistiques-${this.exportName()}.csv`, rows);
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
    return value ? new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';
  }

  granularityLabel(value: HarvestGranularity): string {
    return { DAY: 'Jour', WEEK: 'Semaine', MONTH: 'Mois' }[value];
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
    return value === null ? 'Non mesurée' : fmtAcidity(value);
  }

  attentionText(items: { label: string; lots: number; percent: number }[]): string {
    return items.map((a) => `${a.label} : ${a.lots} réception${a.lots > 1 ? 's' : ''} (${fmtPercent(a.percent)})`).join(' · ');
  }

  insightTrack(insight: Insight): string {
    return insight.code + insight.title + (insight.value ?? '');
  }

  /* ----- Utilitaires ----- */

  private card(key: string, label: string, hint: string, kpi: Kpi, value: string, unit: string | null, sub: string | null): KpiCard {
    const v = kpi.variationPercent;
    const previous = kpi.previous === null ? '' : unit === 't' ? this.t(kpi.previous) : fmtInt(kpi.previous);
    const trend: KpiCard['trend'] = v !== null && kpi.previous !== null
      ? { text: fmtSigned(v), direction: trendDirection(v), good: v === 0 ? null : v > 0, title: `Période précédente : ${previous}` }
      : { text: 'Non comparable', direction: 'na', good: null,
          title: kpi.value === null ? 'Donnée non renseignée sur la période' : 'Donnée non renseignée sur la période précédente' };
    return { key, label, hint, value, unit, sub, coverage: kpi.coverage, trend, spark: this.spark(kpi.sparkline) };
  }

  private tonnesValue(value: number | null): string {
    return value === null ? 'Non renseignée' : fmtTonnes(value);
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
    if (error.status === 0) return 'Serveur injoignable. Vérifiez que le backend est démarré.';
    if (error.status === 401) return 'Session expirée : reconnectez-vous.';
    if (error.status === 403) return 'Accès réservé aux administrateurs.';
    if ((error.status === 422 || error.status === 400) && typeof error.error?.error === 'string') return error.error.error;
    return 'Impossible de charger les statistiques.';
  }
}
