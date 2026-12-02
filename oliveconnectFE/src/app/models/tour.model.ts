import { HarvestRequest, HarvestRequestType } from './harvest-request.model';

export type TourStatus = 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';
export type ResourceCategory = 'TEAM_LEADER' | 'BENNE' | 'TRACTOR' | 'WORKER' | 'EQUIPMENT';

export interface TourStop {
  requestId: string;
  orchardId: string;
  orchardName: string | null;
  farmerName: string | null;
  latitude: number | null;
  longitude: number | null;
  estimatedQuantity: number | null;
  harvestedQuantity: number | null;
  status: string | null;
  stopOrder: number;
}

export interface ResourceSnapshot {
  resourceId: string;
  nameOrMatricule: string | null;
  category: Exclude<ResourceCategory, 'TEAM_LEADER'> | 'PRESSOIR';
}

export interface Tour {
  id: string;
  scheduledDate: string;
  status: TourStatus;
  teamLeaderId: string;
  teamLeaderName: string;
  createdByManagerId: string;
  harvestRequestIds: string[];
  harvestRequests: HarvestRequest[];
  tractorId: string | null;
  tractorIds: string[];
  benneIds: string[];
  workerIds: string[];
  equipmentIds: string[];
  pressoirId: string | null;
  pressoirName: string | null;
  stops: TourStop[];
  assignedResources: ResourceSnapshot[];
  resourcesSummary: string | null;
  /** Total déclaré à la clôture par le chef d'équipe. */
  harvestedQuantityKg: number | null;
  /** Quantité récoltée selon la règle commune du serveur (saisies par verger, sinon total de clôture) : à afficher. */
  harvestedKg: number | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TeamLeader {
  id: string;
  fullName: string;
}

/** Corps de POST /api/tours et PUT /api/tours/{id}. L'ordre de harvestRequestIds = ordre des étapes. */
export interface TourSubmission {
  harvestRequestIds: string[];
  scheduledDate: string;
  teamLeaderId: string;
  pressoirId: string;
  tractorIds: string[];
  benneIds: string[];
  workerIds: string[];
  equipmentIds: string[];
  rainWarningAcknowledged: boolean;
  resourcesSummary: string | null;
  notes: string | null;
}

/** GET /api/tours/calendar-summary?month=YYYY-MM */
export interface CalendarDaySummary {
  date: string;
  toursCount: number;
  rainProbability: number;
  isRainWarning: boolean;
  weatherAvailable: boolean;
  weatherCondition: string | null;
  availableBennesCount: number;
  availableTractorsCount: number;
  availableTeamLeadersCount: number;
  isPast: boolean;
  isBlocked: boolean;
}

export interface PlanningRequest {
  requestId: string;
  farmerId: string;
  farmerName: string | null;
  orchardId: string;
  orchardName: string | null;
  requestType: HarvestRequestType;
  preferredDate: string | null;
  estimatedQuantityKg: number | null;
  urgencyReason: string | null;
  latitude: number | null;
  longitude: number | null;
}

export interface AvailableResource {
  id: string;
  name: string | null;
  category: ResourceCategory;
  details: string | null;
  capacityKg: number | null;
  quantity: number | null;
}

export interface PressoirCapacity {
  pressoirId: string;
  pressoirName: string;
  dailyCapacityKg: number;
  remainingCapacityKg: number;
  latitude: number | null;
  longitude: number | null;
}

export interface DayWeather {
  available: boolean;
  rainProbability: number;
  isRainWarning: boolean;
  weatherCondition: string | null;
  precipitationMm: number | null;
  threshold: number;
}

/** GET /api/tours/planning-context?date=YYYY-MM-DD */
export interface PlanningContext {
  date: string;
  summary: CalendarDaySummary;
  requests: PlanningRequest[];
  resources: Partial<Record<ResourceCategory, AvailableResource[]>>;
  pressoirs: PressoirCapacity[];
  weather: DayWeather;
}

export interface RouteStop {
  stopOrder: number;
  requestId: string;
  orchardId: string;
  orchardName: string | null;
  farmerName: string | null;
  latitude: number | null;
  longitude: number | null;
  estimatedQuantityKg: number | null;
  distanceToNextKm: number | null;
}

/** POST /api/tours/optimize-route */
export interface OptimizedRoute {
  stops: RouteStop[];
  pressoirId: string;
  pressoirName: string;
  pressoirLatitude: number | null;
  pressoirLongitude: number | null;
  totalDistanceKm: number;
  unlocatedRequestIds: string[];
}
