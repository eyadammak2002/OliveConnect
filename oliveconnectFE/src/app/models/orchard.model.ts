export type OrchardStatus = 'ACTIVE' | 'INACTIVE' | 'HARVESTING';
export type MaturityStatus = 'UNKNOWN' | 'NOT_READY' | 'OPTIMAL' | 'URGENT';

export interface OliveVarietyOption {
  code: string;
  label: string;
}

export interface Orchard {
  id: string;
  farmerId: string;
  name: string;
  governorate: string;
  delegation: string;
  address: string;
  latitude: number | null;
  longitude: number | null;
  area: number;
  oliveVarieties: string;
  oliveTreeCount: number;
  orchardStatus: OrchardStatus;
  maturityStatus: MaturityStatus;
  createdAt: string;
  updatedAt: string;
}

export interface OrchardRequest {
  name: string;
  governorate: string;
  delegation: string;
  address: string;
  latitude: number | null;
  longitude: number | null;
  area: number;
  oliveVarieties: string[];
  oliveTreeCount: number;
  orchardStatus: OrchardStatus;
  maturityStatus: MaturityStatus;
}

export interface OrchardSummary {
  id: string;
  name: string;
  governorate: string;
  delegation: string;
  area: number;
  oliveTreeCount: number;
  orchardStatus: OrchardStatus;
  maturityStatus: MaturityStatus;
}

export interface FarmerDashboard {
  orchardCount: number;
  activeOrchardCount: number;
  harvestingOrchardCount: number;
  urgentOrchardCount: number;
  optimalOrchardCount: number;
  oliveTreeCount: number;
  totalArea: number;
  orchards: OrchardSummary[];
}