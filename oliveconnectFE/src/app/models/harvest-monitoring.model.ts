import { HarvestRequestStatus } from './harvest-request.model';
import { TourStatus } from './tour.model';

/** Réponse de GET /api/harvest-monitoring (quantités en kg). */
export type HarvestGranularity = 'DAY' | 'WEEK' | 'MONTH';

export interface HarvestSummary {
  inProgressCount: number;
  completedCount: number;
  plannedCount: number;
  totalHarvestedKg: number;
  /** Tournées clôturées sans saisie par verger : comptées dans le total, non réparties. */
  unallocatedKg: number;
  orchardsWithActivity: number;
  totalOrchards: number;
  /** Même période un an plus tôt ; null si aucune donnée à comparer. */
  previousCompletedCount: number | null;
  previousHarvestedKg: number | null;
}

export interface OrchardHarvestStop {
  tourId: string;
  requestId: string | null;
  scheduledDate: string | null;
  tourStatus: TourStatus;
  stopStatus: HarvestRequestStatus | null;
  teamLeaderName: string | null;
  estimatedKg: number | null;
  harvestedKg: number | null;
}

export interface OrchardHarvestProgress {
  orchardId: string;
  orchardName: string | null;
  farmerName: string | null;
  areaHa: number | null;
  harvestedKg: number;
  /** Somme des quantités estimées des demandes ; null si aucune. */
  targetKg: number | null;
  /** null quand aucun objectif n'existe ou qu'une récolte n'est pas ventilée. */
  progressPercent: number | null;
  status: TourStatus;
  hasUnallocatedTour: boolean;
  stops: OrchardHarvestStop[];
}

export interface HarvestShare {
  orchardId: string;
  orchardName: string | null;
  harvestedKg: number;
  percent: number;
}

export interface HarvestDistribution {
  totalKg: number;
  unallocatedKg: number;
  shares: HarvestShare[];
}

export interface HarvestPeriod {
  /** YYYY-MM-DD inclus. */
  start: string;
  /** YYYY-MM-DD exclu. */
  end: string;
  harvestedKg: number;
  toursCount: number;
  orchardsCount: number;
}

export interface HarvestOperation {
  tourId: string;
  status: TourStatus;
  orchardNames: string[];
  teamLeaderName: string | null;
  scheduledDate: string | null;
  occurredAt: string | null;
  quantityKg: number | null;
  allocatedByOrchard: boolean;
}

export interface HarvestMonitoring {
  from: string;
  to: string;
  granularity: HarvestGranularity;
  summary: HarvestSummary;
  orchards: OrchardHarvestProgress[];
  distribution: HarvestDistribution;
  evolution: HarvestPeriod[];
  recentOperations: HarvestOperation[];
}
