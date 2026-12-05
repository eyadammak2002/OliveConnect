/**
 * Modèle de l'espace Chef d'équipe, construit uniquement à partir des données de l'API :
 * - tournées et étapes : GET /api/tours/my ;
 * - détails des vergers : GET /api/orchards/map ;
 * - incidents transmis : notifications de type FIELD_INCIDENT_SENT.
 */
import { translate } from '../../i18n/i18n.service';

export type FieldTourStatus = 'PENDING' | 'IN_PROGRESS' | 'COMPLETED';
export type OrchardStatus = 'TO_HARVEST' | 'IN_PROGRESS' | 'PARTIAL' | 'HARVESTED';
export type Maturity = 'Faible' | 'Optimale' | 'Avancée' | 'Non renseignée';
export type AlertType =
  | 'Conditions météorologiques défavorables'
  | 'Pluie'
  | 'Panne d’équipement'
  | 'Manque de main-d’œuvre'
  | 'Problème de maturité'
  | 'Problème d’accès au verger';
export type AlertPriority = 'LOW' | 'MEDIUM' | 'HIGH';
export type TourAction = 'start' | 'complete';
export type ResourceKind = 'WORKER' | 'TRACTOR' | 'BENNE' | 'EQUIPMENT' | 'PRESSOIR';

/** Une étape de tournée = une demande de récolte sur un verger. */
export interface FieldOrchard {
  /** Identifiant de la demande (étape de la tournée). */
  id: string;
  orchardId: string;
  name: string;
  farmer: string;
  areaHa: number | null;
  variety: string;
  maturity: Maturity;
  estimatedKg: number;
  harvestedKg: number;
  status: OrchardStatus;
  tourId: string;
  lat: number;
  lng: number;
}

/** Conservé pour la carte (aucun point de collecte n'est fourni par l'API pour l'instant). */
export interface CollectionPoint {
  id: string;
  name: string;
  lat: number;
  lng: number;
}

export interface TourResource {
  id: string;
  name: string;
  kind: ResourceKind;
}

export interface FieldTour {
  id: string;
  reference: string;
  startsAt: string;
  updatedAt: string;
  orchardIds: string[];
  status: FieldTourStatus;
  dailyTargetKg: number;
  /** Quantité déclarée à la clôture (null tant que la tournée n'est pas terminée). */
  closedKg: number | null;
  pressoirName: string | null;
  resources: TourResource[];
  notes: string | null;
}

/** Incident transmis au responsable de collecte (lu depuis les notifications). */
export interface FieldAlert {
  id: string;
  type: string;
  message: string;
  at: string;
  tourId: string | null;
}

/** Quantité enregistrée sur une étape (historique). */
export interface HarvestRecord {
  id: string;
  at: string;
  tourId: string;
  tourRef: string;
  orchardName: string;
  farmer: string;
  quantityKg: number;
  estimatedKg: number;
  status: OrchardStatus;
}

export interface HarvestFormValue {
  orchardId: string;
  /** Quantité ajoutée lors de cette saisie (kg). */
  quantityKg: number;
  statusAfter: 'PARTIAL' | 'HARVESTED';
}

export interface AlertFormValue {
  type: AlertType;
  /** Étape (demande) concernée, facultative. */
  orchardId: string;
  tourId: string;
  description: string;
  priority: AlertPriority;
}

/** Libellés traduits (getters : suivent la langue active). */
export const TOUR_STATUS_LABEL: Record<FieldTourStatus, string> = {
  get PENDING() { return translate('tl.tourStatus.PENDING'); },
  get IN_PROGRESS() { return translate('tl.tourStatus.IN_PROGRESS'); },
  get COMPLETED() { return translate('tl.tourStatus.COMPLETED'); },
};

export const ORCHARD_STATUS_LABEL: Record<OrchardStatus, string> = {
  get TO_HARVEST() { return translate('tl.orchardStatus.TO_HARVEST'); },
  get IN_PROGRESS() { return translate('tl.orchardStatus.IN_PROGRESS'); },
  get PARTIAL() { return translate('tl.orchardStatus.PARTIAL'); },
  get HARVESTED() { return translate('tl.orchardStatus.HARVESTED'); },
};

export const PRIORITY_LABEL: Record<AlertPriority, string> = {
  get LOW() { return translate('tl.priority.LOW'); },
  get MEDIUM() { return translate('tl.priority.MEDIUM'); },
  get HIGH() { return translate('tl.priority.HIGH'); },
};

export const RESOURCE_LABEL: Record<ResourceKind, string> = {
  get WORKER() { return translate('tl.resource.WORKER'); },
  get TRACTOR() { return translate('tl.resource.TRACTOR'); },
  get BENNE() { return translate('tl.resource.BENNE'); },
  get EQUIPMENT() { return translate('tl.resource.EQUIPMENT'); },
  get PRESSOIR() { return translate('tl.resource.PRESSOIR'); },
};

/** Couleur sémantique partagée (pastilles, marqueurs). */
export const STATUS_TONE: Record<FieldTourStatus | OrchardStatus, string> = {
  PENDING: 'grey',
  TO_HARVEST: 'grey',
  IN_PROGRESS: 'blue',
  PARTIAL: 'orange',
  COMPLETED: 'green',
  HARVESTED: 'green',
};

export const ALERT_TYPES: AlertType[] = [
  'Conditions météorologiques défavorables',
  'Pluie',
  'Panne d’équipement',
  'Manque de main-d’œuvre',
  'Problème de maturité',
  'Problème d’accès au verger',
];

/** Transitions autorisées par l'API (PATCH /start et /complete). */
export const TOUR_TRANSITIONS: Record<TourAction, { from: FieldTourStatus[]; to: FieldTourStatus }> = {
  start: { from: ['PENDING'], to: 'IN_PROGRESS' },
  complete: { from: ['IN_PROGRESS'], to: 'COMPLETED' },
};

export function progressOf(o: Pick<FieldOrchard, 'estimatedKg' | 'harvestedKg'>): number {
  return o.estimatedKg > 0 ? Math.min(100, Math.round((o.harvestedKg / o.estimatedKg) * 100)) : 0;
}
