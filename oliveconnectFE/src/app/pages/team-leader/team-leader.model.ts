export type FieldTourStatus = 'PENDING' | 'IN_PROGRESS' | 'SUSPENDED' | 'COMPLETED' | 'INCIDENT';
export type OrchardStatus = 'TO_HARVEST' | 'IN_PROGRESS' | 'PARTIAL' | 'HARVESTED' | 'INCIDENT';
export type Maturity = 'Faible' | 'Moyenne' | 'Optimale' | 'Avancée' | 'Non renseignée';
export type Availability = 'Disponible' | 'Affecté' | 'Indisponible';
export type Presence = 'PRESENT' | 'ABSENT' | 'UNKNOWN';
export type AlertType =
  | 'Conditions météorologiques défavorables'
  | 'Pluie'
  | 'Panne d’équipement'
  | 'Manque de main-d’œuvre'
  | 'Problème de maturité'
  | 'Problème d’accès au verger';
export type AlertPriority = 'Basse' | 'Moyenne' | 'Haute';
export type AlertState = 'Nouvelle' | 'Transmise' | 'En traitement' | 'Résolue';
export type DataSource = 'demo' | 'api';
export type TourAction = 'start' | 'pause' | 'resume' | 'complete';

export interface FieldOrchard {
  id: string;
  name: string;
  farmer: string;
  location: string;
  areaHa: number;
  variety: string;
  maturity: Maturity;
  estimatedKg: number;
  harvestedKg: number;
  status: OrchardStatus;
  tourId: string;
  lat: number;
  lng: number;
}

export interface CollectionPoint {
  id: string;
  name: string;
  lat: number;
  lng: number;
}

export interface FieldTour {
  id: string;
  reference: string;
  /** ISO datetime de début prévu. */
  startsAt: string;
  orchardIds: string[];
  status: FieldTourStatus;
  dailyTargetKg: number;
  /** Chef d'équipe auquel la tournée est affectée. */
  assignedTo: string;
}

export interface CrewMember {
  id: string;
  firstName: string;
  lastName: string;
  role: string;
  availability: Availability;
  presence: Presence;
  hoursWorked: number;
  tourId: string;
  issue?: string;
}

export interface FieldAlert {
  id: string;
  type: AlertType;
  orchardId: string;
  at: string;
  description: string;
  priority: AlertPriority;
  state: AlertState;
}

export interface HarvestOperation {
  id: string;
  at: string;
  tourId: string;
  tourRef: string;
  orchardId: string;
  orchardName: string;
  quantityKg: number;
  workers: number;
  equipment: string[];
  observations: string;
  statusAfter: OrchardStatus;
  author: string;
}

export interface TlNotification {
  id: string;
  kind: 'tour-assigned' | 'tour-changed' | 'tour-cancelled' | 'alert' | 'priority' | 'receipt';
  title: string;
  message: string;
  at: string;
  read: boolean;
}

export interface TeamLeaderDataset {
  orchards: FieldOrchard[];
  tours: FieldTour[];
  crew: CrewMember[];
  alerts: FieldAlert[];
  operations: HarvestOperation[];
  notifications: TlNotification[];
  collectionPoints: CollectionPoint[];
}

export interface HarvestFormValue {
  orchardId: string;
  at: string;
  quantityKg: number;
  workers: number;
  equipment: string[];
  observations: string;
  statusAfter: OrchardStatus;
}

export interface AlertFormValue {
  type: AlertType;
  orchardId: string;
  description: string;
  priority: AlertPriority;
  flagOrchard: boolean;
}

export const TOUR_STATUS_LABEL: Record<FieldTourStatus, string> = {
  PENDING: 'En attente',
  IN_PROGRESS: 'En cours',
  SUSPENDED: 'Suspendue',
  COMPLETED: 'Terminée',
  INCIDENT: 'Problème signalé',
};

export const ORCHARD_STATUS_LABEL: Record<OrchardStatus, string> = {
  TO_HARVEST: 'À récolter',
  IN_PROGRESS: 'En cours de récolte',
  PARTIAL: 'Récolté partiellement',
  HARVESTED: 'Récolté',
  INCIDENT: 'Problème signalé',
};

/** Couleur sémantique partagée (pastilles, marqueurs). */
export const STATUS_TONE: Record<FieldTourStatus | OrchardStatus, string> = {
  PENDING: 'grey',
  TO_HARVEST: 'grey',
  IN_PROGRESS: 'blue',
  SUSPENDED: 'orange',
  PARTIAL: 'orange',
  COMPLETED: 'green',
  HARVESTED: 'green',
  INCIDENT: 'red',
};

export const ALERT_TYPES: AlertType[] = [
  'Conditions météorologiques défavorables',
  'Pluie',
  'Panne d’équipement',
  'Manque de main-d’œuvre',
  'Problème de maturité',
  'Problème d’accès au verger',
];

export const EQUIPMENTS = ['Peignes vibrants', 'Filets de récolte', 'Gaules', 'Échelles', 'Caisses ajourées', 'Bâches', 'Tracteur', 'Benne'];

/** Transitions autorisées pour une tournée. */
export const TOUR_TRANSITIONS: Record<TourAction, { from: FieldTourStatus[]; to: FieldTourStatus }> = {
  start: { from: ['PENDING'], to: 'IN_PROGRESS' },
  pause: { from: ['IN_PROGRESS'], to: 'SUSPENDED' },
  resume: { from: ['SUSPENDED', 'INCIDENT'], to: 'IN_PROGRESS' },
  complete: { from: ['IN_PROGRESS'], to: 'COMPLETED' },
};

export function progressOf(o: Pick<FieldOrchard, 'estimatedKg' | 'harvestedKg'>): number {
  return o.estimatedKg > 0 ? Math.min(100, Math.round((o.harvestedKg / o.estimatedKg) * 100)) : 0;
}
