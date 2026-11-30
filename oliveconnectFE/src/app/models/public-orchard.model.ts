import { MaturityStatus } from './orchard.model';

export type PublicOrchardStatus = 'ACTIVE' | 'INACTIVE' | 'HARVESTING';

/** Vue publique d'un verger : aucune donnée personnelle de l'agriculteur. */
export interface PublicOrchard {
  name: string;
  governorate: string;
  delegation: string;
  area: number;
  oliveVarieties: string;
  oliveTreeCount: number;
  maturityStatus: MaturityStatus;
  orchardStatus: PublicOrchardStatus | null;
  /** Coordonnées arrondies (~1 km) : zone du verger, pas la position exacte. */
  approxLatitude: number | null;
  approxLongitude: number | null;
}

/** Chiffres clés publics, calculés par le backend à partir des données réelles. */
export interface PublicStats {
  orchardCount: number;
  millCount: number;
  varieties: string[];
  /** null tant qu'aucune réception n'est enregistrée sur la campagne en cours. */
  harvestedKgSeason: number | null;
  seasonStart: string;
}
