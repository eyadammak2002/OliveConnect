import { HarvestRequest } from './harvest-request.model';

export type TourStatus = 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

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
  benneIds: string[];
  workerIds: string[];
  resourcesSummary: string | null;
  harvestedQuantityKg: number | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TeamLeader {
  id: string;
  fullName: string;
}

export interface TourSubmission {
  harvestRequestIds: string[];
  scheduledDate: string;
  teamLeaderId: string;
  tractorId: string | null;
  benneIds: string[];
  workerIds: string[];
  resourcesSummary: string | null;
  notes: string | null;
}