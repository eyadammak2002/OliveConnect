import {
  ActivityPoint, CollectesStats, Insight, OrchardsStats, PressoirsStats, QualityStats, ReceiptQuality, StatsFilters, StatsPeriod,
} from './admin-stats.model';
import { Role } from './user.model';

/** Réponse de GET /api/stats/me : statistiques limitées au périmètre du rôle connecté (section absente = null). */
export type StatsSection =
  | 'activity' | 'orchards' | 'orchardRanking' | 'collectes' | 'quality' | 'qualityTrend' | 'pressoirs'
  | 'requests' | 'resources' | 'receipts' | 'insights';
export type ActivitySeriesKey = 'harvested' | 'received' | 'completed';
export type KpiUnit = 'TONNES' | 'COUNT' | 'PERCENT';
export type HarvestRequestStatus = 'PENDING' | 'APPROVED' | 'SCHEDULED' | 'CANCELLED' | 'COMPLETED';
export type HarvestRequestType = 'PLANNED' | 'URGENT';
export type ResourceCategory = 'TRACTOR' | 'BENNE' | 'WORKER' | 'EQUIPMENT';
export type ReceiptStatus = 'RECEIVED' | 'VALIDATED' | 'REFUSED' | 'CLOSED';

export interface StatsScope {
  role: Role;
  roleLabel: string;
  subtitle: string;
  perimeter: string;
  sections: StatsSection[];
  /** Routes accessibles au rôle, par section (collectes, pressoirs, requests, resources, orchards, harvests, receipts…). */
  links: Record<string, string>;
}

export interface KpiCard {
  key: string;
  label: string;
  hint: string;
  unit: KpiUnit;
  value: number | null;
  total: number | null;
  previous: number | null;
  /** Variation relative en % ; écart en points pour l'unité PERCENT. */
  variation: number | null;
  sparkline: (number | null)[];
  coverage: string | null;
  sub: string | null;
  /** Sens favorable d'une hausse (null : neutre). */
  higherIsBetter: boolean | null;
  /** État actuel, sans période de comparaison. */
  snapshot: boolean;
}

export interface RequestStatusCount {
  status: HarvestRequestStatus;
  label: string;
  count: number;
  previousCount: number | null;
}

export interface RequestBucket {
  from: string;
  to: string;
  planned: number;
  urgent: number;
}

export interface RequestItem {
  id: string;
  submittedOn: string;
  orchardName: string | null;
  farmerName: string | null;
  type: HarvestRequestType;
  status: HarvestRequestStatus;
  preferredDate: string | null;
  estimatedTonnes: number | null;
  scheduledDay: string | null;
}

export interface RequestsStats {
  total: number;
  previousTotal: number | null;
  variationPercent: number | null;
  pending: number;
  urgent: number;
  estimatedTonnes: number | null;
  scheduledRatePercent: number | null;
  byStatus: RequestStatusCount[];
  buckets: RequestBucket[];
  items: RequestItem[];
}

export interface ResourceCategoryStats {
  category: ResourceCategory;
  label: string;
  total: number;
  available: number;
  inTour: number;
  maintenance: number;
  unavailable: number;
  usedInPeriod: number;
  assignments: number;
  utilisationPercent: number | null;
}

export interface ResourceUsage {
  id: string;
  name: string | null;
  category: ResourceCategory;
  status: string | null;
  collectes: number;
  completedCollectes: number;
  previousCollectes: number;
  lastUsedDay: string | null;
}

export interface ResourcesStats {
  total: number;
  available: number;
  inTour: number;
  maintenance: number;
  unavailable: number;
  lowStock: number;
  usedInPeriod: number;
  previousUsedInPeriod: number | null;
  categories: ResourceCategoryStats[];
  usage: ResourceUsage[];
}

export interface ReceiptItem {
  id: string;
  receivedAt: string | null;
  millId: string;
  pressoirName: string | null;
  benneReference: string | null;
  weightTonnes: number;
  quality: ReceiptQuality | null;
  acidityPercent: number | null;
  status: ReceiptStatus;
}

export interface ReceiptsStats {
  total: number;
  refused: number;
  refusedTonnes: number;
  items: ReceiptItem[];
}

export interface UserStats {
  scope: StatsScope;
  period: StatsPeriod;
  filters: StatsFilters | null;
  kpis: KpiCard[];
  activitySeries: ActivitySeriesKey[];
  activity: ActivityPoint[] | null;
  orchards: OrchardsStats | null;
  collectes: CollectesStats | null;
  quality: QualityStats | null;
  pressoirs: PressoirsStats | null;
  requests: RequestsStats | null;
  resources: ResourcesStats | null;
  receipts: ReceiptsStats | null;
  insights: Insight[];
}
