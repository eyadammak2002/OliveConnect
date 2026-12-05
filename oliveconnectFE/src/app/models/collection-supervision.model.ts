import { HarvestGranularity } from './harvest-monitoring.model';
import { TourStatus } from './tour.model';

/** Réponse de GET /api/collection-supervision (quantités en kg, une collecte = une tournée). */
export type CollectionStatus = Exclude<TourStatus, 'CANCELLED'>;

export interface CollectionKpi {
  inProgressCount: number;
  completedCount: number;
  plannedCount: number;
  collectedKg: number;
  /** Entre le démarrage et la clôture enregistrés ; null si aucune mesure. */
  averageDurationMinutes: number | null;
  measuredDurations: number;
  /** Période précédente de même durée ; null si aucune donnée à comparer. */
  previousCompletedCount: number | null;
  previousCollectedKg: number | null;
}

export interface CollectionPoint {
  tourId: string;
  requestId: string | null;
  orchardId: string | null;
  orchardName: string | null;
  farmerName: string | null;
  region: string | null;
  latitude: number | null;
  longitude: number | null;
  status: CollectionStatus;
  scheduledDate: string | null;
  teamLeaderName: string | null;
  pressoirName: string | null;
  estimatedKg: number | null;
  collectedKg: number | null;
  /** Tracteurs et bennes affectés à la tournée (sans position GPS). */
  vehicles: CollectionVehicle[];
}

export interface CollectionVehicle {
  category: 'TRACTOR' | 'BENNE';
  name: string;
}

export interface CollectionShare {
  key: string;
  /** null quand la donnée n'est pas renseignée (verger sans nom, région inconnue). */
  label: string | null;
  value: number;
  percent: number;
}

export interface CollectionDistribution {
  totalKg: number;
  unallocatedKg: number;
  byOrchard: CollectionShare[];
  byRegion: CollectionShare[];
  /** Nombre de collectes par statut. */
  byStatus: CollectionShare[];
}

export interface CollectionPeriod {
  /** YYYY-MM-DD inclus. */
  start: string;
  /** YYYY-MM-DD exclu. */
  end: string;
  collectedKg: number;
  completedCount: number;
}

export interface CollectionOperation {
  tourId: string;
  status: TourStatus;
  orchardNames: string[];
  teamLeaderName: string | null;
  pressoirName: string | null;
  scheduledDate: string | null;
  occurredAt: string | null;
  quantityKg: number | null;
}

export interface CollectionSupervision {
  from: string;
  to: string;
  upcomingTo: string;
  granularity: HarvestGranularity;
  summary: CollectionKpi;
  points: CollectionPoint[];
  distribution: CollectionDistribution;
  evolution: CollectionPeriod[];
  recentOperations: CollectionOperation[];
}
