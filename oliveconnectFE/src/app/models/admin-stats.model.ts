import { HarvestGranularity } from './harvest-monitoring.model';
import { TourStatus } from './tour.model';

/** Réponse de GET /api/admin/stats. Quantités en tonnes ; null = non comparable / non mesuré. */
export type StatsPeriodParam = 'week' | 'month' | 'season' | 'year' | 'custom';
export type StatsPeriodType = 'WEEK' | 'MONTH' | 'SEASON' | 'YEAR' | 'LAST_30_DAYS' | 'CUSTOM';
export type ReceiptQuality = 'EXCELLENT' | 'GOOD' | 'AVERAGE' | 'POOR';
export type InsightSeverity = 'SUCCESS' | 'INFO' | 'WARNING' | 'CRITICAL';
export type ActivityStatus = 'ACTIVE' | 'INACTIVE';

export interface StatsQuery {
  period: StatsPeriodParam;
  from?: string;
  to?: string;
  granularity?: HarvestGranularity | null;
  millId?: string | null;
}

export interface StatsPeriod {
  type: StatsPeriodType;
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  granularity: HarvestGranularity;
  generatedAt: string;
  dataUpdatedAt: string | null;
}

export interface MillOption {
  id: string;
  name: string;
  active: boolean;
}

export interface StatsFilters {
  millId: string | null;
  mills: MillOption[];
}

export interface Kpi {
  /** null : donnée non renseignée (jamais assimilée à 0). */
  value: number | null;
  total: number | null;
  previous: number | null;
  variationPercent: number | null;
  sparkline: (number | null)[];
  /** Indication de complétude (ex. collectes terminées sans quantité déclarée). */
  coverage: string | null;
}

/** Récolté (enregistré sur le terrain par le chef d'équipe) et réceptionné (poids reçu au pressoir) : deux mesures distinctes. */
export interface Kpis {
  harvested: Kpi;
  received: Kpi;
  collectes: Kpi;
  orchards: Kpi;
}

export interface ActivityPoint {
  from: string;
  to: string;
  harvestedTonnes: number | null;
  receivedTonnes: number;
  completedCollectes: number;
  previousHarvestedTonnes: number | null;
  previousReceivedTonnes: number | null;
  previousCompletedCollectes: number | null;
}

export interface OrchardRank {
  orchardId: string;
  name: string | null;
  farmerName: string | null;
  region: string | null;
  harvestedTonnes: number | null;
  estimatedTonnes: number | null;
  collectes: number;
  completedCollectes: number;
  contributionPercent: number | null;
  previousHarvestedTonnes: number | null;
  variationPercent: number | null;
  lastCollecteDay: string | null;
  status: ActivityStatus;
}

export interface OrchardsStats {
  totalTonnes: number | null;
  totalOrchards: number;
  activeOrchards: number;
  orchardsWithHarvest: number;
  ranking: OrchardRank[];
}

export interface PressoirStats {
  id: string;
  name: string;
  active: boolean;
  collectes: number;
  receipts: number;
  refusedReceipts: number;
  receivedTonnes: number;
  refusedTonnes: number;
  /** Capacité journalière × jours de la période. */
  capacityTonnes: number;
  /** Poids reçu / capacité de la période. */
  loadPercent: number | null;
  remainingTonnes: number | null;
  dailyCapacityTonnes: number;
  /** Capacité disponible déclarée par le pressoir (valeur actuelle). */
  availableTonnes: number;
  capacityUpdatedAt: string | null;
  averageAcidity: number | null;
}

export interface PressoirsStats {
  items: PressoirStats[];
  totalCapacityTonnes: number;
  totalReceivedTonnes: number;
  averageLoadPercent: number | null;
  mostLoadedId: string | null;
  mostAvailableId: string | null;
}

export interface QualityShare {
  quality: ReceiptQuality;
  label: string;
  lots: number;
  tonnes: number;
  /** Part en poids. */
  percent: number;
  /** Part en nombre de réceptions. */
  lotsPercent: number;
  previousLots: number | null;
  previousPercent: number | null;
  previousLotsPercent: number | null;
}

export interface QualityPoint {
  from: string;
  to: string;
  receivedTonnes: number;
  lots: number;
  goodSharePercent: number | null;
  averageAcidity: number | null;
}

export interface QualityStats {
  totalLots: number;
  previousTotalLots: number;
  totalTonnes: number;
  items: QualityShare[];
  dominant: ReceiptQuality | null;
  goodSharePercent: number | null;
  previousGoodSharePercent: number | null;
  averageAcidity: number | null;
  previousAverageAcidity: number | null;
  trend: QualityPoint[];
}

export interface CollecteBucket {
  from: string;
  to: string;
  completed: number;
  inProgress: number;
  planned: number;
  cancelled: number;
}

export interface CollecteItem {
  tourId: string;
  day: string;
  status: TourStatus;
  orchardNames: string[];
  teamLeaderName: string | null;
  pressoirName: string | null;
  /** Quantité récoltée de la collecte (null : non saisie). */
  harvestedTonnes: number | null;
  overdue: boolean;
}

export interface CollectesStats {
  completed: number;
  inProgress: number;
  planned: number;
  cancelled: number;
  total: number;
  overdue: number;
  completionRatePercent: number | null;
  previousCompleted: number | null;
  previousCompletionRatePercent: number | null;
  averageDurationMinutes: number | null;
  measuredDurations: number;
  /** Quantité récoltée des collectes non annulées (null : aucune saisie). */
  harvestedTonnes: number | null;
  completedWithoutQuantity: number;
  buckets: CollecteBucket[];
  items: CollecteItem[];
}

export interface Insight {
  code: string;
  severity: InsightSeverity;
  title: string;
  message: string;
  value: string | null;
  link: string | null;
}

export interface AdminStats {
  period: StatsPeriod;
  filters: StatsFilters;
  kpis: Kpis;
  activity: ActivityPoint[];
  orchards: OrchardsStats;
  pressoirs: PressoirsStats;
  quality: QualityStats;
  collectes: CollectesStats;
  insights: Insight[];
}
