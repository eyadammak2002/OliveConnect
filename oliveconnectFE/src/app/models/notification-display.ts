/**
 * Présentation des notifications et des événements métier selon leur `type` (renvoyé par l'API) :
 * catégorie visuelle, libellé du badge, icône et page de destination selon le rôle connecté.
 * Un type inconnu retombe sur la catégorie « default », sans lien.
 */

import { hasKey, lang, translate } from '../i18n/i18n.service';

export type NotificationCategory = 'harvest' | 'tour' | 'alert' | 'pressoir' | 'registration' | 'cancelled' | 'default';

const LABELS: Record<string, string> = {
  // Demandes de récolte
  HARVEST_REQUEST_CREATED: 'Nouvelle demande',
  HARVEST_REQUEST_UPDATED: 'Demande modifiée',
  HARVEST_REQUEST_CANCELLED: 'Demande annulée',
  HARVEST_REQUEST_APPROVED: 'Demande validée',
  HARVEST_REQUEST_REJECTED: 'Demande refusée',
  HARVEST_REQUEST_SCHEDULED: 'Demande planifiée',
  HARVEST_REQUEST_UNSCHEDULED: 'Demande à replanifier',
  HARVEST_REQUEST_IN_PROGRESS: 'Récolte en cours',
  HARVEST_REQUEST_COMPLETED: 'Récolte terminée',
  HARVEST_REQUEST_TOUR_CHANGED: 'Planification modifiée',
  HARVEST_REQUEST_STATUS_CHANGED: 'Statut de demande',
  // Tournées
  TOUR_PLANNED: 'Tournée planifiée',
  TOUR_ASSIGNED: 'Tournée assignée',
  TOUR_PLANNED_LOGISTICS: 'Ressources à préparer',
  TOUR_PLANNED_MILL: 'Livraison attendue',
  TOUR_UPDATED: 'Tournée modifiée',
  TOUR_RESCHEDULED: 'Livraison reportée',
  TOUR_RESOURCES_CHANGED: 'Ressources modifiées',
  TOUR_CANCELLED: 'Tournée annulée',
  TOUR_STARTED: 'Tournée démarrée',
  TOUR_STATUS_CHANGED: 'Statut de tournée',
  TOUR_DELAYED: 'Retard de collecte',
  TOUR_STOP_HARVESTED: 'Verger récolté',
  TOUR_HARVESTED: 'Récolte terminée',
  TOUR_COMPLETED: 'Tournée terminée',
  TOUR_RECEIVED: 'Réception pressoir',
  HARVEST_QUANTITY_UPDATED: 'Quantité récoltée',
  ORCHARD_HARVEST_COMPLETED: 'Verger terminé',
  ORCHARD_HARVEST_REOPENED: 'Verger rouvert',
  // Vergers
  ORCHARD_CREATED: 'Nouveau verger',
  ORCHARD_UPDATED: 'Verger modifié',
  ORCHARD_DELETED: 'Verger supprimé',
  ORCHARD_MATURITY_CHANGED: 'Maturité',
  ORCHARD_STATUS_CHANGED: 'État du verger',
  ORCHARD_ALERT: 'Alerte maladie',
  DIAGNOSIS_ALERT: 'Alerte maladie',
  // Incidents
  FIELD_INCIDENT: 'Incident terrain',
  FIELD_INCIDENT_SENT: 'Incident transmis',
  FIELD_INCIDENT_FARMER: 'Incident sur votre verger',
  INCIDENT_REPORTED: 'Incident signalé',
  INCIDENT_UPDATED: 'Incident mis à jour',
  INCIDENT_STATUS_CHANGED: 'Incident : statut',
  INCIDENT_PRIORITY_CHANGED: 'Incident : priorité',
  INCIDENT_ASSIGNED: 'Incident pris en charge',
  INCIDENT_RESOLVED: 'Incident résolu',
  INCIDENT_CLOSED: 'Incident clôturé',
  // Pressoir et ressources
  RECEIPT_RECORDED: 'Réception pressoir',
  RECEIPT_UPDATED: 'Réception corrigée',
  RECEIPT_VALIDATED: 'Réception validée',
  RECEIPT_REFUSED: 'Réception refusée',
  RECEIPT_CLOSED: 'Réception clôturée',
  RECEIPT_STATUS_CHANGED: 'Statut de réception',
  MILL_CAPACITY_UPDATED: 'Capacité pressoir',
  MILL_STATUS_CHANGED: 'État du pressoir',
  MILL_UPDATED: 'Pressoir modifié',
  RESOURCE_CREATED: 'Ressource créée',
  RESOURCE_UPDATED: 'Ressource modifiée',
  RESOURCE_DELETED: 'Ressource supprimée',
  RESOURCE_UNAVAILABLE: 'Ressource indisponible',
  RESOURCE_AVAILABLE: 'Ressource disponible',
  RESOURCE_STATUS_CHANGED: 'État de ressource',
  // Comptes
  REGISTRATION_REQUEST: 'Inscription',
};

/** Tracés SVG (viewBox 0 0 24 24, trait seul) par catégorie. */
const ICONS: Record<NotificationCategory, string> = {
  harvest: 'M12 21c-4.5-2.5-7-6.2-7-10.5C5 7 7.5 4 12 3c4.5 1 7 4 7 7.5 0 4.3-2.5 8-7 10.5ZM12 8v9',
  tour: 'M3 7h11v8H3zM14 10h4l3 3v2h-7M7 18a1.6 1.6 0 1 0 0 .01M17 18a1.6 1.6 0 1 0 0 .01',
  alert: 'M12 3 2 20h20L12 3ZM12 10v4M12 17v.5',
  pressoir: 'M4 20V10l8-5 8 5v10M9 20v-6h6v6M4 20h16',
  registration: 'M15 19v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1M9 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6ZM19 8v6M16 11h6',
  cancelled: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM9 9l6 6M15 9l-6 6',
  default: 'M18 9a6 6 0 0 0-12 0c0 7-3 8-3 8h18s-3-1-3-8M10.3 21a2 2 0 0 0 3.4 0',
};

const PRESSOIR_TYPES = new Set([
  'TOUR_HARVESTED', 'TOUR_STOP_HARVESTED', 'TOUR_RECEIVED', 'TOUR_PLANNED_MILL', 'TOUR_COMPLETED',
  'RECEIPT_RECORDED', 'MILL_CAPACITY_UPDATED', 'MILL_STATUS_CHANGED', 'MILL_UPDATED',
]);
const ALERT_TYPES = new Set(['TOUR_DELAYED', 'RESOURCE_UNAVAILABLE', 'ORCHARD_ALERT', 'DIAGNOSIS_ALERT']);

export function notificationCategory(type: string | null | undefined): NotificationCategory {
  const value = type ?? '';
  if (value.endsWith('_CANCELLED') || value.endsWith('_REJECTED') || value.endsWith('_REFUSED') || value.endsWith('_DELETED')) return 'cancelled';
  if (ALERT_TYPES.has(value) || value.startsWith('FIELD_INCIDENT') || value.startsWith('INCIDENT_')) return 'alert';
  if (PRESSOIR_TYPES.has(value) || value.startsWith('RECEIPT_')) return 'pressoir';
  if (value.startsWith('HARVEST_') || value.startsWith('ORCHARD_')) return 'harvest';
  if (value.startsWith('TOUR_') || value.startsWith('RESOURCE_')) return 'tour';
  if (value.startsWith('REGISTRATION')) return 'registration';
  return 'default';
}

export function notificationLabel(type: string | null | undefined): string {
  const t = type ?? '';
  // Anglais : libellé du type d'événement (dictionnaire du journal) ; français : libellés ci-dessus.
  if (lang() === 'en') return hasKey('activity.event.' + t) ? translate('activity.event.' + t) : translate('notif.generic');
  return LABELS[t] ?? translate('notif.generic');
}

export function notificationIcon(type: string | null | undefined): string {
  return ICONS[notificationCategory(type)];
}

const isIncident = (t: string) => t.startsWith('INCIDENT_') || t.startsWith('FIELD_INCIDENT');
const isOrchardInfo = (t: string) => t === 'ORCHARD_ALERT' || t === 'DIAGNOSIS_ALERT'
  || ['ORCHARD_CREATED', 'ORCHARD_UPDATED', 'ORCHARD_DELETED', 'ORCHARD_MATURITY_CHANGED', 'ORCHARD_STATUS_CHANGED'].includes(t);
const isPressoirSide = (t: string) => t === 'TOUR_HARVESTED' || t === 'TOUR_RECEIVED' || t.startsWith('RECEIPT_')
  || t.startsWith('MILL_');
const isTourSide = (t: string) => t.startsWith('TOUR_') || t.startsWith('RESOURCE_') || t === 'HARVEST_QUANTITY_UPDATED'
  || t.startsWith('ORCHARD_HARVEST_');

/** Page à ouvrir au clic, selon le type et le rôle de l'utilisateur connecté (null = pas de lien). */
export function notificationRoute(type: string | null | undefined, role: string | null | undefined): string | null {
  const t = type ?? '';
  switch (role) {
    case 'FARMER':
      if (t.startsWith('HARVEST_REQUEST') || t.startsWith('TOUR_') || t.startsWith('RECEIPT_') || isIncident(t)) return '/harvest-requests';
      return null;
    case 'TEAM_LEADER':
      if (isIncident(t)) return '/team-leader/alerts';
      if (t === 'TOUR_RECEIVED' || t.startsWith('RECEIPT_')) return '/team-leader/history';
      if (t.startsWith('TOUR_') || t.startsWith('HARVEST_REQUEST')) return '/team-leader/tours';
      return null;
    case 'COLLECTION_MANAGER':
      if (t.startsWith('HARVEST_REQUEST')) return '/harvest-requests';
      if (t.startsWith('INCIDENT_')) return '/dashboard/collection';
      if (isPressoirSide(t)) return '/pressoirs';
      if (isOrchardInfo(t)) return '/orchard-map';
      if (isTourSide(t) || t.startsWith('FIELD_INCIDENT')) return '/tours';
      return null;
    case 'LOGISTICS_MANAGER':
      if (t.startsWith('RESOURCE_')) return '/resources';
      return t.startsWith('TOUR_') || isIncident(t) ? '/tours' : null;
    case 'MILL_MANAGER':
      return t.startsWith('TOUR_') || isPressoirSide(t) || isIncident(t) || t === 'HARVEST_QUANTITY_UPDATED'
        || t.startsWith('ORCHARD_HARVEST_') ? '/pressoirs' : null;
    case 'ADMIN':
      if (t.startsWith('REGISTRATION')) return '/users';
      return t.startsWith('TOUR_') ? '/dashboard/admin' : null;
    default:
      return null;
  }
}
