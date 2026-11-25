import { MaturityStatus } from './orchard.model';

export interface PublicOrchard {
  name: string;
  governorate: string;
  delegation: string;
  area: number;
  oliveVarieties: string;
  oliveTreeCount: number;
  maturityStatus: MaturityStatus;
}
