export type HarvestRequestType = 'PLANNED' | 'URGENT';
export type HarvestRequestStatus = 'PENDING' | 'APPROVED' | 'SCHEDULED' | 'CANCELLED' | 'COMPLETED';

export interface HarvestRequest {
  id: string;
  orchardId: string;
  orchardName: string;
  requestType: HarvestRequestType;
  status: HarvestRequestStatus;
  preferredDate: string | null;
  estimatedQuantityKg: number;
  notes: string | null;
  urgencyReason: string | null;
  createdAt: string;
  updatedAt: string;
  tourId: string | null;
  scheduledDate: string | null;
  tourStatus: 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED' | null;
  rejectionReason: string | null;
  farmerId: string;
  farmerName: string;
}

export interface HarvestRequestSubmission {
  orchardId: string;
  requestType: HarvestRequestType;
  preferredDate: string | null;
  estimatedQuantityKg: number;
  notes: string | null;
  urgencyReason: string | null;
}
