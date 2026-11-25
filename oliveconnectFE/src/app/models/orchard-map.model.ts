import { HarvestRequestStatus } from './harvest-request.model';
import { MaturityStatus, OrchardStatus } from './orchard.model';

export interface OrchardMapItem {
  id: string;
  farmerId: string;
  orchardName: string;
  farmerName: string;
  area: number;
  oliveVarieties: string;
  maturityStatus: MaturityStatus;
  orchardStatus: OrchardStatus;
  harvestStatus: HarvestRequestStatus | null;
  latitude: number | null;
  longitude: number | null;
  urgentAlert: boolean;
  alerts: string[];
}

export interface OrchardMapStatistics {
  totalOrchards: number;
  pendingHarvestCount: number;
  optimalMaturityCount: number;
  urgentAlertCount: number;
}

export interface OrchardMapSearchFilters {
  query?: string;
  farmerId?: string;
  variety?: string;
  maturityStatus?: MaturityStatus;
  harvestStatus?: HarvestRequestStatus;
  urgentAlert?: boolean;
}
