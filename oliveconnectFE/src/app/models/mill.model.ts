export type ReceiptQuality = 'EXCELLENT' | 'GOOD' | 'AVERAGE' | 'POOR';

export interface Mill {
  id: string;
  name: string;
  location: string;
  dailyCapacityKg: number;
  availableCapacityKg: number;
  capacityUpdatedAt: string | null;
  active: boolean;
  createdAt: string;
}

export interface MillRequest {
  name: string;
  location: string;
  dailyCapacityKg: number;
  active: boolean;
}

export interface MillDaySummary {
  date: string;
  receiptsCount: number;
  totalWeightKg: number;
  weightByQuality: Partial<Record<ReceiptQuality, number>>;
  dailyCapacityKg: number;
  availableCapacityKg: number;
}

export interface Receipt {
  id: string;
  millId: string;
  tourId: string | null;
  benneReference: string;
  weightKg: number;
  quality: ReceiptQuality;
  acidityPercent: number | null;
  notes: string | null;
  receivedBy: string | null;
  receivedAt: string;
}

export interface ReceiptRequest {
  millId: string;
  tourId: string | null;
  benneReference: string;
  weightKg: number;
  quality: ReceiptQuality;
  acidityPercent: number | null;
  notes: string | null;
}

export interface ReceivableBenne {
  id: string;
  reference: string;
  capacity: number | null;
  received: boolean;
}

export interface ReceivableTour {
  tourId: string;
  scheduledDate: string | null;
  status: string;
  teamLeaderName: string | null;
  harvestedQuantityKg: number | null;
  resourcesSummary: string | null;
  receivedWeightKg: number;
  bennes: ReceivableBenne[];
}
/** GET /api/mills/overview : un pressoir avec les tournées qui lui sont affectées. */
export interface PressoirTour {
  tourId: string;
  scheduledDate: string;
  teamLeaderName: string;
  estimatedKg: number;
  harvestedKg: number | null;
  receivedKg: number;
  benneFillRate: number | null;
  status: 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';
  received: boolean;
}

export interface PressoirOverview {
  id: string;
  name: string;
  location: string | null;
  dailyCapacityKg: number;
  availableCapacityKg: number;
  active: boolean;
  tours: PressoirTour[];
}

/** PATCH /api/tours/{id}/pressoir-reception */
export interface PressoirReceptionRequest {
  weightKg: number;
  quality: ReceiptQuality;
  acidityPercent: number | null;
  notes: string | null;
  availableCapacityKg: number | null;
}
