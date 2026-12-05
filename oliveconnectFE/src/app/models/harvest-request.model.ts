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
  /** Heure de début du créneau d'1 h (8 à 16). */
  preferredHour: number | null;
  /** Vrai quand le pressoir a validé la réception de la tournée qui a collecté la demande. */
  receiptValidated?: boolean;
}

export interface HarvestRequestSubmission {
  orchardId: string;
  requestType: HarvestRequestType;
  preferredDate: string | null;
  preferredHour: number | null;
  estimatedQuantityKg: number;
  notes: string | null;
  urgencyReason: string | null;
}

/** GET /api/harvest-requests/availability?month=YYYY-MM */
export interface DayAvailability {
  date: string;
  freeSlots: number;
  totalSlots: number;
  available: boolean;
}

/** GET /api/harvest-requests/day-schedule?date=YYYY-MM-DD */
export interface DaySlot {
  hour: number;
  label: string;
  free: boolean;
  past: boolean;
  mine: boolean;
  requestId: string | null;
  orchardName: string | null;
}
